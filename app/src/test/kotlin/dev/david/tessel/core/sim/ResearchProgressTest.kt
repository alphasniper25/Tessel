package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.*
import org.junit.Assert.*
import org.junit.Test

class ResearchProgressTest{
    private fun run(left:Boolean=false,difficulty:Difficulty=Difficulty.NORMAL,stage:Int=11,bosses:Int=2)=RunEntry(1L,difficulty,stage,300,100,50,1000,bosses,1,-1,left,100,100,0,0,0,1,false)
    @Test fun accountCurrencyIsEarnedSpentAndSaved(){
        val l=Ledger()
        l.record(run(true));assertEquals(0,l.researchCores)
        l.record(run(stage=5,bosses=0));assertEquals(16,l.researchCores);assertEquals(4,l.researchStage)
        val cost=ResearchProgress.price(0L,0)
        assertTrue(cost>12)
        assertFalse(l.buyResearch(0));l.record(run())
        assertTrue(l.buyResearch(0));assertEquals(66-cost,l.researchCores);assertEquals(10,l.researchStage)
        assertFalse(l.buyResearch(0));assertFalse(l.buyResearch(8))
        val saved=Ledger.read(l.write())!!
        assertEquals(l.researchSkills,saved.researchSkills);assertEquals(l.researchCores,saved.researchCores)
    }
    @Test fun difficultyRaisesRunCoinsAndTheGoldActuallyCredited(){
        var previousGold=0
        var previousClear=0
        for(difficulty in Difficulty.entries){
            val account=Ledger()
            val entry=run(difficulty=difficulty)
            val quote=account.campaignGold(entry)
            account.record(entry)
            assertEquals(quote,account.gold)
            assertTrue(account.gold>previousGold)
            previousGold=quote
            val clear=CampaignEconomy.clearReward(10,30,20,difficulty)
            assertTrue(clear>previousClear)
            previousClear=clear
        }
    }

    @Test fun permanentSkillsSeedOnceAndSurviveSave(){
        val w=World(seed=1);val p=w.players
        val mask=SkillGraph.bit(27) or SkillGraph.bit(28)
        val hp=p.maxHp[0];p.seedResearch(0,mask);p.seedResearch(0,mask)
        assertEquals(hp+1,p.maxHp[0]);assertEquals(mask,p.skillMask(0))
        val cp=Checkpoint.read(w.capture().write())!!
        assertEquals(mask,cp.startingSkillNodes[0])
        val restored=World(seed=2);restored.restore(cp,2L){true}
        assertEquals(hp+1,restored.players.maxHp[0]);assertEquals(mask,restored.players.skillMask(0))
    }
}
