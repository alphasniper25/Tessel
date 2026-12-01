package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.Tally
import dev.david.tessel.core.sim.*
import dev.david.tessel.core.net.*
import org.junit.Assert.*
import org.junit.Test

class TankMasteryTest{
    @Test fun all33FramesHaveThreeIndependentDeterministicTracks(){
        for(frame in TankEvolution.entries){
            val l=Ledger();l.setTestWallet(true,true)
            val tally=Tally();tally.discover(frame);l.merge(tally)
            l.prepareAncestors(frame);assertTrue(l.unlockTank(frame))
            repeat(TankMastery.RINGS-1){l.earnTankPrestige(frame)}
            assertEquals(3,TankMastery.roots(frame).size)
            for(effect in TankMastery.effects){
                val sector=PassiveExpansion.frameId(frame)
                var before=l.expansionProfile.count(sector,effect)
                val first=TankMastery.id(frame,effect,1)
                assertFalse(l.buyTankResearch(frame,first))
                for(layer in 1..TankMastery.MAX_LAYER){
                    val gate=TankMastery.id(frame,effect,layer,true)
                    val purchase=TankMastery.purchase(gate)!!
                    assertTrue(gate,l.buyTankResearch(frame,gate))
                    assertEquals("Gate is not a stat boost",before,l.expansionProfile.count(sector,effect))
                    assertFalse(l.buyTankResearch(frame,gate))
                    assertEquals(purchase.parent,PassiveExpansion.parent(PassiveExpansion.node(gate)!!))
                    for(rank in (layer-1)*TankMastery.PER_LAYER+1..minOf(TankMastery.MAX_RANK,layer*TankMastery.PER_LAYER)){
                        val id=TankMastery.id(frame,effect,rank)
                        assertTrue(id,l.buyTankResearch(frame,id))
                        before++
                        assertEquals(before,l.expansionProfile.count(sector,effect))
                        assertFalse(l.buyTankResearch(frame,id))
                    }
                }
                assertTrue(TankMastery.children(TankMastery.id(frame,effect,69)).isEmpty())
                assertNull(TankMastery.purchase(TankMastery.id(frame,effect,70)))
            }
            for(n in 1..69)assertTrue("${frame.label} fitting $n",l.buyTankResearch(frame,TankFitting.id(frame,n)))
            assertFalse(l.buyTankResearch(frame,TankFitting.id(frame,70)))
            val values=dev.david.tessel.ui.screens.tankStats(frame,l.expansionProfile,0L)
            assertEquals(4,values.size)
            assertTrue(values.all{it.isNotBlank()})
            val saved=Ledger.read(l.write())!!
            assertEquals(l.expansions,saved.expansions)
            assertEquals(l.expansionProfile,saved.expansionProfile)
            assertEquals(0L,saved.researchSkills)
            val choice=LobbyChoice(expansion=saved.expansionProfile)
            assertNotNull(Wire.readLobbyChoice(Wire.lobbyChoice(1,choice)))
        }
    }
    @Test fun masteryIsGemOnlyAndSpecificToOneTank(){
        val l=Ledger();l.grantTestCurrency(200,100_000)
        val f=TankEvolution.BASIC;l.prepareAncestors(f);assertTrue(l.unlockTank(f))
        val effect=ExpansionEffect.POWER
        val sector=PassiveExpansion.frameId(f)
        val gold=l.gold;val before=l.expansionProfile
        val gate=TankMastery.id(f,effect,1,true)
        val cost=l.tankResearchPrice(gate)!!
        val gems=l.gems
        assertTrue(l.buyTankResearch(f,gate));assertEquals(gems-cost,l.gems)
        assertEquals(before,l.expansionProfile)
        repeat(8){index->
            val id=TankMastery.id(f,effect,index+1)
            val quote=l.tankResearchPrice(id)!!;val previous=l.gems
            assertTrue(l.buyTankResearch(f,id));assertEquals(previous-quote,l.gems)
        }
        assertFalse(l.buyTankResearch(f,TankMastery.id(f,effect,9)))
        assertTrue(l.buyTankResearch(f,TankMastery.id(f,effect,2,true)))
        assertEquals(gold,l.gold)
        val p=PlayerState().apply{reset(1);evolution[0]=f}
        p.expansionProfiles[0]=before;val damage=p.damage(0)
        p.expansionProfiles[0]=l.expansionProfile;assertTrue(p.damage(0)>damage)
        assertEquals(before.factor(TankEvolution.TWIN,effect),l.expansionProfile.factor(TankEvolution.TWIN,effect),.00001f)
        assertTrue(l.expansionProfile.count(sector,effect)>0)
        assertFalse(PassiveExpansion.validOwnership(setOf(TankMastery.id(f,effect,2)),true))
    }
}
