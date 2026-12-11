package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.screens.ArenaUiFixture
import dev.david.tessel.ui.screens.PlayerProfileScreen
import dev.david.tessel.ui.screens.RankingsScreen
import dev.david.tessel.ui.theme.TesselTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

abstract class R4ArenaScreens {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    protected abstract val viewport: String

    @Test fun arenaNativeReadOnlyWorkspace() {
        val fixture = ArenaUiFixture()
        var online by mutableStateOf(false)
        var profile by mutableStateOf(false)
        ui.setContent {
            TesselTheme {
                if (profile) PlayerProfileScreen("Local wing", Ledger(), {}, {}, {}, {}, arena = fixture.client)
                else RankingsScreen(fixture.client.takeIf { online }, onBack = {})
            }
        }
        ui.onNodeWithTag("arena-state").assertIsDisplayed()
        capture("offline")
        ui.runOnIdle { online = true }
        waitFor("arena-own-rank")
        ui.onNodeWithTag("arena-own-rank").assertIsDisplayed()
        capture("standings")
        ui.onNodeWithText("Previous").performClick()
        waitFor("arena-period-2026-W49")
        waitFor("arena-own-rank")
        ui.onNodeWithText("Finalized").assertIsDisplayed()
        capture("previous")
        ui.onNodeWithText("Rewards").performClick()
        waitFor("arena-rewards-disabled")
        ui.onNodeWithTag("arena-rewards-disabled").assertIsDisplayed()
        capture("rewards-disabled")
        ui.runOnIdle { profile = true }
        waitFor("arena-player-id")
        ui.onNodeWithTag("arena-copy-id").assertIsDisplayed()
        capture("profile")
    }

    private fun waitFor(tag: String) {
        ui.waitUntil(5_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun capture(name: String) {
        val image = ui.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(System.getProperty("shots.dir") ?: "docs", "r4-arena/$viewport").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4ArenaWide : R4ArenaScreens() {
    override val viewport = "wide"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ScreenshotsR4ArenaCompact : R4ArenaScreens() {
    override val viewport = "compact"
}
