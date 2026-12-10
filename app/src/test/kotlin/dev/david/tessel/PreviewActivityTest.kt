package dev.david.tessel

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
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
            listOf("equipment", "fusion", "market", "challenges", "lab", "upgrades", "boss"),
            PreviewRoute.entries.map { it.slug },
        )
        for (route in PreviewRoute.entries) assertEquals(route, PreviewRoute.from(intent(route.slug)))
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
            ui.onNodeWithTag("arsenal-market").assertExists()
            ui.onNodeWithTag("arsenal-offers").performScrollToKey(100)
            ui.onNodeWithTag("arsenal-market-offer-100").performClick()
            ui.onNodeWithText("Drop odds").assertExists()
            ui.onNodeWithTag("arsenal-review-purchase").performScrollTo().assertIsNotEnabled()
        }

        assertEquals(sentinel, ledger.readText())
        assertEquals(before, profile.all)
    }

    @Test fun upgradeRouteOpensArsenalTrainingAndPassivesWithATestLoadout() {
        ActivityScenario.launch<PreviewActivity>(intent("upgrades")).use {
            ui.waitUntil(7_000) { ui.onAllNodesWithTag("upgrade-workspace").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Training").assertExists()
            ui.onNodeWithText("Preview · no rewards").assertExists()
            ui.onNodeWithText("Passives").performClick()
            ui.onNodeWithTag("arsenal-passives").assertExists()
            ui.onNodeWithText("Stats").performClick()
            ui.onNodeWithTag("tank-stats-dashboard").assertExists()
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
