package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.*
import dev.david.tessel.ui.screens.*
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35],qualifiers="w914dp-h411dp-land-night-240dpi")
class ScreenshotsOrganic {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private fun shot(name:String){
        compose.mainClock.advanceTimeBy(150);compose.waitForIdle()
        val dir=File(System.getProperty("shots.dir"),"organic").apply{mkdirs()}
        File(dir,"$name.png").outputStream().use{compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    private fun click(name:String)=compose.onNodeWithText(name).performClick()
    private fun select(name:String){
        val actions=compose.onNodeWithTag("tank-specialization-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle{check(actions.first{it.label=="Inspect $name"}.action())}
    }
    private fun funded()=Ledger().apply{
        setTestWallet(true,true)
        record(RunEntry(1L,Difficulty.HARD,50,1400,200,120,1500,10,1,-1,false,1000,100,0,0,0,10,true))
    }
    @Test fun generalCycle(){
        val l=funded()
        var state by mutableStateOf(l.copy())
        fun update(b:Boolean):Boolean{if(b)state=l.copy();return b}
        compose.setContent{TesselTheme{GeneralPassiveTreeScreen(state,{update(l.buyResearch(it))},{update(l.buyLayer(it))},{update(l.buyRepeat(it))},{},
            onPrestige={update(l.prestige(null,it))},bulk={l.completeCycle(null).also{state=l.copy()}})}}
        click("Fit all");shot("01-general-core")
        compose.runOnIdle{
            for(s in SkillSector.entries)for(n in listOf(0,1,3,6,8))check(l.buyResearch(s.ordinal*9+n))
            for(t in GeneralTrack.entries.take(3)){check(l.buyLayer(t));repeat(4){check(l.buyRepeat(t))}}
            state=l.copy()
        }
        click("Fit all");shot("02-partial");click("Prestige");click("Show missing");shot("21-missing-nodes");click("Clear marks")
        compose.runOnIdle{
            for(t in GeneralTrack.entries){if(l.gates(t)==0)check(l.buyLayer(t));repeat(8-l.rank(t)){check(l.buyRepeat(t))}}
            state=l.copy()
        }
        click("Fit all");shot("03-full-band")
        compose.runOnIdle{
            repeat(60){for(n in SkillGraph.nodes)l.buyResearch(n.id)}
            for(t in GeneralTrack.entries){check(l.buyLayer(t));repeat(8){check(l.buyRepeat(t))}}
            state=l.copy()
        }
        click("Fit all");shot("04-advanced-cycle")
        click("Prestige");shot("13-eligibility");click("Review reset");shot("14-confirmation")
        click("Cancel");check(l.generalPrestige==0)
        click("Prestige");click("Review reset");click("Confirm reset");check(l.generalPrestige==1)
        click("Fit all");shot("15-post-prestige")
        click("Buy all");shot("19-dev-buy-all");click("Complete tree");click("Close")
        compose.runOnIdle{
            while(l.generalPrestige<B.Organic.prestigeCap){l.completeCycle(null);check(l.prestige(null,l.generalPrestige))}
            state=l.copy()
        }
        click("Prestige");shot("20-final-mastery")
    }
    @Test fun tankRegionsAndSharedResearch(){
        val l=Ledger()
        l.grantTestCurrency(0,B.Organic.coreGems+3*B.Organic.rootGems)
        var state by mutableStateOf(l.copy())
        fun update(b:Boolean):Boolean{if(b)state=l.copy();return b}
        compose.setContent{TesselTheme{TankSpecializationScreen(state,{update(l.unlockTank(it))},{f,id->update(l.buyTankResearch(f,id))},{},
            {update(l.buyTankCore())},{update(l.buyBridge(it))},{f,n->update(l.prestige(f,n))})}}
        select("Tank Research Core");shot("05-locked-core");click("Unlock core · "+B.Organic.coreGems);click("Fit all");shot("06-five-starters")
        select("Machine Gun");click("Unlock tank · "+B.Organic.rootGems);click("Fit all");shot("07-machine-descendants")
        select("Twin");click("Unlock tank · "+B.Organic.rootGems);click("Fit all");select("Triplet");click("Unlock tank · "+B.Organic.rootGems);click("Fit all")
        select("Barrel calibration");shot("10-bridge-locked")
        compose.runOnIdle{l.grantTestCurrency(0,20000);state=l.copy()}
        shot("11-bridge-available");click("Unlock · "+OrganicResearch.bridges.first().gems);shot("12-bridge-owned")
        compose.runOnIdle{
            val tally=Tally();TankEvolution.entries.forEach{tally.discover(it)};l.merge(tally)
            for(f in TankEvolution.entries)if(!l.ownsTank(f)){l.prepareAncestors(f);check(l.unlockTank(f))}
            for(f in listOf(TankEvolution.TWIN,TankEvolution.MACHINE,TankEvolution.OVERSEER)){
                val ranks=if(f==TankEvolution.TWIN)24 else 5
                for(e in TankMastery.effects)for(r in 1..ranks) {
                    if((r-1)%8==0)check(l.buyTankResearch(f,TankMastery.id(f,e,(r-1)/8+1,true)))
                    check(l.buyTankResearch(f,TankMastery.id(f,e,r)))
                }
                for(r in 1..ranks)check(l.buyTankResearch(f,Techniques.rankId(f,r)))
            }
            state=l.copy()
        }
        click("Fit all");shot("09-connected-tank-network")
        for(f in listOf(TankEvolution.TWIN,TankEvolution.MACHINE,TankEvolution.OVERSEER)){
            select(f.label);click("×");repeat(if(f==TankEvolution.TWIN)5 else 2){click("−")};shot("08-neighborhood-"+f.name.lowercase())
        }
        select("Twin");click("Prestige");shot("16-tank-prestige")
    }
    private fun assertLiveDemo() {
        val node=compose.onNodeWithTag("combat-preview")
        compose.waitForIdle()
        val first=node.captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(1050)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1200))
        compose.waitForIdle()
        val later=node.captureToImage().asAndroidBitmap()
        check(!first.sameAs(later)) { "A visible demonstration must advance its native pixels" }
    }
    @Test fun informationalLogbook(){
        val l=funded();val t=Tally();t.discover(TankEvolution.MACHINE);t.see(Bestiary.FANNER,6);l.merge(t)
        compose.setContent{TesselTheme{LogbookScreen(l,onBack={})}}
        shot("17-logbook");click("Machine Gun");assertLiveDemo();shot("18-tank-demo");click("Logbook");click("Enemies")
        compose.onNodeWithTag("logbook-enemy-"+Bestiary.FANNER).performClick();assertLiveDemo();shot("18-enemy-demo")
    }
}
