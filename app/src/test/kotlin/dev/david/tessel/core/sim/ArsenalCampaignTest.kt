package dev.david.tessel.core.sim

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

    @Test fun emptyCustomCampaignHasItsOwnPassiveTreeAndCanBuyBaseRanks() {
        val world = World(seed = 7)
        val player = world.players
        player.applySoloArsenal(ArsenalLoadout.EMPTY, newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        player.coins[0] = 100_000
        val initial = world.shop.arsenalRunShop(world, 0)!!
        assertEquals(12, initial.passives.size)
        assertEquals(6, initial.ranks.size)
        assertTrue(initial.equipment.isEmpty())
        assertTrue(initial.passives.none { it.acquired })
        assertEquals(0L, player.skillMask(0))
        assertFalse(world.shop.buySkill(world, 0, SkillGraph.nodes.first().id))
        val locked = initial.passives[ArsenalPassive.VELOCITY.ordinal]
        assertFalse(world.shop.buySkill(world, 0, locked.action))

        val damage = player.damage(0)
        val damageQuote = initial.ranks[ArsenalRank.DAMAGE.ordinal]
        assertTrue(world.shop.buySkill(world, 0, damageQuote.action))
        assertFalse(world.shop.buySkill(world, 0, damageQuote.action))
        assertEquals(100_000 - damageQuote.price, player.coins[0])
        assertEquals(damage * 1.03f, player.damage(0), .0001f)
        val next = world.shop.arsenalRunShop(world, 0)!!.ranks[ArsenalRank.DAMAGE.ordinal]
        assertTrue(world.shop.buySkill(world, 0, next.action))
        assertEquals(damage * 1.06f, player.damage(0), .0001f)

        val sight = initial.passives[ArsenalPassive.SIGHTLINE.ordinal]
        assertTrue(world.shop.buySkill(world, 0, sight.action))
        assertFalse(world.shop.buySkill(world, 0, sight.action))
        assertEquals(8, player.skill(0, SkillBonus.RANGE))
        assertEquals(3, player.bought(0))
        assertEquals(3, world.shop.arsenalRunShop(world, 0)!!.purchaseCount)

        val checkpoint = world.capture()
        val checkpointBytes = checkpoint.write()
        assertEquals(2.toByte(), checkpointBytes[2])
        val scored = Checkpoint.read(checkpointBytes)!!
        assertEquals(Scoring.total(scored.difficulty, scored.seconds, scored.stage, scored.bossesDown,
            scored.points[0], scored.levels[0].sum() + 3, scored.revived[0]), scored.score())
        val resumed = World(seed = 8)
        resumed.restore(scored, 8, allowArsenal = true) { true }
        assertEquals(ArsenalLoadout.EMPTY, resumed.players.soloArsenal)
        assertEquals(8, resumed.players.skill(0, SkillBonus.RANGE))
        assertEquals(2, resumed.players.soloArsenalProgress!!.rank(ArsenalRank.DAMAGE))
        assertTrue(resumed.players.soloArsenalProgress!!.owns(ArsenalPassive.SIGHTLINE))
    }

    @Test fun equipmentTrainingAvailabilityAndBonusesPersistWithTheOriginalLoadout() {
        val world = World(seed = 7)
        val player = world.players
        player.applySoloArsenal(loadout, newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        val quotes = world.shop.arsenalRunShop(world, 0)!!.equipment
        assertEquals(2, quotes.size)
        player.coins[0] = 0
        val barrel = quotes.first { it.title == "Tune Rail Barrel" }
        assertFalse(world.shop.buySkill(world, 0, barrel.action))
        player.coins[0] = 100_000
        val health = player.maxHp[0]
        assertTrue(world.shop.buySkill(world, 0, barrel.action))
        assertFalse(world.shop.buySkill(world, 0, barrel.action))
        assertTrue(world.shop.buySkill(world, 0, quotes.first { it != barrel }.action))
        assertEquals(health + 2, player.maxHp[0])
        player.evolution[0] = TankEvolution.PRISM
        val prismRange = player.range(0)

        val resumed = World(seed = 8)
        resumed.restore(Checkpoint.read(world.capture().write())!!, 8, allowArsenal = true) { true }
        assertEquals(loadout, resumed.players.soloArsenal)
        assertTrue(resumed.players.soloArsenalProgress!!.trained(ArsenalSlot.BARREL))
        assertEquals(2, resumed.players.bought(0))
        assertEquals(prismRange, resumed.players.range(0), .0001f)
        assertEquals(health + 2, resumed.players.maxHp[0])
        assertFalse(resumed.shop.buySkill(resumed, 0, barrel.action))
    }

    @Test fun multiplayerAndLegacyCheckpointsDoNotActivateTheNewPurchaseNamespace() {
        val world = World(seed = 7)
        val player = world.players
        player.applySoloArsenal(loadout, newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        val action = world.shop.arsenalRunShop(world, 0)!!.ranks.first().action
        val encoded = world.capture().write()
        assertNull(Checkpoint.read(encoded.copyOf().also { it[1] = 'X'.code.toByte() }))

        val oldMode = World(seed = 8)
        oldMode.restore(Checkpoint.read(encoded)!!, 8) { true }
        oldMode.players.coins[0] = 100_000
        assertNull(oldMode.players.soloArsenalProgress)
        assertFalse(oldMode.shop.buySkill(oldMode, 0, action))

        world.reset(2, 8, Difficulty.NORMAL)
        world.adopt(1, 3, Phase.SHOP, 0, 2, Difficulty.NORMAL, -1, 0f)
        world.players.coins[0] = 100_000
        assertNull(world.shop.arsenalRunShop(world, 0))
        assertFalse(world.shop.buySkill(world, 0, action))
        assertEquals(100_000, world.players.coins[0])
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
        world.players.applySoloArsenal(equipped, newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        world.players.coins[0] = 100_000
        val shop = world.shop.arsenalRunShop(world, 0)!!
        assertEquals(0, equipped.bonus(ArsenalStat.MOVEMENT, TankEvolution.BASIC))
        assertEquals(7, equipped.bonus(ArsenalStat.RECOVERY, TankEvolution.BASIC))
        assertEquals(17, equipped.bonus(ArsenalStat.HULL, TankEvolution.BASIC))
        assertEquals(setOf(body, support, command).map { "Tune ${it.title}" }.toSet(), shop.equipment.map { it.title }.toSet())
        for (quote in shop.equipment) assertTrue(world.shop.buySkill(world, 0, quote.action))
        val checkpointBytes = world.capture().write()
        assertEquals(3.toByte(), checkpointBytes[2])

        val restored = World(seed = 8)
        restored.restore(Checkpoint.read(checkpointBytes)!!, 8, allowArsenal = true) { true }
        assertEquals(equipped, restored.players.soloArsenal)
        val progress = restored.players.soloArsenalProgress!!
        assertTrue(progress.trained(ArsenalSlot.BODY))
        assertTrue(progress.trained(ArsenalSlot.SECONDARY_MODULE))
        assertTrue(progress.trained(ArsenalSlot.ADDITIONAL_MODULE))
        assertFalse(progress.trained(ArsenalSlot.REAR_VENTS))
        assertEquals(3, progress.purchaseCount)
        assertEquals(world.players.maxHp[0], restored.players.maxHp[0])
        assertEquals(world.players.regenIntervalTicks(0), restored.players.regenIntervalTicks(0))
        assertArrayEquals(checkpointBytes, Checkpoint.read(checkpointBytes)!!.write())
    }
}
