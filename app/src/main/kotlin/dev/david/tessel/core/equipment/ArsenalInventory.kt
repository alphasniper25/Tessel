package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.rng.Rng
import java.nio.ByteBuffer

@ConsistentCopyVisibility
data class ArsenalPreset internal constructor(val name: String, val slots: Map<ArsenalSlot, Long>) {
    operator fun get(slot: ArsenalSlot): Long? = slots[slot]
}

/** Captures the actual items rather than references that can change after the campaign begins. */
@ConsistentCopyVisibility
data class ArsenalLoadout internal constructor(val items: List<ArsenalItem>) {
    fun bonus(stat: ArsenalStat, frame: TankEvolution): Int = items.sumOf { it.bonus(stat, frame) }

    internal val bytes: Int get() = 1 + items.size * ITEM_BYTES

    internal fun write(buffer: ByteBuffer) {
        buffer.put(items.size.toByte())
        for (item in items) {
            buffer.putLong(item.id).put(item.archetype.id.toByte()).put(item.rarity.id.toByte()).put(item.percent.toByte())
        }
    }

    companion object {
        val EMPTY = ArsenalLoadout(emptyList())
        private const val ITEM_BYTES = Long.SIZE_BYTES + 3

        internal fun read(buffer: ByteBuffer, allowEmpty: Boolean = false): ArsenalLoadout {
            val count = buffer.get().toInt()
            if (allowEmpty && count == 0) return EMPTY
            require(count in 1..ArsenalSlot.entries.size && buffer.remaining() >= count * ITEM_BYTES)
            val items = List(count) {
                val id = buffer.long
                val archetype = buffer.get().toInt()
                val rarity = buffer.get().toInt()
                ArsenalItem(
                    id,
                    requireNotNull(ArsenalArchetype.entries.firstOrNull { it.id == archetype }),
                    requireNotNull(ArsenalRarity.entries.firstOrNull { it.id == rarity }),
                    buffer.get().toInt(),
                )
            }
            require(items.distinctBy { it.slot }.size == count && items.distinctBy { it.id }.size == count)
            return ArsenalLoadout(items)
        }
    }
}

@ConsistentCopyVisibility
data class ArsenalFusionQuote internal constructor(
    val materials: List<Long>,
    val output: ArsenalItem,
    val consumesHigherRarity: Boolean,
    val gold: Int,
)

@ConsistentCopyVisibility
data class ArsenalInventory internal constructor(
    val items: Map<Long, ArsenalItem> = emptyMap(),
    val favorites: Set<Long> = emptySet(),
    val presets: List<ArsenalPreset> = List(PRESET_COUNT) { ArsenalPreset("Preset ${it + 1}", emptyMap()) },
    val activePreset: Int = 0,
    val lastDailyCrate: Long = -1,
    internal val nextId: Long = 1,
    val claimedChallenges: Set<ArsenalChallenge> = emptySet(),
    internal val marketDay: Long = -1,
    internal val marketEquipmentMask: Int = 0,
    internal val marketRotation: ArsenalGearRotation? = null,
) {
    fun filtered(slot: ArsenalSlot? = null, favoriteOnly: Boolean = false): List<ArsenalItem> =
        items.values.filter { (slot == null || it.slot == slot) && (!favoriteOnly || it.id in favorites) }

    fun snapshot(preset: Int = activePreset): ArsenalLoadout =
        ArsenalLoadout(ArsenalSlot.entries.mapNotNull { slot -> presets[preset][slot]?.let(items::getValue) })

    fun isProtected(itemId: Long): Boolean =
        itemId in favorites || presets.any { itemId in it.slots.values }

    internal fun canAddItems(amount: Int): Boolean =
        amount > 0 && amount <= MAX_ITEMS - items.size && nextId <= Long.MAX_VALUE - amount

    internal val canAddItem get() = canAddItems(1)

    fun canClaimDailyCrate(day: Long): Boolean = day > lastDailyCrate && canAddItem

    fun canClaimChallenge(challenge: ArsenalChallenge, progress: ArsenalChallengeProgress): Boolean =
        canAddItem && challenge !in claimedChallenges && progress.reached(challenge)

    fun fusionQuote(itemIds: Collection<Long>): ArsenalFusionQuote? {
        if (itemIds.size != 2 || nextId == Long.MAX_VALUE) return null
        val materials = itemIds.sorted()
        if (materials[0] == materials[1] || materials.any(::isProtected)) return null
        val inputs = materials.map { items[it] ?: return null }
        val rarity = inputs.minBy { it.rarity.id }.rarity.higher()
        val seed = materials.fold(FUSION_SEED) { mixed, id -> Rng(mixed xor id).nextLong() }
        val output = ArsenalCatalog.generate(nextId, seed, rarity = rarity)
        return ArsenalFusionQuote(materials, output, inputs.any { it.rarity.id > rarity.id },
            FUSION_GOLD_BASE + FUSION_GOLD_PER_GRADE * rarity.id)
    }

    companion object {
        const val PRESET_COUNT = 3
        internal const val MAX_ITEMS = 4096
        private const val FUSION_SEED = 0x54455353454C324CL
        private const val FUSION_GOLD_BASE = 100
        private const val FUSION_GOLD_PER_GRADE = 50
    }
}
