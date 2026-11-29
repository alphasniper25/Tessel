package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.Tally
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w914dp-h411dp-land-night-420dpi")
class LogbookLandscapeTest {
    private fun discovered()=Ledger().also{l->
        val t=Tally()
        for(f in TankEvolution.entries.filter{!it.secret})t.discover(f)
        t.discover(TankEvolution.BASIC,IntArray(Upgrades.count).also{it[Upgrades.DAMAGE]=1})
        t.see(Bestiary.FANNER,9)
        l.merge(t)
    }
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun landscapeListUsesMultipleColumnsAndReadableCards(){
        compose.setContent{TesselTheme{CardCollectionScreen(discovered(),onBack={})}}
        compose.onNodeWithTag("landscape-logbook").assertIsDisplayed()
        compose.onNodeWithText("Machine Gun").assertIsDisplayed()
        compose.onNodeWithText("Prism Railgun").assertDoesNotExist()
        val a=compose.onNodeWithTag("logbook-tank-"+TankEvolution.BASIC.ordinal).getUnclippedBoundsInRoot()
        val b=compose.onNodeWithTag("logbook-tank-"+TankEvolution.TWIN.ordinal).getUnclippedBoundsInRoot()
        assertTrue(b.left>a.left)
        assertEquals(a.top.value,b.top.value,1f)
        compose.onNodeWithText("Cards").performClick()
        compose.onNodeWithText("Damage").performClick()
        compose.onNodeWithText("Run rank limit").assertIsDisplayed()
        compose.onNodeWithText("Logbook").performClick()
        compose.onNodeWithText("Cards").assertIsDisplayed()
    }
    @Test fun tankAndEnemyDetailsAreInformationalAndShowLivePreviewBesideStats(){
        val ledger=discovered()
        val before=ledger.write()
        compose.setContent{TesselTheme{CardCollectionScreen(ledger,onBack={})}}
        compose.onNodeWithText("Machine Gun").performClick()
        compose.onNodeWithTag("logbook-detail-layout").assertIsDisplayed()
        compose.onNodeWithTag("tank-diagram").assertIsDisplayed()
        compose.onNodeWithTag("combat-preview").assertIsDisplayed()
        compose.onNodeWithText("Tank research · Gems").assertDoesNotExist()
        compose.onNodeWithTag("tank-research").assertDoesNotExist()
        compose.onNodeWithText("Pause").assertDoesNotExist()
        val diagram=compose.onNodeWithTag("tank-diagram").getUnclippedBoundsInRoot()
        val preview=compose.onNodeWithTag("combat-preview").getUnclippedBoundsInRoot()
        assertTrue(diagram.right<preview.left)
        compose.onNodeWithText("Logbook").performClick()
        compose.onNodeWithText("Enemies").performClick()
        compose.onNodeWithTag("logbook-enemy-"+Bestiary.FANNER).performClick()
        compose.onNodeWithTag("combat-preview").assertIsDisplayed()
        compose.onNodeWithText("First encountered").assertIsDisplayed()
        compose.onNodeWithText("Logbook").performClick()
        assertArrayEquals(before,ledger.write())
    }
}
