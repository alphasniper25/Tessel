package dev.david.tessel.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.GarageCatalog
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.Techniques
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.TankArt
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreBetaAppearanceTest {
    @Test fun legacyPaintAndWorkshopCannotOverrideEquippedBodyAcrossClasses() {
        val oldLook = TankLook.decode("0,4,10,12", GarageCatalog.defaultMask or (1 shl 10))
        assertEquals(10, oldLook.paint)
        val workshop = checkNotNull(Workshop.paint(Workshop.items.indexOfFirst { it.slot == FinishSlot.PAINT }))
        val body = ArsenalCatalog.generate(11L, 404L, ArsenalSlot.BODY, ArsenalRarity.MYTHIC)
            .copy(visualId = 12, paletteId = ArsenalPalette.BLUE.id)
        val equipped = ArsenalLoadout(listOf(body))
        for (frame in TankEvolution.entries) {
            val expected = render(frame, TankLook(), equipped)
            assertTrue(frame.label, expected.count { it == ArsenalPalette.BLUE.color } > 100)
            assertArrayEquals(frame.label, expected, render(frame, oldLook, equipped, workshop))
        }
        val noGear = ArsenalLoadout.EMPTY
        assertNotEquals(render(TankEvolution.BASIC, TankLook(), noGear).toList(), render(TankEvolution.BASIC, oldLook, noGear).toList())
        assertTrue(render(TankEvolution.BASIC, oldLook, noGear).contains(GarageCatalog.items[10].color))
        assertTrue(render(TankEvolution.BASIC, oldLook, noGear, workshop).contains(workshop))
        val green = equipped.copy(items = listOf(body.copy(paletteId = ArsenalPalette.GREEN.id)))
        assertTrue(render(TankEvolution.BASIC, oldLook, green).contains(ArsenalPalette.GREEN.color))
    }

    @Test fun everyRegisteredAbilityHasADistinctStableSymbol() {
        val abilities = TankEvolution.entries.flatMap { frame -> (0..3).map { Techniques.of(frame, it) } }.distinct()
        assertEquals(abilities.size, abilities.map(::abilitySymbol).distinct().size)
        assertNotEquals(abilitySymbol(Techniques.of(TankEvolution.BASIC)), abilitySymbol(Techniques.of(TankEvolution.BASIC, 1)))
        assertEquals(abilitySymbol(Techniques.of(TankEvolution.BASIC, 1)), abilitySymbol(Techniques.of(TankEvolution.RAMMER, 1)))
    }

    private fun render(frame: TankEvolution, look: TankLook, loadout: ArsenalLoadout, override: Int? = null): IntArray {
        val bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        TankArt().draw(Canvas(bitmap), 96f, 96f, 26f, 1f, 0f, CharacterDef.BALANCED, look,
            0xffa4b4bf.toInt(), 0xffd0dbe2.toInt(), 0xff11191c.toInt(), evolution = frame,
            paintOverride = override, gear = ArsenalGearAppearance.of(loadout))
        return IntArray(192 * 192).also { bitmap.getPixels(it, 0, 192, 0, 0, 192, 192) }
    }
}
