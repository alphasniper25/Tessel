package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class CampaignBalance77Test {
    @Test fun impossiblePressureUsesRealHullAndAppliesToScriptedBossHits() {
        for (difficulty in Difficulty.entries) {
            val w = World(7)
            w.reset(1,7,difficulty)
            w.skipTo(40)
            w.players.maxHp[0]=100
            w.players.hp[0]=100
            w.hurtPlayer(0,Cause.shot(Bestiary.CORE),3,allowRam=false)
            assertEquals(if(difficulty==Difficulty.IMPOSSIBLE)42 else 97,w.players.hp[0])
            assertEquals(if(difficulty==Difficulty.IMPOSSIBLE)450 else 150,w.reviveTicks())
        }
        assertEquals(0,CampaignScaling.minimumHit(1,Difficulty.IMPOSSIBLE,100))
    }

    @Test fun pressureGrowsThroughTheCampaignWithoutReversing() {
        val floors=(1..50).map{CampaignScaling.minimumHit(it,Difficulty.IMPOSSIBLE,120)}
        assertTrue(floors.zipWithNext().all { (before,after) -> after>=before })
        for (mode in Difficulty.entries.filter{it!=Difficulty.IMPOSSIBLE})
            assertTrue((1..50).all { CampaignScaling.minimumHit(it,mode,120)==0 })
    }

    @Test fun accountWalletAndShopCoinRewardsHaveIndependentMultipliers() {
        val rewards=dev.david.tessel.core.balance.GameBalance.Economy.DifficultyRewards.IMPOSSIBLE
        assertEquals(1.68f,rewards.accountMultiplier.toFloat(),.001f)
        assertTrue(rewards.accountMultiplier>rewards.clearMultiplier)
    }
}
