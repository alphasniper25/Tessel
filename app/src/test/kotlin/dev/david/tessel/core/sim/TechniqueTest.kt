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
    private fun profile(frame:TankEvolution,rank:Int=1,alternate:Boolean=false)=ExpansionProfile.fromOwned(ownership(frame,rank),alternate={alternate})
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
            val kind = Techniques.of(f).kind
            when {
                f.melee -> assertEquals(TechniqueKind.PULSE,kind)
                f.drones -> assertEquals(TechniqueKind.WING_SURGE,kind)
                else -> assertTrue(kind in setOf(TechniqueKind.AUTO_AIM,TechniqueKind.BARREL_CYCLE,TechniqueKind.STREAMLINE,TechniqueKind.OVERCHARGE))
            }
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
        assertTrue(l.buyAbility(f,0))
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
        val w=World(seed=12);w.spawning=false;w.devSetFrame(TankEvolution.BASIC)
        val p=w.players;p.expansionProfiles[0]=profile(TankEvolution.BASIC)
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
    @Test fun alternatingFireUsesEachBarrelOnHostAndGuest() {
        for (frame in TankEvolution.entries.filter{it.barrels>1 && !it.melee && !it.drones}) {
            val w = World(seed=72)
            w.spawning = false
            w.devSetFrame(frame)
            val player = w.players
            player.expansionProfiles[0]=ExpansionProfile.fromOwned(ownership(frame),alternate={true},loadFlags={4})
            assertEquals(0,player.techniqueActive[0])
            val buf = Wire.buffer(MAX_MESSAGE * 2)
            Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),0,Echo())
            val snap = Snapshot()
            Protocol.readSnapshot(Wire.open(Wire.finish(buf)),snap)
            val pilot = Pilot()
            pilot.place(player.x[0],player.y[0])
            val inputs = Array(MAX_PLAYERS){PlayerInput()}
            inputs[0].apply { fire=true; aimX=1f }
            val host = mutableListOf<Int>()
            val guest = mutableListOf<Int>()
            val mounts = TankWeaponGeometry.projectileMounts(frame,frame.barrels,player.bulletRadius(0))
            repeat(260) {
                w.events.clear()
                val fired = player.fired[0]
                w.step(inputs)
                for (i in 0 until w.events.count) if (w.events.kind[i] == Events.SHOT) {
                    assertEquals(1,player.fired[0]-fired)
                    host += w.events.ref[i]
                }
                if (pilot.step(inputs[0],snap,0)) {
                    guest += pilot.lastFiredBarrel+1
                    val last = pilot.shots.count-1
                    val mount = mounts[pilot.lastFiredBarrel]
                    assertEquals(pilot.y+mount.tipY*Balance.PLAYER_RADIUS,pilot.shots.y[last],.01f)
                }
            }
            assertTrue(host.size >= 2*frame.barrels)
            assertEquals(host.indices.map { it%frame.barrels+1 },host)
            assertEquals(guest.indices.map { it%frame.barrels+1 },guest)
            assertTrue(kotlin.math.abs(host.size-guest.size)<=1)
        }
    }

    @Test fun machineBoostRaisesRealShotDamageOnFirstRank() {
        val w=World(seed=1)
        w.devSetFrame(TankEvolution.MACHINE)
        w.players.expansionProfiles[0]=profile(TankEvolution.MACHINE)
        val base=w.players.damage(0)
        val normalRate=w.players.fireRate(0)
        w.players.expansionProfiles[0]=profile(TankEvolution.MACHINE,alternate=true)
        assertTrue(w.players.damage(0)>=base*1.15f)
        val modeRate=w.players.fireRate(0)
        assertTrue(modeRate<normalRate)
        assertTrue(w.activateTechnique(0))
        assertTrue(w.players.fireRate(0)>modeRate)
        w.players.expansionProfiles[0]=profile(TankEvolution.MACHINE)
        assertEquals(base,w.players.damage(0),.001f)
        assertTrue(w.players.techniqueActive[0]>0)
        assertEquals(TechniqueKind.STREAMLINE,Techniques.of(TankEvolution.MACHINE).kind)
    }

    @Test fun bossWavesAreQuietAndLateHealthScalesWithRoomDifficulty() {
        val inputs=Array(MAX_PLAYERS){PlayerInput()}
        for (stage in listOf(5,10,15,20)) {
            val w=World(seed=8)
            w.skipTo(stage)
            w.players.hp[0]=10000
            repeat(720){ w.step(inputs) }
            val types=(0 until w.enemies.count).map{w.enemies.type[it]}
            assertTrue(types.any { Bestiary.of(it).boss })
            assertTrue(types.all { Bestiary.of(it).boss || stage==15 && it==Bestiary.DRONE })
        }
        for ((i,difficulty) in Difficulty.entries.withIndex()) {
            assertEquals(1f,CampaignScaling.lateBossHealth(15,difficulty),0f)
            assertEquals(listOf(1.14f,1.37f,1.42f,1.55f)[i],CampaignScaling.lateBossHealth(50,difficulty),.001f)
        }
    }

    @Test fun scopedAdminUnlocksOnlyTankProgressAndModeSurvivesSave(){
        val l=Ledger()
        val wallet=l.gems
        val coins=l.gold
        assertTrue(l.maxTankTree()>0)
        assertEquals(0,l.maxTankTree())
        assertEquals(wallet,l.gems)
        assertEquals(coins,l.gold)
        assertEquals(0L,l.researchSkills)
        assertEquals(0,l.discoveredPerks)
        val saved=Ledger.read(l.write())!!
        for(frame in TankEvolution.entries){
            assertTrue(saved.ownsTank(frame))
            assertEquals(TankMastery.RINGS,saved.tankRings(frame))
            assertEquals(10,CampaignBook.level(saved.campaign.experience(frame)))
            for(effect in TankMastery.effects)assertEquals(69,saved.masteryRank(frame,effect))
            assertEquals(69,TankFitting.rank(frame,saved.expansions))
            assertEquals(Techniques.MAX_RANK,Techniques.rank(frame,saved.expansions))
        }
        val f=TankEvolution.TRIPLET
        val loadout=TankLoadout(alternate=true).toggle(TankLoadout.ABILITY)
        val prefs=TankLoadout.decode(TankLoadout.encode(mapOf(f to loadout)))
        val equipped=saved.equippedProfile(prefs)
        assertTrue(equipped.alternate(f))
        assertEquals(0,equipped.techniqueRank(f))
        val world=World(seed=9)
        world.players.expansionProfiles[0]=equipped
        val resumed=Checkpoint.read(world.capture().write())!!
        assertEquals(equipped,resumed.expansionProfiles[0])
        assertEquals(equipped,Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(expansion=equipped)))!!.second.expansion)
    }

    @Test fun leveledAbilityLoadoutPersistsAndUsesAuthoritativeStats(){
        val l=Ledger().apply{grantTestCurrency(0,10000)}
        val f=TankEvolution.BASIC
        assertTrue(l.checkoutTank(f))
        val kit=mapOf(f to TankLoadout(ability=1))
        assertEquals(0,l.equippedProfile(kit).choice(f))
        assertTrue(l.buyAbility(f,1))
        assertTrue(l.abilityUnlocked(f,1));assertFalse(l.abilityUnlocked(f,2))
        val w=World(seed=70)
        w.spawning=false
        val pl=w.players
        pl.expansionProfiles[0]=l.equippedProfile(kit)
        assertFalse(w.activateTechnique(0))
        pl.hp[0]=1
        assertTrue(w.activateTechnique(0))
        assertEquals(1+Techniques.of(f,1).heal(pl.maxHp[0],1),pl.hp[0])
        assertFalse(w.activateTechnique(0))
        repeat(3){assertTrue(l.buyTankLevel(l.tankLevelQuote(f)!!))}
        assertFalse(l.abilityUnlocked(f,2))
        assertTrue(l.buyAbility(f,2))
        val surge=kit.mapValues{it.value.copy(ability=2)}
        assertEquals(surge,TankLoadout.decode(TankLoadout.encode(surge)))
        val drive=l.equippedProfile(surge)
        assertEquals(drive,Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(expansion=drive)))!!.second.expansion)
        pl.expansionProfiles[0]=drive;pl.techniqueCooldown[0]=0
        val speed=pl.moveSpeed(0)
        assertTrue(w.activateTechnique(0));assertTrue(pl.moveSpeed(0)>speed)
        val data=Wire.buffer(MAX_MESSAGE*2)
        Protocol.writeSnapshot(data,w,false,false,0,Events(),Events(),Events(),0,Echo())
        val snap=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(data)),snap)
        assertEquals(2,snap.abilityChoice[0]);assertEquals(pl.moveSpeed(0),snap.moveSpeed[0],.001f)
        assertEquals(drive,Checkpoint.read(w.capture().write())!!.expansionProfiles[0])
    }

    @Test fun resumedAimCheckpointUsesExplicitlyEquippedFieldRepair() {
        val frame = TankEvolution.BASIC
        val account = Ledger().apply { grantTestCurrency(0, 10000) }
        assertTrue(account.checkoutTank(frame))
        repeat(3) { assertTrue(account.buyTankLevel(account.tankLevelQuote(frame)!!)) }
        assertTrue(account.buyAbility(frame, 0))
        val starting = World(211)
        starting.players.expansionProfiles[0] = account.equippedProfile(emptyMap())
        val old = checkNotNull(Checkpoint.read(starting.capture().write()))
        assertEquals(0, old.expansionProfiles[0].choice(frame))

        assertTrue(account.buyAbility(frame, 1))
        val profile = mapOf(frame to TankLoadout.DEFAULT.equipAbility(1))
        val selected = account.equippedProfile(TankLoadout.decode(TankLoadout.encode(profile)))
        val resumed = World(211)
        resumed.restore(old, 211, allowArsenal = true) { true }
        val player = resumed.players
        player.expansionProfiles[0] = player.expansionProfiles[0].withSelectedTechnique(frame, selected)
        assertEquals(TechniqueKind.FIELD_REPAIR, player.technique(0).kind)
        player.hp[0] = 1
        assertTrue(resumed.activateTechnique(0))
        assertTrue(player.hp[0] > 1)
        assertEquals(1, checkNotNull(Checkpoint.read(resumed.capture().write())).expansionProfiles[0].choice(frame))
    }

    @Test fun roomDifficultySurvivesWireAndInvalidatesEarlierReadyVotes() {
        val lobby=LobbyReady()
        for (difficulty in Difficulty.entries) {
            val epoch=lobby.revision
            for (p in 0..1) assertTrue(lobby.set(p,epoch,LobbyChoice(ready=true)))
            assertTrue(lobby.chooseDifficulty(difficulty))
            assertFalse(lobby.allReady(listOf(0,1)))
            assertFalse(lobby.set(1,epoch,LobbyChoice(ready=true)))
            val guest=Wire.readLobbyStatus(Wire.lobbyStatus(lobby.status(listOf(0,1),1)))!!
            assertEquals(difficulty,guest.difficulty)
            assertEquals(1,guest.self)
        }
    }

    @Test fun droneModesAndSurgeAreRealAndScoped(){
        val f=TankEvolution.OVERLORD
        val w=World(seed=1);w.spawning=false;w.devSetFrame(f)
        val p=w.players
        assertEquals(1,p.droneMode(0,1));assertEquals(2,p.droneMode(0,2))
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
            if(!f.melee){assertEquals(60,def.duration(96));assertTrue(def.multiplier(1) in 1.0f..1.17f);assertTrue(def.multiplier(96)>1.10f)}
            assertNull(Techniques.purchase(Techniques.rankId(f,97)))
        }
    }

    @Test fun maximumRankSurvivesLedgerProfileSnapshotAndCheckpoint(){
        val l=Ledger();l.setTestWallet(true,true)
        val f=TankEvolution.BASIC
        l.prepareAncestors(f);assertTrue(l.unlockTank(f))
        val run = java.util.UUID(453, 45)
        assertTrue(l.campaign.begin(run))
        assertTrue(l.campaign.award(dev.david.tessel.core.stats.StageReceipt(run,1,f,1,0,0),0))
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
        assertTrue(p.counterShots(0))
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

    @Test fun ownedTankKeepsInterceptionWhileItsAbilityRecovers(){
        val w=World(seed=6);w.spawning=false
        val p=w.players;p.expansionProfiles[0]=profile(TankEvolution.BASIC,3)
        assertTrue(p.counterShots(0));assertTrue(w.activateTechnique(0))
        val cooldown=p.techniqueCooldown[0]
        val inputs=Array(MAX_PLAYERS){PlayerInput()}
        repeat(30){w.step(inputs)}
        assertEquals(cooldown,p.techniqueCooldown[0])
        p.techniqueActive[0]=1;w.step(inputs)
        assertEquals(0,p.techniqueActive[0]);assertEquals(cooldown,p.techniqueCooldown[0])
        w.step(inputs);assertEquals(cooldown-1,p.techniqueCooldown[0])
        p.expansionProfiles[0]=profile(TankEvolution.BASIC,2)
        assertTrue(p.counterShots(0))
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
        p.expansionProfiles[1]=profile(f,alternate=true)
        val modeOn=Wire.action(Wire.SET_TANK_MODE,f.ordinal shl 1)
        host.receive(1,modeOn,0L)
        host.receive(1,modeOn,0L)
        assertTrue(p.expansionProfiles[1].alternate(f))
        assertEquals(0,p.techniqueActive[1])
        host.receive(1,Wire.action(Wire.SET_TANK_MODE,TankEvolution.TRIPLET.ordinal shl 1),0L)
        assertTrue(p.expansionProfiles[1].alternate(f))
        host.receive(1,request,0L);assertTrue(p.techniqueActive[1]>0)
        val before=p.techniqueCooldown[1];host.receive(1,request,0L);assertEquals(before,p.techniqueCooldown[1])
        val buf=Wire.buffer(MAX_MESSAGE*2);Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),1,Echo())
        val snap=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(buf)),snap)
        assertTrue(snap.alternate[1]);assertTrue(snap.tankModeUnlocked[1]);assertFalse(snap.alternate[0])
        assertEquals(1,snap.techniqueRank[1]);assertEquals(before,snap.techniqueCooldown[1]);assertEquals(p.techniqueActive[1],snap.techniqueActive[1])
    }
}
