package dev.david.tessel.core.equipment

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import dev.david.tessel.core.content.DepotCurrency

internal object ArsenalFile {
    const val MAX_FILE_BYTES = 8 * 1024 * 1024

    fun encode(inventory: ArsenalInventory): ByteArray =
        ByteArrayOutputStream().also { bytes -> DataOutputStream(bytes).use { write(it, inventory) } }.toByteArray()

    fun decode(bytes: ByteArray): ArsenalInventory? {
        if (bytes.size !in 1..MAX_FILE_BYTES) return null
        return try {
            DataInputStream(ByteArrayInputStream(bytes)).use(::read)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private const val MAGIC = 0x54534152
    private const val LEGACY_FORMAT = 4
    private const val EXPANDED_FORMAT = 5
    private const val PALETTE_FORMAT = 6
    private const val FORGE_FORMAT = 7
    private const val CRATE_RECEIPT_FORMAT = 8
    private const val UNIVERSAL_FORMAT = 9
    private const val COMPETITIVE_FORMAT = 10
    private const val LARGE_INVENTORY_FORMAT = 11
    private const val LEGACY_ITEM_LIMIT = 4096
    private const val BASE_ITEM_BYTES = 12
    private const val MIN_WIDE_ITEM_BYTES = 27
    const val MAX_COMPETITIVE_RECEIPTS = 1024
    private val archetypes = ArsenalArchetype.entries.associateBy { it.id }
    private val rarities = ArsenalRarity.entries.associateBy { it.id }

    fun write(out: DataOutputStream, inventory: ArsenalInventory) {
        val large = inventory.items.size > LEGACY_ITEM_LIMIT
        if (large && inventory.items.size > MAX_FILE_BYTES / MIN_WIDE_ITEM_BYTES)
            throw IOException("Equipment storage exceeds $MAX_FILE_BYTES bytes")
        out.writeInt(MAGIC)
        val rotation = inventory.marketRotation
        val receipt = inventory.crateReceipt?.takeIf { it.resolve(inventory.items) != null }
        val competitive = inventory.competitiveReceipts.isNotEmpty()
        val universal = large || competitive || inventory.items.values.any(ArsenalForgeCodec::requiresUniversalFormat)
        val withForge = universal || receipt != null || inventory.items.values.any(ArsenalForgeCodec::requiresExtension)
        val withPalette = withForge || inventory.items.values.any { it.paletteId != null } ||
            (rotation?.soldMask ?: 0) ushr ArsenalMarket.OFFERS != 0
        val expanded = withPalette || inventory.items.values.any { it.slot !in ArsenalSlot.base }
        val format = when {
            large -> LARGE_INVENTORY_FORMAT
            competitive -> COMPETITIVE_FORMAT
            universal -> UNIVERSAL_FORMAT
            receipt != null -> CRATE_RECEIPT_FORMAT
            withForge -> FORGE_FORMAT
            withPalette -> PALETTE_FORMAT
            expanded -> EXPANDED_FORMAT
            else -> LEGACY_FORMAT
        }
        out.writeByte(format)
        out.writeLong(inventory.nextId)
        out.writeLong(inventory.lastDailyCrate)
        if (large) out.writeInt(inventory.items.size) else out.writeShort(inventory.items.size)
        for (item in inventory.items.values) {
            out.writeLong(item.id)
            out.writeByte(item.archetype.id)
            out.writeByte(item.rarity.id)
            out.writeByte(item.percent)
            out.writeBoolean(item.id in inventory.favorites)
            if (universal) {
                out.writeShort(item.paletteId ?: ArsenalForgeCodec.ABSENT_VISUAL_ID)
                out.writeShort(ArsenalVisualWord.encode(item))
            } else if (withPalette) out.writeByte(item.paletteId ?: -1)
            if (withForge) out.write(ArsenalForgeCodec.encode(item))
            if (out.size() > MAX_FILE_BYTES) throw IOException("Equipment storage exceeds $MAX_FILE_BYTES bytes")
        }
        out.writeByte(inventory.activePreset)
        for (preset in inventory.presets) {
            out.writeUTF(preset.name)
            if (expanded) {
                out.writeByte(preset.slots.size)
                for ((slot, itemId) in preset.slots.entries.sortedBy { it.key.id }) {
                    out.writeByte(slot.id)
                    out.writeLong(itemId)
                }
            } else {
                for (slot in ArsenalSlot.base) out.writeLong(preset[slot] ?: 0L)
            }
        }
        out.writeShort(inventory.claimedChallenges.fold(0) { mask, challenge -> mask or challenge.bit })
        out.writeLong(inventory.marketDay)
        out.writeByte(inventory.marketEquipmentMask)
        out.writeBoolean(rotation != null)
        if (rotation != null) {
            out.writeLong(rotation.generation)
            if (withPalette) out.writeShort(rotation.soldMask) else out.writeByte(rotation.soldMask)
            out.writeLong(rotation.elapsedAtMillis)
            out.writeLong(rotation.remainingMillis)
        }
        if (universal) out.writeBoolean(receipt != null)
        if (receipt != null) {
            out.writeByte(receipt.currency.ordinal)
            out.writeLong(receipt.firstId)
            out.writeByte(receipt.count)
        }
        if (competitive || large) {
            require(inventory.competitiveReceipts.size <= MAX_COMPETITIVE_RECEIPTS)
            out.writeShort(inventory.competitiveReceipts.size)
            inventory.competitiveReceipts.sorted().forEach(out::writeLong)
        }
        if (out.size() > MAX_FILE_BYTES) throw IOException("Equipment storage exceeds $MAX_FILE_BYTES bytes")
    }

    fun read(input: DataInputStream): ArsenalInventory {
        require(input.readInt() == MAGIC)
        val format = input.readUnsignedByte().also { require(it in 1..LARGE_INVENTORY_FORMAT) }
        val nextId = input.readLong().also { require(it > 0) }
        val daily = input.readLong().also { require(it >= -1) }
        val large = format == LARGE_INVENTORY_FORMAT
        val count = if (large) input.readInt() else input.readUnsignedShort().also { require(it <= LEGACY_ITEM_LIMIT) }
        // All callers use a byte array or a regular file. Do not allocate based on the header alone.
        val minItemBytes = if (large) MIN_WIDE_ITEM_BYTES else BASE_ITEM_BYTES
        require(count in 0..minOf(input.available(), MAX_FILE_BYTES) / minItemBytes)
        val items = LinkedHashMap<Long, ArsenalItem>(count)
        val favorites = mutableSetOf<Long>()
        repeat(count) {
            val id = input.readLong()
            require(id in 1 until nextId && id !in items)
            val type = requireNotNull(archetypes[input.readUnsignedByte()])
            require(format >= EXPANDED_FORMAT || type.slot in ArsenalSlot.base)
            val grade = requireNotNull(rarities[input.readUnsignedByte()])
            val percent = input.readUnsignedByte()
            if (input.readBoolean()) favorites.add(id)
            val universal = format >= UNIVERSAL_FORMAT
            val palette = when {
                universal -> input.readUnsignedShort().takeUnless { it == ArsenalForgeCodec.ABSENT_VISUAL_ID }
                format >= PALETTE_FORMAT -> input.readByte().toInt().takeUnless { it == -1 }
                else -> null
            }
            val visual = if (universal) input.readUnsignedShort() else ArsenalForgeCodec.ABSENT_VISUAL_ID
            val shiny = ArsenalVisualWord.shiny(visual,grade,type.slot)
            val base = ArsenalItem(id,type,grade,percent,palette,visualId=ArsenalVisualWord.geometry(visual,shiny),shiny=shiny)
            val item = if (format >= FORGE_FORMAT) ArsenalForgeCodec.read(input, base) else base
            items[id] = if (universal) item else ArsenalCatalog.migrateLegacyEffect(item)
        }
        val active = input.readUnsignedByte().also { require(it < ArsenalInventory.PRESET_COUNT) }
        val presets = List(ArsenalInventory.PRESET_COUNT) {
            val name = input.readUTF()
            require(name.isNotBlank() && name == name.trim() && name.codePointCount(0, name.length) <= 28 &&
                name.codePoints().noneMatch { Character.isISOControl(it) || Character.getType(it) == Character.FORMAT.toInt() })
            val slots = buildMap {
                if (format >= EXPANDED_FORMAT) {
                    val equipped = input.readUnsignedByte().also { require(it <= ArsenalSlot.entries.size) }
                    repeat(equipped) {
                        val slot = requireNotNull(ArsenalSlot.fromId(input.readUnsignedByte()))
                        val id = input.readLong()
                        require(items[id]?.slot == slot && !containsKey(slot))
                        put(slot, id)
                    }
                } else {
                    for (slot in ArsenalSlot.base) {
                        val id = input.readLong()
                        if (id == 0L) continue
                        require(items[id]?.slot == slot)
                        put(slot, id)
                    }
                }
            }
            ArsenalPreset(name, slots)
        }
        val claimed = if (format >= 2) {
            val mask = if (format >= 3) input.readUnsignedShort() else input.readUnsignedByte()
            val known = ArsenalChallenge.entries.fold(0) { bits, challenge -> bits or challenge.bit }
            require(mask and known.inv() == 0)
            ArsenalChallenge.entries.filterTo(mutableSetOf()) { mask and it.bit != 0 }
        } else emptySet()
        val marketDay = if (format >= 3) input.readLong().also { require(it >= -1) } else -1
        val marketMask = if (format >= 3) input.readUnsignedByte().also {
            require(it ushr ArsenalSlot.base.size == 0 && (marketDay >= 0 || it == 0))
        } else 0
        val marketRotation = if (format >= 4 && input.readBoolean()) {
            require(marketDay == -1L && marketMask == 0)
            val generation = input.readLong()
            val sold = if (format >= PALETTE_FORMAT) input.readUnsignedShort() else input.readUnsignedByte()
            ArsenalGearRotation(generation, sold, input.readLong(), input.readLong())
        } else null
        val receipt = if (format == CRATE_RECEIPT_FORMAT || format >= UNIVERSAL_FORMAT && input.readBoolean()) {
            val currency = requireNotNull(DepotCurrency.entries.getOrNull(input.readUnsignedByte()))
            ArsenalCrateReceipt(currency, input.readLong(), input.readUnsignedByte()).also {
                require(it.resolve(items) != null)
            }
        } else null
        val competitiveReceipts = if (format >= COMPETITIVE_FORMAT) {
            val minimum = if (large) 0 else 1
            val size = input.readUnsignedShort().also { require(it in minimum..MAX_COMPETITIVE_RECEIPTS) }
            buildSet { repeat(size) { require(add(input.readLong())) } }
        } else emptySet()
        require(input.read() == -1)
        val inventory = ArsenalInventory(items, favorites, presets, active, daily, nextId, claimed,
            marketDay, marketMask, marketRotation, receipt, competitiveReceipts)
        return inventory.copy(presets = presets.map(inventory::usablePreset))
    }
}
