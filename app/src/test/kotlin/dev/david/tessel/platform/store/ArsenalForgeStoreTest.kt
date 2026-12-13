package dev.david.tessel.platform.store

import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.PassiveExpansion
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.rng.Rng
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.stats.Ledger
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArsenalForgeStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val body = ArsenalItem(
        1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, 9, paletteId = 3,
        modifiers = listOf(ArsenalModifier(ArsenalStat.HULL, 8), ArsenalModifier(ArsenalStat.RESISTANCE, 5)),
    )
    private val vents = ArsenalItem(2, ArsenalArchetype.SPOKED_VENTS, ArsenalRarity.EPIC, 6, paletteId = 3)
    private val barrel = ArsenalItem(3, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.LEGENDARY, 7, paletteId = 5)
    private val walletFile get() = File(folder.root, "ledger.dat")
    private val sidecar get() = File(folder.root, "legacy-arsenal.dat")

    private fun inventory(vararg items: ArsenalItem) = ArsenalInventory(
        items = items.associateBy { it.id }, nextId = items.maxOf { it.id } + 1,
    )

    private fun bind(initial: ArsenalInventory, gold: Int, gems: Int): Pair<LedgerStore, ArsenalStore> {
        walletFile.writeBytes(Ledger().apply {
            check(creditAccount(gold, gems))
            arsenalInventory = initial
        }.write())
        val account = LedgerStore(walletFile)
        return account to ArsenalStore(sidecar, account)
    }

    private fun ArsenalStore.quote(item: ArsenalItem, action: ArsenalForgeAction) =
        requireNotNull(forgeQuote(item.id, action))

    @Test fun staleQuoteAndMixedFundsCannotCommitPartialChanges() {
        val (wallet, store) = bind(inventory(body), 200, 0)
        val beforeLock = store.quote(body, ArsenalForgeAction.REROLL)
        assertTrue(store.setModifierLocked(body.id, 0, true))
        assertNull(store.forge(beforeLock))
        val locked = store.quote(body, ArsenalForgeAction.REROLL)
        assertTrue(locked.gold > 0 && locked.gems > 0)
        assertNull(store.forge(locked))
        assertEquals(200, wallet.state.value.gold)
        assertEquals(0, wallet.state.value.gems)
        assertEquals(locked.item, store.state.value.items[body.id])

        wallet.grantTestCurrency(0, locked.gems)
        wallet.settle()
        wallet.accountAtHome = false
        assertNull(store.forge(locked))
        assertFalse(store.setModifierLocked(body.id, 0, false))
        wallet.accountAtHome = true
        val obstruction = File(folder.root, "ledger.dat.new").apply { check(mkdir()) }
        assertNull(store.forge(locked))
        assertEquals(200, wallet.state.value.gold)
        assertEquals(locked.gems, wallet.state.value.gems)
        assertTrue(obstruction.delete())
        val result = requireNotNull(store.forge(locked))
        val rerolled = requireNotNull(result.item)
        assertEquals(locked.item.modifiers.first(), rerolled.modifiers.first())
        assertEquals(locked.item.durability - 1, rerolled.durability)
        assertEquals(locked.item.modifiers.size + result.filledModifiers, rerolled.modifiers.size)
        assertTrue(rerolled.modifiers.size <= rerolled.modifierCapacity)
        assertEquals(body.rarity, rerolled.rarity)
        assertEquals(body.paletteId, rerolled.paletteId)
        assertNull(store.forge(locked))
        val saved = LedgerStore(walletFile).state.value
        assertEquals(200 - locked.gold, saved.gold)
        assertEquals(0, saved.gems)
        assertEquals(rerolled, saved.arsenalInventory!!.items[body.id])
    }

    @Test fun lastSafeForgeCracksWithoutDisablingGearOrChargingForUnlocks() {
        val nearZero = body.copy(durability = 1, modifiers = List(body.modifierCapacity) {
            ArsenalModifier(ArsenalStat.HULL, 8)
        })
        val original = inventory(nearZero, vents)
        val preset = original.presets.first().copy(slots = mapOf(body.slot to body.id, vents.slot to vents.id))
        val equipped = original.copy(presets = listOf(preset) + original.presets.drop(1))
        val (wallet, store) = bind(equipped, 200, 100)
        assertNotNull(store.quote(body, ArsenalForgeAction.REPAIR).blocked)
        val safe = store.quote(body, ArsenalForgeAction.REROLL)
        assertEquals(0, safe.breakChanceBp)
        val cracked = requireNotNull(store.forge(safe)?.item)
        assertEquals(ArsenalCondition.CRACKED, cracked.condition)
        assertNull(store.quote(cracked, ArsenalForgeAction.REPAIR).blocked)
        assertEquals(setOf(body.id, vents.id), store.state.value.snapshot().items.map { it.id }.toSet())
        assertTrue(store.equip(1, body.slot, body.id))

        val originalWallet = wallet.state.value.gold to wallet.state.value.gems
        cracked.modifiers.indices.forEach { index -> assertTrue(store.setModifierLocked(body.id, index, true)) }
        assertTrue(store.quote(body, ArsenalForgeAction.REROLL).gems > 0)
        assertNotNull(store.quote(body, ArsenalForgeAction.REROLL).blocked)
        assertTrue(store.unlockAllModifiers(body.id))
        val risky = store.quote(body, ArsenalForgeAction.REROLL)
        assertTrue(risky.breakChanceBp > 0)
        assertEquals(0, risky.gems)
        assertNull(risky.blocked)
        assertEquals(originalWallet, wallet.state.value.gold to wallet.state.value.gems)
        assertEquals(ArsenalCondition.CRACKED, LedgerStore(walletFile).state.value.arsenalInventory?.items?.get(body.id)?.condition)
    }

    @Test fun historicalDisableFlagReadsAsBrokenWhileUnflaggedZeroRemainsUsable() {
        val crackedPayload = ArsenalForgeCodec.encode(body.copy(durability = 0))
        val historicalPayload = crackedPayload.clone().apply { set(2, 1) }
        val converted = ArsenalForgeCodec.read(ByteBuffer.wrap(historicalPayload), body)
        val worn = ArsenalForgeCodec.read(ByteBuffer.wrap(crackedPayload), body)
        assertEquals(ArsenalCondition.BROKEN, converted.condition)
        assertEquals(ArsenalCondition.CRACKED, worn.condition)
        assertEquals(0, converted.bonus(ArsenalStat.HULL, TankEvolution.BASIC))
        assertEquals(8, worn.bonus(ArsenalStat.HULL, TankEvolution.BASIC))
        assertArrayEquals(historicalPayload, ArsenalForgeCodec.encode(converted))
    }

    @Test fun destructiveRerollCommitsCostsAndPrunesEveryPresetWithoutDeletingOtherGear() {
        val worn = (0L..100).asSequence().map { body.copy(durability = 0, forgeRevision = it) }.first { candidate ->
            ArsenalForge.commit(ArsenalForge.quote(inventory(candidate), candidate.id, ArsenalForgeAction.REROLL)!!)!!.destroyed
        }
        val original = inventory(worn, vents, barrel)
        val slots = mapOf(body.slot to body.id, vents.slot to vents.id, barrel.slot to barrel.id)
        val equipped = original.copy(presets = original.presets.map { it.copy(slots = slots) }, favorites = setOf(body.id))
        val (wallet, store) = bind(equipped, 200, 100)
        val running = store.state.value.snapshot()
        val risky = store.quote(body, ArsenalForgeAction.REROLL)
        val obstruction = File(folder.root, "ledger.dat.new").apply { check(mkdir()) }
        assertNull(store.forge(risky))
        assertEquals(200, wallet.state.value.gold)
        assertEquals(worn, store.state.value.items[body.id])
        assertTrue(obstruction.delete())
        val outcome = requireNotNull(store.forge(risky))
        assertTrue(outcome.destroyed)
        assertNull(outcome.item)
        assertEquals(worn, running.items.single { it.id == worn.id })
        assertNull(store.forge(risky))
        val restoredWallet = LedgerStore(walletFile)
        val restored = ArsenalStore(sidecar, restoredWallet)
        assertEquals(setOf(vents.id, barrel.id), restored.state.value.items.keys)
        assertTrue(restored.state.value.favorites.isEmpty())
        assertTrue(restored.state.value.presets.all { it.slots == mapOf(barrel.slot to barrel.id) })
        assertNull(restored.forgeQuote(body.id, ArsenalForgeAction.REPAIR))
        assertNull(restored.forgeQuote(body.id, ArsenalForgeAction.DISMANTLE))
        assertEquals(200 - risky.gold, restoredWallet.state.value.gold)
        assertEquals(100 - risky.gems, restoredWallet.state.value.gems)
    }

    @Test fun legacyBrokenGearMigratesOnceAsRepairableCrackedWithAssignments() {
        val old = body.copy(durability = 0, broken = true, forgeRevision = 17)
        val original = inventory(old, vents)
        val slots = mapOf(body.slot to body.id, vents.slot to vents.id)
        val equipped = original.copy(presets = original.presets.map { it.copy(slots = slots) })
        val (_, store) = bind(equipped, 200, 100)
        val repair = store.quote(body, ArsenalForgeAction.REPAIR)
        assertEquals(old.copy(broken = false), repair.item)
        assertNull(repair.blocked)
        assertEquals(setOf(body.id, vents.id), store.state.value.snapshot().items.map { it.id }.toSet())
        assertEquals(repair.item, LedgerStore(walletFile).state.value.arsenalInventory?.items?.get(body.id))
        assertEquals(repair.item, ArsenalStore(sidecar, LedgerStore(walletFile)).quote(body, ArsenalForgeAction.REPAIR).item)
    }

    @Test fun bulkCleanupCanClearAnInfiniteWalletInventoryWithoutPayout() {
        val (wallet, store) = bind(inventory(body, vents, barrel).copy(favorites = setOf(body.id)), 40, 4)
        wallet.setTestWallet(gold = true, gems = false)
        val quote = store.bulkDismantleQuote()
        assertEquals(2, quote.count)
        assertEquals(0, quote.gold)
        assertEquals(0, quote.gems)
        assertTrue(store.dismantleUnprotected(quote))
        assertEquals(setOf(body.id), store.state.value.items.keys)
        wallet.setTestWallet(gold = false, gems = false)
        assertEquals(40, wallet.state.value.gold)
        assertEquals(4, wallet.state.value.gems)
    }

    @Test fun bulkCleanupCanFillRemainingWalletSpaceAndClearTheInventory() {
        val (wallet, store) = bind(inventory(body), Int.MAX_VALUE - 1, PassiveExpansion.MAX_GEMS)
        val quote = store.bulkDismantleQuote()
        assertEquals(1, quote.count)
        assertEquals(1, quote.gold)
        assertEquals(0, quote.gems)
        assertTrue(quote.rewardsLimited)
        assertTrue(store.dismantleUnprotected(quote))
        assertTrue(store.state.value.items.isEmpty())
        assertEquals(Int.MAX_VALUE, wallet.state.value.gold)
        assertEquals(PassiveExpansion.MAX_GEMS, wallet.state.value.gems)
    }

    @Test fun bulkQuoteProtectsAllPresetsAndFavoritesAndCommitsOnlyOnceAfterDiskRecovery() {
        val mythic = body.copy(id = 4)
        val testGear = barrel.copy(id = 5, testOnly = true)
        val original = inventory(body, vents, barrel, mythic, testGear)
        val protected = original.copy(
            favorites = setOf(vents.id),
            presets = original.presets.map { it.copy(slots = mapOf(body.slot to body.id)) },
        )
        val (wallet, store) = bind(protected, 40, 4)
        val quote = store.bulkDismantleQuote()
        assertEquals(3, quote.count)
        val rewards = listOf(barrel, mythic, testGear).map { store.quote(it, ArsenalForgeAction.DISMANTLE) }
        assertEquals(rewards.sumOf { it.goldReward }, quote.gold)
        assertEquals(rewards.sumOf { it.gemReward }, quote.gems)
        assertTrue(quote.gems > 0)
        assertTrue(store.equip(2, barrel.slot, barrel.id))
        assertFalse(store.dismantleUnprotected(quote))
        assertTrue(store.equip(2, barrel.slot, null))
        val obstruction = File(folder.root, "ledger.dat.new").apply { check(mkdir()) }
        assertFalse(store.dismantleUnprotected(quote))
        assertEquals(40, wallet.state.value.gold)
        assertEquals(5, store.state.value.items.size)
        assertTrue(obstruction.delete())
        assertTrue(store.dismantleUnprotected(quote))
        assertFalse(store.dismantleUnprotected(quote))
        val restoredWallet = LedgerStore(walletFile)
        val restored = ArsenalStore(sidecar, restoredWallet)
        assertEquals(setOf(body.id, vents.id), restored.state.value.items.keys)
        assertEquals(0, restored.bulkDismantleQuote().count)
        assertEquals(40 + quote.gold, restoredWallet.state.value.gold)
        assertEquals(4 + quote.gems, restoredWallet.state.value.gems)
    }

    @Test fun favoriteAndAnyPresetPreventSalvageAndWalletIsCreditedOnce() {
        val original = inventory(body)
        val (wallet, store) = bind(original, 10, 0)
        val initial = store.quote(body, ArsenalForgeAction.DISMANTLE)
        assertTrue(initial.goldReward > 0 && initial.gemReward > 0)
        assertTrue(store.setFavorite(body.id, true))
        assertNotNull(store.quote(body, ArsenalForgeAction.DISMANTLE).blocked)
        assertNull(store.forge(initial))
        assertTrue(store.setFavorite(body.id, false))
        assertTrue(store.equip(2, body.slot, body.id))
        assertNull(store.forge(initial))
        assertTrue(store.equip(2, body.slot, null))
        assertTrue(store.forge(initial) != null)
        assertNull(store.forge(initial))
        val restored = LedgerStore(walletFile).state.value
        assertEquals(10 + initial.goldReward, restored.gold)
        assertEquals(initial.gemReward, restored.gems)
        assertTrue(restored.arsenalInventory!!.items.isEmpty())
        assertEquals(restored.gold, wallet.state.value.gold)
    }

    @Test fun infiniteGoldCanPayForForgeAndOnlyRealGemsAreDebited() {
        val (wallet, store) = bind(inventory(body), 150, 0)
        wallet.setTestWallet(gold = true, gems = false)
        assertTrue(store.setModifierLocked(body.id, 0, true))
        val locked = store.quote(body, ArsenalForgeAction.REROLL)
        assertTrue(locked.gold > 0 && locked.gems > 0)
        assertNull(store.forge(locked))
        wallet.grantTestCurrency(0, locked.gems)
        assertNotNull(store.forge(locked))
        assertNull(store.forge(locked))
        val reopened = LedgerStore(walletFile).state.value
        assertEquals(150, reopened.gold)
        assertEquals(0, reopened.gems)
        assertEquals(locked.item.forgeRevision + 1, reopened.arsenalInventory?.items?.get(body.id)?.forgeRevision)
        assertEquals(store.state.value, reopened.arsenalInventory)
    }

    @Test fun onlyInfiniteGemsPaysForRepairWithoutDebitingTheWallet() {
        val cracked = body.copy(durability = 0)
        val (wallet, store) = bind(inventory(cracked), 13, 0)
        wallet.setTestWallet(gold = true, gems = false)
        val repair = store.quote(cracked, ArsenalForgeAction.REPAIR)
        assertTrue(repair.gems > 0)
        assertNull(store.forge(repair))
        wallet.setTestWallet(gold = false, gems = true)
        assertNotNull(store.forge(repair))
        val reopened = LedgerStore(walletFile).state.value
        assertEquals(13, reopened.gold)
        assertEquals(0, reopened.gems)
        assertEquals(body.durability, reopened.arsenalInventory?.items?.get(body.id)?.durability)
    }

    @Test fun sandboxCanGenerateEmptyAndMaxItemsButCannotAlterRealSave() {
        val (_, store) = bind(inventory(body), 200, 10)
        assertNull(store.generateForgeTestItem(ArsenalSlot.BODY, ArsenalRarity.MYTHIC))
        assertFalse(store.configureForgeTestItem(body.id, 0, broken = true))
        val sandbox = ArsenalStore(ArsenalInventory())
        val empty = requireNotNull(sandbox.generateForgeTestItem(ArsenalSlot.MODULE, ArsenalRarity.MYTHIC, modifierCount = 0))
        assertTrue(empty.modifiers.isEmpty())
        var filled = empty
        repeat(empty.durability) {
            if (filled.modifiers.isEmpty()) {
                val quote = sandbox.quote(filled, ArsenalForgeAction.REROLL)
                assertEquals(0, quote.gems)
                assertTrue(quote.gold > 0 && quote.emptySlotFillChanceBp > 0)
                filled = requireNotNull(sandbox.forge(quote)?.item)
            }
        }
        assertTrue(filled.modifiers.isNotEmpty())
        assertTrue(filled.modifiers.all { ArsenalCatalog.canRollModifier(filled.slot, it.stat) })
        assertEquals(empty.rarity, filled.rarity)
        assertTrue(sandbox.setModifierLocked(filled.id, 0, true))
        assertTrue(sandbox.setModifierLocked(filled.id, 0, false))
        assertTrue(sandbox.configureForgeTestItem(filled.id, 0, broken = true))
        assertNotNull(sandbox.forge(sandbox.quote(filled, ArsenalForgeAction.REPAIR)))
        val max = requireNotNull(sandbox.generateForgeTestItem(ArsenalSlot.MODULE, ArsenalRarity.MYTHIC,
            modifierCount = ArsenalRarity.MYTHIC.modifierCapacity, maxValues = true))
        assertEquals(max.modifierCapacity, max.modifiers.size)
        assertTrue(max.modifiers.all { it.value == it.stat.rollRange(max.rarity).last })
        assertEquals(0, sandbox.quote(max, ArsenalForgeAction.REROLL).emptySlotFillChanceBp)
        assertTrue(max.modifiers.indices.all { sandbox.setModifierLocked(max.id, it, true) })
        assertNotNull(sandbox.quote(max, ArsenalForgeAction.REROLL).blocked)
    }

    @Test fun allLockedModifiersStillAllowFillAndStayExactWhenNewSlotsAppear() {
        val locked = body.copy(modifiers = body.modifiers.map { it.copy(locked = true) })
        val quote = requireNotNull(ArsenalForge.quote(inventory(locked), locked.id, ArsenalForgeAction.REROLL))
        assertNull(quote.blocked)
        assertTrue(quote.gold > 0 && quote.gems > 0 && quote.emptySlotFillChanceBp > 0)
        val filled = requireNotNull(ArsenalForge.commit(quote.copy(emptySlotFillChanceBp = 10_000), Rng(8)))
        val full = requireNotNull(filled.item)
        assertEquals(full.modifierCapacity, full.modifiers.size)
        assertEquals(locked.modifiers, full.modifiers.take(locked.modifiers.size))
        assertEquals(full.modifierCapacity - locked.modifiers.size, filled.filledModifiers)
        assertEquals(filled.filledModifiers, filled.changedModifiers)
        assertTrue(full.modifiers.drop(locked.modifiers.size).none { it.locked })
        assertEquals(locked.durability - 1, full.durability)
    }

    @Test fun fillingAllEmptySlotsAllowsRepeatedStatTypes() {
        val empty = body.copy(modifiers = emptyList())
        val quote = requireNotNull(ArsenalForge.quote(inventory(empty), empty.id, ArsenalForgeAction.REROLL))
            .copy(emptySlotFillChanceBp = 10_000)
        val outcomes = (1L..16L).map { seed ->
            requireNotNull(ArsenalForge.commit(quote, Rng(seed))?.item).modifiers
        }
        assertTrue(outcomes.all { it.size == empty.modifierCapacity })
        assertTrue(outcomes.any { rolls -> rolls.map { it.stat }.distinct().size < rolls.size })
    }

    @Test fun noChangeStillConsumesOneSafeRerollAndAdvancesItsRevision() {
        val quote = requireNotNull(ArsenalForge.quote(inventory(body), body.id, ArsenalForgeAction.REROLL))
        val result = requireNotNull(ArsenalForge.commit(
            quote.copy(replacementChanceBp = 0, emptySlotFillChanceBp = 0), Rng(3),
        ))
        val unchanged = requireNotNull(result.item)
        assertEquals(0, result.changedModifiers)
        assertEquals(body.modifiers, unchanged.modifiers)
        assertEquals(body.durability - 1, unchanged.durability)
        assertEquals(body.forgeRevision + 1, unchanged.forgeRevision)
    }

    @Test fun twoRequestsUsingTheSameQuoteChargeAndRerollOnce() {
        val (wallet, store) = bind(inventory(body), 500, 100)
        val quote = store.quote(body, ArsenalForgeAction.REROLL)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val attempts = List(2) { executor.submit<Boolean> {
                check(start.await(5, TimeUnit.SECONDS))
                store.forge(quote) != null
            } }
            start.countDown()
            assertEquals(1, attempts.count { it.get(10, TimeUnit.SECONDS) })
            assertEquals(500 - quote.gold, wallet.state.value.gold)
            assertEquals(body.forgeRevision + 1, store.state.value.items[body.id]?.forgeRevision)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun encodedWearRemainsExactWhenConfiguredDefaultIncreases() {
        val prior = body.copy(durability = 7, forgeRevision = 2)
        assertTrue(prior.durability < prior.rarity.forgeDurability)
        val inventory = inventory(prior)
        val recovered = requireNotNull(ArsenalFile.decode(ArsenalFile.encode(inventory)))
        assertEquals(prior, recovered.items.getValue(prior.id))
    }

    @Test fun oldPaletteInventoryAndSoloSnapshotReadWithOriginalAffinityValues() {
        val original = inventory(vents, barrel)
        val legacyBytes = ArsenalFile.encode(original)
        assertEquals(6, legacyBytes[4].toInt())
        val migrated = requireNotNull(ArsenalFile.decode(legacyBytes))
        assertEquals(original.items.getValue(barrel.id), migrated.items.getValue(barrel.id))
        val movedVents = migrated.items.getValue(vents.id)
        assertEquals(1, movedVents.modifiers.size)
        assertEquals(vents, movedVents.copy(modifiers = emptyList()))
        assertEquals(7, migrated.items.getValue(barrel.id).bonus(ArsenalStat.RANGE, TankEvolution.PRISM))
        assertEquals(barrel.rarity.forgeDurability, migrated.items.getValue(barrel.id).durability)
        assertEquals(migrated, ArsenalFile.decode(ArsenalFile.encode(migrated)))

        val originalRun = World(seed = 6)
        originalRun.reset(1, 6, Difficulty.NORMAL)
        originalRun.players.applySoloArsenal(ArsenalLoadout(listOf(barrel)), newRun = true)
        val oldCheckpoint = originalRun.capture().write()
        assertEquals(4, oldCheckpoint[2].toInt())
        val restored = requireNotNull(Checkpoint.read(oldCheckpoint))
        assertEquals(listOf(barrel), restored.soloArsenal.items)
        assertArrayEquals(oldCheckpoint, restored.write())

        val changed = barrel.copy(modifiers = listOf(ArsenalModifier(ArsenalStat.DAMAGE, 10, true)), forgeRevision = 1)
        originalRun.players.applySoloArsenal(ArsenalLoadout(listOf(changed)), newRun = false)
        val newCheckpoint = originalRun.capture().write()
        assertEquals(5, newCheckpoint[2].toInt())
        val reopened = requireNotNull(Checkpoint.read(newCheckpoint))
        assertEquals(listOf(changed), reopened.soloArsenal.items)
        assertArrayEquals(newCheckpoint, reopened.write())
    }
}
