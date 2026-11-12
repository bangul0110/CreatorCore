package xyz.bangul.creatorcore.donation

import java.net.URI
import java.net.URLDecoder
import java.net.http.WebSocket
import java.net.http.WebSocketHandshakeException
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

internal class CimeTransport(
    private val api: OpenApi,
    private val onMessage: (JSONObject) -> Unit,
    private val onError: (DonationException) -> Unit,
) {
    private var session: Session? = null

    fun receive(token: String, onReady: () -> Unit) {
        val active = session?.takeUnless { it.expired() } ?: createSession(token).also { session = it }
        val listener = CimeListener(onMessage, onError)
        val connection = sharedHttp.newWebSocketBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .buildAsync(active.url, listener)
        var socket: WebSocket? = null
        try {
            socket = connection.get(15, TimeUnit.SECONDS)
            if (!active.subscribed) {
                api.subscribe(token, active.key)
                active.subscribed = true
            }
            onReady()
            while (!active.expired()) {
                try {
                    listener.disconnected.get(1, TimeUnit.MINUTES)
                    return
                } catch (_: TimeoutException) {
                    if (!listener.awaitingPong.compareAndSet(false, true)) {
                        throw DonationException("CIME heartbeat timed out")
                    }
                    socket.sendText("""{"type":"PING"}""", true).get(10, TimeUnit.SECONDS)
                }
            }
        } catch (failure: ExecutionException) {
            val handshake = failure.cause as? WebSocketHandshakeException
            if (handshake?.response?.statusCode() in setOf(400, 401, 403, 404, 410)) session = null
            throw failure
        } finally {
            if (socket == null) connection.thenAccept { it.abort() } else socket.abort()
        }
    }

    private fun createSession(token: String): Session {
        val url = api.createSession(token)
        if (url.scheme != "wss" || url.host.isNullOrBlank() || url.userInfo != null) {
            throw DonationException("Invalid CIME WebSocket URL")
        }
        return Session(url, cimeSessionKey(url))
    }

    private class Session(val url: URI, val key: String) {
        private val created = System.nanoTime()
        var subscribed = false

        fun expired(): Boolean = System.nanoTime() - created >= TimeUnit.HOURS.toNanos(12)
    }
}

internal fun cimeSessionKey(url: URI): String {
    val encoded = url.rawQuery?.split('&')?.firstOrNull { it.substringBefore('=') == "sessionKey" }
        ?.substringAfter('=', "")
    return encoded?.let { URLDecoder.decode(it, StandardCharsets.UTF_8) }?.takeIf { it.isNotBlank() }
        ?: throw DonationException("Missing CIME session key")
}

internal class CimeListener(
    private val onMessage: (JSONObject) -> Unit,
    private val onFailure: (DonationException) -> Unit,
) : WebSocket.Listener {
    val disconnected = CompletableFuture<Unit>()
    val awaitingPong = AtomicBoolean()
    private val text = StringBuilder()

    override fun onOpen(webSocket: WebSocket) {
        webSocket.request(1)
    }

    override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
        if (data.length > 131_072 - text.length) {
            disconnected.completeExceptionally(DonationException("CIME WebSocket message is too large"))
            webSocket.abort()
            return null
        }

        text.append(data)
        if (last) {
            val payload = text.toString()
            text.setLength(0)
            try {
                val message = parseObject(payload, "CIME WebSocket event")
                if (message.string("action") == "PONG") awaitingPong.set(false) else onMessage(message)
            } catch (failure: DonationException) {
                onFailure(failure)
            }
        }
        webSocket.request(1)
        return null
    }

    override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
        disconnected.complete(Unit)
        return null
    }

    override fun onError(webSocket: WebSocket, error: Throwable) {
        disconnected.completeExceptionally(DonationException("CIME WebSocket connection failed"))
    }
}
