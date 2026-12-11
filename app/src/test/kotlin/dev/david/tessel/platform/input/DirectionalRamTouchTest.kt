package dev.david.tessel.platform.input

import android.view.InputDevice
import android.view.MotionEvent
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.World
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DirectionalRamTouchTest {
    @Test fun eitherThumbLayoutCanRetreatWhileAttackingWithDepletedShield() {
        for (leftHanded in listOf(false, true)) {
            val controller = TwinStickController(1f).apply {
                this.leftHanded = leftHanded
                layout(900, 420, 0, 0, 0, 0)
            }
            val world = World(71L).apply {
                reset(seed = 71L)
                devSetFrame(TankEvolution.RAMMER)
                spawning = false
            }
            val p = world.players
            p.shieldCooldown[0] = 100
            val hullX = p.x[0]
            val target = world.spawnEnemy(Bestiary.SLAB,
                hullX + Balance.PLAYER_RADIUS + Bestiary.of(Bestiary.SLAB).radius + 8f, p.y[0])
            val hp = world.enemies.hp[target]
            val input = Array(MAX_PLAYERS) { PlayerInput() }
            val moveX = if (leftHanded) 720f else 180f
            val aimX = if (leftHanded) 180f else 720f
            send(controller, MotionEvent.ACTION_DOWN, 1000, moveX)
            send(controller, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                1010, moveX, aimX)
            send(controller, MotionEvent.ACTION_MOVE, 1020, moveX - 18f, aimX + 42f)
            controller.read(input[0], StickView(), StickView(), 1020)
            assertTrue(input[0].moveX < 0f)
            assertTrue(input[0].aimX > 0f && input[0].fire)
            world.step(input)
            assertTrue(p.x[0] < hullX)
            assertTrue(p.dealt[0] > 0f)
            assertTrue(world.enemies.count == 0 || world.enemies.hp[target] < hp)
            assertTrue(p.shieldCooldown[0] > 0)
            assertEquals(0, world.bullets.count)
        }
    }

    private fun send(controller: TwinStickController, action: Int, time: Long, vararg xs: Float) {
        val pointers = Array(xs.size) { i -> MotionEvent.PointerProperties().apply {
            id = i
            toolType = MotionEvent.TOOL_TYPE_FINGER
        } }
        val coordinates = Array(xs.size) { i -> MotionEvent.PointerCoords().apply {
            x = xs[i]
            y = 300f
            pressure = 1f
            size = 1f
        } }
        val event = MotionEvent.obtain(1000, time, action, xs.size, pointers, coordinates,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
        controller.onTouch(event)
        event.recycle()
    }
}
