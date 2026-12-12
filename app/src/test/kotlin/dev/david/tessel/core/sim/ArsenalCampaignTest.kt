package dev.david.tessel.core.sim

import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.UpgradeNetwork
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Scoring
import dev.david.tessel.core.content.SkillBonus
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalPassive
import dev.david.tessel.core.equipment.ArsenalRank
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.equipment.ArsenalStat
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
        assertEquals(1.toByte(), checkpoint.write()[2])
        val decoded = Checkpoint.read(checkpoint.write())!!
        assertEquals(campaignId, decoded.campaignId)
        assertEquals(loadout, decoded.soloArsenal)
        assertNull(decoded.soloArsenalProgress)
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

    @Test fun emptyLoadoutKeepsTheBaseTreeAndRejectsRetiredPurchases() {
        val world = World(seed = 7)
        world.players.applySoloArsenal(ArsenalLoadout.EMPTY, newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        val shop = world.shop
        assertTrue(shop.abilityData(world, 0).expandedSolo)
        assertTrue((0 until SHOP_SLOTS).all { shop.item(0, it) >= 0 && !Upgrades.isReserve(shop.item(0, it)) })
        world.players.coins[0] = 100_000
        val slot = (0 until SHOP_SLOTS).first { shop.canBuy(world, 0, it) }
        val card = shop.item(0, slot)
        val price = shop.price(world, 0, slot)
        val levels = shop.levelsBought(world, 0, slot)
        assertFalse(shop.buySkill(world, 0, -1))
        assertFalse(shop.buySkill(world, 0, SkillGraph.nodes.first().id))
        assertTrue(shop.buy(world, 0, slot))
        assertEquals(levels, world.players.levels[0][card])
        assertEquals(100_000 - price, world.players.coins[0])
    }

    @Test fun gearExpandsOnlyMatchingLanesAndLegendaryKeepsItsStrengthInOneRank() {
        val world = World(seed = 7)
        val pilot = world.players
        val engine = ArsenalItem(1, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.MYTHIC, 9)
        val tracks = ArsenalItem(2, ArsenalArchetype.RALLY_TRACKS, ArsenalRarity.LEGENDARY, 8)
        val ammo = ArsenalItem(3, ArsenalArchetype.DENSE_AMMO, ArsenalRarity.MYTHIC, 9)
        val body = ArsenalItem(4, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.RARE, 6)
        val gear = ArsenalLoadout(listOf(engine, tracks, ammo, body))
        pilot.applySoloArsenal(gear, newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.adopt(40,49,Phase.SHOP,0,1,Difficulty.NORMAL,-1,0f)
        val shop = world.shop
        shop.open(world)
        val cap = shop.rankCapacity(world, 0, Upgrades.DAMAGE)
        val speedCap = shop.rankCapacity(world, 0, Upgrades.SPEED)
        for (id in listOf(Upgrades.SPEED, Upgrades.DAMAGE, Upgrades.WEALTH)) {
            assertEquals(Upgrades.runCap(id, true) + ArsenalUpgradeOpportunities.extraRanks(gear, TankEvolution.BASIC, id),
                shop.rankCapacity(world, 0, id))
        }
        assertEquals(engine.rarity.id + 1, shop.opportunityGrade(world, 0, Upgrades.SPEED))
        assertEquals(0, shop.opportunityGrade(world, 1, Upgrades.DAMAGE))
        val data = shop.abilityData(world, 0)
        assertTrue(data.revisedProgression)
        val map = UpgradeNetwork.createWithAffinities(TankEvolution.BASIC) { id ->
            ArsenalUpgradeOpportunities.extraRanks(gear, TankEvolution.BASIC, id)
        }
        assertEquals(speedCap, map.lanes.first { it.id == Upgrades.SPEED }.nodes.size)

        pilot.levels[0][Upgrades.DAMAGE] = cap - 1
        pilot.coins[0] = 100_000
        shop.devStock(world, listOf(CardCode.pack(Upgrades.DAMAGE, CardRarity.LEGENDARY)))
        assertEquals(CardRarity.LEGENDARY, shop.rarity(0, 0))
        assertEquals(1, shop.levelsBought(world, 0, 0))
        assertTrue(shop.buy(world, 0, 0))
        assertEquals(cap, pilot.levels[0][Upgrades.DAMAGE])
        assertEquals(CardRarity.LEGENDARY.strengthPercent - 100, pilot.rankPowerBonus[0][Upgrades.DAMAGE])
        val restored = Checkpoint.read(world.capture().write())!!
        assertEquals(cap, restored.levels[0][Upgrades.DAMAGE])
        assertEquals(pilot.rankPowerBonus[0][Upgrades.DAMAGE], restored.rankPowerBonus[0][Upgrades.DAMAGE])
    }

    @Test fun generatedOffersCanStillReachLegendaryWithOneRankLeft() {
        val world = World(seed = 113)
        val pilot = world.players
        val shop = world.shop
        val id = Upgrades.DAMAGE
        for (upgrade in 0 until Upgrades.count) pilot.levels[0][upgrade] = Upgrades.runCap(upgrade)
        pilot.levels[0][id] -= 1
        pilot.coins[0] = 100_000_000
        world.devOpenShop()
        val seen = mutableSetOf<CardRarity>()
        repeat(256) {
            assertEquals(id, shop.item(0, 0))
            assertEquals(1, shop.levelsBought(world, 0, 0))
            seen += shop.rarity(0, 0)
            assertTrue(shop.reroll(world, 0))
        }
        assertEquals(CardRarity.entries.take(CardRarity.MYTHIC.ordinal).toSet(), seen)
    }

    @Test fun legacyPurchasesSurviveRepeatedResumesWithoutNewChargesOrDoubleBenefits() {
        val world = World(seed = 7)
        val pilot = world.players
        val progress = legacyProgress(loadout,
            ranks = 2 or (1 shl (4 * ArsenalRank.HULL.ordinal)),
            trained = listOf(ArsenalSlot.BODY, ArsenalSlot.BARREL),
            passives = listOf(ArsenalPassive.SIGHTLINE, ArsenalPassive.VELOCITY, ArsenalPassive.RECLAIM),
        )
        pilot.applySoloArsenal(loadout, newRun = true, progress = progress)
        pilot.maxHp[0] += 4 // One previously paid hull rank and one body tune.
        pilot.hp[0] += 4
        world.devOpenShop()
        pilot.coins[0] = 1_850
        val bytes = world.capture().write()
        assertEquals(2.toByte(), bytes[2])
        var snapshot = Checkpoint.read(bytes)!!
        assertEquals(8, snapshot.soloArsenalProgress!!.purchaseCount)
        assertEquals(Scoring.total(snapshot.difficulty, snapshot.seconds, snapshot.stage, snapshot.bossesDown,
            snapshot.points[0], snapshot.levels[0].sum() + 8, snapshot.revived[0]), snapshot.score())
        repeat(2) { resume ->
            val restored = World(seed = 8L + resume)
            restored.restore(snapshot, 8L + resume, allowArsenal = true) { true }
            val player = restored.players
            assertEquals(1_850, player.coins[0])
            assertEquals(pilot.maxHp[0], player.maxHp[0])
            assertEquals(pilot.damage(0), player.damage(0), .0001f)
            assertEquals(pilot.bulletSpeed(0), player.bulletSpeed(0), .0001f)
            assertEquals(8, player.skill(0, SkillBonus.RANGE))
            assertEquals(1, restored.shop.freeRefreshesLeft(restored, 0))
            assertFalse(restored.shop.buySkill(restored, 0, -1))
            assertEquals(1_850, player.coins[0])
            snapshot = Checkpoint.read(restored.capture().write())!!
        }
        val coop = World(seed = 8)
        coop.restore(snapshot, 8) { true }
        assertEquals(ArsenalLoadout.EMPTY, coop.players.soloArsenal)
        assertNull(coop.players.soloArsenalProgress)
        assertEquals(0, coop.shop.opportunityGrade(coop, 0, Upgrades.DAMAGE))
        assertFalse(coop.shop.buySkill(coop, 0, -1))
    }

    private fun legacyProgress(
        loadout: ArsenalLoadout, ranks: Int = 0, trained: List<ArsenalSlot> = emptyList(),
        passives: List<ArsenalPassive> = emptyList(), expanded: Boolean = false,
    ): ArsenalRunProgress {
        val buffer = ByteBuffer.allocate(ArsenalRunProgress.EXPANDED_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        val equipment = trained.fold(0) { bits, slot -> bits or (1 shl slot.id) }
        val passiveBits = passives.fold(0) { bits, passive -> bits or (1 shl passive.ordinal) }
        buffer.putInt(ranks)
        if (expanded) buffer.putShort(equipment.toShort()) else buffer.put(equipment.toByte())
        buffer.putShort(passiveBits.toShort())
        buffer.flip()
        return ArsenalRunProgress.read(buffer, loadout, expanded)
    }

    @Test fun purchasedPaletteSurvivesAResumedRunAlongsideLegacyItems() {
        val world = World(seed = 7)
        val body = ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, 9, paletteId = 3)
        val barrel = ArsenalItem(2, ArsenalArchetype.CALIBRATED_BARREL, ArsenalRarity.RARE, 5)
        val equipped = ArsenalLoadout(listOf(body, barrel))
        world.players.applySoloArsenal(equipped, newRun = true, progress = ArsenalRunProgress.EMPTY)
        val bytes = world.capture().write()
        assertEquals(4.toByte(), bytes[2])
        val checkpoint = requireNotNull(Checkpoint.read(bytes))
        assertEquals(equipped, checkpoint.soloArsenal)
        assertArrayEquals(bytes, checkpoint.write())
    }

    @Test fun extraModuleTrainingAndExistingBaseTrainingSurviveTheWiderSoloSnapshot() {
        val world = World(seed = 7)
        val body = ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, 9)
        val vents = ArsenalItem(2, ArsenalArchetype.SPOKED_VENTS, ArsenalRarity.EPIC, 6)
        val support = ArsenalItem(3, ArsenalArchetype.SUPPORT_MODULE, ArsenalRarity.LEGENDARY, 7)
        val command = ArsenalItem(4, ArsenalArchetype.COMMAND_MODULE, ArsenalRarity.MYTHIC, 8)
        val equipped = ArsenalLoadout(listOf(body, vents, support, command))
        val progress = legacyProgress(equipped, trained = listOf(body.slot, support.slot, command.slot), expanded = true)
        world.players.applySoloArsenal(equipped, newRun = true, progress = progress)
        world.players.maxHp[0] += 4
        world.players.hp[0] += 4
        assertEquals(0, equipped.bonus(ArsenalStat.MOVEMENT, TankEvolution.BASIC))
        assertEquals(7, equipped.bonus(ArsenalStat.RECOVERY, TankEvolution.BASIC))
        assertEquals(17, equipped.bonus(ArsenalStat.HULL, TankEvolution.BASIC))
        val checkpointBytes = world.capture().write()
        assertEquals(3.toByte(), checkpointBytes[2])

        val restored = World(seed = 8)
        restored.restore(Checkpoint.read(checkpointBytes)!!, 8, allowArsenal = true) { true }
        val migrated = restored.players.soloArsenal
        val movedVents = migrated.items.single { it.id == vents.id }
        assertEquals(1, movedVents.modifiers.size)
        assertEquals(vents, movedVents.copy(modifiers = emptyList()))
        assertEquals(equipped.items.filter { it.id != vents.id }, migrated.items.filter { it.id != vents.id })
        val restoredProgress = restored.players.soloArsenalProgress!!
        assertTrue(restoredProgress.trained(ArsenalSlot.BODY))
        assertTrue(restoredProgress.trained(ArsenalSlot.SECONDARY_MODULE))
        assertTrue(restoredProgress.trained(ArsenalSlot.ADDITIONAL_MODULE))
        assertFalse(restoredProgress.trained(ArsenalSlot.REAR_VENTS))
        assertEquals(3, restoredProgress.purchaseCount)
        assertEquals(world.players.maxHp[0], restored.players.maxHp[0])
        val updatedCheckpoint = restored.capture().write()
        assertEquals(6.toByte(), updatedCheckpoint[2])
        assertEquals(migrated, Checkpoint.read(updatedCheckpoint)!!.soloArsenal)
    }
}
