package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.*
import dev.david.tessel.platform.store.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class Fleet74Test {
    private val controls=Array(MAX_PLAYERS){PlayerInput()}
    private fun world(f:TankEvolution,mode:Int=0):World=World(74).apply{
        spawning=false
        devSetFrame(f)
        players.expansionProfiles[0]=ExpansionProfile.fromOwned(setOf(PassiveExpansion.root(PassiveExpansion.familyId(f)),PassiveExpansion.root(PassiveExpansion.frameId(f))),alternate={mode==1},loadFlags={3 or (if(mode==2)8 else 0)})
    }
    @Test fun signatureCombatEffectsAreRealAndTimeLimited(){
        val sniper=world(TankEvolution.RANGER)
        assertTrue(sniper.activateTechnique(0))
        assertEquals(-1,sniper.nearestPlayer(0f,0f,visibleOnly=true))
        sniper.players.techniqueActive[0]=0
        assertEquals(0,sniper.nearestPlayer(0f,0f,visibleOnly=true))
        val cannon=world(TankEvolution.DESTROYER)
        val rate=cannon.players.fireRate(0)
        assertTrue(cannon.activateTechnique(0));assertTrue(cannon.players.fireRate(0)>=rate*2f)
        val rail=world(TankEvolution.PRISM)
        val width=rail.players.bulletRadius(0)
        assertTrue(rail.activateTechnique(0))
        controls[0].fire=true;controls[0].aimX=1f;rail.step(controls)
        assertEquals(5f*width,rail.bullets.radius[0],.001f)
        val basic=world(TankEvolution.BASIC)
        val target=basic.spawnEnemy(Bestiary.SLAB,basic.players.x[0]+30,basic.players.y[0])
        assertTrue(basic.activateTechnique(0));assertTrue(basic.enemies.kx[target]>0)
    }
    @Test fun escortScreenTradesImpactForInterceptionOnlyWhileSelected(){
        val frame=TankEvolution.OVERSEER
        val base=world(frame).players.droneImpact(0)
        val screen=world(frame,2)
        val attack=world(frame,1)
        screen.step(controls)
        attack.step(controls)
        assertEquals(.8f*base,screen.players.droneImpact(0),.001f)
        assertTrue(attack.players.droneImpact(0)>base)
        for(w in listOf(screen,attack)){
            val wing=w.droneWing
            repeat(2){assertTrue(wing.intercept(wing.x[0],wing.y[0],1f))}
        }
        assertEquals(6,screen.droneWing.hp[0])
        assertEquals(5,attack.droneWing.hp[0])
        val wing=screen.droneWing
        repeat(11){assertTrue(wing.intercept(wing.x[0],wing.y[0],1f))}
        assertEquals(1,wing.hp[0])
        assertTrue(wing.intercept(wing.x[0],wing.y[0],1f))
        assertEquals(0,wing.hp[0])
    }
    @Test fun swarmReservesAndPhaseWingExpireWithoutLeavingExtraProtection(){
        val swarm=world(TankEvolution.SWARM)
        repeat(24 * swarm.players.droneReplacementTicks(0) + 1){swarm.step(controls)}
        assertEquals(24,swarm.droneWing.count(0));assertTrue(swarm.activateTechnique(0))
        repeat(50){swarm.step(controls)};assertEquals(48,swarm.droneWing.count(0))
        swarm.players.techniqueActive[0]=1;swarm.step(controls);assertEquals(24,swarm.droneWing.count(0))
        val elite=world(TankEvolution.DREADNOUGHT)
        assertTrue(elite.activateTechnique(0));elite.step(controls)
        val wing=elite.droneWing
        assertEquals(14,wing.hp[0]);assertFalse(wing.intercept(wing.x[0],wing.y[0],2f))
        elite.players.techniqueActive[0]=1;elite.step(controls)
        assertTrue(wing.intercept(wing.x[0],wing.y[0],2f));assertEquals(13,wing.hp[0])
    }
    @Test fun basicCanChooseMothershipAndItsGuardsStayWhileAttackersEngage(){
        val w=World(74)
        w.skipTo(35);w.devOpenShop()
        val slot=(0 until TankEvolution.REWARD_SLOTS).first{TankEvolution.fromReward(w.shop.rewardOffer(0,it))==TankEvolution.MOTHERSHIP}
        assertTrue(w.shop.pickPerk(w,0,slot));w.nextStage();w.spawning=false
        repeat(400){w.step(controls)}
        assertEquals(96,w.droneWing.count(0))
        val p=w.players
        assertTrue(w.commandDrones(0,1,TankEvolution.MOTHERSHIP.ordinal))
        val j=w.spawnEnemy(Bestiary.SLAB,p.x[0]+290f,p.y[0]);w.enemies.hp[j]=100000f
        repeat(72){w.step(controls)}
        val d=w.droneWing
        assertTrue((0 until 96 step 2).all{kotlin.math.hypot(d.x[it]-p.x[0],d.y[it]-p.y[0])<140f})
        assertTrue((0 until 96).count{d.x[it]>p.x[0]+160f}>=40)
    }
    @Test fun allModesAreExclusiveAndSurviveTheStartProfileAndBattleSnapshot(){
        for(f in TankEvolution.entries){
            assertEquals(f.label,3,(0..2).map{Techniques.mode(f,it)}.toSet().size)
            for(mode in 0..2){
                val w=world(f,mode)
                val profile=w.players.expansionProfiles[0]
                val wire=Wire.readLobbyChoice(Wire.lobbyChoice(4,LobbyChoice(expansion=profile)))!!.second.expansion
                assertEquals(mode,wire.modeIndex(f));assertEquals(mode==1 && f.barrels>1 && !f.drones,wire.cycling(f))
                assertEquals(profile,Checkpoint.read(w.capture().write())!!.expansionProfiles[0])
                val buffer=Wire.buffer(MAX_MESSAGE)
                Protocol.writeSnapshot(buffer,w,false,false,0,Events(),Events(),Events(),0,Echo())
                val s=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(buffer)),s)
                assertEquals(mode,s.tankMode[0])
            }
        }
    }
    @Test fun gemsUnlockAnOwnedTanksSpecialistWithoutWaitingForAMission() {
        val frame = TankEvolution.BASIC
        val ledger = Ledger().apply { grantTestCurrency(0, 1000); check(checkoutTank(frame)) }
        val wallet = ledger.gems
        assertFalse(ledger.abilityUnlocked(frame, 3))
        assertFalse(ledger.buyAbility(TankEvolution.TWIN, 3))
        assertFalse(ledger.buyAbility(frame, -1))
        assertTrue(ledger.buyAbility(frame, 3))
        assertFalse(ledger.buyAbility(frame, 3))
        assertEquals(wallet - Techniques.unlockGems[3], ledger.gems)
        val restored = Ledger.read(ledger.write())!!
        assertTrue(restored.abilityUnlocked(frame, 3))
        assertEquals(3, restored.equippedProfile(mapOf(frame to TankLoadout(ability = 3))).choice(frame))
    }

    @Test fun missionRewardsAreGrantedToTheRightFrameAndSurviveReload() {
        val frame = TankEvolution.BASIC
        val other = TankEvolution.TWIN
        val ledger = Ledger().apply {
            grantTestCurrency(0, 1000)
            check(checkoutTank(frame))
            check(checkoutTank(other))
        }
        val wallet = ledger.gems
        val stageKillTarget = TankAbilityRoster.get(frame, 2)!!.achievement.target
        val bossStage = TankAbilityRoster.get(frame, 3)!!.achievement.target
        val run = UUID(74, 1)
        assertTrue(ledger.campaign.begin(run))
        fun award(stage: Int, tank: TankEvolution = frame, kills: Int = 0, bosses: Int = 0) =
            ledger.campaign.award(StageReceipt(run, stage, tank, 1, kills, bosses), 0)

        assertTrue(award(1, kills = stageKillTarget - 1))
        assertFalse(ledger.abilityUnlocked(frame, 1))
        assertFalse(ledger.abilityUnlocked(frame, 2))
        assertTrue(award(2, other, kills = TankAbilityRoster.get(other, 2)!!.achievement.target))
        assertTrue(ledger.abilityUnlocked(other, 2))
        assertFalse(ledger.abilityUnlocked(frame, 2))
        assertTrue(award(3))
        assertTrue(ledger.abilityUnlocked(frame, 1))
        assertTrue(award(bossStage - 1, bosses = 1))
        assertFalse(ledger.abilityUnlocked(frame, 3))

        assertTrue(ledger.campaign.award(StageReceipt(run, bossStage, frame, 0, stageKillTarget, 1, cleared = false), 0))
        assertFalse(ledger.abilityUnlocked(frame, 2))
        assertFalse(ledger.abilityUnlocked(frame, 3))
        assertTrue(award(bossStage, kills = stageKillTarget, bosses = 1))
        assertFalse(award(bossStage, kills = stageKillTarget, bosses = 1))

        val restored = Ledger.read(ledger.write())!!
        assertEquals(wallet, restored.gems)
        assertTrue((1..3).all { restored.abilityUnlocked(frame, it) })
        assertFalse(restored.abilityUnlocked(other, 3))
    }

    @Test fun equippingPurchasedRepairRearmsAnUnequippedCore() {
        val frame = TankEvolution.BASIC
        val ledger = Ledger().apply {
            grantTestCurrency(0, 1000)
            check(checkoutTank(frame))
            check(buyTankLevel(tankLevelQuote(frame)!!))
            check(buyAbility(frame, 1))
        }
        val disabled = TankLoadout.DEFAULT.toggle(TankLoadout.ABILITY)
        val w = World(74)
        val p = w.players
        p.campaignAbilities = true
        p.expansionProfiles[0] = ledger.equippedProfile(mapOf(frame to disabled))
        assertEquals(0, p.techniqueRank(0))
        p.expansionProfiles[0] = ledger.equippedProfile(mapOf(frame to disabled.equipAbility(1)))
        w.spawning = false
        w.step(controls)
        assertEquals(0, p.techniqueCooldown[0])
        assertFalse(w.activateTechnique(0))
        val full = p.maxHp[0]
        p.hp[0] = full - 1
        w.step(controls)
        assertEquals(full - 1, p.hp[0])
        assertTrue(w.activateTechnique(0))
        assertEquals(full, p.hp[0])
        assertTrue(p.techniqueCooldown[0] > 0)
    }
    @Test fun legacyHudAndEightDifferentBentPosesRoundTrip(){
        val b=BattleButton.ABILITY
        val saved=ButtonPlacement.decode(setOf("ABILITY,0.2,0.7,1.2","TANK,0.4,0.5,1.0","DRONES,0.5,0.6,1.0"))
        assertEquals(setOf(b),saved.keys)
        val legacy=saved.getValue(b)
        assertEquals(ButtonForm.CIRCLE,legacy.form)
        var p=legacy.doubleTap().doubleTap().doubleTap()
        val poses=mutableSetOf<Int>()
        repeat(8){
            assertEquals(ButtonForm.BENT,p.form);poses+=p.angle
            assertEquals(p,ButtonPlacement.decode(ButtonPlacement.encode(mapOf(b to p))).getValue(b))
            p=p.doubleTap()
        }
        assertEquals((0..7).toSet(),poses);assertEquals(ButtonForm.CIRCLE,p.form)
    }
}
