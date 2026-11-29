package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w400dp-h850dp-port-night-420dpi")
class ArsenalPortraitTest {
    private fun discovered()=Ledger().also{l->
        val t=dev.david.tessel.core.stats.Tally()
        for(f in dev.david.tessel.core.content.TankEvolution.entries.filter{!it.secret})t.discover(f)
        t.discover(dev.david.tessel.core.content.TankEvolution.BASIC,IntArray(dev.david.tessel.core.content.Upgrades.count).also{it[dev.david.tessel.core.content.Upgrades.DAMAGE]=1})
        l.merge(t)
    }
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun portraitListUsesFullWidthRowsAndCardDetailsRemainReadable(){
        compose.setContent{TesselTheme{CardCollectionScreen(discovered(),onBack={})}}
        compose.onNodeWithText("Machine Gun").assertIsDisplayed()
        compose.onNodeWithText("Prism Railgun").assertDoesNotExist()
        val a=compose.onNodeWithText("Machine Gun").getUnclippedBoundsInRoot()
        val b=compose.onNodeWithText("Triplet").getUnclippedBoundsInRoot()
        assertTrue(b.top>a.bottom)
        compose.onNodeWithText("Cards").performClick()
        compose.onNodeWithText("Damage").performClick()
        compose.onNodeWithText("Run rank limit").assertIsDisplayed()
        compose.onNodeWithText("Logbook").performClick()
        compose.onNodeWithText("Cards").assertIsDisplayed()
    }
    @Test fun allTankDetailsUseDiagramAndAutomaticPreviewWithoutPlaybackButton(){
        compose.setContent{TesselTheme{CardCollectionScreen(discovered(),onBack={})}}
        compose.onNodeWithText("Machine Gun").performClick()
        compose.onNodeWithTag("tank-diagram").assertIsDisplayed()
        compose.onNodeWithText("Base HP").assertIsDisplayed()
        compose.onNodeWithText("Shot damage").assertIsDisplayed()
        compose.onNodeWithTag("combat-preview").assertIsDisplayed()
        compose.onNodeWithText("Pause").assertDoesNotExist()
        compose.onNodeWithText("Logbook").performClick()
        compose.onNodeWithText("Machine Gun").assertIsDisplayed()
    }
}
