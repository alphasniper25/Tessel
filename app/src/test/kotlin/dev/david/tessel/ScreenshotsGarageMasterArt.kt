package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.HullVisual
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.World
import dev.david.tessel.design.Palette
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.game.ArsenalGearMounts
import dev.david.tessel.platform.game.Renderer
import dev.david.tessel.platform.game.Shards
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.game.Viewport
import dev.david.tessel.platform.input.StickView
import java.io.File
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
class ScreenshotsGarageMasterArt {
    private val palette = Palette.Dark
    private val art = TankArt()
    private val effects = ArsenalGearArt()
    private val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.ink; textSize = 14f }

    @Test fun allBodyVariantsAndAllThirtyThreeFramesWithActiveEffects() {
        val bodies = Bitmap.createBitmap(900, 356, Bitmap.Config.ARGB_8888)
        val bodyCanvas = Canvas(bodies)
        bodyCanvas.drawColor(palette.ground)
        for ((index, grade) in ArsenalRarity.entries.withIndex()) {
            val slots = ArsenalSlot.available(grade).toSet()
            val loadout = loadout(slots, bodyId = index + 1L, grade = grade)
            bodyCanvas.save()
            bodyCanvas.translate(index % 3 * 300f, index / 3 * 178f)
            drawPortrait(bodyCanvas, TankEvolution.BASIC, loadout, 300f, 151f)
            bodyCanvas.drawText("${grade.title} · ${slots.size} slots", 12f, 168f, title)
            bodyCanvas.restore()
        }
        save(bodies, "six-body-variants")

        val gallery = Bitmap.createBitmap(1125, 930, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(gallery)
        canvas.drawColor(palette.ground)
        val full = loadout(ArsenalSlot.entries.toSet())
        assertEquals(13, full.items.size)
        for ((index, frame) in TankEvolution.entries.withIndex()) {
            canvas.save()
            canvas.translate(index % 5 * 225f, index / 5 * 132f)
            drawPortrait(canvas, frame, full, 225f, 108f)
            canvas.drawText(frame.label, 12f, 125f, title)
            canvas.restore()
        }
        save(gallery, "all-33-frames-with-effects")
    }

    @Test fun directEffectsUseTheLiveRendererAndStaySolo() {
        val artSlots = listOf(ArsenalSlot.AMMO, ArsenalSlot.MUZZLE_EFFECT, ArsenalSlot.IMPACT_EFFECT,
            ArsenalSlot.TRACK_EFFECT, ArsenalSlot.EXHAUST_EFFECT)
        val baseline = renderCombat(loadout(setOf(ArsenalSlot.BODY)), seats = 1)
        for (slot in artSlots) {
            val fitted = renderCombat(loadout(setOf(ArsenalSlot.BODY, slot)), seats = 1)
            assertFalse("${slot.title} should be visible in actual combat rendering", baseline.sameAs(fitted))
            save(fitted, "combat-${slot.name.lowercase().replace('_', '-')}")
        }
        save(baseline, "combat-body-only")
        val cooperative = renderCombat(ArsenalLoadout.EMPTY, seats = 2)
        val accidentalLoadout = renderCombat(loadout(ArsenalSlot.entries.toSet()), seats = 2)
        assertTrue("The renderer ignores equipment in a cooperative world", cooperative.sameAs(accidentalLoadout))
        cooperative.recycle()
        accidentalLoadout.recycle()
    }

    private fun drawPortrait(canvas: Canvas, frame: TankEvolution, loadout: ArsenalLoadout, width: Float, height: Float) {
        val gear = ArsenalGearAppearance.of(loadout)
        val pose = gear.previewBounds(frame).fit(width, height)
        val aim = ArsenalGearMounts.PREVIEW_AIM
        val mounts = ArsenalGearMounts.hull(frame, HullVisual.CIRCLE, gear.body?.shape)
        effects.previewWake(canvas, gear, pose.x, pose.y, pose.radius, -45f, mounts)
        art.draw(canvas, pose.x, pose.y, pose.radius, aim, -aim, CharacterDef.BALANCED, TankLook(),
            mix(palette.ink, palette.ground, .16f), palette.ink, palette.ground, evolution = frame,
            hullHeading = -45f, gear = gear)
        effects.previewShot(canvas, gear, frame, pose.x, pose.y, pose.radius, aim, -aim)
    }

    private fun renderCombat(equipment: ArsenalLoadout, seats: Int): Bitmap {
        val world = World(4).apply {
            reset(players = seats, seed = 4)
            spawning = false
        }
        val bitmap = Bitmap.createBitmap(640, 280, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val renderer = Renderer(1f, palette)
        val camera = Viewport().apply { preview(bitmap.width, bitmap.height, world.players.x[0] + 30f, world.players.y[0], 218f) }
        val stick = StickView()
        val shards = Shards()
        val movement = Array(MAX_PLAYERS) { PlayerInput() }.apply { this[0].moveX = 1f }
        // Establish several real movement stamps, then render the same simulated shot in every variant.
        // Binding after movement also keeps any deliberately injected co-op fixture from affecting the sim.
        world.players.applySoloArsenal(equipment, newRun = false)
        renderer.draw(canvas, world, 1f, camera, shards, stick, stick, 0)
        for (tick in 0..20) {
            world.players.applySoloArsenal(ArsenalLoadout.EMPTY, newRun = false)
            world.step(movement)
            world.players.applySoloArsenal(equipment, newRun = false)
            renderer.draw(canvas, world, 1f, camera, shards, stick, stick, 0)
        }
        val x = world.players.x[0]
        val y = world.players.y[0]
        camera.preview(bitmap.width, bitmap.height, x + 24f, y, 218f)
        world.players.aimX[0] = 1f
        world.players.aimY[0] = 0f
        renderer.bindArsenal(world)
        val mount = TankWeaponGeometry.projectileMounts(TankEvolution.BASIC).first()
        renderer.muzzle(mount, world.tick, 0, -1)
        renderer.cosmeticEvent(FinishSlot.HIT, x + 61f, y, world.tick, 0, -1)
        val radius = TankWeaponGeometry.baseRadius(TankEvolution.BASIC)
        val shot = world.bullets.add(1, x + 37f, y, 100f, 0f, 35, 2f, radius, 0, 0)
        renderer.draw(canvas, world, 1f, camera, shards, stick, stick, 0)
        assertEquals(radius, world.bullets.radius[shot], 0f)
        assertEquals(x + 37f, world.bullets.x[shot], 0f)
        assertEquals(y, world.bullets.y[shot], 0f)
        return bitmap
    }

    private fun loadout(slots: Set<ArsenalSlot>, bodyId: Long = 1, grade: ArsenalRarity = ArsenalRarity.MYTHIC): ArsenalLoadout =
        ArsenalLoadout(slots.map { slot ->
            val archetype = ArsenalArchetype.entries.first { it.slot == slot }
            if (slot == ArsenalSlot.BODY) {
                ArsenalItem(bodyId, archetype, grade, grade.rollRange.first)
            } else {
                ArsenalItem(20L + archetype.id, archetype, ArsenalRarity.COMMON, 3)
            }
        })

    private fun save(bitmap: Bitmap, filename: String) {
        val output = File(System.getProperty("shots.dir") ?: "docs", "garage-master-gear").apply { mkdirs() }
        File(output, "$filename.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }
}
