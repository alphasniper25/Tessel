package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.dev.DevScenario
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.ShopOffer
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.screens.HomeScreen
import dev.david.tessel.ui.screens.PlayPanel
import dev.david.tessel.ui.screens.DevScreen
import dev.david.tessel.ui.screens.R4TankPreview
import dev.david.tessel.ui.screens.TankSpecializationScreen
import dev.david.tessel.ui.screens.UpgradeWorkspace
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35],qualifiers="w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4Navigation {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()
    private val ledger=Ledger().apply { grantTestCurrency(12_450,340) }
    private val loadout=ArsenalLoadout(ArsenalSlot.base.map { slot ->
        ArsenalCatalog.generate(slot.ordinal+1L,100L+slot.ordinal,slot)
    })

    @Test fun wideHomeAndDeveloper() = homeAndDeveloper("wide")

    @Test
    @Config(qualifiers="w640dp-h360dp-land-night-240dpi")
    fun compactHomeAndDeveloper() = homeAndDeveloper("compact")

    @Test fun wideTanks() = tanks("wide")

    @Test
    @Config(qualifiers="w640dp-h360dp-land-night-240dpi")
    fun compactTanks() = tanks("compact")

    @Test fun widePlay() = play("wide")

    @Test
    @Config(qualifiers="w640dp-h360dp-land-night-240dpi")
    fun compactPlay() = play("compact")

    @Test fun wideCampaign() = campaign("wide")

    @Test
    @Config(qualifiers="w640dp-h360dp-land-night-240dpi")
    fun compactCampaign() = campaign("compact")

    @Test
    @Config(qualifiers="w840dp-h450dp-land-night-240dpi")
    fun developerAccountOpensRealCratesWithOneTap() {
        val folder = java.nio.file.Files.createTempDirectory("dev-crates-preview").toFile()
        val accountFile = File(folder, "ledger.dat")
        val inventoryFile = File(folder, "arsenal.dat")
        val account = LedgerStore(accountFile).apply { developerUnlocked = true }
        val store = ArsenalStore(inventoryFile, account)
        ui.setContent { TesselTheme {
            DevScreen(Settings(devUnlocked=true), "test", false, {}, {}, {}, { _, _ -> },
                { _, _ -> }, { _, _, _ -> }, {}, {}, onBack = {}, backLabel = "Profile",
                arsenalLedger = account.state.value, onMaxTanks = { 1 }, developerCrateStore = store)
        } }
        ui.onNodeWithTag("dev-crates-open-10").assertDoesNotExist()
        ui.onNodeWithText("Account").performClick()
        ui.onNodeWithTag("dev-crates-open-custom").performScrollTo()
        ui.onNodeWithText("Infinite Gold").assertIsDisplayed()
        ui.onNodeWithText("Infinite Gems").assertIsDisplayed()
        ui.onNodeWithTag("dev-crates-open-10").assertIsDisplayed()
        ui.onNodeWithTag("dev-crates-open-100").assertIsDisplayed()
        ui.onNodeWithTag("dev-crates-open-1000").assertIsDisplayed()
        ui.onNodeWithTag("dev-crates-open-custom").assertIsDisplayed()
        val togglesEnd = ui.onNodeWithText("Infinite Gems").getUnclippedBoundsInRoot().bottom
        val crateHeading = ui.onNodeWithText("Equipment Crates").getUnclippedBoundsInRoot().top
        assertTrue(crateHeading >= togglesEnd)
        capture("active-profile-developer-equipment-crates")
        ui.onNodeWithText("Legendary · Gems").performClick()
        var expected = 0
        for (quantity in listOf(10, 100, 1000)) {
            ui.onNodeWithTag("dev-crates-open-$quantity").performClick()
            expected += quantity
            ui.waitUntil(15_000) {
                store.state.value.items.size == expected &&
                    ui.onAllNodesWithText("Opened $quantity of $quantity crates", substring = true)
                        .fetchSemanticsNodes().isNotEmpty()
            }
        }
        ui.onNodeWithTag("dev-crates-quantity").performTextReplacement("0")
        ui.onNodeWithTag("dev-crates-open-custom").assertIsNotEnabled()
        ui.onNodeWithTag("dev-crates-quantity").performTextReplacement("23")
        ui.onNodeWithTag("dev-crates-open-custom").performClick()
        ui.waitUntil(15_000) { store.state.value.items.size == 1133 }
        val persisted = ArsenalStore(inventoryFile, LedgerStore(accountFile))
        assertEquals(1133, persisted.state.value.items.size)
        assertTrue(persisted.state.value.items.values.all { !it.testOnly && it.rarity >= ArsenalRarity.RARE })
        assertEquals(0, account.state.value.gold)
        assertEquals(0, account.state.value.gems)
    }

    @Test fun migratedPaintSurvivesButOnlyShowsWithoutEquipmentBody() {
        val paint=Workshop.items.first { it.slot==FinishSlot.PAINT }.id-Workshop.FIRST
        val oldLedger=Ledger().apply {
            campaign.ownEffect(paint)
            check(campaign.equip(FinishSlot.PAINT.ordinal,paint))
        }
        val restored=checkNotNull(Ledger.read(oldLedger.write()))
        assertEquals(paint,restored.campaign.selected(FinishSlot.PAINT.ordinal))
        var current by mutableStateOf(Ledger())
        var gear by mutableStateOf(loadout)
        ui.setContent { TesselTheme {
            R4TankPreview(TankEvolution.BASIC,gear,Modifier.size(200.dp).testTag("paint-preview"),
                ledger=current, animated=false)
        } }
        fun frame() = ui.onNodeWithTag("paint-preview").captureToImage().asAndroidBitmap()
        val original=frame()
        ui.runOnIdle { current=restored }
        assertTrue(original.sameAs(frame()))
        ui.runOnIdle { gear=ArsenalLoadout.EMPTY }
        val painted=frame()
        ui.runOnIdle { current=Ledger() }
        assertFalse(painted.sameAs(frame()))
    }

    private fun homeAndDeveloper(size:String) {
        var settings by mutableStateOf(Settings(devUnlocked=true))
        var menu by mutableStateOf(false)
        var difficulty by mutableStateOf(Difficulty.NORMAL)
        var scenario:DevScenario?=null
        ui.setContent { TesselTheme {
            if(menu) DevScreen(settings,"test",false,{settings=it(settings)},{},{},
                {chosen,test->difficulty=chosen;scenario=test},{_,_->},{_,_,_->},{},{},
                onMaxTanks={1},backLabel="Home",equipmentLab=true,onBack={menu=false},arsenalLedger=ledger,
            ) else HomeScreen(settings,ledger,{},{},{},{},
                onArsenal={},activeEquipment=loadout,onDeveloper={menu=true})
        } }
        ui.onNodeWithTag("home-dev-status").assertTextEquals("DEV ON")
        ui.onNodeWithText("Dev tools").assertDoesNotExist()
        capture("$size-home")
        ui.onNodeWithTag("home-dev-status").performClick()
        ui.onNodeWithText("10 · Core").assertIsDisplayed()
        capture("$size-developer")
        ui.onNodeWithTag("ai-zero-upgrade").performScrollTo().assertIsDisplayed()
        capture("$size-developer-enemy-ai")
        ui.onNodeWithText("Account").performClick()
        ui.onNodeWithTag("developer-unlock-tanks").assertIsDisplayed()
        capture("$size-developer-account")
        ui.onNodeWithText("Equipment lab").performClick()
        ui.onNodeWithTag("arsenal-lab").assertIsDisplayed()
        capture("$size-developer-lab")
        ui.onNodeWithTag("developer-mode-status").performClick()
        ui.onNodeWithTag("developer-mode-status").assertTextEquals("DEV OFF")
        ui.onNodeWithText("10 · Core").assertDoesNotExist()
        ui.onNodeWithText("Advanced developer tools").assertDoesNotExist()
        capture("$size-developer-off")
        ui.onNodeWithText("Home").performClick()
        ui.onNodeWithTag("home-dev-status").assertTextEquals("DEV OFF")
        capture("$size-home-dev-off")
        ui.onNodeWithTag("home-dev-status").performClick()
        ui.onNodeWithTag("developer-mode-status").assertTextEquals("DEV OFF").performClick()
        ui.onNodeWithTag("developer-mode-status").assertTextEquals("DEV ON")
        ui.onNodeWithText("Combat").performClick()
        ui.onNodeWithText("10 · Core").performScrollTo().performClick()
        ui.onNode(hasText("Impossible") and hasAnyAncestor(hasTestTag("boss-rehearsal"))).performScrollTo().performClick()
        ui.onNodeWithText("Fight Core · Random build").performScrollTo().performClick()
        assertEquals(Difficulty.IMPOSSIBLE,difficulty)
        assertEquals(50,scenario?.bossStage)
        assertTrue(scenario?.randomBossBuild==true)
    }

    private fun tanks(size:String) {
        val trained=Ledger().apply { maxTankTree() }
        val previewLoadout = ArsenalLoadout(ArsenalSlot.available(ArsenalRarity.MYTHIC).map { slot ->
            ArsenalCatalog.generate(slot.id + 1L, 200L + slot.id, slot, ArsenalRarity.MYTHIC)
        })
        ui.setContent { TesselTheme {
            TankSpecializationScreen(trained,onUnlock={false},onBuy={_,_->false},onBack={},equipment=previewLoadout)
        } }
        ui.onNodeWithTag("r4-tank-graph").assertIsDisplayed()
        capture("$size-tanks")
        for(frame in TankEvolution.entries) {
            ui.onNodeWithTag("r4-tank-${frame.name}").assertIsDisplayed().performClick().assertIsSelected()
            ui.onNodeWithTag("r4-tank-basic").performClick()
            ui.onNodeWithTag("r4-tank-BASIC").assertIsSelected()
        }
        for (frame in listOf(TankEvolution.TWIN, TankEvolution.RAMMER, TankEvolution.MOTHERSHIP,
            TankEvolution.TEMPEST, TankEvolution.PRISM)) {
            ui.onNodeWithTag("r4-tank-${frame.name}").performClick()
            ui.onNodeWithTag("selected-tank-preview").assertContentDescriptionEquals(frame.label)
            capture("$size-tanks-${frame.name.lowercase()}")
        }
        ui.onNodeWithText("Class training").performClick()
        ui.onNodeWithTag("tank-level-header").assertIsDisplayed()
        ui.onNodeWithTag("r4-tank-graph").assertDoesNotExist()
        ui.onNodeWithTag("selected-tank-preview").assertContentDescriptionEquals(TankEvolution.PRISM.label)
        ui.onNodeWithText("Abilities").assertIsSelected()
        capture("$size-tank-training")
        ui.onNodeWithText("Stat ranks").performClick().assertIsSelected()
        capture("$size-tank-training-ranks")
        ui.onNodeWithText("Classes",substring=false).performClick()
        ui.onNodeWithTag("r4-tank-PRISM").assertIsSelected()
    }

    private fun play(size:String) {
        val owned=loadout.items.associateBy { it.id }
        val empty=ArsenalInventory()
        val inventory=empty.copy(items=owned,presets=empty.presets.mapIndexed { index,preset ->
            if(index==1)preset.copy(slots=owned.values.associate { it.slot to it.id }) else preset
        })
        ui.setContent { TesselTheme {
            PlayPanel(emptyList(),Difficulty.NORMAL,0,{},{},{},{},inventory=inventory,onBack={},ledger=ledger)
        } }
        ui.onNodeWithText("Preset 2").performClick().assertIsSelected()
        ui.onNodeWithTag("play-preset-preview").assertIsDisplayed()
        ui.onNodeWithText("New Run").assertIsDisplayed()
        capture("$size-play")
    }

    private fun campaign(size:String) {
        val world=World(seed=7)
        val pilot=world.players
        pilot.applySoloArsenal(loadout,newRun=true,progress=ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        pilot.coins[0]=2_840
        val shop=world.shop
        val offers=(0 until SHOP_SLOTS).mapNotNull { slot ->
            val id=shop.item(0,slot)
            if(id<0)null else ShopOffer(slot,Upgrades.of(id).name,"",0,shop.rankCapacity(world,0,id),
                shop.price(world,0,slot),false,shop.canBuy(world,0,slot),levels=shop.levelsBought(world,0,slot),
                rarity=shop.rarity(0,slot),upgradeId=id)
        }
        check(offers.isNotEmpty())
        val view=ShopView(world.stage,pilot.coins[0],pilot.hp[0],pilot.maxHp[0],offers,shop.healPrice(world),0,false,
            shop.rerollPrice(world,0),shop.canReroll(world,0),
            ability=shop.abilityData(world,0),arsenal=shop.arsenalRunSummary(world,0))
        ui.setContent { TesselTheme {
            UpgradeWorkspace(view,false,{},{},{},{},{},{_,_->},{})
        } }
        ui.onNodeWithTag("upgrade-map").assertIsDisplayed()
        ui.onNodeWithText("Equipment skills").assertDoesNotExist()
        ui.onNodeWithText("Passives").assertDoesNotExist()
        capture("$size-upgrade-tree")
        ui.onNodeWithText("Offers").assertDoesNotExist()
        ui.inspectUpgrade(view.frame, offers.first().upgradeId)
        capture("$size-upgrade-offers")
        ui.onNodeWithText("Stats").performClick()
        ui.onNodeWithText("Movement speed",substring=false).assertIsDisplayed()
        ui.onAllNodesWithText(" m/s",substring=true).onFirst().assertIsDisplayed()
        capture("$size-stats")
    }

    private fun capture(name:String) {
        ui.mainClock.advanceTimeBy(300)
        ui.waitForIdle()
        val output=File(System.getProperty("shots.dir") ?: "docs","r4-navigation")
        output.mkdirs()
        File(output,"$name.png").outputStream().use {
            check(ui.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it))
        }
    }
}
