package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.*
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class PassiveExpansionTest{
    private fun run(d:Difficulty=Difficulty.NORMAL,stage:Int=50,won:Boolean=true,left:Boolean=false,players:Int=1,bosses:Int=10)=RunEntry(
        endedAt=1,difficulty=d,stage=stage,seconds=1400,score=100,kills=100,coins=1000,bosses=bosses,players=players,killedBy=-1,left=left,
        damage=1000,shots=100,hitsTaken=0,downed=0,revives=0,upgrades=10,won=won)
    private fun richLedger(victories:Int=40):Ledger=Ledger().also{l->repeat(victories){l.record(run(Difficulty.IMPOSSIBLE))};listOf(0,1,3,6,8).forEach{assertTrue(l.buyResearch(it))}}
    private fun ownedTree(frame:TankEvolution):Set<String>{
        val roots=listOf(PassiveExpansion.root(0),PassiveExpansion.root(PassiveExpansion.familyId(frame)),PassiveExpansion.root(PassiveExpansion.frameId(frame)))
        val owned=roots.toMutableSet()
        for(root in roots)for(n in PassiveExpansion.children(root)){
            owned+=n.id;owned+=PassiveExpansion.children(n.id).map{it.id}
        }
        assertTrue(PassiveExpansion.validOwnership(owned,true))
        return owned
    }

    @Test fun bossProgressAndVictoryPayGemsAndUnlockConnectedNodes(){
        val l=Ledger()
        l.record(run(stage=11,won=false,bosses=2));l.record(run(left=true));l.recordDuel(true)
        assertEquals(1,l.gems)
        l.record(run(Difficulty.IMPOSSIBLE));assertEquals(10,l.gems)
        val root=PassiveExpansion.root(0);val family=PassiveExpansion.root(PassiveExpansion.familyId(TankEvolution.OVERLORD))
        assertFalse(l.buyExpansion(root))
        assertTrue(l.buyResearch(0))
        repeat(10){l.record(run(Difficulty.IMPOSSIBLE))}
        assertFalse(l.buyExpansion(root)) // must reach the outer gold ring even with sufficient gems
        listOf(1,3,6,8).forEach{assertTrue(l.buyResearch(it))}
        assertTrue(ResearchProgress.edgeReached(l.researchSkills))
        assertFalse(l.buyExpansion(family))
        val rootCost=PassiveExpansion.node(root)!!.price
        var expected=l.gems-rootCost
        assertTrue(l.buyExpansion(root));assertEquals(expected,l.gems)
        assertFalse(l.buyExpansion(root))
        expected-=PassiveExpansion.node(family)!!.price
        assertTrue(l.buyExpansion(family));assertEquals(expected,l.gems)
        val children=PassiveExpansion.visibleChildren(family,l.expansions)
        assertTrue(children.size in 3..4)
        expected-=children.first().price
        assertTrue(l.buyExpansion(children.first().id));assertEquals(expected,l.gems)
        assertEquals(expected,Ledger.read(l.write())!!.gems)
        assertEquals(l.expansions,Ledger.read(l.write())!!.expansions)
        assertEquals(l.expansionProfile,Ledger.read(l.write())!!.expansionProfile)
    }
    @Test fun generatorStableAndOnlyPurchasedParentsRevealNewChildren(){
        val l=richLedger()
        val root=PassiveExpansion.root(0)
        assertTrue(PassiveExpansion.visibleChildren(root,l.expansions).isEmpty())
        assertTrue(l.buyExpansion(root))
        var id=root
        repeat(2){
            val a=PassiveExpansion.children(id);val b=PassiveExpansion.children(id)
            assertEquals(a,b);assertTrue(a.size in 3..4)
            assertTrue(a.all{PassiveExpansion.parent(it)==id})
            val n=a.first();assertTrue(l.buyExpansion(n.id))
            assertEquals(a,PassiveExpansion.children(id))
            id=n.id
        }
        assertFalse(l.buyExpansion(PassiveExpansion.children(id).first().id))
        assertFalse(PassiveExpansion.validOwnership(setOf("0:000"),true))
        assertNull(PassiveExpansion.node("999:"))
        assertNull(PassiveExpansion.node("0:999"))
        val overview=ExpansionMap.overview()
        assertEquals(41,overview.points.size);assertEquals(40,overview.edges.size)
        val branch=ExpansionMap.branch(root,l.expansions)
        assertTrue(branch.points.size>=4)
        assertTrue(branch.edges.all{e->branch.points.any{it.id==e.a}&&branch.points.any{it.id==e.b}})
    }
    @Test fun priorLedgerVersionGetsOneTimeVictoryCreditAndRetainsCoreSkills(){
        val l=richLedger(20)
        val v4=l.write()
        val v3=v4.copyOf(v4.size-17-(Ledger.V6_TAIL+(Ledger.V7_EXTRA+dev.david.tessel.core.stats.CampaignBook.BYTES))).also{it[2]=3}
        val v2=v3.copyOf(v3.size-6).also{it[2]=2}
        val migrated=Ledger.read(v2)!!
        assertEquals(20,migrated.gems);assertEquals(l.researchSkills,migrated.researchSkills)
        assertEquals(20,Ledger.read(migrated.write())!!.gems)
        assertNull(Ledger.read(v3.copyOf(v3.size-1)))
    }
    @Test fun allFramesUseBoundedScopeSpecificRealEffectsAndPersistRunSnapshot(){
        for(f in TankEvolution.entries){
            val owned=ownedTree(f);val profile=ExpansionProfile.fromOwned(owned)
            val w=World(seed=4);val p=w.players;p.evolution[0]=f;p.seedResearch(0,SkillGraph.bit(0))
            val base=if(f.melee)p.ramDamage(0) else if(f.drones)p.droneImpact(0) else p.damage(0)
            val speed=p.moveSpeed(0);val regen=p.regenIntervalTicks(0)
            p.expansionProfiles[0]=profile
            val after=if(f.melee)p.ramDamage(0) else if(f.drones)p.droneImpact(0) else p.damage(0)
            val expected=profile.factor(f,ExpansionEffect.POWER)*(if(f.melee)profile.signatureFactor(f,SignatureEffect.RAM_POWER) else if(f.drones)profile.signatureFactor(f,SignatureEffect.DRONE_POWER) else 1f)
            assertEquals(f.label,base*expected,after,.001f)
            assertEquals(speed*profile.factor(f,ExpansionEffect.MOBILITY)*profile.signatureFactor(f,SignatureEffect.RAM_POWER),p.moveSpeed(0),.001f)
            assertTrue(p.regenIntervalTicks(0)<=regen)
            for(e in ExpansionEffect.entries)assertTrue(profile.factor(f,e) in 1f..1.24f)
            for(e in SignatureEffect.entries)assertTrue(profile.signatureFactor(f,e) in 1f..1.10f)
            val cp=Checkpoint.read(w.capture().write())!!
            assertEquals(profile,cp.expansionProfiles[0])
            assertEquals(Checkpoint.EXPANDED_FORMAT,cp.write()[2].toInt())
            val restored=World(seed=5);restored.restore(cp,5L){true}
            assertEquals(profile,restored.players.expansionProfiles[0])
            assertEquals(after,if(f.melee)restored.players.ramDamage(0) else if(f.drones)restored.players.droneImpact(0) else restored.players.damage(0),.001f)
            restored.reset(seed=6L);assertTrue(restored.players.expansionProfiles[0].isEmpty())
        }
    }
    @Test fun wireProfilesRoundTripAndRejectInvalidOrDisconnectedCounts(){
        val f=TankEvolution.DREADNOUGHT;val profile=ExpansionProfile.fromOwned(ownedTree(f))
        val choice=LobbyChoice(researchSkills=SkillGraph.bit(0),expansion=profile)
        assertEquals(7 to choice,Wire.readLobbyChoice(Wire.lobbyChoice(7,choice)))
        val status=LobbyStatus(9,0,listOf(choice,LobbyChoice()))
        assertEquals(status,Wire.readLobbyStatus(Wire.lobbyStatus(status)))
        val bad=Wire.lobbyChoice(7,choice).also{it[24+ExpansionEffect.SIGNATURE.ordinal]=127}
        assertNull(Wire.readLobbyChoice(bad))
        val buf=ByteBuffer.allocate(ExpansionProfile.BYTES)
        profile.write(buf);buf.flip();assertEquals(profile,ExpansionProfile.read(buf))
        assertNull(Wire.readLobbyChoice(Wire.lobbyChoice(7,LobbyChoice(expansion=profile))))
    }
}
