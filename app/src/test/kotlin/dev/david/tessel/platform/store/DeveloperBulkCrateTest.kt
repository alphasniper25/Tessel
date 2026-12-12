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
        assertNull(store.openDeveloperCrateBatch(1, DepotCurrency.GEMS, ArsenalSlot.BODY))
        ledger.developerUnlocked = true
        ledger.setTestWallet(gold = false, gems = true)
        val before = store.state.value.nextId
        val items = checkNotNull(store.openDeveloperCrateBatch(32, DepotCurrency.GEMS, ArsenalSlot.BODY))
        assertEquals(32, items.size)
        assertEquals(32, items.map { it.id }.toSet().size)
        for ((i, item) in items.withIndex()) {
            assertEquals(ArsenalMarket.crateItem(before + i, DepotCurrency.GEMS, ArsenalSlot.BODY).copy(testOnly = true), item)
            assertTrue(item.rarity.ordinal >= ArsenalRarity.RARE.ordinal)
        }
        assertNull(store.openDeveloperCrateBatch(1, DepotCurrency.GOLD, ArsenalSlot.BODY))
        assertNull(store.openDeveloperCrateBatch(0, DepotCurrency.GEMS, null))
        assertNull(store.openDeveloperCrateBatch(33, DepotCurrency.GEMS, null))
        ledger.setTestWallet(gold = false, gems = false)
        assertEquals(0, ledger.state.value.gold)
        assertEquals(0, ledger.state.value.gems)
    }
    @Test fun playtestShortcutsGenerateTenHundredAndThousandWithoutInfiniteCurrency() {
        val file = File(folder.root, "playtest-ledger.dat")
        val ledger = LedgerStore(file, isolatedPlaytest = true).apply { developerUnlocked = true }
        val inventoryFile = File(folder.root, "playtest-arsenal.dat")
        val store = ArsenalStore(inventoryFile, ledger)
        for (total in listOf(10, 100, 1000)) {
            var remaining = total
            while (remaining > 0) {
                val count = minOf(remaining, ArsenalStore.DEVELOPER_BATCH)
                val batch = checkNotNull(store.openDeveloperCrateBatch(count, DepotCurrency.GOLD, null))
                assertEquals(count, batch.size)
                assertTrue(batch.all { it.testOnly })
                remaining -= count
            }
        }
        assertEquals(1110, store.state.value.items.size)
        val reloaded = LedgerStore(file, isolatedPlaytest = true)
        assertEquals(0, reloaded.state.value.gold)
        assertEquals(0, reloaded.state.value.gems)
        assertEquals(store.state.value.items, ArsenalStore(inventoryFile, reloaded).state.value.items)
    }
}
