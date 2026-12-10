package dev.david.tessel.platform.store

import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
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

    @Test fun oldInventoryAndResearchMigrateOnceWithoutReplacingTheBackup() {
        val oldStore = ArsenalStore(sidecar)
        val item = oldStore.claimDailyCrate(22)!!
        assertTrue(oldStore.setFavorite(item.id, true))
        assertTrue(oldStore.equip(1, item.slot, item.id))
        val oldLedger = Ledger().apply {
            grantTestCurrency(2000, 1000)
            check(unlockPassiveCore())
            check(buyResearch(1))
            check(migrateGarage(3))
        }
        val oldBytes = oldLedger.write()
        val newestGear = sidecar.readBytes()
        val oldGear = newestGear.copyOf(newestGear.size - 10).also {
            it[4] = 2
            it[it.lastIndex] = newestGear[newestGear.size - 10]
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

    @Test fun equipmentAndGoldCommitTogetherAndOldQuotesCannotChargeAgain() {
        accountFile.writeBytes(Ledger().apply { grantTestCurrency(1000, 0) }.write())
        val ledger = LedgerStore(accountFile)
        val store = ArsenalStore(sidecar, ledger)
        val offer = store.market(50).first { it.preview != null }
        assertNull(store.checkout(offer, 51))
        assertEquals(1000, ledger.state.value.gold)
        val item = store.checkout(offer, 50)
        assertEquals(offer.preview, item)
        assertNull(store.checkout(offer, 50))
        assertEquals(1000 - offer.gold, ledger.state.value.gold)

        val restarted = LedgerStore(accountFile)
        val inventory = ArsenalStore(sidecar, restarted)
        assertEquals(item, inventory.state.value.items[item!!.id])
        assertFalse(inventory.market(50).any { it.productId == offer.productId })
        assertTrue(inventory.market(51).any { it.productId == offer.productId })
        val crate = inventory.market(50).first { it.odds.isNotEmpty() }
        assertEquals(100, crate.odds.values.sum())
        val drop = inventory.checkout(crate, 50)!!
        assertTrue(drop.rarity in crate.odds)
        assertNull(inventory.checkout(crate, 50))
        assertEquals(1000 - offer.gold - crate.gold, LedgerStore(accountFile).state.value.gold)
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
        val crate = store.market(50).first { it.odds.isNotEmpty() }
        assertNull(store.checkout(crate, 50))
        ledger.grantTestCurrency(500, 0)
        ledger.settle()
        val obstruction = File(folder.root, "ledger.dat.new").apply { check(mkdir()) }
        assertNull(store.checkout(crate, 50))
        assertEquals(500, ledger.state.value.gold)
        assertTrue(store.state.value.items.isEmpty())
        assertTrue(obstruction.delete())
        assertNotNull(store.checkout(crate, 50))
        assertEquals(500 - crate.gold, LedgerStore(accountFile).state.value.gold)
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
