package creatorcore.example.donation

import java.awt.Desktop
import java.io.Console
import java.net.URI
import xyz.bangul.creatorcore.donation.DonationOAuth
import xyz.bangul.creatorcore.donation.DonationPlatform

private const val DEFAULT_REDIRECT_URI = "http://localhost:8080/oauth/callback"

internal fun chzzkAccessToken(allowPrompt: Boolean): (() -> String)? {
    System.getenv("CHZZK_ACCESS_TOKEN")?.takeIf(String::isNotBlank)?.let { token ->
        return { token }
    }
    val configuredId = System.getenv("CHZZK_CLIENT_ID")?.takeIf(String::isNotBlank)
    val configuredSecret = System.getenv("CHZZK_CLIENT_SECRET")?.takeIf(String::isNotBlank)
    val needsCredentials = configuredId == null || configuredSecret == null
    val console = if (needsCredentials && (allowPrompt || configuredId != null || configuredSecret != null)) {
        System.console()
    } else {
        null
    }
    if (configuredId == null && configuredSecret == null && console == null) return null
    val configuredRedirect = System.getenv("CHZZK_REDIRECT_URI")?.takeIf(String::isNotBlank)
    if (console != null) {
        println("Create an app at https://developers.chzzk.naver.com and enable donation access.")
        println("Register this redirect URI: ${configuredRedirect ?: DEFAULT_REDIRECT_URI}")
    }

    val clientId = configuredId ?: console?.readLine("CHZZK Client ID (Enter to skip): ")?.trim()?.takeIf(String::isNotBlank)
    if (clientId == null && configuredSecret == null) return null
    val clientSecret = configuredSecret ?: console?.readSecret()
    require(clientId != null && clientSecret != null) { "Set both CHZZK_CLIENT_ID and CHZZK_CLIENT_SECRET." }

    val redirectValue = configuredRedirect
        ?: console?.readLine("Redirect URI [%s]: ", DEFAULT_REDIRECT_URI)?.trim()?.takeIf(String::isNotBlank)
        ?: DEFAULT_REDIRECT_URI
    val redirectUri = try {
        URI.create(redirectValue)
    } catch (_: IllegalArgumentException) {
        throw IllegalArgumentException("CHZZK_REDIRECT_URI is invalid.")
    }
    require(redirectUri.port in 1..65535) { "CHZZK_REDIRECT_URI must use a fixed port." }

    val oauth = DonationOAuth(DonationPlatform.CHZZK, clientId, clientSecret)
    val callback = ChzzkOAuthCallback(redirectUri)
    val response = callback.use {
        val uri = oauth.authorizationUri(callback.redirectUri, callback.state)
        println("Open this CHZZK authorization URL in a browser on this computer:")
        println(uri)
        openBrowser(uri)
        callback.awaitCode()
    }
    val tokens = oauth.exchange(response.code, callback.state, response.state)
    println("[CHZZK] Authorization complete.")
    return oauth.accessTokenProvider(tokens)
}

private fun Console.readSecret(): String? {
    val secret = readPassword("CHZZK Client Secret: ") ?: return null
    return try {
        String(secret).takeIf(String::isNotBlank)
    } finally {
        secret.fill('\u0000')
    }
}

private fun openBrowser(uri: URI) {
    if (!Desktop.isDesktopSupported()) return
    runCatching {
        val desktop = Desktop.getDesktop()
        if (desktop.isSupported(Desktop.Action.BROWSE)) desktop.browse(uri)
    }
}

