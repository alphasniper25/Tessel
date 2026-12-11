package dev.david.tessel.platform.store

import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalFile
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalMarket
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArsenalMarketTest {
    @get:Rule val folder = TemporaryFolder()
    private val accountFile get() = File(folder.root, "ledger.dat")
    private val sidecar get() = File(folder.root, "arsenal.dat")

    private class Clock(var wall: Long = 50 * 86_400_000L, var elapsed: Long = 100_000L) {
        fun advance(millis: Long) {
            elapsed += millis
            wall += millis
        }
    }

    private fun bindStore(ledger: LedgerStore, clock: Clock) = ArsenalStore(sidecar, ledger, { clock.wall }, { clock.elapsed })

    @Test fun oldInventoryAndResearchMigrateOnceWithoutReplacingTheBackup() {
        val item = ArsenalItem(1, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.COMMON, 4)
        val oldInventory = ArsenalInventory(items = mapOf(item.id to item), favorites = setOf(item.id),
            nextId = 2, lastDailyCrate = 22).let { stock ->
            stock.copy(presets = stock.presets.mapIndexed { index, preset ->
                if (index == 1) preset.copy(slots = mapOf(item.slot to item.id)) else preset
            })
        }
        val oldLedger = Ledger().apply {
            grantTestCurrency(2000, 1000)
            check(unlockPassiveCore())
            check(buyResearch(1))
            check(migrateGarage(3))
        }
        val oldBytes = oldLedger.write()
        val newestGear = ArsenalFile.encode(oldInventory)
        assertEquals(4, newestGear[4].toInt())
        val oldGear = newestGear.copyOf(newestGear.size - 11).also {
            it[4] = 2
            it[it.lastIndex] = newestGear[newestGear.size - 11]
        }
        sidecar.writeBytes(oldGear)
        accountFile.writeBytes(oldBytes)

        val ledger = LedgerStore(accountFile)
        val upgraded = ArsenalStore(sidecar, ledger)
        assertTrue(upgraded.available)
        assertTrue(ledger.state.value.gold > oldLedger.gold)
        assertEquals(oldLedger.gems, ledger.state.value.gems)
        assertEquals(oldLedger.researchSkills, ledger.state.value.researchSkills)
        assertEquals(oldLedger.cosmeticOwned, ledger.state.value.cosmeticOwned)
        assertFalse(ledger.state.value.buyResearch(2))
        assertFalse(ledger.state.value.unlockPassiveCore())
        assertEquals(listOf(item), upgraded.state.value.snapshot(1).items)
        assertEquals(setOf(item.id), upgraded.state.value.favorites)
        assertArrayEquals(oldBytes, File(folder.root, "ledger.dat.before-arsenal").readBytes())
        assertArrayEquals(oldGear, sidecar.readBytes())

        val reloaded = LedgerStore(accountFile)
        assertEquals(upgraded.state.value, ArsenalStore(sidecar, reloaded).state.value)
        assertEquals(ledger.state.value.gold, reloaded.state.value.gold)
    }

    @Test fun eightDistinctOffersAndTheirSoldStateSurviveReloadAndWallClockChanges() {
        accountFile.writeBytes(Ledger().apply { grantTestCurrency(1000, 10) }.write())
        val ledger = LedgerStore(accountFile)
        val clock = Clock()
        val store = bindStore(ledger, clock)
        val view = store.marketView(clock.wall)
        assertEquals(8, view.offers.size)
        assertEquals(8, view.offers.map { it.preview?.archetype }.toSet().size)
        val offer = view.offers.first()
        val item = store.checkoutGear(offer, clock.wall)!!
        assertEquals(offer.preview!!.copy(id = item.id), item)
        assertNull(store.checkoutGear(offer, clock.wall))
        assertEquals(1000 - offer.gold, ledger.state.value.gold)
        assertEquals(10, ledger.state.value.gems)

        val restarted = LedgerStore(accountFile)
        val reloaded = bindStore(restarted, clock)
        assertEquals(item, reloaded.state.value.items[item.id])
        val stock = reloaded.marketView(clock.wall).offers
        assertEquals(8, stock.size)
        assertTrue(stock.first().sold)
        for (wall in listOf(clock.wall + 36 * 86_400_000L, clock.wall - 30 * 86_400_000L)) {
            assertEquals(stock, reloaded.marketView(wall).offers)
            assertNull(reloaded.checkoutGear(offer, wall))
        }
        clock.advance(ArsenalMarket.ROTATION_MILLIS)
        assertTrue(reloaded.marketView(clock.wall).offers.none { it.sold })
        assertNull(reloaded.checkoutGear(view.offers.last(), clock.wall))
    }

    @Test fun featuredStockSharesOnePaletteAndKeepsItsOwnSoldStateAndPurchasedColors() {
        accountFile.writeBytes(Ledger().apply { grantTestCurrency(2000, 10) }.write())
        val clock = Clock()
        val ledger = LedgerStore(accountFile)
        val store = bindStore(ledger, clock)
        val view = store.marketView(clock.wall)
        val featured = view.featured
        assertEquals(4, featured.size)
        assertEquals(4, featured.map { it.preview?.slot }.toSet().size)
        val palette = featured.map { requireNotNull(it.preview?.paletteId) }.distinct().single()
        assertTrue(view.offers.map { it.preview?.paletteId }.toSet().size > 1)
        assertEquals(12, (view.offers + featured).map { it.productId }.toSet().size)

        val first = requireNotNull(store.checkoutGear(featured.first(), clock.wall))
        val last = requireNotNull(store.checkoutGear(featured.last(), clock.wall))
        val reopened = bindStore(LedgerStore(accountFile), clock)
        val after = reopened.marketView(clock.wall)
        assertEquals(listOf(featured.first().productId, featured.last().productId),
            after.featured.filter { it.sold }.map { it.productId })
        assertTrue(after.offers.none { it.sold })
        assertEquals(palette, reopened.state.value.items.getValue(first.id).paletteId)
        assertEquals(palette, reopened.state.value.items.getValue(last.id).paletteId)
        assertNull(reopened.checkoutGear(featured.first(), clock.wall))

        clock.advance(ArsenalMarket.ROTATION_MILLIS)
        val rotated = reopened.marketView(clock.wall)
        assertTrue(rotated.featured.none { it.sold })
        assertEquals(1, rotated.featured.map { it.preview?.paletteId }.toSet().size)
        assertNull(reopened.checkoutGear(featured[1], clock.wall))
    }

    @Test fun refreshCostsGemsPreservesOtherEntitlementsAndRejectsDuplicateOrExpiredQuotes() {
        accountFile.writeBytes(Ledger().apply { grantTestCurrency(1000, 10) }.write())
        val clock = Clock()
        val ledger = LedgerStore(accountFile)
        val store = bindStore(ledger, clock)
        val daily = store.claimDailyCrate(50)!!
        val offer = store.marketView(clock.wall).offers[0]
        assertNotNull(store.checkoutGear(offer, clock.wall))
        val before = store.state.value
        val quote = store.marketView(clock.wall).refresh
        assertTrue(store.refreshMarket(quote, clock.wall))
        assertFalse(store.refreshMarket(quote, clock.wall))
        assertEquals(1000 - offer.gold, ledger.state.value.gold)
        assertEquals(10 - quote.gems, ledger.state.value.gems)
        assertEquals(before.items, store.state.value.items)
        assertEquals(before.lastDailyCrate, store.state.value.lastDailyCrate)
        assertEquals(daily, store.state.value.items[daily.id])
        assertNull(store.checkoutGear(offer, clock.wall))
        assertEquals(8, store.marketView(clock.wall).offers.count { !it.sold })

        val reopened = bindStore(LedgerStore(accountFile), clock)
        val fresh = reopened.marketView(clock.wall)
        assertEquals(store.marketView(clock.wall), fresh)
        clock.advance(ArsenalMarket.ROTATION_MILLIS + 1)
        assertFalse(reopened.refreshMarket(fresh.refresh, clock.wall))
        assertEquals(10 - quote.gems, LedgerStore(accountFile).state.value.gems)
    }

    @Test fun allCategoryCrateOffersChargeExactlyOnceAndKeepTheirOwnPool() {
        val clock = Clock()
        accountFile.writeBytes(Ledger().apply { grantTestCurrency(50_000, 2_000) }.write())
        val ledger = LedgerStore(accountFile)
        val store = bindStore(ledger, clock)
        val categories = listOf(null) + ArsenalSlot.base
        val products = store.marketView(clock.wall).crates
        assertEquals((100..127).toList(), products.map { it.productId })
        assertEquals(categories, products.map { it.category }.distinct())
        for ((category, group) in products.groupBy { it.category }) {
            assertEquals(listOf(DepotCurrency.GOLD to 1, DepotCurrency.GOLD to 10,
                DepotCurrency.GEMS to 1, DepotCurrency.GEMS to 10), group.map { it.currency to it.quantity })
            for (product in group) {
                val quote = store.marketView(clock.wall).crates.single { it.productId == product.productId }
                val gold = ledger.state.value.gold
                val gems = ledger.state.value.gems
                val rewards = requireNotNull(store.buyCrates(quote))
                assertEquals(quote.quantity, rewards.size)
                assertEquals(rewards.size, rewards.map { it.id }.toSet().size)
                assertTrue(category == null || rewards.all { it.slot.parentCategory == category })
                if (category == ArsenalSlot.BODY) assertTrue(rewards.all { it.slot == ArsenalSlot.BODY })
                if (quote.currency == DepotCurrency.GEMS) assertTrue(rewards.all { it.rarity >= ArsenalRarity.RARE })
                assertEquals(gold - if (quote.currency == DepotCurrency.GOLD) quote.price else 0, ledger.state.value.gold)
                assertEquals(gems - if (quote.currency == DepotCurrency.GEMS) quote.price else 0, ledger.state.value.gems)
                assertEquals(quote.currency to rewards, store.pendingCrateReveal())
                assertNull(store.buyCrates(quote))
                assertTrue(store.dismissCrateReveal(rewards.first().id))
                assertNull(store.buyCrates(quote))
            }
        }
        val reopened = bindStore(LedgerStore(accountFile), clock)
        assertEquals(154, reopened.state.value.items.size)
        assertEquals(store.state.value.items, reopened.state.value.items)
        assertNull(reopened.pendingCrateReveal())
    }

    @Test fun cratePoolsPersistAtomicReplaySafeBundlesAndResumableRewards() {
        val clock = Clock()
        fun wallet(file: File): LedgerStore {
            file.writeBytes(Ledger().apply { grantTestCurrency(2000, 100) }.write())
            return LedgerStore(file)
        }
        val goldLedger = wallet(accountFile)
        val gemFile = File(folder.root, "gem-ledger.dat")
        val gemLedger = wallet(gemFile)
        val goldStore = bindStore(goldLedger, clock)
        val gemStore = bindStore(gemLedger, clock)
        val crates = goldStore.marketView(clock.wall).crates.filter { it.category == null }
        assertEquals(setOf(DepotCurrency.GOLD to 1, DepotCurrency.GOLD to 10, DepotCurrency.GEMS to 1, DepotCurrency.GEMS to 10),
            crates.map { it.currency to it.quantity }.toSet())
        assertEquals(2, crates.map { it.odds }.toSet().size)
        assertTrue(crates.all { it.odds.values.sum() == 100 })
        val goldOffer = crates.single { it.currency == DepotCurrency.GOLD && it.quantity == 10 }
        val gemOffer = crates.single { it.currency == DepotCurrency.GEMS && it.quantity == 10 }
        for (bundle in listOf(goldOffer, gemOffer)) {
            assertTrue(bundle.price < bundle.singlePrice * 10)
            assertEquals(bundle.singlePrice * 10 * (100 - bundle.discountPercent) / 100, bundle.price)
        }
        val goldItems = goldStore.buyCrates(goldOffer)!!
        assertEquals(10, goldItems.map { it.id }.toSet().size)
        val gemItems = gemStore.buyCrates(gemOffer)!!
        assertTrue(gemItems.all { it.rarity >= ArsenalRarity.RARE })
        assertEquals(0, gemOffer.odds.getValue(ArsenalRarity.COMMON))
        assertEquals(0, gemOffer.odds.getValue(ArsenalRarity.UNCOMMON))
        assertEquals(2000 - goldOffer.price, goldLedger.state.value.gold)
        assertEquals(100, goldLedger.state.value.gems)
        assertEquals(2000, gemLedger.state.value.gold)
        assertEquals(100 - gemOffer.price, gemLedger.state.value.gems)
        assertNull(goldStore.buyCrates(goldOffer))
        assertNull(bindStore(LedgerStore(gemFile), clock).buyCrates(gemOffer))
        assertEquals(goldItems, bindStore(LedgerStore(accountFile), clock).state.value.items.values.toList())
        val reopened = bindStore(LedgerStore(gemFile), clock)
        assertEquals(DepotCurrency.GEMS to gemItems, reopened.pendingCrateReveal())
        assertFalse(reopened.dismissCrateReveal(gemItems.last().id))
        assertTrue(reopened.dismissCrateReveal(gemItems.first().id))
        val afterClose = bindStore(LedgerStore(gemFile), clock)
        assertNull(afterClose.pendingCrateReveal())
        assertEquals(gemItems, afterClose.state.value.items.values.toList())
    }

    @Test fun legacyMarketSoldBitsRemainOnTheFirstShelfEvenAfterAClockRollbackOrReboot() {
        val clock = Clock()
        val soldSlot = ArsenalSlot.AMMO.ordinal
        val old = ArsenalFile.encode(ArsenalInventory(marketDay = 51, marketEquipmentMask = 1 shl soldSlot))
        val v3 = old.copyOf(old.size - 1).also { it[4] = 3 }
        sidecar.writeBytes(v3)
        val ledger = LedgerStore(accountFile)
        val before = bindStore(ledger, clock).marketView(clock.wall)
        assertTrue(before.offers[soldSlot].sold)
        clock.elapsed = 100L
        clock.wall += 5 * 86_400_000L
        val after = bindStore(LedgerStore(accountFile), clock).marketView(clock.wall)
        assertEquals(before.offers, after.offers)
        assertArrayEquals(v3, sidecar.readBytes())
    }

    @Test fun partialBackupIsPreservedAndDoesNotCountAsTheMigrationBackup() {
        val old = Ledger().apply { grantTestCurrency(500, 7) }.write()
        accountFile.writeBytes(old)
        val backup = File(folder.root, "ledger.dat.before-arsenal").apply { writeBytes(old.copyOf(10)) }
        assertTrue(ArsenalStore(sidecar, LedgerStore(accountFile)).available)
        assertArrayEquals(old.copyOf(10), backup.readBytes())
        val complete = folder.root.listFiles()!!.single { it.name.startsWith("ledger.dat.before-arsenal-") }
        assertArrayEquals(old, complete.readBytes())
    }

    @Test fun insufficientFundsAndDiskFailureLeaveBothSidesUnchanged() {
        val ledger = LedgerStore(accountFile)
        val store = ArsenalStore(sidecar, ledger)
        val view = store.marketView(System.currentTimeMillis())
        val crate = view.crates.first { it.currency == DepotCurrency.GOLD && it.quantity == 1 }
        assertNull(store.buyCrates(crate))
        assertFalse(store.refreshMarket(view.refresh, System.currentTimeMillis()))
        ledger.grantTestCurrency(500, 0)
        ledger.settle()
        val obstruction = File(folder.root, "ledger.dat.new").apply { check(mkdir()) }
        assertNull(store.buyCrates(crate))
        assertEquals(500, ledger.state.value.gold)
        assertTrue(store.state.value.items.isEmpty())
        assertTrue(obstruction.delete())
        assertNotNull(store.buyCrates(crate))
        assertEquals(500 - crate.price, LedgerStore(accountFile).state.value.gold)
    }

    @Test fun mixedLedgerDebitChecksBothBalancesBeforeWritingAnything() {
        accountFile.writeBytes(Ledger().apply { grantTestCurrency(500, 6) }.write())
        val ledger = LedgerStore(accountFile)
        val shop = ArsenalStore(sidecar, ledger)
        val original = shop.state.value
        val changed = original.copy(activePreset = 2)
        assertFalse(ledger.replaceArsenal(original, changed, 100, 7))
        assertEquals(500, ledger.state.value.gold)
        assertEquals(6, ledger.state.value.gems)
        assertTrue(ledger.replaceArsenal(original, changed, 100, 5))
        val reopened = LedgerStore(accountFile)
        assertEquals(400, reopened.state.value.gold)
        assertEquals(1, reopened.state.value.gems)
        assertEquals(changed, reopened.state.value.arsenalInventory)
    }

    @Test fun independentTestWalletsAllowOnlyMatchingArsenalPurchasesAtZeroRealBalance() {
        val clock = Clock()
        val ledger = LedgerStore(accountFile)
        val store = bindStore(ledger, clock)
        fun crate(currency: DepotCurrency, count: Int) =
            store.marketView(clock.wall).crates.single { it.category == null && it.currency == currency && it.quantity == count }

        assertNull(store.buyCrates(crate(DepotCurrency.GOLD, 1)))
        assertNull(store.buyCrates(crate(DepotCurrency.GEMS, 1)))
        ledger.setTestWallet(gold = true, gems = false)
        val firstGear = store.marketView(clock.wall).offers.first()
        ledger.accountAtHome = false
        assertNull(store.checkoutGear(firstGear, clock.wall))
        ledger.accountAtHome = true
        val gear = store.checkoutGear(firstGear, clock.wall)!!
        assertNull(store.checkoutGear(firstGear, clock.wall))
        val single = store.buyCrates(crate(DepotCurrency.GOLD, 1))!!.single()
        assertEquals(10, store.buyCrates(crate(DepotCurrency.GOLD, 10))!!.size)
        assertNull(store.buyCrates(crate(DepotCurrency.GEMS, 1)))
        assertNull(store.buyCrates(crate(DepotCurrency.GEMS, 10)))
        assertFalse(store.refreshMarket(store.marketView(clock.wall).refresh, clock.wall))
        val fusion = store.fusionQuote(listOf(gear.id, single.id))!!
        assertEquals(fusion.output, store.fuse(fusion))
        assertNull(store.fuse(fusion))
        assertNull(store.claimDailyCrate(50))

        ledger.setTestWallet(gold = false, gems = true)
        val beforeRefresh = store.marketView(clock.wall)
        assertNull(store.checkoutGear(beforeRefresh.offers.last(), clock.wall))
        assertNull(store.buyCrates(crate(DepotCurrency.GOLD, 1)))
        val nextFusion = store.fusionQuote(store.state.value.items.keys.take(2))!!
        assertNull(store.fuse(nextFusion))
        assertEquals(1, store.buyCrates(crate(DepotCurrency.GEMS, 1))!!.size)
        val gemBundle = crate(DepotCurrency.GEMS, 10)
        assertEquals(10, store.buyCrates(gemBundle)!!.size)
        assertNull(store.buyCrates(gemBundle))
        assertTrue(store.refreshMarket(beforeRefresh.refresh, clock.wall))
        assertFalse(store.refreshMarket(beforeRefresh.refresh, clock.wall))
        assertNull(store.claimDailyCrate(50))

        ledger.setTestWallet(gold = true, gems = true)
        assertEquals(1, store.buyCrates(crate(DepotCurrency.GOLD, 1))!!.size)
        assertEquals(1, store.buyCrates(crate(DepotCurrency.GEMS, 1))!!.size)
        assertNull(store.claimDailyCrate(50))
        val reopened = LedgerStore(accountFile)
        assertEquals(0, reopened.state.value.gold)
        assertEquals(0, reopened.state.value.gems)
        assertEquals(store.state.value, bindStore(reopened, clock).state.value)
        ledger.setTestWallet(gold = false, gems = false)
        assertEquals(0, ledger.state.value.gold)
        assertEquals(0, ledger.state.value.gems)
        assertNotNull(store.claimDailyCrate(50))
    }

    @Test fun testWalletCannotSubsidizeTheOtherPartOfAnAtomicDebit() {
        accountFile.writeBytes(Ledger().apply { grantTestCurrency(500, 6) }.write())
        val ledger = LedgerStore(accountFile)
        val shop = ArsenalStore(sidecar, ledger)
        val original = shop.state.value
        val changed = original.copy(activePreset = 2)
        ledger.setTestWallet(gold = true, gems = false)
        assertFalse(ledger.replaceArsenal(original, changed, 1000, 7))
        assertFalse(ledger.replaceArsenal(original, changed, -1, 5))
        assertEquals(original, ledger.state.value.arsenalInventory)
        assertEquals(6, ledger.state.value.gems)
        assertTrue(ledger.replaceArsenal(original, changed, 1000, 5))
        val reopened = LedgerStore(accountFile)
        assertEquals(500, reopened.state.value.gold)
        assertEquals(1, reopened.state.value.gems)

        reopened.setTestWallet(gold = false, gems = true)
        assertFalse(reopened.replaceArsenal(changed, original, 501, 100))
        assertFalse(reopened.replaceArsenal(changed, original, 50, -1))
        assertTrue(reopened.replaceArsenal(changed, original, 50, 100))
        reopened.setTestWallet(gold = false, gems = false)
        assertEquals(450, reopened.state.value.gold)
        assertEquals(1, reopened.state.value.gems)
        assertEquals(original, LedgerStore(accountFile).state.value.arsenalInventory)
    }

    @Test fun expandedChallengeClaimsSurviveTheHighBitsOfTheArchive() {
        accountFile.writeBytes(Ledger().apply { totals.coins = 25_000 }.write())
        val ledger = LedgerStore(accountFile)
        val store = ArsenalStore(sidecar, ledger)
        val progress = ArsenalChallengeProgress.fromLedger(ledger.state.value)
        assertEquals(12, ArsenalChallenge.entries.size)
        assertNotNull(store.claimChallenge(ArsenalChallenge.COIN_COLLECTOR, progress))
        val reopened = ArsenalStore(sidecar, LedgerStore(accountFile))
        assertTrue(ArsenalChallenge.COIN_COLLECTOR in reopened.state.value.claimedChallenges)
        assertNull(reopened.claimChallenge(ArsenalChallenge.COIN_COLLECTOR, progress))
    }
}
