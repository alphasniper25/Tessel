package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.*
import dev.david.tessel.core.input.Stick
import org.junit.Assert.*
import org.junit.Test

class MenuPlaytestTest {
    @Test fun everyEnemyDamagesThePlayerDuringItsOwnLoop(){
        val missing=mutableListOf<String>()
        for(id in 0 until Bestiary.size){
            val demo=CodexDemo(TankEvolution.BASIC,id)
            var hit=false
            repeat(CodexDemo.LOOP_TICKS){demo.advance(1);hit=hit || demo.lastDamage>0}
            if(!hit)missing+=Bestiary.of(id).name
        }
        assertTrue("No damage from: $missing",missing.isEmpty())
    }
    @Test fun everyUpgradeHasARealBaseAndRankOneLoop(){
        for(id in 0 until Upgrades.count){
            val frame=TankEvolution.entries.firstOrNull{Upgrades.offered(id,it)}?:TankEvolution.BASIC
            val demo=CodexDemo(frame,upgrade=id)
            assertEquals(0,demo.world.players.levels[0][id])
            repeat(CodexDemo.LOOP_TICKS/2+1){demo.advance(1)}
            assertTrue(demo.ranked);assertEquals(1,demo.world.players.levels[0][id])
            repeat(CodexDemo.LOOP_TICKS/2){demo.advance(1)}
            assertFalse(demo.ranked);assertEquals(0,demo.world.players.levels[0][id])
        }
    }
    @Test fun discoverAndBuyIncludeTheWholeCatalogAndSurviveReload(){
        val l=Ledger()
        assertTrue(l.discoverEverything()>0)
        assertEquals(0,l.discoverEverything())
        assertTrue(l.seen.all{it});assertTrue(l.defeated.all{it==0})
        assertTrue(TankEvolution.entries.all(l::knowsTank))
        assertTrue((0 until Upgrades.count).all(l::knowsCard));assertTrue((0 until Perks.count).all(l::knowsPerk))
        assertFalse(l.tankCore)
        l.grantTestCurrency(37,13)
        assertTrue(l.buyEverything()>0)
        val r=Ledger.read(l.write())!!
        assertEquals(37,r.gold);assertEquals(13,r.gems)
        assertTrue(Workshop.ids.all{Workshop.owned(r,it)})
        assertTrue(OrganicResearch.bridges.all(r::ownsBridge))
        assertEquals(0,r.coreRemaining+r.ranksRemaining+r.gatesRemaining)
        assertEquals(r.prestigeLimit(null),r.generalPrestige)
        for(f in TankEvolution.entries){
            assertEquals(10,dev.david.tessel.core.stats.CampaignBook.level(r.campaign.experience(f)))
            assertEquals(r.prestigeLimit(f),r.level(f))
            assertTrue(Techniques.unlockLevels.indices.all { r.abilityUnlocked(f,it) })
            assertTrue(r.ownsTank(f));assertEquals(Techniques.MAX_RANK,Techniques.rank(f,r.expansions))
            assertTrue(TankMastery.effects.all{r.masteryRank(f,it)==TankMastery.MAX_RANK})
        }
        assertEquals(0,r.buyEverything());assertArrayEquals(l.write(),r.write())
    }
    @Test fun anchoredStickClampsItsKnobAndFollowingCanResume(){
        val s=Stick().apply{radius=40f;follow=false;press(1,100f,100f);drag(400f,100f)}
        assertEquals(100f,s.originX,0f);assertEquals(140f,s.knobX,0f);assertEquals(1f,s.x,0f)
        s.follow=true;s.drag(401f,100f);assertTrue(s.originX>100f)
    }
}
