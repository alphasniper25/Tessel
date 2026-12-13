package dev.david.tessel.platform.game

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.platform.net.CoopLobby
import dev.david.tessel.platform.store.Dev
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.platform.store.SettingsStore
import dev.david.tessel.platform.store.SoloSaves
import dev.david.tessel.platform.update.Updater
import dev.david.tessel.ui.TesselApp
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** The welcome prompt, the break reminder and the developer page through the real app shell. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w914dp-h411dp-land-night-420dpi")
class RemindersAndDevTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var dir: File
    private lateinit var game: GameSurfaceView
    private lateinit var saves: SoloSaves
    private lateinit var store: SettingsStore
    private lateinit var ledger: LedgerStore

    private fun launch(seen: Boolean, playtest: Boolean = false) {
        dir = Files.createTempDirectory("tessel-reminders").toFile()
        game = GameSurfaceView(compose.activity)
        saves = SoloSaves(dir)
        game.saves = saves
        ledger = LedgerStore(File(dir, if (playtest) "playtest.dat" else "ledger.dat"))
        game.ledger = ledger
        val lobby = CoopLobby(compose.activity, game)
        store = SettingsStore(compose.activity)
        store.update {
            it.copy(tutorialSeen = seen, devUnlocked = playtest || it.devUnlocked,
                dev = if (playtest) Dev(infiniteGold = true, infiniteGems = true) else it.dev)
        }
        val updater = Updater(compose.activity.application)
        compose.setContent { TesselTheme { TesselApp(game, lobby, store, ledger, saves, updater, null,
            playtestProfile = playtest) } }
        if(seen){settle();compose.onNodeWithTag("h11-home").assertExists()}
    }

    @Test
    fun playtestUnlocksAllFramesWithoutTouchingTheRegularLedger() {
        launch(seen = true, playtest = true)
        compose.waitUntil(5_000) {
            val saved = ledger.state.value
            saved.infiniteGold && saved.infiniteGems && TankEvolution.entries.all(saved::ownsTank)
        }
        val actual = ledger.state.value.copy().apply { setTestWallet(false, false) }
        assertEquals(0, actual.gold)
        assertEquals(0, actual.gems)
        val main = LedgerStore(File(dir, "ledger.dat")).state.value
        assertFalse(main.infiniteGold)
        assertFalse(main.infiniteGems)
        assertFalse(main.ownsTank(TankEvolution.PRISM))
    }

    @After
    fun tearDown() {
        if (::dir.isInitialized) dir.deleteRecursively()
    }

    private fun waitForMode(mode: Mode) {
        val until = System.currentTimeMillis() + 5_000
        while (game.mode.value != mode) {
            compose.waitForIdle()
            if (System.currentTimeMillis() > until) throw AssertionError("still ${game.mode.value}, wanted $mode")
            Thread.sleep(10)
        }
    }

    private fun settle(ms: Long = 1500) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    @Test
    fun aNewInstallOffersTheTutorialAndSkipRemembersIt() {
        launch(seen = false)
        settle()
        compose.onNodeWithText("New to Tessel?").assertExists()
        compose.onNodeWithText("Skip").performClick()
        settle()
        assertTrue(store.settings.value.tutorialSeen)
        compose.onNodeWithText("New to Tessel?").assertDoesNotExist()
    }

    @Test
    fun startingTheTutorialPutsThePracticeOnScreen() {
        launch(seen = false)
        settle()
        compose.onNodeWithText("Start Tutorial").performClick()
        settle()
        compose.onNodeWithText("Learn the controls").performClick()
        waitForMode(Mode.PLAYING)
        settle()
        assertNotNull(game.tutorial.value)
        compose.onNodeWithText("Move").assertExists()
        compose.onNodeWithText("Skip").performClick()
        waitForMode(Mode.HOME)
        assertEquals(null, game.tutorial.value)
        // Practice leaves no run and no save behind.
        assertTrue(saves.saves.value.isEmpty())
    }

    @Test fun firstRunCanBorrowAFinalTankAndReturnToBasic() {
        launch(seen=false)
        settle()
        compose.onNodeWithText("Start Tutorial").performClick()
        settle()
        compose.onNodeWithText("Mothership").performClick()
        compose.onNodeWithText("Play solo").performClick()
        waitForMode(Mode.PLAYING)
        assertTrue(game.training.value)
        assertEquals(dev.david.tessel.core.content.TankEvolution.MOTHERSHIP,game.battleFrame.value)
        game.leaveRun()
        waitForMode(Mode.HOME)
        assertFalse(game.training.value)
        assertTrue(saves.saves.value.isEmpty())
        assertEquals(0L,game.ledger!!.state.value.accountXp)
        game.startRun(Difficulty.EASY)
        waitForMode(Mode.PLAYING)
        assertEquals(dev.david.tessel.core.content.TankEvolution.BASIC,game.battleFrame.value)
    }

    @Test
    fun theBreakCardPausesAndKeepPlayingCarriesOn() {
        launch(seen = true)
        store.update { it.copy(breakEvery = 20) }
        game.startRun(Difficulty.NORMAL)
        waitForMode(Mode.PLAYING)
        game.breakNow()
        waitForMode(Mode.PAUSED)
        settle()
        assertTrue(game.breakDue.value)
        compose.onNodeWithText("Time for a Break").assertExists()
        compose.onNodeWithText("Keep Playing").performClick()
        waitForMode(Mode.PLAYING)
        assertFalse(game.breakDue.value)
    }

    @Test
    fun breakExplainsShopSavingAndResumes() {
        launch(seen = true)
        game.startRun(Difficulty.NORMAL)
        waitForMode(Mode.PLAYING)
        game.breakNow()
        waitForMode(Mode.PAUSED)
        settle()
        compose.onNodeWithText("Save and exit from the shop between stages.").assertIsDisplayed()
        compose.onNodeWithText("Keep Playing").performClick()
        waitForMode(Mode.PLAYING)

    }

    private fun openSettings() {
        settle(1000)
        compose.onNodeWithContentDescription("Player profile").performClick()
        settle()
        compose.onNodeWithText("Settings").assertIsDisplayed().performClick()
        settle()
    }

    @Test fun developerCanSelectTheFinalBossAndStartDirectlyWithARandomBuild() {
        launch(seen=true)
        openSettings()
        compose.onNodeWithText("Developer Options").performScrollTo().assertIsDisplayed().performClick()
        settle()
        compose.onNodeWithText("Boss 1 · Hexarch · Stage 5").performScrollTo().performClick()
        compose.onNodeWithText("10 · Core · 50").performScrollTo().performClick()
        compose.onNodeWithText("Fight Core · Random build").performScrollTo().performClick()
        waitForMode(Mode.PLAYING)
        settle()
        assertTrue(game.sandbox.value)
        assertNull(game.shop.value)
    }

    @Test fun oldShopPreferenceCannotReopenClassicCards(){
        launch(seen=true)
        store.update{it.copy(devUnlocked=true,abilityTreeShop=false)}
        settle()
        game.startDevShop(Difficulty.NORMAL,dev.david.tessel.core.dev.DevScenario(reward=dev.david.tessel.core.dev.DevReward.NONE))
        waitForMode(Mode.SHOP);settle()
        compose.onNodeWithTag("upgrade-workspace").assertExists()
        compose.onNodeWithText("Cards").assertDoesNotExist()
        compose.onNodeWithText("Passives").assertDoesNotExist()
        compose.onNodeWithText("Stats").assertExists()
    }
    @Test fun developerModeUsesVisibleToggleWithoutPin(){
        launch(seen=true)
        openSettings()
        assertTrue(store.settings.value.devUnlocked)
        compose.onNodeWithText("Developer mode").performScrollTo().performClick()
        settle()
        compose.onNodeWithText("Developer Options").assertDoesNotExist()
        assertFalse(SettingsStore(compose.activity).settings.value.devUnlocked)
        compose.onNodeWithText("Developer mode").performScrollTo().performClick()
        settle()
        assertTrue(store.settings.value.devUnlocked)
        compose.onNodeWithText("Developer Options").performScrollTo().assertIsDisplayed().performClick()
        settle()
        compose.onNodeWithText("Open Shop Preview").assertIsDisplayed()
    }

    @Test fun homeDeveloperStatusAlwaysOpensTheSamePageAndOnlyThatPageTogglesIt() {
        launch(seen = true)
        store.update { it.copy(devUnlocked = false) }
        settle()
        val homeStatus = compose.onNodeWithTag("home-dev-status")
        val pageStatus = compose.onNodeWithTag("developer-mode-status")
        homeStatus.assertIsDisplayed().assertTextEquals("DEV OFF").performClick()
        settle()
        pageStatus.assertTextEquals("DEV OFF")
        compose.onNodeWithText("Advanced developer tools").assertDoesNotExist()
        assertFalse(store.settings.value.devUnlocked)

        pageStatus.performClick()
        settle()
        pageStatus.assertTextEquals("DEV ON")
        compose.onNodeWithText("Advanced developer tools").assertDoesNotExist()
        compose.onNodeWithText("Equipment lab").assertIsDisplayed()
        assertTrue(SettingsStore(compose.activity).settings.value.devUnlocked)

        store.update { it.copy(dev = Dev(startStage = 12, infiniteGold = true)) }
        settle()
        pageStatus.performClick()
        settle()
        pageStatus.assertTextEquals("DEV OFF")
        compose.onNodeWithText("Advanced developer tools").assertDoesNotExist()
        val reopened = SettingsStore(compose.activity).settings.value
        assertFalse(reopened.devUnlocked)
        assertEquals(Dev(), reopened.dev)
        compose.onNodeWithText("Home").performClick()
        settle()
        homeStatus.assertTextEquals("DEV OFF")
        compose.onNodeWithText("Dev tools").assertDoesNotExist()
    }

    @Test
    fun resetPutsTheDeveloperOptionsBackToNormal() {
        launch(seen = true)
        store.update { it.copy(devUnlocked = true, dev = Dev(off = setOf(0, 1), boss = 17, startStage = 12, invincible = true)) }
        openSettings()
        compose.onNodeWithText("Developer Options").performScrollTo().assertIsDisplayed().performClick()
        settle()
        compose.onNodeWithText("Account").performClick()
        settle()
        compose.onNodeWithText("Reset Developer Settings").performScrollTo().performClick()
        compose.onNodeWithText("Reset settings").performClick()
        settle()
        assertEquals(Dev(), store.settings.value.dev)
        assertTrue("still unlocked", store.settings.value.devUnlocked)
    }

    @Test
    fun aDeveloperRunIsNotSavedAndStartsWhereAsked() {
        launch(seen = true)
        store.update { it.copy(devUnlocked = true, dev = Dev(startStage = 6, startCoins = 500, invincible = true)) }
        settle(300)
        game.startDevRun(Difficulty.NORMAL)
        waitForMode(Mode.PLAYING)
        Thread.sleep(200)
        assertTrue(saves.saves.value.isEmpty())
    }

    @Test
    fun aNormalRunWithDeveloperOptionsOnIsSavedAsUsual() {
        launch(seen = true)
        store.update { it.copy(devUnlocked = true, dev = Dev(startStage = 6, invincible = true)) }
        settle(300)
        game.startRun(Difficulty.NORMAL)
        waitForMode(Mode.PLAYING)
        val until = System.currentTimeMillis() + 3_000
        while (saves.saves.value.isEmpty() && System.currentTimeMillis() < until) Thread.sleep(10)
        assertEquals(1, saves.saves.value.size)
        assertEquals(1, saves.saves.value[0].checkpoint.nextStage)
    }

    @Test
    fun theReminderIsTypedInMinutesAndOffTurnsItOff() {
        launch(seen = true)
        openSettings()
        compose.onNodeWithText("Remind Every").performScrollTo().performClick()
        settle()
        compose.onNodeWithText("7").performClick()
        compose.onNodeWithText("Set").performClick()
        settle()
        assertEquals(7, store.settings.value.breakEvery)
        compose.onNodeWithText("Remind Every").performScrollTo().performClick()
        settle()
        compose.onNodeWithText("Off").performClick()
        settle()
        assertEquals(0, store.settings.value.breakEvery)
    }

    @Test
    fun twoRunsSavedAtTheShopBothStay() {
        launch(seen = true)
        repeat(2) { n ->
            settle(1000)
            compose.onNodeWithText("Play").performClick()
            settle()
            compose.onAllNodesWithText("New Run").onLast().performClick()
            waitForMode(Mode.PLAYING)
            compose.waitUntil(5_000) {
                compose.onAllNodesWithContentDescription("Pause").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Pause").performClick()
            waitForMode(Mode.PAUSED)
            settle()
            compose.onNodeWithText("Save and exit from the shop between stages.").assertIsDisplayed()
            compose.onNodeWithText("Resume").performClick()
            waitForMode(Mode.PLAYING)
            val cls=GameSurfaceView::class.java
            val worker=cls.getDeclaredField("handler").apply{isAccessible=true}.get(game) as android.os.Handler
            val world=cls.getDeclaredField("world").apply{isAccessible=true}.get(game) as dev.david.tessel.core.sim.World
            worker.post{world.devOpenShop();cls.getDeclaredMethod("handleShop").apply{isAccessible=true}.invoke(game)}
            waitForMode(Mode.SHOP)
            game.saveForLater()
            waitForMode(Mode.HOME)
            settle()
            val until = System.currentTimeMillis() + 3_000
            while (saves.saves.value.size < n + 1 && System.currentTimeMillis() < until) Thread.sleep(10)
            assertEquals(n + 1, saves.saves.value.size)
        }
    }

    @Test
    fun unlockedDeveloperOptionsAppearUnderProfileSettings() {
        launch(seen = true)
        store.update { it.copy(devUnlocked = true) }
        settle(1000)
        compose.onNodeWithContentDescription("Player profile").performClick()
        settle()
        compose.onNodeWithText("Developer Options").performScrollTo().assertIsDisplayed().performClick()
        settle()
        compose.onNodeWithText("Try a Run With These").assertExists()
    }

    @Test
    fun directShopPreviewIsIsolatedEvenWithoutCheats(){
        launch(seen=true)
        store.update{it.copy(devUnlocked=true,dev=Dev(startStage=17,startCoins=500))}
        settle(400)
        game.startDevShop(Difficulty.NORMAL,dev.david.tessel.core.dev.DevScenario(reward=dev.david.tessel.core.dev.DevReward.NONE))
        waitForMode(Mode.SHOP)
        assertEquals(17,game.shop.value?.stage)
        assertEquals(500,game.shop.value?.coins)
        assertTrue(game.shop.value?.devPreview==true)
        assertTrue(saves.saves.value.isEmpty())
        game.leaveRun()
        waitForMode(Mode.HOME)
        assertTrue(saves.saves.value.isEmpty())
    }

    @Test
    fun enemyAiZeroUpgradeTrialIgnoresDeveloperLoadoutAndDisablesUpgradePurchases() {
        launch(seen = true)
        store.update { it.copy(devUnlocked = true, dev = Dev(startStage = 17, startCoins = 500, invincible = true)) }
        settle()
        game.startDevShop(Difficulty.IMPOSSIBLE, dev.david.tessel.core.dev.DevScenario(
            enemyTrial = dev.david.tessel.core.dev.EnemyTrial(),
        ))
        waitForMode(Mode.SHOP)
        val shop = checkNotNull(game.shop.value)
        assertEquals(1, shop.stage)
        assertEquals(0, shop.coins)
        assertTrue(shop.offers.none { it.affordable })
        assertTrue(shop.perkOffers.isEmpty())
        assertFalse(shop.canHeal)
        assertFalse(shop.canReroll)
        assertTrue(saves.saves.value.isEmpty())
    }

    @Test
    fun lockedDeveloperCannotStartPreview(){
        launch(seen=true)
        store.update{it.copy(devUnlocked=false)}
        settle(400)
        game.startDevShop(Difficulty.NORMAL)
        settle(400)
        assertEquals(Mode.HOME,game.mode.value)
        assertEquals(null,game.shop.value)
    }

    @Test
    fun leavingADeveloperTrialCannotLeakEnemyLogbookEntries(){
        launch(seen=true)
        store.update{it.copy(devUnlocked=true)}
        settle(400)
        game.startDevRun(Difficulty.NORMAL)
        waitForMode(Mode.PLAYING)
        assertTrue(game.sandbox.value)
        // Simulate pending enemy discovery from the current frame before leaving.
        val field=GameSurfaceView::class.java.getDeclaredField("tally").apply{isAccessible=true}
        val tally=field.get(game) as dev.david.tessel.core.stats.Tally
        tally.defeat(0,17)
        game.leaveRun()
        waitForMode(Mode.HOME)
        assertFalse(game.sandbox.value)
        assertFalse(game.ledger!!.state.value.seen[0])
        assertEquals(0,game.ledger!!.state.value.defeated[0])
        assertEquals(0,game.ledger!!.state.value.totals.runs)
        assertTrue(saves.saves.value.isEmpty())
    }
}
