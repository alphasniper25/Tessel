package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.tutorial.Showcase
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class Campaign80Test {
    private val idle=Array(MAX_PLAYERS){PlayerInput()}

    @Test fun eightSeatsCannotBurstPastAnyOpening() {
        for(type in Bestiary.bossOrder+Bestiary.CORE){
            val w=World(seed=80)
            w.reset(8,80,Difficulty.EASY)
            w.invincible=true;w.spawning=false
            if(type==Bestiary.CORE)w.core.begin()
            val e=w.enemies
            val i=w.spawnEnemy(type,ARENA_W/2,ARENA_H/2)
            val id=e.id[i]
            val active=IntArray(4)
            val shots=BooleanArray(4)
            val gimmick=BooleanArray(4)
            var travelled=0f
            var blink=false
            for(t in 1..1600){
                val j=(0 until e.count).firstOrNull{e.id[it]==id} ?: break
                val phase=e.battlePhase[j]
                val x=e.x[j];val y=e.y[j]
                val permitted=e.mode[j]!=0 && !(type==Bestiary.CORE && e.mode[j]==2)
                if(permitted) {
                    active[phase]++
                    if(e.signal[j]==EncounterDirector.RUSH || e.signal[j]==EncounterDirector.BROOD || e.signal[j]==EncounterDirector.PLATES)gimmick[phase]=true
                    if(type==Bestiary.APIARY)for(k in 0 until e.count)if(e.type[k]==Bestiary.DRONE && e.pattern[k]==id && e.hp[k]>0)w.damageEnemy(k,10000000f,0f,0f,0)
                    for(p in 0 until 8)w.damageEnemy(j,10000000f,0f,0f,p)
                }
                if(e.hp[j]<=0f)break
                w.events.clear()
                w.step(idle)
                if(e.id[j]!=id)break
                // A projectile can hit a wall or a pilot and disappear in its spawn tick.
                if(w.events.has(Events.HOSTILE_SPAWN))shots[e.battlePhase[j]]=true
                val displacement=hypot(e.x[j]-x,e.y[j]-y)
                if(e.mode[j]!=0){
                    val r=Bestiary.of(type).radius
                    assertTrue(e.x[j] in r..ARENA_W-r && e.y[j] in r..ARENA_H-r)
                    travelled+=displacement
                    if(displacement>100)blink=true
                }
            }
            val name=Bestiary.of(type).name
            for(phase in 1..3){
                assertTrue("$name phase $phase lasted ${active[phase]}",active[phase]>=B.Enemies.Phases.actionTicks)
                assertTrue("$name phase $phase fired",shots[phase] || gimmick[phase])
            }
            if(type!=Bestiary.RAMPART)assertTrue("$name moved $travelled",travelled>60f)
            if(type==Bestiary.LATTICE)assertTrue(blink)
            assertFalse("$name never finished",(0 until e.count).any{e.id[it]==id && e.hp[it]>0})
        }
    }

    @Test fun previewHullAnchorSurvivesFrameSwitchesAndLoopRestarts(){
        val view=dev.david.tessel.platform.game.Viewport()
        for(frame in listOf(TankEvolution.BASIC,TankEvolution.BLITZ,TankEvolution.MOTHERSHIP)){
            val demo=CodexDemo(frame)
            repeat(CodexDemo.LOOP_TICKS+4){
                demo.advance(2)
                val p=demo.world.players
                view.tankPortrait(640,320,p.x[0],p.y[0])
                assertEquals(320f-65f*640f/540f,view.screenX(p.x[0]),.001f)
                assertEquals(160f,view.screenY(p.y[0]),.001f)
            }
            assertTrue(demo.loops>=1)
        }
    }

    @Test fun snapshotReportsActualPhaseEvenWhileBurstDamageIsHeldAtABoundary(){
        val w=World(seed=80)
        w.spawning=false
        val j=w.spawnEnemy(Bestiary.HEXARCH,900f,300f)
        w.step(idle)
        w.enemies.battlePhase[j]=2
        w.enemies.hp[j]=w.enemies.maxHp[j]*B.Enemies.Phases.lowerHealthShare
        val buf=Wire.buffer(MAX_MESSAGE*2)
        Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),0,Echo())
        val s=Snapshot()
        Protocol.readSnapshot(Wire.open(Wire.finish(buf)),s)
        assertEquals(Bestiary.HEXARCH,s.bossType)
        assertEquals(2,s.bossPhase)
    }

    @Test fun lastWispEngagesAfterTheCleanupDelay(){
        val w=World(seed=80)
        w.reset(1,80,Difficulty.IMPOSSIBLE)
        w.spawning=false;w.invincible=true
        repeat(STAGE_TICKS){w.step(idle)}
        val j=w.spawnEnemy(Bestiary.WISP,ARENA_W*.85f,ARENA_H*.5f)
        repeat(B.Enemies.Movement.cleanupPursuitSeconds*TICK_HZ){w.step(idle)}
        assertTrue(w.cleanupPursuit)
        w.enemies.x[j]=ARENA_W*.85f;w.enemies.y[j]=w.players.y[0]
        val x=w.enemies.x[j];val y=w.enemies.y[j]
        repeat(30){w.step(idle)}
        assertTrue(w.enemies.x[j]<x-10f)
        assertEquals(y,w.enemies.y[j],.1f)
    }

    @Test fun offMapSurvivorsReturnAliveForCleanup() {
        for(type in listOf(Bestiary.WISP,Bestiary.DRIFTER)){
            val w=World(seed=80)
            w.spawning=false; w.invincible=true
            repeat(STAGE_TICKS){w.step(idle)}
            val j=w.spawnEnemy(type,-620000f,ARENA_H+100f)
            val hp=w.enemies.hp[j]
            w.step(idle)
            val r=Bestiary.of(type).radius
            assertEquals(Phase.CLEAR,w.phase)
            assertEquals(hp,w.enemies.hp[j],0f)
            assertTrue(w.enemies.x[j] in r..ARENA_W-r && w.enemies.y[j] in r..ARENA_H-r)
            w.damageEnemy(j,hp+1,0f,0f,0)
            repeat(4*TICK_HZ){w.step(idle)}
            assertEquals(Phase.SHOP,w.phase)
        }
    }

    @Test fun trainingModeAndIndividualChoicesRoundTripAndCannotCarryToANewRun() {
        val lobby=LobbyReady()
        lobby.set(0,lobby.revision,LobbyChoice(ready=true))
        val old=lobby.revision
        lobby.chooseTraining(true)
        assertFalse(lobby.get(0).ready)
        assertFalse(lobby.set(0,old,LobbyChoice(ready=true)))
        val w=World(seed=80)
        w.reset(3,80,Difficulty.EASY)
        for(p in 0..2) {
            val choice=LobbyChoice(preset=p,ready=true)
            val packet=Wire.readLobbyChoice(Wire.lobbyChoice(lobby.revision,choice))!!
            assertTrue(lobby.set(p,packet.first,packet.second))
        }
        val state=Wire.readLobbyStatus(Wire.lobbyStatus(lobby.status(listOf(0,1,2),1)))!!
        assertTrue(state.training)
        for((p,choice) in state.choices.withIndex()){
            Showcase.entries[choice.preset].equip(w,p)
            assertEquals(Showcase.entries[p].frame,w.players.evolution[p])
            assertTrue(w.players.techniqueRank(p)>0)
        }
        w.reset()
        assertEquals(TankEvolution.BASIC,w.players.evolution[0])
        assertFalse(w.players.techniquePreview[0])
        assertFalse(w.showcase)
    }
}
