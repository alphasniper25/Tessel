package dev.david.tessel.core.equipment

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.Totals

enum class ArsenalChallenge(
    val id: Int, val title: String, val target: Int, val reward: ArsenalRarity,
    internal val measure: (Totals) -> Int,
) {
    FIRST_BOSS(0, "Defeat a boss", 1, ArsenalRarity.COMMON, Totals::bosses),
    HUNDRED_ENEMIES(1, "Defeat 100 enemies", 100, ArsenalRarity.UNCOMMON, Totals::kills),
    FIRST_VICTORY(2, "Win a campaign", 1, ArsenalRarity.RARE, Totals::completed),
    STAGE_TEN(3, "Reach stage 10", 10, ArsenalRarity.COMMON, Totals::deepest),
    STAGE_TWENTY_FIVE(4, "Reach stage 25", 25, ArsenalRarity.UNCOMMON, Totals::deepest),
    STAGE_FORTY(5, "Reach stage 40", 40, ArsenalRarity.RARE, Totals::deepest),
    THOUSAND_ENEMIES(6, "Defeat 1,000 enemies", 1000, ArsenalRarity.RARE, Totals::kills),
    BOSS_HUNTER(7, "Defeat 25 bosses", 25, ArsenalRarity.RARE, Totals::bosses),
    FIVE_VICTORIES(8, "Win five campaigns", 5, ArsenalRarity.EPIC, Totals::completed),
    VETERAN(9, "Record ten scored runs", 10, ArsenalRarity.UNCOMMON, Totals::runs),
    FIELD_ENGINEER(10, "Buy 100 run upgrades", 100, ArsenalRarity.RARE, Totals::upgrades),
    COIN_COLLECTOR(11, "Earn 20,000 run coins", 20000, ArsenalRarity.EPIC, Totals::coins);

    internal val bit get() = 1 shl id
}

/** Snapshot of already recorded campaign results. Developer runs do not enter these totals. */
class ArsenalChallengeProgress private constructor(
    private val totals: Totals,
    private val eligible: Boolean,
) {
    operator fun get(challenge: ArsenalChallenge): Int = challenge.measure(totals).coerceAtLeast(0)

    internal fun reached(challenge: ArsenalChallenge): Boolean = eligible && this[challenge] >= challenge.target

    companion object {
        val EMPTY = ArsenalChallengeProgress(Totals(), true)

        fun fromLedger(ledger: Ledger): ArsenalChallengeProgress =
            ArsenalChallengeProgress(ledger.totals.copy(), !ledger.infiniteGold && !ledger.infiniteGems)
    }
}
