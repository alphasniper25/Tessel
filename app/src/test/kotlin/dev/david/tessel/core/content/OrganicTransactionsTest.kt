package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.stats.*
import dev.david.tessel.core.net.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OrganicTransactionsTest {
    private fun funds()=Ledger().apply{grantTestCurrency(1_000_000,100000)}
    private fun Ledger.generalReady(layers:Int){
        record(RunEntry(1L,Difficulty.HARD,50,1000,50,50,500,10,1,-1,false,500,40,0,0,0,8,true))
        repeat(SkillGraph.nodes.size){ for(node in SkillGraph.nodes) if(!SkillGraph.owns(researchSkills,node.id))buyResearch(node.id) }
        for(t in GeneralTrack.entries)repeat(layers){check(buyLayer(t));repeat(GeneralProgress.PER_LAYER){check(buyRepeat(t))}}
    }
    private fun Ledger.reachTen(f:TankEvolution){
        val id=java.util.UUID.randomUUID();check(campaign.begin(id))
        repeat(4){check(campaign.award(StageReceipt(id,it+1,f,40,0,0),0))}
    }
    @Test fun everyStarterOrderAndProtectedSecrets(){
        fun perm(xs:List<TankEvolution>):List<List<TankEvolution>> = if(xs.isEmpty())listOf(emptyList()) else xs.flatMap{x->perm(xs-x).map{listOf(x)+it}}
        for(order in perm(OrganicResearch.starters)){
            val l=funds()
            assertEquals(1,TankSpecializationMap.network(l).points.size)
            assertFalse(l.unlockTank(order.first()));assertTrue(l.buyTankCore());assertFalse(l.buyTankCore())
            assertEquals(OrganicResearch.starters.toSet(),TankEvolution.entries.filter(l::revealsTank).toSet())
            assertFalse(l.unlockTank(TankEvolution.PRISM))
            for(f in order){assertTrue(l.unlockTank(f));assertFalse(l.unlockTank(f))}
            assertFalse(l.unlockTank(TankEvolution.OVERLORD))
            assertTrue(l.revealsTank(TankEvolution.PRISM))
            assertTrue(l.unlockTank(TankEvolution.PRISM));assertFalse(l.unlockTank(TankEvolution.PRISM))
            assertTrue(l.unlockTank(TankEvolution.OVERSEER));assertTrue(l.unlockTank(TankEvolution.OVERLORD))
        }
    }
    @Test fun sharedCountsArePaidOnceScopedAndPersistent(){
        for(b in OrganicResearch.bridges){
            val l=funds();l.prepareAncestors(b.a);assertTrue(l.unlockTank(b.a));assertFalse(l.buyBridge(b.id))
            l.prepareAncestors(b.b);assertTrue(l.unlockTank(b.b))
            val original=l.expansionProfile;val wallet=l.gems
            assertTrue(l.buyBridge(b.id));assertFalse(l.buyBridge(b.id));assertEquals(wallet-b.gems,l.gems)
            val after=Ledger.read(l.write())!!.expansionProfile
            for(f in TankEvolution.entries)for(e in ExpansionEffect.entries){
                val v=original.count(PassiveExpansion.frameId(f),e)
                assertEquals(v+if(b.applies(f)&&e==b.effect)b.counts else 0,after.count(PassiveExpansion.frameId(f),e))
            }
            assertTrue(b.gems<2*B.Permanent.Mastery.rankBase*b.counts)
            assertEquals(after,Wire.readLobbyChoice(Wire.lobbyChoice(2,LobbyChoice(expansion=after)))!!.second.expansion)
        }
    }
    @Test fun resetScopeCapsAndReplay(){
        val l=funds();val b=OrganicResearch.bridges.first()
        l.prepareAncestors(b.a);check(l.unlockTank(b.a));check(l.unlockTank(b.b));check(l.buyBridge(b.id))
        for(f in listOf(b.a,b.b)){
            for(n in 2..B.Organic.abilityMilestone)check(l.buyTankResearch(f,Techniques.rankId(f,n)))
            for(e in TankMastery.effects){check(l.buyTankResearch(f,TankMastery.id(f,e,1,true)));for(n in 1..B.Organic.tankRequiredRanks)check(l.buyTankResearch(f,TankMastery.id(f,e,n)))}
        }
        l.generalReady(B.Organic.generalCycleLayers)
        for(f in listOf(b.a,b.b)) l.reachTen(f)
        val w=l.gold to l.gems;val permanent=l.researchSkills
        check(l.prestige(b.a,0));assertFalse(l.prestige(b.a,0));assertTrue(l.prestigeEligible(b.b))
        assertEquals(B.Organic.tankRequiredRanks,l.masteryRank(b.a,ExpansionEffect.POWER));assertEquals(B.Organic.abilityMilestone,Techniques.rank(b.a,l.expansions))
        check(l.prestige(null,0));assertFalse(l.prestige(null,0));assertEquals(w,l.gold to l.gems)
        assertEquals(permanent,l.researchSkills);assertTrue(l.ownsBridge(b));assertTrue(GeneralTrack.entries.all{l.rank(it)==0&&l.gates(it)==0})
        val restored=Ledger.read(l.write())!!;assertArrayEquals(l.write(),restored.write())
        for(n in 1 until B.Organic.generalPrestigeCap){l.generalReady(B.Organic.generalCycleLayers);check(l.prestige(null,n))}
        l.generalReady(B.Organic.generalCycleLayers);assertFalse(l.prestige(null,B.Organic.generalPrestigeCap))
        assertTrue(OrganicResearch.prestigeCounts(l.generalPrestige)<=B.Organic.prestigeCountCap)
    }
    @Test fun oldLargeCountersSurviveUntilConfirmedAndRetainExcess(){
        val l=funds();l.generalReady(B.Organic.generalCycleLayers)
        val old=l.write().let{it.copyOf(it.size-(Ledger.V7_EXTRA+dev.david.tessel.core.stats.CampaignBook.BYTES))};old[2]=6
        val b=ByteBuffer.wrap(old).order(ByteOrder.LITTLE_ENDIAN)
        for(t in GeneralTrack.entries){val i=old.size-8*GeneralTrack.entries.size+t.ordinal*8;b.putInt(i,800);b.putInt(i+4,100)}
        val imported=Ledger.read(old)!!;assertEquals(800,imported.rank(GeneralTrack.DAMAGE));assertEquals(0,imported.generalPrestige)
        assertFalse(imported.buyLayer(GeneralTrack.DAMAGE));val wallet=imported.gold to imported.gems
        assertTrue(imported.prestige(null,0))
        assertEquals(800-B.Organic.generalCycleLayers*8,imported.carried(GeneralTrack.DAMAGE))
        assertEquals(wallet,imported.gold to imported.gems);assertArrayEquals(imported.write(),Ledger.read(imported.write())!!.write())
        assertNull(Ledger.read(imported.write().dropLast(1).toByteArray()))
    }
    @Test fun grandfatheredOrphanAndPaidMasteryStayEffectiveAfterReset(){
        val l=funds();val f=TankEvolution.OVERLORD
        l.prepareAncestors(f);check(l.unlockTank(f))
        for(e in TankMastery.effects){
            check(l.buyTankResearch(f,TankMastery.id(f,e,1,true)))
            for(n in 1..6)check(l.buyTankResearch(f,TankMastery.id(f,e,n)))
        }
        for(n in 2..3)check(l.buyTankResearch(f,Techniques.rankId(f,n)))
        // A legal Build 55 account could unlock a regular type directly.
        val data=l.expansions.filterNot{it==OrganicResearch.root(TankEvolution.OVERSEER)||it==OrganicResearch.root(TankEvolution.SNIPER)}.toSet()
        Ledger::class.java.getDeclaredField("expansions").apply{isAccessible=true}.set(l,data)
        val added = dev.david.tessel.core.stats.CampaignBook.FRAMES * 2 + 33 + 32 + 64
        val bytes=l.write().let{it.copyOf(it.size-(Ledger.V7_EXTRA+dev.david.tessel.core.stats.CampaignBook.BYTES+added))};bytes[2]=6
        val old=Ledger.read(bytes)!!;assertTrue(old.ownsTank(f));assertFalse(old.ownsTank(TankEvolution.OVERSEER))
        val map=TankSpecializationMap.network(old);val orphan=TankSpecializationMap.root(f)
        assertTrue(map.overviewEdges.any{it.b==orphan.key})
        assertEquals(0,old.campaign.experience(f));assertFalse(old.prestige(f,0));old.reachTen(f)
        assertTrue(old.prestige(f,0))
        val loaded=Ledger.read(old.write())!!
        for(e in TankMastery.effects){
            assertEquals(6,loaded.veteranRank(f,e));assertEquals(1,loaded.veteranGate(f,e))
            assertEquals(6,loaded.masteryRank(f,e))
            assertTrue(loaded.expansionProfile.count(PassiveExpansion.frameId(f),e)>=6)
        }
        assertEquals(3,loaded.expansionProfile.techniqueRank(f))
        assertFalse(loaded.prestige(f,1))
    }
    @Test fun tankRingsRequireLevelTenPrestigeAndKeepPaidStatsAndSpeed(){
        val l=funds();val f=TankEvolution.BASIC;val effect=ExpansionEffect.POWER
        check(l.buyTankCore());check(l.unlockTank(f))
        val sector=PassiveExpansion.frameId(f)
        val startSpeed=l.expansionProfile.factor(f,ExpansionEffect.MOBILITY)
        for(ring in 1..TankMastery.RINGS){
            assertEquals(ring,l.tankRings(f))
            for(n in TankMastery.firstRank(ring)..TankMastery.lastRank(ring)){
                if((n-1)%TankMastery.PER_LAYER==0)
                    assertTrue(l.buyTankResearch(f,TankMastery.id(f,effect,(n-1)/TankMastery.PER_LAYER+1,true)))
                assertTrue(l.buyTankResearch(f,TankMastery.id(f,effect,n)))
            }
            if(ring==TankMastery.RINGS)break
            val gate=TankMastery.id(f,effect,TankMastery.lastRank(ring)/TankMastery.PER_LAYER+1,true)
            val gems=l.gems
            assertFalse(l.buyTankResearch(f,gate));assertFalse(l.prestige(f,ring-1))
            l.reachTen(f)
            assertFalse(l.buyTankResearch(f,gate))
            val speed=l.expansionProfile.factor(f,ExpansionEffect.MOBILITY)
            assertTrue(speed>startSpeed)
            check(l.prestige(f,ring-1))
            assertEquals(speed,l.expansionProfile.factor(f,ExpansionEffect.MOBILITY),0.00001f)
            assertEquals(gems,l.gems)
            val loaded=Ledger.read(l.write())!!
            assertEquals(ring+1,loaded.tankRings(f))
            assertTrue(loaded.canBuyTankResearch(f,gate))
            assertEquals(TankMastery.lastRank(ring),loaded.masteryRank(f,effect))
            assertTrue(loaded.expansionProfile.count(sector,effect)>0)
            assertEquals(1,loaded.tankRings(TankEvolution.TWIN))
        }
    }
    @Test fun gatesAloneAndAnUnfinishedSeventhTrackCannotQualify(){
        val l=funds();l.generalReady(B.Organic.generalCycleLayers)
        val encoded=l.write()
        val offset=encoded.size-(Ledger.V7_EXTRA+dev.david.tessel.core.stats.CampaignBook.BYTES)-8
        ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN).putInt(offset,l.cycleRanks-1)
        val missed=Ledger.read(encoded)!!
        assertFalse(missed.prestigeEligible(null));assertFalse(missed.prestige(null,0))
        assertTrue(missed.buyRepeat(GeneralTrack.TRADE));assertTrue(missed.prestigeEligible(null))
    }

}
