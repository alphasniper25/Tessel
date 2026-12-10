package dev.david.tessel.platform.store

import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.stats.Ledger
import java.io.File
import java.nio.ByteBuffer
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
            grantTestCurrency(gold, gems)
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
        val rerolled = requireNotNull(store.forge(locked)?.item)
        assertEquals(locked.item.modifiers.first(), rerolled.modifiers.first())
        assertEquals(locked.item.durability - 1, rerolled.durability)
        assertEquals(locked.item.modifiers.size, rerolled.modifiers.size)
        assertEquals(body.rarity, rerolled.rarity)
        assertEquals(body.paletteId, rerolled.paletteId)
        assertNull(store.forge(locked))
        val saved = LedgerStore(walletFile).state.value
        assertEquals(200 - locked.gold, saved.gold)
        assertEquals(0, saved.gems)
        assertEquals(rerolled, saved.arsenalInventory!!.items[body.id])
    }

    @Test fun lastSafeForgeCracksWithoutDisablingGearOrChargingForUnlocks() {
        val nearZero = body.copy(durability = 1)
        val original = inventory(nearZero, vents)
        val preset = original.presets.first().copy(slots = mapOf(body.slot to body.id, vents.slot to vents.id))
        val equipped = original.copy(presets = listOf(preset) + original.presets.drop(1))
        val (wallet, store) = bind(equipped, 200, 100)
        val safe = store.quote(body, ArsenalForgeAction.REROLL)
        assertEquals(0, safe.breakChanceBp)
        val cracked = requireNotNull(store.forge(safe)?.item)
        assertEquals(ArsenalCondition.CRACKED, cracked.condition)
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

    @Test fun breakingAndRepairTemporarilyExcludeTheBodyAndChildrenWithoutLosingAssignments() {
        val worn = (0L..100).asSequence().map { body.copy(durability = 0, forgeRevision = it) }.first { candidate ->
            ArsenalForge.commit(ArsenalForge.quote(inventory(candidate), candidate.id, ArsenalForgeAction.REROLL)!!)!!.broken
        }
        val original = inventory(worn, vents, barrel)
        val preset = original.presets.first().copy(slots = mapOf(body.slot to body.id, vents.slot to vents.id, barrel.slot to barrel.id))
        val (wallet, store) = bind(original.copy(presets = listOf(preset) + original.presets.drop(1)), 200, 100)
        val running = store.state.value.snapshot()
        val risky = store.quote(body, ArsenalForgeAction.REROLL)
        assertTrue(risky.breakChanceBp > 0)
        val result = requireNotNull(store.forge(risky))
        assertTrue(result.broken)
        assertEquals(worn.modifiers, result.item!!.modifiers)
        assertEquals(preset, store.state.value.presets.first())
        assertEquals(listOf(barrel), store.state.value.snapshot().items)
        assertEquals(worn, running.items.single { it.id == worn.id })
        assertTrue(store.quote(body, ArsenalForgeAction.FILL).blocked != null)
        assertFalse(store.equip(1, body.slot, body.id))
        assertNull(store.forge(risky))

        val restored = ArsenalStore(sidecar, LedgerStore(walletFile))
        assertEquals(preset, restored.state.value.presets.first())
        assertEquals(listOf(barrel), restored.state.value.snapshot().items)
        val repair = restored.quote(body, ArsenalForgeAction.REPAIR)
        val repaired = requireNotNull(restored.forge(repair)?.item)
        assertFalse(repaired.broken)
        assertEquals(body.rarity.forgeDurability, repaired.durability)
        assertEquals(worn.modifiers, repaired.modifiers)
        assertEquals(worn.paletteId, repaired.paletteId)
        assertEquals(preset, restored.state.value.presets.first())
        assertEquals(setOf(body.id, vents.id, barrel.id), restored.state.value.snapshot().items.map { it.id }.toSet())
        assertEquals(200 - risky.gold, wallet.state.value.gold)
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

    @Test fun virtualWalletItemsKeepTheirProvenanceAfterRestartAndPayNothing() {
        val (wallet, store) = bind(inventory(vents), 0, 0)
        wallet.setTestWallet(gold = true, gems = false)
        val crate = store.marketView(1000).crates.first { it.currency == DepotCurrency.GOLD && it.quantity == 1 }
        val imported = requireNotNull(store.buyCrates(crate)).single()
        assertTrue(imported.testOnly)
        assertNotNull(store.quote(vents, ArsenalForgeAction.DISMANTLE).blocked)
        val restoredWallet = LedgerStore(walletFile)
        val restored = ArsenalStore(sidecar, restoredWallet)
        val payout = restored.quote(imported, ArsenalForgeAction.DISMANTLE)
        assertTrue(payout.item.testOnly)
        assertEquals(0, payout.goldReward)
        assertEquals(0, payout.gemReward)
        assertNotNull(restored.forge(payout))
        assertEquals(0, restoredWallet.state.value.gold)
        assertEquals(0, restoredWallet.state.value.gems)
    }

    @Test fun sandboxCanGenerateEmptyAndMaxItemsButCannotAlterRealSave() {
        val (_, store) = bind(inventory(body), 200, 10)
        assertNull(store.generateForgeTestItem(ArsenalSlot.BODY, ArsenalRarity.MYTHIC))
        assertFalse(store.configureForgeTestItem(body.id, 0, broken = true))
        val sandbox = ArsenalStore(ArsenalInventory())
        val empty = requireNotNull(sandbox.generateForgeTestItem(ArsenalSlot.MODULE, ArsenalRarity.MYTHIC, modifierCount = 0))
        assertTrue(empty.modifiers.isEmpty())
        val filled = requireNotNull(sandbox.forge(sandbox.quote(empty, ArsenalForgeAction.FILL))?.item)
        assertEquals(1, filled.modifiers.size)
        assertTrue(ArsenalCatalog.canRollModifier(filled.slot, filled.modifiers.single().stat))
        assertEquals(empty.rarity, filled.rarity)
        assertTrue(sandbox.setModifierLocked(filled.id, 0, true))
        assertNotNull(sandbox.quote(filled, ArsenalForgeAction.REROLL).blocked)
        assertTrue(sandbox.setModifierLocked(filled.id, 0, false))
        assertTrue(sandbox.configureForgeTestItem(filled.id, 0, broken = true))
        assertNotNull(sandbox.forge(sandbox.quote(filled, ArsenalForgeAction.REPAIR)))
        val max = requireNotNull(sandbox.generateForgeTestItem(ArsenalSlot.MODULE, ArsenalRarity.MYTHIC,
            modifierCount = ArsenalRarity.MYTHIC.modifierCapacity, maxValues = true))
        assertEquals(max.modifierCapacity, max.modifiers.size)
        assertTrue(max.modifiers.all { it.value == it.stat.rollRange(max.rarity).last })
        assertNotNull(sandbox.quote(max, ArsenalForgeAction.FILL).blocked)
    }

    @Test fun oldPaletteInventoryAndSoloSnapshotReadWithOriginalAffinityValues() {
        val original = inventory(vents, barrel)
        val legacyBytes = ArsenalFile.encode(original)
        assertEquals(6, legacyBytes[4].toInt())
        val migrated = requireNotNull(ArsenalFile.decode(legacyBytes))
        assertEquals(original, migrated)
        assertEquals(7, migrated.items.getValue(barrel.id).bonus(ArsenalStat.RANGE, TankEvolution.PRISM))
        assertEquals(barrel.rarity.forgeDurability, migrated.items.getValue(barrel.id).durability)
        assertArrayEquals(legacyBytes, ArsenalFile.encode(migrated))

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
