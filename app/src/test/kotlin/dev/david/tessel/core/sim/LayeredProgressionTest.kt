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
        assertTrue(l.buyLayer(t));assertEquals(gems-l.layerPrice(0),l.gems);assertEquals(gold,l.gold)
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
        assertFalse(l.buyTankResearch(f,fam));assertTrue(l.tankCore);assertTrue(l.ownsTank(f));assertEquals(1000,l.gems);assertTrue(fam in l.expansions)
        assertEquals(0L,l.researchSkills)
        val r=Ledger.read(l.write())!!
        assertTrue(r.knowsTank(f));assertTrue(r.knowsCard(Upgrades.DAMAGE));assertEquals(l.expansions,r.expansions)
        assertNotNull(Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(expansion=l.expansionProfile))))
        val v4=Ledger().write().let{it.copyOf(it.size-(Ledger.V6_TAIL+(Ledger.V7_EXTRA+dev.david.tessel.core.stats.CampaignBook.BYTES))).also{b->b[2]=4}}
        assertTrue(Ledger.read(v4)!!.knowsTank(TankEvolution.BASIC))
    }
    @Test fun everyMajorCoreEndHasItsOwnGateAndSevenLanesAreIndependent(){
        val l=rich()
        assertEquals(SkillSector.entries.toSet(),GeneralTrack.entries.map{it.sector}.toSet())
        assertEquals(7,GeneralTrack.entries.size)
        val empty=GeneralMap.create(emptyList(),emptyList())
        for(t in GeneralTrack.entries){
            assertTrue(empty.edges.contains(GeneralEdge(GeneralMap.coreId(t.coreId),GeneralMap.id(t,0,-1))))
            assertFalse(l.canBuyLayer(t));assertFalse(l.canBuyRepeat(t))
        }
        for(sector in SkillSector.entries)for(i in listOf(0,1,3,6,8))
            assertTrue(l.buyResearch(sector.ordinal*9+i))
        for(t in GeneralTrack.entries){
            val gold=l.gold;val gems=l.gems;val price=l.layerPrice(0)
            assertTrue(t.name,l.buyLayer(t))
            assertEquals(gems-price,l.gems);assertEquals(gold,l.gold)
            assertFalse(l.buyLayer(t))
            repeat(8){val cost=l.repeatPrice(l.rank(t));val before=l.gold;assertTrue(l.buyRepeat(t));assertEquals(before-cost,l.gold)}
            assertFalse(l.buyRepeat(t));assertTrue(l.canBuyLayer(t))
        }
        val read=Ledger.read(l.write())!!
        for(t in GeneralTrack.entries){assertEquals(8,read.rank(t));assertEquals(1,read.gates(t))}
        val map=GeneralMap.create(GeneralTrack.entries.map{l.rank(it)},GeneralTrack.entries.map{l.gates(it)})
        for(p in empty.points)assertEquals(p,map.byId[p.id])
        assertEquals(map.points.size,map.points.distinctBy{it.id}.size)
        assertTrue(map.edges.all{it.a in map.byId&&it.b in map.byId})
        assertEquals(l.expansionProfile,read.expansionProfile)
        assertNotNull(Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(researchSkills=l.researchSkills,expansion=l.expansionProfile))))
    }
    @Test fun v5MigrationPreservesFourLanesAndExistingPurchases(){
        val l=rich()
        val f=TankEvolution.BASIC
        l.prepareAncestors(f);assertTrue(l.unlockTank(f))
        // Version 5 granted the default ability automatically to an owned class.
        l.campaign.unlockAbility(f, 0)
        val root=TankSpecializationMap.rootId(f)
        assertTrue(l.buyTankResearch(f,PassiveExpansion.children(root).first().id))
        for(sector in SkillSector.entries)for(i in listOf(0,1,3,6,8))assertTrue(l.buyResearch(sector.ordinal*9+i))
        for(t in GeneralTrack.entries.take(GeneralProgress.LEGACY_TRACKS)){
            assertTrue(l.buyLayer(t));repeat(3){assertTrue(l.buyRepeat(t))}
        }
        val encoded = l.write()
        assertEquals(13, encoded[2].toInt())
        val v13Tail = Ledger.V6_TAIL + Ledger.V7_EXTRA + CampaignBook.BYTES +
            CampaignBook.FRAMES + 32 + 33 + CampaignBook.FRAMES * 2
        val old = encoded.copyOf(encoded.size - (v13Tail - Ledger.V5_TAIL)).also { it[2] = 5 }
        val restored=Ledger.read(old)!!
        assertEquals(l.gold,restored.gold);assertEquals(l.gems,restored.gems)
        assertEquals(l.expansions,restored.expansions)
        assertEquals(l.researchSkills,restored.researchSkills)
        assertEquals(l.expansionProfile,restored.expansionProfile)
        for(t in GeneralTrack.entries){
            assertEquals(if(t.ordinal<4)3 else 0,restored.rank(t))
            assertEquals(if(t.ordinal<4)1 else 0,restored.gates(t))
        }
        val corrupt=old.copyOf(old.size-1);assertNull(Ledger.read(corrupt))
    }
    @Test fun economyLanesHaveRealAccountBenefitsWithoutChangingRunProfile(){
        val l=rich()
        for(t in GeneralTrack.entries.filter{it.accountOnly}){
            val sector=t.sector
            for(i in listOf(0,1,3,6,8))assertTrue(l.buyResearch(sector.ordinal*9+i))
            assertTrue(l.buyLayer(t));repeat(8){assertTrue(l.buyRepeat(t))}
        }
        assertTrue(l.expansionProfile.isEmpty())
        assertTrue(l.layerPrice(10)<GeneralProgress.gemPrice(10))
        assertTrue(l.repeatPrice(100)<GeneralProgress.goldPrice(100))
        val entry=RunEntry(2L,Difficulty.IMPOSSIBLE,50,1200,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true)
        val before=l.gold
        l.record(entry)
        assertTrue(l.gold-before>ResearchProgress.reward(50,10,true))
        val copy=Ledger.read(l.write())!!
        assertEquals(l.layerPrice(10),copy.layerPrice(10));assertEquals(l.repeatPrice(100),copy.repeatPrice(100))
    }
    @Test fun finishedLaneRetainsLastRankAndDoesNotShowExtraGate(){
        val rank=GeneralProgress.MAX_RANK
        val gates=rank/GeneralProgress.PER_LAYER
        val map=GeneralMap.create(listOf(rank),listOf(gates),GeneralTrack.DAMAGE,gates)
        assertNotNull(map.byId[GeneralMap.id(GeneralTrack.DAMAGE,dev.david.tessel.core.balance.GameBalance.Organic.generalCycleLayers-1,7)])
        assertNull(map.byId[GeneralMap.id(GeneralTrack.DAMAGE,gates,-1)])
        assertFalse(GeneralProgress.canRank(rank,gates,Int.MAX_VALUE))
        assertFalse(GeneralProgress.canGate(SkillGraph.MASK,GeneralTrack.DAMAGE,rank,gates,Int.MAX_VALUE))
    }
    private fun counterWorld(power:Float,licensed:Boolean):World{
        val w=World(seed=2);w.spawning=false
        if(licensed)w.players.perks[0]=1 shl Perks.POINT_DEFENSE
        val x=400f;val y=200f
        val i=w.bullets.add(100,x,y,0f,0f,10,10f,8f,0,0)
        w.bullets.counterPower[i]=power
        w.hostile.add(101,x,y,0f,0f,10,1f,5f,0,-1)
        w.step(Array(MAX_PLAYERS){PlayerInput()})
        return w
    }
    @Test fun shooterInterceptionRequiresThePerkAndAStrongerShot(){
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
