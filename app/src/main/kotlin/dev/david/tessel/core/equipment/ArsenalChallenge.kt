package dev.david.tessel.core.equipment

import dev.david.tessel.core.stats.Ledger

enum class ArsenalChallenge(val id: Int, val title: String, val target: Int, val reward: ArsenalRarity) {
    FIRST_BOSS(0, "Defeat a boss", 1, ArsenalRarity.COMMON),
    HUNDRED_ENEMIES(1, "Defeat 100 enemies", 100, ArsenalRarity.UNCOMMON),
    FIRST_VICTORY(2, "Win a campaign", 1, ArsenalRarity.RARE);

    internal val bit get() = 1 shl id
}

/** Snapshot of already recorded campaign results. Developer runs do not enter these totals. */
class ArsenalChallengeProgress private constructor(
    private val bosses: Int,
    private val kills: Int,
    private val victories: Int,
    private val eligible: Boolean,
) {
    operator fun get(challenge: ArsenalChallenge): Int = when (challenge) {
        ArsenalChallenge.FIRST_BOSS -> bosses
        ArsenalChallenge.HUNDRED_ENEMIES -> kills
        ArsenalChallenge.FIRST_VICTORY -> victories
    }.coerceAtLeast(0)

    internal fun reached(challenge: ArsenalChallenge): Boolean = eligible && this[challenge] >= challenge.target

    companion object {
        val EMPTY = ArsenalChallengeProgress(0, 0, 0, true)

        fun fromLedger(ledger: Ledger): ArsenalChallengeProgress = with(ledger.totals) {
            ArsenalChallengeProgress(bosses, kills, completed, !ledger.infiniteGold && !ledger.infiniteGems)
        }
    }
}
