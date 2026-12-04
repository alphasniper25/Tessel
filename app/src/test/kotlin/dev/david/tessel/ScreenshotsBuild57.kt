package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.stats.*
import dev.david.tessel.platform.ads.AdState
import dev.david.tessel.platform.game.GameSurfaceView.DefeatChoice
import dev.david.tessel.platform.store.*
import dev.david.tessel.ui.screens.*
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35],qualifiers="w914dp-h411dp-land-night-240dpi")
open class ScreenshotsBuild57 {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val width get()=compose.activity.resources.configuration.screenWidthDp
    private fun capture(name:String,node:SemanticsNodeInteraction=compose.onRoot()){
        compose.mainClock.advanceTimeBy(100);compose.waitForIdle()
        val dir=File(System.getProperty("shots.dir"),"build57").apply{mkdirs()}
        File(dir,"$name-$width.png").outputStream().use{node.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    private fun click(text:String)=compose.onNodeWithText(text).performClick()
    @Test fun account(){
        val ledger=Ledger();val id=UUID(5,6);ledger.campaign.begin(id)
        for(i in 1..22)ledger.campaign.award(StageReceipt(id,i,TankEvolution.TWIN,12,16,1),30)
        ledger.grantTestCurrency(2000,20);ledger.migrateGarage(0)
        ledger.checkout(Workshop.quote(100)!!,0)
        var l by mutableStateOf(ledger.copy());var settings by mutableStateOf(Settings())
        var windowTime by mutableLongStateOf(1000L*4*3600*1000)
        var screen by mutableIntStateOf(0)
        compose.setContent { TesselTheme {
            when(screen){
                0->HomeScreen(settings,l,{},{},{},{},onGarage={screen=1},onRewards={screen=2})
                1->GarageScreen(settings,l,{settings=it(settings)},{screen=0},equipFinish={ledger.campaign.equip(0,it-100);l=ledger.copy()})
                2->RewardsScreen(l,30,0,{ledger.claimDaily(30);l=ledger.copy()},{m,b,x->ledger.claimTask(m,b,30,x);l=ledger.copy()},{screen=0})
                else->WorkshopStore(settings,l,null,{ms->if(ledger.campaign.acceptWindow(Workshop.window(ms),Workshop.snapshot(ledger)))l=ledger.copy()},{q->ledger.checkout(q,Workshop.window(System.currentTimeMillis()));l=ledger.copy()},{screen=0},clock={windowTime})
            }
        }}
        capture("home");compose.runOnIdle{screen=1}
        compose.onNodeWithContentDescription("Ice piping").assertDoesNotExist()
        compose.onNodeWithTag("garage-grid").performScrollToKey(Workshop.FIRST)
        compose.onNodeWithTag("equip-"+Workshop.FIRST).performClick()
        check(ledger.campaign.selected(FinishSlot.TRIM.ordinal)==0)
        capture("garage-equipped")
        click("Home");click("Rewards");capture("rewards-daily");click("Tasks");capture("rewards-tasks")
        compose.onAllNodesWithText("Claim")[0].performClick();capture("reward-claimed")
        click("Milestones");capture("rewards-milestones")
        compose.runOnIdle{screen=3};capture("shop-window");compose.runOnIdle{windowTime+=4*3600*1000};compose.mainClock.advanceTimeBy(1200);capture("shop-next-window");click("Gold & Gems");capture("currency-packs")
    }
    @Test fun crewAndDefeat(){
        val a=compose.activity;val dir=File(a.cacheDir,"shot-runs-$width")
        val store=CoopSave(dir);val people=LocalPlayers(a.getSharedPreferences("shot-people",0))
        for((i,name) in listOf("Amber Kestrel","Copper Finch").withIndex()){
            val cp=Checkpoint(Difficulty.NORMAL,4+i,5000,2,true,0).apply{names[0]="Pilot";names[1]="Alex";ids[1]=(i+1).toLong()}
            store.begin(name,if(i==0)"Local" else "Online");store.write(cp)
            val key=people.key(cp.ids[1],"",1);people.met(key,"Alex");if(i==0)people.save(key,"Flight lead")
        }
        var screen by mutableIntStateOf(0);var ad by mutableStateOf(AdState.READY)
        var choice by mutableStateOf(DefeatChoice(UUID(1,2),1,true))
        compose.setContent{TesselTheme{when(screen){
            0->CrewLibrary(store,people,"Gold Comet",{},true,true,{}, {})
            else->ContinuePanel(choice,ad,{choice=choice.copy(waiting=true)},{},{})
        }}}
        capture("crew-log");compose.onAllNodesWithText("Rename")[0].performClick();capture("crew-rename")
        click("Friends");capture("crew-friends");click("Recent");capture("crew-recent")
        compose.runOnIdle{screen=1};capture("continue-opt-in")
        compose.runOnIdle{ad=AdState.UNAVAILABLE};capture("continue-unavailable")
        compose.runOnIdle{ad=AdState.READY};click(AdState.READY.label);capture("continue-wait")
    }
    @Test fun resumedEncounterAndActualEffects(){
        val w=dev.david.tessel.core.sim.World(seed=57)
        w.reset(2,57);w.spawning=false
        val renderer=dev.david.tessel.platform.game.Renderer(1.5f,dev.david.tessel.design.Palette.Dark)
        val view=dev.david.tessel.platform.game.Viewport()
        val ledger=Ledger();ledger.grantTestCurrency(10000,50)
        for(slot in FinishSlot.entries){
            val item=Workshop.items.first{it.slot==slot}
            ledger.checkout(Workshop.quote(item.id)!!,0);ledger.campaign.equip(slot.ordinal,item.id-Workshop.FIRST)
        }
        for(slot in FinishSlot.entries)w.players.finishes[1][slot.ordinal]=ledger.campaign.selected(slot.ordinal)
        val x=w.players.x[1];val y=w.players.y[1]
        for(i in 0..6)w.spawnEnemy(Bestiary.DOT,x+100+i*35,y-60+i*23)
        w.players.hp.fill(0)
        w.step(Array(dev.david.tessel.core.sim.MAX_PLAYERS){dev.david.tessel.core.sim.PlayerInput()})
        check(!w.resumeAfterWipe(2));check(w.resumeAfterWipe(3));check(w.players.hp[0]>0)
        val bitmap=Bitmap.createBitmap(960,480,Bitmap.Config.ARGB_8888)
        view.follow(960,480,1.4f,x,y)
        renderer.cosmeticEvent(FinishSlot.MUZZLE,x+40,y,w.tick,1,w.players.finishes[1][4])
        renderer.cosmeticEvent(FinishSlot.HIT,x+90,y-20,w.tick,1,w.players.finishes[1][5])
        renderer.draw(android.graphics.Canvas(bitmap),w,1f,view,dev.david.tessel.platform.game.Shards(),
            dev.david.tessel.platform.input.StickView(),dev.david.tessel.platform.input.StickView(),1)
        val dir=File(System.getProperty("shots.dir"),"build57").apply{mkdirs()}
        File(dir,"earned-seat-battle-$width.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        bitmap.recycle()
    }
    @Test fun namedRoomAndInvitation(){
        val game=dev.david.tessel.platform.game.GameSurfaceView(compose.activity)
        val lobby=dev.david.tessel.platform.net.CoopLobby(compose.activity,game)
        lobby.roomName="Amber Kestrel"
        val picks=dev.david.tessel.core.net.LobbyStatus(1,0,listOf(
            dev.david.tessel.core.net.LobbyChoice(character=CharacterDef.VANGUARD),
            dev.david.tessel.core.net.LobbyChoice(character=CharacterDef.RAM)))
        var state by mutableStateOf(dev.david.tessel.platform.net.LobbyState.Hosting("abc234abc234",listOf("Flight lead"),accessPin="004176",readiness=picks))
        compose.setContent{TesselTheme{LobbyScreen(lobby,state,null,Settings(),{},serverProbe={it(false,"Offline fixture")})}}
        compose.onNodeWithText("Tap phones to join").assertIsDisplayed()
        compose.onNodeWithText("004176").assertDoesNotExist()
        capture("named-room-invite")
        compose.onNodeWithText("Show join code").performClick()
        compose.onNodeWithText("004176").assertIsDisplayed()
        compose.runOnIdle{state=state.copy(resume=dev.david.tessel.platform.net.Resume(7,Difficulty.NORMAL,listOf("Flight lead"),listOf(true)))}
        capture("resume-room")
    }
    @Test fun tankLevels(){
        val ledger=Ledger();val tank=TankEvolution.TWIN
        ledger.grantTestCurrency(0,10000);ledger.buyTankCore();ledger.unlockTank(tank)
        val id=UUID(3,4);ledger.campaign.begin(id)
        for(i in 1..3)ledger.campaign.award(StageReceipt(id,i,tank,48,2,0),0)
        var l by mutableStateOf(ledger.copy())
        compose.setContent{TesselTheme{HistoricalTankScreen(l,{false},{_,_->false},{},onPrestige={f,n->ledger.prestige(f,n).also{l=ledger.copy()}})}}
        val inspect=compose.onNodeWithTag("tank-specialization-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle{check(inspect.first{it.label=="Inspect Twin"}.action())}
        capture("root-level9");click("Compare stats");capture("root-live-stats");click("Overview")
        compose.runOnIdle{ledger.campaign.award(StageReceipt(id,4,tank,10,2,0),0);l=ledger.copy()}
        capture("root-level10");click("Prestige")
        capture("tank-reset-confirm",compose.onNodeWithTag("prestige-preview"));click("Prestige tank");capture("root-after-reset")
    }
}

@Config(sdk=[35],qualifiers="w640dp-h320dp-land-night-240dpi")
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotsBuild57Short : ScreenshotsBuild57()
