package dev.david.tessel.platform.store

import android.os.SystemClock
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalBulkDismantleQuote
import dev.david.tessel.core.equipment.ArsenalFile
import dev.david.tessel.core.equipment.ArsenalForge
import dev.david.tessel.core.equipment.ArsenalForgeAction
import dev.david.tessel.core.equipment.ArsenalForgeQuote
import dev.david.tessel.core.equipment.ArsenalForgeResult
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalMarket
import dev.david.tessel.core.equipment.ArsenalMarketOffer
import dev.david.tessel.core.equipment.ArsenalMarketView
import dev.david.tessel.core.equipment.ArsenalCrateOffer
import dev.david.tessel.core.equipment.ArsenalCrateReceipt
import dev.david.tessel.core.equipment.ArsenalRefreshQuote
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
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
import java.util.concurrent.TimeUnit

/** Existing inventories are imported into the wallet ledger for atomic account-currency purchases. */
class ArsenalStore private constructor(
    private val file: File?,
    private val account: LedgerStore?,
    initial: ArsenalInventory?,
    private val wallMillis: () -> Long,
    private val elapsedMillis: () -> Long,
) {
    constructor(file: File, account: LedgerStore? = null) :
        this(file, account, null, System::currentTimeMillis, ::platformElapsed)

    internal constructor(file: File, account: LedgerStore, wallMillis: () -> Long, elapsedMillis: () -> Long) :
        this(file, account, null, wallMillis, elapsedMillis)

    /** A disposable preview never reads or writes a player profile. */
    internal constructor(initial: ArsenalInventory) :
        this(null, null, initial, System::currentTimeMillis, ::platformElapsed)

    /** A damaged or newer file remains intact and blocks writes. */
    val available: Boolean
    private val inventory: MutableStateFlow<ArsenalInventory>
    val state: StateFlow<ArsenalInventory>
    private val sandbox get() = account == null && file == null

    init {
        val existing = account?.state?.value?.arsenalInventory
        val legacy = existing ?: initial ?: load(requireNotNull(file))
        val loaded = if (account == null) legacy?.migrateBrokenGear() else if (legacy == null) null else {
            val prepared = ArsenalMarket.prepare(legacy.migrateBrokenGear(), wallMillis(), elapsedMillis())
            when {
                existing == null -> prepared.takeIf(account::adoptArsenal)?.let { account.state.value.arsenalInventory }
                prepared == existing -> existing
                account.replaceArsenal(existing, prepared, 0) -> prepared
                else -> existing?.takeUnless { it.items.values.any(ArsenalItem::broken) }
            }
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
        val target = current.equippedPreset(preset, slot, itemId) ?: return false
        return persist(current.withPreset(preset, target))
    }

    @Synchronized
    fun setFavorite(itemId: Long, favorite: Boolean): Boolean {
        val current = inventory.value
        if (itemId !in current.items) return false
        val favorites = if (favorite) current.favorites + itemId else current.favorites - itemId
        return persist(current.copy(favorites = favorites))
    }

    fun forgeQuote(itemId: Long, action: ArsenalForgeAction): ArsenalForgeQuote? =
        ArsenalForge.quote(inventory.value, itemId, action, account?.state?.value?.canEarnAccountRewards ?: true)

    @Synchronized
    fun forge(quote: ArsenalForgeQuote): ArsenalForgeResult? {
        val current = inventory.value
        val confirmed = forgeQuote(quote.item.id, quote.action) ?: return null
        if (confirmed != quote) return null
        val result = ArsenalForge.commit(confirmed) ?: return null
        val next = if (result.item != null) current.replacing(result.item)
            else current.removeItems(setOf(quote.item.id))
        if (!persist(next, quote.gold, quote.gems, goldReward = quote.goldReward,
                gemReward = quote.gemReward, requiresHome = true, testMutationId = result.item?.id)) return null
        return result.copy(item = inventory.value.items[quote.item.id])
    }

    fun bulkDismantleQuote(): ArsenalBulkDismantleQuote =
        ArsenalForge.bulkDismantleQuote(inventory.value, account?.state?.value?.canEarnAccountRewards ?: true)

    @Synchronized
    fun dismantleUnprotected(quote: ArsenalBulkDismantleQuote): Boolean {
        if (quote.count == 0 || quote != bulkDismantleQuote()) return false
        val next = inventory.value.removeItems(quote.items.mapTo(mutableSetOf(), ArsenalItem::id))
        return persist(next, goldReward = quote.gold, gemReward = quote.gems, requiresHome = true)
    }

    @Synchronized
    fun setModifierLocked(itemId: Long, index: Int, locked: Boolean): Boolean {
        val current = inventory.value
        val item = current.items[itemId] ?: return false
        val edited = ArsenalForge.setLocked(item, index, locked) ?: return false
        return persist(current.replacing(edited), requiresHome = true)
    }

    @Synchronized
    fun unlockAllModifiers(itemId: Long): Boolean {
        val current = inventory.value
        val item = current.items[itemId] ?: return false
        val edited = ArsenalForge.unlockAll(item) ?: return false
        return persist(current.replacing(edited), requiresHome = true)
    }

    @Synchronized
    fun configureForgeTestItem(itemId: Long, durability: Int, broken: Boolean): Boolean {
        if (!sandbox) return false
        val current = inventory.value
        val item = current.items[itemId] ?: return false
        if (durability !in 0..item.rarity.forgeDurability ||
            item.forgeRevision == Long.MAX_VALUE) return false
        return persist(current.replacing(item.copy(durability = if (broken) 0 else durability,
            broken = broken, forgeRevision = item.forgeRevision + 1, testOnly = true)))
    }

    @Synchronized
    fun generateForgeTestItem(
        slot: ArsenalSlot?,
        rarity: ArsenalRarity?,
        modifierCount: Int? = null,
        maxValues: Boolean = false,
    ): ArsenalItem? {
        val current = inventory.value
        if (!sandbox || !current.canAddItem) return null
        val item = ArsenalCatalog.generate(current.nextId, current.nextId xor FORGE_TEST_SEED, slot, rarity,
            modifierCount, maxValues).copy(testOnly = true)
        return item.takeIf { persist(current.replacing(item).copy(nextId = current.nextId + 1)) }
    }

    private fun ArsenalInventory.replacing(item: ArsenalItem) = copy(items = items + (item.id to item))

    @Synchronized
    fun claimDailyCrate(day: Long): ArsenalItem? {
        val current = inventory.value
        if (!current.canClaimDailyCrate(day)) return null
        val item = ArsenalCatalog.generate(current.nextId, day xor DAILY_SEED)
        val next = current.copy(items = current.items + (item.id to item), nextId = item.id + 1, lastDailyCrate = day)
        return item.takeIf { persist(next, reward = true) }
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
        return item.takeIf { persist(next, reward = true) }
    }

    fun marketView(nowMillis: Long): ArsenalMarketView {
        val current = marketAt(inventory.value, nowMillis)
        return ArsenalMarket.view(current, requireNotNull(current.marketRotation), nowMillis)
    }

    private fun marketAt(current: ArsenalInventory, nowMillis: Long): ArsenalInventory {
        val now = elapsedMillis()
        val prepared = ArsenalMarket.prepare(current, nowMillis, now)
        val rotation = ArsenalMarket.advance(requireNotNull(prepared.marketRotation), now)
        return prepared.copy(marketRotation = rotation)
    }

    @Synchronized
    fun checkoutGear(offer: ArsenalMarketOffer, nowMillis: Long): ArsenalItem? {
        if (account == null || offer.sold || !offer.canFit) return null
        val current = marketAt(inventory.value, nowMillis)
        val rotation = requireNotNull(current.marketRotation)
        val view = ArsenalMarket.view(current, rotation, nowMillis)
        if (offer !in view.offers && offer !in view.featured) return null
        val item = ArsenalMarket.item(offer, current.nextId)
        val next = current.copy(
            items = current.items + (item.id to item),
            nextId = item.id + 1,
            marketRotation = rotation.copy(soldMask = rotation.soldMask or (1 shl offer.productId)),
        )
        return if (persist(next, gold = offer.gold)) inventory.value.items[item.id] else null
    }

    /**
     * Durable grant boundary for a future authenticated claim. The staging client never calls it.
     * The reward and its replay receipt must be written in the same wallet transaction.
     */
    @Synchronized
    internal fun applyCompetitiveCrates(
        receipt: CompetitiveCrateReceipt,
        activePlayerId: String,
        developerMode: Boolean,
    ): Boolean {
        if (account == null || developerMode || receipt.verification != "verified" ||
            receipt.playerId != activePlayerId || !competitivePlayerId.matches(activePlayerId)) return false
        val id = receipt.entitlementId.removePrefix("RWD-")
        if (id.length != 16 || "RWD-$id" != receipt.entitlementId || id.any { it !in "0123456789abcdef" }) return false
        val key = id.toULong(16).toLong()
        if (receipt.standard !in 0..10 || receipt.premium !in 0..10) return false
        val current = inventory.value
        if (key in current.competitiveReceipts) return true
        val count = receipt.standard + receipt.premium
        if (count !in 1..10 || current.competitiveReceipts.size >= ArsenalFile.MAX_COMPETITIVE_RECEIPTS ||
            !current.canAddItems(count)) return false
        val items = List(count) { index ->
            val currency = if (index < receipt.standard) DepotCurrency.GOLD else DepotCurrency.GEMS
            ArsenalMarket.crateItem(current.nextId + index, currency)
        }
        return persist(current.copy(items = current.items + items.associateBy { it.id },
            nextId = current.nextId + count, competitiveReceipts = current.competitiveReceipts + key),
            reward = true, requiresHome = true)
    }

    @Synchronized
    internal fun openDeveloperCrateBatch(
        quantity: Int, currency: DepotCurrency, category: ArsenalSlot?,
    ): List<ArsenalItem>? {
        if (account == null || quantity !in 1..DEVELOPER_BATCH || (category != null && category !in ArsenalSlot.base)) return null
        val current = inventory.value
        val count = minOf(quantity, ArsenalInventory.MAX_ITEMS - current.items.size,
            (Long.MAX_VALUE - current.nextId).coerceAtMost(DEVELOPER_BATCH.toLong()).toInt())
        if (count < 1) return emptyList()
        return generateDeveloperCrates(count, currency, category)
    }

    /** A custom request grants all rewards in one wallet commit, or leaves inventory unchanged. */
    @Synchronized
    internal fun openDeveloperCrates(quantity: Int, currency: DepotCurrency, category: ArsenalSlot?): List<ArsenalItem>? {
        if (quantity !in 1..dev.david.tessel.core.balance.GameBalance.Arsenal.developerMaxQuantity ||
            !inventory.value.canAddItems(quantity)) return null
        return generateDeveloperCrates(quantity, currency, category)
    }

    private fun generateDeveloperCrates(quantity: Int, currency: DepotCurrency, category: ArsenalSlot?): List<ArsenalItem>? {
        if (account == null || (category != null && category !in ArsenalSlot.base)) return null
        val current = inventory.value
        val items = List(quantity) { index ->
            ArsenalMarket.crateItem(current.nextId + index, currency, category).copy(testOnly = true)
        }
        val next = current.copy(items = current.items + items.associateBy { it.id }, nextId = current.nextId + quantity)
        if (!account.replaceArsenal(current, next, 0, developerCrateCurrency = currency)) return null
        inventory.value = requireNotNull(account.state.value.arsenalInventory)
        return items
    }

    @Synchronized
    fun buyCrates(offer: ArsenalCrateOffer): List<ArsenalItem>? {
        if (account == null || !offer.canFit) return null
        val current = inventory.value
        if (offer !in ArsenalMarket.crateOffers(current)) return null
        val items = List(offer.quantity) { ArsenalMarket.crateItem(current.nextId + it, offer.currency, offer.category) }
        val receipt = ArsenalCrateReceipt(offer.currency, current.nextId, items.size)
        val next = current.copy(items = current.items + items.associateBy { it.id },
            nextId = current.nextId + items.size, crateReceipt = receipt)
        val gold = if (offer.currency == DepotCurrency.GOLD) offer.price else 0
        val gems = if (offer.currency == DepotCurrency.GEMS) offer.price else 0
        return if (persist(next, gold = gold, gems = gems)) items.map { inventory.value.items.getValue(it.id) } else null
    }

    fun pendingCrateReveal(): Pair<DepotCurrency, List<ArsenalItem>>? {
        val current = inventory.value
        val receipt = current.crateReceipt ?: return null
        return receipt.resolve(current.items)?.let { receipt.currency to it }
    }

    @Synchronized
    fun dismissCrateReveal(firstItemId: Long): Boolean {
        val current = inventory.value
        if (current.crateReceipt?.firstId != firstItemId) return false
        return persist(current.copy(crateReceipt = null))
    }

    @Synchronized
    fun refreshMarket(quote: ArsenalRefreshQuote, nowMillis: Long): Boolean {
        if (account == null) return false
        val current = marketAt(inventory.value, nowMillis)
        val refreshed = ArsenalMarket.refresh(requireNotNull(current.marketRotation), quote) ?: return false
        return persist(current.copy(marketRotation = refreshed), gems = quote.gems)
    }

    fun market(day: Long): List<ArsenalMarketOffer> =
        ArsenalMarket.legacyOffers(marketView(day.coerceIn(0, Long.MAX_VALUE / DAY_MILLIS) * DAY_MILLIS))

    fun checkout(offer: ArsenalMarketOffer, day: Long): ArsenalItem? =
        if (offer.preview == null) offer.crate?.let(::buyCrates)?.singleOrNull()
        else checkoutGear(offer, day.coerceIn(0, Long.MAX_VALUE / DAY_MILLIS) * DAY_MILLIS)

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

    private fun persist(
        next: ArsenalInventory, gold: Int = 0, gems: Int = 0, reward: Boolean = false,
        goldReward: Int = 0, gemReward: Int = 0, requiresHome: Boolean = false,
        testMutationId: Long? = null,
    ): Boolean {
        if (!available) return false
        if (next == inventory.value) return true
        if (account != null) {
            if (!account.replaceArsenal(inventory.value, next, gold, gems, reward,
                    goldReward, gemReward, requiresHome, testMutationId)) return false
            inventory.value = requireNotNull(account.state.value.arsenalInventory)
            return true
        }
        if (!sandbox && (gold != 0 || gems != 0 || goldReward != 0 || gemReward != 0)) return false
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
        internal const val DEVELOPER_BATCH = 32
        private const val FORGE_TEST_SEED = 0x54455353464F524CL
        private const val DAILY_SEED = 0x54455353454C3244L
        private const val CHALLENGE_SEED = 0x54455353454C3243L
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

        private fun platformElapsed(): Long = try {
            SystemClock.elapsedRealtime()
        } catch (_: RuntimeException) {
            // Host JVM tests without Android's native clock still need a monotonic clock.
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime()).coerceAtLeast(0)
        }
    }
}
