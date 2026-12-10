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
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.dev.DevScenario
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.screens.HomeScreen
import dev.david.tessel.ui.screens.R4DeveloperPanel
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

    @Test fun wideCampaign() = campaign("wide")

    @Test
    @Config(qualifiers="w640dp-h360dp-land-night-240dpi")
    fun compactCampaign() = campaign("compact")

    @Test fun migratedPaintStillShowsUnderEquipment() {
        val paint=Workshop.items.first { it.slot==FinishSlot.PAINT }.id-Workshop.FIRST
        val oldLedger=Ledger().apply {
            campaign.ownEffect(paint)
            check(campaign.equip(FinishSlot.PAINT.ordinal,paint))
        }
        val restored=checkNotNull(Ledger.read(oldLedger.write()))
        assertEquals(paint,restored.campaign.selected(FinishSlot.PAINT.ordinal))
        var current by mutableStateOf(Ledger())
        ui.setContent { TesselTheme {
            R4TankPreview(TankEvolution.BASIC,loadout,Modifier.size(200.dp).testTag("paint-preview"),ledger=current)
        } }
        val plain=ui.onNodeWithTag("paint-preview").captureToImage().asAndroidBitmap()
        ui.runOnIdle { current=restored }
        val painted=ui.onNodeWithTag("paint-preview").captureToImage().asAndroidBitmap()
        assertFalse(plain.sameAs(painted))
    }

    private fun homeAndDeveloper(size:String) {
        var dev by mutableStateOf(true)
        var menu by mutableStateOf(false)
        var difficulty by mutableStateOf(Difficulty.NORMAL)
        var scenario:DevScenario?=null
        ui.setContent { TesselTheme {
            if(menu) R4DeveloperPanel(
                ledger,difficulty,{difficulty=it},{_,test->scenario=test},{menu=false},
                {dev=false},{},{},{},false,{}, {}, enabled=dev,onEnable={dev=true},
            ) else HomeScreen(Settings(devUnlocked=dev),ledger,{},{},{},{},
                onArsenal={},activeEquipment=loadout,onDeveloper={menu=true})
        } }
        ui.onNodeWithTag("home-dev-status").assertTextEquals("DEV ON")
        ui.onNodeWithText("Dev tools").assertDoesNotExist()
        capture("$size-home")
        ui.onNodeWithTag("home-dev-status").performClick()
        ui.onNodeWithText("10 · Core").assertIsDisplayed()
        capture("$size-developer")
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
        ui.onNodeWithText("10 · Core").performClick()
        ui.onNodeWithText("Impossible").performClick()
        ui.onNodeWithText("Fight Core · Random build").performScrollTo().performClick()
        assertEquals(Difficulty.IMPOSSIBLE,difficulty)
        assertEquals(50,scenario?.bossStage)
        assertTrue(scenario?.randomBossBuild==true)
    }

    private fun tanks(size:String) {
        ui.setContent { TesselTheme {
            TankSpecializationScreen(ledger,onUnlock={false},onBuy={_,_->false},onBack={},equipment=loadout)
        } }
        ui.onNodeWithTag("r4-tank-graph").assertIsDisplayed()
        capture("$size-tanks")
        for(frame in TankEvolution.entries) {
            ui.onNodeWithTag("r4-tank-${frame.name}").assertIsDisplayed().performClick().assertIsSelected()
            ui.onNodeWithTag("r4-tank-basic").performClick()
            ui.onNodeWithTag("r4-tank-BASIC").assertIsSelected()
        }
        ui.onNodeWithTag("r4-tank-PRISM").performClick()
        capture("$size-tanks-prism")
        ui.onNodeWithText("Tank training").performClick()
        ui.onNodeWithTag("tank-level-header").assertIsDisplayed()
        ui.onNodeWithText("Tanks",substring=false).performClick()
        ui.onNodeWithTag("r4-tank-PRISM").assertIsSelected()
    }

    private fun campaign(size:String) {
        val world=World(seed=7)
        val pilot=world.players
        pilot.applySoloArsenal(loadout,newRun=true,progress=ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        pilot.coins[0]=2_840
        val view=ShopView(world.stage,pilot.coins[0],pilot.hp[0],pilot.maxHp[0],emptyList(),0,0,false,0,false,
            ability=world.shop.abilityData(world,0),arsenal=world.shop.arsenalRunShop(world,0))
        ui.setContent { TesselTheme {
            UpgradeWorkspace(view,false,{},{},{},{},{},{_,_->},{},{})
        } }
        ui.onNodeWithText("Base skills").assertIsDisplayed()
        ui.onNodeWithText("Equipment skills").assertIsDisplayed()
        capture("$size-skills")
        ui.onNodeWithText("Passives").performClick()
        ui.onNodeWithTag("arsenal-passives").assertIsDisplayed()
        capture("$size-passives")
        ui.onNodeWithText("Stats").performClick()
        ui.onNodeWithText("Movement speed",substring=false).assertIsDisplayed()
        ui.onNodeWithText(" u/s",substring=true).assertIsDisplayed()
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
