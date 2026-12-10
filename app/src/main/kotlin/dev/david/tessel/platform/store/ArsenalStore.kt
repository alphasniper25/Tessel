package dev.david.tessel.platform.store

import dev.david.tessel.core.equipment.ArsenalFile
import dev.david.tessel.core.equipment.ArsenalMarket
import dev.david.tessel.core.equipment.ArsenalMarketOffer
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
import dev.david.tessel.core.equipment.ArsenalFusionQuote
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalPreset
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

/** Existing inventories are imported into the wallet ledger for atomic Gold purchases. */
class ArsenalStore private constructor(
    private val file: File?,
    private val account: LedgerStore?,
    initial: ArsenalInventory?,
) {
    constructor(file: File, account: LedgerStore? = null) : this(file, account, null)

    /** A disposable preview never reads or writes a player profile. */
    internal constructor(initial: ArsenalInventory) : this(null, null, initial)

    /** A damaged or newer file remains intact and blocks writes. */
    val available: Boolean
    private val inventory: MutableStateFlow<ArsenalInventory>
    val state: StateFlow<ArsenalInventory>

    init {
        val existing = account?.state?.value?.arsenalInventory
        val legacy = existing ?: initial ?: load(requireNotNull(file))
        val loaded = if (account == null || existing != null) legacy else {
            legacy?.takeIf { account.adoptArsenal(it) }?.let { account.state.value.arsenalInventory }
        }
        available = loaded != null
        inventory = MutableStateFlow(loaded ?: legacy ?: ArsenalInventory())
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
        val recorded = account?.state?.value?.let(ArsenalChallengeProgress::fromLedger) ?: progress
        if (!current.canClaimChallenge(challenge, recorded)) return null
        val item = ArsenalCatalog.generate(current.nextId, CHALLENGE_SEED xor challenge.id.toLong(), rarity = challenge.reward)
        val next = current.copy(
            items = current.items + (item.id to item),
            nextId = item.id + 1,
            claimedChallenges = current.claimedChallenges + challenge,
        )
        return item.takeIf { persist(next) }
    }

    fun market(day: Long): List<ArsenalMarketOffer> =
        if (available) account?.state?.value?.arsenalInventory?.let { ArsenalMarket.offers(it, day) }.orEmpty()
        else emptyList()

    @Synchronized
    fun checkout(offer: ArsenalMarketOffer, day: Long): ArsenalItem? {
        if (account == null || offer.day != day) return null
        val current = inventory.value
        if (offer !in ArsenalMarket.offers(current, day)) return null
        val item = ArsenalMarket.item(offer, current.nextId)
        val bits = if (day == current.marketDay) current.marketEquipmentMask else 0
        val purchased = offer.preview?.slot?.let { bits or (1 shl it.ordinal) } ?: bits
        val next = current.copy(items = current.items + (item.id to item), nextId = item.id + 1,
            marketDay = day, marketEquipmentMask = purchased)
        return item.takeIf { persist(next, offer.gold) }
    }

    private fun ArsenalInventory.withPreset(index: Int, preset: ArsenalPreset): ArsenalInventory {
        val edited = presets.toMutableList()
        edited[index] = preset
        return copy(presets = edited.toList())
    }

    private fun load(source: File): ArsenalInventory? = try {
        if (!source.exists()) ArsenalInventory()
        else if (!source.isFile || source.length() !in 1..ArsenalFile.MAX_FILE_BYTES.toLong()) null
        else DataInputStream(source.inputStream().buffered()).use(ArsenalFile::read)
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun persist(next: ArsenalInventory, gold: Int = 0): Boolean {
        if (!available) return false
        if (next == inventory.value) return true
        if (account != null) {
            if (!account.replaceArsenal(inventory.value, next, gold)) return false
            inventory.value = next
            return true
        }
        if (file == null) {
            inventory.value = next
            return true
        }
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
        private const val DAILY_SEED = 0x54455353454C3244L
        private const val CHALLENGE_SEED = 0x54455353454C3243L
    }
}
