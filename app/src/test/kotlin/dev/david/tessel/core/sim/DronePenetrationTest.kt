package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class DronePenetrationTest {
    @Test fun singlePhysicalContactHitsDistinctEnemiesAndCostsOneDurability(){
        for(rank in 0..1){
            val w=World(seed=80);w.spawning=false;w.practice=true
            val p=w.players;p.evolution[0]=TankEvolution.OVERSEER
            p.levels[0][Upgrades.PIERCE]=rank;p.levels[0][Upgrades.CALIBER]=8
            val idle=Array(MAX_PLAYERS){PlayerInput()}
            repeat(17){w.step(idle)}
            val d=w.droneWing
            assertEquals(1,d.count(0))
            val cx=p.x[0]+180f;val cy=p.y[0]
            d.x[0]=cx;d.y[0]=cy;d.prevX[0]=cx;d.prevY[0]=cy
            val a=w.spawnEnemy(Bestiary.SLAB,cx,cy-8f)
            val b=w.spawnEnemy(Bestiary.SLAB,cx,cy+8f)
            for(j in listOf(a,b)){w.enemies.hp[j]=10000f;w.enemies.maxHp[j]=10000f}
            val durability=d.hp[0]
            w.step(idle)
            assertEquals(rank+1,listOf(a,b).count{w.enemies.hp[it]<10000f})
            assertEquals(durability-1,d.hp[0])
            assertEquals(1,p.fired[0])
            assertEquals(0,w.bullets.count)
        }
    }
}
