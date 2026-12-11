package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.sim.World
import dev.david.tessel.design.MenuTheme
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.ui.screens.UpgradeWorkspace
import dev.david.tessel.ui.screens.tankLiveTiles
import dev.david.tessel.ui.theme.TesselTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

abstract class R4StatsTileCases {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    protected abstract val viewport: String

    @Test fun everyFrameFitsAndUsesTheHistoricalNativeTiles() {
        val world = World(seed = 41)
        world.reset(1, 41)
        world.devOpenShop()
        val cases = TankEvolution.entries.map { frame ->
            world.players.evolution[0] = frame
            ShopView(world.stage, 0, world.players.hp[0], world.players.maxHp[0], emptyList(),
                0, 0, false, 0, false, frame = frame, ability = world.shop.abilityData(world, 0))
        }
        val captures = mapOf(TankEvolution.BASIC to MenuTheme.SPECTRUM, TankEvolution.RAMMER to MenuTheme.TECHNO_GREEN,
            TankEvolution.MOTHERSHIP to MenuTheme.VILLAIN_PURPLE)
        var current by mutableStateOf(cases.first())
        ui.setContent {
            TesselTheme(captures[current.frame] ?: MenuTheme.SPECTRUM) {
                UpgradeWorkspace(current, false, onBuy = {}, onHeal = {}, onReroll = {}, onNext = {},
                    onPerk = {}, onLock = { _, _ -> }, onSave = {})
            }
        }
        ui.onNodeWithText("Stats").performClick()
        assertEquals(33, cases.size)
        for (shop in cases) {
            ui.runOnIdle { current = shop }
            val grid = ui.onNodeWithTag("tank-stat-grid").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val tiles = ui.onAllNodesWithTag("tank-stat-tile").fetchSemanticsNodes().map { it.boundsInRoot }
            val description = "$viewport ${shop.frame.label}"
            assertEquals(description, tankLiveTiles(shop).size, tiles.size)
            val first = tiles.first()
            assertTrue(description, first.width > 0 && first.height > 0)
            for (bounds in tiles) {
                assertTrue(description, bounds.left >= grid.left && bounds.right <= grid.right)
                assertTrue(description, bounds.top >= grid.top && bounds.bottom <= grid.bottom)
                assertTrue(description, abs(first.width - bounds.width) <= 1f && abs(first.height - bounds.height) <= 1f)
            }
            if (shop.frame in captures) {
                val bitmap = ui.onRoot().captureToImage().asAndroidBitmap()
                val output = File(System.getProperty("shots.dir") ?: "docs", "r4-stats-tiles/$viewport").apply { mkdirs() }
                File(output, "${shop.frame.name.lowercase()}.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4StatsTilesWide : R4StatsTileCases() {
    override val viewport = "wide"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ScreenshotsR4StatsTilesCompact : R4StatsTileCases() {
    override val viewport = "compact"
}
