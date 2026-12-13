package dev.david.tessel.platform.store

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalFile
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalMarket
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.RunEntry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class ArsenalStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private fun saveFile() = File(folder.root, "arsenal.bin")
    private fun ledgerFile() = File(folder.root, "ledger.dat")
    private fun account(gold: Int = 0): LedgerStore {
        ledgerFile().writeBytes(Ledger().apply { grantTestCurrency(gold, 0) }.write())
        return LedgerStore(ledgerFile())
    }

    @Test fun freshAndPersistedPresetsRemainIndependentWithSharedItems() {
        val file = saveFile()
        val store = ArsenalStore(file)
        assertTrue(store.available)
        assertEquals(3, store.state.value.presets.size)
        assertTrue(store.state.value.snapshot().items.isEmpty())
        assertFalse(file.exists())

        val item = store.claimDailyCrate(20)!!
        val wrongSlot = ArsenalSlot.entries.first { it != item.slot }
        assertFalse(store.equip(0, wrongSlot, item.id))
        assertTrue(store.equip(0, item.slot, item.id))
        assertTrue(store.equip(2, item.slot, item.id))
        assertTrue(store.selectPreset(2))
        val snapshot = store.state.value.snapshot()
        assertTrue(store.renamePreset(2, "  Beam \u2604  "))
        assertTrue(store.setFavorite(item.id, true))
        assertTrue(store.equip(2, item.slot, null))
        assertEquals(listOf(item), snapshot.items)

        val saved = ArsenalStore(file).state.value
        assertEquals(store.state.value, saved)
        assertEquals("Beam \u2604", saved.presets[2].name)
        assertTrue(saved.snapshot().items.isEmpty())
        assertEquals(listOf(item), saved.snapshot(0).items)
        assertEquals(listOf(item), saved.filtered(item.slot, favoriteOnly = true))
    }

    @Test fun normalAndDeveloperCratesContinuePastTheLegacyCapAndSurviveRestart() {
        val startingItems = (1L..4096L).associateWith {
            ArsenalItem(it, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON, ArsenalRarity.COMMON.rollRange.first)
        }
        val startingInventory = ArsenalInventory(items = startingItems, favorites = setOf(1L), nextId = 4097,
            presets = ArsenalInventory().presets.mapIndexed { index, preset ->
                if (index == 0) preset.copy(slots = mapOf(ArsenalSlot.BODY to 1L)) else preset
            })
        val file = ledgerFile().apply {
            writeBytes(Ledger().apply {
                grantTestCurrency(100_000, 0)
                arsenalInventory = startingInventory
            }.write())
        }
        val account = LedgerStore(file).apply { developerUnlocked = true }
        val store = ArsenalStore(saveFile(), account)
        val offer = ArsenalMarket.crateOffers(store.state.value).first { it.currency == DepotCurrency.GOLD && it.quantity == 10 }
        assertTrue("A normal crate fits at the old 4,096-item limit", offer.canFit)
        val paid = checkNotNull(store.buyCrates(offer))
        val developer = checkNotNull(store.openDeveloperCrates(100, DepotCurrency.GOLD, ArsenalSlot.BODY))
        assertEquals((4097L..4206L).toList(), (paid + developer).map(ArsenalItem::id))
        assertEquals(100_000 - offer.price, account.state.value.gold)

        val reopenedAccount = LedgerStore(file)
        val reopened = ArsenalStore(saveFile(), reopenedAccount)
        assertTrue(reopened.available)
        assertEquals(store.state.value, reopened.state.value)
        assertEquals(4206, reopened.state.value.items.size)
        assertEquals(4207L, reopened.state.value.nextId)
        assertEquals(listOf(1L), reopened.state.value.snapshot().items.map(ArsenalItem::id))
        assertEquals(setOf(1L), reopened.state.value.favorites)
        assertEquals(paid, reopened.pendingCrateReveal()?.second)
        assertEquals(100_000 - offer.price, reopenedAccount.state.value.gold)
        val nextOffer = ArsenalMarket.crateOffers(reopened.state.value).first { it.currency == DepotCurrency.GOLD && it.quantity == 1 }
        assertEquals(4207L, reopened.buyCrates(nextOffer)?.single()?.id)
    }

    @Test fun wideInventoryCountAndKnownFileBoundsAreEnforced() {
        val template = ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON,
            ArsenalRarity.COMMON.rollRange.first)
        val items = (1L..65_537L).associateWith { template.copy(id = it) }
        val inventory = ArsenalInventory(items = items, nextId = 65_538)
        val payload = ArsenalFile.encode(inventory)
        assertEquals(11, payload[4].toInt())
        assertEquals(inventory, ArsenalFile.decode(payload))

        val impossibleCount = payload.copyOf(64)
        ByteBuffer.wrap(impossibleCount).putInt(21, Int.MAX_VALUE)
        assertNull(ArsenalFile.decode(impossibleCount))

        val lastId = Long.MAX_VALUE - 1
        val exhaustedIds = ArsenalInventory(items = mapOf(lastId to template.copy(id = lastId)), nextId = Long.MAX_VALUE)
        assertFalse(exhaustedIds.canAddItems(1))
        assertEquals(exhaustedIds, ArsenalFile.decode(ArsenalFile.encode(exhaustedIds)))
    }

    @Test fun competingDailyClaimsPersistOneItemAcrossRelaunch() {
        val file = saveFile()
        val store = ArsenalStore(file)
        val workers = Executors.newFixedThreadPool(3)
        try {
            val outcomes = workers.invokeAll(List(6) { Callable { store.claimDailyCrate(30) } })
            assertEquals(1, outcomes.count { it.get() != null })
        } finally {
            workers.shutdownNow()
        }
        val loaded = ArsenalStore(file)
        assertEquals(1, loaded.state.value.items.size)
        assertNull(loaded.claimDailyCrate(30))
        assertNull(loaded.claimDailyCrate(29))
    }

    @Test fun corruptFileIsPreservedAndDoesNotStartANewInventory() {
        val file = saveFile()
        val corrupt = byteArrayOf(2, 1, 0)
        file.writeBytes(corrupt)
        val store = ArsenalStore(file)
        assertFalse(store.available)
        assertNull(store.claimDailyCrate(30))
        assertFalse(store.renamePreset(0, "Other"))
        assertArrayEquals(corrupt, file.readBytes())
    }

    @Test fun challengeRewardsUseCountedProgressAndSurviveRestartWithoutDuplicateClaims() {
        val file = saveFile()
        val account = account(gold = 500)
        val store = ArsenalStore(file, account)
        val before = ArsenalChallengeProgress.fromLedger(account.state.value)
        assertNull(store.claimChallenge(ArsenalChallenge.FIRST_BOSS, before))
        account.record(RunEntry(
            endedAt = 1, difficulty = Difficulty.NORMAL, stage = 50, seconds = 100, score = 1000,
            kills = 100, coins = 10, bosses = 1, players = 1, killedBy = -1, left = false, damage = 100,
            shots = 20, hitsTaken = 2, downed = 0, revives = 0, upgrades = 3, won = true,
        ))
        account.setTestWallet(true, false)
        val whileTesting = ArsenalChallengeProgress.fromLedger(account.state.value)
        assertNull(store.claimChallenge(ArsenalChallenge.FIRST_BOSS, whileTesting))
        account.setTestWallet(false, false)
        val progress = ArsenalChallengeProgress.fromLedger(account.state.value)
        val firstChallenges = listOf(ArsenalChallenge.FIRST_BOSS, ArsenalChallenge.HUNDRED_ENEMIES, ArsenalChallenge.FIRST_VICTORY)
        val granted = firstChallenges.map { challenge ->
            store.claimChallenge(challenge, progress)!!.also { assertEquals(challenge.reward, it.rarity) }
        }

        val loaded = ArsenalStore(file, LedgerStore(ledgerFile()))
        assertEquals(granted.map { it.id }.toSet(), loaded.state.value.items.keys)
        assertEquals(firstChallenges.toSet(), loaded.state.value.claimedChallenges)
        for (challenge in firstChallenges) assertNull(loaded.claimChallenge(challenge, progress))
    }

    @Test fun versionOneInventoryLoadsWithoutAnyChallengeClaims() {
        val file = saveFile()
        val item = ArsenalItem(1, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.COMMON, 4)
        val stock = ArsenalInventory(items = mapOf(item.id to item), nextId = 2, lastDailyCrate = 22)
        val equipped = stock.copy(presets = stock.presets.mapIndexed { index, preset ->
            if (index == 0) preset.copy(slots = mapOf(item.slot to item.id)) else preset
        })
        val initial = ArsenalFile.encode(equipped)
        assertEquals(4, initial[4].toInt())
        val legacy = initial.copyOf(initial.size - 12).also { it[4] = 1 }
        file.writeBytes(legacy)

        val loaded = ArsenalStore(file)
        assertTrue(loaded.available)
        assertEquals(listOf(item), loaded.state.value.snapshot().items)
        assertTrue(loaded.state.value.claimedChallenges.isEmpty())
        assertTrue(loaded.renamePreset(0, "Renamed"))
        assertEquals(4, file.readBytes()[4].toInt())
    }
}
