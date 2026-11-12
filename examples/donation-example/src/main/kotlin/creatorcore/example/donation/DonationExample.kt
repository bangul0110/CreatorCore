package creatorcore.example.donation

import java.io.IOException
import java.util.concurrent.CountDownLatch
import kotlin.system.exitProcess
import xyz.bangul.creatorcore.donation.DonationClient
import xyz.bangul.creatorcore.donation.DonationConnection
import xyz.bangul.creatorcore.donation.DonationPlatform

fun main() {
    val cimeToken = System.getenv("CIME_ACCESS_TOKEN")?.takeIf(String::isNotBlank)
    val chzzk = try {
        chzzkAccessToken(allowPrompt = cimeToken == null)
    } catch (failure: Exception) {
        if (failure !is IOException && failure !is IllegalArgumentException) throw failure
        System.err.println("[CHZZK] ${failure.message}")
        exitProcess(1)
    }
    val connections = buildList {
        if (chzzk != null) add(connect(DonationPlatform.CHZZK, chzzk))
        cimeToken?.let { token ->
            add(connect(DonationPlatform.CIME) { token })
        }
    }
    if (connections.isEmpty()) {
        if (System.console() == null) {
            println("Run the installed donation-example launcher in a terminal for guided CHZZK login.")
            println("For non-interactive use, set CHZZK_CLIENT_ID and CHZZK_CLIENT_SECRET, CHZZK_ACCESS_TOKEN, or CIME_ACCESS_TOKEN.")
        } else {
            println("No donation provider configured.")
        }
        return
    }

    val stopped = CountDownLatch(1)
    Runtime.getRuntime().addShutdownHook(Thread {
        connections.forEach(DonationConnection::close)
        stopped.countDown()
    })
    try {
        stopped.await()
    } finally {
        connections.forEach(DonationConnection::close)
    }
}

private fun connect(platform: DonationPlatform, accessToken: () -> String): DonationConnection {
    println("[$platform] Connecting to donation events.")
    return DonationClient(platform, accessToken).connect(
        onDonation = { event -> println("[${event.platform}] Donation: ${event.amount} ${event.unit}") },
        onError = { failure -> System.err.println("[$platform] ${failure.message}") },
        onConnected = { println("[$platform] Subscribed. Waiting for donations.") },
    )
}
