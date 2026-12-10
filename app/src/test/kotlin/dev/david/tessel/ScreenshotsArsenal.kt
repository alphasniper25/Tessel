package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.ui.screens.ArsenalLab
import dev.david.tessel.ui.screens.ArsenalScreen
import dev.david.tessel.ui.screens.ArsenalTab
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ScreenshotsArsenal {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    private val output = File(System.getProperty("shots.dir") ?: "docs", "arsenal")

    private fun capture(name: String) {
        ui.mainClock.advanceTimeBy(1_000)
        ui.waitForIdle()
        output.mkdirs()
        File(output, "$name.png").outputStream().use {
            check(ui.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun compactMarketplace() {
        val store = ArsenalStore(File(folder.root, "arsenal.bin"), LedgerStore(File(folder.root, "ledger.dat")))
        val day = 16L
        val offers = store.market(day)
        val crate = offers.first { it.preview == null }
        val equipment = offers.first { it.preview != null }
        ui.setContent {
            TesselTheme {
                ArsenalScreen(store, day, {}, market = offers, gold = 2_500,
                    onPurchase = { null }, initialTab = ArsenalTab.Marketplace)
            }
        }
        ui.onNodeWithTag("arsenal-offers").performScrollToKey(equipment.productId)
        ui.onNodeWithTag("arsenal-market-offer-${equipment.productId}").performClick()
        ui.onNodeWithTag("arsenal-review-purchase").assertIsDisplayed()
        capture("market-equipment")
        ui.onNodeWithTag("arsenal-offers").performScrollToKey(crate.productId)
        ui.onNodeWithTag("arsenal-market-offer-${crate.productId}").performClick()
        ui.onNodeWithText("Drop odds").assertIsDisplayed()
        capture("market-crate-odds")
    }

    @Test fun compactArsenalLab() {
        ui.setContent { TesselTheme { ArsenalLab(false, {}, {}) } }
        ui.onNodeWithText("Legendary").performScrollTo().performClick()
        ui.onNodeWithText("Generate item").assertIsDisplayed().performClick()
        ui.onNodeWithText("Legendary · Engine").assertIsDisplayed()
        capture("arsenal-lab-generator")
    }
}
