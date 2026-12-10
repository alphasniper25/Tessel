package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import dev.david.tessel.core.content.HullVisual
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.design.Palette
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.game.ArsenalGearMounts
import dev.david.tessel.platform.game.ArsenalPreviewCycle
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotsGaragePreviewMotion {
    private val art = ArsenalGearArt()
    private val width = 300
    private val height = 152
    private val x = 138f
    private val y = 76f
    private val radius = 32f

    @Test fun muzzleProjectileAndImpactAppearAtDistinctPhasesAndPositions() {
        val basic = TankEvolution.BASIC
        val muzzle = gear(ArsenalSlot.MUZZLE_EFFECT)
        val ammo = gear(ArsenalSlot.AMMO)
        val impact = gear(ArsenalSlot.IMPACT_EFFECT)
        val nativeTip = x + radius * TankWeaponGeometry.projectileMounts(basic).first().tipX
        val muzzleBitmap = shot(basic, muzzle, .026f)
        val flash = checkNotNull(inkBounds(muzzleBitmap))
        assertTrue(flash.left >= nativeTip - 2f)
        assertTrue(flash.left < nativeTip + radius * .55f)
        assertEmpty(shot(basic, muzzle, .4f))

        assertEmpty(shot(basic, ammo, .02f))
        val early = shot(basic, ammo, .16f)
        val late = shot(basic, ammo, .40f)
        val earlyInk = checkNotNull(inkBounds(early))
        val lateInk = checkNotNull(inkBounds(late))
        assertTrue(earlyInk.centerX() > nativeTip + radius * .15f)
        assertTrue(lateInk.centerX() > earlyInk.centerX() + radius * .4f)
        assertEquals(earlyInk.height(), lateInk.height())
        assertEmpty(shot(basic, ammo, .59f))

        assertEmpty(shot(basic, impact, .34f))
        val impactBitmap = shot(basic, impact, .59f)
        val hit = checkNotNull(inkBounds(impactBitmap))
        assertTrue(hit.centerX() > lateInk.centerX() + radius * .20f)
        assertTrue(abs(hit.centerX() - nativeTip - radius * ArsenalPreviewCycle.IMPACT_REACH) < 3f)
        assertEmpty(shot(basic, impact, .92f))

        for (frame in listOf(TankEvolution.RAMMER, TankEvolution.MOTHERSHIP)) {
            assertFalse(muzzle.hasPreviewMotion(frame))
            assertFalse(ammo.hasPreviewMotion(frame))
            assertEmpty(shot(frame, muzzle, .026f))
            assertEmpty(shot(frame, ammo, .29f))
            val contact = shot(frame, impact, .57f)
            assertTrue(checkNotNull(inkBounds(contact)).centerX() > x + radius * 2f)
            contact.recycle()
        }
        saveSamples("weapon-phases", listOf("Muzzle" to muzzleBitmap, "Early projectile" to early,
            "Late projectile" to late, "Impact" to impactBitmap))
    }

    @Test fun trackAnimationUsesTheHullPairsAndExhaustUsesTheCenterline() {
        val frame = TankEvolution.BASIC
        val hull = ArsenalGearMounts.hull(frame, HullVisual.CIRCLE)
        val tracks = gear(ArsenalSlot.TRACK_EFFECT)
        val exhaust = gear(ArsenalSlot.EXHAUST_EFFECT)
        val trackEarly = wake(tracks, .03f, hull)
        val trackLate = wake(tracks, .22f, hull)
        val exhaustEarly = wake(exhaust, .03f, hull)
        val exhaustLate = wake(exhaust, .22f, hull)
        assertFalse(trackEarly.sameAs(trackLate))
        assertFalse(exhaustEarly.sameAs(exhaustLate))
        assertEquals(ArsenalPreviewCycle.phase(142L), ArsenalPreviewCycle.phase(1_442L), .00001f)
        for (bitmap in listOf(trackEarly, trackLate)) {
            val bounds = checkNotNull(inkBounds(bitmap))
            val spacing = radius * hull.trackY
            assertTrue(bounds.top <= y - spacing && bounds.bottom >= y + spacing)
            assertTrue((0 until width).all { bitmap.getPixel(it, y.toInt()) ushr 24 == 0 })
            assertTrue(bounds.right < x)
        }
        for (bitmap in listOf(exhaustEarly, exhaustLate)) {
            val bounds = checkNotNull(inkBounds(bitmap))
            assertTrue(abs(bounds.centerY() - y) < 2f && bounds.height() < radius * .27f)
            assertTrue(bounds.right < x)
        }
        saveSamples("wake-phases", listOf("Track phase A" to trackEarly, "Track phase B" to trackLate,
            "Exhaust phase A" to exhaustEarly, "Exhaust phase B" to exhaustLate))
    }

    private fun gear(slot: ArsenalSlot): ArsenalGearAppearance {
        val archetype = ArsenalArchetype.entries.first { it.slot == slot }
        val body = ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, ArsenalRarity.MYTHIC.rollRange.first)
        val sample = ArsenalItem(10L + slot.id, archetype, ArsenalRarity.COMMON, 3)
        return ArsenalGearAppearance.of(ArsenalLoadout(listOf(body, sample)))
    }

    private fun shot(frame: TankEvolution, gear: ArsenalGearAppearance, phase: Float): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            art.previewShot(Canvas(it), gear, frame, x, y, radius, 1f, 0f, phase)
        }

    private fun wake(gear: ArsenalGearAppearance, phase: Float, hull: ArsenalGearMounts.Hull): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            art.previewWake(Canvas(it), gear, x, y, radius, 0f, hull, phase)
        }

    private fun assertEmpty(bitmap: Bitmap) {
        assertNull(inkBounds(bitmap))
        bitmap.recycle()
    }

    private fun inkBounds(bitmap: Bitmap): Rect? {
        var left = width
        var top = height
        var right = 0
        var bottom = 0
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        for (row in 0 until height) for (column in 0 until width) {
            if (pixels[row * width + column] ushr 24 >= 20) {
                left = minOf(left, column)
                top = minOf(top, row)
                right = maxOf(right, column + 1)
                bottom = maxOf(bottom, row + 1)
            }
        }
        return if (right > left) Rect(left, top, right, bottom) else null
    }

    private fun saveSamples(name: String, images: List<Pair<String, Bitmap>>) {
        val sheet = Bitmap.createBitmap(2 * width, 2 * height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Palette.Dark.ground)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.Dark.ink; textSize = 14f }
        for ((index, sample) in images.withIndex()) {
            val left = index % 2 * width.toFloat()
            val top = index / 2 * height.toFloat()
            canvas.drawBitmap(sample.second, left, top, null)
            canvas.drawText(sample.first, left + 10f, top + 23f, paint)
            sample.second.recycle()
        }
        val output = File(System.getProperty("shots.dir") ?: "docs", "garage-preview-motion").apply { mkdirs() }
        File(output, "$name.png").outputStream().use { check(sheet.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        sheet.recycle()
    }
}
