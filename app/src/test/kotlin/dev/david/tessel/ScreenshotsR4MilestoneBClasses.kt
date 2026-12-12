package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.PerkOffer
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.TankCombatPreview
import dev.david.tessel.platform.store.EffectsQuality
import dev.david.tessel.ui.screens.UpgradeWorkspace
import dev.david.tessel.ui.theme.TesselTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

abstract class MilestoneBClassScreens {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    protected abstract val viewport: String

    @Test fun currentRunPaletteAndWeaponsAppearOnTheRealRewardCards() {
        var stage by mutableIntStateOf(5)
        var loadout by mutableStateOf(kit(ArsenalPalette.RED))
        var ready by mutableStateOf(false)
        val selected = mutableListOf<Int>()
        val oldPaint = Workshop.items.first { it.slot == FinishSlot.PAINT }.id - Workshop.FIRST
        val finishes = List(FinishSlot.entries.size) { if (it == FinishSlot.PAINT.ordinal) oldPaint else -1 }
        ui.setContent {
            TesselTheme { ClassChoices(TankEvolution.BASIC, stage, loadout, finishes, ready) { selected += it } }
        }
        ui.onNodeWithText("Choose your class").assertIsDisplayed()
        for (frame in TankEvolution.options(TankEvolution.BASIC, 5)) {
            preview(frame).assertIsDisplayed().assertContentDescriptionEquals("${frame.label}, ${TankWeaponGeometry.pattern(frame)}")
            assertTrue("$frame uses the equipped body palette", bitmap(frame).hasColor(ArsenalPalette.GREEN.color))
        }
        val redTwin = bitmap(TankEvolution.TWIN)
        val originalRam = bitmap(TankEvolution.RAMMER)
        preview(TankEvolution.TWIN).performTouchInput { click() }
        ui.runOnIdle { assertTrue(selected.isEmpty()) }
        capture("stage-5-current-gear")
        ui.runOnIdle { loadout = kit(ArsenalPalette.BLUE) }
        assertFalse("Twin projectiles follow the ammunition palette", redTwin.sameAs(bitmap(TankEvolution.TWIN)))
        assertTrue("Rammer weapon does not acquire projectile color", originalRam.sameAs(bitmap(TankEvolution.RAMMER)))
        ui.onAllNodesWithText("Choose class")[0].performTouchInput { click() }
        ui.runOnIdle {
            assertEquals(listOf(TankEvolution.REWARD_BASE + TankEvolution.TWIN.ordinal), selected)
            assertEquals(kit(ArsenalPalette.BLUE), loadout)
            ready = true
        }
        ui.onAllNodesWithText("Choose class").fetchSemanticsNodes().indices.forEach { index ->
            ui.onAllNodesWithText("Choose class")[index].assertIsNotEnabled()
        }

        ui.runOnIdle { ready = false; stage = TankEvolution.SECRET_STAGE }
        for (frame in TankEvolution.options(TankEvolution.BASIC, TankEvolution.SECRET_STAGE)) {
            preview(frame).assertIsDisplayed()
            assertTrue("$frame uses the equipped body palette", bitmap(frame).hasColor(ArsenalPalette.GREEN.color))
        }
        val blueFleet = bitmap(TankEvolution.MOTHERSHIP)
        val blueRailgun = bitmap(TankEvolution.PRISM)
        val blueTempest = bitmap(TankEvolution.TEMPEST)
        ui.runOnIdle { loadout = kit(ArsenalPalette.RED) }
        assertFalse("Mothership drone colors follow the equipped ammunition", blueFleet.sameAs(bitmap(TankEvolution.MOTHERSHIP)))
        assertFalse("Railgun shots follow the equipped ammunition", blueRailgun.sameAs(bitmap(TankEvolution.PRISM)))
        assertFalse("Tempest shots follow the equipped ammunition", blueTempest.sameAs(bitmap(TankEvolution.TEMPEST)))
        assertEquals(2, TankCombatPreview(TankEvolution.TWIN).projectileMounts.size)
        assertEquals(8, TankCombatPreview(TankEvolution.TEMPEST).projectileMounts.size)
        assertTrue(TankCombatPreview(TankEvolution.RAMMER).projectileMounts.isEmpty())
        assertEquals(96, TankCombatPreview(TankEvolution.MOTHERSHIP).droneCount)
        capture("secret-classes-current-gear")
    }

