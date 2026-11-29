package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.Tally
import dev.david.tessel.core.net.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class TankSpecializationMapTest{
    @Test fun lockedRootsOnlyAndStableThreeStarterChoices(){
        val l=Ledger()
        l.grantTestCurrency(0,100_000)
        val frame=TankEvolution.BASIC
        val root=TankSpecializationMap.rootId(frame)
        val map=TankSpecializationMap.create(l.expansions)
        assertEquals(33,map.points.size)
        assertTrue(map.points.all{it.root})
        assertTrue(map.edges.isEmpty())
        assertFalse(l.unlockTank(TankEvolution.PRISM))
        assertFalse(l.buyTankResearch(frame,PassiveExpansion.children(root).first().id))
        val gems=l.gems;val price=l.tankRootPrice(frame)
        assertTrue(l.unlockTank(frame));assertEquals(gems-price,l.gems)
        assertFalse(l.unlockTank(frame));assertEquals(gems-price,l.gems)
        val after=TankSpecializationMap.create(l.expansions)
        assertEquals(3,after.points.count{it.frame==frame&&!it.root})
        assertTrue(after.points.any{it.id==Techniques.rankId(frame,1)})
        for(p in map.points)assertEquals(p,after.byKey[p.key])
        val child=TankSpecializationMap.visibleChildren(frame,root,l.expansions).first()
        val gold=l.gold
        assertTrue(l.buyTankResearch(frame,child))
        assertEquals(gold,l.gold)
        val next=TankSpecializationMap.create(l.expansions)
        for(p in after.points)assertEquals(p,next.byKey[p.key])
        assertTrue(next.points.any{it.frame==frame&&it.depth==2})
        assertTrue(next.edges.all{it.a in next.byKey&&it.b in next.byKey})
        val loaded=Ledger.read(l.write())!!
        assertEquals(l.expansions,loaded.expansions)
        assertEquals(next.points,TankSpecializationMap.create(loaded.expansions).points)
        assertEquals(l.expansionProfile,loaded.expansionProfile)
        assertNotNull(Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(expansion=l.expansionProfile))))
    }
    @Test fun denseFamilyViewsAndAllTankClustersHaveClearance(){
        val owned=linkedSetOf<String>()
        for(frame in TankEvolution.entries){
            val root=TankSpecializationMap.rootId(frame)
            val family=TankSpecializationMap.familyRoot(frame)
            owned+=root;owned+=family
            for(id in listOf(root,family)){
                val children=TankSpecializationMap.allChildren(frame,id)
                owned.addAll(children)
                for(child in children)owned.addAll(TankSpecializationMap.allChildren(frame,child))
            }
        }
        fun check(map:TankSpecializationMap){
            assertEquals(map.points.size,map.byKey.size)
            assertTrue(map.edges.all{it.a in map.byKey&&it.b in map.byKey})
            for((i,a) in map.points.withIndex())for(j in i+1 until map.points.size){
                val b=map.points[j]
                val required=if(a.root||b.root)72f else 50f
                assertTrue("Insufficient clearance: ${a.key} and ${b.key}",hypot(a.x-b.x,a.y-b.y)>required)
            }
        }
        check(TankSpecializationMap.create(owned))
        for(frame in TankEvolution.entries){
            check(TankSpecializationMap.create(owned,frame,TankSpecializationMap.familyRoot(frame)))
        }
    }
    @Test fun allThirtyThreeTankCellsAndDeepWindowsAreIndependentAndBounded(){
        val l=Ledger();l.setTestWallet(true,true)
        val tally=Tally()
        for(f in TankEvolution.entries)tally.discover(f)
        l.merge(tally)
        for(f in TankEvolution.entries){
            val before=l.tankRootPrice(f)
            val family=TankSpecializationMap.familyRoot(f)
            val root=TankSpecializationMap.rootId(f)
            assertEquals(l.tankResearchPrice(root)!!+(if(family in l.expansions)0 else l.tankResearchPrice(family)!!),before)
            assertTrue(l.unlockTank(f))
            assertTrue(root in l.expansions&&family in l.expansions)
        }
        val frame=TankEvolution.TWIN
        val root=TankSpecializationMap.rootId(frame)
        var parent=root
        repeat(40){
            val next=TankSpecializationMap.visibleChildren(frame,parent,l.expansions).first()
            assertTrue(l.buyTankResearch(frame,next));parent=next
        }
        val map=TankSpecializationMap.create(l.expansions,frame,parent)
        assertTrue(map.points.size<1000)
        assertEquals(map.points.size,map.byKey.size)
        assertTrue(map.points.any{it.frame==frame&&it.id==parent})
        assertTrue(TankSpecializationMap.visibleChildren(frame,parent,l.expansions).all{id->TankSpecializationPoint.key(frame,id) in map.byKey})
        assertTrue(map.edges.all{it.a in map.byKey&&it.b in map.byKey})
        for((i,a) in map.points.withIndex())for(b in map.points.drop(i+1)){
            val min=if(a.root||b.root)72f else 42f
            assertTrue("Overlapping ${a.key} ${b.key}",hypot(a.x-b.x,a.y-b.y)>min)
        }
        assertFalse(l.buyTankResearch(TankEvolution.BASIC,parent))
        val mode=Techniques.rankId(frame,1)
        assertTrue(l.buyTankResearch(frame,mode))
        assertEquals(1,l.expansionProfile.techniqueRank(frame))
        assertEquals(0,l.expansionProfile.techniqueRank(TankEvolution.MACHINE))
        val saved=Ledger.read(l.write())!!
        assertEquals(l.expansions,saved.expansions)
    }
}
