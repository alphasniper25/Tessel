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

    @Test fun productionItemsAndNormalSalvageWithoutDebit() {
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
            assertEquals(ArsenalMarket.crateItem(before + i, DepotCurrency.GEMS, ArsenalSlot.BODY), item)
            assertTrue(item.rarity.ordinal >= ArsenalRarity.RARE.ordinal)
        }
        val item = items.first()
        val dismantle = checkNotNull(store.forgeQuote(item.id, ArsenalForgeAction.DISMANTLE))
        assertTrue(dismantle.goldReward > 0)
        assertEquals(dev.david.tessel.core.balance.GameBalance.Arsenal.Forge[item.rarity.id].dismantleGems, dismantle.gemReward)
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
            assertTrue(items.none { it.testOnly })
        }
        assertEquals(1110, store.state.value.items.size)
        val reloaded = LedgerStore(file)
        assertEquals(0, reloaded.state.value.gold)
        assertEquals(0, reloaded.state.value.gems)
        assertEquals(store.state.value.items, ArsenalStore(inventoryFile, reloaded).state.value.items)
    }

    @Test fun tankUnlockAndThousandCrateBatchCanPersistOnTheSameProfile() {
        val file = File(folder.root, "ledger.dat")
        val arsenalFile = File(folder.root, "arsenal.dat")
        val account = LedgerStore(file).apply { developerUnlocked = true }
        val store = ArsenalStore(arsenalFile, account)
        val items = checkNotNull(store.openDeveloperCrates(1000, DepotCurrency.GOLD, null))
        assertTrue(account.maxTankTree() > 0)
        val restored = LedgerStore(file)
        for (frame in dev.david.tessel.core.content.TankEvolution.entries) {
            assertTrue(frame.name, restored.state.value.ownsTank(frame))
            for (ability in dev.david.tessel.core.content.TankAbilityRoster.forClass(frame)) {
                assertTrue(restored.state.value.abilityUnlocked(frame, ability.choice))
            }
        }
        assertEquals(items.associateBy { it.id }, ArsenalStore(arsenalFile, restored).state.value.items)
        assertEquals(0, restored.state.value.gold)
        assertEquals(0, restored.state.value.gems)
    }

    @Test fun normalAndShortcutEquipmentSurviveTheSameTwoSeatStartAndCheckpoint() {
        val ledger = LedgerStore(File(folder.root, "ledger.dat")).apply {
            developerUnlocked = true
            assertTrue(applyPurchaseTotals(checkNotNull(purchaseWallet()), 1_000, 0))
        }
        val store = ArsenalStore(File(folder.root, "arsenal.dat"), ledger)
        val offer = store.marketView(1000).crates.first { it.currency == DepotCurrency.GOLD && it.quantity == 1 }
        val normal = checkNotNull(store.buyCrates(offer)).single()
        val shortcut = checkNotNull(store.openDeveloperCrates(1, DepotCurrency.GEMS, ArsenalSlot.BODY)).single()
        assertNotEquals(normal.id, shortcut.id)
        assertFalse(normal.testOnly)
        assertFalse(shortcut.testOnly)
        val expected = listOf(ArsenalLoadout(listOf(normal)), ArsenalLoadout(listOf(shortcut)))
        val wire = dev.david.tessel.core.net.Wire
        val difficulty = dev.david.tessel.core.content.Difficulty.NORMAL
        val started = wire.readStart(wire.start(difficulty.ordinal, 1, 2, expected))
        assertEquals(expected, started.equipment)
        val world = dev.david.tessel.core.sim.World(19).apply {
            reset(2, 19, difficulty)
            enableCoopCampaignSkills()
            for ((seat, kit) in started.equipment.withIndex()) {
                players.applyArsenal(seat, kit, newRun = true, progress = ArsenalRunProgress.EMPTY)
            }
        }
        val saved = checkNotNull(dev.david.tessel.core.sim.Checkpoint.read(world.capture().write()))
        world.restore(saved, 20) { true }
        assertEquals(expected, world.players.arsenalLoadouts.take(2))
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
