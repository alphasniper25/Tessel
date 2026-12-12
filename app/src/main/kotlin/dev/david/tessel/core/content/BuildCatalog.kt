package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

import dev.david.tessel.core.rng.Rng

/** Stable IDs: append new entries; never reorder the serialized ones. */
enum class CardFamily { GUN, HEALTH, RAM, MOBILITY, ECONOMY }

enum class CharacterDef(
    val label: String, val description: String, tuning: B.CharacterTuning,
) {
    BALANCED("Balanced", "All-rounder with 10% shop discount; even card weights.", B.Global.Characters.BALANCED),
    VANGUARD("Vanguard", "+3 HP; regenerates 1 HP every 20 seconds of combat; slower fire and movement.", B.Global.Characters.VANGUARD),
    STRIKER("Striker", "-1 HP; +35% bullet damage; slightly slower fire.", B.Global.Characters.STRIKER),
    // Keep the old serialized RAM ID so existing profiles and saves remain readable.
    RAM("Rapid", "-1 HP; +50% fire rate; +10% movement speed; lighter shots.", B.Global.Characters.RAM);

    val extraHp = tuning.extraHp
    val damageScale = tuning.damageScale
    val speedScale = tuning.speedScale
    val ramBase = tuning.ramBase
    val fireScale = tuning.fireScale
    val regenSeconds = tuning.regenSeconds
    private val weights = intArrayOf(tuning.gun, tuning.health, tuning.ram, tuning.mobility, tuning.economy)
    fun weight(family: CardFamily) = weights[family.ordinal]
    companion object { fun fromId(id: Int) = entries.getOrElse(id) { BALANCED } }
}

/** Rarity is sampled independently of family and character and sets one rank's strength. */
enum class CardRarity(val label: String, val weight: Int, val levels: Int, val premium: Double, val strengthPercent:Int) {
    COMMON("Common", B.Shop.Rarities.COMMON.weight, B.Shop.Rarities.COMMON.levels, B.Shop.Rarities.COMMON.premium, B.Shop.Rarities.COMMON.strengthPercent), UNCOMMON("Uncommon", B.Shop.Rarities.UNCOMMON.weight, B.Shop.Rarities.UNCOMMON.levels, B.Shop.Rarities.UNCOMMON.premium, B.Shop.Rarities.UNCOMMON.strengthPercent),
    RARE("Rare", B.Shop.Rarities.RARE.weight, B.Shop.Rarities.RARE.levels, B.Shop.Rarities.RARE.premium, B.Shop.Rarities.RARE.strengthPercent), EPIC("Epic", B.Shop.Rarities.EPIC.weight, B.Shop.Rarities.EPIC.levels, B.Shop.Rarities.EPIC.premium, B.Shop.Rarities.EPIC.strengthPercent), LEGENDARY("Legendary", B.Shop.Rarities.LEGENDARY.weight, B.Shop.Rarities.LEGENDARY.levels, B.Shop.Rarities.LEGENDARY.premium, B.Shop.Rarities.LEGENDARY.strengthPercent),
    MYTHIC("Mythic", B.Shop.Rarities.MYTHIC.weight, B.Shop.Rarities.MYTHIC.levels, B.Shop.Rarities.MYTHIC.premium, B.Shop.Rarities.MYTHIC.strengthPercent);
    companion object {
        fun fromId(id: Int) = entries.getOrElse(id) { COMMON }
        fun weightFor(tier: CardRarity, luck: Int, mythic: Boolean = false): Int {
            if (tier == MYTHIC) return if (mythic) MYTHIC.weight else 0
            val shift = luck.coerceIn(0, B.Shop.maxLuckShift)
            return tier.weight + when (tier) { COMMON -> -2 * shift - if (mythic) MYTHIC.weight else 0; EPIC, LEGENDARY -> shift; else -> 0 }
        }
        fun weights(luck: Int, mythic: Boolean = false): List<Int> = entries.map { weightFor(it, luck, mythic) }
        fun roll(rng: Rng, luck: Int = 0, mythic: Boolean = false): CardRarity {
            var ticket = rng.int(1, 100)
            for (tier in entries) {
                val weight = weightFor(tier, luck, mythic)
                ticket -= weight
                if (ticket <= 0) return tier
            }
            error("Invalid rarity weights")
        }
    }
}

/** A compact 16-bit encoding used in checkpoints and shop snapshots. */
object CardCode {
    fun pack(id: Int, rarity: CardRarity): Int {
        require(id in 0 until Upgrades.count && id < 256)
        return id or (rarity.ordinal shl 8)
    }
    private const val PROMOTION = 1 shl 11
    fun promotion(id: Int, rarity: CardRarity) = pack(id, rarity) or PROMOTION
    fun isPromotion(raw: Int) = valid(raw) && raw and PROMOTION != 0
    fun ordinary(raw: Int) = if (raw < 0) raw else raw and PROMOTION.inv()
    fun valid(raw: Int) = raw in 0..4095 && (raw and 255) < Upgrades.count &&
        ((raw shr 8) and 7) < CardRarity.entries.size
    fun item(raw: Int) = if (valid(raw)) raw and 255 else -1
    fun tier(raw: Int) = if (valid(raw)) CardRarity.fromId((raw shr 8) and 7) else CardRarity.COMMON
    fun migrateLegacy(raw: Int): Int {
        if (raw < 0 || (raw and 0x40.inv()) !in 0..10) return -1
        return pack(raw and 0x40.inv(), if (raw and 0x40 != 0) CardRarity.RARE else CardRarity.COMMON)
    }
}
