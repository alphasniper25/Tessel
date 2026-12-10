package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.ui.screens.R4AccountFixture
import dev.david.tessel.ui.screens.R4ChallengesScreen
import dev.david.tessel.ui.screens.R4EquipmentScreen
import dev.david.tessel.ui.screens.R4FusionScreen
import dev.david.tessel.ui.screens.R4GarageScreen
import dev.david.tessel.ui.screens.R4ShopScreen
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.rules.TemporaryFolder
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

abstract class R4AccountScreenshotCases {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    protected abstract val viewport: String

    private fun capture(name: String, dialog: String? = null) {
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        val directory = File(System.getProperty("shots.dir") ?: "docs", "r4-account/$viewport").apply { mkdirs() }
        val node = if (dialog == null) ui.onRoot()
            else ui.onNode(isRoot() and hasAnyDescendant(hasText(dialog)), useUnmergedTree = true)
        File(directory, "$name.png").outputStream().use {
            check(node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun garageAndPicker() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4GarageScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) } }
        ui.onNodeWithTag("r4-garage-stats").assertIsDisplayed()
        capture("garage")
        ui.onNodeWithTag("r4-slot-ENGINE").performClick()
        ui.onNodeWithTag("r4-picker-item-${f.items[6].id}").performClick()
        capture("garage-picker", dialog = "SELECT ENGINE")
    }

    @Test fun equipment() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4EquipmentScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}, {}) } }
        ui.onNodeWithTag("r4-equipment-items").assertIsDisplayed()
        ui.onNodeWithTag("r4-equip").assertIsDisplayed()
        capture("equipment")
    }

    @Test fun shopShelves() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4ShopScreen(f.store, f.wallet.state.value, f.day, {}, clock = { f.now }) } }
        ui.onNodeWithTag("r4-daily-crate").assertIsDisplayed()
        capture("shop-featured")
        ui.onNodeWithText("Gear offers").performClick()
        f.store.marketView(f.now).offers.forEach { ui.onNodeWithTag("r4-offer-${it.productId}").assertIsDisplayed() }
        capture("shop-gear")
        ui.onNodeWithText("Crates").performClick()
        ui.onNodeWithText("View contents & odds").assertIsDisplayed()
        capture("shop-crates")
        ui.onNodeWithText("Gold").performClick()
        capture("shop-gold")
        ui.onNodeWithText("Gems").performClick()
        capture("shop-gems")
    }

    @Test fun emptyAndSelectedFusion() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4FusionScreen(f.store, f.wallet.state.value, {}) } }
        ui.onNodeWithTag("r4-fuse").assertIsNotEnabled()
        capture("fusion-empty")
        for (item in f.items.slice(6..7)) {
            ui.onNodeWithTag("r4-fusion-items").performScrollToKey(item.id)
            ui.onNodeWithTag("r4-material-${item.id}").performClick()
        }
        ui.onNodeWithTag("r4-fuse").assertIsEnabled()
        capture("fusion")
    }

    @Test fun challenges() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4ChallengesScreen(f.store, f.wallet.state.value, f.day, {}) } }
        ui.onNodeWithTag("r4-challenge-list").assertIsDisplayed()
        capture("challenges")
        ui.onNodeWithText("Daily").performClick()
        capture("challenges-daily")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4AccountWide : R4AccountScreenshotCases() {
    override val viewport = "wide"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land-night-240dpi")
class ScreenshotsR4AccountCompact : R4AccountScreenshotCases() {
    override val viewport = "compact"
}
