package dev.david.tessel.core.net

import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.UpgradeNetwork
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.StageContract
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.core.sim.World
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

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
            adopt(40, 34, Phase.SHOP, 0, 2, difficulty, -1, 0f)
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

    @Test fun hostValidatesAndAppliesPromotionOnlyToTheBuyingSeat() {
        val id = Upgrades.SPEED
        val w = World(203).apply {
            reset(2, 203, Difficulty.NORMAL)
            adopt(40, 6, Phase.SHOP, 0, 2, difficulty, -1, 0f)
            enableCoopCampaignSkills()
            shop.open(this)
        }
        val save = w.capture().apply {
            levels[1][id] = 1
            rankPowerBonus[1][id] = Upgrades.rankPower(id, 1, CardRarity.COMMON, true)
            coins[1] = 500
            stockSaved[1] = true
            stock[1][0] = CardCode.promotion(id, CardRarity.UNCOMMON)
        }
        w.restore(checkNotNull(Checkpoint.read(save.write())), 203) { true }
        val client = ClientSession(1, 2) { _, _ -> true }
        val host = HostSession(w) { _, bytes, _ -> client.receive(bytes, 10_000_000L); true }
        host.connect(1)
        host.announceStart()
        host.pump(10_000_000L, false, false)
        val offer = checkNotNull(client.latest)
        assertEquals(id, offer.shopItem[0])
        assertEquals(CardRarity.UNCOMMON, offer.shopRarity[0])
        assertEquals(0, offer.shopLevels[0])
        assertFalse(offer.shopMaxed[0])
        assertTrue(offer.ability?.revisedProgression == true)
        val cost = offer.shopPrice[0]
        host.receive(1, Wire.action(Wire.BUY, 0), 11_000_000L)
        host.receive(1, Wire.action(Wire.BUY, 0), 12_000_000L)
        assertEquals(1, w.players.levels[1][id])
        assertEquals(0, w.players.levels[0][id])
        assertEquals(500 - cost, w.players.coins[1])
        assertEquals(Upgrades.rankPower(id, 1, CardRarity.UNCOMMON, true), w.players.rankPowerBonus[1][id])
    }

    @Test fun legacyHostedCheckpointIsRecognizedAsLegacy() {
        val old = Checkpoint(Difficulty.NORMAL, 1, 0, 2, true, 0)
        val restored = checkNotNull(Checkpoint.read(old.write()))
        assertFalse(restored.expandedSoloSkills)
        assertEquals(Upgrades.COOP_UPGRADE_COUNT, restored.loadedUpgradeCount)
    }

    @Test fun guestPresetStaysWithItsSeatInTheLobbyStartAndSavedRun() {
        val gear = ArsenalLoadout(listOf(ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, 9)))
        val choice = LobbyChoice(equipment = gear)
        assertEquals(gear, Wire.readLobbyChoice(Wire.lobbyChoice(1, choice))?.second?.equipment)
        val ready = LobbyStatus(1, 1, listOf(LobbyChoice(), choice))
        val choices = checkNotNull(Wire.readLobbyStatus(Wire.lobbyStatus(ready))).choices
        val w = World(7).apply {
            reset(2, 7, Difficulty.NORMAL)
            enableCoopCampaignSkills()
            players.applyArsenal(1, choices[1].equipment, newRun = true, progress = ArsenalRunProgress.EMPTY)
        }
        assertTrue(w.players.maxHp[1] > w.players.maxHp[0])
        val guest = Wire.readStart(Wire.start(w.difficulty.ordinal, 1, 2, w.players.arsenalLoadouts.take(2)))
        assertEquals(listOf(ArsenalLoadout.EMPTY, gear), guest.equipment)
        val saved = checkNotNull(Checkpoint.read(w.capture().write()))
        w.restore(saved, 8) { true }
        assertEquals(gear, w.players.arsenalLoadouts[1])
        assertEquals(ArsenalLoadout.EMPTY, w.players.arsenalLoadouts[0])
        assertTrue(w.players.maxHp[1] > w.players.maxHp[0])
    }

    @Test fun hostValidatesPersonalContractReadinessAndPersistsOnlyAcceptedSeat() {
        val w = World(5).apply {
            reset(2, 5, Difficulty.NORMAL)
            adopt(40, 3, Phase.SHOP, 0, 2, difficulty, -1, 0f)
            enableCoopCampaignSkills()
            shop.open(this)
        }
        val host = HostSession(w) { _, _, _ -> true }
        host.connect(1)
        host.setReadyForStage(0, 3, 0)
        host.receive(1, Wire.readyForStage(3, StageContract.PURSUIT.id), 0)
        assertFalse(host.allReady())
        w.coopContractsAllowed = true
        host.receive(1, Wire.readyForStage(2, StageContract.PURSUIT.id), 0)
        assertFalse(host.allReady())
        host.receive(1, Wire.readyForStage(3, StageContract.PURSUIT.id), 0)
        assertTrue(host.allReady())
        host.advanceReadyStage()
        assertEquals(4, w.stage)
        assertNull(w.stageContracts[0])
        assertEquals(StageContract.PURSUIT, w.stageContracts[1])
        assertEquals(1f, w.contractSpeed(0), 0f)
        assertEquals(StageContract.PURSUIT.speedFactor, w.contractSpeed(1), 0f)

        val checkpoint = checkNotNull(Checkpoint.read(w.capture().write()))
        assertEquals(4, checkpoint.nextStage)
        w.restore(checkpoint, 8) { true }
        assertEquals(StageContract.PURSUIT, w.stageContracts[1])
        assertNull(w.stageContracts[0])

        val receipt = CampaignMessage(CampaignMessage.RECEIPT, UUID(1, 2), seat = 1, value = 5, stage = 4,
            contractOutcome = CampaignMessage.contractResult(StageContract.PURSUIT, won = true))
        val decoded = checkNotNull(CampaignMessage.read(receipt.bytes()))
        assertEquals(StageContract.PURSUIT, decoded.receiptContract())
        assertTrue(decoded.receiptContractWon())
        assertNull(CampaignMessage.read(receipt.copy(stage = 5).bytes()))
    }
}
