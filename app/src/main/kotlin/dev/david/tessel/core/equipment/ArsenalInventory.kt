package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.DepotCurrency
import java.nio.ByteBuffer

@ConsistentCopyVisibility
data class ArsenalPreset internal constructor(val name: String, val slots: Map<ArsenalSlot, Long>) {
    operator fun get(slot: ArsenalSlot): Long? = slots[slot]
}

/** Captures the actual items rather than references that can change after the campaign begins. */
@ConsistentCopyVisibility
data class ArsenalLoadout internal constructor(val items: List<ArsenalItem>) {
    fun bonus(stat: ArsenalStat, frame: TankEvolution): Int = items.sumOf { it.bonus(stat, frame) }

    /** The highest roll counts in full; repeated rolls on any item contribute at the configured reduced weight. */
    internal fun balancedBonus(stat: ArsenalStat, frame: TankEvolution): Float {
        var strongest = 0
        var total = 0
        for (item in items) {
            if (item.broken) continue
            for (modifier in item.modifiers) {
                val value = modifier.bonus(stat, frame)
                strongest = maxOf(strongest, value)
                total += value
            }
            for (passive in item.archetype.innatePassives) {
                val value = passive.bonus(stat, frame)
                strongest = maxOf(strongest, value)
                total += value
            }
        }
        return stat.stack(strongest, total)
    }

    fun availableSlots(): List<ArsenalSlot> =
        ArsenalSlot.available(items.firstOrNull { it.slot == ArsenalSlot.BODY }?.rarity)

    internal fun coopBytes(): Int = bytes(withPalette = true, withForge = true, universal = true)

    internal fun writeCoop(buffer: ByteBuffer) {
        write(buffer, withPalette = true, withForge = true, universal = true)
    }

    internal fun bytes(withPalette: Boolean, withForge: Boolean, universal: Boolean): Int = 1 + items.sumOf { item ->
        ITEM_BYTES + appearanceBytes(withPalette, universal) + (if (withForge) ArsenalForgeCodec.bytes(item) else 0)
    }

    internal fun write(buffer: ByteBuffer, withPalette: Boolean, withForge: Boolean, universal: Boolean) {
        buffer.put(items.size.toByte())
        for (item in items) {
            buffer.putLong(item.id).put(item.archetype.id.toByte()).put(item.rarity.id.toByte()).put(item.percent.toByte())
            if (universal) {
                buffer.putShort((item.paletteId ?: ArsenalForgeCodec.ABSENT_VISUAL_ID).toShort())
                buffer.putShort(ArsenalVisualWord.encode(item).toShort())
            } else if (withPalette) buffer.put((item.paletteId ?: -1).toByte())
            if (withForge) buffer.put(ArsenalForgeCodec.encode(item))
        }
    }

