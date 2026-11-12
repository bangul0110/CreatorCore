package xyz.bangul.creatorcore.donation

import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

class DonationClient(
    private val platform: DonationPlatform,
    private val accessToken: () -> String,
) {
    @JvmOverloads
    fun connect(
        onDonation: (Donation) -> Unit,
        onError: (DonationException) -> Unit,
        onConnected: () -> Unit = {},
    ): DonationConnection = connect(Executor { it.run() }, onDonation, onError, onConnected)

    @JvmOverloads
    fun connect(
        callbackExecutor: Executor,
        onDonation: (Donation) -> Unit,
        onError: (DonationException) -> Unit,
        onConnected: () -> Unit = {},
    ): DonationConnection =
        DonationConnection(platform, accessToken, callbackExecutor, onDonation, onError, onConnected).also { it.start() }
}

class DonationConnection internal constructor(
    private val platform: DonationPlatform,
    private val accessToken: () -> String,
    private val callbackExecutor: Executor,
    private val onDonation: (Donation) -> Unit,
    private val onError: (DonationException) -> Unit,
    private val onConnected: () -> Unit = {},
) : AutoCloseable {
    private val closed = AtomicBoolean()
    private val api by lazy(LazyThreadSafetyMode.NONE) { OpenApi(platform) }
    private val cime by lazy(LazyThreadSafetyMode.NONE) { CimeTransport(api, ::receiveCime, ::report) }
    private val worker = Thread.ofVirtual().name("creatorcore-donation-${platform.name.lowercase()}").unstarted(::run)
    private var retryMillis = 1_000L

    internal fun start() {
        worker.start()
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) worker.interrupt()
    }

    private fun run() {
        try {
            while (!closed.get()) {
                try {
                    receiveSession()
                } catch (failure: InterruptedException) {
                    throw failure
                } catch (failure: Exception) {
                    report(connectionFailure(failure))
                }

                if (closed.get()) return
                Thread.sleep(retryMillis)
                retryMillis = (retryMillis * 2).coerceAtMost(60_000L)
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun receiveSession() {
        val token = accessToken()
        if (token.isBlank()) throw DonationException("Missing $platform access token")
        when (platform) {
            DonationPlatform.CHZZK -> receiveChzzk(api, token, ::receive, ::report, ::sessionReady)
            DonationPlatform.CIME -> cime.receive(token, ::sessionReady)
        }
    }

    private fun connectionFailure(failure: Exception): DonationException = when (failure) {
        is DonationException -> failure
        is ExecutionException -> failure.cause as? DonationException
            ?: DonationException("$platform donation connection failed")
        is TimeoutException -> DonationException("$platform donation connection timed out")
        else -> DonationException("$platform donation connection failed")
    }

    private fun sessionReady() {
        retryMillis = 1_000L
        if (closed.get()) return
        try {
            onConnected()
        } catch (_: Exception) {
            report(DonationException("$platform connection callback failed"))
        }
    }

    private fun receiveCime(body: JSONObject) {
        val data = try {
            decodeCimeMessage(body)
        } catch (failure: DonationException) {
            report(failure)
            return
        }
        if (data != null) receive(data)
    }

    internal fun receive(body: JSONObject) {
        if (closed.get()) return
        val donation = try {
            decodeDonation(platform, body)
        } catch (failure: DonationException) {
            report(failure)
            return
        }

        try {
            callbackExecutor.execute {
                if (!closed.get()) deliver(donation)
            }
        } catch (_: RuntimeException) {
            report(DonationException("$platform donation callback could not be scheduled"))
        }
    }

    private fun deliver(donation: Donation) {
        try {
            onDonation(donation)
        } catch (failure: DonationException) {
            report(failure)
        } catch (_: Exception) {
            report(DonationException("$platform donation callback failed"))
        }
    }

    private fun report(failure: DonationException) {
        if (!closed.get()) runCatching { onError(failure) }
    }
}
