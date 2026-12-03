package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class ThreatResponseTest {
    @Test fun stageAndApproachDetermineWhenAnImpossibleEnemySeesAThreat() {
        val w=World(seed=9)
        val ai=ImpossibleEvasion()
        val e=w.enemies
        val slot=e.add(16,Bestiary.DOT,900f,430f,80f)
        val bullet=w.bullets.add(34,750f,430f,450f,0f,100,1f,4f,0,0)
        fun checkAt(stage:Int):Float {
            w.adopt(0,stage,Phase.FIGHT,0,1,Difficulty.IMPOSSIBLE,-1,0f)
            ai.prepare(w)
            ai.steer(w,slot,0f,0f,10f)
            return e.dodgeY[slot]
        }
        assertEquals(0f,checkAt(1),0f)
        assertEquals(1f,kotlin.math.abs(checkAt(50)),.0001f)
        w.bullets.vx[bullet]=-450f
        assertEquals(0f,checkAt(50),0f)
        w.bullets.vx[bullet]=450f
        w.bullets.life[bullet]=1
        assertEquals(0f,checkAt(50),0f)
    }

    @Test fun attackingDroneLeadsAVisibleCrossingTargetInBothDirections() {
        fun steering(dy:Float):Float {
            val w=World(seed=9)
            w.spawning=false
            w.players.evolution[0]=TankEvolution.OVERSEER
            val idle=Array(MAX_PLAYERS){PlayerInput()}
            w.step(idle)
            val x=w.players.x[0]
            val y=w.players.y[0]
            val j=w.spawnEnemy(Bestiary.DOT,x+150f,y)
            w.enemies.prevY[j]=y-dy
            val d=w.droneWing
            d.x[0]=x; d.y[0]=y
            for(i in 1 until DroneWing.LIMIT) d.hp[i]=0
            d.step(w,idle)
            return d.y[0]-y
        }
        assertTrue(steering(2f)>0f)
        assertTrue(steering(-2f)<0f)
        assertEquals(0f,steering(0f),.001f)
    }
}
