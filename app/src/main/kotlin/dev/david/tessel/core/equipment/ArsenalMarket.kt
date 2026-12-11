package dev.david.tessel.core.equipment

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.rng.Rng

@ConsistentCopyVisibility
data class ArsenalMarketOffer internal constructor(
    val productId: Int,
    val title: String,
    val gold: Int,
    val preview: ArsenalItem?,
    val sold: Boolean,
    val canFit: Boolean,
    internal val generation: Long,
    val odds: Map<ArsenalRarity, Int> = emptyMap(),
    internal val crate: ArsenalCrateOffer? = null,
)

@ConsistentCopyVisibility
data class ArsenalCrateOffer internal constructor(
    val productId: Int,
    val title: String,
    val currency: DepotCurrency,
    val quantity: Int,
    val price: Int,
    val singlePrice: Int,
    val discountPercent: Int,
    val odds: Map<ArsenalRarity, Int>,
    val canFit: Boolean,
    internal val nextId: Long,
    val category: ArsenalSlot? = null,
) {
    val categoryTitle: String get() = category?.title ?: "General"
}

@ConsistentCopyVisibility
data class ArsenalRefreshQuote internal constructor(
    val gems: Int,
    val expiresAtMillis: Long,
    internal val generation: Long,
)

@ConsistentCopyVisibility
data class ArsenalMarketView internal constructor(
    val offers: List<ArsenalMarketOffer>,
    val featured: List<ArsenalMarketOffer>,
    val crates: List<ArsenalCrateOffer>,
    val refresh: ArsenalRefreshQuote,
)

/** Elapsed time, persisted with the sold bits. The wall clock only dates the initial shelf. */
internal data class ArsenalGearRotation(
    val generation: Long,
    val soldMask: Int,
    val elapsedAtMillis: Long,
    val remainingMillis: Long,
) {
    init {
        require(generation in 0 until Long.MAX_VALUE && soldMask ushr ArsenalMarket.TOTAL_OFFERS == 0 &&
            elapsedAtMillis >= 0 && remainingMillis in 1..ArsenalMarket.ROTATION_MILLIS)
    }
}

internal object ArsenalMarket {
    const val OFFERS = 8
    private const val FEATURED_OFFERS = 4
    const val TOTAL_OFFERS = OFFERS + FEATURED_OFFERS
    const val ROTATION_MILLIS = 4 * 60 * 60 * 1000L
    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    private const val REFRESH_GEMS = 5
    private const val BUNDLE_COUNT = 10
    private const val PRICE_BASE = 100
    private const val PRICE_PER_GRADE = 50
    private const val SHOP_SEED = 0x54455353454C3224L
    private const val FEATURED_SEED = 0x54455353454C4645L
    private const val PALETTE_SEED = 0x54455353454C434CL
    private const val CRATE_SEED = 0x54455353454C3234L
    private fun crateTuning(currency: DepotCurrency) = when (currency) {
        DepotCurrency.GOLD -> GameBalance.Arsenal.Crates.standard
        DepotCurrency.GEMS -> GameBalance.Arsenal.Crates.legendary
    }

    private val crateOdds = DepotCurrency.entries.associateWith { currency ->
        val tuning = crateTuning(currency)
        ArsenalRarity.entries.zip(listOf(tuning.common, tuning.uncommon, tuning.rare, tuning.epic,
            tuning.legendary, tuning.mythic)).toMap()
    }

    fun prepare(inventory: ArsenalInventory, wallMillis: Long, elapsedMillis: Long): ArsenalInventory {
        val saved = inventory.marketRotation
        if (saved != null) {
            // A reboot may reset elapsed time. Resume the last persisted shelf without replenishing its stock.
            if (elapsedMillis >= saved.elapsedAtMillis) return inventory
            return inventory.copy(marketRotation = saved.copy(elapsedAtMillis = elapsedMillis))
        }
        val starts = maxOf(wallMillis.coerceAtLeast(0) / ROTATION_MILLIS,
            inventory.marketDay.coerceIn(0, Long.MAX_VALUE / DAY_MILLIS) * (DAY_MILLIS / ROTATION_MILLIS))
        val sold = if (wallMillis / DAY_MILLIS <= inventory.marketDay) inventory.marketEquipmentMask else 0
        return inventory.copy(
            marketDay = -1,
            marketEquipmentMask = 0,
            marketRotation = ArsenalGearRotation(starts, sold, elapsedMillis, ROTATION_MILLIS),
        )
    }

    fun advance(saved: ArsenalGearRotation, elapsedMillis: Long): ArsenalGearRotation {
        val elapsed = (elapsedMillis - saved.elapsedAtMillis).coerceAtLeast(0)
        if (elapsed < saved.remainingMillis) {
            return saved.copy(elapsedAtMillis = elapsedMillis, remainingMillis = saved.remainingMillis - elapsed)
        }
        val after = elapsed - saved.remainingMillis
        val rotations = minOf(1 + after / ROTATION_MILLIS, Long.MAX_VALUE - 1 - saved.generation)
        return ArsenalGearRotation(saved.generation + rotations, if (rotations > 0) 0 else saved.soldMask,
            elapsedMillis, ROTATION_MILLIS - after % ROTATION_MILLIS)
    }

