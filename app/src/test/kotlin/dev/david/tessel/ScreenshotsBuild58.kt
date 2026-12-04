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
    @Test fun firstVisitShowsEveryStarterAndItsUpgradePaths(){
        val l=Ledger().apply {grantTestCurrency(0,200)}
        var current by mutableStateOf(l.copy())
        compose.setContent{TesselTheme{TankSpecializationScreen(current,
            {f->l.checkoutTank(f).also{current=l.copy()}},{_,_->false},{})}}
        for(frame in TankEvolution.entries.filter{it.tier==1}){
            compose.onNodeWithContentDescription("Inspect ${frame.label}").assertIsDisplayed()
        }
        compose.onNodeWithContentDescription("Inspect Prism Railgun").assertDoesNotExist()
        capture("four-starters")
        compose.onNodeWithContentDescription("Inspect Rammer").performClick()
        compose.onNodeWithText("Unlock Rammer",substring=true).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Ring 1 · Ram damage").assertExists()
        capture("rammer-training")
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
    @Test fun muzzleEffectsStartAtTheSelectedBarrelAndFadeAway(){
        val view = dev.david.tessel.platform.game.Viewport().apply { preview(160,80,0f,0f,80f) }
        val art = dev.david.tessel.platform.game.FinishArt()
        val patterns = listOf(dev.david.tessel.platform.game.FinishArt.STANDARD_FLASH) +
                Workshop.items.indices.filter { Workshop.items[it].slot == FinishSlot.MUZZLE }
        for (index in patterns) {
            val effect = dev.david.tessel.platform.game.CosmeticBursts()
            val image = Bitmap.createBitmap(160,80,Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(image)
            fun occupied(tick: Int): List<Int> {
                image.eraseColor(android.graphics.Color.TRANSPARENT)
                effect.draw(canvas,art,view,tick)
                val pixels=IntArray(160*80)
                image.getPixels(pixels,0,160,0,0,160,80)
                return pixels.indices.filter { pixels[it] ushr 24 != 0 }
            }
            effect.add(index,8f,0f,10,90f)
            val first=occupied(10)
            Assert.assertTrue("Visible muzzle effect $index",first.size>8)
            Assert.assertTrue("Effect near muzzle $index",first.all { it%160 in 60..132 && it/160 in 0..79 })
            Assert.assertTrue("Expired muzzle effect $index",occupied(17).isEmpty())
            image.recycle()
        }
    }

    @Test fun flashMovesWithItsBarrelWhileHullStrafes(){
        val view=dev.david.tessel.platform.game.Viewport().apply{preview(240,150,0f,0f,160f)}
        val art=dev.david.tessel.platform.game.FinishArt()
        val bursts=dev.david.tessel.platform.game.CosmeticBursts()
        val mount=TankWeaponGeometry.projectileMounts(TankEvolution.TRIPLET)[0]
        bursts.barrel(dev.david.tessel.platform.game.FinishArt.STANDARD_FLASH,mount,10)
        val image=Bitmap.createBitmap(240,150,Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(image)
        fun firstPixelX(x:Float,aim:Float):Int{
            image.eraseColor(android.graphics.Color.TRANSPARENT)
            bursts.draw(canvas,art,view,11,x,0f,aim,0f)
            return (0 until image.width).first { col -> (0 until image.height).any { row -> image.getPixel(col,row) ushr 24 != 0 } }
        }
        val right=firstPixelX(0f,1f)
        Assert.assertEquals(30,firstPixelX(20f,1f)-right)
        Assert.assertTrue(firstPixelX(0f,-1f)<view.screenX(0f))
        Assert.assertTrue(right>view.screenX(0f))
        image.recycle()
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
            val node=compose.onNodeWithContentDescription("Ring $target · Bullet damage")
            node.performClick()
            compose.onNodeWithText("Reach level 10 with Basic",substring=true).assertExists()
            capture("ring-$target-locked")
            compose.runOnIdle{
                val run=java.util.UUID.randomUUID();check(l.campaign.begin(run))
                repeat(4){check(l.campaign.award(dev.david.tessel.core.stats.StageReceipt(run,it+1,f,40,0,0),0))}
                state=l.copy()
            }
            compose.onNodeWithText("Prestige · opens tier $target").performClick()
            compose.onNodeWithText("Prestige tank").performClick()
            compose.onNodeWithText("Bullet damage").assertExists()
            check(l.tankRings(f)==target)
            capture("ring-$target-open")
        }
    }

    @Test fun tankLevelsStayOnScreenWhileBuyingAndTraining(){
        val f=TankEvolution.BASIC
        val l=Ledger().apply{grantTestCurrency(0,200);check(checkoutTank(f))}
        val run=java.util.UUID(65,1)
        check(l.campaign.begin(run))
        check(l.campaign.award(dev.david.tessel.core.stats.StageReceipt(run,1,f,2,0,0),0))
        var state by mutableStateOf(l.copy())
        fun update(ok:Boolean):Boolean {check(ok);state=l.copy();return true}
        compose.setContent{TesselTheme{TankSpecializationScreen(state,{update(l.checkoutTank(it))},{t,id->update(l.buyTankResearch(t,id))},{},
            onLevelUp={update(l.buyTankLevel(it))},onTrain={t,id->update(l.trainTankRank(t,id))},
            onMastery={t,id->update(l.buyMasteryWithGate(t,id))},onLoadout={_,_->})}}
        compose.onNodeWithText("Level 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Inspect Basic").performClick()
        compose.onNodeWithText("2 / 6 XP · Prestige 0").assertIsDisplayed()
        compose.onNodeWithText("Bullet damage").assertDoesNotExist()
        val before=l.gems
        compose.onNodeWithText("Level up · 4 Gems").performClick()
        compose.onNodeWithText("Level 2").assertIsDisplayed()
        compose.onNodeWithText("0 / 8 XP · Prestige 0").assertIsDisplayed()
        compose.onNodeWithText("1 free upgrade").assertIsDisplayed()
        compose.runOnIdle{
            check(l.campaign.award(dev.david.tessel.core.stats.StageReceipt(run,2,f,3,0,0),0))
            state=l.copy()
        }
        compose.onNodeWithText("3 / 8 XP · Prestige 0").assertIsDisplayed()
        capture("tank-level-core")
        compose.onNodeWithContentDescription("Ring 1 · Bullet damage").performClick()
        compose.onNodeWithTag("buy-tank-stat-0").performScrollTo()
        compose.onNodeWithText("Level 2").assertIsDisplayed()
        compose.onNodeWithTag("buy-tank-stat-0").performScrollTo().performClick()
        Assert.assertEquals(before-4,l.gems)
        Assert.assertEquals(1,l.masteryRank(f,ExpansionEffect.POWER))
        capture("tank-level-stat")
        compose.onNodeWithContentDescription("Ring 2 · Bullet damage").performClick()
        compose.onNodeWithText("Level 2").assertIsDisplayed()
        compose.onNodeWithText("3 / 8 XP · Prestige 0").assertIsDisplayed()
    }

    @Test fun playerTasks(){
        val l=Ledger().apply{grantTestCurrency(5000,500);migrateGarage(0);merge(dev.david.tessel.core.stats.Tally().apply{discover(TankEvolution.TWIN)})}
        var state by mutableStateOf(l.copy())
        fun update(ok:Boolean):Boolean{check(ok);state=l.copy();return ok}
        var kits by mutableStateOf(emptyMap<TankEvolution,TankLoadout>())
        var screen by mutableIntStateOf(0)
        compose.setContent{TesselTheme{when(screen){
            0,1->key(screen){TankSpecializationScreen(state,{update(l.checkoutTank(it))},{f,id->update(l.buyTankResearch(f,id))},{},loadouts=kits,onLoadout={f,k->kits=kits+(f to k)},onPassives={},onUpgradeAll={q->update(l.upgradeTankStats(q.frame)==q)},onMastery={f,id->update(l.buyMasteryWithGate(f,id))})}
            else->WorkshopStore(Settings(),state,null,{ms->if(l.campaign.acceptWindow(Workshop.window(ms),Workshop.snapshot(l)))state=l.copy()},{false},{},clock={1000000000L},adState=AdState.OFF)
        }}}
        capture("radial-overview");compose.onNodeWithContentDescription("Inspect Basic").performClick();compose.onNodeWithText("Unlock Basic",substring=true).performClick()
        compose.onNodeWithContentDescription("Inspect Twin").performClick()
        compose.onNodeWithContentDescription("Inspect Twin").performClick()
        compose.onNodeWithText("Unlock Twin",substring=true).performClick();capture("twin-layer")
        compose.onNodeWithContentDescription("Ring 1 · Bullet damage").performClick()
        compose.onNodeWithTag("buy-tank-stat-0").performClick();capture("twin-next-rank")
        compose.onNodeWithContentDescription("Inspect Twin").performClick();compose.onNodeWithText("Alternating fire").performScrollTo().performClick();capture("twin-ability");compose.onNodeWithTag("upgrade-all").performClick();compose.waitUntil(20000){compose.onAllNodesWithText("Buy ranks").fetchSemanticsNodes().isNotEmpty()};capture("upgrade-all");compose.onNodeWithText("Close").performClick()
        compose.runOnIdle{screen=1};capture("basic-lineage")
        compose.runOnIdle{screen=2};capture("depot-stock");compose.onNodeWithText("Bodywork").performClick();capture("bodywork-sale")
        compose.onNodeWithText("Gold & Gems").performClick();capture("currency-packs")
        compose.onNodeWithText("Gems").performClick();capture("gem-packs-and-reward")
    }
}

@Config(sdk=[35],qualifiers="w640dp-h320dp-land-night-160dpi")
class ScreenshotsBuild58Compact:ScreenshotsBuild58()
