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
class LogbookProfileTest {
    private fun discovered()=Ledger().also{l->
        val t=Tally()
        for(f in TankEvolution.entries.filter{!it.secret})t.discover(f)
        t.discover(TankEvolution.BASIC,IntArray(Upgrades.count).also{it[Upgrades.DAMAGE]=1})
        t.see(Bestiary.FANNER,9)
        l.merge(t)
    }
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    @Test fun populatedLandscapeInteractions(){
        org.junit.Assume.assumeTrue(System.getenv("TESSEL_LOGBOOK_PROFILE")=="1")
        val ledger=discovered()
        fun measure(name:String,body:()->Unit){
            val start=System.nanoTime()
            body();compose.waitForIdle()
            println("LOGBOOK $name "+(System.nanoTime()-start)/1_000_000.0)
        }
        measure("open"){compose.setContent{TesselTheme{CardCollectionScreen(ledger,onBack={})}}}
        repeat(4){
            measure("scroll"){ compose.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(3) }
            measure("scroll-back"){ compose.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(0) }
            measure("tank-detail"){compose.onNodeWithText("Machine Gun").performClick()}
            measure("demo-1000ms"){compose.mainClock.advanceTimeBy(1000)}
            measure("close"){compose.onNodeWithText("Logbook").performClick()}
            measure("cards-tab"){compose.onNodeWithText("Cards").performClick()}
            measure("tanks-tab"){compose.onNodeWithText("Tanks").performClick()}
        }
    }
}
