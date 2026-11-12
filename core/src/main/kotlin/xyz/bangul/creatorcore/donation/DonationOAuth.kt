package xyz.bangul.creatorcore.donation

import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import org.json.JSONObject

class DonationTokens internal constructor(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
)

class DonationOAuth(
    private val platform: DonationPlatform,
    private val clientId: String,
    private val clientSecret: String,
) {
    private val api by lazy { OpenApi(platform) }

    fun authorizationUri(redirectUri: URI, state: String): URI {
        require(state.isNotBlank()) { "OAuth state is required" }
        val endpoint = when (platform) {
            DonationPlatform.CHZZK -> "https://chzzk.naver.com/account-interlock"
            DonationPlatform.CIME -> "https://ci.me/auth/openapi/account-interlock"
        }
        return URI.create("$endpoint?clientId=${encode(clientId)}&redirectUri=${encode(redirectUri.toString())}&state=${encode(state)}")
    }

    @Throws(DonationException::class, InterruptedException::class)
    fun exchange(code: String, expectedState: String, returnedState: String): DonationTokens {
        require(expectedState.isNotBlank() && MessageDigest.isEqual(
            expectedState.toByteArray(StandardCharsets.UTF_8),
            returnedState.toByteArray(StandardCharsets.UTF_8),
        )) { "Invalid OAuth state" }
        val payload = credentials("authorization_code").put("code", code)
        if (platform == DonationPlatform.CHZZK) payload.put("state", returnedState)
        return tokens(api.tokenRequest(payload))
    }

    @Throws(DonationException::class, InterruptedException::class)
    fun refresh(refreshToken: String): DonationTokens =
        tokens(api.tokenRequest(credentials("refresh_token").put("refreshToken", refreshToken)))

    fun accessTokenProvider(initial: DonationTokens): () -> String =
        refreshingAccessToken(initial, ::refresh)

    private fun credentials(grant: String): JSONObject = JSONObject()
        .put("grantType", grant)
        .put("clientId", clientId)
        .put("clientSecret", clientSecret)

    private fun tokens(body: JSONObject): DonationTokens {
        val access = body.string("accessToken")?.takeIf { it.isNotBlank() }
        val refresh = body.string("refreshToken")?.takeIf { it.isNotBlank() }
        val expires = body.optLong("expiresIn", -1)
        if (access == null || refresh == null || expires <= 0) throw DonationException("Incomplete OAuth token response")
        return DonationTokens(access, refresh, expires)
    }
}

internal fun refreshingAccessToken(
    initial: DonationTokens,
    refresh: (String) -> DonationTokens,
    nanoTime: () -> Long = System::nanoTime,
): () -> String {
    val lock = Any()
    var tokens = initial
    var issuedAt = nanoTime()

    return {
        synchronized(lock) {
            val leadTime = minOf(60L, tokens.expiresInSeconds / 2)
            val validFor = TimeUnit.SECONDS.toNanos(tokens.expiresInSeconds - leadTime)
            if (nanoTime() - issuedAt >= validFor) {
                tokens = refresh(tokens.refreshToken)
                issuedAt = nanoTime()
            }
            tokens.accessToken
        }
    }
}
