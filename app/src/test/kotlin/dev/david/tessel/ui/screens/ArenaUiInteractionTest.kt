package dev.david.tessel.ui.screens

import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.theme.TesselTheme
import java.time.Instant
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ArenaUiInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun homeTrophyOpensOfflineAndBackRestoresTheHome() {
        ui.setContent { TesselTheme { HomeScreen(Settings(), Ledger(), {}, {}, {}, {}) } }
        ui.onNodeWithTag("home-rankings").assertIsDisplayed().performClick()
        ui.onNodeWithText("Online rankings are unavailable. Offline campaigns are available.").assertIsDisplayed()
        ui.onNodeWithTag("arena-sign-in").assertDoesNotExist()
        ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithTag("h11-home").assertIsDisplayed()
    }

    @Test fun signedOutArenaOpensTheExistingProfileWithoutMakingARequest() {
        val f = ArenaUiFixture(signedIn = false)
        var profileOpened = false
        ui.setContent { TesselTheme { RankingsScreen(f.client, { profileOpened = true }, onBack = {}) } }
        waitFor("arena-sign-in")
        ui.onNodeWithTag("arena-sign-in").performClick()
        ui.runOnIdle { assertTrue(profileOpened) }
        assertTrue(f.calls.isEmpty())
    }

    @Test fun currentFiltersHistoryAndRewardsUseOnlyTheApprovedReadRoutes() {
        val f = ArenaUiFixture()
        ui.setContent { TesselTheme { RankingsScreen(f.client, clockSeconds = { 100L }, onBack = {}) } }
        waitFor("arena-own-rank")
        ui.onNodeWithTag("arena-own-rank").assertIsDisplayed()
        ui.onNodeWithTag("arena-test-label").assertIsDisplayed()
        ui.onNodeWithText("Ends in 2d", substring = true).assertExists()
        ui.onNodeWithText("Monthly").performClick()
        ui.onNodeWithText("Hard").performClick()
        ui.onNodeWithText("Multiplayer").performClick()
        ui.waitUntil(5_000) {
            f.calls.any { it.path == "leaderboard" && it.body.optString("board") == "monthly" &&
                it.body.optString("difficulty") == "hard" && it.body.optString("mode") == "multiplayer" }
        }
        waitFor("arena-own-rank")
        ui.onNodeWithText("2026-12").assertIsDisplayed()
        ui.onNodeWithText("Previous").performClick()
        waitFor("arena-period-2026-11")
        waitFor("arena-own-rank")
        ui.onNodeWithText("Finalized").assertIsDisplayed()
        assertTrue(f.calls.any { it.path == "competitions/results" && it.body.optString("period_key") == "2026-11" })
        ui.onNodeWithText("Rewards").performClick()
        waitFor("arena-rewards-disabled")
        ui.onNodeWithText("Claim", substring = true).assertDoesNotExist()
        assertTrue(f.calls.none { it.path.contains("claim") || it.path.contains("runs") })
    }

    @Test fun profileCreatesAnUppercaseAliasCopiesThePublicIdAndClearsOnSignOut() {
        val f = ArenaUiFixture(existingProfile = false)
        var revision by mutableIntStateOf(0)
        ui.setContent { TesselTheme { ArenaProfilePanel(f.client, revision) } }
        waitFor("arena-profile-create")
        ui.onNodeWithTag("arena-profile-create").assertIsNotEnabled()
        ui.onNodeWithTag("arena-profile-name").performTextInput("arena-pilot")
        ui.onNodeWithTag("arena-profile-create").assertIsEnabled().performClick()
        waitFor("arena-player-id")
        ui.onNodeWithText("ARENA-PILOT").assertExists()
        assertEquals("ARENA-PILOT", f.calls.last().body.getString("display_name"))
        ui.onNodeWithTag("arena-copy-id").performClick()
        ui.runOnIdle {
            val clipboard = ui.activity.getSystemService(ClipboardManager::class.java)
            assertEquals(ArenaUiFixture.publicId, clipboard?.primaryClip?.getItemAt(0)?.text?.toString())
            f.session = null
            revision++
        }
        val signedOut = "Sign in with Google using Account friends below."
        ui.waitUntil(5_000) { ui.onAllNodesWithText(signedOut).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("arena-player-id").assertDoesNotExist()
    }

    @Test fun countdownUsesUtcSecondsAndClampsPastTheDeadline() {
        assertEquals("Ends in 1d 01:01:01", countdown(Instant.ofEpochSecond(90_064), 3))
        assertEquals("Ends in 00:01:00", countdown(Instant.ofEpochSecond(75), 15))
        assertEquals("Period ended", countdown(Instant.ofEpochSecond(75), 76))
    }

    private fun waitFor(tag: String) {
        ui.waitUntil(5_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }
}
