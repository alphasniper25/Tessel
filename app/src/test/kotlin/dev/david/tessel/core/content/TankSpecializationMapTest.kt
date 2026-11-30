package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.Tally
import dev.david.tessel.core.net.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class TankSpecializationMapTest{
    @Test fun overviewUsesActualEvolutionHierarchyAndSpacedCards(){
        val map=TankSpecializationMap.overview()
        assertTrue(map.overview)
        assertEquals(33,map.points.size)
        assertEquals(TankEvolution.entries.size-OrganicResearch.starters.size,map.edges.size)
        for(f in TankEvolution.entries){
            val p=TankSpecializationMap.root(f);assertEquals(p,map.byKey[p.key])
            val parent=OrganicResearch.parent(f)?:continue
            val a=TankSpecializationMap.root(parent)
            assertTrue(map.edges.contains(TankSpecializationEdge(a.key,p.key)))
            assertTrue(hypot(p.x,p.y)>hypot(a.x,a.y))
        }
        for((i,a) in map.points.withIndex())for(b in map.points.drop(i+1))
            assertTrue(abs(a.x-b.x)>=TankSpecializationMap.ROOT_W||abs(a.y-b.y)>=TankSpecializationMap.ROOT_H)
    }
    @Test fun regularTypesUnlockIndependentlyAndRevealOnlyNextRanks(){
        val l=Ledger();l.grantTestCurrency(0,100_000)
        val f=TankEvolution.TWIN;val other=TankEvolution.MACHINE
        assertFalse(l.knowsTank(f))
        assertEquals(1,TankSpecializationMap.research(f,l.expansions).points.size)
        assertFalse(l.unlockTank(TankEvolution.PRISM))
        val root=TankSpecializationMap.rootId(f)
        l.prepareAncestors(f);val gold=l.gold;val gems=l.gems;val cost=l.tankRootPrice(f)
        l.prepareAncestors(f);assertTrue(l.unlockTank(f));assertEquals(gems-cost,l.gems);assertEquals(gold,l.gold)
        assertFalse(l.unlockTank(f))
        val first=TankSpecializationMap.research(f,l.expansions)
        assertEquals(4,first.points.size)
        assertEquals(3,first.edges.size)
        assertTrue(first.points.any{it.id==Techniques.rankId(f,1)})
        assertEquals(1,TankSpecializationMap.research(other,l.expansions).points.size)
        val gate=TankMastery.id(f,ExpansionEffect.POWER,1,true)
        assertFalse(l.buyTankResearch(f,TankMastery.id(f,ExpansionEffect.POWER,1)))
        assertTrue(l.buyTankResearch(f,gate))
        val expanded=TankSpecializationMap.research(f,l.expansions)
        assertEquals(6,expanded.points.size)
        for(p in first.points)assertEquals(p,expanded.byKey[p.key])
        val rank=TankMastery.id(f,ExpansionEffect.POWER,1)
        assertTrue(expanded.points.any{it.id==rank})
        assertFalse(expanded.points.any{it.id==TankMastery.id(f,ExpansionEffect.POWER,2)})
        assertTrue(l.buyTankResearch(f,rank))
        l.prepareAncestors(other);assertTrue(l.unlockTank(other))
        assertEquals(4,TankSpecializationMap.research(other,l.expansions).points.size)
        assertFalse(l.buyTankResearch(other,rank))
        assertTrue(l.buyTankResearch(f,Techniques.rankId(f,1)))
        assertEquals(1,l.expansionProfile.techniqueRank(f))
        assertEquals(0,l.expansionProfile.techniqueRank(other))
        val loaded=Ledger.read(l.write())!!
        assertEquals(l.expansions,loaded.expansions);assertEquals(l.gems,loaded.gems)
        assertEquals(l.expansionProfile,loaded.expansionProfile)
        assertEquals(TankSpecializationMap.research(f,l.expansions).points,TankSpecializationMap.research(f,loaded.expansions).points)
        assertNotNull(Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(expansion=l.expansionProfile))))
    }

    @Test fun all33FramesHaveCompleteSpacedStableMasteryAndAbilityLanes(){
        for(f in TankEvolution.entries){
            val root=TankSpecializationMap.rootId(f)
            val owned=linkedSetOf(root,TankSpecializationMap.familyRoot(f))
            for(effect in TankMastery.effects)for(layer in 1..TankMastery.MAX_LAYER){
                owned+=TankMastery.id(f,effect,layer,true)
                for(rank in (layer-1)*TankMastery.PER_LAYER+1..layer*TankMastery.PER_LAYER)
                    owned+=TankMastery.id(f,effect,rank)
            }
            for(rank in 1..Techniques.MAX_RANK)owned+=Techniques.rankId(f,rank)
            val map=TankSpecializationMap.research(f,owned)
            assertEquals(1+3*(TankMastery.MAX_RANK+TankMastery.MAX_LAYER)+Techniques.MAX_RANK,map.points.size)
            assertEquals(map.points.size-1,map.edges.count{!it.adjacency});assertTrue(map.edges.any{it.adjacency})
            assertEquals(map.points.size,map.byKey.size)
            assertTrue(map.points.all{it.frame==f})
            assertTrue(map.edges.all{it.a in map.byKey&&it.b in map.byKey})
            for((i,a) in map.points.withIndex())for(b in map.points.drop(i+1)){
                val halfW=((if(a.root)TankSpecializationMap.ROOT_W else TankSpecializationMap.NODE_W)+(if(b.root)TankSpecializationMap.ROOT_W else TankSpecializationMap.NODE_W))/2
                val halfH=((if(a.root)TankSpecializationMap.ROOT_H else TankSpecializationMap.NODE_H)+(if(b.root)TankSpecializationMap.ROOT_H else TankSpecializationMap.NODE_H))/2
                assertTrue("Overlapping research ${a.key} ${b.key}",abs(a.x-b.x)>=halfW+40f||abs(a.y-b.y)>=halfH+40f)
            }
            for(lane in 0..3){
                val points=map.points.filter{it.lane==lane}
                assertTrue(points.isNotEmpty())
                assertTrue(points.zipWithNext().all{(a,b)->map.edges.any{!it.adjacency&&it.a==a.key&&it.b==b.key}})
                val partial=TankSpecializationMap.research(f,owned- points.last().id)
                for(p in partial.points)assertEquals(p,map.byKey[p.key])
            }
        }
    }

    @Test fun oldFrameAndFamilyResearchAndDroneCommandsStayAccessible(){
        val l=Ledger();l.setTestWallet(true,true)
        val f=TankEvolution.OVERSEER
        l.prepareAncestors(f);assertTrue(l.unlockTank(f))
        val root=TankSpecializationMap.rootId(f);val family=TankSpecializationMap.familyRoot(f)
        val old=PassiveExpansion.children(root).first().id
        assertTrue(l.buyTankResearch(f,old))
        val child=PassiveExpansion.children(old).first().id
        assertTrue(l.buyTankResearch(f,child))
        assertTrue(l.buyTankResearch(f,Techniques.modeId(1)))
        assertTrue(l.buyTankResearch(f,Techniques.modeId(2)))
        assertTrue(TankSpecializationMap.legacy(f,l.expansions,root).points.any{it.id==old})
        assertTrue(TankSpecializationMap.legacy(f,l.expansions,old).points.any{it.id==child})
        val commands=TankSpecializationMap.legacy(f,l.expansions,family)
        assertTrue(commands.points.any{it.id==Techniques.modeId(1)})
        assertTrue(commands.points.any{it.id==Techniques.modeId(2)})
        assertFalse(TankSpecializationMap.research(f,l.expansions).points.any{it.id==family||it.id==old})
        val saved=Ledger.read(l.write())!!
        assertEquals(l.expansions,saved.expansions);assertEquals(l.expansionProfile,saved.expansionProfile)
        assertEquals(Techniques.ALL_MODES,saved.expansionProfile.droneModes())
        assertFalse(l.unlockTank(TankEvolution.PRISM))
        val tally=Tally();tally.discover(TankEvolution.PRISM);l.merge(tally)
        l.prepareAncestors(TankEvolution.PRISM);assertTrue(l.unlockTank(TankEvolution.PRISM))
    }
}
