package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.*
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class CampaignRewards82Test {
    private fun result(seats:Int,win:Boolean=true,left:Boolean=false) =
        RunEntry(1,Difficulty.NORMAL,if(win)50 else 11,300,100,30,100,if(win)10 else 2,seats,-1,left,100,40,0,0,0,0,win)

    @Test fun payoutsMatchWalletForSoloAndCoopIncludingEightSeats() {
        for(seats in listOf(1,2,8)) for(win in listOf(false,true)) for(left in listOf(false,true)) {
            val l=Ledger()
            val run=result(seats,win,left)
            val gold=when {left->0; win && seats==1->300; win->375; seats==1->50; else->62}
            val gems=when {left->0; win && seats==1->7; win->12; seats==1->1; else->2}
            assertEquals(gold,l.campaignGold(run))
            assertEquals(gems,l.campaignGems(run))
            l.record(run)
            val saved=Ledger.read(l.write())!!
            assertEquals(gold,saved.gold)
            assertEquals(gems,saved.gems)
        }
    }

    @Test fun stageAndFinishXpRequireParticipationAndSettleOnce() {
        for (seats in listOf(1,2,8)) {
            val w=World(82)
            w.reset(seats,82,Difficulty.NORMAL)
            val id=UUID(82,seats.toLong())
            val progress=CampaignProgress()
            val controls=Array(MAX_PLAYERS){PlayerInput()}
            repeat(1080){progress.step(w,controls,true,0)}
            val receipt=requireNotNull(progress.receipt(w,id,0))
            assertEquals(if(seats==1)12 else 15,receipt.xp)
            if(seats>1)assertNull(progress.receipt(w,id,1))
            val l=Ledger()
            l.campaign.begin(id)
            assertTrue(l.campaign.award(receipt,1))
            assertFalse(l.campaign.award(receipt,1))
            val entry=result(seats)
            val award=l.campaign.finish(id,TankEvolution.BASIC,true,entry.teamRewardPercent)
            assertEquals(if(seats==1)20 else 25,award!!.earned)
            assertNull(l.campaign.finish(id,TankEvolution.BASIC,true,entry.teamRewardPercent))
        }
    }

    @Test fun verifiedPremiumDoublesOnlyEarnedGoldAndLapsesOnRestart(){
        val l=Ledger()
        assertTrue(l.openPurchaseWallet())
        val id=l.purchaseWallet!!
        val base=l.campaignGold(result(3))
        val gems=l.campaignGems(result(3))
        assertFalse(l.applyPremium(java.util.UUID.randomUUID(),3600))
        assertTrue(l.applyPremium(id,3600))
        assertEquals(2*base,l.campaignGold(result(3)))
        assertEquals(gems,l.campaignGems(result(3)))
        l.record(result(3))
        val after=Ledger.read(l.write())!!
        assertEquals(2*base,after.gold)
        assertFalse(after.premiumActive())
        assertTrue(after.campaign.ownsEffect(420) && after.campaign.ownsEffect(439))
        assertTrue(l.applyPremium(id,0))
        assertEquals(base,l.campaignGold(result(3)))
    }

    @Test fun terminalHullsCanTakeOneFinalFormAndRestoreIt(){
        for(frame in TankEvolution.entries.filter{TankEvolution.options(it,45).isEmpty()}){
            val w=World(85);w.skipTo(45);w.devSetFrame(frame);w.devOpenShop()
            val p=w.players
            val before=p.damage(0)+p.moveSpeed(0)+p.ramDamage(0)+p.fireRate(0)+p.droneImpact(0)
            assertTrue(frame.label,w.shop.pickReward(w,0,Perks.FINAL_FORM))
            assertTrue(before<p.damage(0)+p.moveSpeed(0)+p.ramDamage(0)+p.fireRate(0)+p.droneImpact(0))
            assertFalse(w.shop.pickReward(w,0,Perks.FINAL_FORM))
            val restored=World(1);restored.restore(Checkpoint.read(w.capture().write())!!,2L){true}
            assertTrue(restored.players.has(0,Perks.FINAL_FORM))
        }
    }

    @Test fun duskFinishesRoundTripThroughLedgerAndWire(){
        val l=Ledger()
        assertEquals(460,Workshop.items.size)
        val slots=IntArray(FinishSlot.entries.size){-1}
        for(i in 230 until Workshop.items.size){
            val f=Workshop.items[i]
            l.campaign.ownEffect(i)
            val slot=f.slot.ordinal
            assertTrue(l.campaign.equip(slot,i))
            slots[slot]=i
            assertEquals(i,Workshop.decodeSlot(slot,Workshop.encodeSlot(i)))
        }
        val restored=Ledger.read(l.write())!!
        for(i in 230 until 460)assertTrue(restored.campaign.ownsEffect(i))
        for(slot in slots.indices)assertEquals(slots[slot],restored.campaign.selected(slot))
        assertEquals(Workshop.paintColors.size,Workshop.items.takeLast(20).map{Workshop.paint(it.id-Workshop.FIRST)}.distinct().size)
    }

    @Test fun clearedBasicRevealsSpecialsAndOnlyThePilotedTankUnlocks(){
        val l=Ledger()
        val t=Tally()
        t.discoverFinalBasic(TankEvolution.BASIC,35)
        t.discover(TankEvolution.MOTHERSHIP)
        l.merge(t.snapshot())
        assertTrue(l.ownsTank(TankEvolution.MOTHERSHIP))
        assertTrue(l.knowsTank(TankEvolution.PRISM))
        assertFalse(l.ownsTank(TankEvolution.PRISM))
    }

    @Test fun startingStatsMatchLiveClassesAcrossDifficultyAndProgression() {
        val account=Ledger()
        for(maxed in listOf(false,true)) {
            if(maxed) account.buyEverything()
            val profile=account.expansionProfile
            for(d in Difficulty.entries) for(c in CharacterDef.entries) {
                val w=World(82)
                w.reset(1,82,d)
                w.players.chooseCharacter(0,c,d.bonusHp)
                w.players.seedResearch(0,account.researchSkills)
                w.players.expansionProfiles[0]=profile
                val stats=StartingTankStats.forClass(c,d,account.researchSkills,profile)
                assertEquals(w.players.maxHp[0],stats.hp)
                assertEquals(w.players.damage(0),stats.damage,0f)
                assertEquals(w.players.moveSpeed(0),stats.speed,0f)
                assertEquals(w.players.fireRate(0),stats.fireRate,0f)
            }
        }
    }
}
