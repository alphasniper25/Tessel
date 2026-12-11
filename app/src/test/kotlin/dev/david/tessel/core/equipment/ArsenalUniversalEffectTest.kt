package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.rng.Rng
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.World
import org.junit.Assert.*
import org.junit.Test

class ArsenalUniversalEffectTest {
    private val effects = ArsenalArchetype.entries.filter { it.isVisualEffect }

    @Test fun effectsApplyNativeStatsAndForgeWithoutEnablingLegacyMechanics() {
        assertEquals(5, effects.size)
        effects.forEach { effect ->
            assertFalse(effect.hasTraining)
            assertFalse(effect.hasPassive)
            assertFalse(effect.affectsUpgradeTree)
            val item = ArsenalCatalog.generate(11, 42, effect.slot, ArsenalRarity.COMMON)
            val roll = item.modifiers.single()
            val loadout = ArsenalLoadout(listOf(item))
            assertEquals(roll.value, item.bonus(roll.stat, TankEvolution.BASIC))
            assertEquals(roll.value.toFloat().coerceAtMost(roll.stat.cap.toFloat()),
                loadout.balancedBonus(roll.stat, TankEvolution.BASIC), .00001f)
            assertTrue((0 until Upgrades.count).all { ArsenalUpgradeOpportunities.grade(loadout, it) == 0 })
            val quote = requireNotNull(ArsenalForge.quote(inventory(item), item.id, ArsenalForgeAction.REROLL))
            assertNull(quote.blocked)
            val result = requireNotNull(ArsenalForge.commit(quote, Rng(8))?.item)
            assertEquals(item.rarity, result.rarity)
            assertEquals(item.paletteId, result.paletteId)
            assertEquals(item.visualId, result.visualId)
            assertEquals(item.durability - 1, result.durability)
        }
    }

    @Test fun fiveEquippedEffectsChangeTheLiveSoloStatCalculations() {
        val effects = mapOf(
            ArsenalSlot.REAR_VENTS to ArsenalStat.MOVEMENT,
            ArsenalSlot.IMPACT_EFFECT to ArsenalStat.DAMAGE,
            ArsenalSlot.MUZZLE_EFFECT to ArsenalStat.FIRE_RATE,
            ArsenalSlot.TRACK_EFFECT to ArsenalStat.MAGNET,
            ArsenalSlot.EXHAUST_EFFECT to ArsenalStat.RECOVERY,
        )
        val items = effects.map { (slot, stat) ->
            assertTrue(ArsenalCatalog.canRollModifier(slot, stat))
            val item = ArsenalCatalog.generate(slot.id.toLong() + 1, 53, slot, ArsenalRarity.MYTHIC)
            item.copy(modifiers = listOf(ArsenalModifier(stat, stat.rollRange(item.rarity).last)))
        }
        val body = ArsenalCatalog.generate(40, 53, ArsenalSlot.BODY, ArsenalRarity.MYTHIC, modifierCount = 0)
        val player = World(737).players
        player.applySoloArsenal(ArsenalLoadout(listOf(body)), newRun = false)
        val speed = player.moveSpeed(0)
        val damage = player.damage(0)
        val rate = player.fireRate(0)
        val magnet = player.magnet(0)
        val recovery = player.regenIntervalTicks(0)
        player.applySoloArsenal(ArsenalLoadout(listOf(body) + items), newRun = false)
        assertTrue(player.moveSpeed(0) > speed)
        assertTrue(player.damage(0) > damage)
        assertTrue(player.fireRate(0) > rate)
        assertTrue(player.magnet(0) > magnet)
        assertTrue(player.regenIntervalTicks(0) < recovery)
    }

    @Test fun legacyEffectsMigrateOnceWithoutLosingWearFavoritesPresetsOrAppearance() {
        val body = ArsenalItem(20, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, 9)
        val oldEffects = effects.map { effect ->
            ArsenalItem(effect.id.toLong(), effect, ArsenalRarity.EPIC, 6, paletteId = 3,
                durability = 0, broken = effect == effects.first(), forgeRevision = 17)
        }
        val originalInventory = inventory(body, *oldEffects.toTypedArray())
        val equipped = originalInventory.presets.first().copy(slots =
            originalInventory.items.values.associate { it.slot to it.id })
        val legacy = originalInventory.copy(favorites = oldEffects.map { it.id }.toSet(),
            presets = listOf(equipped) + originalInventory.presets.drop(1))
        val bytes = ArsenalFile.encode(legacy)
        assertEquals(7, bytes[4].toInt())

        val migrated = requireNotNull(ArsenalFile.decode(bytes))
        assertEquals(migrated, ArsenalFile.decode(bytes))
        assertEquals(legacy.favorites, migrated.favorites)
        assertEquals(legacy.presets, migrated.presets)
        assertEquals(body, migrated.items.getValue(body.id))
        for (old in oldEffects) {
            val item = migrated.items.getValue(old.id)
            assertEquals(old, item.copy(modifiers = emptyList()))
            val stat = item.modifiers.single()
            assertTrue(ArsenalCatalog.canRollModifier(item.slot, stat.stat))
            assertTrue(stat.value in stat.stat.rollRange(item.rarity))
        }
        val persisted = ArsenalFile.encode(migrated)
        assertEquals(9, persisted[4].toInt())
        assertEquals(migrated, ArsenalFile.decode(persisted))
    }

    @Test fun explicitNewAppearanceAndIntentionalEmptyTestGearRoundTripWithCrateReceipt() {
        val empty = ArsenalCatalog.generate(10, 91, ArsenalSlot.MUZZLE_EFFECT, ArsenalRarity.RARE, modifierCount = 0)
            .copy(visualId = 319, testOnly = true)
        val receipt = ArsenalCrateReceipt(dev.david.tessel.core.content.DepotCurrency.GEMS, empty.id, 1)
        val original = inventory(empty).copy(crateReceipt = receipt)
        val bytes = ArsenalFile.encode(original)
        assertEquals(9, bytes[4].toInt())
        val reopened = requireNotNull(ArsenalFile.decode(bytes))
        assertEquals(original, reopened)
        assertEquals(empty, reopened.items.getValue(empty.id))
        assertTrue(reopened.items.getValue(empty.id).modifiers.isEmpty())

        val body = ArsenalCatalog.generate(11, 17, ArsenalSlot.BODY, ArsenalRarity.MYTHIC)
        val loadout = ArsenalLoadout(listOf(body, empty))
        val world = World(12)
        world.reset(1, 12, Difficulty.NORMAL)
        world.players.applySoloArsenal(loadout, newRun = true, progress = ArsenalRunProgress.EMPTY)
        val checkpoint = world.capture().write()
        assertEquals(6, checkpoint[2].toInt())
        assertEquals(loadout, requireNotNull(Checkpoint.read(checkpoint)).soloArsenal)
    }

    private fun inventory(vararg items: ArsenalItem) = ArsenalInventory(
        items = items.associateBy { it.id }, nextId = items.maxOf { it.id } + 1,
    )
}
