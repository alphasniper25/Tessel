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
        waitFor("the continued run") { game.mode.value == Mode.PLAYING }
    }

    @Test
    fun everySlotTakenStopsANewRunWithoutHarm() {
        for (i in 1..SoloSaves.SLOTS) {
            game.startRun(Difficulty.NORMAL)
            waitFor("run $i") { game.mode.value == Mode.PLAYING }
            waitFor("slot $i") { saves.saves.value.size == i }
            game.pause()
            waitFor("pause") { game.mode.value == Mode.PAUSED }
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
