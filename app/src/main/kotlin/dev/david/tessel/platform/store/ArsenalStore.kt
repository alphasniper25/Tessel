package dev.david.tessel.platform.store

import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
import dev.david.tessel.core.equipment.ArsenalFusionQuote
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalPreset
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Equipment uses a separate account file so existing ledgers and checkpoints retain their formats. */
class ArsenalStore(private val file: File) {
    /** A damaged or newer file remains intact and blocks writes. */
    val available: Boolean
    private val inventory: MutableStateFlow<ArsenalInventory>
    val state: StateFlow<ArsenalInventory>

    init {
        val loaded = load()
        available = loaded != null
        inventory = MutableStateFlow(loaded ?: ArsenalInventory())
        state = inventory.asStateFlow()
    }

    @Synchronized
    fun selectPreset(index: Int): Boolean {
        val current = inventory.value
        if (index !in current.presets.indices) return false
        return persist(current.copy(activePreset = index))
    }

    @Synchronized
    fun renamePreset(index: Int, name: String): Boolean {
        val current = inventory.value
        val preset = current.presets.getOrNull(index) ?: return false
        val title = displayName(name, preset.name)
        return persist(current.withPreset(index, preset.copy(name = title)))
    }

    @Synchronized
    fun equip(preset: Int, slot: ArsenalSlot, itemId: Long?): Boolean {
        val current = inventory.value
        val target = current.presets.getOrNull(preset) ?: return false
        if (itemId != null && current.items[itemId]?.slot != slot) return false
        val slots = if (itemId == null) target.slots - slot else target.slots + (slot to itemId)
        return persist(current.withPreset(preset, target.copy(slots = slots)))
    }

    @Synchronized
    fun setFavorite(itemId: Long, favorite: Boolean): Boolean {
        val current = inventory.value
        if (itemId !in current.items) return false
        val favorites = if (favorite) current.favorites + itemId else current.favorites - itemId
        return persist(current.copy(favorites = favorites))
    }

    fun fusionQuote(itemIds: Collection<Long>): ArsenalFusionQuote? = inventory.value.fusionQuote(itemIds)

    /** Recheck the current materials under the same lock as the durable replacement. */
    @Synchronized
    fun fuse(quote: ArsenalFusionQuote): ArsenalItem? {
        val current = inventory.value
        val updated = current.fusionQuote(quote.materials) ?: return null
        if (updated != quote) return null
        val item = updated.output
        val next = current.copy(items = (current.items - updated.materials.toSet()) + (item.id to item), nextId = item.id + 1)
        return item.takeIf { persist(next) }
    }

    /** Day numbers are UTC epoch days supplied by the normal Rewards/Depot entry point. */
    @Synchronized
    fun claimDailyCrate(day: Long): ArsenalItem? {
        val current = inventory.value
        if (!current.canClaimDailyCrate(day)) return null
        val item = ArsenalCatalog.generate(current.nextId, day xor DAILY_SEED)
        val next = current.copy(items = current.items + (item.id to item), nextId = item.id + 1, lastDailyCrate = day)
        return item.takeIf { persist(next) }
    }

    @Synchronized
    fun claimChallenge(challenge: ArsenalChallenge, progress: ArsenalChallengeProgress): ArsenalItem? {
        val current = inventory.value
        if (!current.canClaimChallenge(challenge, progress)) return null
        val item = ArsenalCatalog.generate(current.nextId, CHALLENGE_SEED xor challenge.id.toLong(), rarity = challenge.reward)
        val next = current.copy(
            items = current.items + (item.id to item),
            nextId = item.id + 1,
            claimedChallenges = current.claimedChallenges + challenge,
        )
        return item.takeIf { persist(next) }
    }

    private fun ArsenalInventory.withPreset(index: Int, preset: ArsenalPreset): ArsenalInventory {
        val edited = presets.toMutableList()
        edited[index] = preset
        return copy(presets = edited.toList())
    }

