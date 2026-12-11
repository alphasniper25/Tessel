package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.ui.screens.R4AccountFixture
import dev.david.tessel.ui.screens.R4GarageScreen
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.rules.TemporaryFolder
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

abstract class GarageMasterScreenshotCases {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    protected abstract val viewport: String

    @Test fun sixBodyRaritiesAndAnEmptyBody() {
        val f = R4AccountFixture(folder.root, garageMaster = true)
        launch(f)
        val totals = listOf(6, 7, 8, 10, 12, 13)
        for (rarity in ArsenalRarity.entries) {
            val body = f.items.first { it.slot == ArsenalSlot.BODY && it.rarity == rarity }
            ui.runOnIdle { assertTrue(f.store.equip(0, ArsenalSlot.BODY, body.id)) }
            ui.onNodeWithText("/ ${totals[rarity.ordinal]} equipped", substring = true).assertIsDisplayed()
            val slots = f.store.state.value.availableSlots()
            for (slot in slots) {
                ui.onNodeWithTag("r4-slot-${slot.name}").assertIsDisplayed()
            }
            ui.onNodeWithTag("r4-slot-BODY").assertHasClickAction()
            val bodyTop = ui.onNodeWithTag("r4-slot-BODY").getUnclippedBoundsInRoot().top
            assertEquals(bodyTop, ui.onNodeWithTag("r4-slots-left").getUnclippedBoundsInRoot().top)
            for (slot in slots) {
                val bounds = ui.onNodeWithTag("r4-slot-${slot.name}").getUnclippedBoundsInRoot()
                val column = ui.onNodeWithTag(if (slot.isLeft) "r4-slots-left" else "r4-slots-right").getUnclippedBoundsInRoot()
                assertTrue("$viewport $rarity ${slot.title} inside its panel", bounds.top >= column.top && bounds.bottom <= column.bottom)
            }
            save("${rarity.ordinal + 1}-${rarity.title.lowercase()}", rootBitmap())
        }
        ui.runOnIdle { assertTrue(f.store.equip(0, ArsenalSlot.BODY, null)) }
        ui.onNodeWithText("/ 6 equipped", substring = true).assertIsDisplayed()
        ui.onNodeWithTag("r4-slot-ADDITIONAL_MODULE").assertDoesNotExist()
        save("empty-body", rootBitmap())
    }

    @Test fun mythicExactSubtypePickerWithFullDraftTank() {
        val f = R4AccountFixture(folder.root, garageMaster = true)
        val mythic = f.items.first { it.slot == ArsenalSlot.BODY && it.rarity == ArsenalRarity.MYTHIC }
        val effect = f.items.first { it.slot == ArsenalSlot.MUZZLE_EFFECT && it.rarity == ArsenalRarity.RARE }
        assertTrue(f.store.equip(0, ArsenalSlot.BODY, mythic.id))
        launch(f)
        val background = rootBitmap()
        ui.onNodeWithTag("r4-slot-MUZZLE_EFFECT").performTouchInput { click() }
        ui.onNodeWithTag("r4-picker-items").performScrollToKey(effect.id)
        ui.onNodeWithTag("r4-picker-item-${effect.id}").performClick()
        ui.onNodeWithText("SELECT MUZZLE EFFECT").assertIsDisplayed()
        ui.onNodeWithTag("r4-draft-tank").assertIsDisplayed()
        ui.onNodeWithText("Tap to preview · Double tap to equip").assertIsDisplayed()
        ui.onNodeWithText("Leave slot empty").assertIsDisplayed()
        ui.onNodeWithText("Cancel").assertIsDisplayed()
        val bitmap = ui.runOnIdle {
            val window = checkNotNull(ShadowDialog.getLatestDialog()?.window)
            val decor = window.decorView
            checkNotNull(background.copy(Bitmap.Config.ARGB_8888, true)).apply {
                val target = Canvas(this)
                target.drawARGB((window.attributes.dimAmount * 255).toInt(), 0, 0, 0)
                target.translate((width - decor.width) / 2f, (height - decor.height) / 2f)
                decor.draw(target)
            }
        }
        save("mythic-picker", bitmap)
    }

    private fun launch(f: R4AccountFixture) {
        ui.setContent { TesselTheme { R4GarageScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) } }
    }

    private fun rootBitmap(): Bitmap {
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        return ui.onRoot().captureToImage().asAndroidBitmap()
    }

    private fun save(name: String, bitmap: Bitmap) {
        val directory = File(System.getProperty("shots.dir") ?: "docs", "garage-master/$viewport").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4GarageMasterWide : GarageMasterScreenshotCases() {
    override val viewport = "wide"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ScreenshotsR4GarageMasterCompact : GarageMasterScreenshotCases() {
    override val viewport = "compact"
}
