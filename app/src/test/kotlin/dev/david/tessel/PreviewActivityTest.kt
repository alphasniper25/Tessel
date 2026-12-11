package dev.david.tessel

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class PreviewActivityTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun exposedRoutesAreFiniteAndShellProtected() {
        assertEquals(
            listOf("equipment", "forge", "market", "challenges", "lab", "upgrades", "boss"),
            PreviewRoute.entries.map { it.slug },
        )
        for (route in PreviewRoute.entries) assertEquals(route, PreviewRoute.from(intent(route.slug)))
        assertEquals(PreviewRoute.FORGE, PreviewRoute.from(intent("fusion")))
        assertNull(PreviewRoute.from(Intent()))
        assertNull(PreviewRoute.from(intent("inventory")))
        val info = context.packageManager.getActivityInfo(ComponentName(context, PreviewActivity::class.java), 0)
        assertEquals("android.permission.DUMP", info.permission)
        assertEquals("${context.packageName}.preview", info.taskAffinity)
    }

    @Test fun marketStartsDirectlyWithoutOpeningPlayerFilesOrChangingPreferences() {
        val sentinel = "original player data"
        val ledger = File(context.filesDir, "ledger.dat").apply { writeText(sentinel) }
        val profile = context.getSharedPreferences("tessel", Context.MODE_PRIVATE)
        profile.edit().putString("preview-test", sentinel).commit()
        val before = profile.all

        ActivityScenario.launch<PreviewActivity>(intent("market")).use {
            ui.onNodeWithTag("r4-shop").assertExists()
            ui.onNodeWithTag("r4-gear-shelf").assertExists()
            ui.onNodeWithTag("r4-refresh").assertIsNotEnabled()
            ui.onNodeWithText("Crates", substring=false).performClick()
            ui.onNodeWithTag("r4-crate-family-general").assertExists()
            ui.onNodeWithTag("r4-crate-100").performClick()
            ui.onNodeWithText("40%").assertExists()
            ui.onNodeWithTag("r4-buy-crates").assertIsNotEnabled()
            ui.onNodeWithText("Close").performClick()
            ui.onNodeWithTag("r4-crate-102").performClick()
            ui.onNodeWithText("55%").assertExists()
        }

        assertEquals(sentinel, ledger.readText())
        assertEquals(before, profile.all)
    }

    @Test fun upgradeRouteOpensTheRestoredTreeAndStatsWithATestLoadout() {
        ActivityScenario.launch<PreviewActivity>(intent("upgrades")).use {
            ui.waitUntil(7_000) { ui.onAllNodesWithTag("upgrade-workspace").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithTag("upgrade-map").assertExists()
            ui.onNodeWithText("Preview · no rewards").assertExists()
            ui.onNodeWithText("Passives").assertDoesNotExist()
            ui.onNodeWithText("Stats").performClick()
            ui.onNodeWithTag("tank-stats-dashboard").assertExists()
        }
    }

    @Test fun forgeDeveloperPreviewRerollsEmptyItemsAndRepairsTestEquipment() {
        ActivityScenario.launch<PreviewActivity>(intent("forge")).use {
            ui.onNodeWithTag("r4-forge").assertExists()
            ui.onNodeWithContentDescription("Gold balance, unlimited").assertExists()
            ui.onNodeWithContentDescription("Gems balance, unlimited").assertExists()
            ui.onNodeWithTag("forge-test-tools").performClick()
            ui.onNodeWithTag("forge-dev-empty").performClick()
            ui.waitUntil(5_000) {
                ui.onAllNodesWithTag("forge-empty-0").fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithTag("forge-action-reroll").assertIsEnabled().performClick()
            ui.onAllNodesWithTag("forge-confirm").assertCountEquals(0)
            ui.onNodeWithTag("forge-test-tools").performClick()
            ui.onNodeWithTag("forge-dev-break").performScrollTo().performClick()
            ui.waitUntil(5_000) {
                ui.onAllNodesWithText("Durability 0", substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithText("Close").performClick()
            ui.onNodeWithTag("forge-action-reroll").assertIsNotEnabled()
            ui.onNodeWithTag("forge-action-repair").assertIsEnabled().performClick()
            ui.onAllNodesWithTag("forge-confirm").assertCountEquals(0)
            ui.onNodeWithTag("forge-action-reroll").assertIsEnabled()
        }
    }

    @Test fun bossRouteUsesSharedRandomBuildControls() {
        ActivityScenario.launch<PreviewActivity>(intent("boss")).use {
            ui.onNodeWithText("Boss 1 · Hexarch · Stage 5").performScrollTo().performClick()
            ui.onNodeWithText("10 · Core · 50").performScrollTo().performClick()
            ui.onNodeWithText("Fight Core · Random build").performScrollTo().assertExists()
        }
    }

    private fun intent(route: String) =
        Intent(context, PreviewActivity::class.java).putExtra(PreviewRoute.EXTRA, route)
}
