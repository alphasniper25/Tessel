package dev.david.tessel.platform.store

import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.balance.GameBalance.Playtest.Xp
import dev.david.tessel.core.stats.CampaignBook
import dev.david.tessel.core.stats.StageReceipt
import dev.david.tessel.core.stats.TankXpAward
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.sim.Cause
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.stats.RunEntry
import dev.david.tessel.core.stats.Tally
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StoresTest {
    @Test
    fun twoCheckoutsRacingAcrossClockRollbackBuyOnceAndSurviveRestart() {
        val file=File(dir,"shop-ledger")
        val store=LedgerStore(file)
        val workshop=dev.david.tessel.core.content.Workshop
        val now=4L*3600000*100
        store.migrateGarage(0)
        store.grantTestCurrency(20000,1000)
        assertTrue(store.tickShop(now))
        val before=store.state.value
        val quote=workshop.offers(before,workshop.window(now)).first { it.currency==dev.david.tessel.core.content.DepotCurrency.GOLD }
        val pool=java.util.concurrent.Executors.newFixedThreadPool(4)
        try {
            val attempts=(0 until 16).map { pool.submit<Boolean> { store.checkout(quote,now-3600000) } }
            assertEquals(1,attempts.count { it.get() })
        } finally { pool.shutdownNow() }
        val restored=LedgerStore(file).state.value
        assertTrue(workshop.owned(restored,quote.id))
        assertEquals(before.gold-quote.price,restored.gold)
        val stale=workshop.offers(restored,workshop.window(now)).first()
        assertFalse(store.checkout(stale,now+4L*3600000))
    }

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("tessel-stores").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun checkpoint(stage: Int, points: Int = 0) =
        Checkpoint(Difficulty.NORMAL, stage, stage * 3900, 1, true, 0).also { it.points[0] = points }

    private fun entry(score: Int, stage:Int=4, won:Boolean=false, left:Boolean=false) = RunEntry(
        endedAt = 1L, difficulty = Difficulty.NORMAL, stage = stage, seconds = 200, score = score, kills = 50, coins = 90, bosses = 0,
        players = 1, killedBy = Cause.touch(Bestiary.SLAB), left = left, damage = 400, shots = 300, hitsTaken = 3,
        downed = 0, revives = 0, upgrades = 4, won=won,
    )

    @Test
    fun aSavedRunTakesTheLowestFreeSlot() {
        val saves = SoloSaves(dir)
        assertEquals(1, saves.free())
        saves.write(1, checkpoint(2))
        saves.write(2, checkpoint(3))
        assertEquals(3, saves.free())
        saves.delete(1)
        assertEquals(1, saves.free())
    }

    @Test
    fun withEverySlotTakenThereIsNoneFree() {
        val saves = SoloSaves(dir)
        for (slot in 1..SoloSaves.SLOTS) saves.write(slot, checkpoint(slot))
        assertEquals(-1, saves.free())
        assertEquals(SoloSaves.SLOTS, saves.saves.value.size)
    }

    @Test
    fun theNewestSaveComesFirst() {
        val saves = SoloSaves(dir)
        saves.write(1, checkpoint(2), now = 1_000)
        saves.write(2, checkpoint(3), now = 3_000)
        saves.write(3, checkpoint(4), now = 2_000)
        assertEquals(listOf(2, 3, 1), saves.saves.value.map { it.slot })
        // Writing a slot again moves it to the front: that is how a run keeps itself current.
        saves.write(1, checkpoint(5), now = 9_000)
        assertEquals(1, saves.saves.value.first().slot)
        assertEquals(5, saves.get(1)!!.checkpoint.stage)
    }

    @Test
    fun savesComeBackAfterTheAppRestarts() {
        val first = SoloSaves(dir)
        first.write(2, checkpoint(6, points = 345), now = 5_000)
        first.write(4, checkpoint(9), now = 6_000)
        first.delete(4)
        first.settle()

        val second = SoloSaves(dir)
        assertEquals(listOf(2), second.saves.value.map { it.slot })
        val back = second.get(2)!!
        assertEquals(5_000L, back.savedAt)
        assertEquals(6, back.checkpoint.stage)
        assertEquals(345, back.checkpoint.points[0])
        assertNull(second.get(4))
    }

    @Test
    fun aDamagedSaveIsIgnoredNotFatal() {
        File(dir, "solo-1.save").writeBytes(byteArrayOf(1, 2, 3))
        File(dir, "solo-2.save").writeBytes(ByteArray(40) { 7 })
        val saves = SoloSaves(dir)
        assertTrue(saves.saves.value.isEmpty())
        assertEquals(1, saves.free())
    }

    @Test
    fun theLedgerComesBackAfterTheAppRestarts() {
        val file = File(dir, "ledger.dat")
        val first = LedgerStore(file)
        assertTrue(first.record(entry(900)))
        assertFalse(first.record(entry(100)))
        val tally = Tally()
        tally.defeat(Bestiary.DOT, 1)
        tally.slain(Bestiary.SLAB, 4)
        first.merge(tally)
        assertTrue(tally.isEmpty)
        first.settle()

        val second = LedgerStore(file)
        val l = second.state.value
        assertEquals(2, l.runs.size)
        assertEquals(900, l.bestOn(Difficulty.NORMAL)!!.score)
        assertEquals(1, l.defeated[Bestiary.DOT])
        assertEquals(1, l.killedYou[Bestiary.SLAB])
    }

    @Test
    fun theLedgerFlowFollowsEveryChange() {
        val store = LedgerStore(File(dir, "ledger.dat"))
        assertEquals(0, store.state.value.runs.size)
        store.record(entry(10))
        assertEquals(1, store.state.value.runs.size)
        store.erase()
        assertEquals(0, store.state.value.runs.size)
        assertNull(store.state.value.bestOn(Difficulty.NORMAL))
    }

    @Test
    fun aDamagedLedgerStartsEmpty() {
        val file = File(dir, "ledger.dat")
        file.writeBytes(byteArrayOf(9, 9, 9))
        val store = LedgerStore(file)
        assertNotNull(store.state.value)
        assertEquals(0, store.state.value.runs.size)
    }

    @Test
    fun confirmedBridgeRacesChargeOnceAndSurviveRestart() {
        val file = File(dir, "ledger.dat")
        val l = dev.david.tessel.core.stats.Ledger()
        val bridge = dev.david.tessel.core.content.OrganicResearch.bridges.first()
        l.grantTestCurrency(0, 100)
        check(l.buyTankCore() && l.unlockTank(bridge.a) && l.unlockTank(bridge.b))
        file.writeBytes(l.write())
        val store = LedgerStore(file)
        val callers = java.util.concurrent.Executors.newFixedThreadPool(4)
        try {
            val attempts = (1..8).map { java.util.concurrent.Callable { store.buyBridge(bridge.id) } }
            assertEquals(1, callers.invokeAll(attempts).count { it.get() })
        } finally {
            callers.shutdown()
        }
        val reopened = LedgerStore(file)
        assertTrue(reopened.state.value.ownsBridge(bridge))
        assertEquals(l.gems - bridge.gems, reopened.state.value.gems)
        assertFalse(reopened.buyBridge(bridge.id))
    }

    @Test
    fun interruptedWriteKeepsWalletAndOriginalFile() {
        val file = File(dir, "ledger.dat")
        val l = dev.david.tessel.core.stats.Ledger()
        l.grantTestCurrency(0, 10)
        val before = l.write()
        file.writeBytes(before)
        val store = LedgerStore(file)
        File(dir, "ledger.dat.new").mkdir()
        assertFalse(store.buyTankCore())
        assertFalse(store.state.value.tankCore)
        assertEquals(l.gems, store.state.value.gems)
        org.junit.Assert.assertArrayEquals(before, file.readBytes())
        File(dir, "ledger.dat.new").delete()
        assertTrue(store.buyTankCore())
        assertTrue(LedgerStore(file).state.value.tankCore)
    }

    @Test fun interruptedStageAutomaticallyRetriesAfterStorageRecovers(){
        val file=File(dir,"ledger.dat");val store=LedgerStore(file);val id=java.util.UUID(58,811)
        check(store.beginCampaign(id))
        val r=dev.david.tessel.core.stats.StageReceipt(id,1,dev.david.tessel.core.content.TankEvolution.TWIN,0,3,1,false)
        val obstruction=File(dir,"ledger.dat.new")
        check(obstruction.mkdir());assertFalse(store.grantStage(r,30));check(obstruction.delete())
        val timeout=System.nanoTime()+5_000_000_000L
        while(store.state.value.campaign.progress(dev.david.tessel.core.stats.TaskMetric.KILLS,true,30)==0L && System.nanoTime()<timeout)Thread.sleep(25)
        assertEquals(3L,LedgerStore(file).state.value.campaign.progress(dev.david.tessel.core.stats.TaskMetric.KILLS,true,30))
    }

    @Test fun levelAndFreeRankTransactionsAreAtomicAcrossRepeatedTapsAndDiskFailure(){
        val file=File(dir,"ledger.dat")
        val f=TankEvolution.BASIC
        val l=dev.david.tessel.core.stats.Ledger().apply{grantTestCurrency(0,50);check(checkoutTank(f))}
        file.writeBytes(l.write())
        val store=LedgerStore(file)
        val initial=l.gems
        val quote=l.tankLevelQuote(f)!!
        val failed=File(dir,"ledger.dat.new")
        assertTrue(failed.mkdir())
        assertFalse(store.buyTankLevel(quote))
        assertEquals(initial,store.state.value.gems)
        assertTrue(failed.delete())
        val callers=java.util.concurrent.Executors.newFixedThreadPool(3)
        try{
            fun race(action:()->Boolean)=callers.invokeAll(List(6){java.util.concurrent.Callable{action()}}).count{it.get()}
            assertEquals(1,race{store.buyTankLevel(quote)})
            val rank=dev.david.tessel.core.content.TankFitting.id(f,1)
            assertTrue(failed.mkdir())
            assertFalse(store.trainTankRank(f,rank))
            assertEquals(1,store.state.value.freeTankUpgrades(f))
            assertTrue(failed.delete())
            assertEquals(1,race{store.trainTankRank(f,rank)})
            val restored=LedgerStore(file).state.value
            assertEquals(initial-quote.gems,restored.gems)
            assertEquals(0,restored.freeTankUpgrades(f))
            assertEquals(2,CampaignBook.level(restored.campaign.experience(f)))
            assertTrue(rank in restored.expansions)
        }finally{callers.shutdownNow()}
    }

    @Test fun firstStageDefeatPaysOnceOnTheFinalTankEvenAfterRestart(){
        val file=File(dir,"ledger.dat")
        val run=java.util.UUID.randomUUID()
        val tank=TankEvolution.TWIN
        val store=LedgerStore(file)
        check(store.beginCampaign(run))
        check(store.freezeCampaign(run,1))
        assertEquals(0,LedgerStore(file).state.value.campaign.experience(tank))
        var shown:TankXpAward?=null
        store.finishCampaign(run,entry(2,stage=1),finalFrame=tank){_,xp->shown=xp}
        assertEquals(TankXpAward(tank,Xp.defeatFinish,Xp.defeatFinish),shown)
        val reopened=LedgerStore(file)
        reopened.finishCampaign(run,entry(2,stage=1),finalFrame=tank){_,_->error("duplicate result")}
        assertEquals(Xp.defeatFinish,reopened.state.value.campaign.experience(tank))
        assertEquals(0,reopened.state.value.campaign.experience(TankEvolution.BASIC))
    }

    @Test fun stageReceiptsAndVictoryCreditTheCorrectHullsAndRespectTheLevelCap(){
        val store=LedgerStore(File(dir,"ledger.dat"))
        val run=java.util.UUID.randomUUID()
        val tank=TankEvolution.MACHINE
        check(store.beginCampaign(run))
        check(store.grantStage(StageReceipt(run,1,TankEvolution.BASIC,3,1,0),30))
        val last=StageReceipt(run,50,tank,6,2,1)
        check(store.grantStage(last,30))
        var shown:TankXpAward?=null
        store.finishCampaign(run,entry(12,50,won=true),receipt=last,finalFrame=tank){_,xp->shown=xp}
        assertEquals(TankXpAward(tank,Xp.victoryFinish,6+Xp.victoryFinish),shown)
        assertEquals(3,store.state.value.campaign.experience(TankEvolution.BASIC))
        val next=java.util.UUID.randomUUID()
        check(store.beginCampaign(next))
        var stage=1
        val cap=CampaignBook.levels.last()
        while(store.state.value.campaign.experience(tank)<cap-1){
            val amount=minOf(Xp.maxPerStage,cap-1-store.state.value.campaign.experience(tank))
            check(store.grantStage(StageReceipt(next,stage++,tank,amount,1,0),30))
        }
        store.finishCampaign(next,entry(1),finalFrame=tank){_,xp->shown=xp}
        assertEquals(TankXpAward(tank,1,cap),shown)
        assertEquals(10,CampaignBook.level(shown!!.total))
    }

    @Test fun leavingOrFinishingAnUnrankedCampaignGivesNoFinishXp(){
        val store=LedgerStore(File(dir,"ledger.dat"))
        val frame=TankEvolution.BASIC
        for(i in 0..2){
            val id=java.util.UUID.randomUUID()
            check(store.beginCampaign(id))
            if(i==1)check(store.markUnranked(id))
            if(i==2)store.setTestWallet(false,true)
            store.finishCampaign(id,entry(1,left=i==0),finalFrame=frame){_,xp->assertNull(xp)}
        }
        assertEquals(0,store.state.value.campaign.experience(frame))
    }

    @Test fun terminalWriteFailureRetriesLostRunKillsAndShopClaims(){
        val file=File(dir,"ledger.dat")
        val store=LedgerStore(file);val run=java.util.UUID(58,171)
        check(store.beginCampaign(run))
        val r=dev.david.tessel.core.stats.StageReceipt(run,1,dev.david.tessel.core.content.TankEvolution.BASIC,0,10,1,false)
        val temp=File(dir,"ledger.dat.new")
        check(temp.mkdir())
        assertFalse(store.grantStage(r,30))
        assertFalse(store.finishCampaign(run,entry(3),receipt=r,finalFrame=r.frame))
        check(temp.delete())
        store.finishCampaign(run,entry(3),receipt=r,finalFrame=r.frame)
        val reopened=LedgerStore(file)
        assertTrue(reopened.state.value.campaign.completed(run))
        assertEquals(Xp.defeatFinish,reopened.state.value.campaign.experience(r.frame))
        assertEquals(1L,reopened.state.value.campaign.progress(dev.david.tessel.core.stats.TaskMetric.BOSSES,true,30))
        check(reopened.reserveShopAd(30,991))
        check(temp.mkdir());assertFalse(reopened.redeemShopAd(30,991));check(temp.delete())
        val retry=LedgerStore(file);val gold=retry.state.value.gold
        assertTrue(retry.redeemShopAd(30,991));assertEquals(gold+30,retry.state.value.gold)
        assertFalse(LedgerStore(file).redeemShopAd(30,991))
    }

    @Test
    fun futureOrOversizedLedgerIsPreservedBeforeReplacement() {
        val file = File(dir, "ledger.dat")
        val original = ByteArray(dev.david.tessel.core.stats.Ledger.MAX_FILE_BYTES + 1) { 17 }
        file.writeBytes(original)
        val store = LedgerStore(file)
        store.record(entry(45))
        store.settle()
        val backup = dir.listFiles()!!.single { it.name.startsWith("ledger-unreadable-") }
        org.junit.Assert.assertArrayEquals(original, backup.readBytes())
        assertEquals(45, LedgerStore(file).state.value.bestOn(Difficulty.NORMAL)!!.score)
    }
}
