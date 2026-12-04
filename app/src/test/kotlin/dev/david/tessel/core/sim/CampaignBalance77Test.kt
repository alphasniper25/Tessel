package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class CampaignBalance77Test {
    @Test fun ordinaryAndScriptedHitsUseTheSameCapOnEveryCrewSize() {
        for (difficulty in Difficulty.entries) for (seats in listOf(1,3,8)) {
            val w = World(7)
            w.reset(seats,7,difficulty)
            w.skipTo(40)
            val bonus=dev.david.tessel.core.balance.GameBalance.Global.Campaign.impossibleLateHitBonus
            val seat=seats-1
            w.players.maxHp[seat]=100
            w.players.hp[seat]=100
            w.hurtPlayer(seat,Cause.shot(Bestiary.CORE),3,allowRam=false)
            assertEquals(if(difficulty==Difficulty.IMPOSSIBLE)100-minOf(5,2+bonus*30/40) else 97,w.players.hp[seat])
            assertEquals(listOf(120,150,180,300)[difficulty.ordinal],w.reviveTicks())
            w.players.maxHp[seat]=10
            w.players.hp[seat]=10
            w.hurtPlayer(seat,Cause.touch(Bestiary.CORE),1000)
            assertEquals(if(difficulty==Difficulty.IMPOSSIBLE)8 else 0,w.players.hp[seat])
        }
    }

    @Test fun impossibleHitsRespectHullLimitAsStagePressureGrows() {
        for (stage in 1..50) for (hull in listOf(7,10,37,100,180)) for (damage in 1..16) {
            val hit=CampaignScaling.incomingHit(stage,Difficulty.IMPOSSIBLE,hull,damage)
            assertTrue(hit in 1..minOf(5,maxOf(1,(hull*.22f).toInt())))
            if (stage<=10) assertTrue(hit<=damage)
            for (mode in Difficulty.entries.filter{it!=Difficulty.IMPOSSIBLE})
                assertEquals(damage,CampaignScaling.incomingHit(stage,mode,hull,damage))
        }
        assertEquals(1,CampaignScaling.incomingHit(1,Difficulty.IMPOSSIBLE,100,2))
    }

    @Test fun accountWalletAndShopCoinRewardsHaveIndependentMultipliers() {
        val rewards=dev.david.tessel.core.balance.GameBalance.Economy.DifficultyRewards.IMPOSSIBLE
        assertEquals(1.68f,rewards.accountMultiplier.toFloat(),.001f)
        assertTrue(rewards.accountMultiplier>rewards.clearMultiplier)
    }
}
