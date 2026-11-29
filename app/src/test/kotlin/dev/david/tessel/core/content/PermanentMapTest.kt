package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.RunEntry
import org.junit.Assert.*
import org.junit.Test

class PermanentMapTest{
    @Test fun oldPositionsRemainStableAndBranchesAreConnected(){
        val owned=linkedSetOf<String>()
        val initial=PermanentMap.create(owned)
        assertEquals(60+PassiveExpansion.sectorCount,initial.points.size)
        assertTrue(initial.links.any{it.a==PermanentMap.gold(8)&&it.b==PassiveExpansion.root(0)})
        var parent=PassiveExpansion.root(0)
        var previous=initial
        repeat(18){
            owned.add(parent)
            val next=PermanentMap.create(owned)
            for(p in previous.points)assertEquals(p,next.byId[p.id])
            val children=PassiveExpansion.children(parent)
            assertTrue(children.size in 3..4)
            assertTrue(children.all{next.byId.containsKey(it.id)})
            assertTrue(next.links.all{it.a in next.byId&&it.b in next.byId})
            assertEquals(next.points,next.points.distinctBy{it.id})
            previous=next
            parent=children.first().id
        }
        assertEquals(previous.points,PermanentMap.create(owned.toSet()).points)
    }
    @Test fun persistedPurchaseOrderPreservesCoordinates(){
        val l=Ledger()
        repeat(100){l.record(RunEntry(1L,Difficulty.IMPOSSIBLE,50,1400,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))}
        listOf(0,1,3,6,8).forEach{assertTrue(l.buyResearch(it))}
        val root=PassiveExpansion.root(0)
        assertTrue(l.buyExpansion(root))
        val children=PassiveExpansion.children(root)
        assertTrue(l.buyExpansion(children.last().id))
        assertTrue(l.buyExpansion(children.first().id))
        val before=PermanentMap.create(l.expansions)
        val restored=Ledger.read(l.write())!!
        assertEquals(l.expansions.toList(),restored.expansions.toList())
        assertEquals(before.points,PermanentMap.create(restored.expansions).points)
    }
    @Test fun permanentBonusesAreReducedWithoutNerfingTemporaryNodes(){
        val raw=SkillGraph.totals(SkillGraph.MASK)
        val perm=ResearchProgress.bonuses(SkillGraph.MASK)
        assertTrue(perm[SkillBonus.DAMAGE.ordinal]<raw[SkillBonus.DAMAGE.ordinal])
        assertTrue(perm[SkillBonus.FREE_REFRESH.ordinal]<=1)
        val mask=SkillGraph.bit(45) or SkillGraph.bit(46)
        val combined=IntArray(SkillBonus.entries.size)
        ResearchProgress.fillCombined(mask,SkillGraph.bit(45),combined)
        assertEquals(1,combined[SkillBonus.DAMAGE.ordinal])
        assertEquals(SkillGraph.nodes[46].amount,combined[SkillBonus.FIRE_RATE.ordinal])
        assertTrue(PassiveExpansion.percent(64,0)<.03f)
        assertTrue(PassiveExpansion.percent(64,1)<.04f)
        assertTrue(PassiveExpansion.node("0:")!!.price>=6)
    }
}
