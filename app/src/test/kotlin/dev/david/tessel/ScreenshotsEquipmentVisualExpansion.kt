package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.equipment.ArsenalVisualVariant
import dev.david.tessel.core.equipment.ArsenalVisuals
import dev.david.tessel.design.Palette
import dev.david.tessel.platform.game.ArsenalGearArt
import java.io.File
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScreenshotsEquipmentVisualExpansion {
    private val art = ArsenalGearArt()
    private val width = 145
    private val height = 104
    private val labels = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.Dark.ink; textSize = 11f }

    @Test fun allApprovedColorsRenderThroughTheNativeEquipmentIcon() {
        val swatches = ArsenalPalette.entries.map { palette ->
            assertEquals(palette, ArsenalPalette.fromId(palette.id))
            val item = ArsenalItem(1L, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON, 3,
                paletteId = palette.id)
            val rgb = String.format(Locale.ROOT, "%06X", palette.color and 0xffffff)
            "${palette.id} · ${palette.title} · $rgb" to item
        }
        renderSheet("approved-palettes", swatches)
    }

    @Test fun allHardwareAndEffectVariantsRenderDistinctivelyAndRetainLegacyFallbacks() {
        val variants = ArsenalVisualVariant.entries.groupBy { it.slot }
        val tiles = mutableListOf<Pair<String, ArsenalItem>>()
        for ((slot, group) in variants) {
            assertEquals(group.size, group.map { it.id }.distinct().size)
            val rendered = mutableListOf<Bitmap>()
            for (variant in group) {
                assertEquals(variant, ArsenalVisuals.fromId(slot, variant.id))
                val oldAtlasSlot = when (slot) {
                    ArsenalSlot.MUZZLE_EFFECT -> FinishSlot.MUZZLE
                    ArsenalSlot.IMPACT_EFFECT -> FinishSlot.HIT
                    ArsenalSlot.TRACK_EFFECT -> FinishSlot.TRAIL
                    else -> null
                }
                assertEquals(oldAtlasSlot, variant.finishId?.let { Workshop.item(it)?.slot })
                val item = iconItem(slot).copy(visualId = variant.id)
                assertEquals(variant, ArsenalVisuals.forItem(item))
                val bitmap = icon(item)
                assertTrue("${slot.title}: ${variant.title}", rendered.none(bitmap::sameAs))
                rendered += bitmap
                tiles += variant.title to item
            }
            rendered.forEach(Bitmap::recycle)
        }
        for (index in 0..3) {
            val legacyId = 41L + index
            verifyLegacy(ArsenalSlot.MUZZLE_EFFECT, legacyId, 233 + index * 5)
            verifyLegacy(ArsenalSlot.IMPACT_EFFECT, legacyId, 250 + index * 5)
            verifyLegacy(ArsenalSlot.TRACK_EFFECT, legacyId, 223 + index % 3)
        }
        renderSheet("hardware-and-effects", tiles)
    }

    private fun verifyLegacy(slot: ArsenalSlot, id: Long, finishId: Int) {
        val legacy = iconItem(slot).copy(id = id)
        val visual = checkNotNull(ArsenalVisuals.forItem(legacy))
        assertEquals(finishId, visual.finishId)
        val before = icon(legacy)
        val explicit = icon(legacy.copy(visualId = visual.id))
        assertTrue(before.sameAs(explicit))
        before.recycle()
        explicit.recycle()
    }

    private fun iconItem(slot: ArsenalSlot) = ArsenalItem(
        1L, ArsenalArchetype.entries.first { it.slot == slot }, ArsenalRarity.COMMON, 3,
        paletteId = ArsenalPalette.CYAN.id,
    )

    private fun icon(item: ArsenalItem) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        art.drawIcon(Canvas(it), item, width * .50f, height * .53f, height * .34f)
    }

    private fun renderSheet(name: String, cards: List<Pair<String, ArsenalItem>>) {
        val columns = 8
        val rows = (cards.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(width * columns, height * rows, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Palette.Dark.ground)
        for ((index, card) in cards.withIndex()) {
            val left = (index % columns * width).toFloat()
            val top = (index / columns * height).toFloat()
            val tile = icon(card.second)
            canvas.drawBitmap(tile, left, top, null)
            canvas.drawText(card.first, left + 6f, top + height - 7f, labels)
            tile.recycle()
        }
        val dir = File(System.getProperty("shots.dir") ?: "docs", "equipment-visual-expansion").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { check(sheet.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        sheet.recycle()
    }
}
