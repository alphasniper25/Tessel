package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Totals

/** Stable rarities of the eight legacy unlocks. New purchases use normal stage and tank eligibility. */
object UpgradeOffers {
    const val LEGACY_MASK = 255
    fun fixedRarity(upgrade: Int): CardRarity? = when (upgrade) {
        Upgrades.FIELD_MEDIC -> CardRarity.COMMON
        Upgrades.SCAVENGER -> CardRarity.UNCOMMON
        Upgrades.AFTERBURNER, Upgrades.PHASE_CAPACITOR, Upgrades.GUARDIAN_KIT -> CardRarity.RARE
        Upgrades.TITAN_PLATING, Upgrades.DRONE_RELAY -> CardRarity.EPIC
        Upgrades.CORE_BREAKER -> CardRarity.LEGENDARY
        else -> null
    }
    fun matches(upgrade: Int, rarity: CardRarity) = fixedRarity(upgrade)?.let { it == rarity } ?: true
}

/** Account XP is derived from the durable ledger, avoiding a second reward transaction.
 * Applies to completed/ended runs, not live checkpoints or practice/dev runs. */
object AccountProgress {
    fun xp(t: Totals): Long = t.seconds.coerceAtLeast(0).toLong() / 10 +
        t.kills.coerceAtLeast(0).toLong() * 2 + t.bosses.coerceAtLeast(0).toLong() * 50 +
        t.completed.coerceAtLeast(0).toLong() * 500
    fun threshold(level: Int): Long = 100L * (level - 1) * level / 2
    fun level(xp: Long): Int {
        var lo = 1; var hi = 1_000_000
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (threshold(mid) <= xp) lo = mid else hi = mid - 1
        }
        return lo
    }
}
