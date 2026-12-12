package dev.david.tessel.platform.store

import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeveloperBulkCrateTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun productionOddsAndPoolWithTestFlagAndNoDebit() {
        val ledger = LedgerStore(File(folder.root, "ledger.dat"))
        val store = ArsenalStore(File(folder.root, "arsenal.dat"), ledger)
        assertNull(store.openDeveloperCrates(1, DepotCurrency.GEMS, ArsenalSlot.BODY))
        ledger.developerUnlocked = true
        ledger.accountAtHome = false
        assertNull(store.openDeveloperCrates(10, DepotCurrency.GEMS, ArsenalSlot.BODY))
        ledger.accountAtHome = true
        val before = store.state.value.nextId
        val items = checkNotNull(store.openDeveloperCrates(32, DepotCurrency.GEMS, ArsenalSlot.BODY))
        assertEquals(32, items.size)
        assertEquals(32, items.map { it.id }.toSet().size)
        for ((i, item) in items.withIndex()) {
            assertEquals(ArsenalMarket.crateItem(before + i, DepotCurrency.GEMS, ArsenalSlot.BODY).copy(testOnly = true), item)
            assertTrue(item.rarity.ordinal >= ArsenalRarity.RARE.ordinal)
        }
        val item = items.first()
        val dismantle = checkNotNull(store.forgeQuote(item.id, ArsenalForgeAction.DISMANTLE))
        assertEquals(0, dismantle.goldReward)
        assertEquals(0, dismantle.gemReward)
        assertTrue(store.equip(0, ArsenalSlot.BODY, item.id))
        assertEquals(item, store.state.value.snapshot().items.single())

        assertNull(store.openDeveloperCrates(0, DepotCurrency.GEMS, null))
        assertNull(store.openDeveloperCrates(1001, DepotCurrency.GEMS, null))
        assertEquals(0, ledger.state.value.gold)
        assertEquals(0, ledger.state.value.gems)
    }
    @Test fun activeProfileShortcutsGenerateTenHundredAndThousandWithoutInfiniteCurrency() {
        val file = File(folder.root, "playtest-ledger.dat")
        val ledger = LedgerStore(file).apply { developerUnlocked = true }
        val inventoryFile = File(folder.root, "playtest-arsenal.dat")
        val store = ArsenalStore(inventoryFile, ledger)
        for (total in listOf(10, 100, 1000)) {
            val items = checkNotNull(store.openDeveloperCrates(total, DepotCurrency.GOLD, null))
            assertEquals(total, items.size)
            assertTrue(items.all { it.testOnly })
        }
        assertEquals(1110, store.state.value.items.size)
        val reloaded = LedgerStore(file)
        assertEquals(0, reloaded.state.value.gold)
        assertEquals(0, reloaded.state.value.gems)
        assertEquals(store.state.value.items, ArsenalStore(inventoryFile, reloaded).state.value.items)
    }

    @Test fun failedCustomBatchDoesNotAdvanceInventoryAndCanBeRetried() {
        val file = File(folder.root, "playtest-ledger.dat")
        val ledger = LedgerStore(file).apply { developerUnlocked = true }
        val store = ArsenalStore(File(folder.root, "playtest-arsenal.dat"), ledger)
        val before = store.state.value
        val pendingFile = folder.newFolder("playtest-ledger.dat.new")
        assertNull(store.openDeveloperCrates(137, DepotCurrency.GEMS, ArsenalSlot.BODY))
        assertEquals(before, store.state.value)
        assertTrue(pendingFile.delete())
        val rewards = checkNotNull(store.openDeveloperCrates(137, DepotCurrency.GEMS, ArsenalSlot.BODY))
        assertEquals((before.nextId until before.nextId + 137).toList(), rewards.map { it.id })
        assertEquals(before.items.size + 137, store.state.value.items.size)
    }
}
