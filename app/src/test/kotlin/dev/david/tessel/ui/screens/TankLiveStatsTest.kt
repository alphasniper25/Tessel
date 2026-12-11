package dev.david.tessel.ui.screens

import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.AbilityShopData
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.core.sim.World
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
        assertEquals("Ram damage", tankStatLabel(TankMetric.DAMAGE, TankEvolution.RAMMER))
        assertEquals("Drone impact damage", tankStatLabel(TankMetric.DAMAGE, TankEvolution.MOTHERSHIP))
    }

    @Test fun localExtrasDoNotChangeTheExistingCoopStatsPayload() {
        val world = World(seed = 41)
        world.reset(1, 41)
        world.players.evolution[0] = TankEvolution.TWIN
        world.devOpenShop()
        val data = world.shop.abilityData(world, 0)
        assertEquals(2, data.liveExtras?.projectilesPerVolley)
        val wireBytes = Upgrades.count * 2 + (SHOP_SLOTS + 1) * 24 * Float.SIZE_BYTES
        val packet = ByteBuffer.allocate(wireBytes)
        data.write(packet)
        assertEquals(wireBytes, packet.position())
        packet.flip()
        val decoded = AbilityShopData.read(packet)
        assertFalse(packet.hasRemaining())
        assertNull(decoded.liveExtras)
        assertArrayEquals(data.metrics, decoded.metrics, 0f)
    }
}
