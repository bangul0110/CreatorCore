package creatorcore.example.donation

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

internal class ChzzkOAuthCallback(requestedUri: URI) : AutoCloseable {
    val state: String = UUID.randomUUID().toString()
    private val result = CompletableFuture<AuthorizationCode>()
    private val server = HttpServer.create(loopbackAddress(requestedUri), 0)
    val redirectUri: URI = if (requestedUri.port == 0) {
        URI("http", null, requestedUri.host, server.address.port, requestedUri.path, null, null)
    } else {
        requestedUri
    }

    init {
        server.createContext(redirectUri.path, ::handle)
        server.start()
    }

    fun awaitCode(): AuthorizationCode = try {
        result.get(5, TimeUnit.MINUTES)
    } catch (_: TimeoutException) {
        throw IOException("CHZZK authorization timed out. Run the example again.")
    } catch (failure: ExecutionException) {
        throw IOException("CHZZK authorization was declined.", failure.cause)
    }

    override fun close() {
        server.stop(0)
    }

    private fun handle(exchange: HttpExchange) {
        exchange.use {
            if (it.requestURI.path != redirectUri.path) {
                it.reply(404, "Not found.")
                return
            }
            if (it.requestMethod != "GET") {
                it.responseHeaders.set("Allow", "GET")
                it.reply(405, "Use GET for this callback.")
                return
            }
            if (result.isDone) {
                it.reply(409, "This authorization callback has already been handled.")
                return
            }

            val parameters = parseQuery(it.requestURI.rawQuery)
            val returnedState = parameters?.get("state")
            if (parameters == null || returnedState == null ||
                !MessageDigest.isEqual(state.toByteArray(UTF_8), returnedState.toByteArray(UTF_8))
            ) {
                it.reply(400, "Invalid authorization state.")
                return
            }
            if (parameters.containsKey("error")) {
                try {
                    it.reply(400, "Authorization was declined. Return to the terminal.")
                } finally {
                    result.completeExceptionally(IOException("Authorization was declined"))
                }
                return
            }

            val code = parameters["code"]?.takeIf(String::isNotBlank)
            if (code == null) {
                it.reply(400, "Missing authorization code.")
                return
            }
            try {
                it.reply(200, "Authorization code received. Return to the terminal.")
            } finally {
                result.complete(AuthorizationCode(code, returnedState))
            }
        }
    }

    internal class AuthorizationCode(val code: String, val state: String)
}

private fun loopbackAddress(uri: URI): InetSocketAddress {
    require(
        uri.scheme == "http" &&
            uri.host in setOf("localhost", "127.0.0.1") &&
            uri.port in 0..65535 &&
            uri.path?.startsWith("/") == true &&
            uri.rawPath == uri.path &&
            uri.userInfo == null &&
            uri.rawQuery == null &&
            uri.rawFragment == null,
    ) { "Use a loopback HTTP callback URI with an explicit port and path." }
    val address = InetAddress.getByName(uri.host)
    require(address.isLoopbackAddress) { "The callback hostname must resolve to a loopback address." }
    return InetSocketAddress(address, uri.port)
}

private fun parseQuery(query: String?): Map<String, String>? {
    if (query == null || query.length > 8_192) return null
    val parameters = mutableMapOf<String, String>()
    try {
        for (parameter in query.split('&')) {
            val name = URLDecoder.decode(parameter.substringBefore('='), UTF_8)
            val value = URLDecoder.decode(parameter.substringAfter('=', ""), UTF_8)
            if (parameters.put(name, value) != null) return null
        }
    } catch (_: IllegalArgumentException) {
        return null
    }
    return parameters
}

private fun HttpExchange.reply(status: Int, message: String) {
    val body = message.toByteArray(UTF_8)
    responseHeaders.set("Content-Type", "text/plain; charset=UTF-8")
    responseHeaders.set("Cache-Control", "no-store")
    responseHeaders.set("Referrer-Policy", "no-referrer")
    sendResponseHeaders(status, body.size.toLong())
    responseBody.use { it.write(body) }
}
