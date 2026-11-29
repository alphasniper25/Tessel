package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.*
import org.junit.Assert.*
import org.junit.Test

class LayeredProgressionTest{
    private fun rich():Ledger=Ledger().also{l->
        l.record(RunEntry(1L,Difficulty.IMPOSSIBLE,50,1200,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))
        l.grantTestCurrency(1_000_000,100_000)
    }
    @Test fun goldRanksNeedGemLayersAndKeepDamageDirection(){
        val l=rich();val t=GeneralTrack.DAMAGE
        assertFalse(l.buyLayer(t));assertFalse(l.buyRepeat(t))
        listOf(45,46,48,51,53).forEach{assertTrue(l.buyResearch(it))}
        val gold=l.gold;val gems=l.gems
        assertTrue(l.buyLayer(t));assertEquals(gems-GeneralProgress.gemPrice(0),l.gems);assertEquals(gold,l.gold)
        assertFalse(l.buyLayer(t))
        val before=l.expansionProfile.factor(TankEvolution.BASIC,ExpansionEffect.POWER)
        repeat(8){assertTrue(l.buyRepeat(t))}
        assertFalse(l.buyRepeat(t))
        assertTrue(l.expansionProfile.factor(TankEvolution.BASIC,ExpansionEffect.POWER)>before)
        assertTrue(l.buyLayer(t));assertTrue(l.buyRepeat(t))
        assertEquals(9,l.rank(t));assertEquals(2,l.gates(t))
        assertEquals(0,l.rank(GeneralTrack.MOVEMENT))
        val read=Ledger.read(l.write())!!
        assertEquals(l.gold,read.gold);assertEquals(l.gems,read.gems);assertEquals(9,read.rank(t));assertEquals(2,read.gates(t))
        assertEquals(l.expansionProfile,read.expansionProfile)
        assertNotNull(Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(researchSkills=l.researchSkills,expansion=l.expansionProfile))))
        assertFalse(GeneralProgress.valid(1,0))
    }
    @Test fun layerCoordinatesRemainStableAndDeepNavigationIsBounded(){
        val a=GeneralMap.create(listOf(0,0,0,0),listOf(0,0,0,0))
        val b=GeneralMap.create(listOf(8,0,0,0),listOf(2,0,0,0))
        for(p in a.points)assertEquals(p,b.byId[p.id])
        val deep=GeneralMap.create(listOf(900000,0,0,0),listOf(112501,0,0,0))
        assertTrue(deep.points.size<500)
        val old=GeneralMap.create(listOf(900000,0,0,0),listOf(112501,0,0,0),GeneralTrack.DAMAGE,0)
        assertEquals(a.byId[GeneralMap.id(GeneralTrack.DAMAGE,0,-1)],old.byId[GeneralMap.id(GeneralTrack.DAMAGE,0,-1)])
    }
    @Test fun tankResearchNeedsDiscoveryAndGemsButNoGoldGate(){
        val l=Ledger();l.grantTestCurrency(0,1000)
        val f=TankEvolution.TWIN
        val fam=PassiveExpansion.root(PassiveExpansion.familyId(f));val exact=PassiveExpansion.root(PassiveExpansion.frameId(f))
        assertFalse(l.buyTankResearch(f,fam))
        val t=Tally();t.discover(f,IntArray(Upgrades.count).also{it[Upgrades.DAMAGE]=1},1);l.merge(t)
        assertTrue(l.knowsTank(f));assertTrue(l.knowsCard(Upgrades.DAMAGE));assertTrue(l.knowsPerk(0))
        assertFalse(l.knowsTank(TankEvolution.PRISM));assertFalse(l.buyTankResearch(f,exact))
        assertTrue(l.buyTankResearch(f,fam));assertTrue(l.buyTankResearch(f,exact))
        assertEquals(0L,l.researchSkills)
        val r=Ledger.read(l.write())!!
        assertTrue(r.knowsTank(f));assertTrue(r.knowsCard(Upgrades.DAMAGE));assertEquals(l.expansions,r.expansions)
        assertNotNull(Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(expansion=l.expansionProfile))))
        val v4=Ledger().write().let{it.copyOf(it.size-Ledger.V5_TAIL).also{b->b[2]=4}}
        assertTrue(Ledger.read(v4)!!.knowsTank(TankEvolution.BASIC))
    }
    private fun counterWorld(power:Float,licensed:Boolean):World{
        val w=World(seed=2);w.spawning=false
        val f=TankEvolution.BASIC
        if(licensed)w.players.expansionProfiles[0]=ExpansionProfile.fromOwned(setOf(PassiveExpansion.root(PassiveExpansion.familyId(f)),PassiveExpansion.root(PassiveExpansion.frameId(f)))+(1..3).map{Techniques.rankId(f,it)})
        val x=400f;val y=200f
        val i=w.bullets.add(100,x,y,0f,0f,10,10f,8f,0,0)
        w.bullets.counterPower[i]=power
        w.hostile.add(101,x,y,0f,0f,10,1f,5f,0,-1)
        w.step(Array(MAX_PLAYERS){PlayerInput()})
        return w
    }
    @Test fun shooterInterceptionIsLicensedAndStrictlyStronger(){
        val strong=counterWorld(2f,true)
        assertEquals(0,strong.hostile.count);assertEquals(1,strong.bullets.count)
        assertEquals(0f,strong.bullets.counterPower[0],0f)
        assertTrue(strong.droneWing.interceptedRecently(101,strong.tick))
        assertEquals(1,counterWorld(1f,true).hostile.count)
        assertEquals(1,counterWorld(3f,false).hostile.count)
    }
    @Test fun everyEnemyCanRunAnIsolatedPreview(){
        for(id in 0 until Bestiary.size){
            val demo=CodexDemo(TankEvolution.BASIC,id)
            repeat(60){demo.advance(2)}
            assertTrue("enemy $id",demo.world.enemies.count>0)
        }
    }
}
