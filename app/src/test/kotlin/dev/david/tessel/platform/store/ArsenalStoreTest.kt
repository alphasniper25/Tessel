package dev.david.tessel.platform.store

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.RunEntry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class ArsenalStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private fun saveFile() = File(folder.root, "arsenal.bin")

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

    @Test fun fusionRevalidatesAllPresetsAndFavoritesAndCannotConsumeTwice() {
        val file = saveFile()
        val store = ArsenalStore(file)
        val materials = (10L..12L).map { store.claimDailyCrate(it)!! }
        val ids = materials.map { it.id }
        val quote = store.fusionQuote(ids)!!
        val item = materials.first()
        assertTrue(store.equip(2, item.slot, item.id))
        assertNull(store.fuse(quote))
        assertTrue(store.equip(2, item.slot, null))
        assertTrue(store.setFavorite(item.id, true))
        assertNull(store.fuse(quote))
        assertTrue(store.setFavorite(item.id, false))

        assertEquals(quote.output, store.fuse(quote))
        val loaded = ArsenalStore(file)
        assertEquals(listOf(quote.output), loaded.state.value.items.values.toList())
        assertNull(loaded.fuse(quote))
        assertTrue(loaded.claimDailyCrate(13)!!.id > quote.output.id)
    }

    @Test fun unavailableDiskLeavesMaterialsAndQuoteUsableAfterRetry() {
        val file = saveFile()
        val store = ArsenalStore(file)
        val ids = (15L..17L).map { store.claimDailyCrate(it)!!.id }
        val quote = store.fusionQuote(ids)!!
        val backup = folder.root.toPath().resolve("arsenal-backup.bin")
        Files.move(file.toPath(), backup)
        Files.createDirectory(file.toPath())
        assertNull(store.fuse(quote))
        assertEquals(ids, store.state.value.items.keys.toList())
        Files.delete(file.toPath())
        Files.move(backup, file.toPath())
        assertEquals(quote.output, store.fuse(quote))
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

    @Test fun challengeRewardsUseCountedProgressAndSurviveFusionWithoutDuplicateClaims() {
        val file = saveFile()
        val store = ArsenalStore(file)
        val ledger = Ledger()
        val before = ArsenalChallengeProgress.fromLedger(ledger)
        ledger.record(RunEntry(
            endedAt = 1, difficulty = Difficulty.NORMAL, stage = 50, seconds = 100, score = 1000,
            kills = 100, coins = 10, bosses = 1, players = 1, killedBy = -1, left = false, damage = 100,
            shots = 20, hitsTaken = 2, downed = 0, revives = 0, upgrades = 3, won = true,
        ))
        ledger.setTestWallet(true, false)
        val whileTesting = ArsenalChallengeProgress.fromLedger(ledger)
        assertNull(store.claimChallenge(ArsenalChallenge.FIRST_BOSS, before))
        assertNull(store.claimChallenge(ArsenalChallenge.FIRST_BOSS, whileTesting))
        ledger.setTestWallet(false, false)
        val progress = ArsenalChallengeProgress.fromLedger(ledger)
        val firstChallenges = listOf(ArsenalChallenge.FIRST_BOSS, ArsenalChallenge.HUNDRED_ENEMIES, ArsenalChallenge.FIRST_VICTORY)
        val granted = firstChallenges.map { challenge ->
            store.claimChallenge(challenge, progress)!!.also { assertEquals(challenge.reward, it.rarity) }
        }
        val result = store.fuse(store.fusionQuote(granted.map { it.id })!!)!!

        val loaded = ArsenalStore(file)
        assertEquals(setOf(result.id), loaded.state.value.items.keys)
        assertEquals(firstChallenges.toSet(), loaded.state.value.claimedChallenges)
        for (challenge in firstChallenges) assertNull(loaded.claimChallenge(challenge, progress))
    }

    @Test fun versionOneInventoryLoadsWithoutAnyChallengeClaims() {
        val file = saveFile()
        val store = ArsenalStore(file)
        val item = store.claimDailyCrate(22)!!
        assertTrue(store.equip(0, item.slot, item.id))
        val initial = file.readBytes()
        val legacy = initial.copyOf(initial.size - 11).also { it[4] = 1 }
        file.writeBytes(legacy)

        val loaded = ArsenalStore(file)
        assertTrue(loaded.available)
        assertEquals(listOf(item), loaded.state.value.snapshot().items)
        assertTrue(loaded.state.value.claimedChallenges.isEmpty())
        assertTrue(loaded.renamePreset(0, "Renamed"))
        assertEquals(3, file.readBytes()[4].toInt())
    }
}
