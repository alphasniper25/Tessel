package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalCondition
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.platform.game.ArsenalForgeMotion
import dev.david.tessel.platform.game.ArsenalGearArt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotsR4ForgeWear {
    @Test fun existingGearSharesNativeFractureAndRepair() {
        val size = 96
        val rows = ArsenalArchetype.entries.size
        val contact = Bitmap.createBitmap(size * 6 + 140, size * rows + 32, Bitmap.Config.ARGB_8888)
        val gallery = Canvas(contact).apply { drawColor(0xFF151B22.toInt()) }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12f }
        listOf("Healthy", "Cracked", "Forge hit", "Breaking", "Broken", "Repairing").forEachIndexed { index, text ->
            gallery.drawText(text, 148f + size * index, 22f, label)
        }
        val art = ArsenalGearArt()
        fun render(item: ArsenalItem, motion: ArsenalForgeMotion? = null,
                   previous: ArsenalCondition = item.condition, phase: Float = 1f): Bitmap =
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
                art.drawIcon(Canvas(bitmap), item, size / 2f, size / 2f, 35f, motion, previous, phase)
            }
        fun pixels(image: Bitmap): IntArray = IntArray(size * size).also {
            image.getPixels(it, 0, size, 0, 0, size, size)
        }
        for ((row, archetype) in ArsenalArchetype.entries.withIndex()) {
            val healthy = ArsenalItem(archetype.id.toLong(), archetype, ArsenalRarity.EPIC, 6)
            val cracked = healthy.copy(durability = 0)
            val broken = cracked.copy(broken = true)
            val frames = listOf(
                render(healthy), render(cracked),
                render(cracked, ArsenalForgeMotion.FORGE, ArsenalCondition.HEALTHY, .36f),
                render(broken, ArsenalForgeMotion.BREAK, ArsenalCondition.CRACKED, .67f),
                render(broken), render(healthy, ArsenalForgeMotion.REPAIR, ArsenalCondition.BROKEN, .52f),
            )
            val original = pixels(frames[0])
            assertTrue(archetype.title, original.any { Color.alpha(it) > 0 })
            if (archetype.gameplay) {
                val worn = pixels(frames[1])
                assertFalse(archetype.title, original.contentEquals(worn))
                assertTrue(archetype.title, worn.indices.none { Color.alpha(worn[it]) > 0 && Color.alpha(original[it]) == 0 })
                assertFalse(archetype.title, worn.contentEquals(pixels(frames[2])))
                assertFalse(archetype.title, worn.contentEquals(pixels(frames[3])))
                assertFalse(archetype.title, pixels(frames[4]).contentEquals(pixels(frames[5])))
                assertArrayEquals(archetype.title, original, pixels(render(healthy, ArsenalForgeMotion.REPAIR, ArsenalCondition.BROKEN, 1f)))
            }
            gallery.drawText(archetype.title, 8f, 36f + size * row + size / 2f, label)
            frames.forEachIndexed { index, bitmap ->
                gallery.drawBitmap(bitmap, (140 + index * size).toFloat(), (32 + row * size).toFloat(), null)
                bitmap.recycle()
            }
        }
        val directory = File(System.getProperty("shots.dir") ?: "docs", "r4-forge-wear").apply { mkdirs() }
        File(directory, "wear-and-animation.png").outputStream().use {
            check(contact.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
