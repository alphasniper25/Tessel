package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.*
import org.junit.Assert.*
import org.junit.Test

class TechniqueTest{
    private fun ownership(frame:TankEvolution,rank:Int=1):Set<String>{
        val ids=mutableSetOf(PassiveExpansion.root(0),PassiveExpansion.root(PassiveExpansion.familyId(frame)),PassiveExpansion.root(PassiveExpansion.frameId(frame)))
        for(i in 1..rank)ids+=Techniques.rankId(frame,i)
        assertTrue(PassiveExpansion.validOwnership(ids,true))
        return ids
    }
    private fun profile(frame:TankEvolution,rank:Int=1)=ExpansionProfile.fromOwned(ownership(frame,rank))
    @Test fun all33FramesHaveIndependentlyPricedLicensedTechniques(){
        assertEquals(33,TankEvolution.entries.size)
        assertEquals(33,TankEvolution.entries.map{Techniques.of(it).name}.toSet().size)
        for(f in TankEvolution.entries){
            val w=World(seed=8);w.spawning=false;w.devSetFrame(f)
            assertFalse(w.activateTechnique(0))
            w.players.expansionProfiles[0]=profile(f,3)
            assertEquals(3,w.players.techniqueRank(0))
            assertTrue(f.label,w.activateTechnique(0))
            assertFalse(w.activateTechnique(0))
            assertTrue(w.players.techniqueCooldown[0]>w.players.techniqueActive[0])
            assertEquals(if(f.melee)TechniqueKind.PULSE else if(f.drones)TechniqueKind.WING_SURGE else TechniqueKind.AUTO_AIM,Techniques.of(f).kind)
            for(other in TankEvolution.entries.filter{it!=f})assertEquals(0,w.players.expansionProfiles[0].techniqueRank(other))
        }
    }
    @Test fun permanentTechniquePurchasesRequireGemsGatewayAndPriorRank(){
        val l=Ledger()
        repeat(15){l.record(RunEntry(1L,Difficulty.IMPOSSIBLE,50,1400,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))}
        val f=TankEvolution.RAMMER
        listOf(0,1,3,6,8).forEach{assertTrue(l.buyResearch(it))}
        assertFalse(l.buyTankResearch(f,Techniques.rankId(f,1)))
        assertTrue(l.buyExpansion(PassiveExpansion.root(0)))
        assertTrue(l.buyExpansion(PassiveExpansion.root(PassiveExpansion.familyId(f))))
        assertTrue(l.buyTankCore());assertTrue(l.unlockTank(f))
        assertEquals(1,l.expansionProfile.techniqueRank(f))
        assertFalse(l.buyTankResearch(f,Techniques.rankId(f,3)))
        for(rank in 2..3){
            val id=Techniques.rankId(f,rank);val cost=Techniques.purchase(id)!!.price;val before=l.gems
            assertTrue(l.buyTankResearch(f,id));assertEquals(before-cost,l.gems);assertFalse(l.buyTankResearch(f,id))
        }
        val back=Ledger.read(l.write())!!
        assertEquals(l.expansions,back.expansions);assertEquals(l.gems,back.gems);assertEquals(3,back.expansionProfile.techniqueRank(f))
    }
    @Test fun pulseIsExplicitCooldownLimitedAndDoesNotRequireMoving(){
        val w=World(seed=9);w.spawning=false;w.devSetFrame(TankEvolution.RAMMER)
        val p=w.players
        val near=w.spawnEnemy(Bestiary.SLAB,p.x[0]+65f,p.y[0])
        val far=w.spawnEnemy(Bestiary.SLAB,p.x[0]+260f,p.y[0])
        for(j in listOf(near,far)){w.enemies.hp[j]=10000f;w.enemies.maxHp[j]=10000f}
        p.expansionProfiles[0]=profile(TankEvolution.RAMMER)
        assertFalse(p.ramMoving(0))
        assertTrue(w.activateTechnique(0))
        assertTrue(w.enemies.hp[near]<10000f);assertTrue(w.enemies.kx[near]>0f)
        assertEquals(10000f,w.enemies.hp[far],0f)
        val hp=w.enemies.hp[near];assertFalse(w.activateTechnique(0));assertEquals(hp,w.enemies.hp[near],0f)
    }
    @Test fun aimAssistUsesRealTargetsAndNeverLatchesTheManualTrigger(){
        val w=World(seed=12);w.spawning=false;w.devSetFrame(TankEvolution.TWIN)
        val p=w.players;p.expansionProfiles[0]=profile(TankEvolution.TWIN)
        val j=w.spawnEnemy(Bestiary.SLAB,p.x[0]+200f,p.y[0])
        w.enemies.hp[j]=10000f;w.enemies.maxHp[j]=10000f
        val inputs=Array(MAX_PLAYERS){PlayerInput()}
        assertTrue(w.activateTechnique(0));w.step(inputs)
        assertTrue(p.fired[0]>0);assertFalse(inputs[0].fire)
        val shots=p.fired[0]
        p.techniqueActive[0]=1;p.reload[0]=0f;w.step(inputs)
        assertEquals(shots,p.fired[0])
        inputs[0].fire=true;inputs[0].aimX=-1f
        p.techniqueActive[0]=10;w.step(inputs)
        assertEquals(-1f,p.aimX[0],.001f)
    }
    @Test fun droneModesAndSurgeAreRealAndScoped(){
        val f=TankEvolution.OVERLORD
        val w=World(seed=1);w.spawning=false;w.devSetFrame(f)
        val p=w.players
        assertEquals(0,p.droneMode(0,1));assertEquals(0,p.droneMode(0,2))
        val owned=ownership(f,2)+setOf(Techniques.modeId(1),Techniques.modeId(2))
        assertTrue(PassiveExpansion.validOwnership(owned,true))
        p.expansionProfiles[0]=ExpansionProfile.fromOwned(owned)
        assertEquals(1,p.droneMode(0,1));assertEquals(2,p.droneMode(0,2))
        val old=p.droneImpact(0)
        assertTrue(w.activateTechnique(0));assertEquals(old*Techniques.of(f).multiplier(2),p.droneImpact(0),.001f)
        p.techniqueActive[0]=0;assertEquals(old,p.droneImpact(0),.001f)
        val cp=Checkpoint.read(w.capture().write())!!
        assertEquals(p.techniqueCooldown[0],cp.techniqueCooldown[0])
        val restored=World(seed=2);restored.restore(cp,2L){true}
        assertEquals(2,restored.players.techniqueRank(0));assertEquals(7,restored.players.droneModes(0))
        assertFalse(restored.activateTechnique(0))
    }
    @Test fun everyFrameRankIsBoundedAndMeaningfullyProgresses(){
        assertEquals(96,Techniques.MAX_RANK)
        for(f in TankEvolution.entries){
            val def=Techniques.of(f)
            assertEquals(if(f.melee)1 else 3,def.duration(1))
            var duration=0;var strength=0;var price=0
            for(rank in 1..Techniques.MAX_RANK){
                val active=def.duration(rank)
                val recovery=def.recovery(rank)
                val boost=def.boostBp(rank)
                val cost=Techniques.rankPrice(f,rank)
                assertTrue(f.label,active>=duration&&active*TICK_HZ<=Techniques.MAX_TIMER_TICKS)
                assertTrue(f.label,recovery*TICK_HZ<=Techniques.MAX_TIMER_TICKS)
                assertTrue(f.label,active.toDouble()/(active+recovery)<=.385)
                assertTrue(f.label,boost>=strength&&boost<=3500)
                assertTrue(f.label,cost>=price&&cost<=80)
                assertTrue(f.label,def.pulseReach(rank)<=160f&&def.pulseStrength(rank)<=.80f)
                val id=Techniques.rankId(f,rank)
                val expected=if(rank==1)PassiveExpansion.root(PassiveExpansion.frameId(f)) else Techniques.rankId(f,rank-1)
                assertEquals(expected,Techniques.purchase(id)!!.parent)
                assertEquals(rank,Techniques.rankOf(f,id))
                duration=active;strength=boost;price=cost
            }
            if(!f.melee){assertEquals(60,def.duration(96));assertTrue(def.multiplier(1)<1.02f);assertTrue(def.multiplier(96)>1.10f)}
            assertNull(Techniques.purchase(Techniques.rankId(f,97)))
        }
    }

