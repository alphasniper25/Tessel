package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class BossCombat88Test {
    private val idle=Array(MAX_PLAYERS){PlayerInput()}

    @Test fun difficultyHullIsBoundedAcrossEveryBossStageAndCrewSize() {
        for(seats in listOf(1,2,4,8))for(stage in 5..50 step 5){
            val hull=Difficulty.entries.map { difficulty ->
                val w=World(seed=88);w.reset(seats,88,difficulty);w.skipTo(stage);w.bossHpScale()
            }
            assertTrue("easy/normal stage $stage",hull[0] in hull[1]*.45f..hull[1]*.9f)
            assertTrue(hull.zipWithNext().all { (a,b)->a<b })
            assertTrue("impossible/normal stage $stage seats $seats",hull[3]/hull[1]<3f)
        }
        assertEquals(.58f,Difficulty.EASY.bossToughness,.001f)
        assertEquals(.756f,Difficulty.NORMAL.bossToughness,.001f)
        assertEquals(.98f,Difficulty.HARD.bossToughness,.001f)
        assertEquals(1.2f,Difficulty.IMPOSSIBLE.bossToughness,.001f)
    }

    @Test fun difficultyTightensTimingWithoutRemovingCounterplay() {
        val modes=Difficulty.entries.map { BossCombatTempo.of(it) }
        assertTrue(modes.zipWithNext().all { (a,b)->a.warning>b.warning && a.recovery>b.recovery && a.motion<b.motion })
        assertTrue(modes.all { it.warning>=30 && it.recovery>=28 })
    }

    @Test fun hexarchMovesAndShootsInEveryDifficulty() {
        for(difficulty in Difficulty.entries){
            val w=World(seed=88);w.reset(1,88,difficulty);w.spawning=false;w.invincible=true
            val i=w.spawnEnemy(Bestiary.HEXARCH,ARENA_W*.5f,ARENA_H*.27f)
            val e=w.enemies;e.mode[i]=1
            var moved=0f;var fired=false;var exposed=false
            repeat(330){
                val x=e.x[i];val y=e.y[i];val before=w.hostile.count
                w.step(idle)
                moved+=hypot(x-e.x[i],y-e.y[i])
                fired=fired||w.hostile.count>before
                exposed=exposed||e.signal[i]==EncounterDirector.EXPOSED
            }
            assertTrue("hexarch moved $moved on $difficulty",moved>180f)
            assertTrue(fired);assertTrue(exposed)
        }
    }

    @Test fun mazeRepeatsTelegraphedRelocationRatherThanCamping() {
        val w=World(seed=88);w.spawning=false;w.invincible=true
        val i=w.spawnEnemy(Bestiary.GYRE,ARENA_W*.5f,ARENA_H*.3f);w.enemies.mode[i]=2
        val e=w.enemies;var warnings=0;var prior=0
        repeat(650){
            w.step(idle)
            val age=e.timer[i]
            if(age==1&&prior!=1)warnings++
            prior=age
        }
        assertTrue("maze cycles: $warnings",warnings>=3)
    }

    @Test fun lancerIsVulnerableWhileAimingButNotWhileCharging() {
        val w=World(seed=88);w.spawning=false;w.invincible=true
        val i=w.spawnEnemy(Bestiary.LANCER,ARENA_W*.5f,ARENA_H*.3f);w.enemies.mode[i]=1
        val e=w.enemies
        w.step(idle)
        assertEquals(EncounterDirector.AIM,e.signal[i])
        val hp=e.hp[i]
        w.damageEnemy(i,5f,1f,0f,0)
        assertTrue(e.hp[i]<hp)
        repeat(BossCombatTempo.NORMAL.warning){w.step(idle)}
        assertEquals(EncounterDirector.RUSH,e.signal[i])
        assertFalse(w.canDamageEnemy(i))
    }

    @Test fun slipstreamIsVulnerableDuringItsLandingWarning() {
        val w=World(seed=88);w.spawning=false;w.invincible=true
        val i=w.spawnEnemy(Bestiary.LATTICE,ARENA_W*.5f,ARENA_H*.3f);w.enemies.mode[i]=1
        w.step(idle)
        assertEquals(EncounterDirector.LANDING,w.enemies.signal[i])
        val hp=w.enemies.hp[i]
        w.damageEnemy(i,5f,1f,0f,0)
        assertTrue(w.enemies.hp[i]<hp)
    }
}