    private fun load(): ArsenalInventory? = try {
        if (!file.exists()) ArsenalInventory()
        else if (!file.isFile || file.length() !in 1..MAX_FILE_BYTES.toLong()) null
        else DataInputStream(file.inputStream().buffered()).use(ArsenalFile::read)
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun persist(next: ArsenalInventory): Boolean {
        if (!available) return false
        if (next == inventory.value) return true
        try {
            val directory = requireNotNull(file.absoluteFile.parentFile).toPath()
            Files.createDirectories(directory)
            val pending = Files.createTempFile(directory, "arsenal-", ".new")
            try {
                FileOutputStream(pending.toFile()).use { stream ->
                    val out = DataOutputStream(stream.buffered())
                    ArsenalFile.write(out, next)
                    out.flush()
                    stream.fd.sync()
                }
                Files.move(pending, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                runCatching { Files.deleteIfExists(pending) }
            }
        } catch (_: IOException) {
            return false
        }
        inventory.value = next
        return true
    }

    companion object {
        private const val MAX_FILE_BYTES = 128 * 1024
        private const val DAILY_SEED = 0x54455353454C3244L
        private const val CHALLENGE_SEED = 0x54455353454C3243L
    }
}

private object ArsenalFile {
    private const val MAGIC = 0x54534152
    private const val FORMAT = 2
    private val archetypes = ArsenalArchetype.entries.associateBy { it.id }
    private val rarities = ArsenalRarity.entries.associateBy { it.id }

    fun write(out: DataOutputStream, inventory: ArsenalInventory) {
        out.writeInt(MAGIC)
        out.writeByte(FORMAT)
        out.writeLong(inventory.nextId)
        out.writeLong(inventory.lastDailyCrate)
        out.writeShort(inventory.items.size)
        for (item in inventory.items.values) {
            out.writeLong(item.id)
            out.writeByte(item.archetype.id)
            out.writeByte(item.rarity.id)
            out.writeByte(item.percent)
            out.writeBoolean(item.id in inventory.favorites)
        }
        out.writeByte(inventory.activePreset)
        for (preset in inventory.presets) {
            out.writeUTF(preset.name)
            for (slot in ArsenalSlot.entries) out.writeLong(preset[slot] ?: 0L)
        }
        out.writeByte(inventory.claimedChallenges.fold(0) { mask, challenge -> mask or challenge.bit })
    }

    fun read(input: DataInputStream): ArsenalInventory {
        require(input.readInt() == MAGIC)
        val format = input.readUnsignedByte().also { require(it in 1..FORMAT) }
        val nextId = input.readLong().also { require(it > 0) }
        val daily = input.readLong().also { require(it >= -1) }
        val count = input.readUnsignedShort().also { require(it <= ArsenalInventory.MAX_ITEMS) }
        val items = LinkedHashMap<Long, ArsenalItem>(count)
        val favorites = mutableSetOf<Long>()
        repeat(count) {
            val id = input.readLong()
            require(id in 1 until nextId && id !in items)
            val type = requireNotNull(archetypes[input.readUnsignedByte()])
            val grade = requireNotNull(rarities[input.readUnsignedByte()])
            items[id] = ArsenalItem(id, type, grade, input.readUnsignedByte())
            if (input.readBoolean()) favorites.add(id)
        }
        val active = input.readUnsignedByte().also { require(it < ArsenalInventory.PRESET_COUNT) }
        val presets = List(ArsenalInventory.PRESET_COUNT) {
            val name = input.readUTF()
            require(name.isNotEmpty() && displayName(name) == name)
            val slots = buildMap {
                for (slot in ArsenalSlot.entries) {
                    val id = input.readLong()
                    if (id == 0L) continue
                    require(items[id]?.slot == slot)
                    put(slot, id)
                }
            }
            ArsenalPreset(name, slots)
        }
        val claimed = if (format >= 2) {
            val mask = input.readUnsignedByte()
            val known = ArsenalChallenge.entries.fold(0) { bits, challenge -> bits or challenge.bit }
            require(mask and known.inv() == 0)
            ArsenalChallenge.entries.filterTo(mutableSetOf()) { mask and it.bit != 0 }
        } else emptySet()
        require(input.read() == -1)
        return ArsenalInventory(items.toMap(), favorites.toSet(), presets, active, daily, nextId, claimed)
    }
}
