package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.content.droneSpec
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.design.Palette
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.TankCombatPreview
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotsTankCombatPreview {
    private val size = 270
    private val mid = size / 2f
    private val radius = 30f
    private val gear = ArsenalGearAppearance.of(ArsenalLoadout(
        listOf(ArsenalSlot.AMMO, ArsenalSlot.MUZZLE_EFFECT, ArsenalSlot.IMPACT_EFFECT).map {
            ArsenalCatalog.generate(it.id + 1L, 340L + it.id, it, ArsenalRarity.MYTHIC)
        },
    ))

    @Test fun allFramesUseNativeWeaponsAndRepresentativeAnimationsChangeAcrossPhases() {
        for (frame in TankEvolution.entries) {
            val weapon = TankCombatPreview(frame)
            assertEquals(TankWeaponGeometry.projectileMounts(frame), weapon.projectileMounts)
            assertEquals(frame.droneSpec?.cap ?: 0, weapon.droneCount)
        }
        val rammer = TankCombatPreview(TankEvolution.RAMMER)
        assertEquals(0, rammer.projectileMounts.size)
        assertTrue(rammer.hullOffset(600L) > 0f)
        assertFalse(hasInk(render(rammer, 315L)))
        assertTrue(hasInk(render(rammer, 730L)))

        val examples = listOf(TankEvolution.TWIN, TankEvolution.RAMMER, TankEvolution.PRISM,
            TankEvolution.MOTHERSHIP, TankEvolution.TEMPEST)
        val sheet = Bitmap.createBitmap(size * 3, size * examples.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Palette.Dark.ground)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.Dark.ink; textSize = 17f }
        for ((row, frame) in examples.withIndex()) {
            val preview = TankCombatPreview(frame)
            val times = if (frame.drones) listOf(240L, 1040L, 2600L) else listOf(66L, 380L, 760L)
            val images = times.map { render(preview, it) }
            assertFalse("${frame.label} is static", images[0].sameAs(images[2]))
            for ((column, bitmap) in images.withIndex()) {
                canvas.drawBitmap(bitmap, (column * size).toFloat(), (row * size).toFloat(), null)
                canvas.drawText("${frame.label} · ${times[column]} ms", (column * size + 8).toFloat(),
                    (row * size + 24).toFloat(), label)
                bitmap.recycle()
            }
        }
        val output = File(System.getProperty("shots.dir") ?: "docs", "combat-previews").apply { mkdirs() }
        File(output, "native-weapon-phases.png").outputStream().use {
            check(sheet.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        sheet.recycle()
    }

    private fun render(preview: TankCombatPreview, sample: Long) =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            preview.draw(Canvas(bitmap), gear, mid, mid, radius, 1f, 0f, Palette.Dark.ink,
                Palette.Dark.ink, sample)
        }

    private fun hasInk(bitmap: Bitmap): Boolean {
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        bitmap.recycle()
        return pixels.any { it ushr 24 != 0 }
    }
}
