package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.Echo
import dev.david.tessel.core.net.MAX_MESSAGE
import dev.david.tessel.core.net.Protocol
import dev.david.tessel.core.net.Snapshot
import dev.david.tessel.core.net.Wire
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class RotatingRamTest {
    @Test fun outlineIsSharedByTheSevenStableClassRoles() {
        val expected = mapOf(TankEvolution.RAMMER to RamWeapon.WEDGE, TankEvolution.SMASHER to RamWeapon.TRIPLE,
            TankEvolution.FORTRESS to RamWeapon.SAW, TankEvolution.SPIKE to RamWeapon.SPIKES,
            TankEvolution.BLITZ to RamWeapon.TRIPLE, TankEvolution.LANDMINE to RamWeapon.PLATE,
            TankEvolution.GUARDIAN to RamWeapon.DOUBLE)
        for ((frame, shape) in expected) {
            assertEquals(frame.label, shape, RamGeometry.weapon(frame))
            val size = RamGeometry.baseRadius(frame)
            val outer = RamGeometry.outer(frame,size)
            assertFalse(RamGeometry.hits(shape,outer,size,1f,0f,0f,0f,1f))
            if (shape.centered) {
                assertTrue(RamGeometry.inner(shape) > Balance.PLAYER_RADIUS*1.41f)
                for (i in 0 until 8) {
                    val heading = (i*PI/4).toFloat()
                    val contact = RamGeometry.inner(shape)+1f
                    assertTrue(frame.label,RamGeometry.hits(shape,outer,size,1f,0f,cos(heading)*contact,sin(heading)*contact,1f))
                }
            } else {
                for (i in 0 until shape.heads) {
                    val ax = RamGeometry.axisX(1f,0f,i)
                    val ay = RamGeometry.axisY(1f,0f,i)
                    assertEquals(1f,hypot(ax,ay),.0001f)
                    assertTrue(RamGeometry.hits(shape,outer,size,1f,0f,ax*outer,ay*outer,1f))
                }
                assertFalse(RamGeometry.hits(shape,outer,size,1f,0f,-outer,0f,1f))
            }
        }
    }

    @Test fun manualAutoAndPauseRetainIndependentMovementAndReplicateBothSeats() {
        val w = World(31L).apply { reset(2,31L); spawning = false; remote[1] = true }
        val p = w.players
        p.evolution[0] = TankEvolution.SMASHER
        p.evolution[1] = TankEvolution.BLITZ
        val input = Array(MAX_PLAYERS) { PlayerInput() }
        val beforeX = p.x[1]
        input[1].moveX = .5f
        input[1].aimY = -1f
        input[1].fire = true
        w.step(input)
        assertTrue(p.x[1] > beforeX)
        assertEquals(-1f,p.aimY[1],0f)
        input[1].clear()
        w.step(input)
        assertEquals(-1f,p.aimY[1],0f)
        assertFalse(w.commandDrones(1,1,TankEvolution.SMASHER.ordinal))
        assertTrue(w.commandDrones(1,1,TankEvolution.BLITZ.ordinal))
        repeat(13) { w.step(input) }
        val turn = p.aimX[1]
        assertTrue(turn > 0f)
        assertEquals(1f,p.aimX[0],.001f)
        assertEquals(0,p.ramCommand(0))
        assertEquals(1,p.ramCommand(1))

        val packet = Wire.buffer(MAX_MESSAGE * 2)
        val events = Events()
        Protocol.writeSnapshot(packet,w,false,false,0,events,events,events,1,Echo())
        val snapshot = Snapshot()
        Protocol.readSnapshot(Wire.open(Wire.finish(packet)),snapshot)
        assertEquals(0,snapshot.droneCommand[0])
        assertEquals(1,snapshot.droneCommand[1])
        assertEquals(turn,snapshot.aimX[1],.012f)

        w.adopt(w.tick,w.stage,Phase.SHOP,w.stageTicks,w.playerCount,w.difficulty,-1,0f)
        repeat(4) { w.step(input) }
        assertEquals(turn,p.aimX[1],0f)
        assertFalse(w.commandDrones(1,0,TankEvolution.BLITZ.ordinal))
        w.nextStage()
        assertTrue(w.commandDrones(1,0,TankEvolution.BLITZ.ordinal))
        w.step(input)
        assertEquals(turn,p.aimX[1],0f)
        input[1].aimY = 1f
        w.step(input)
        assertEquals(1f,p.aimY[1],0f)
    }

    @Test fun sawStallsAgainstHeavyContactStillTakesDamageAndRecoversAfterDisengagement() {
        val w = World(91L).apply { devSetFrame(TankEvolution.FORTRESS); spawning = false }
        val p = w.players
        val input = Array(MAX_PLAYERS) { PlayerInput() }
        repeat(GameBalance.Tanks.Ram.sawSpinUpTicks + 2) { w.step(input) }
        assertEquals(1f,p.sawSpeed[0],.001f)
        p.hp[0] = 100
        p.maxHp[0] = 100
        p.shieldCooldown[0] = 180
        val enemies = intArrayOf(w.spawnEnemy(Bestiary.SLAB,p.x[0]-20f,p.y[0]),
            w.spawnEnemy(Bestiary.SLAB,p.x[0]+20f,p.y[0]))
        for (enemy in enemies) {
            w.enemies.hp[enemy] = 10000f
            w.enemies.maxHp[enemy] = 10000f
        }
        repeat(GameBalance.Tanks.Ram.sawStallTicks + 4) {
            for ((index,enemy) in enemies.withIndex()) {
                w.enemies.x[enemy] = p.x[0]+if(index==0)-20f else 20f
                w.enemies.y[enemy] = p.y[0]
                w.enemies.kx[enemy] = 0f
                w.enemies.ky[enemy] = 0f
            }
            w.step(input)
        }
        assertEquals(0f,p.sawSpeed[0],.001f)
        assertTrue(p.dealt[0] > 0f)
        assertTrue(p.taken[0] > 0)
        assertTrue(p.shieldCooldown[0] > 0)
        assertTrue(w.commandDrones(0,1,TankEvolution.FORTRESS.ordinal))
        val damage = p.dealt[0]
        val axis = p.aimX[0]
        repeat(30) { w.step(input) }
        assertEquals(damage,p.dealt[0],0f)
        assertEquals(axis,p.aimX[0],0f)
        w.enemies.clear()
        assertTrue(w.commandDrones(0,0,TankEvolution.FORTRESS.ordinal))
        repeat(GameBalance.Tanks.Ram.sawSpinUpTicks + 2) { w.step(input) }
        assertEquals(1f,p.sawSpeed[0],.001f)
    }

    @Test fun anOverlappingCrowdIsLimitedToOneAssemblyBudget() {
        val w = World(111L).apply { devSetFrame(TankEvolution.SPIKE); spawning = false }
        val p = w.players
        repeat(8) { i ->
            val angle = (i*PI/4).toFloat()
            val index = w.spawnEnemy(Bestiary.SLAB,p.x[0]+30f*cos(angle),p.y[0]+30f*sin(angle))
            w.enemies.hp[index] = 5000f
            w.enemies.maxHp[index] = 5000f
        }
        w.step(Array(MAX_PLAYERS) { PlayerInput() })
        val hits = (0 until w.enemies.count).count { w.enemies.ramHitAt[0][it] > w.tick }
        val limit = RamGeometry.profile(TankEvolution.SPIKE)!!.targets
        assertEquals(limit,hits)
        assertEquals(limit*p.ramStrikeDamage(0),p.dealt[0],.01f)
    }
}
