package xyz.bangul.creatorcore.donation

import io.socket.client.IO
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.json.JSONObject

internal fun receiveChzzk(
    api: OpenApi,
    token: String,
    onDonation: (JSONObject) -> Unit,
    onError: (DonationException) -> Unit,
    onReady: () -> Unit,
) {
    val url = api.createSession(token)
    if (url.scheme !in setOf("https", "wss") || url.host.isNullOrBlank() || url.userInfo != null) {
        throw DonationException("Invalid CHZZK Socket.IO URL")
    }

    val socket = IO.socket(url, IO.Options().apply {
        forceNew = true
        reconnection = false
        transports = arrayOf("websocket")
        timeout = 10_000L
    })
    val ready = CompletableFuture<String>()
    val disconnected = CompletableFuture<Unit>()

    fun disconnect(failure: DonationException) {
        ready.completeExceptionally(failure)
        disconnected.completeExceptionally(failure)
    }

    socket.on("connect_error") { disconnect(DonationException("CHZZK Socket.IO connection failed")) }
    socket.on("connect_timeout") { disconnect(DonationException("CHZZK Socket.IO connection timed out")) }
    socket.on("disconnect") { disconnect(DonationException("CHZZK Socket.IO disconnected")) }
    socket.on("SYSTEM") { args ->
        try {
            val message = socketPayload(args.firstOrNull())
            val data = message.optJSONObject("data")
            when (message.string("type")) {
                "connected" -> {
                    val key = data?.string("sessionKey")?.takeIf { it.isNotBlank() }
                        ?: throw DonationException("Missing CHZZK session key")
                    ready.complete(key)
                }
                "revoked" -> if (data?.string("eventType") == "DONATION") {
                    disconnect(DonationException("CHZZK donation permission was revoked"))
                }
            }
        } catch (failure: DonationException) {
            onError(failure)
        }
    }
    socket.on("DONATION") { args ->
        try {
            onDonation(socketPayload(args.firstOrNull()))
        } catch (failure: DonationException) {
            onError(failure)
        }
    }

    try {
        socket.connect()
        val sessionKey = ready.get(15, TimeUnit.SECONDS)
        api.subscribe(token, sessionKey)
        onReady()
        disconnected.get()
    } finally {
        socket.off()
        socket.disconnect()
    }
}

private fun socketPayload(payload: Any?): JSONObject = when (payload) {
    is JSONObject -> payload
    is String -> parseObject(payload, "CHZZK Socket.IO event")
    else -> throw DonationException("Invalid CHZZK Socket.IO event")
}
