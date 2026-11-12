package xyz.bangul.creatorcore.donation

import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import org.json.JSONException
import org.json.JSONObject

internal val sharedHttp: HttpClient by lazy {
    HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build()
}

internal fun DonationPlatform.apiBase(): String = when (this) {
    DonationPlatform.CHZZK -> "https://openapi.chzzk.naver.com"
    DonationPlatform.CIME -> "https://ci.me/api/openapi"
}

internal fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

internal fun parseObject(text: String, label: String): JSONObject = try {
    JSONObject(text)
} catch (_: JSONException) {
    throw DonationException("Invalid JSON in $label")
}

internal fun JSONObject.string(key: String): String? = opt(key) as? String

internal class OpenApi(
    platform: DonationPlatform,
    private val http: HttpClient = sharedHttp,
    private val base: String = platform.apiBase(),
) {
    fun createSession(token: String): URI {
        val response = request("/open/v1/sessions/auth", "session creation", token)
        val url = response?.string("url") ?: throw DonationException("Missing donation session URL")
        return try {
            URI.create(url)
        } catch (_: IllegalArgumentException) {
            throw DonationException("Invalid donation session URL")
        }
    }

    fun subscribe(token: String, sessionKey: String) {
        request("/open/v1/sessions/events/subscribe/donation?sessionKey=${encode(sessionKey)}", "donation subscription", token, post = true)
    }

    fun tokenRequest(payload: JSONObject): JSONObject =
        request("/auth/v1/token", "OAuth token request", body = payload, post = true)
            ?: throw DonationException("Missing OAuth token response")

    private fun request(
        path: String,
        label: String,
        token: String? = null,
        body: JSONObject? = null,
        post: Boolean = false,
    ): JSONObject? {
        val request = HttpRequest.newBuilder(URI.create("$base$path"))
            .timeout(Duration.ofSeconds(15))
            .header("Accept", "application/json")
        if (token != null) request.header("Authorization", "Bearer $token")
        if (post) {
            request.header("Content-Type", "application/json")
            request.POST(body?.let { HttpRequest.BodyPublishers.ofString(it.toString()) }
                ?: HttpRequest.BodyPublishers.noBody())
        }

        val response = try {
            http.send(request.build(), HttpResponse.BodyHandlers.ofString())
        } catch (_: IOException) {
            throw DonationException("$label could not reach the OpenAPI")
        }
        if (response.statusCode() !in 200..299) {
            throw DonationException("$label failed (HTTP ${response.statusCode()})", response.statusCode())
        }
        if (response.body().isBlank()) return null
        val envelope = parseObject(response.body(), label)
        val code = envelope.optInt("code", 200)
        if (code !in 200..299) throw DonationException("$label failed (API code $code)", code)
        return envelope.optJSONObject("content")
    }
}
