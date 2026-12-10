package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.CampaignEconomy
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRunProgress
import org.junit.Assert.*
import org.junit.Test

class ImpossibleCampaignEconomyTest {
    @Test fun impossiblePressureUsesActualCampaignDifficultyForSoloArsenalOnly() {
        val tuning = GameBalance.Arsenal.ImpossibleCampaign
        val world = World(7)
        world.reset(1, 7, Difficulty.IMPOSSIBLE)
        val p = world.players
        assertEquals(Difficulty.IMPOSSIBLE, p.campaignDifficulty)
        val oldDamage = p.damage(0)
        val oldRate = p.fireRate(0)
        p.applySoloArsenal(ArsenalLoadout.EMPTY, newRun = true, progress = ArsenalRunProgress.EMPTY)
        assertEquals(oldDamage * GameBalance.Arsenal.Campaign.projectileDamage * tuning.projectileDamage, p.damage(0), .00001f)
        assertEquals(oldRate * GameBalance.Arsenal.Campaign.fireRate * tuning.fireRate, p.fireRate(0), .00001f)
        val checkpoint = requireNotNull(Checkpoint.read(world.capture().write()))
        world.restore(checkpoint, 7, allowArsenal = true) { true }
        assertTrue(world.players.impossibleArsenal(0))

        world.reset(2, 8, Difficulty.IMPOSSIBLE)
        assertFalse(p.impossibleArsenal(0))
        assertEquals(oldDamage, p.damage(0), .00001f)
    }

    @Test fun impossibleClearPayoutKeepsAGuaranteeAndRewardsEnemyKills() {
        val guaranteed = CampaignEconomy.clearReward(10, 0, 0, Difficulty.IMPOSSIBLE, arsenal = true)
        val collected = CampaignEconomy.clearReward(10, 0, 20, Difficulty.IMPOSSIBLE, arsenal = true)
        val boss = CampaignEconomy.clearReward(10, 0, 20, Difficulty.IMPOSSIBLE, arsenal = true, boss = true)
        assertTrue(guaranteed > CampaignEconomy.clearReward(10, 0, 0, Difficulty.IMPOSSIBLE))
        assertTrue(collected > guaranteed)
        assertTrue(boss > collected)
    }
}
