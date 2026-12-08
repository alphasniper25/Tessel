package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class CleanupDrone89Test {
    private val idle=Array(MAX_PLAYERS){PlayerInput()}

    @Test fun driftersPursueAsSoonAsTheWaveEndsEvenWithALargeCrowd(){
        for(difficulty in Difficulty.entries){
            val w=World(seed=89);w.reset(1,89,difficulty);w.skipTo(4)
            w.spawning=false;w.invincible=true
            val p=w.players
            val j=w.spawnEnemy(Bestiary.DRIFTER,p.x[0]+380f,p.y[0])
            val e=w.enemies
            e.vx[j]=1f;e.vy[j]=0f
            val start=e.x[j]
            w.step(idle)
            assertTrue("ordinary wave should still drift",e.x[j]>start)
            repeat(STAGE_TICKS-2){w.step(idle)}
            assertEquals(Phase.FIGHT,w.phase)
            // Ensure the old <=3 gate would not have opened.
            repeat(8){k->w.spawnEnemy(Bestiary.DRIFTER,250f+k*100f,110f)}
            e.x[j]=p.x[0]+380f;e.y[j]=p.y[0];e.vx[j]=1f;e.vy[j]=0f
            e.kx[j]=0f;e.ky[j]=0f
            val x=e.x[j]
            w.step(idle)
            assertEquals(Phase.CLEAR,w.phase)
            assertFalse(w.cleanupPursuit)
            assertTrue("drifter failed to approach on $difficulty",e.x[j]<x)
            repeat(30){w.step(idle)}
            assertTrue(e.x[j]<x-60f)
        }
    }

    @Test fun cleanupHandlesBothLastFewAndManyStragglers(){
        val w=World(seed=89);w.spawning=false;w.invincible=true
        repeat(STAGE_TICKS){w.step(idle)}
        val p=w.players;val e=w.enemies
        val j=w.spawnEnemy(Bestiary.WISP,p.x[0]+450f,p.y[0])
        assertTrue(w.cleanupPursuit)
        val x=e.x[j]
        w.step(idle)
        assertTrue(e.x[j]<x)
        repeat(5){k->w.spawnEnemy(Bestiary.BLOOM,100f+k*140f,100f)}
        assertFalse(w.cleanupPursuit)
        repeat(dev.david.tessel.core.balance.GameBalance.Enemies.Movement.cleanupPursuitSeconds*TICK_HZ){w.step(idle)}
        assertTrue(w.cleanupPursuit)
        assertTrue(e.count>3)
        val k=e.count-1
        e.x[k]=-620000f;e.y[k]=ARENA_H+100f
        val hp=e.hp[k]
        w.step(idle)
        val r=Bestiary.of(e.type[k]).radius
        assertTrue(e.x[k] in r..ARENA_W-r && e.y[k] in r..ARENA_H-r)
        assertEquals(hp,e.hp[k],0f)
    }

    private fun wingWorld(frame:TankEvolution):World=World(seed=89).apply{
        spawning=false;practice=true;invincible=true
        devSetFrame(frame)
        repeat(maxOf(480,players.droneCapacity(0)*players.droneReplacementTicks(0)+1)){step(idle)}
        assertEquals(players.droneCapacity(0),droneWing.count(0))
        devSpeed.fill(0f)
    }
    private fun target(w:World,dx:Float,dy:Float):Int{
        val j=w.spawnEnemy(Bestiary.SLAB,w.players.x[0]+dx,w.players.y[0]+dy)
        w.enemies.hp[j]=1000000f;w.enemies.maxHp[j]=1000000f
        return j
    }
    private fun assignments(w:World)= (0 until w.players.droneCapacity(0))
        .map{w.droneWing.assignedEnemyId(it)}.filter{it>=0}

    @Test fun everyAutomaticDroneFrameDistributesAcrossTargetsBeforeReinforcing(){
        for(frame in TankEvolution.entries.filter{it.drones}){
            val w=wingWorld(frame)
            val indices=listOf(target(w,220f,0f),target(w,-220f,0f),target(w,0f,200f),target(w,0f,-200f))
            val ids=indices.map{w.enemies.id[it]}
            repeat(8){w.step(idle)}
            val distribution=assignments(w).groupingBy{it}.eachCount()
            assertEquals(frame.label,ids.toSet(),distribution.keys)
            assertEquals(frame.label,w.droneWing.count(0),distribution.values.sum())
            assertTrue(frame.label,distribution.values.max()-distribution.values.min()<=1)
        }
    }

    @Test fun killedAndCompactedTargetsRetargetAndOneRemainingEnemyGetsTheWholeWing(){
        val w=wingWorld(TankEvolution.OVERSEER);val e=w.enemies
        val a=target(w,220f,0f);val b=target(w,-220f,0f)
        val aId=e.id[a];val bId=e.id[b]
        repeat(8){w.step(idle)}
        assertEquals(setOf(aId,bId),assignments(w).toSet())
        w.damageEnemy(a,e.hp[a]+1,0f,0f,0)
        repeat(2){w.step(idle)}
        assertEquals(setOf(bId),assignments(w).toSet())
        assertEquals(w.droneWing.count(0),assignments(w).size)
        e.x[0]=0f;e.y[0]=0f
        w.step(idle)
        assertTrue(assignments(w).isEmpty())
    }

    @Test fun focusAndGuardKeepTheirDefensiveAllocationAndManualControlRemainsManual(){
        val frame=TankEvolution.OVERSEER
        val w=wingWorld(frame)
        target(w,220f,0f);target(w,-220f,0f)
        assertTrue(w.commandDrones(0,1,frame.ordinal))
        repeat(8){w.step(idle)}
        val cap=w.players.droneCapacity(0)
        for(i in 0 until cap)if(i%2==0)assertEquals(-1,w.droneWing.assignedEnemyId(i))
        else assertTrue(w.droneWing.assignedEnemyId(i)>=0)
        assertEquals(2,assignments(w).toSet().size)
        assertTrue(w.commandDrones(0,2,frame.ordinal))
        w.step(idle)
        assertTrue(assignments(w).isEmpty())
        assertTrue(w.commandDrones(0,2,frame.ordinal))
        w.step(idle)
        assertTrue(assignments(w).isEmpty())
        assertTrue(w.droneWing.manualLeader[0]>=0)
    }

    @Test fun coOpOwnersPlanTheirOwnReachableTargets(){
        val w=World(seed=89);w.reset(2,89);w.spawning=false;w.practice=true;w.invincible=true
        val p=w.players
        p.evolution[0]=TankEvolution.OVERSEER;p.evolution[1]=TankEvolution.OVERSEER
        p.x[0]=400f;p.y[0]=ARENA_H*.5f
        p.x[1]=ARENA_W-400f;p.y[1]=ARENA_H*.5f
        w.remote[1]=true
        repeat(480){w.step(idle)}
        w.devSpeed.fill(0f)
        val a=target(w,200f,0f)
        val b=w.spawnEnemy(Bestiary.SLAB,p.x[1]-200f,p.y[1])
        w.enemies.hp[b]=1000000f;w.enemies.maxHp[b]=1000000f
        val aId=w.enemies.id[a];val bId=w.enemies.id[b]
        repeat(8){w.step(idle)}
        for(k in 0 until p.droneCapacity(0))assertEquals(aId,w.droneWing.assignedEnemyId(k))
        for(k in 0 until p.droneCapacity(1))assertEquals(bId,w.droneWing.assignedEnemyId(DroneWing.LIMIT+k))
    }
}