    @Test fun maximumRankSurvivesLedgerProfileSnapshotAndCheckpoint(){
        val l=Ledger();l.setTestWallet(true,true)
        val f=TankEvolution.BASIC
        l.prepareAncestors(f);assertTrue(l.unlockTank(f))
        assertEquals(1,l.expansionProfile.techniqueRank(f))
        assertFalse(l.buyTankResearch(f,Techniques.rankId(f,3)))
        for(rank in 2..Techniques.MAX_RANK)assertTrue(l.buyTankResearch(f,Techniques.rankId(f,rank)))
        val restored=Ledger.read(l.write())!!
        assertEquals(l.expansions,restored.expansions)
        assertEquals(96,restored.expansionProfile.techniqueRank(f))
        val choice=LobbyChoice(expansion=restored.expansionProfile)
        assertEquals(17 to choice,Wire.readLobbyChoice(Wire.lobbyChoice(17,choice)))
        val w=World(seed=7);w.spawning=false
        val p=w.players;p.expansionProfiles[0]=restored.expansionProfile
        val before=p.damage(0)
        assertTrue(w.activateTechnique(0))
        assertEquals(before*Techniques.of(f).multiplier(96),p.damage(0),.001f)
        assertFalse(p.counterShots(0))
        val buf=Wire.buffer(MAX_MESSAGE*2);Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),1,Echo())
        val snap=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(buf)),snap)
        assertEquals(96,snap.techniqueRank[0])
        assertEquals(3600,snap.techniqueActive[0])
        assertEquals(p.techniqueCooldown[0],snap.techniqueCooldown[0])
        val cp=Checkpoint.read(w.capture().write())!!
        assertEquals(96,cp.expansionProfiles[0].techniqueRank(f))
        assertEquals(p.techniqueCooldown[0],cp.techniqueCooldown[0])
        val cold=World(seed=8);cold.restore(cp,8L){true}
        assertEquals(0,cold.players.techniqueActive[0])
        assertFalse(cold.activateTechnique(0))
    }

    @Test fun rankThreeNeedsThePointDefensePerkAndRecoveryStartsAfterUse(){
        val w=World(seed=6);w.spawning=false
        val p=w.players;p.expansionProfiles[0]=profile(TankEvolution.BASIC,3)
        assertFalse(p.counterShots(0));assertTrue(w.activateTechnique(0))
        val cooldown=p.techniqueCooldown[0]
        val inputs=Array(MAX_PLAYERS){PlayerInput()}
        repeat(30){w.step(inputs)}
        assertEquals(cooldown,p.techniqueCooldown[0])
        p.techniqueActive[0]=1;w.step(inputs)
        assertEquals(0,p.techniqueActive[0]);assertEquals(cooldown,p.techniqueCooldown[0])
        w.step(inputs);assertEquals(cooldown-1,p.techniqueCooldown[0])
        p.expansionProfiles[0]=profile(TankEvolution.BASIC,2)
        assertFalse(p.counterShots(0))
    }

    @Test fun activeBoostsAreSpecificToTheTankFamilyAndExpire(){
        for(f in listOf(TankEvolution.BASIC,TankEvolution.TWIN,TankEvolution.MACHINE,TankEvolution.SNIPER,TankEvolution.DESTROYER,TankEvolution.OVERLORD)){
            val w=World(seed=3);w.spawning=false;w.devSetFrame(f)
            val p=w.players;p.expansionProfiles[0]=profile(f,24)
            val damage=p.damage(0);val rate=p.fireRate(0);val range=p.range(0);val impact=p.droneImpact(0)
            val def=Techniques.of(f);val multiplier=def.multiplier(24)
            assertTrue(w.activateTechnique(0))
            assertEquals(f.label,damage*(if(def.boost==TechniqueBoost.POWER)multiplier else 1f),p.damage(0),.001f)
            assertEquals(f.label,rate*(if(def.boost==TechniqueBoost.TEMPO)multiplier else 1f),p.fireRate(0),.001f)
            assertEquals(f.label,range*(if(def.boost==TechniqueBoost.RANGE)multiplier else 1f),p.range(0),.001f)
            assertEquals(f.label,impact*(if(def.boost==TechniqueBoost.DRONE_IMPACT)multiplier else 1f),p.droneImpact(0),.001f)
            p.techniqueActive[0]=0
            assertEquals(damage,p.damage(0),.001f);assertEquals(rate,p.fireRate(0),.001f)
            assertEquals(range,p.range(0),.001f);assertEquals(impact,p.droneImpact(0),.001f)
        }
    }

    @Test fun droneAutomationLicensesStayCheap(){
        assertEquals(Techniques.ASSAULT,ExpansionProfile.EMPTY.droneModes())
        assertEquals(4,Techniques.purchase(Techniques.modeId(1))!!.price)
        assertEquals(5,Techniques.purchase(Techniques.modeId(2))!!.price)
        assertEquals(3,Techniques.rankPrice(TankEvolution.OVERSEER,1))
    }

    @Test fun hostRejectsLockedPausedAndStaleFrameActionsAndSendsState(){
        val w=World(seed=12);w.reset(2,12L);w.spawning=false
        val host=HostSession(w){_,_,_->true};host.connect(1)
        val p=w.players;val f=TankEvolution.BASIC
        val request=Wire.action(Wire.ACTIVATE_TECHNIQUE,f.ordinal)
        host.receive(1,request,0L);assertEquals(0,p.techniqueActive[1])
        p.expansionProfiles[1]=profile(f)
        host.allowTechnique={false};host.receive(1,request,0L);assertEquals(0,p.techniqueActive[1])
        host.allowTechnique={true};host.receive(1,Wire.action(Wire.ACTIVATE_TECHNIQUE,TankEvolution.TWIN.ordinal),0L);assertEquals(0,p.techniqueActive[1])
        host.receive(1,request,0L);assertTrue(p.techniqueActive[1]>0)
        val before=p.techniqueCooldown[1];host.receive(1,request,0L);assertEquals(before,p.techniqueCooldown[1])
        val buf=Wire.buffer(MAX_MESSAGE*2);Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),1,Echo())
        val snap=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(buf)),snap)
        assertEquals(1,snap.techniqueRank[1]);assertEquals(before,snap.techniqueCooldown[1]);assertEquals(p.techniqueActive[1],snap.techniqueActive[1])
    }
}
