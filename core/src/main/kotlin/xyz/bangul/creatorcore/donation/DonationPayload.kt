package xyz.bangul.creatorcore.donation

import org.json.JSONObject

internal fun decodeDonation(platform: DonationPlatform, body: JSONObject): Donation {
    val type = body.string("donationType")?.takeIf { it.isNotBlank() }
    val channel = body.string("channelId")?.takeIf { it.isNotBlank() }
    val amount = body.opt("payAmountNumber")?.toString()?.toLongOrNull()
        ?: body.string("payAmount")?.toLongOrNull()
    if (type == null || channel == null || amount == null || amount < 0) {
        throw DonationException("Incomplete $platform donation event")
    }
    return Donation(platform, channel, body.string("donatorChannelId"), body.string("donatorNickname"),
        amount, type, body.string("donationText"))
}

internal fun decodeCimeMessage(body: JSONObject): JSONObject? {
    if (body.string("event") != "DONATION") return null
    return body.optJSONObject("data") ?: throw DonationException("Missing CIME donation data")
}
