package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class CampaignRewards82Test {
    private fun result(seats:Int,win:Boolean=true,left:Boolean=false) =
        RunEntry(1,Difficulty.NORMAL,if(win)50 else 11,300,100,30,100,if(win)10 else 2,seats,-1,left,100,40,0,0,0,0,win)

    @Test fun payoutsMatchWalletForSoloAndCoopIncludingEightSeats() {
        for(seats in listOf(1,2,8)) for(win in listOf(false,true)) for(left in listOf(false,true)) {
            val l=Ledger()
            val run=result(seats,win,left)
            val gold=when {left->0; win && seats==1->250; win->312; seats==1->40; else->50}
            val gems=when {left->0; win && seats==1->7; win->12; seats==1->1; else->2}
            assertEquals(gold,l.campaignGold(run))
            assertEquals(gems,l.campaignGems(run))
            l.record(run)
            val saved=Ledger.read(l.write())!!
            assertEquals(gold,saved.gold)
            assertEquals(gems,saved.gems)
        }
    }

    @Test fun stageAndFinishXpRequireParticipationAndSettleOnce() {
        for (seats in listOf(1,2,8)) {
            val w=World(82)
            w.reset(seats,82,Difficulty.NORMAL)
            val id=UUID(82,seats.toLong())
            val progress=CampaignProgress()
            val controls=Array(MAX_PLAYERS){PlayerInput()}
            repeat(1080){progress.step(w,controls,true,0)}
            val receipt=requireNotNull(progress.receipt(w,id,0))
            assertEquals(if(seats==1)10 else 12,receipt.xp)
            if(seats>1)assertNull(progress.receipt(w,id,1))
            val l=Ledger()
            l.campaign.begin(id)
            assertTrue(l.campaign.award(receipt,1))
            assertFalse(l.campaign.award(receipt,1))
            val entry=result(seats)
            val award=l.campaign.finish(id,TankEvolution.BASIC,true,entry.teamRewardPercent)
            assertEquals(if(seats==1)16 else 20,award!!.earned)
            assertNull(l.campaign.finish(id,TankEvolution.BASIC,true,entry.teamRewardPercent))
        }
    }

    @Test fun startingStatsMatchLiveClassesAcrossDifficultyAndProgression() {
        val account=Ledger()
        for(maxed in listOf(false,true)) {
            if(maxed) account.buyEverything()
            val profile=account.expansionProfile
            for(d in Difficulty.entries) for(c in CharacterDef.entries) {
                val w=World(82)
                w.reset(1,82,d)
                w.players.chooseCharacter(0,c,d.bonusHp)
                w.players.seedResearch(0,account.researchSkills)
                w.players.expansionProfiles[0]=profile
                val stats=StartingTankStats.forClass(c,d,account.researchSkills,profile)
                assertEquals(w.players.maxHp[0],stats.hp)
                assertEquals(w.players.damage(0),stats.damage,0f)
                assertEquals(w.players.moveSpeed(0),stats.speed,0f)
                assertEquals(w.players.fireRate(0),stats.fireRate,0f)
            }
        }
    }
}
