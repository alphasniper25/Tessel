package dev.david.tessel.core.equipment

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import dev.david.tessel.core.content.DepotCurrency

internal object ArsenalFile {
    const val MAX_FILE_BYTES = 256 * 1024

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
    private val archetypes = ArsenalArchetype.entries.associateBy { it.id }
    private val rarities = ArsenalRarity.entries.associateBy { it.id }

    fun write(out: DataOutputStream, inventory: ArsenalInventory) {
        out.writeInt(MAGIC)
        val rotation = inventory.marketRotation
        val receipt = inventory.crateReceipt?.takeIf { it.resolve(inventory.items) != null }
        val withForge = receipt != null || inventory.items.values.any(ArsenalForgeCodec::requiresExtension)
        val withPalette = withForge || inventory.items.values.any { it.paletteId != null } ||
            (rotation?.soldMask ?: 0) ushr ArsenalMarket.OFFERS != 0
        val expanded = withPalette || inventory.items.values.any { it.slot !in ArsenalSlot.base }
        val format = when {
            receipt != null -> CRATE_RECEIPT_FORMAT
            withForge -> FORGE_FORMAT
            withPalette -> PALETTE_FORMAT
            expanded -> EXPANDED_FORMAT
            else -> LEGACY_FORMAT
        }
        out.writeByte(format)
        out.writeLong(inventory.nextId)
        out.writeLong(inventory.lastDailyCrate)
        out.writeShort(inventory.items.size)
        for (item in inventory.items.values) {
            out.writeLong(item.id)
            out.writeByte(item.archetype.id)
            out.writeByte(item.rarity.id)
            out.writeByte(item.percent)
            out.writeBoolean(item.id in inventory.favorites)
            if (withPalette) out.writeByte(item.paletteId ?: -1)
            if (withForge) out.write(ArsenalForgeCodec.encode(item))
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
        if (receipt != null) {
            out.writeByte(receipt.currency.ordinal)
            out.writeLong(receipt.firstId)
            out.writeByte(receipt.count)
        }
    }

    fun read(input: DataInputStream): ArsenalInventory {
        require(input.readInt() == MAGIC)
        val format = input.readUnsignedByte().also { require(it in 1..CRATE_RECEIPT_FORMAT) }
        val nextId = input.readLong().also { require(it > 0) }
        val daily = input.readLong().also { require(it >= -1) }
        val count = input.readUnsignedShort().also { require(it <= ArsenalInventory.MAX_ITEMS) }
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
            val palette = if (format >= PALETTE_FORMAT) input.readByte().toInt().takeUnless { it == -1 } else null
            val item = ArsenalItem(id, type, grade, percent, palette)
            items[id] = if (format >= FORGE_FORMAT) ArsenalForgeCodec.read(input, item) else item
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
        val receipt = if (format >= CRATE_RECEIPT_FORMAT) {
            val currency = requireNotNull(DepotCurrency.entries.getOrNull(input.readUnsignedByte()))
            ArsenalCrateReceipt(currency, input.readLong(), input.readUnsignedByte()).also {
                require(it.resolve(items) != null)
            }
        } else null
        require(input.read() == -1)
        val inventory = ArsenalInventory(items.toMap(), favorites.toSet(), presets, active, daily, nextId, claimed,
            marketDay, marketMask, marketRotation, receipt)
        return inventory.copy(presets = presets.map(inventory::usablePreset))
    }
}
