package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance.Playtest.Xp
import dev.david.tessel.core.net.*
import dev.david.tessel.core.sim.*
import dev.david.tessel.core.stats.*
import dev.david.tessel.platform.ads.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.nio.ByteBuffer

class Build57CampaignTest{
    private val id=UUID(1234,5678)
    private val twin=TankEvolution.TWIN

    @Test fun roundTripAcrossFramesAndLevelBoundary(){
        val l=Ledger(); l.grantTestCurrency(0,10000);check(l.buyTankCore());check(l.unlockTank(twin))
        val book=l.campaign;check(book.begin(id))
        for((i,points) in listOf(48,48,48,9).withIndex()){
            val r=StageReceipt(id,i+1,twin,points,3,0)
            check(book.award(r,33));assertFalse(book.award(r,33))
        }
        assertEquals(9,CampaignBook.level(book.experience(twin)));assertFalse(l.prestigeEligible(twin))
        check(book.award(StageReceipt(id,5,TankEvolution.MACHINE,12,2,1),33))
        val restored=Ledger.read(l.write())!!
        check(restored.campaign.award(StageReceipt(id,6,twin,1,0,0),33));assertTrue(restored.prestigeEligible(twin))
        assertFalse(restored.prestige(twin,1));assertTrue(restored.prestige(twin,0))
        assertEquals(12,restored.campaign.experience(TankEvolution.MACHINE));assertEquals(0,restored.campaign.experience(twin))
        assertEquals(1,restored.level(twin));assertTrue(restored.ownsTank(twin))
    }
    @Test fun awardClaimResetRollbackAndRepeatedMilestones(){
        val l=Ledger();val b=l.campaign;check(b.begin(id))
        for(i in 1..40)check(b.award(StageReceipt(id,i,twin,1,15,1),30))
        val start=l.gold
        val m=TaskMetric.STAGES
        assertTrue(l.claimTask(m,false,30,0));assertFalse(l.claimTask(m,false,30,0))
        assertTrue(l.claimTask(m,true,30,0));assertFalse(l.claimTask(m,true,30,0));assertTrue(l.claimTask(m,true,30,1))
        val changed=Ledger.read(l.write())!!.clearedHistory()
        assertEquals(start+CampaignBook.prize(m,false).gold+2*CampaignBook.prize(m,true).gold,changed.gold)
        assertFalse(changed.claimTask(m,false,29,0));assertEquals(0L,changed.campaign.progress(m,false,31))
        assertEquals(40,changed.campaign.experience(twin))
    }
    @Test fun seatParticipationIgnoresIdleDisconnectedAndOtherFrames(){
        val w=World(seed=5);w.reset(3,5);val inputs=Array(MAX_PLAYERS){PlayerInput()}
        inputs[1].moveX=1f;inputs[2].moveX=1f
        val p=CampaignProgress();repeat(Xp.ticksPerPoint*2){p.step(w,inputs,false,4)}
        assertNull(p.receipt(w,id,0));assertNull(p.receipt(w,id,2));assertEquals(2,p.receipt(w,id,1)!!.xp)
        w.players.evolution[1]=twin
        repeat(Xp.ticksPerPoint){p.step(w,inputs,false,0)}
        assertEquals(twin,p.receipt(w,id,1)!!.frame);assertEquals(TankEvolution.BASIC,p.receipt(w,id,2)!!.frame)
    }
    @Test fun eightSeatsOldAndMalformedWire(){
        val w=World(seed=9);w.reset(8,9)
        val cp=w.capture();val old=cp.write();cp.campaignId=id
        assertEquals(old.size+19,cp.write().size);val round=Checkpoint.read(cp.write())!!
        assertEquals(id,round.campaignId);round.campaignId=null;assertArrayEquals(old,round.write())
        for(p in 0 until 8){
            val r=CampaignMessage(CampaignMessage.RECEIPT,id,22,p,4,9,twin.ordinal,150,2)
            assertEquals(r,CampaignMessage.read(r.bytes()));assertNull(CampaignMessage.read(r.bytes().dropLast(1).toByteArray()))
        }
        assertNull(CampaignMessage.read(CampaignMessage(55,id).bytes()))
    }
    @Test fun continuationCannotReplayCheckpointAndRemoteTestIsUnranked(){
        val b=CampaignBook();assertTrue(b.begin(id));assertTrue(b.freeze(id,4))
        assertFalse(b.resumable(id,3,true));assertFalse(b.resumable(id,4,false));assertTrue(b.consume(id,2));assertFalse(b.consume(id,2))
        b.markUnranked(id);val round=b.copy();assertTrue(round.unranked(id));assertTrue(round.consumed(id,2))
        assertFalse(round.award(StageReceipt(id,4,twin,2,1,0),22));assertTrue(round.markEnded(id));assertFalse(round.markEnded(id));assertFalse(round.consume(id,0))
    }
    @Test fun fullJournalIsFixedSizeAndPreservesActiveRun(){
        val b=CampaignBook();b.begin(id)
        repeat(100){val r=UUID(8,it.toLong()+1);check(b.begin(r));b.markEnded(r)}
        assertTrue(b.open(id));val out=ByteBuffer.allocate(CampaignBook.BYTES);b.write(out);assertEquals(out.capacity(),out.position())
        val reload=b.copy();assertTrue(reload.open(id));assertFalse(reload.completed(UUID(8,1)))
    }
    @Test fun savedRunsSurviveGuestJournalPressure(){
        val b=CampaignBook();check(b.begin(id))
        repeat(80){check(b.begin(UUID(77,it.toLong()),setOf(id)))}
        assertTrue(b.open(id))
    }
    @Test fun teamResumesOnlyUnanimousTeamWithoutChangingEncounter(){
        val w=World(seed=133);w.reset(3,133);val coins=w.players.coins.copyOf()
        w.players.hp.fill(0);assertFalse(w.resumeAfterWipe(2))
        w.step(Array(MAX_PLAYERS){PlayerInput()});val ticks=w.tick;assertEquals(Phase.OVER,w.phase);assertFalse(w.resumeAfterWipe(2));assertEquals(Phase.OVER,w.phase);assertTrue(w.resumeAfterWipe(7));assertEquals(Phase.FIGHT,w.phase)
        assertTrue(w.players.hp[0]>0);assertTrue(w.players.hp[2]>0);assertEquals(maxOf(1,w.players.maxHp[1]/2),w.players.hp[1])
        assertEquals(120,w.players.invuln[1]);assertEquals(ticks,w.tick);assertArrayEquals(coins,w.players.coins);assertFalse(w.resumeAfterWipe(4))
    }
    @Test fun rewardedFakeHandlesReorderingFailureAndDuplicate(){
        val decisions=mutableListOf<Boolean>();val pending=mutableListOf<()->Unit>()
        RewardDelivery(decisions::add).apply{dismissed(pending::add);earned();earned();pending.single()();failed()}
        RewardDelivery(decisions::add).apply{dismissed{it()};earned()}
        RewardDelivery(decisions::add).apply{failed();earned()}
        DisabledContinueAds().show(AdPlacement.DIAGNOSTIC,decisions::add)
        assertEquals(listOf(true,false,false,false),decisions)
    }
    @Test fun shopMembershipCostsStableWindowAndHistory(){
        val l=Ledger();l.grantTestCurrency(2000,100);check(l.campaign.acceptWindow(10,Workshop.snapshot(l)))
        val ids=Workshop.featured(10,l.campaign.featuredOwned);assertEquals(6,ids.distinct().size)
        val q=Workshop.quote(100)!!;assertFalse(l.checkout(q.copy(price=0),10));assertTrue(l.checkout(q,10));assertFalse(l.checkout(q,10))
        assertTrue(l.campaign.equip(0,0));val restored=Ledger.read(l.write())!!.clearedHistory()
        assertEquals(0,restored.campaign.selected(0));assertEquals(ids,Workshop.featured(10,restored.campaign.featuredOwned))
        assertFalse(restored.checkout(Workshop.quote(ids.first(),10)!!,11))
        assertFalse(restored.campaign.acceptWindow(9,0));assertTrue(restored.campaign.acceptWindow(11,Workshop.snapshot(restored)))
        assertFalse(100 in Workshop.featured(11,restored.campaign.featuredOwned))
    }
    @Test fun bulkRequiresBothWalletsAndDoesNotGrantAccountCredit(){
        val l=Ledger();l.setTestWallet(true,false);assertEquals(0,l.completeCycle(twin))
        l.setTestWallet(true,true);assertEquals(0,l.completeCycle(TankEvolution.PRISM));assertTrue(l.completeCycle(twin)>0)
        assertEquals(0,l.completeCycle(twin));assertEquals(CampaignBook.levels.last(),l.campaign.experience(twin));assertTrue(l.prestigeEligible(twin));assertEquals(0,l.totals.runs)
    }
}
