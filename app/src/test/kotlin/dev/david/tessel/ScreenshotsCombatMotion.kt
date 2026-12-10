package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.World
import dev.david.tessel.design.Palette
import dev.david.tessel.platform.game.Renderer
import dev.david.tessel.platform.game.Shards
import dev.david.tessel.platform.game.TankMotion
import dev.david.tessel.platform.game.Viewport
import dev.david.tessel.platform.input.StickView
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotsCombatMotion {
    private val output = File(System.getProperty("shots.dir") ?: "docs", "combat-motion")
    private val palette = Palette.Dark
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.ink; textSize = 17f }

    @Test fun allFramesKeepTheirLaunchGeometryWhenTheHullAndWeaponSeparate() {
        val gallery = Bitmap.createBitmap(1_200, 1_166, Bitmap.Config.ARGB_8888)
        val contact = Canvas(gallery).apply { drawColor(palette.ground) }
        val thumb = Bitmap.createBitmap(240, 144, Bitmap.Config.ARGB_8888)
        for (frame in TankEvolution.entries) {
            val world = rehearsal(frame)
            val renderer = Renderer(1f, palette)
            val inputs = Array(MAX_PLAYERS) { PlayerInput() }
            val camera = Viewport()
            val control = StickView()
            val shards = Shards()
            val canvas = Canvas(thumb)
            var actualLaunches = 0
            for (step in 0..39) {
                val input = inputs[0]
                input.moveX = if (step < 21) 1f else -1f
                input.aimX = if (step < 21) 0f else 1f
                input.aimY = if (step < 21) -1f else 0f
                input.fire = true
                world.step(inputs)
                val launches = observeLaunches(world, frame, renderer)
                actualLaunches += launches
                draw(canvas, camera, world, renderer, shards, control, 155f, aiming = true)
                assertTrue(frame.label, renderer.motionFor(0).hullHeading.isFinite())
                if (launches > 0) {
                    val pose = renderer.motionFor(0)
                    assertEquals(frame.label, world.players.aimX[0], pose.weaponX, .0001f)
                    assertEquals(frame.label, world.players.aimY[0], pose.weaponY, .0001f)
                }
                if (step == 18) {
                    val left = frame.ordinal % 5 * 240f
                    val top = frame.ordinal / 5 * 166f
                    contact.drawBitmap(thumb, left, top, null)
                    contact.drawText(frame.label, left + 10f, top + 161f, label)
                }
                world.events.clear()
            }
            if (frame.melee) assertEquals(frame.label, 0, actualLaunches)
            else assertTrue(frame.label, actualLaunches > 0)
        }
        save(gallery, File(output, "33-moving-and-aiming.png"))
        thumb.recycle()
        gallery.recycle()
    }

    @Test fun renderContinuousRehearsalForAnimatedReview() {
        val frame = TankEvolution.TWIN
        val world = rehearsal(frame)
        val renderer = Renderer(1f, palette)
        val inputs = Array(MAX_PLAYERS) { PlayerInput() }
        val camera = Viewport()
        val control = StickView()
        val shards = Shards()
        val bitmap = Bitmap.createBitmap(702, 312, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val frames = File(output, "frames")
        val locations = HashSet<Int>()
        var saved = 0
        var lastRestHeading = 0f
        for (step in 0..311) {
            val input = inputs[0]
            input.clear()
            val action = when (step) {
                in 0..39 -> {
                    input.aimX = cos(-step * .043f)
                    input.aimY = sin(-step * .043f)
                    "Stationary aim"
                }
                in 40..81 -> {
                    input.moveX = 1f
                    input.aimX = 1f
                    input.fire = true
                    "Forward movement and firing"
                }
                in 82..123 -> {
                    input.moveX = -1f
                    input.aimX = 1f
                    input.fire = true
                    "Reverse direction while still firing right"
                }
                in 124..165 -> {
                    input.moveY = 1f
                    input.aimX = -1f
                    input.fire = true
                    "Strafe down while firing left"
                }
                in 166..225 -> {
                    val turn = 1.571f + (step - 166) * .1047f
                    input.moveX = cos(turn)
                    input.moveY = sin(turn)
                    input.aimX = -input.moveY
                    input.aimY = input.moveX
                    input.fire = true
                    "Circular movement and sweeping fire"
                }
                in 226..277 -> {
                    input.aimY = -1f
                    input.fire = true
                    "Stop while firing"
                }
                else -> "At rest with no input"
            }
            world.step(inputs)
            observeLaunches(world, frame, renderer)
            draw(canvas, camera, world, renderer, shards, control, 336f,
                aiming = input.aimX * input.aimX + input.aimY * input.aimY > .001f)
            val pose = renderer.motionFor(0)
            if (step == 114) assertTrue(absTurn(pose.hullHeading, pose.weaponHeading) > 140f)
            if (step == 277) {
                assertFalse(pose.moving)
                lastRestHeading = pose.hullHeading
            }
            if (step % 4 == 0) {
                locations += pose.hullHeading.toInt()
                canvas.drawText(action, 16f, 27f, label)
                save(bitmap, File(frames, "frame-%03d.png".format(saved++)))
            }
            world.events.clear()
        }
        assertTrue(locations.size > 30)
        assertEquals(78, saved)
        val stop = renderer.motionFor(0).hullHeading
        assertTrue(absTurn(lastRestHeading, stop) < 1f)
        bitmap.recycle()
    }

    private fun rehearsal(frame: TankEvolution): World = World(810).apply {
        spawning = false
        devSetFrame(frame)
        val gear = ArsenalSlot.entries.map { slot ->
            val item = ArsenalArchetype.entries.first { it.slot == slot }
            val body = slot == ArsenalSlot.BODY
            val grade = if (body) ArsenalRarity.MYTHIC else ArsenalRarity.COMMON
            val id = if (body) frame.ordinal % 6 + 1L else 100L + slot.id
            ArsenalItem(id, item, grade, grade.rollRange.first, paletteId = ArsenalPalette.CYAN.id)
        }
        players.applySoloArsenal(ArsenalLoadout(gear), newRun = false)
    }

    private fun observeLaunches(world: World, frame: TankEvolution, renderer: Renderer): Int {
        renderer.bindArsenal(world)
        val events = world.events
        var launches = 0
        for (i in 0 until events.count) when (events.kind[i]) {
            Events.SHOT -> {
                launches++
                val ax = events.dx[i]
                val ay = events.dy[i]
                renderer.noteLaunch(0, world.tick, ax, ay)
                val players = world.players
                val mounts = TankWeaponGeometry.projectileMounts(frame, players.volley(0), players.bulletRadius(0))
                for ((index, mount) in mounts.withIndex()) {
                    if (events.ref[i] != 0 && events.ref[i] != index + 1) continue
                    val x = events.x[i] + mount.muzzleX(ax, ay) * Balance.PLAYER_RADIUS
                    val y = events.y[i] + mount.muzzleY(ax, ay) * Balance.PLAYER_RADIUS
                    val bullets = world.bullets
                    assertTrue(frame.label, (0 until bullets.count).any { shot ->
                        hypot(bullets.prevX[shot] - x, bullets.prevY[shot] - y) < .02f
                    })
                    renderer.muzzle(mount, world.tick, 0, -1)
                }
            }
            Events.DRONE_LAUNCH -> {
                launches++
                renderer.noteLaunch(0, world.tick, world.players.aimX[0], world.players.aimY[0])
            }
        }
        return launches
    }

    private fun draw(
        canvas: Canvas, camera: Viewport, world: World, renderer: Renderer,
        shards: Shards, control: StickView, span: Float, aiming: Boolean,
    ) {
        camera.preview(canvas.width, canvas.height, world.players.x[0], world.players.y[0], span)
        renderer.draw(canvas, world, 1f, camera, shards, control, control, 0, localAiming = aiming)
    }

    private fun absTurn(from: Float, to: Float) = kotlin.math.abs(TankMotion.shortestTurn(from, to))

    private fun save(bitmap: Bitmap, file: File) {
        file.parentFile?.mkdirs()
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
