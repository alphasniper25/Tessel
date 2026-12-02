package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class HeavyCannonAndSecretTest {
    @Test fun heavyShellsAreSlowLargeAndDoNotKnockEnemiesBack(){
        for(f in TankEvolution.entries.filter{it.heavyCannon}){
            val w=World(seed=7);w.spawning=false;w.players.evolution[0]=f
            assertTrue(w.players.bulletSpeed(0)<=Balance.BULLET_SPEED*.28f+.001f)
            assertTrue(w.players.bulletRadius(0)>Balance.BULLET_RADIUS)
            val j=w.spawnEnemy(Bestiary.SLAB,w.players.x[0]+200f,w.players.y[0])
            w.enemies.hp[j]=10000f;w.enemies.maxHp[j]=10000f
            w.damageEnemy(j,w.players.damage(0),1f,0f,0,projectile=true)
            assertTrue(w.enemies.hp[j]<10000f)
            assertEquals(0f,w.enemies.kx[j],.0001f);assertEquals(0f,w.enemies.ky[j],.0001f)
        }
        val w=World(seed=7);val j=w.spawnEnemy(Bestiary.SLAB,500f,500f)
        w.enemies.hp[j]=10000f
        w.damageEnemy(j,1f,1f,0f,0,projectile=true)
        assertTrue(w.enemies.kx[j]>0f)
    }
    @Test fun stage35SecretsFollowFinalEvolutionAndReceiveEliteHull(){
        assertEquals(setOf(TankEvolution.PRISM,TankEvolution.DREADNOUGHT,TankEvolution.TEMPEST,TankEvolution.MOTHERSHIP),TankEvolution.options(TankEvolution.BASIC,35).toSet())
        assertFalse(TankEvolution.options(TankEvolution.BASIC,34).any{it.secret})
        for(f in TankEvolution.entries.filter{it.secret}){
            val w=World(seed=1);val hp=w.players.maxHp[0];w.devSetFrame(f)
            assertEquals(hp+6,w.players.maxHp[0]);assertEquals(8,w.players.regenSeconds(0))
        }
        assertEquals(11f,TankEvolution.PRISM.damage,.001f)
        assertEquals(8,TankEvolution.DREADNOUGHT.droneSpec!!.cap)
    }
}
