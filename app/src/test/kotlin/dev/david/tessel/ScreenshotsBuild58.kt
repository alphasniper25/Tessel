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
        val dir=File(System.getProperty("shots.dir"),"build58").apply{mkdirs()}
        val w=compose.activity.resources.configuration.screenWidthDp
        File(dir,"$name-$w.png").outputStream().use{compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun enemyAndBossAttackPixels(){
        val renderer=dev.david.tessel.platform.game.Renderer(1f,dev.david.tessel.design.Palette.Dark)
        val viewport=dev.david.tessel.platform.game.Viewport()
        for(type in listOf(Bestiary.FANNER,Bestiary.GYRE)){
            val sim=dev.david.tessel.core.sim.CodexDemo(TankEvolution.BASIC,type)
            val bitmap=Bitmap.createBitmap(640,320,Bitmap.Config.ARGB_8888)
            val dst=android.graphics.Canvas(bitmap)
            val stick=dev.david.tessel.platform.input.StickView()
            fun snapshot():IntArray{
                val w=sim.world
                viewport.preview(640,320,w.players.x[0]+65f,w.players.y[0])
                renderer.draw(dst,w,1f,viewport,dev.david.tessel.platform.game.Shards(),stick,stick,0,preview=true)
                return IntArray(640*320).also{bitmap.getPixels(it,0,640,0,0,640,320)}
            }
            val before=snapshot();sim.advance(70);val after=snapshot()
            Assert.assertTrue(before.indices.count{before[it]!=after[it]}>200)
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
        val bounds=TankEvolution.entries.map{compose.onNodeWithContentDescription("Inspect ${it.label}").getUnclippedBoundsInRoot()}
        val overlaps=bounds.indices.sumOf{i->(i+1 until bounds.size).count{j->
            val a=bounds[i];val b=bounds[j];a.left<b.right&&b.left<a.right&&a.top<b.bottom&&b.top<a.bottom
        }}
        Assert.assertEquals("Overlapping hulls at ${compose.activity.resources.configuration.screenWidthDp} dp",0,overlaps)
        capture("full-lineage")
        for(f in listOf(TankEvolution.BASIC,TankEvolution.MACHINE,TankEvolution.SNIPER,TankEvolution.OVERSEER,TankEvolution.RAMMER,TankEvolution.PRISM)){
            compose.onNodeWithText("Find tank").performClick()
            compose.onAllNodesWithText(f.label).onFirst().performScrollTo().performClick()
            compose.onNodeWithText(f.detail).assertExists()
            capture("frame-"+f.name.lowercase())
        }
        compose.runOnIdle{home=true};compose.onNodeWithText("News").performClick();capture("news")
    }
    @Test fun playerTasks(){
        val l=Ledger().apply{grantTestCurrency(5000,500);migrateGarage(0)}
        var state by mutableStateOf(l.copy())
        fun update(ok:Boolean):Boolean{check(ok);state=l.copy();return ok}
        var screen by mutableIntStateOf(0)
        compose.setContent{TesselTheme{when(screen){
            0,1->key(screen){TankSpecializationScreen(state,{update(l.unlockTank(it))},{f,id->update(l.buyTankResearch(f,id))},{},onCore={update(l.buyTankCore())},listFirst=screen==1,onPassives={})}
            else->WorkshopStore(Settings(),state,null,{ms->if(l.campaign.acceptWindow(Workshop.window(ms),Workshop.snapshot(l)))state=l.copy()},{},{},clock={1000000000L},adState=AdState.OFF)
        }}}
        capture("radial-overview");compose.onNodeWithText("Unlock core",substring=true).performClick()
        compose.onNodeWithContentDescription("Inspect Twin").performClick()
        compose.onNodeWithText("Unlock Twin",substring=true).performClick();capture("twin-layer")
        compose.onNodeWithText("Research ·",substring=true).performClick();capture("twin-next-rank")
        compose.onNodeWithText("Shot damage  ▾").performClick();compose.onNodeWithText("Ability").performClick();capture("twin-ability")
        compose.runOnIdle{screen=1};capture("list-overview")
        compose.runOnIdle{screen=2};capture("depot-stock")
        compose.onNodeWithText("Free Gold").performClick();capture("depot-sample-ad")
    }
}

@Config(sdk=[35],qualifiers="w640dp-h320dp-land-night-160dpi")
class ScreenshotsBuild58Compact:ScreenshotsBuild58()
