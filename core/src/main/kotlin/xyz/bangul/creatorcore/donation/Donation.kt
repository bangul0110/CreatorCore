package xyz.bangul.creatorcore.donation

import java.io.IOException

enum class DonationUnit {
    KRW,
    BEAM,
}

enum class DonationPlatform(val unit: DonationUnit) {
    CHZZK(DonationUnit.KRW),
    CIME(DonationUnit.BEAM),
}

data class Donation(
    val platform: DonationPlatform,
    val channelId: String,
    val donorChannelId: String?,
    val donorNickname: String?,
    val amount: Long,
    val type: String,
    val message: String?,
) {
    val unit: DonationUnit get() = platform.unit
}

class DonationException internal constructor(message: String, val statusCode: Int? = null) : IOException(message)
