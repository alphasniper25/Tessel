package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class DroneAggressionTest {
    @Test fun everyLivingDroneLeavesOrbitForAnEnemy(){
        for(frame in TankEvolution.entries.filter{it.drones}){
            val w=World(seed=71L);w.spawning=false;w.practice=true;w.devSetFrame(frame)
            val p=w.players
            val idle=Array(MAX_PLAYERS){PlayerInput()}
            repeat(maxOf(480,frame.droneSpec!!.cap * w.players.droneReplacementTicks(0) + 1)){w.step(idle)}
            val cap=frame.droneSpec!!.cap
            assertEquals(cap,w.droneWing.count(0))
            val d=w.droneWing
            val j=w.spawnEnemy(Bestiary.SLAB,p.x[0]+300f,p.y[0])
            w.enemies.hp[j]=10000f;w.enemies.maxHp[j]=10000f
            // Check before the wing can reach and collide; every slot must be advancing.
            val start=FloatArray(cap){d.x[it]}
            repeat(22){w.step(idle)}
            for(i in 0 until cap)if(frame!=TankEvolution.MOTHERSHIP || i%4!=0)assertTrue("${frame.label} drone $i stayed in orbit",d.x[i]>start[i]+35f)
            assertEquals(0,w.bullets.count)
        }
    }

    @Test fun manualAimWithNoTargetInConeStillAttacksNearbyEnemy(){
        val w=World(seed=71L);w.spawning=false;w.practice=true;w.devSetFrame(TankEvolution.MOTHERSHIP)
        val p=w.players;val idle=Array(MAX_PLAYERS){PlayerInput()}
        repeat(480){w.step(idle)}
        val d=w.droneWing
        val j=w.spawnEnemy(Bestiary.SLAB,p.x[0]+300f,p.y[0])
        w.enemies.hp[j]=10000f;w.enemies.maxHp[j]=10000f
        val start=FloatArray(8){d.x[it]}
        idle[0].aimX=-1f;idle[0].fire=true
        repeat(22){w.step(idle)}
        for(i in 0 until 8)if(i%4!=0)assertTrue("drone $i ignored nearby enemy",d.x[i]>start[i]+35f)
    }
}