    fun view(inventory: ArsenalInventory, rotation: ArsenalGearRotation, wallMillis: Long): ArsenalMarketView {
        // Keep the existing eight-position shelves and their sold positions stable across catalog upgrades.
        val remaining = ArsenalArchetype.entries.filter { it.slot in ArsenalSlot.base }.toMutableList()
        val gear = List(OFFERS) { index ->
            val seed = Rng(rotation.generation xor SHOP_SEED).nextLong() xor index.toLong()
            val random = Rng(seed)
            val baseSlot = ArsenalSlot.base.getOrNull(index)
            val extra = if (baseSlot == null) remaining[random.int(0, remaining.lastIndex)] else null
            val grade = ArsenalRarity.entries[1 + random.int(0, 2)]
            val roll = ArsenalCatalog.generate(index + 1L, random.nextLong(), baseSlot ?: extra?.slot, grade)
            val palette = Rng(seed xor PALETTE_SEED).int(0, ArsenalPalette.SIZE - 1)
            val item = roll.copy(archetype = extra ?: roll.archetype, paletteId = palette)
            remaining.remove(item.archetype)
            ArsenalMarketOffer(index, item.title, PRICE_BASE + PRICE_PER_GRADE * grade.id, item,
                rotation.soldMask and (1 shl index) != 0, inventory.canAddItem, rotation.generation)
        }
        val featuredRng = Rng(rotation.generation xor FEATURED_SEED)
        val palette = Rng(rotation.generation xor PALETTE_SEED).int(0, ArsenalPalette.SIZE - 1)
        val featuredSlots = ArsenalSlot.base.toMutableList()
        val featured = List(FEATURED_OFFERS) { index ->
            val productId = OFFERS + index
            val slot = featuredSlots.removeAt(featuredRng.int(0, featuredSlots.lastIndex))
            val grade = ArsenalRarity.entries[1 + featuredRng.int(0, 2)]
            val item = ArsenalCatalog.generate(productId + 1L, featuredRng.nextLong(), slot, grade)
                .copy(paletteId = palette)
            ArsenalMarketOffer(productId, item.title, PRICE_BASE + PRICE_PER_GRADE * grade.id, item,
                rotation.soldMask and (1 shl productId) != 0, inventory.canAddItem, rotation.generation)
        }
        val expiry = wallMillis.coerceIn(0, Long.MAX_VALUE - rotation.remainingMillis) + rotation.remainingMillis
        return ArsenalMarketView(gear, featured, crateOffers(inventory), ArsenalRefreshQuote(REFRESH_GEMS, expiry, rotation.generation))
    }

    fun refresh(rotation: ArsenalGearRotation, quote: ArsenalRefreshQuote): ArsenalGearRotation? {
        if (quote.gems != REFRESH_GEMS || quote.generation != rotation.generation ||
            rotation.generation == Long.MAX_VALUE - 1) return null
        return rotation.copy(generation = rotation.generation + 1, soldMask = 0, remainingMillis = ROTATION_MILLIS)
    }

    fun crateOffers(inventory: ArsenalInventory): List<ArsenalCrateOffer> =
        (listOf(null) + ArsenalSlot.base).flatMap { category ->
            DepotCurrency.entries.flatMap { currency ->
                val tuning = crateTuning(currency)
                val single = tuning.singlePrice
                listOf(1, BUNDLE_COUNT).map { count ->
                    val total = if (count == 1) single else tuning.bundlePrice
                    val discount = 100 - (100 * total / (single * count))
                    ArsenalCrateOffer(
                        100 + ((category?.id ?: -1) + 1) * 4 + currency.ordinal * 2 + if (count == 1) 0 else 1,
                        if (currency == DepotCurrency.GOLD) "Standard Crate" else "Legendary Crate",
                        currency, count, total, single, discount, crateOdds.getValue(currency),
                        inventory.canAddItems(count), inventory.nextId, category,
                    )
                }
            }
        }

    fun crateItem(id: Long, currency: DepotCurrency = DepotCurrency.GOLD, category: ArsenalSlot? = null): ArsenalItem {
        val rng = Rng(id xor CRATE_SEED)
        var roll = rng.int(1, 100)
        val rarity = crateOdds.getValue(currency).entries.first { (_, weight) ->
            roll -= weight
            roll <= 0
        }.key
        return ArsenalCatalog.generate(id, rng.nextLong(), rarity = rarity, category = category)
    }

    /** Compatibility for the disposable lab and the earlier shop screen while it is replaced. */
    fun offers(inventory: ArsenalInventory, day: Long): List<ArsenalMarketOffer> {
        val wall = day.coerceIn(0, Long.MAX_VALUE / DAY_MILLIS) * DAY_MILLIS
        val prepared = prepare(inventory, wall, 0)
        return legacyOffers(view(prepared, requireNotNull(prepared.marketRotation), wall))
    }

    fun legacyOffers(view: ArsenalMarketView): List<ArsenalMarketOffer> =
        view.offers.filterNot { it.sold } + view.crates.filter { it.category == null && it.currency == DepotCurrency.GOLD && it.quantity == 1 }.map {
            ArsenalMarketOffer(it.productId, it.title, it.price, null, false, it.canFit,
                view.refresh.generation, it.odds, it)
        }

    fun item(offer: ArsenalMarketOffer, id: Long): ArsenalItem =
        offer.preview?.copy(id = id) ?: crateItem(id, offer.crate?.currency ?: DepotCurrency.GOLD, offer.crate?.category)
}
