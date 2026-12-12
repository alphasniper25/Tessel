package dev.david.tessel.ui.screens

import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.AbilityShopData
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.core.sim.World
import dev.david.tessel.platform.game.ShopView
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class TankLiveStatsTest {
    @Test fun gameplayValuesUseConsistentDisplayUnits() {
        assertEquals("6 m/s", formatTankMetric(TankMetric.SPEED, 292.05f))
        assertEquals("18 m/s", formatTankMetric(TankMetric.PROJECTILE_SPEED, 18f * WORLD_UNITS_PER_METER))
        assertEquals("4 m", formatTankMetric(TankMetric.RANGE, 4f * WORLD_UNITS_PER_METER))
        assertEquals("12% of hull", formatTankMetric(TankMetric.SIZE, .24f * Balance.PLAYER_RADIUS))
        assertEquals("175%", formatTankMetric(TankMetric.CRIT_POWER, 1.75f))
        assertEquals("0.04 s", formatTankMetric(TankMetric.RELOAD, .04f))
        assertEquals("0.42 HP/s", formatTankMetric(TankMetric.REGEN, 2.4f))
        assertEquals("HP regeneration", tankStatLabel(TankMetric.REGEN, TankEvolution.RAMMER))
        assertEquals("Ram damage", tankStatLabel(TankMetric.DAMAGE, TankEvolution.RAMMER))
        assertEquals("Drone impact damage", tankStatLabel(TankMetric.DAMAGE, TankEvolution.MOTHERSHIP))
    }

    @Test fun allThirtyThreeTankReadoutsShowOnlyApplicableNativeMetrics() {
        val world = World(seed = 41)
        world.reset(1, 41)
        world.devOpenShop()
        assertEquals(33, TankEvolution.entries.size)
        for (frame in TankEvolution.entries) {
            world.players.evolution[0] = frame
            val data = world.shop.abilityData(world, 0)
            val shop = ShopView(world.stage, 0, world.players.hp[0], world.players.maxHp[0], emptyList(),
                0, 0, false, 0, false, frame = frame, ability = data)
            val values = tankLiveTiles(shop)
            val labels = values.map { it.first }
            for (metric in TankMetric.entries) {
                val value = data.metrics.getOrNull(metric.ordinal)
                if (value?.isFinite() == true) {
                    assertTrue(frame.label, (tankStatLabel(metric, frame) to formatTankMetric(metric, value)) in values)
                }
            }
            assertEquals(frame.label, labels.size, labels.toSet().size)
            assertFalse(frame.label, values.any { it.second.isBlank() || it.second == "\u2014" })
            assertEquals(frame.label, !frame.melee && !frame.drones, "Shots per second" in labels)
            assertEquals(frame.label, !frame.melee && !frame.drones, "Bullet diameter" in labels)
            assertEquals(frame.label, frame.melee, "Shield recharge" in labels)
            assertEquals(frame.label, frame.drones, "Drone capacity" in labels)
            assertTrue(frame.label, "Maximum HP" in labels && "Movement speed" in labels)
        }
    }

    @Test fun localExtrasDoNotChangeTheExistingCoopStatsPayload() {
        val world = World(seed = 41)
        world.reset(1, 41)
        world.players.evolution[0] = TankEvolution.TWIN
        world.devOpenShop()
        val data = world.shop.abilityData(world, 0)
        assertEquals(2, data.liveExtras?.projectilesPerVolley)
        val wireBytes = 31 * 2 + (SHOP_SLOTS + 1) * 24 * Float.SIZE_BYTES
        val packet = ByteBuffer.allocate(wireBytes)
        data.write(packet)
        assertEquals(wireBytes, packet.position())
        packet.flip()
        val decoded = AbilityShopData.read(packet)
        assertFalse(packet.hasRemaining())
        assertNull(decoded.liveExtras)
        assertArrayEquals(data.metrics.copyOf(24), decoded.metrics.copyOf(24), 0f)
        assertTrue(decoded.metrics.drop(24).all { it.isNaN() })
        assertTrue(decoded.caps.drop(Upgrades.COOP_UPGRADE_COUNT).all { it == -1 })
    }
}
