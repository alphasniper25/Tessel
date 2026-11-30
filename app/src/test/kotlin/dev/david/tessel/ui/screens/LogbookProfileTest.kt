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
            fun changes()=androidx.compose.runtime.Recomposer.runningRecomposers.value.sumOf{it.changeCount}
            val mx=java.lang.management.ManagementFactory.getThreadMXBean()
            val cpu=mx.currentThreadCpuTime
            val compositions=changes()
            val start=System.nanoTime()
            body();compose.waitForIdle()
            println("LOGBOOK $name "+(System.nanoTime()-start)/1_000_000.0)
            println("PROFILE $name cpu-ms="+(mx.currentThreadCpuTime-cpu)/1_000_000.0+" composition-batches="+(changes()-compositions))
        }
        measure("open"){compose.setContent{TesselTheme{CardCollectionScreen(ledger,onBack={})}}}
        repeat(4){
            measure("scroll"){ compose.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(3) }
            measure("scroll-back"){ compose.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(0) }
            measure("filter"){compose.onNodeWithText("Drone").performClick()}
            measure("unfilter"){compose.onNodeWithText("All",useUnmergedTree=true).performClick()}
            measure("tank-detail"){compose.onNodeWithText("Machine Gun").performClick()}
            measure("demo-1000ms"){compose.mainClock.advanceTimeBy(1000)}
            measure("close"){compose.onNodeWithText("Logbook").performClick()}
            measure("cards-tab"){compose.onNodeWithText("Cards").performClick()}
            measure("tanks-tab"){compose.onNodeWithText("Tanks").performClick()}
        }
    }

    @Test fun selectedEnemyAndRetainedHeap(){
        org.junit.Assume.assumeTrue(System.getenv("TESSEL_LOGBOOK_PROFILE")=="1")
        compose.setContent { TesselTheme { CardCollectionScreen(discovered(),onBack={}) } }
        fun heap():Long {
            compose.waitForIdle()
            System.gc()
            Thread.sleep(60)
            val runtime=Runtime.getRuntime()
            return runtime.totalMemory()-runtime.freeMemory()
        }
        compose.onNodeWithText("Enemies").performClick()
        repeat(4){
            val list=heap()
            compose.onNodeWithTag("logbook-enemy-"+Bestiary.FANNER).performClick()
            compose.onNodeWithTag("combat-preview").assertIsDisplayed()
            val detail=heap()
            val start=System.nanoTime()
            compose.mainClock.advanceTimeBy(1000)
            compose.waitForIdle()
            println("ENEMY demo-ms="+(System.nanoTime()-start)/1_000_000.0+" heap-delta="+(detail-list))
            compose.onNodeWithText("Logbook").performClick()
        }
    }
}
