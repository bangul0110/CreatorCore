package creatorcore.example.donation

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ChzzkOAuthCallbackTest {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    private val loopback = URI.create("http://127.0.0.1:0/oauth/callback")

    @Test
    fun `callback verifies state and accepts one encoded authorization code`() {
        ChzzkOAuthCallback(loopback).use { callback ->
            assertEquals(404, get(URI.create("${callback.redirectUri}/extra")).statusCode())
            assertEquals(400, get(URI.create("${callback.redirectUri}?state=wrong&code=ignored")).statusCode())
            assertEquals(
                400,
                get(URI.create("${callback.redirectUri}?state=${callback.state}&code=first&code=second")).statusCode(),
            )
            val response = get(URI.create("${callback.redirectUri}?state=${callback.state}&code=test%2Bcode"))
            assertEquals(200, response.statusCode())
            assertFalse(response.body().contains("test+code"))
            assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow())
            assertEquals("test+code", callback.awaitCode().code)
            assertEquals(409, get(URI.create("${callback.redirectUri}?state=${callback.state}&code=replayed")).statusCode())
        }
    }

    @Test
    fun `provider denial ends authorization without a code`() {
        ChzzkOAuthCallback(loopback).use { callback ->
            val response = get(URI.create("${callback.redirectUri}?state=${callback.state}&error=access_denied"))
            assertEquals(400, response.statusCode())
            assertThrows(IOException::class.java) { callback.awaitCode() }
        }
    }

    @Test
    fun `public callback addresses are rejected before binding`() {
        assertThrows(IllegalArgumentException::class.java) {
            ChzzkOAuthCallback(URI.create("http://0.0.0.0:8080/oauth/callback"))
        }
    }

    private fun get(uri: URI): HttpResponse<String> =
        http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString())
}
