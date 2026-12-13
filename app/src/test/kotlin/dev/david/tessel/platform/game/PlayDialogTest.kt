package dev.david.tessel.platform.game

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.inspectUpgrade
import dev.david.tessel.platform.net.CoopLobby
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.platform.store.SettingsStore
import dev.david.tessel.platform.store.SoloSaves
import dev.david.tessel.platform.update.Updater
import dev.david.tessel.ui.TesselApp
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/**
 * The home screen with the real app shell on top: what a tap on Play does
 * with runs waiting, and that the dialog it opens can be reached.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w914dp-h411dp-land-night-420dpi")
class PlayDialogTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var dir: File
    private lateinit var game: GameSurfaceView
    private lateinit var saves: SoloSaves
    private lateinit var accountLedger: LedgerStore
    private var arsenal by mutableStateOf<ArsenalStore?>(null)

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("tessel-dialog").toFile()
        game = GameSurfaceView(compose.activity)
        saves = SoloSaves(dir)
        game.saves = saves
        val ledger = LedgerStore(File(dir, "ledger.dat"))
        accountLedger = ledger
        val discoveries=dev.david.tessel.core.stats.Tally()
        discoveries.discover(dev.david.tessel.core.content.TankEvolution.BASIC,IntArray(dev.david.tessel.core.content.Upgrades.count).also{it[dev.david.tessel.core.content.Upgrades.DAMAGE]=1})
        ledger.merge(discoveries)
        game.ledger = ledger
        val lobby = CoopLobby(compose.activity, game)
        val store = SettingsStore(compose.activity)
        store.update { it.copy(tutorialSeen = true) }
        val updater = Updater(compose.activity.application)
        compose.setContent { TesselTheme { TesselApp(game, lobby, store, ledger, saves, updater, null, arsenal=arsenal) } }
        // Daily rewards stay inside Rewards, even on first launch.
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag("daily-supply").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1000)
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun waitForMode(mode: Mode) {
        val until = System.currentTimeMillis() + 5_000
        while (game.mode.value != mode) {
            compose.waitForIdle()
            if (System.currentTimeMillis() > until) throw AssertionError("still ${game.mode.value}, wanted $mode")
            Thread.sleep(10)
        }
    }

    @Test
    @Config(qualifiers = "w740dp-h320dp-land-night-420dpi")
    fun selectedPresetPreviewAndNewRunFitAndSaveTheSelectedGear() {
        val item=ArsenalCatalog.generate(1,21,ArsenalSlot.ENGINE)
        val empty=ArsenalInventory()
        val inventory=empty.copy(items=mapOf(item.id to item),nextId=2,
            presets=empty.presets.mapIndexed { index,preset ->
                if(index==1) preset.copy(slots=mapOf(item.slot to item.id)) else preset
            })
        assertTrue(accountLedger.adoptArsenal(inventory))
        val accountArsenal=ArsenalStore(File(dir,"arsenal.dat"),accountLedger)
        compose.runOnIdle { arsenal=accountArsenal }
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Play").performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.onNodeWithText("Starting tank").assertDoesNotExist()
        for(name in listOf("Balanced","Vanguard","Striker","Rapid")) compose.onNodeWithText(name).assertDoesNotExist()
        compose.onNodeWithText("Preset 2").performClick()
        val preview=compose.onNodeWithTag("play-preset-preview")
        preview.assertIsDisplayed()
        val previewBounds=preview.getUnclippedBoundsInRoot()
        val screen=compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue("Tank preview must fit: $previewBounds / $screen",previewBounds.bottom<=screen.bottom)
        val action = compose.onNodeWithText("New Run")
        action.assertIsDisplayed()
        val bounds = action.getUnclippedBoundsInRoot()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue("New Run must be above the bottom edge: $bounds / $root", bounds.bottom <= root.bottom)
        action.performClick()
        waitForMode(Mode.PLAYING)
        compose.waitUntil(5_000) { saves.saves.value.firstOrNull()?.checkpoint?.soloArsenal?.items == listOf(item) }
        assertEquals(0,accountArsenal.state.value.activePreset)
    }

    @Test
    fun legacyEquipmentMetadataDoesNotMakeASoloCampaignUnranked() {
        ArsenalStore(File(dir, "arsenal.dat"), accountLedger)
        val item = ArsenalCatalog.generate(1, 21, ArsenalSlot.ENGINE).copy(testOnly = true)
        game.startRun(Difficulty.NORMAL, arsenal = dev.david.tessel.core.equipment.ArsenalLoadout(listOf(item)))
        waitForMode(Mode.PLAYING)
        assertEquals("Ranked campaign", game.eligibility.value)
        compose.waitUntil(5_000) {
            val saved = saves.saves.value.firstOrNull()?.checkpoint
            saved?.soloArsenal?.items == listOf(item) && saved.campaignId != null && saved.campaignId != java.util.UUID(0, 57)
        }
    }

    @Test
    fun withNothingSavedPlayStillOpensTheDialogWhereTheDifficultyIsChosen() {
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Play").performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        compose.onAllNodesWithText("New Run").onLast().performClick()
        waitForMode(Mode.PLAYING)
    }

    @Test
    fun withARunSavedPlayOpensADialogThatNewRunCanBePressedIn() {
        saves.write(1, Checkpoint(Difficulty.NORMAL, 4, 4 * 3900, 1, true, 0))
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Play").performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        // The title says New Run too; the button is the last of them.
        compose.onAllNodesWithText("New Run").onLast().performClick()
        waitForMode(Mode.PLAYING)
        // The new run takes its own slot a moment after it starts.
        val until = System.currentTimeMillis() + 5_000
        while (saves.saves.value.size < 2 && System.currentTimeMillis() < until) Thread.sleep(10)
        assertEquals(2, saves.saves.value.size)
    }

    @Test
    fun aSavedRunCanBeContinuedFromTheDialog() {
        saves.write(1, Checkpoint(Difficulty.NORMAL, 4, 4 * 3900, 1, true, 0))
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Play").performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        compose.onNodeWithText("Continue").performClick()
        waitForMode(Mode.SHOP)
    }

    @Test
    fun skillTreeIsVisibleFromHomeBeforeAnyRunAndCanReturn() {
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Progression").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("unified-passive-map").assertIsDisplayed()
        compose.onNodeWithText("Gem expansion").performClick()
        compose.onNodeWithText("Expand ·",substring=true).assertIsNotEnabled()
        compose.onNodeWithText("Reach the matching outer Gold node first.").assertExists()
        compose.onNodeWithText("Classes").performClick()
        for(tank in listOf("BASIC","TWIN","MACHINE","SNIPER","RAMMER"))
            compose.onNodeWithTag("r4-tank-$tank").assertIsDisplayed()
        compose.onNodeWithText("Passives").performClick()
        compose.onNodeWithText("Home").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Play").assertIsDisplayed()
    }

    @Test
    fun homeNavigationOrderAndStudioCredits(){
        compose.onNodeWithText("Daily Rewards").assertDoesNotExist()
        compose.onNodeWithText("News").assertDoesNotExist()
        compose.onNodeWithText("Logbook").assertDoesNotExist()
        val order=listOf("Progression","Rewards","Shop")
        val bounds=order.map{compose.onNodeWithText(it).getUnclippedBoundsInRoot()}
        for(i in 0 until bounds.lastIndex)assertTrue("${order[i]} before ${order[i+1]}",bounds[i].bottom<=bounds[i+1].top)
        compose.onNodeWithContentDescription("Player profile").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Settings").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Kirigito Studios feat. PEKEKO").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Special thanks to David Steenvoorden for the original idea and prototype.").assertExists()
        compose.onNodeWithText("Developed together by Kirigito Studios and PEKEKO.").assertExists()
        compose.onNodeWithText("A personal project by David Steenvoorden.").assertDoesNotExist()
    }

    @Test
    fun savedStageThreeOpensTheHistoricalUpgradeTreeAndChargesForItsOffers(){
        val cp=Checkpoint(Difficulty.NORMAL,3,3*3900,1,true,0)
        cp.present[0]=true;cp.hp[0]=10;cp.maxHp[0]=10;cp.coins[0]=800
        saves.write(1,cp)
        compose.onNodeWithText("Play").performClick()
        compose.onNodeWithText("Continue").performClick()
        waitForMode(Mode.SHOP)
        compose.onNodeWithTag("upgrade-map").assertIsDisplayed()
        compose.onNodeWithText("Passives").assertDoesNotExist()
        val shop = game.shop.value!!
        val offer = shop.offers.first { !it.empty && !it.maxed && it.affordable }
        compose.onNodeWithText("Offers").assertDoesNotExist()
        compose.onNodeWithTag("upgrade-offer-${offer.slot}").assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("upgrade-buy-${offer.slot}").assertIsEnabled().performClick()
        compose.waitUntil(5000) { game.shop.value!!.coins == shop.coins - offer.price }
        assertEquals(offer.level + offer.levels, game.shop.value!!.ability!!.ranks[offer.upgradeId])
    }

    @Test
    fun savedMachineShopKeepsItsExpandedRanksAndFreeReroll(){
        val cp=Checkpoint(Difficulty.NORMAL,13,50700,1,true,2)
        cp.present[0]=true;cp.hp[0]=19;cp.maxHp[0]=27;cp.coins[0]=808;cp.stockSaved[0]=true
        cp.skillNodes[0]=SkillGraph.MASK;cp.startingSkillNodes[0]=SkillGraph.MASK
        val track=dev.david.tessel.core.content.GeneralTrack.DAMAGE
        val account=game.ledger!!
        account.record(dev.david.tessel.core.stats.RunEntry(1,Difficulty.NORMAL,50,1200,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))
        account.grantTestCurrency(20000,100)
        listOf(45,46,48,51,53).forEach{check(account.buyResearch(it))}
        check(account.buyLayer(track))
        cp.runLayers[0] = dev.david.tessel.core.content.RunLayers(account.state.value.runGates).next(track)
        assertEquals(1, cp.runLayers[0].rank(track))
        cp.evolution[0]=dev.david.tessel.core.content.TankEvolution.MACHINE
        val u=dev.david.tessel.core.content.Upgrades
        for(id in 0 until u.count)if(id !in u.RESERVE_POWER..u.RESERVE_DRIVE && u.offered(id,cp.evolution[0]))cp.levels[0][id]=u.runCap(id)
        saves.write(1,cp)
        compose.onNodeWithText("Play").performClick();compose.onNodeWithText("Continue").performClick();waitForMode(Mode.SHOP)
        compose.onNodeWithText("Reroll · FREE (1)").performClick()
        compose.waitUntil(5000){game.shop.value?.freeRefreshesLeft==0}
        assertEquals(808,game.shop.value!!.coins)
        assertEquals(3,game.shop.value!!.offers.count{!it.empty})
        compose.onNodeWithText("Passives").assertDoesNotExist()
        assertEquals(1, game.shop.value!!.runLayers.rank(track))
        assertEquals(808, game.shop.value!!.coins)
    }

    @Test
    fun savedRunUpgradeMapKeepsTheCameraAndBuysAFreshOfferAfterAReroll(){
        val cp=Checkpoint(Difficulty.NORMAL,3,3*3900,1,true,0)
        cp.present[0]=true;cp.hp[0]=10;cp.maxHp[0]=10;cp.coins[0]=500
        saves.write(1,cp)
        compose.onNodeWithText("Play").performClick()
        compose.onNodeWithText("Continue").performClick()
        waitForMode(Mode.SHOP)
        compose.onNodeWithTag("upgrade-map").assertIsDisplayed()
        val shop=game.shop.value!!
        val scale = compose.onNodeWithTag("upgrade-map-scale")
        val originalZoom = scale.fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        compose.onNodeWithTag("upgrade-map").performTouchInput {
            pinch(Offset(width*.4f,height*.5f), Offset(width*.6f,height*.5f),
                Offset(width*.3f,height*.5f), Offset(width*.7f,height*.5f))
        }
        val zoomed = scale.fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        check(zoomed != originalZoom)
        compose.onNodeWithText("Lock").assertDoesNotExist()
        compose.onNodeWithText("Unlock").assertDoesNotExist()
        compose.onNodeWithText("Reroll ·",substring=true).performClick()
        compose.waitUntil(5000){
            val current=game.shop.value!!
            current.coins<shop.coins || current.freeRefreshesLeft<shop.freeRefreshesLeft
        }
        val rolled=game.shop.value!!
        val offer=rolled.offers.first{!it.empty && !it.maxed && it.affordable}
        assertFalse(offer.locked)
        val rank=rolled.ability!!.ranks[offer.upgradeId]
        compose.onNodeWithTag("upgrade-offer-${offer.slot}").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Buy ${offer.price}").performClick()
        compose.waitUntil(5000){game.shop.value!!.ability!!.ranks[offer.upgradeId]>rank}
        assertEquals(rolled.coins-offer.price,game.shop.value!!.coins)
        assertEquals(rank+offer.levels,game.shop.value!!.ability!!.ranks[offer.upgradeId])
        compose.onNodeWithText("Stats").performClick()
        compose.onNodeWithText("Upgrade Tree").performClick()
        compose.onNodeWithTag("upgrade-inspector").assertIsDisplayed()
        scale.assertTextEquals(zoomed)
        compose.onNodeWithText("Next Stage").performClick()
        waitForMode(Mode.PLAYING)
    }

    @Test
    fun currentDailyAndShopRoutesAreSeparate() {
        compose.runOnIdle { arsenal = ArsenalStore(File(dir, "arsenal.dat"), accountLedger) }
        compose.onNodeWithText("Challenges").performClick()
        compose.onNodeWithText("Daily").performClick()
        compose.onNodeWithText("Daily tasks reset at 00:00 UTC.").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Shop").performClick()
        compose.onNodeWithText("Crates").performClick()
        compose.onNodeWithText("General crates").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Play").assertIsDisplayed()
    }

    @Test
    fun currentChallengeTabsAndEdgeSwipeReturnHome() {
        compose.runOnIdle { arsenal = ArsenalStore(File(dir, "arsenal.dat"), accountLedger) }
        compose.onNodeWithText("Challenges").performClick()
        compose.onNodeWithText("Combat").performClick()
        compose.onNodeWithText("Permanent challenges never expire.").assertIsDisplayed()
        compose.onRoot().performTouchInput {
            swipe(Offset(1f,centerY),Offset(width*.35f,centerY),300)
        }
        compose.onNodeWithText("Play").assertIsDisplayed()
    }

    @Test
    fun profileIsTheHomeEntryForSettingsAndUnconfiguredServices(){
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithContentDescription("Player profile").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Account friends").assertIsDisplayed()
        compose.onNodeWithText("Google sign-in needs",substring=true).assertIsDisplayed()
        compose.onNodeWithText("Google Play").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertIsDisplayed().performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Profile").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Account friends").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Play").assertIsDisplayed()
    }
}
