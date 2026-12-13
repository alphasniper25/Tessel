package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.sim.XpRankPreview
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.SkillRankView
import dev.david.tessel.ui.screens.RunSkillTable
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

abstract class RunSkillTableScreens {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    protected abstract val viewport: String

    @Test fun trueCountsAndEmptyFullAndExtendedSnapshotsFitWithoutScrolling() {
        var owned by mutableStateOf(0)
        var capacity by mutableStateOf(19)
        var frame by mutableStateOf(TankEvolution.BASIC)
        var coop by mutableStateOf(false)
        var spent by mutableStateOf(0)
        var points by mutableStateOf(11)
        var stageLimited by mutableStateOf(false)
        val classRanks = listOf(TankEvolution.BASIC, TankEvolution.RAMMER).associateWith(::nativeRanks)
        ui.setContent { TesselTheme {
            val ranks = classRanks.getValue(frame).map {
                if (it.id == Upgrades.DAMAGE) rank(it.id, frame, owned, capacity).copy(
                    canBuy = points > 0 && owned < capacity && !stageLimited,
                    useful = if (stageLimited) 0 else capacity - owned,
                    gearBonus = capacity - 12,
                ) else it
            }
            RunSkillTable(shop(frame, coop, ranks, points), spend = { id, promote ->
                assertEquals(Upgrades.DAMAGE, id)
                assertFalse(promote)
                check(owned < capacity && points > 0)
                owned++
                points--
                spent++
            }, heal = {}, reward = {}, advance = {}, save = {})
        } }

        assertRank("0 / 19", "19 LEFT", true)
        capture("damage-at-zero")
        repeat(10) { ui.onNodeWithTag("run-skill-rank-0").performClick() }
        assertRank("10 / 19", "9 LEFT", true)
        ui.runOnIdle { assertEquals(10, spent) }
        ui.onNodeWithText("Gear +7").assertIsDisplayed()
        capture("ten-consecutive-ranks")
        ui.runOnIdle { stageLimited = true }
        assertRank("10 / 19", "9 LEFT", false)
        ui.onNodeWithText("At current limit · 1 SP").assertIsDisplayed()

        ui.runOnIdle { owned = 19; stageLimited = false }
        assertRank("19 / 19", "MAXED", false)
        capture("damage-at-cap")

        // A joined or resumed snapshot can carry a different frame and cap.
        ui.runOnIdle { frame = TankEvolution.RAMMER; coop = true; capacity = 25 }
        assertRank("19 / 25", "6 LEFT", true)
        ui.onNodeWithText("Ram Impact").assertIsDisplayed()
        ui.onNodeWithText("Ready").assertIsDisplayed()
        capture("resumed-extended-cap")
    }

    @Test fun categoryDetailsExposeIndependentLanesAndKeepObsoleteIdsHidden() {
        val frame = TankEvolution.PRISM
        val ranks = nativeRanks(frame) + listOf(20, 21, 22).map { rank(it, frame) }
        var bought: Int? = null
        ui.setContent { TesselTheme {
            RunSkillTable(shop(frame, false, ranks, 14), spend = { id, _ -> bought = id },
                heal = {}, reward = {}, advance = {}, save = {})
        } }
        val groups = ui.onAllNodesWithTag("run-skill-group").fetchSemanticsNodes()
        assertTrue("the full table has 8–12 categories", groups.size in 8..12)
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).assertCountEquals(0)
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).assertCountEquals(0)
        for (name in listOf("Reserve Hull", "Reserve Power", "Reserve Drive", "Upgrade Luck", "Free Reroll")) {
            ui.onNodeWithText(name).assertDoesNotExist()
        }
        capture("all-skill-categories")

        ui.onNodeWithTag("run-skill-group-critical").assertIsDisplayed().performClick()
        ui.onNodeWithTag("run-skill-rank-${Upgrades.CRITICAL_CHANCE}").assertIsDisplayed()
        ui.onNodeWithTag("run-skill-rank-${Upgrades.CRITICAL_DAMAGE}").assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(Upgrades.CRITICAL_DAMAGE, bought) }
        capture("independent-critical-ranks")
        ui.onNodeWithText("All skills").performClick()
        ui.onNodeWithTag("run-skill-group-critical").assertIsDisplayed()
    }

    private fun assertRank(counter: String, remaining: String, enabled: Boolean) {
        val action = ui.onNodeWithTag("run-skill-rank-0").assertIsDisplayed()
            .assertTextContains(counter).assertTextContains(remaining)
        if (enabled) action.assertIsEnabled() else action.assertIsNotEnabled()
    }

    private fun nativeRanks(frame: TankEvolution): List<SkillRankView> {
        val world = World(seed = 116).apply {
            enableSoloXp()
            players.evolution[0] = frame
            devOpenShop()
        }
        val shop = world.shop
        val previews = shop.abilityData(world, 0).xpPreviews
        return (0 until Upgrades.count).filter { Upgrades.offeredForXp(it) && shop.offered(world, 0, it) }.map { id ->
            val cap = shop.structuralCapacity(world, 0, id)
            SkillRankView(id, Upgrades.xpName(id, frame), Upgrades.offerBlurb(id, 1, frame, shop.xpRankGrade(world), true),
                0, cap, shop.remainingLevels(world, 0, id), shop.xpRankCost(id), cap > 0, false, previews.getOrNull(id))
        }
    }

    private fun rank(id: Int, frame: TankEvolution, owned: Int = 0, cap: Int = 19) = SkillRankView(
        id, Upgrades.xpName(id, frame), Upgrades.cardBlurb(id, 1, frame), owned, cap,
        cap - owned, 1, owned < cap, false,
        XpRankPreview(2f + owned, if (owned < cap) 3f + owned else Float.NaN, Float.NaN),
    )

    private fun shop(frame: TankEvolution, coop: Boolean, ranks: List<SkillRankView>, points: Int) =
        ShopView(1, 0, 10, 10, emptyList(), 0, 0, false, 0, false,
            coop = coop, frame = frame, runLevel = 12, skillPoints = points, skillRanks = ranks)

    private fun capture(name: String) {
        val dir = File(System.getProperty("shots.dir") ?: "docs", "run-skill-table/$viewport")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use {
            check(ui.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land-night-240dpi")
class ScreenshotsR4RunSkillTableCompact : RunSkillTableScreens() {
    override val viewport = "compact"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w780dp-h360dp-land-night-240dpi")
class ScreenshotsR4RunSkillTableWide : RunSkillTableScreens() {
    override val viewport = "wide"
}
