package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.EvolutionPreviewGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.World
import dev.david.tessel.design.Palette
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearMounts
import dev.david.tessel.platform.game.Renderer
import dev.david.tessel.platform.game.Shards
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.game.Viewport
import dev.david.tessel.platform.input.StickView
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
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
class ScreenshotsR4ArsenalGear {
    private val art = TankArt()
    private val background = Palette.Dark.ground
    private val body = mix(Palette.Dark.ink, background, .16f)
    private val facet = Palette.Dark.ink
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14f }
    private val full = loadout(ArsenalSlot.base.toSet())
    private val none = ArsenalGearAppearance.EMPTY

    @Test fun beforeAfterAndAllThirtyThreeFrames() {
        val featured = listOf(TankEvolution.BASIC, TankEvolution.TWIN, TankEvolution.MACHINE,
            TankEvolution.RAMMER, TankEvolution.SNIPER, TankEvolution.PRISM, TankEvolution.MOTHERSHIP,
            TankEvolution.TEMPEST, TankEvolution.OVERSEER)
        val loadouts = listOf(none, ArsenalGearAppearance.of(loadout(setOf(ArsenalSlot.ENGINE, ArsenalSlot.BARREL))),
            ArsenalGearAppearance.of(full))
        val comparison = Bitmap.createBitmap(1140, 916, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(comparison)
        canvas.drawColor(background)
        for ((column, title) in listOf("Bare tank", "Engine and barrel", "All six slots").withIndex()) {
            canvas.drawText(title, 157f + 322f * column, 23f, text)
        }
        for ((row, frame) in featured.withIndex()) {
            canvas.drawText(frame.label, 14f, 90f + row * 96f, text)
            for ((column, gear) in loadouts.withIndex()) {
                canvas.save()
                canvas.translate(150f + column * 322f, 35f + row * 96f)
                portrait(canvas, frame, gear, 300f, 90f)
                canvas.restore()
            }
        }
        save(comparison, "featured-bare-partial-full")

        val all = Bitmap.createBitmap(1080, 880, Bitmap.Config.ARGB_8888)
        val grid = Canvas(all)
        grid.drawColor(background)
        for ((index, frame) in TankEvolution.entries.withIndex()) {
            grid.save()
            grid.translate(216f * (index % 5), 125f * (index / 5))
            portrait(grid, frame, loadouts.last(), 216f, 102f)
            grid.drawText(frame.label, 12f, 117f, text)
            grid.restore()
        }
        save(all, "all-33-frames")
    }

    @Test fun ramUsesBarrelTintWithoutAddingGunOrAmmunitionEffects() {
        fun render(frame: TankEvolution, gear: ArsenalGearAppearance) =
            Bitmap.createBitmap(170, 130, Bitmap.Config.ARGB_8888).also {
                portrait(Canvas(it), frame, gear, 170f, 130f)
            }
        val barrel = ArsenalGearAppearance.of(loadout(setOf(ArsenalSlot.BARREL)))
        val ammo = ArsenalGearAppearance.of(loadout(setOf(ArsenalSlot.AMMO)))
        val both = ArsenalGearAppearance.of(loadout(setOf(ArsenalSlot.BARREL, ArsenalSlot.AMMO)))
        for (frame in TankEvolution.entries) {
            val bare = render(frame, none)
            val withBarrel = render(frame, barrel)
            val withAmmo = render(frame, ammo)
            val withBoth = render(frame, both)
            assertEquals(frame.label, frame.drones, bare.sameAs(withBoth))
            if (frame.melee) {
                assertEquals(frame.label, true, bare.sameAs(withAmmo))
                assertEquals(frame.label, true, withBarrel.sameAs(withBoth))
            }
            for (bitmap in listOf(bare, withBarrel, withAmmo, withBoth)) bitmap.recycle()
        }
    }

    @Test fun nativeTrackLayerAndTwinMuzzlesFollowTheirOwnHeading() {
        val deck = TankEvolution.TWIN
        val tracks = ArsenalGearAppearance.of(loadout(setOf(ArsenalSlot.TRACKS)))
        val barrel = ArsenalGearAppearance.of(loadout(setOf(ArsenalSlot.BARREL)))
        val barrelColor = checkNotNull(barrel.swatch(ArsenalSlot.BARREL)).color
        val headings = (0..7).map { 45f * it } + listOf(11f, -23.5f, 294.2f)
        val pivot = 128.5f
        for (heading in headings) {
            val hullAngle = Math.toRadians(heading.toDouble()).toFloat()
            val weaponAngle = hullAngle + .41f
            val aimX = cos(weaponAngle)
            val aimY = sin(weaponAngle)
            val hullX = cos(hullAngle)
            val hullY = sin(hullAngle)
            for (radius in listOf(42f, 63f)) {
                fun render(gear: ArsenalGearAppearance): Bitmap =
                    Bitmap.createBitmap(257, 257, Bitmap.Config.ARGB_8888).also { bitmap ->
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(background)
                        art.draw(canvas, pivot, pivot, radius, aimX, aimY, CharacterDef.BALANCED,
                            TankLook(), body, facet, background, evolution = deck, hullHeading = heading, gear = gear)
                    }

                val bare = render(none)
                val treaded = render(tracks)
                val armed = render(barrel)
                fun sample(bitmap: Bitmap, localX: Float, localY: Float): Int =
                    bitmap.getPixel((pivot + radius * (hullX * localX - hullY * localY)).toInt(),
                        (pivot + radius * (hullY * localX + hullX * localY)).toInt())
                for (side in -1..1 step 2) {
                    // Inside the hull, the same tread is occluded. Farther forward
                    // its outboard edge is exposed on both sides of the hull.
                    assertEquals(sample(bare, 0f, side * .89f), sample(treaded, 0f, side * .89f))
                    val tail = listOf(.56f, -.56f).map { sample(bare, it, side * .94f) to sample(treaded, it, side * .94f) }
                    assertTrue("track at $heading/$radius", tail.any { (before, after) -> before == background && after != before })
                }
                for (mount in TankWeaponGeometry.projectileMounts(deck)) {
                    val x = pivot + radius * (mount.muzzleX(aimX, aimY) -
                        mount.directionX(aimX, aimY) * ArsenalGearMounts.BARREL_BACK)
                    val y = pivot + radius * (mount.muzzleY(aimX, aimY) -
                        mount.directionY(aimX, aimY) * ArsenalGearMounts.BARREL_BACK)
                    val hit = (-1..1).any { dy ->
                        (-1..1).any { dx -> armed.getPixel(x.roundToInt() + dx, y.roundToInt() + dy) == barrelColor }
                    }
                    assertTrue("muzzle at $heading/$radius", hit)
                }
                bare.recycle()
                treaded.recycle()
                armed.recycle()
            }
        }
    }

    @Test fun liveRendererRebindsFrozenIdsAcrossEvolutionAndRestore() {
        val world = World(4).apply { spawning = false }
        val renderer = Renderer(1f, Palette.Dark)
        val bare = renderCombat(renderer, world)
        world.players.applySoloArsenal(full, newRun = false)
        val equipped = renderCombat(renderer, world)
        assertFalse(bare.sameAs(equipped))
        save(bare, "live-basic-bare")
        save(equipped, "live-basic-equipped")

        world.devSetFrame(TankEvolution.TWIN)
        assertEquals(full.items.map { it.id }, world.players.soloArsenal.items.map { it.id })
        val evolved = renderCombat(renderer, world)
        save(evolved, "live-twin-equipped")

        val checkpoint = checkNotNull(Checkpoint.read(world.capture().write()))
        val restored = World(5).apply { restore(checkpoint, 4, allowArsenal = true) { true } }
        assertEquals(TankEvolution.TWIN, restored.players.evolution[0])
        assertEquals(full.items.map { it.id }, restored.players.soloArsenal.items.map { it.id })
        val withoutArsenal = World(5).apply { restore(checkpoint, 4) { true } }
        assertTrue(withoutArsenal.players.soloArsenal.items.isEmpty())
        val without = renderCombat(renderer, withoutArsenal)
        val with = renderCombat(renderer, restored)
        assertFalse(with.sameAs(without))
        without.recycle()
        save(with, "live-twin-restored")
    }

    private fun loadout(slots: Set<ArsenalSlot>): ArsenalLoadout =
        ArsenalLoadout(ArsenalArchetype.entries.filter { it.slot in slots }.groupBy { it.slot }.values.map {
            val archetype = it.last()
            ArsenalItem(archetype.id.toLong(), archetype, ArsenalRarity.COMMON, 3)
        })

    private fun portrait(canvas: Canvas, frame: TankEvolution, gear: ArsenalGearAppearance, width: Float, height: Float) {
        val aim = ArsenalGearMounts.PREVIEW_AIM
        val bounds = EvolutionPreviewGeometry.bounds(frame,
            aimX = aim, aimY = -aim, minimumHullExtent = ArsenalGearMounts.MAX_HULL_EXTENT)
        val pose = bounds.fit(width, height)
        art.draw(canvas, pose.x, pose.y, pose.radius, aim, -aim, CharacterDef.BALANCED,
            TankLook(), body, facet, background, evolution = frame, hullHeading = -45f, gear = gear)
    }

    private fun renderCombat(renderer: Renderer, world: World): Bitmap {
        val bitmap = Bitmap.createBitmap(800, 360, Bitmap.Config.ARGB_8888)
        val camera = Viewport().apply { preview(bitmap.width, bitmap.height, world.players.x[0], world.players.y[0], 350f) }
        val stick = StickView()
        val aim = ArsenalGearMounts.PREVIEW_AIM
        world.players.aimX[0] = aim
        world.players.aimY[0] = -aim
        renderer.draw(Canvas(bitmap), world, 1f, camera, Shards(), stick, stick, 0, true)
        return bitmap
    }

    private fun save(bitmap: Bitmap, filename: String) {
        val output = File(System.getProperty("shots.dir") ?: "docs", "r4-gear").apply { mkdirs() }
        File(output, "$filename.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }
}
