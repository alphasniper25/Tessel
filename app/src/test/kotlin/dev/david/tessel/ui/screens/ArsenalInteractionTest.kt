package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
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

    @Test fun laboratoryKeepsGenerationAndCrateRollsInDisposablePreviews() {
        var stats = false
        ui.setContent { TesselTheme { ArsenalLab(false, { stats = it }, {}) } }
        ui.onNodeWithText("Barrel").performScrollTo().performClick()
        ui.onNodeWithText("Epic").performScrollTo().performClick()
        ui.onNodeWithText("Generate item").assertIsDisplayed().performClick()
        ui.onNodeWithText("Generated item").assertIsDisplayed()
        ui.onNodeWithText("Epic · Barrel").assertIsDisplayed()
        ui.onNodeWithTag("lab-base-crate").assertIsDisplayed().performClick()
        for(slot in ArsenalSlot.base) ui.onNodeWithTag("lab-item-${slot.name}").assertExists()
        ui.onNodeWithText("Frame-time overlay").performClick()
        assertTrue(stats)
        ui.onNodeWithText("Simulate").performClick()
        ui.onNodeWithText("Preview daily crate").performScrollTo().performClick()
        ui.onNodeWithText("Daily crate preview").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Preview normal crate").performScrollTo().performClick()
        ui.onNodeWithText("Normal crate preview").performScrollTo().assertIsDisplayed()
    }
}
