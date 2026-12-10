package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import org.junit.Assert.*
import org.junit.Test

class ArsenalModifierCombatTest {
    @Test fun duplicateRollsShareOneDiminishingCapAcrossItems() {
        val frame = TankEvolution.BASIC
        val player = pilot(frame)
        val baseline = player.damage(0)
        val barrel = focused(1, ArsenalSlot.BARREL, GearStat.DAMAGE)
        val ammo = focused(2, ArsenalSlot.AMMO, GearStat.DAMAGE)
        player.applySoloArsenal(ArsenalLoadout(listOf(barrel, ammo)), newRun = true, progress = ArsenalRunProgress.EMPTY)
        val largest = GearStat.DAMAGE.rollRange(ArsenalRarity.MYTHIC).last
        val uncapped = largest * (1f + 11 * GameBalance.Arsenal.Campaign.stackContribution)
        val expected = minOf(uncapped, GearStat.DAMAGE.cap.toFloat())
        assertEquals(expected, player.arsenalBonus(0, GearStat.DAMAGE), .0001f)
        assertEquals(baseline * (1f + expected / 100f), player.damage(0), .0001f)
    }

    @Test fun nativeGunRatePierceAndRegenerationStayWithinConfiguredLimits() {
        val player = pilot(TankEvolution.BASIC)
        val baselineRate = player.fireRate(0)
        val baselinePierce = player.pierce(0)
        val engine = focused(1, ArsenalSlot.ENGINE, GearStat.RELOAD)
        val barrel = focused(2, ArsenalSlot.BARREL, GearStat.FIRE_RATE)
        val ammo = focused(3, ArsenalSlot.AMMO, GearStat.PIERCE)
        val body = focused(4, ArsenalSlot.BODY, GearStat.RECOVERY)
        val module = focused(5, ArsenalSlot.MODULE, GearStat.RECOVERY)
        player.applySoloArsenal(ArsenalLoadout(listOf(engine, barrel, ammo, body, module)),
            newRun = true, progress = ArsenalRunProgress.EMPTY)
        assertTrue(player.fireRate(0) > baselineRate)
        assertTrue(player.fireRate(0) <= baselineRate * (1f + GameBalance.Arsenal.ModifierLimits.weaponRatePercent / 100f) + .0001f)
        assertEquals(baselinePierce + GearStat.PIERCE.cap, player.pierce(0))
        assertTrue(player.regenIntervalTicks(0) >= GameBalance.Tanks.Combat.rangedRegenFloor * TICK_HZ)
    }

    private fun pilot(frame: TankEvolution): PlayerState {
        val world = World(100)
        world.reset(1, 100, Difficulty.IMPOSSIBLE)
        world.devSetFrame(frame)
        world.players.applySoloArsenal(ArsenalLoadout.EMPTY, newRun = true, progress = ArsenalRunProgress.EMPTY)
        return world.players
    }

    private fun focused(id: Long, slot: ArsenalSlot, stat: GearStat): ArsenalItem {
        assertTrue(ArsenalCatalog.canRollModifier(slot, stat))
        val rarity = ArsenalRarity.MYTHIC
        return ArsenalCatalog.generate(id, id, slot, rarity).copy(modifiers = List(rarity.modifierCapacity) {
            ArsenalModifier(stat, stat.rollRange(rarity).last)
        })
    }
}
