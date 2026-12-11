package dev.david.tessel.platform.store

internal val competitivePlayerId = Regex("PLR-[0-9A-HJKMNP-TV-Z]{10}")

/** Only a future verified claim adapter may construct this for production rewards. */
internal data class CompetitiveCrateReceipt(
    val entitlementId: String,
    val playerId: String,
    val verification: String,
    val standard: Int,
    val premium: Int,
)
