package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.CampaignEconomy
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import org.junit.Assert.*
import org.junit.Test

class ArsenalCombatCalibrationTest {
    private val tuning = GameBalance.Arsenal.Campaign

    @Test fun soloCalibrationUsesNativeStatsAndDoesNotApplyToOrdinaryWorld() {
        val ordinary = World(20)
        val arsenal = World(20)
        for (world in listOf(ordinary, arsenal)) {
            world.reset(1, 20, Difficulty.NORMAL)
            world.devSetFrame(TankEvolution.BASIC)
        }
        arsenal.players.applySoloArsenal(ArsenalLoadout.EMPTY, newRun = true, progress = ArsenalRunProgress.EMPTY)
        assertEquals(ordinary.players.damage(0) * tuning.projectileDamage, arsenal.players.damage(0), .00001f)
        assertEquals(ordinary.players.fireRate(0) * tuning.fireRate, arsenal.players.fireRate(0), .00001f)
        val ordinaryCrit = ordinary.players.criticalMultiplier(0)
        assertEquals(1f + (ordinaryCrit - 1f) * tuning.criticalBonus, arsenal.players.criticalMultiplier(0), .00001f)
        assertEquals(ordinary.enemyHpScale() * tuning.enemyHull, arsenal.enemyHpScale(), .00001f)
        assertEquals(ordinary.bossHpScale() * tuning.bossHull, arsenal.bossHpScale(), .00001f)
    }

    @Test fun repeatedEquipmentBonusesKeepLargestContributionAndDiminishSecondary() {
        val world = World(17)
        world.reset(1, 17, Difficulty.NORMAL)
        val pilot = world.players
        val base = pilot.damage(0)
        val barrel = ArsenalItem(1, ArsenalArchetype.CALIBRATED_BARREL, ArsenalRarity.MYTHIC, 9)
        val ammo = ArsenalItem(2, ArsenalArchetype.DENSE_AMMO, ArsenalRarity.RARE, 6)
        pilot.applySoloArsenal(ArsenalLoadout(listOf(barrel, ammo)), newRun = true)
        val expected = 1f + (.09f + .06f * tuning.stackContribution)
        assertEquals(base * expected, pilot.damage(0), .00001f)
    }

    @Test fun calibratedClearRewardsIncludeGuaranteedBossIncomeWithoutChangingNormalQuote() {
        val regular = CampaignEconomy.clearReward(5, 12, 8, Difficulty.NORMAL)
        val calibrated = CampaignEconomy.clearReward(5, 12, 8, Difficulty.NORMAL, arsenal = true)
        val boss = CampaignEconomy.clearReward(5, 12, 8, Difficulty.NORMAL, arsenal = true, boss = true)
        assertTrue(calibrated > regular)
        assertTrue(boss > calibrated)
        assertEquals(regular, CampaignEconomy.clearReward(5, 12, 8, Difficulty.NORMAL, boss = true))
    }
}
