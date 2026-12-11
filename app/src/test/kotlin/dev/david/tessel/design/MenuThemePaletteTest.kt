package dev.david.tessel.design

import androidx.compose.ui.graphics.toArgb
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.ui.theme.toColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuThemePaletteTest {
    @Test fun allSevenThemesMeetTextContrastAndKeepSemanticColors() {
        assertEquals(7, MenuTheme.entries.size)
        assertEquals(7, MenuTheme.entries.map { it.primary }.distinct().size)
        val original = MenuTheme.ORIGINAL.toColors()
        for (theme in MenuTheme.entries) {
            val colors = theme.toColors()
            val title = theme.label
            assertTrue(title, menuContrast(theme.onPrimary, theme.primary) >= 4.5)
            for (background in listOf(theme.ground, theme.surface, theme.raised, theme.track, theme.selection)) {
                assertTrue(title, menuContrast(colors.accent.toArgb(), background) >= 4.5)
                assertTrue(title, menuContrast(colors.ink.toArgb(), background) >= 4.5)
                assertTrue(title, menuContrast(colors.ink2.toArgb(), background) >= 4.5)
            }
            assertEquals(original.danger, colors.danger)
            assertEquals(original.coin, colors.coin)
            assertEquals(original.rare, colors.rare)
        }
    }

    @Test fun palettesRemainIndependentFromRarityAndSupportCoordinatedSets() {
        assertEquals(73, ArsenalPalette.SIZE)
        assertEquals(ArsenalPalette.SIZE, ArsenalPalette.entries.map { it.color }.distinct().size)
        assertNull(ArsenalPalette.fromId(-1))
        assertNull(ArsenalPalette.fromId(ArsenalPalette.SIZE))
        val independent = (1L..144L).map { id ->
            val original = ArsenalItem(id, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON, 3)
            val upgraded = original.copy(rarity = ArsenalRarity.MYTHIC, percent = ArsenalRarity.MYTHIC.rollRange.first)
            val palette = ArsenalPalette.forItem(original)
            assertEquals(palette, ArsenalPalette.forItem(upgraded))
            palette
        }
        assertEquals(ArsenalPalette.entries.take(12).toSet(), independent.toSet())
        val coordinated = ArsenalPalette.DUSK_CLASSIC_LILAC
        for ((i, archetype) in ArsenalArchetype.entries.withIndex()) {
            val item = ArsenalItem(i + 1L, archetype, ArsenalRarity.EPIC, ArsenalRarity.EPIC.rollRange.first,
                paletteId = coordinated.id)
            assertEquals(coordinated, ArsenalPalette.forItem(item))
        }
        val selected = (0L until 1024L).map { seed ->
            val common = ArsenalCatalog.generate(155L, seed, ArsenalSlot.ENGINE, ArsenalRarity.COMMON)
            val mythic = ArsenalCatalog.generate(155L, seed, ArsenalSlot.ENGINE, ArsenalRarity.MYTHIC)
            assertEquals(common.paletteId, mythic.paletteId)
            assertEquals(common.visualId, mythic.visualId)
            checkNotNull(common.paletteId)
        }.toSet()
        assertEquals(ArsenalPalette.entries.map { it.id }.toSet(), selected)
    }
}