    protected fun verifyAllClassCandidates() {
        val loadout = kit(ArsenalPalette.RED)
        var parent by mutableStateOf(TankEvolution.BASIC)
        var stage by mutableIntStateOf(5)
        ui.setContent { TesselTheme { ClassChoices(parent, stage, loadout, emptyList(), false) {} } }
        val seen = mutableSetOf<TankEvolution>()
        for (next in listOf(5, 15, 25, TankEvolution.SECRET_STAGE)) {
            for (from in TankEvolution.entries) {
                val children = TankEvolution.options(from, next)
                    .filter { it.tier == TankEvolution.targetTier(next) }
                if (children.isEmpty() || children.all { it in seen }) continue
                ui.runOnIdle { parent = from; stage = next }
                for (child in children) {
                    preview(child).assertIsDisplayed().assertContentDescriptionEquals("${child.label}, ${TankWeaponGeometry.pattern(child)}")
                    assertTrue("$child uses the equipped body palette", bitmap(child).hasColor(ArsenalPalette.GREEN.color))
                    seen += child
                }
            }
        }
        assertEquals(TankEvolution.entries.toSet() - TankEvolution.BASIC, seen)
    }

    @Composable
    private fun ClassChoices(
        current: TankEvolution, stage: Int, loadout: ArsenalLoadout, finishes: List<Int>, ready: Boolean,
        select: (Int) -> Unit,
    ) {
        val offers = TankEvolution.options(current, stage).mapIndexed { i, frame ->
            PerkOffer(i, frame.label, frame.detail, frame, id = TankEvolution.REWARD_BASE + frame.ordinal)
        }
        val shop = ShopView(stage, 97, 14, 15, emptyList(), 8, 2, false, 12, true,
            coop = true, selfReady = ready, teamSize = 2, perkOffers = offers, frame = current,
            look = TankLook(paint = 10), classPreviewEquipment = loadout, classPreviewFinishes = finishes)
        UpgradeWorkspace(shop, false, {}, {}, {}, {}, select, { _, _ -> }, {}, effectsQuality = EffectsQuality.LOW)
    }

    private fun preview(frame: TankEvolution) = ui.onNodeWithTag("evolution-preview-${frame.ordinal}")

    private fun bitmap(frame: TankEvolution) = preview(frame).captureToImage().asAndroidBitmap()

    private fun Bitmap.hasColor(color: Int): Boolean {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        val facet = mix(color, -1, .25f)
        return pixels.count { it == color || it == facet } >= 3
    }

    private fun capture(name: String) {
        val dir = File(System.getProperty("shots.dir") ?: "docs", "milestone-b-classes/$viewport").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use {
            check(ui.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun kit(ammo: ArsenalPalette) = ArsenalLoadout(ArsenalSlot.available(ArsenalRarity.MYTHIC).map { slot ->
        val item = ArsenalCatalog.generate(slot.id + 1L, 3710L + slot.id, slot, ArsenalRarity.MYTHIC)
        val palette = when (slot) {
            ArsenalSlot.BODY -> ArsenalPalette.GREEN
            ArsenalSlot.AMMO -> ammo
            ArsenalSlot.TRACKS -> ArsenalPalette.ORANGE
            ArsenalSlot.MUZZLE_EFFECT -> ArsenalPalette.IVORY
            ArsenalSlot.IMPACT_EFFECT -> ArsenalPalette.YELLOW
            ArsenalSlot.MODULE -> ArsenalPalette.PURPLE
            else -> ArsenalPalette.SILVER
        }
        item.copy(paletteId = palette.id, visualId = if (slot == ArsenalSlot.BODY) 12 else item.visualId)
    })
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ScreenshotsR4MilestoneBClassesCompact : MilestoneBClassScreens() {
    override val viewport = "compact"

    @Test fun everyRewardClassUsesTheEquippedHull() = verifyAllClassCandidates()
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4MilestoneBClassesWide : MilestoneBClassScreens() {
    override val viewport = "wide"
}
