package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ArsenalInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    @Test fun fusionKeepsAnItemEquippedInAnotherPreset() {
        val file = File(folder.root, "arsenal.bin")
        val store = ArsenalStore(file)
        val items = (13L..16L).map { store.claimDailyCrate(it)!! }
        val equipped = items.first()
        val materials = items.drop(1)
        val result = store.fusionQuote(materials.map { it.id })!!.output
        ui.setContent { TesselTheme { ArsenalScreen(store, 16, {}) } }

        ui.onNodeWithText("Preset 2").performClick()
        ui.waitUntil(5_000) { store.state.value.activePreset == 1 }
        ui.onNodeWithTag("arsenal-item-${equipped.id}").performClick()
        ui.onNodeWithText("Equip").performScrollTo().performClick()
        ui.waitUntil(5_000) { store.state.value.presets[1][equipped.slot] == equipped.id }
        ui.onNodeWithText("Preset 1").performClick()
        ui.waitUntil(5_000) { store.state.value.activePreset == 0 }

        ui.onNodeWithText("Fusion").performClick()
        ui.onNodeWithTag("arsenal-item-${equipped.id}").assertDoesNotExist()
        for (item in materials) {
            ui.onNodeWithTag("arsenal-items").performScrollToKey(item.id)
            ui.onNodeWithTag("arsenal-item-${item.id}").performClick()
        }
        ui.onNodeWithText("Review fusion").performScrollTo().performClick()
        ui.onNodeWithText("Fuse items").performScrollTo().performClick()
        ui.waitUntil(5_000) { result.id in store.state.value.items }
        val updated = ArsenalStore(file).state.value
        assertEquals(setOf(equipped.id, result.id), updated.items.keys)
        assertEquals(equipped.id, updated.presets[1][equipped.slot])
    }
}
