package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class CenteredRamProjectileTest {
    @Test fun shellHitsUseTheVisibleWeaponAndDamageHullOnceWithOrWithoutShield() {
        for (frame in TankEvolution.entries.filter(RamGeometry::catchesIncoming)) {
            for (shield in listOf(0,120)) for (direction in 0 until 8) {
                val w = World(31L).apply { devSetFrame(frame); spawning = false }
                val p = w.players
                p.shieldCooldown[0] = shield
                if (frame == TankEvolution.FORTRESS && direction % 2 == 0)
                    assertTrue(w.commandDrones(0,1,frame.ordinal))
                val heading = (direction * PI / 4).toFloat()
                val dx = cos(heading)
                val dy = sin(heading)
                val outer = RamGeometry.outer(frame,p.ramRadius(0))
                val start = outer+8f
                val shots = w.hostile
                shots.add(91,p.x[0]+start*dx,p.y[0]+start*dy,-1600f*dx,-1600f*dy,30,1f,2.4f,0,-1)
                w.events.clear()
                val hp = p.hp[0]
                w.step(Array(MAX_PLAYERS) { PlayerInput() })
                assertTrue(frame.label,p.hp[0]<hp)
                assertEquals(1,p.taken[0])
                assertEquals(0,shots.count)
                assertEquals((shield-1).coerceAtLeast(0),p.shieldCooldown[0])
                val hit=(0 until w.events.count).single { w.events.kind[it]==Events.PLAYER_HIT }
                assertEquals(1,w.events.ref[hit])
                val contact=hypot(w.events.x[hit]-p.x[0],w.events.y[hit]-p.y[0])
                assertTrue(frame.label,contact>RamGeometry.inner(RamGeometry.weapon(frame)!!))
                assertTrue(frame.label,contact<=outer+2.41f)
            }
        }
    }

    @Test fun narrowSawToothContactUsesSweptPolygonAndHollowClearance() {
        val weapon=RamWeapon.SAW
        val outer=RamGeometry.outer(TankEvolution.FORTRESS,RamGeometry.baseRadius(TankEvolution.FORTRESS))
        val tooth=RamGeometry.vertexX(weapon,1,outer,8f)
        val toothY=RamGeometry.vertexY(weapon,1,outer,8f)
        val toward=RamGeometry.incoming(weapon,outer,8f,1f,0f,
            tooth*1.7f,toothY*1.7f,tooth*.7f,toothY*.7f,.5f)
        assertTrue(toward in .6f.. .72f)
        val away=RamGeometry.incoming(weapon,outer,8f,1f,0f,0f,0f,outer+6f,0f,.5f)
        assertEquals((RamGeometry.inner(weapon)-.5f)/(outer+6f),away,.0001f)
    }
}
