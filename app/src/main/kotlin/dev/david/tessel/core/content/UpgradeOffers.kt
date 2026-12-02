package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Totals

/** The original rarity sets each single-rank card’s draw frequency and reference stat values. */
object UpgradeOffers {
    const val LEGACY_MASK = 255
    fun referenceRarity(upgrade: Int): CardRarity? = when (upgrade) {
        Upgrades.FIELD_MEDIC -> CardRarity.COMMON
        Upgrades.SCAVENGER -> CardRarity.UNCOMMON
        Upgrades.AFTERBURNER, Upgrades.PHASE_CAPACITOR, Upgrades.GUARDIAN_KIT -> CardRarity.RARE
        Upgrades.TITAN_PLATING, Upgrades.DRONE_RELAY -> CardRarity.EPIC
        Upgrades.CORE_BREAKER -> CardRarity.LEGENDARY
        else -> null
    }
    fun inDrawPool(upgrade: Int, rarity: CardRarity) = referenceRarity(upgrade)?.let { it == rarity } ?: true

    // Eight stable single-rank IDs use three bits each. Zero retains pre-quality stats.
    private fun shift(id:Int)=when(id){
        in Upgrades.FIELD_MEDIC..Upgrades.CORE_BREAKER -> (id-Upgrades.FIELD_MEDIC)*3
        in Upgrades.SCAVENGER..Upgrades.DRONE_RELAY -> (4+id-Upgrades.SCAVENGER)*3
        else -> -1
    }
    fun hasQuality(id:Int)=shift(id)>=0
    fun quality(bits:Int,id:Int):CardRarity? {
        val n=shift(id)
        if(n<0)return null
        return CardRarity.entries.getOrNull(((bits ushr n) and 7)-1)
    }
    fun withQuality(bits:Int,id:Int,tier:CardRarity?):Int {
        val n=shift(id)
        if(n<0)return bits
        val code=if(tier==null || tier==referenceRarity(id))0 else tier.ordinal+1
        return (bits and (7 shl n).inv()) or (code shl n)
    }
    fun validQuality(bits:Int)=bits ushr 24==0 && (0 until 8).all{((bits ushr (it*3)) and 7)<=CardRarity.entries.size}
    fun powerScale(id:Int,tier:CardRarity):Float {
        val reference=referenceRarity(id) ?: return 1f
        return tier.strengthPercent.toFloat()/reference.strengthPercent
    }
    fun fit(id:Int,tier:CardRarity,room:Int):CardRarity {
        if(room==1 || hasQuality(id) || tier.levels<=room)return tier
        return CardRarity.entries.lastOrNull{it.ordinal<=tier.ordinal && it.levels<=room} ?: CardRarity.COMMON
    }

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
