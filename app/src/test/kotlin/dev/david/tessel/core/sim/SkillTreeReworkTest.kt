package dev.david.tessel.core.sim

import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.UpgradeNetwork
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class SkillTreeReworkTest {
    private fun shop(stage: Int = 6, frame: TankEvolution = TankEvolution.BASIC): World = World(71).apply {
        reset(1, 71, Difficulty.EASY)
        enableExpandedSoloSkills()
        adopt(40, stage, Phase.SHOP, 0, 1, Difficulty.EASY, -1, 0f)
        players.evolution[0] = frame
        players.coins[0] = 263
        shop.open(this)
    }

    @Test fun stageFourteenSavedEmptyShelfCanRerollAndBuyMoreThanThreeRanks() {
        val w = shop(stage = 14, frame = TankEvolution.RAMMER)
        w.players.coins[0] = 4_387
        w.progressionPromotions = false
        w.progressionUtilities = false
        for (id in 0 until Upgrades.count) {
            if (w.shop.offered(w, 0, id)) w.players.levels[0][id] =
                Upgrades.soloRankLimit(w.shop.rankCapacity(w, 0, id), w.stage)
        }
        val saved = w.capture().apply {
            stockSaved[0] = true
            stock[0].fill(-1)
        }
        w.restore(checkNotNull(Checkpoint.read(saved.write())), 42, allowArsenal = true) { true }
        assertTrue((0 until SHOP_SLOTS).all { w.shop.item(0, it) < 0 })
        assertTrue(w.shop.futureProgression(w, 0))
        repeat(2) {
            assertTrue(w.shop.canReroll(w, 0))
            assertTrue(w.shop.reroll(w, 0))
            for (slot in 0 until SHOP_SLOTS) assertTrue(w.shop.buy(w, 0, slot))
        }
        val data = w.shop.abilityData(w, 0)
        val packet = ByteBuffer.allocate(4096)
        data.write(packet)
        packet.flip()
        val guest = AbilityShopData.read(packet)
        assertTrue(guest.revisedProgression)
        assertTrue(guest.futureProgression)
        assertFalse(packet.hasRemaining())
    }

    @Test fun promotionChargesOnceKeepsNodeCountAndForecastsOnlyNewStrength() {
        val id = Upgrades.SPEED
        val w = shop()
        val save = w.capture().apply {
            levels[0][id] = 1
            rankPowerBonus[0][id] = Upgrades.rankPower(id, 1, CardRarity.COMMON, true)
            stock[0][0] = CardCode.promotion(id, CardRarity.UNCOMMON)
            stockSaved[0] = true
        }
        w.restore(checkNotNull(Checkpoint.read(save.write())), 72, allowArsenal = true) { true }
        // A saved random promotion becomes a new-rank quote. It never removes the owned rank.
        assertFalse(w.shop.isPromotion(0, 0))
        val stock = (0 until SHOP_SLOTS).map { w.shop.raw(0, it) }
        val before = w.players.coins[0]
        val speed = w.players.moveSpeed(0)
        val cost = checkNotNull(w.shop.promotionPrice(w, 0, id, 1, CardRarity.COMMON))
        assertTrue(w.shop.promote(w, 0, id, 1, CardRarity.COMMON))
        assertFalse(w.shop.promote(w, 0, id, 1, CardRarity.COMMON))
        assertEquals(stock, (0 until SHOP_SLOTS).map { w.shop.raw(0, it) })
        assertEquals(before - cost, w.players.coins[0])
        assertEquals(1, w.players.levels[0][id])
        assertEquals(Upgrades.rankPower(id, 1, CardRarity.UNCOMMON, true), w.players.rankPowerBonus[0][id])
        assertTrue(w.players.moveSpeed(0) > speed)
        val loaded = checkNotNull(Checkpoint.read(w.capture().write()))
        assertEquals(1, loaded.rankTiers[0][id * CardRarity.entries.size + CardRarity.UNCOMMON.ordinal].toInt())
        assertEquals(1, loaded.levels[0][id])
    }

    @Test fun legendaryMovementBarrelAddsFiveWithoutRemovingBaselineRanks() {
        val w = shop()
        val barrel = (1L..500).asSequence().map {
            ArsenalItem(it, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.LEGENDARY,
                ArsenalRarity.LEGENDARY.rollRange.first)
        }.first { it.skillAffinity == Upgrades.SPEED }
        val base = UpgradeNetwork.createWithAffinities(TankEvolution.BASIC) { 0 }
        val equipped = ArsenalLoadout(listOf(barrel))
        val expanded = UpgradeNetwork.createWithAffinities(TankEvolution.BASIC) { id ->
            ArsenalUpgradeOpportunities.extraRanks(equipped, TankEvolution.BASIC, id)
        }
        assertEquals(base.nodes.size + 5, expanded.nodes.size)
        val ranks = expanded.nodes.map { it.id to it.rank }.toSet()
        assertTrue(base.nodes.all { (it.id to it.rank) in ranks })
        assertTrue(expanded.width / expanded.height in .70f..1.60f)
        assertEquals(Upgrades.runCap(Upgrades.SPEED, true), w.shop.rankCapacity(w, 0, Upgrades.SPEED))
        w.players.applyArsenal(0, equipped, newRun = false, progress = ArsenalRunProgress.EMPTY)
        assertEquals(Upgrades.runCap(Upgrades.SPEED, true) + 5, w.shop.rankCapacity(w, 0, Upgrades.SPEED))
        assertEquals(barrel.skillAffinity, barrel.copy(forgeRevision = 19).skillAffinity)
    }
}
