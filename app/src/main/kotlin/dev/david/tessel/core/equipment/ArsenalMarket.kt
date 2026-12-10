package dev.david.tessel.core.equipment

import dev.david.tessel.core.rng.Rng

@ConsistentCopyVisibility
data class ArsenalMarketOffer internal constructor(
    val productId: Int,
    val title: String,
    val gold: Int,
    val preview: ArsenalItem?,
    val odds: Map<ArsenalRarity, Int>,
    internal val day: Long,
    internal val nextId: Long,
)

/** UTC-daily equipment and two repeatable, Gold-only crates. */
internal object ArsenalMarket {
    private val supplyOdds = mapOf(ArsenalRarity.COMMON to 48, ArsenalRarity.UNCOMMON to 30,
        ArsenalRarity.RARE to 15, ArsenalRarity.EPIC to 6, ArsenalRarity.LEGENDARY to 1)
    private val eliteOdds = mapOf(ArsenalRarity.UNCOMMON to 45, ArsenalRarity.RARE to 35,
        ArsenalRarity.EPIC to 15, ArsenalRarity.LEGENDARY to 4, ArsenalRarity.MYTHIC to 1)

    fun offers(inventory: ArsenalInventory, day: Long): List<ArsenalMarketOffer> {
        if (day < 0 || day < inventory.marketDay || !inventory.canAddItem) return emptyList()
        val bought = if (day == inventory.marketDay) inventory.marketEquipmentMask else 0
        val id = inventory.nextId
        return buildList {
            for (slot in ArsenalSlot.entries) {
                if (bought and (1 shl slot.ordinal) != 0) continue
                val seed = (day shl 8) xor slot.ordinal.toLong() xor SHOP_SEED
                val grade = ArsenalRarity.entries[1 + Rng(seed).int(0, 2)]
                val item = ArsenalCatalog.generate(id, seed, slot, grade)
                add(ArsenalMarketOffer(slot.ordinal, item.title, 100 + 50 * grade.id, item, emptyMap(), day, id))
            }
            add(ArsenalMarketOffer(100, "Supply crate", 110, null, supplyOdds, day, id))
            add(ArsenalMarketOffer(101, "Elite crate", 240, null, eliteOdds, day, id))
        }
    }

    fun item(offer: ArsenalMarketOffer, id: Long): ArsenalItem = offer.preview ?: run {
        val seed = Rng(offer.day xor (offer.productId.toLong() shl 32) xor id xor SHOP_SEED).nextLong()
        var roll = Rng(seed).int(1, 100)
        val grade = offer.odds.entries.first { (_, weight) ->
            roll -= weight
            roll <= 0
        }.key
        ArsenalCatalog.generate(id, Rng(seed xor SHOP_SEED).nextLong(), rarity = grade)
    }

    private const val SHOP_SEED = 0x54455353454C3224L
}
