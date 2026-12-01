package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.ads.AdState
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.screens.*
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35],qualifiers="w914dp-h411dp-land-night-240dpi")
open class ScreenshotsBuild58 {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    fun capture(name:String){
        compose.waitForIdle()
        val dir=File(System.getProperty("shots.dir"),"build60").apply{mkdirs()}
        val w=compose.activity.resources.configuration.screenWidthDp
        File(dir,"$name-$w.png").outputStream().use{compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun enemyAndBossAttackPixels(){
        val renderer=dev.david.tessel.platform.game.Renderer(1f,dev.david.tessel.design.Palette.Dark)
        val viewport=dev.david.tessel.platform.game.Viewport()
        val demos=sequence {
            for(type in 0 until Bestiary.size)yield(Bestiary.of(type).name to dev.david.tessel.core.sim.CodexDemo(TankEvolution.BASIC,type))
            for(frame in TankEvolution.entries)yield(frame.label to dev.david.tessel.core.sim.CodexDemo(frame))
            for(id in 0 until Upgrades.count){
                val frame=TankEvolution.entries.firstOrNull{Upgrades.offered(id,it)}?:TankEvolution.BASIC
                yield(Upgrades.of(id).name to dev.david.tessel.core.sim.CodexDemo(frame,upgrade=id))
            }
        }
        for((label,sim) in demos){
            val bitmap=Bitmap.createBitmap(640,320,Bitmap.Config.ARGB_8888)
            val dst=android.graphics.Canvas(bitmap)
            val stick=dev.david.tessel.platform.input.StickView()
            fun snapshot():IntArray{
                val w=sim.world
                viewport.preview(640,320,w.players.x[0]+65f,w.players.y[0])
                renderer.draw(dst,w,1f,viewport,dev.david.tessel.platform.game.Shards(),stick,stick,0,preview=true)
                return IntArray(640*320).also{bitmap.getPixels(it,0,640,0,0,640,320)}
            }
            val before=snapshot();repeat(14){sim.advance(5)};val after=snapshot()
            Assert.assertTrue("$label has a static preview",before.indices.count{before[it]!=after[it]}>200)
            bitmap.recycle()
        }
    }
    @Test fun researchFamiliesAndNews(){
        val l=Ledger().apply{
            setTestWallet(false,true);check(buyTankCore())
            for(f in TankEvolution.entries){
                merge(dev.david.tessel.core.stats.Tally().apply{discover(f)})
                check(unlockTank(f))
            }
            setTestWallet(false,false)
        }
        var home by mutableStateOf(false)
        compose.setContent{TesselTheme{if(home)HomeScreen(Settings(),l,{},{},{},{})
            else TankSpecializationScreen(l,{false},{_,_->false},{})}}
        compose.onNodeWithContentDescription("Inspect Basic").assertIsDisplayed()
        val discs=compose.onAllNodes(hasContentDescription("Inspect ",substring=true) or hasContentDescription("Ring ",substring=true)).fetchSemanticsNodes().map{it.boundsInRoot}
        Assert.assertTrue(discs.size>5)
        for(i in discs.indices){
            val a=discs[i]
            Assert.assertEquals(a.width,a.height,1.5f)
            for(b in discs.drop(i+1)){
                val distance=(a.center-b.center).getDistance()
                Assert.assertTrue("Touching circles $a and $b",distance>(a.width+b.width)/2)
            }
        }
        capture("root-neighbors")
        for(f in listOf(TankEvolution.MACHINE,TankEvolution.MINIGUN,TankEvolution.GATLING,TankEvolution.MINIGUN,TankEvolution.MACHINE,TankEvolution.BASIC,TankEvolution.SNIPER,TankEvolution.OVERSEER)){
            compose.onNodeWithContentDescription("Inspect ${f.label}").performClick()
            compose.onNodeWithText(f.label).assertExists()
            if(f.parent>=0)compose.onNodeWithContentDescription("Inspect ${TankEvolution.fromId(f.parent).label}").assertIsDisplayed()
            capture("frame-"+f.name.lowercase())
        }
        compose.runOnIdle{home=true};compose.onNodeWithText("News").performClick();capture("news")
    }
    @Test fun tankPrestigeOpensTheNextVisibleRing(){
        val f=TankEvolution.BASIC
        val l=Ledger().apply{grantTestCurrency(0,1000);check(buyTankCore());check(unlockTank(f))}
        var state by mutableStateOf(l.copy())
        compose.setContent{TesselTheme{TankSpecializationScreen(state,{false},{_,_->false},{},
            onPrestige={frame,expected->l.prestige(frame,expected).also{state=l.copy()}})}}
        for(target in 2..3){
            val node=compose.onNodeWithContentDescription("Ring $target · Shot damage")
            node.performClick()
            compose.onNodeWithText("Reach level 10 with Basic",substring=true).assertExists()
            capture("ring-$target-locked")
            compose.runOnIdle{
                val run=java.util.UUID.randomUUID();check(l.campaign.begin(run))
                repeat(4){check(l.campaign.award(dev.david.tessel.core.stats.StageReceipt(run,it+1,f,40,0,0),0))}
                state=l.copy()
            }
            compose.onNodeWithText("Prestige · opens ring $target").performClick()
            compose.onNodeWithText("Review reset").performClick()
            compose.onNodeWithText("Confirm reset").performClick()
            compose.onNodeWithText("Ring $target · Ranks",substring=true).assertExists()
            check(l.tankRings(f)==target)
            capture("ring-$target-open")
        }
    }

    @Test fun playerTasks(){
        val l=Ledger().apply{grantTestCurrency(5000,500);migrateGarage(0);merge(dev.david.tessel.core.stats.Tally().apply{discover(TankEvolution.TWIN)})}
        var state by mutableStateOf(l.copy())
        fun update(ok:Boolean):Boolean{check(ok);state=l.copy();return ok}
        var screen by mutableIntStateOf(0)
        compose.setContent{TesselTheme{when(screen){
            0,1->key(screen){TankSpecializationScreen(state,{update(l.unlockTank(it))},{f,id->update(l.buyTankResearch(f,id))},{},onCore={update(l.buyTankCore())},onPassives={},onMastery={f,id->update(l.buyMasteryWithGate(f,id))})}
            else->WorkshopStore(Settings(),state,null,{ms->if(l.campaign.acceptWindow(Workshop.window(ms),Workshop.snapshot(l)))state=l.copy()},{},{},clock={1000000000L},adState=AdState.OFF)
        }}}
        capture("radial-overview");compose.onNodeWithContentDescription("Inspect Basic").performClick();compose.onNodeWithText("Unlock core",substring=true).performClick()
        compose.onNodeWithContentDescription("Inspect Twin").performClick()
        compose.onNodeWithContentDescription("Inspect Twin").performClick()
        compose.onNodeWithText("Unlock Twin",substring=true).performClick();capture("twin-layer")
        compose.onNodeWithContentDescription("Ring 1 · Shot damage").performClick()
        compose.onNodeWithText("Buy rank 1",substring=true).performClick();capture("twin-next-rank")
        compose.onNodeWithContentDescription("Inspect Twin").performClick();capture("twin-ability")
        compose.runOnIdle{screen=1};capture("basic-lineage")
        compose.runOnIdle{screen=2};capture("depot-stock")
        compose.onNodeWithText("Free Gold").performClick();capture("depot-sample-ad")
    }
}

@Config(sdk=[35],qualifiers="w640dp-h320dp-land-night-160dpi")
class ScreenshotsBuild58Compact:ScreenshotsBuild58()