    companion object {
        val EMPTY = ArsenalLoadout(emptyList())
        private const val ITEM_BYTES = Long.SIZE_BYTES + 3
        private fun appearanceBytes(withPalette: Boolean, universal: Boolean) =
            if (universal) 2 * Short.SIZE_BYTES else if (withPalette) 1 else 0
        private fun readVisualId(buffer: ByteBuffer) =
            (buffer.short.toInt() and 0xffff).takeUnless { it == ArsenalForgeCodec.ABSENT_VISUAL_ID }

        internal fun readCoop(buffer: ByteBuffer): ArsenalLoadout =
            read(buffer, allowEmpty = true, allowExtras = true, withPalette = true, withForge = true, universal = true)

        internal fun read(
            buffer: ByteBuffer,
            allowEmpty: Boolean = false,
            allowExtras: Boolean = false,
            withPalette: Boolean = false,
            withForge: Boolean = false,
            universal: Boolean = false,
        ): ArsenalLoadout {
            val count = buffer.get().toInt()
            if (allowEmpty && count == 0) return EMPTY
            val known = if (allowExtras) ArsenalSlot.entries else ArsenalSlot.base
            require(count in 1..known.size && buffer.remaining() >= count * (ITEM_BYTES + appearanceBytes(withPalette, universal)))
            val items = List(count) {
                val id = buffer.long
                val archetype = buffer.get().toInt()
                val rarity = buffer.get().toInt()
                val type = requireNotNull(ArsenalArchetype.entries.firstOrNull { it.id == archetype })
                require(type.slot in known)
                val grade = requireNotNull(ArsenalRarity.entries.firstOrNull { it.id == rarity })
                val percent = buffer.get().toInt()
                val palette = when {
                    universal -> readVisualId(buffer)
                    withPalette -> buffer.get().toInt().takeUnless { it == -1 }
                    else -> null
                }
                val visual = if (universal) buffer.short.toInt() and 0xffff else ArsenalForgeCodec.ABSENT_VISUAL_ID
                val shiny = ArsenalVisualWord.shiny(visual,grade,type.slot)
                val item = ArsenalItem(
                    id,
                    type,
                    grade,percent,palette,
                    visualId = ArsenalVisualWord.geometry(visual,shiny),
                    shiny = shiny,
                )
                val loaded = if (withForge) ArsenalForgeCodec.read(buffer, item) else item
                if (universal) loaded else ArsenalCatalog.migrateLegacyEffect(loaded)
            }
            require(items.distinctBy { it.slot }.size == count && items.distinctBy { it.id }.size == count)
            return ArsenalLoadout(items).also { loadout ->
                val usable = loadout.availableSlots()
                require(items.all { it.slot in usable && !it.broken })
            }
        }
    }
}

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
    internal val crateReceipt: ArsenalCrateReceipt? = null,
    internal val competitiveReceipts: Set<Long> = emptySet(),
) {
    fun filtered(slot: ArsenalSlot? = null, favoriteOnly: Boolean = false): List<ArsenalItem> =
        items.values.filter { (slot == null || it.slot == slot) && (!favoriteOnly || it.id in favorites) }

    fun availableSlots(preset: Int = activePreset): List<ArsenalSlot> =
        presets.getOrNull(preset)?.let(::availableFor).orEmpty()

    fun snapshot(preset: Int = activePreset): ArsenalLoadout = loadout(presets[preset])

    fun draftLoadout(preset: Int, slot: ArsenalSlot, itemId: Long?): ArsenalLoadout? =
        equippedPreset(preset, slot, itemId)?.let(::loadout)

    internal fun equippedPreset(preset: Int, slot: ArsenalSlot, itemId: Long?): ArsenalPreset? {
        val current = presets.getOrNull(preset) ?: return null
        val item = itemId?.let(items::get)
        if (itemId != null && (slot !in availableFor(current) || item == null || item.slot != slot || item.broken)) return null
        if (itemId == null && slot !in savedSlots(current)) return null
        val slots = if (itemId == null) current.slots - slot else current.slots + (slot to itemId)
        return usablePreset(current.copy(slots = slots))
    }

    internal fun usablePreset(preset: ArsenalPreset): ArsenalPreset {
        val usable = savedSlots(preset)
        return preset.copy(slots = preset.slots.filterKeys { it in usable })
    }

    private fun loadout(preset: ArsenalPreset): ArsenalLoadout = ArsenalLoadout(
        availableFor(preset).mapNotNull { slot -> preset[slot]?.let(items::getValue)?.takeUnless(ArsenalItem::broken) },
    )

    private fun availableFor(preset: ArsenalPreset): List<ArsenalSlot> =
        ArsenalSlot.available(preset[ArsenalSlot.BODY]?.let(items::get)?.takeUnless(ArsenalItem::broken)?.rarity)

    private fun savedSlots(preset: ArsenalPreset): List<ArsenalSlot> =
        ArsenalSlot.available(preset[ArsenalSlot.BODY]?.let(items::get)?.rarity)

    internal fun migrateBrokenGear(): ArsenalInventory = if (items.values.none(ArsenalItem::broken)) this
    else copy(items = items.mapValues { (_, item) -> if (item.broken) item.copy(broken = false) else item })

    internal fun removeItems(ids: Set<Long>): ArsenalInventory {
        val remaining = items - ids
        val next = copy(items = remaining, favorites = favorites - ids,
            crateReceipt = crateReceipt?.takeIf { it.resolve(remaining) != null })
        return next.copy(presets = presets.map { preset ->
            next.usablePreset(preset.copy(slots = preset.slots.filterValues { it !in ids }))
        })
    }

    fun isProtected(itemId: Long): Boolean =
        itemId in favorites || presets.any { itemId in it.slots.values }

    internal fun canAddItems(amount: Int): Boolean =
        amount > 0 && amount <= Int.MAX_VALUE - items.size && nextId <= Long.MAX_VALUE - amount

    internal val canAddItem get() = canAddItems(1)

    fun canClaimDailyCrate(day: Long): Boolean = day > lastDailyCrate && canAddItem

    fun canClaimChallenge(challenge: ArsenalChallenge, progress: ArsenalChallengeProgress): Boolean =
        canAddItem && challenge !in claimedChallenges && progress.reached(challenge)

    companion object {
        const val PRESET_COUNT = 3
        internal const val MAX_ITEMS = Int.MAX_VALUE
    }
}

internal data class ArsenalCrateReceipt(val currency: DepotCurrency, val firstId: Long, val count: Int) {
    init { require(count == 1 || count == 10); require(firstId in 1..Long.MAX_VALUE - count) }

    fun resolve(items: Map<Long, ArsenalItem>): List<ArsenalItem>? =
        List(count) { items[firstId + it] ?: return null }
}
