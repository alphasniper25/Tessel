package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class ArsenalCampaignTest {
    private val loadout = ArsenalLoadout(
        listOf(
            ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON, 4),
            ArsenalItem(2, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.RARE, 6),
        ),
    )

    @Test fun soloCheckpointRestoresFrozenEquipmentAndHealthExactlyOnce() {
        val world = World(seed = 7)
        val player = world.players
        val baseHp = player.maxHp[0]
        val baseDamage = player.damage(0)
        player.applySoloArsenal(loadout, newRun = true)
        assertTrue(player.maxHp[0] > baseHp)
        assertEquals(baseDamage * 1.06f, player.damage(0), .0001f)

        val campaignId = UUID(1, 2)
        val checkpoint = world.capture().apply { this.campaignId = campaignId }
        val decoded = Checkpoint.read(checkpoint.write())!!
        assertEquals(campaignId, decoded.campaignId)
        assertEquals(loadout, decoded.soloArsenal)
        val resumed = World(seed = 8)
        resumed.restore(decoded, 8, allowArsenal = true) { true }
        assertEquals(player.maxHp[0], resumed.players.maxHp[0])
        assertEquals(player.damage(0), resumed.players.damage(0), .0001f)
        resumed.reset(2, 8, Difficulty.NORMAL)
        assertEquals(ArsenalLoadout.EMPTY, resumed.players.soloArsenal)
    }

    @Test fun affinityFollowsEvolutionAndEmptySavesRetainTheirFormat() {
        val world = World(seed = 7)
        val player = world.players
        player.evolution[0] = TankEvolution.PRISM
        val baseRange = player.range(0)
        val plain = world.capture()
        val bytes = plain.write()
        assertEquals('C'.code.toByte(), bytes[1])
        assertArrayEquals(bytes, Checkpoint.read(bytes)!!.write())
        player.applySoloArsenal(loadout, newRun = true)
        assertEquals(baseRange * 1.06f, player.range(0), .0001f)
        val restoredWithoutEquipment = World(seed = 8)
        restoredWithoutEquipment.restore(world.capture(), 8) { true }
        assertEquals(ArsenalLoadout.EMPTY, restoredWithoutEquipment.players.soloArsenal)
    }
}
