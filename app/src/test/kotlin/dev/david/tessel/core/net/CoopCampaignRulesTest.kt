package dev.david.tessel.core.net

import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.UpgradeNetwork
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.core.sim.World
import org.junit.Assert.*
import org.junit.Test

class CoopCampaignRulesTest {
    @Test fun v39PeerCannotConfirmCurrentCampaignRules() {
        val choice = Wire.lobbyChoice(11, LobbyChoice(ready = true))
        val oldPeer = choice.copyOf().apply { this[2] = 39 }
        assertEquals(Wire.VERSION_MISMATCH, Wire.typeOf(oldPeer))
        assertNull(Wire.readLobbyChoice(oldPeer))
        val oldRules = choice.copyOf().apply { this[lastIndex] = 0 }
        assertNull(Wire.readLobbyChoice(oldRules))
        assertTrue(checkNotNull(Wire.readLobbyChoice(choice)).second.ready)
    }

    @Test fun bothSeatsGetTheSameCurrentTreeAndGuestPurchasesSurviveReload() {
        val id = Upgrades.DAMAGE_RESISTANCE
        assertTrue(id >= Upgrades.COOP_UPGRADE_COUNT)
        val world = World(202).apply {
            reset(2, 202, Difficulty.NORMAL)
            adopt(40, 35, Phase.SHOP, 0, 2, difficulty, -1, 0f)
            enableCoopCampaignSkills()
            shop.open(this)
        }
        val checkpoint = world.capture().apply {
            coins[1] = 100_000
            stockSaved[1] = true
            stock[1][0] = CardCode.pack(id, CardRarity.COMMON)
        }
        world.restore(checkNotNull(Checkpoint.read(checkpoint.write())), 202) { true }
        val client = ClientSession(1, 2) { _, _ -> true }
        val host = HostSession(world) { _, bytes, _ -> client.receive(bytes, 10_000_000L); true }
        host.connect(1)
        host.announceStart()
        host.pump(10_000_000L, false, false)

        val hostData = world.shop.abilityData(world, 0)
        val guestData = checkNotNull(client.latest?.ability)
        fun tree(data: dev.david.tessel.core.sim.AbilityShopData) =
            UpgradeNetwork.createWithEquipment(world.players.evolution[0], data.opportunityGrades, data.expandedSolo)
        assertTrue(guestData.expandedSolo)
        assertEquals(tree(hostData).ids, tree(guestData).ids)
        assertTrue(id in tree(guestData).ids)
        assertTrue(tree(guestData).ids.none(Upgrades::isReserve))
        assertTrue(guestData.metrics[TankMetric.DAMAGE_RESISTANCE.ordinal].isFinite())

        host.receive(1, Wire.action(Wire.BUY, 0), 11_000_000L)
        assertEquals(1, world.players.levels[1][id])
        assertEquals(0, world.players.levels[0][id])
        assertTrue(world.players.damageResistance(1) > world.players.damageResistance(0))
        val save = checkNotNull(Checkpoint.read(world.capture().write()))
        assertTrue(save.expandedSoloSkills)
        assertEquals(1, save.levels[1][id])
        val restored = World(205)
        restored.restore(save, 205) { true }
        val buf = Wire.buffer(MAX_MESSAGE * 2)
        Protocol.writeSnapshot(buf, restored, false, false, 0, Events(), Events(), Events(), 1, Echo())
        val snapshot = Snapshot()
        Protocol.readSnapshot(Wire.open(Wire.finish(buf)), snapshot)
        assertEquals(1, snapshot.ability?.ranks?.get(id))
        assertTrue(snapshot.ability?.expandedSolo == true)
    }

    @Test fun legacyHostedCheckpointIsRecognizedAsLegacy() {
        val old = Checkpoint(Difficulty.NORMAL, 1, 0, 2, true, 0)
        val restored = checkNotNull(Checkpoint.read(old.write()))
        assertFalse(restored.expandedSoloSkills)
        assertEquals(Upgrades.COOP_UPGRADE_COUNT, restored.loadedUpgradeCount)
    }
}
