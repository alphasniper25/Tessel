package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.PathParser
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalBodyGeometry
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.game.TankArt
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotsR4BodyGeometry {
    private val base = 0xff627d91.toInt()
    private val accent = mix(base, Color.WHITE, .25f)
    private val ground = 0xff18252d.toInt()
    private val art = ArsenalGearArt()
    private val labels = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14f }

    @Test fun approvedPathsAndNativeContactSheet() {
        val sheet = Bitmap.createBitmap(840, 678, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(ground) }
        val cell = 140
        val rowHeight = 112
        canvas.drawText("TESSEL equipment body geometry", 12f, 20f, labels)
        val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        for ((i, shape) in ArsenalBodyGeometry.entries.withIndex()) {
            val x = i % 6 * cell + cell / 2f
            val y = i / 6 * rowHeight + 80f
            art.drawBody(canvas, shape, x, y, 35f, base, accent, ground, 255)
            canvas.drawText(shape.title, x - cell / 2f + 8f, y + 48f, labels)
            val reference = approved[shape] ?: continue
            val expected = Bitmap.createBitmap(110, 110, Bitmap.Config.ARGB_8888)
            Canvas(expected).apply {
                translate(55f, 55f)
                drawPath(requireNotNull(PathParser.createPathFromPathData(reference)), mask)
            }
            val actual = Bitmap.createBitmap(110, 110, Bitmap.Config.ARGB_8888)
            art.drawBody(Canvas(actual), shape, 55f, 55f, 40f, base, accent, ground, 255)
            var pixelDelta = 0
            for (row in 0 until 110) for (column in 0 until 110) {
                val fromSvg = Color.alpha(expected.getPixel(column, row))
                val fromGame = Color.alpha(actual.getPixel(column, row))
                if (fromSvg < 32 && fromGame > 223 || fromGame < 32 && fromSvg > 223) pixelDelta++
            }
            assertTrue("${shape.title} differs from its approved silhouette by $pixelDelta pixels", pixelDelta == 0)
            expected.recycle()
            actual.recycle()
        }
        canvas.drawText("Legacy Garage chassis", 12f, 499f, labels)
        val tank = TankArt()
        for ((index, body) in listOf(26, 27, 28).withIndex()) {
            val x = 89f + index * 190
            tank.draw(canvas, x, 570f, 36f, 1f, 0f, CharacterDef.BALANCED, TankLook(body = body),
                base, accent, ground, hullHeading = 0f)
            canvas.drawText(listOf("Tracked Crawler", "Hover Chassis", "Wedge Chassis")[index], x - 65f, 628f, labels)
        }
        save(sheet, "native-hull-catalog")
    }

    @Test fun everyBodyRendersWithEveryTankAndNativeWeaponMount() {
        val selected = listOf(TankEvolution.BASIC, TankEvolution.TWIN, TankEvolution.PRISM,
            TankEvolution.MOTHERSHIP, TankEvolution.TEMPEST) + TankEvolution.entries.filter { it.melee }
        val sheet = Bitmap.createBitmap(160 + selected.size * 122, 2244, Bitmap.Config.ARGB_8888)
        val gallery = Canvas(sheet).apply { drawColor(ground) }
        val part = Bitmap.createBitmap(122, 102, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(part)
        val tank = TankArt()
        val drawTimes = LongArray(ArsenalBodyGeometry.entries.size * TankEvolution.entries.size)
        var sample = 0
        for ((i, frame) in selected.withIndex()) gallery.drawText(frame.label, 150f + i * 122, 19f, labels)
        val components = listOf(ArsenalArchetype.SURGE_ENGINE, ArsenalArchetype.BRACED_TRACKS,
            ArsenalArchetype.RAIL_BARREL, ArsenalArchetype.SPOKED_VENTS, ArsenalArchetype.FLEET_MODULE,
            ArsenalArchetype.SUPPORT_MODULE, ArsenalArchetype.COMMAND_MODULE)
        val mounted = components.mapIndexed { i, partDefinition ->
            ArsenalItem(700L + i, partDefinition, ArsenalRarity.MYTHIC, 8)
        }
        for ((row, shape) in ArsenalBodyGeometry.entries.withIndex()) {
            val body = ArsenalItem(801, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, 8, visualId = shape.id)
            val gear = ArsenalGearAppearance.of(ArsenalLoadout(listOf(body) + mounted))
            gallery.drawText(shape.title, 8f, 82f + row * 104f, labels)
            for (frame in TankEvolution.entries) {
                part.eraseColor(Color.TRANSPARENT)
                val pose = gear.previewBounds(frame).fit(part.width.toFloat(), part.height.toFloat())
                val before = System.nanoTime()
                tank.draw(canvas, pose.x, pose.y, pose.radius, .70710677f, -.70710677f, CharacterDef.BALANCED,
                    TankLook(), base, accent, ground, evolution = frame, hullHeading = 20f, gear = gear)
                drawTimes[sample++] = System.nanoTime() - before
                val context = "${shape.title} on ${frame.label}"
                assertTrue(context, Color.alpha(part.getPixel(pose.x.toInt(), pose.y.toInt())) != 0)
                for (x in 0 until part.width) {
                    assertTrue(context, Color.alpha(part.getPixel(x, 0)) == 0 && Color.alpha(part.getPixel(x, part.height - 1)) == 0)
                }
                for (y in 0 until part.height) {
                    assertTrue(context, Color.alpha(part.getPixel(0, y)) == 0 && Color.alpha(part.getPixel(part.width - 1, y)) == 0)
                }
                val column = selected.indexOf(frame)
                if (column >= 0) gallery.drawBitmap(part, 143f + column * 122, 30f + row * 104, null)
            }
        }
        part.recycle()
        val ordered = drawTimes.sorted()
        println("TESSEL body render sweep: $sample native draws, p50 ${ordered[ordered.size / 2]} ns, p95 ${ordered[ordered.size * 95 / 100]} ns")
        save(sheet, "mounted-hulls")
    }

    private fun save(bitmap: Bitmap, file: String) {
        val directory = File(System.getProperty("shots.dir") ?: "docs", "r4-body-geometry").apply { mkdirs() }
        File(directory, "$file.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }

    /** Source coordinates copied from the approved gallery before body normalization. */
    private val approved = mapOf(
        ArsenalBodyGeometry.DIAMOND_TRIANGLE to "M44,0 -8,33 -31,0 -8,-33Z",
        ArsenalBodyGeometry.BROAD_DELTA to "M43,0 -28,36 -28,-36Z",
        ArsenalBodyGeometry.CLIPPED_DELTA to "M39,-6 39,6 -23,34 -31,27 -31,-27 -23,-34Z",
        ArsenalBodyGeometry.KITE to "M36,0 5,30 -43,0 5,-30Z",
        ArsenalBodyGeometry.TAPERED_SHIELD to "M41,0 15,33 -29,27 -29,-27 15,-33Z",
        ArsenalBodyGeometry.TRAPEZOID to "M33,-20 33,20 -27,35 -27,-35Z",
        ArsenalBodyGeometry.BEVELED_SQUARE to "M32,-22 22,-32 -22,-32 -32,-22 -32,22 -22,32 22,32 32,22Z",
        ArsenalBodyGeometry.LONG_HEXAGON to "M43,0 17,29 -24,29 -36,0 -24,-29 17,-29Z",
        ArsenalBodyGeometry.CLIPPED_DIAMOND to "M40,9 9,38 -9,38 -40,9 -40,-9 -9,-38 9,-38 40,-9Z",
        ArsenalBodyGeometry.ROUNDED_DELTA to "M38 -5 Q45 0 38 5 L-23 34 Q-32 38 -32 28 V-28 Q-32 -38 -23 -34Z",
        ArsenalBodyGeometry.CAPSULE to "M17 -32 A32 32 0 0 1 17 32 H-17 A32 32 0 0 1 -17 -32Z",
        ArsenalBodyGeometry.DECAGON to "M40,0 32.36,23.51 12.36,38.04 -12.36,38.04 -32.36,23.51 -40,0 -32.36,-23.51 -12.36,-38.04 12.36,-38.04 32.36,-23.51Z",
    )
}
