package dev.david.tessel.platform.game

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.balance.GameBalance.Playtest.Xp
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.platform.store.SoloSaves
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/** The menu commands in the order a player gives them, against the real game view and stores. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RunFlowTest {
    private lateinit var dir: File
    private lateinit var game: GameSurfaceView
    private lateinit var saves: SoloSaves
    private var relayRoom:RelayTestRoom?=null

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("tessel-flow").toFile()
        val context = ApplicationProvider.getApplicationContext<Context>()
        game = GameSurfaceView(context)
        saves = SoloSaves(dir)
        game.saves = saves
        game.ledger = LedgerStore(File(dir, "ledger.dat"))
    }

    @After
    fun tearDown() {
        relayRoom?.close()
        dir.deleteRecursively()
    }

    private fun waitFor(what: String, check: () -> Boolean) {
        val until = System.currentTimeMillis() + 5_000
        while (!check()) {
            if (System.currentTimeMillis() > until) throw AssertionError("timed out waiting for $what (mode ${game.mode.value})")
            Thread.sleep(10)
        }
    }

    private fun combatEvent(change:(dev.david.tessel.core.sim.World)->Unit){
        val cls=GameSurfaceView::class.java
        val worker=cls.getDeclaredField("handler").apply{isAccessible=true}.get(game) as android.os.Handler
        val world=cls.getDeclaredField("world").apply{isAccessible=true}.get(game) as dev.david.tessel.core.sim.World
        worker.post{
            change(world)
            cls.getDeclaredMethod("react",dev.david.tessel.core.sim.Events::class.java,Long::class.javaPrimitiveType).apply{isAccessible=true}.invoke(game,world.events,0L)
        }
    }

    private fun wipe():GameSurfaceView.DefeatChoice {
        combatEvent{world->
            world.players.hp[0]=0
            world.step(Array(dev.david.tessel.core.sim.MAX_PLAYERS){dev.david.tessel.core.sim.PlayerInput()})
        }
        waitFor("real defeat decision"){game.decision.value!=null}
        return game.decision.value!!
    }

    private fun startTeam(training:Boolean=false):GameSurfaceView {
        val guest=GameSurfaceView(ApplicationProvider.getApplicationContext<Context>())
        guest.ledger=LedgerStore(File(dir,"guest-ledger.dat"))
        val room=RelayTestRoom.open(game,guest)
        relayRoom=room
        val announced=java.util.concurrent.CountDownLatch(1)
        val decoder=dev.david.tessel.core.net.SnapshotPacket.Decoder()
        game.startCoopHost(object:dev.david.tessel.platform.net.HostLink{
            override fun send(player:Int,bytes:ByteArray,latest:Boolean):Boolean {
                check(dev.david.tessel.core.net.Wire.typeOf(bytes) in setOf(2,3,6,7,11,12,15))
                decoder.decode(bytes)?.let{buf->
                    val snapshot=dev.david.tessel.core.net.Snapshot()
                    dev.david.tessel.core.net.Protocol.readSnapshot(buf,snapshot)
                    if(snapshot.campaign?.kind==dev.david.tessel.core.net.CampaignMessage.BEGIN)announced.countDown()
                }
                if(room!=null)return room.host.send(player,bytes,latest)
                guest.deliver(0,bytes)
                return true
            }
        },Difficulty.NORMAL,2,choices=listOf(dev.david.tessel.core.net.LobbyChoice(preset=0),dev.david.tessel.core.net.LobbyChoice(preset=2)),trainingRoom=training)
        waitFor("host"){game.mode.value==Mode.PLAYING}
        guest.startCoopClient(object:dev.david.tessel.platform.net.Link{
            override fun send(bytes:ByteArray,latest:Boolean):Boolean {
                check(dev.david.tessel.core.net.Wire.typeOf(bytes) in setOf(4,5,6,13,14))
                if(room!=null)return room.guest.send(0,bytes,latest)
                game.deliver(1,bytes);return true
            }
        },1,2,training)
        assertTrue(announced.await(5,java.util.concurrent.TimeUnit.SECONDS))
        waitFor("guest received campaign"){guest.eligibility.value==(if(training)"Unranked test run · no XP or rewards" else "Host-confirmed campaign")}
        return guest
    }
    private fun teamWipe():Pair<GameSurfaceView,GameSurfaceView.DefeatChoice> {
        val guest=startTeam()
        combatEvent{world->
            world.players.hp.fill(0)
            world.step(Array(dev.david.tessel.core.sim.MAX_PLAYERS){dev.david.tessel.core.sim.PlayerInput()})
        }
        waitFor("both ad prompts"){game.decision.value!=null && guest.decision.value!=null}
        val choice=game.decision.value!!
        assertEquals(2,choice.teammates)
        assertEquals(choice.run,guest.decision.value!!.run)
        return guest to choice
    }

    @Test fun freshOfflineAbilityWaitsForANewTapAfterEachCooldown(){
        game.startRun(Difficulty.NORMAL)
        waitFor("offline battle"){game.mode.value==Mode.PLAYING}
        val commands=Array(dev.david.tessel.core.sim.MAX_PLAYERS){dev.david.tessel.core.sim.PlayerInput()}
        fun advance(ticks:Int):Pair<Int,Int>{
            val result=java.util.concurrent.CompletableFuture<Pair<Int,Int>>()
            combatEvent{w->
                w.spawning=false
                // Keep this empty encounter open past the normal 25-second shop transition.
                w.devAllBosses=true
                repeat(ticks){w.step(commands)}
                result.complete(w.players.techniqueActive[0] to w.players.techniqueCooldown[0])
            }
            return result.get(5,java.util.concurrent.TimeUnit.SECONDS)
        }
        assertEquals(0 to 0,advance(30))
        game.activateTechnique()
        val (active,recharge)=advance(0)
        assertTrue(active>0 && recharge>0)
        game.activateTechnique()
        assertEquals(0 to 2,advance(active+recharge-2))
        game.activateTechnique()
        assertEquals(0 to 0,advance(30))
        game.activateTechnique()
        assertEquals(active to recharge,advance(0))
    }

    @Test fun freshProfileKeepsIndependentWalletSettingsAndSavesAcrossSwitches(){
        val ctx=ApplicationProvider.getApplicationContext<Context>()
        val main=dev.david.tessel.platform.store.LocalProfile(ctx,false)
        val playtest=dev.david.tessel.platform.store.LocalProfile(ctx,true)
        assertFalse(main.directory==playtest.directory)
        main.settings.update{it.copy(tutorialSeen=true,devUnlocked=true,dev=it.dev.copy(infiniteGold=true))}
        val mainWallet=LedgerStore(File(main.directory,"ledger.dat"))
        mainWallet.grantTestCurrency(200,20)
        mainWallet.settle()
        val cp=dev.david.tessel.core.sim.World().capture()
        SoloSaves(main.directory).also{it.write(1,cp);it.settle()}
        assertTrue(SoloSaves(playtest.directory).saves.value.isEmpty())
        val fresh=LedgerStore(File(playtest.directory,"ledger.dat"))
        assertEquals(0,fresh.state.value.gold)
        assertFalse(playtest.settings.settings.value.dev.infiniteGold)
        fresh.grantTestCurrency(5,1)
        fresh.settle()
        assertEquals(200,LedgerStore(File(main.directory,"ledger.dat")).state.value.gold)
        assertEquals(5,LedgerStore(File(playtest.directory,"ledger.dat")).state.value.gold)
        assertTrue(SoloSaves(main.directory).saves.value.isNotEmpty())
    }

    @Test fun joinedTrainingUsesBothLoanedFramesAndLeavesBothLedgersEmpty(){
        val guest=startTeam(training=true)
        assertTrue(game.training.value && guest.training.value)
        val world=GameSurfaceView::class.java.getDeclaredField("world").apply{isAccessible=true}.get(game) as dev.david.tessel.core.sim.World
        assertEquals(5,world.stage)
        assertEquals(TankEvolution.ANNIHILATOR,world.players.evolution[0])
        assertEquals(TankEvolution.PRISM,world.players.evolution[1])
        assertTrue(world.players.techniqueRank(1)>0)
        assertEquals(0L,game.ledger!!.state.value.accountXp)
        assertEquals(0L,guest.ledger!!.state.value.accountXp)
        assertTrue(saves.saves.value.isEmpty())
    }

    @Test fun stage41GuestCanActivateFieldRepairThroughTheRoom(){
        val guest=startTeam()
        val repaired=java.util.concurrent.atomic.AtomicInteger()
        val worldField=GameSurfaceView::class.java.getDeclaredField("world").apply{isAccessible=true}
        val hostField=GameSurfaceView::class.java.getDeclaredField("host").apply{isAccessible=true}
        val clientField=GameSurfaceView::class.java.getDeclaredField("client").apply{isAccessible=true}
        val host=hostField.get(game) as dev.david.tessel.core.net.HostSession
        val client=clientField.get(guest) as dev.david.tessel.core.net.ClientSession
        val frame=TankEvolution.BASIC
        val e=dev.david.tessel.core.content.PassiveExpansion
        combatEvent{w->
            w.skipTo(41)
            val ids=setOf(e.root(0),e.root(e.frameId(frame)),dev.david.tessel.core.content.Techniques.rankId(frame,1))
            w.players.expansionProfiles[1]=dev.david.tessel.core.content.ExpansionProfile.fromOwned(ids,loadFlags={1})
            w.players.maxHp[1]=270;w.players.hp[1]=151
            w.spawning=false
            val idle=Array(dev.david.tessel.core.sim.MAX_PLAYERS){dev.david.tessel.core.sim.PlayerInput()}
            repeat(20){w.step(idle)}
            repeat(90){w.spawnEnemy(dev.david.tessel.core.content.Bestiary.DOT,140f+it*8,150f)}
            host.pump(System.nanoTime(),false,false)
        }
        try {
            waitFor("stage 41 hull"){client.latest?.hp?.get(1)==151}
            assertEquals(0,client.latest!!.techniqueCooldown[1])
            guest.activateTechnique()
            waitFor("host applied repair"){
                val w=worldField.get(game) as dev.david.tessel.core.sim.World
                repaired.set(w.players.hp[1]);repaired.get()>151
            }
            combatEvent{host.pump(System.nanoTime(),false,false)}
            waitFor("guest received repaired hull"){client.latest?.hp?.get(1)==repaired.get()}
            assertEquals(270,client.latest!!.maxHp[1])
            assertTrue(client.latest!!.techniqueCooldown[1]>0)
        }finally{guest.leaveRun();game.leaveRun()}
    }

    @Test fun bothRewardsResumeTheSameRunAndOneRewardCannotSpendEitherContinue(){
        val (guest,choice)=teamWipe()
        guest.decideContinue(guest.decision.value!!,true)
        waitFor("guest waiting"){guest.decision.value?.waiting==true}
        assertEquals(Mode.OVER,game.mode.value)
        assertTrue(!game.ledger!!.state.value.campaign.consumed(choice.run,1))
        game.decideContinue(choice,true)
        waitFor("both ready prompts"){game.decision.value?.readyPhase==true && guest.decision.value?.readyPhase==true}
        assertFalse(game.ledger!!.state.value.campaign.consumed(choice.run,0))
        game.decideContinue(choice,true) // stale ad callback
        guest.decideContinue(guest.decision.value!!,true)
        waitFor("guest ready"){guest.decision.value?.waiting==true}
        assertEquals(Mode.OVER,game.mode.value)
        game.decideContinue(game.decision.value!!,true)
        waitFor("both revived"){game.mode.value==Mode.PLAYING && guest.mode.value==Mode.PLAYING}
        val book=game.ledger!!.state.value.campaign
        assertTrue(book.consumed(choice.run,0) && book.consumed(choice.run,1))
        assertTrue(guest.ledger!!.state.value.campaign.consumed(choice.run,1))
    }

    @Test fun declinedTeamVoteEndsRunWithoutSpendingTheHostsReward(){
        val (guest,choice)=teamWipe()
        game.decideContinue(choice,true)
        waitFor("host waiting"){game.decision.value?.waiting==true}
        guest.decideContinue(guest.decision.value!!,false)
        waitFor("decision closed"){game.decision.value==null && guest.decision.value==null}
        assertEquals(Mode.OVER,game.mode.value)
        assertTrue(!game.ledger!!.state.value.campaign.consumed(choice.run,0))
    }

    @Test fun disconnectAfterGuestEarnsEndsVoteWithoutAHostOnlyRevive(){
        val (guest,choice)=teamWipe()
        guest.decideContinue(guest.decision.value!!,true)
        waitFor("reward acknowledged locally"){guest.decision.value?.waiting==true}
        game.linkLost(1)
        waitFor("disconnected vote closed"){game.decision.value==null}
        game.decideContinue(choice,true)
        assertEquals(Mode.OVER,game.mode.value)
        assertTrue(!game.ledger!!.state.value.campaign.consumed(choice.run,1))
    }

    @Test fun finishingTogetherCreditsHostAndGuestWithTheSameCampaignPayout() {
        val guest=startTeam()
        combatEvent { world ->
            world.skipTo(50)
            world.bossesDown=10
            world.win()
        }
        waitFor("host and guest victory rewards") {
            game.summary.value?.tankXp!=null && guest.summary.value?.tankXp!=null
        }
        for ((phone,file) in listOf(game to "ledger.dat", guest to "guest-ledger.dat")) {
            val result=requireNotNull(phone.summary.value)
            val account=LedgerStore(File(dir,file)).state.value
            assertTrue(result.won)
            assertEquals(312,result.researchEarned)
            assertEquals(12,result.gemsEarned)
            assertEquals(20,result.tankXp!!.earned)
            assertEquals(result.researchEarned,account.gold)
            assertEquals(result.gemsEarned,account.gems)
            assertEquals(1,account.totals.runs)
        }
    }

    @Test fun beatingTheCoreShowsTheSavedXpForTheFinalEvolution(){
        game.startRun(Difficulty.NORMAL)
        waitFor("ranked campaign"){game.mode.value==Mode.PLAYING}
        combatEvent{world->
            world.players.evolution[0]=TankEvolution.MACHINE
            world.win()
        }
        waitFor("victory reward"){game.summary.value?.tankXp!=null}
        val summary=game.summary.value!!
        assertTrue(summary.won)
        val xp=summary.tankXp!!
        assertEquals(TankEvolution.MACHINE,xp.frame)
        assertEquals(Xp.victoryFinish,xp.earned)
        assertEquals(xp.total,LedgerStore(File(dir,"ledger.dat")).state.value.campaign.experience(xp.frame))
    }

    @Test fun optionalContinueOnFirstInstallAndIsolatedWallet(){
        game.startRun(Difficulty.NORMAL);waitFor("ranked campaign"){game.mode.value==Mode.PLAYING}
        val ranked=wipe();assertTrue(ranked.canWatch)
        assertEquals(0,game.ledger!!.state.value.campaign.experience(TankEvolution.BASIC))
        game.decideContinue(ranked,false);waitFor("ranked result"){game.summary.value?.tankXp!=null}
        assertEquals(Xp.defeatFinish,game.summary.value!!.tankXp!!.earned)
        assertEquals(Xp.defeatFinish,game.ledger!!.state.value.campaign.experience(TankEvolution.BASIC))
        game.leaveRun();waitFor("home"){game.mode.value==Mode.HOME}
        val baseline=game.ledger!!.state.value.totals.runs
        game.ledger!!.setTestWallet(true,false)
        game.startRun(Difficulty.NORMAL);waitFor("unranked campaign"){game.mode.value==Mode.PLAYING}
        val sandbox=wipe();assertTrue(game.eligibility.value.startsWith("Unranked"))
        game.decideContinue(sandbox,true);waitFor("sandbox revival"){game.mode.value==Mode.PLAYING}
        assertEquals(baseline,game.ledger!!.state.value.totals.runs)
        assertTrue(!game.ledger!!.state.value.campaign.open(sandbox.run))
    }

    @Test
    fun saveAndQuitThenANewRunThenContinue() {
        game.startRun(Difficulty.NORMAL)
        waitFor("the run") { game.mode.value == Mode.PLAYING }
        waitFor("its slot") { saves.saves.value.size == 1 }

        game.pause()
        waitFor("pause") { game.mode.value == Mode.PAUSED }
        game.saveForLater()
        assertEquals(Mode.PAUSED,game.mode.value)
        game.resume()
        combatEvent{it.devOpenShop();it.events.add(dev.david.tessel.core.sim.Events.SHOP_OPEN,it.stage)}
        waitFor("shop"){game.mode.value==Mode.SHOP}
        game.saveForLater()
        waitFor("home") { game.mode.value == Mode.HOME }
        assertEquals(1, saves.saves.value.size)

        game.startRun(Difficulty.HARD)
        waitFor("a second run") { game.mode.value == Mode.PLAYING }
        waitFor("its slot") { saves.saves.value.size == 2 }
        assertEquals(setOf(1, 2), saves.saves.value.map { it.slot }.toSet())

        game.pause()
        waitFor("pause") { game.mode.value == Mode.PAUSED }
        game.abandonRun()
        waitFor("home") { game.mode.value == Mode.HOME }
        assertEquals(listOf(1), saves.saves.value.map { it.slot })

        game.continueRun(1)
        waitFor("the continued shop") { game.mode.value == Mode.SHOP }
    }

    @Test
    fun everySlotTakenStopsANewRunWithoutHarm() {
        for (i in 1..SoloSaves.SLOTS) {
            game.startRun(Difficulty.NORMAL)
            waitFor("run $i") { game.mode.value == Mode.PLAYING }
            waitFor("slot $i") { saves.saves.value.size == i }
            combatEvent{it.devOpenShop();it.events.add(dev.david.tessel.core.sim.Events.SHOP_OPEN,it.stage)}
            waitFor("shop"){game.mode.value==Mode.SHOP}
            game.saveForLater()
            waitFor("home") { game.mode.value == Mode.HOME }
        }
        assertEquals(-1, saves.free())
        game.startRun(Difficulty.NORMAL)
        Thread.sleep(200)
        assertEquals(Mode.HOME, game.mode.value)
        assertTrue(saves.saves.value.size == SoloSaves.SLOTS)
    }
}
