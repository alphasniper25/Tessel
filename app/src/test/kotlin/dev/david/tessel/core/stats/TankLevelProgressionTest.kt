package dev.david.tessel.core.stats

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class TankLevelProgressionTest {
    private val frame=TankEvolution.BASIC
    private fun account(gems:Int=500)=Ledger().apply{grantTestCurrency(0,gems);check(checkoutTank(frame))}

    @Test fun allFourBranchesCanStartFromEarnedXpOrGemsOnAFreshAccount(){
        val starters=TankEvolution.entries.filter { it.tier==1 }
        assertEquals(4,starters.size)
        for(frame in starters){
            val played=Ledger()
            assertTrue(played.researchVisible(frame))
            assertTrue(played.researchVisible(TankEvolution.PRISM));assertFalse(played.ownsTank(TankEvolution.PRISM))
            val run=java.util.UUID.randomUUID()
            assertTrue(played.campaign.begin(run))
            assertTrue(played.campaign.award(StageReceipt(run,1,frame,10,0,0),0))
            assertEquals(0,played.tankCheckoutPrice(frame))
            assertTrue(played.checkoutTank(frame))
            assertTrue(played.freeTankUpgrades(frame)>0)
            val paid=Ledger()
            val cost=paid.tankCheckoutPrice(frame)
            assertTrue(cost>0)
            paid.grantTestCurrency(0,cost)
            assertTrue(paid.checkoutTank(frame))
            assertEquals(0,paid.gems)
        }
    }

    @Test fun quotesPriceOnlyMissingXpAndCannotChargeAgainOrAfterPrestige(){
        val l=account()
        val first=l.tankLevelQuote(frame)!!
        assertEquals(6,first.gems)
        val run=UUID(65,1)
        assertTrue(l.campaign.begin(run))
        assertTrue(l.campaign.award(StageReceipt(run,1,frame,2,2,0),0))
        val before=l.gems
        assertFalse(l.buyTankLevel(first))
        val partial=l.tankLevelQuote(frame)!!
        assertEquals(4,partial.gems)
        assertFalse(l.buyTankLevel(partial.copy(gems=0)))
        assertTrue(l.buyTankLevel(partial))
        assertFalse(l.buyTankLevel(partial))
        assertEquals(before-4,l.gems)
        assertEquals(TankLevelProgress(2,0,8),CampaignBook.levelProgress(l.campaign.experience(frame)))
        assertEquals(1,l.freeTankUpgrades(frame))
        assertNull(l.tankLevelQuote(TankEvolution.TWIN))
        val other=TankEvolution.TWIN
        assertEquals(0,l.campaign.experience(other))
        repeat(8){assertTrue(l.buyTankLevel(l.tankLevelQuote(frame)!!))}
        assertNull(l.tankLevelQuote(frame))
        assertTrue(l.prestigeEligible(frame))
        assertEquals(9,l.freeTankUpgrades(frame))
        assertTrue(l.prestige(frame,0))
        assertEquals(9,l.freeTankUpgrades(frame))
        assertFalse(l.buyTankLevel(first))
        assertEquals(0,l.campaign.experience(frame))
        assertFalse(l.prestigeEligible(frame))
    }

    @Test fun insufficientGemsNeverChangeXpAndLevelPurchasesDoNotRecordRuns(){
        val l=account(Ledger().tankCheckoutPrice(frame))
        val old=l.write()
        assertFalse(l.buyTankLevel(l.tankLevelQuote(frame)!!))
        assertArrayEquals(old,l.write())
        l.setTestWallet(false,true)
        assertTrue(l.buyTankLevel(l.tankLevelQuote(frame)!!))
        l.setTestWallet(false,false)
        assertEquals(0,l.gems)
        assertEquals(0,l.totals.runs)
        assertEquals(0L,l.campaign.progress(TaskMetric.STAGES,true,0))
    }

    @Test fun earnedLevelsFundAnyCombatRankWithoutGemsAndPersistOnLegacyAccounts(){
        val l=account(Ledger().tankCheckoutPrice(frame))
        val run=UUID(65,2)
        assertTrue(l.campaign.begin(run))
        assertTrue(l.campaign.award(StageReceipt(run,1,frame,24,2,0),0))
        assertFalse(l.campaign.award(StageReceipt(run,1,frame,24,2,0),0))
        // Recreate the v9 layout from a current ledger with no optional purchases or training.
        val current=l.write()
        val pre=current.copyOf(current.size-2*CampaignBook.FRAMES-33-32-64).also{it[2]=9}
        assertEquals(9,pre[2].toInt())
        val oldAccount=Ledger.read(pre)!!
        assertEquals(3,oldAccount.freeTankUpgrades(frame))
        val power=TankMastery.id(frame,ExpansionEffect.POWER,1)
        val fit=TankFitting.id(frame,1)
        val ability=Techniques.rankId(frame,2)
        for(bad in listOf(TankMastery.id(frame,ExpansionEffect.POWER,1,true),TankFitting.id(frame,3),
            Techniques.modeId(1),TankMastery.id(frame,ExpansionEffect.POWER,17),Techniques.rankId(frame,1))){
            assertFalse(oldAccount.trainTankRank(frame,bad))
        }
        assertFalse(oldAccount.trainTankRank(TankEvolution.TWIN,power))
        val before=oldAccount.expansionProfile
        for(id in listOf(power,ability,fit)){
            assertTrue(id,oldAccount.trainTankRank(frame,id))
            assertFalse(oldAccount.trainTankRank(frame,id))
        }
        assertTrue(oldAccount.expansionProfile.factor(frame,ExpansionEffect.POWER)>before.factor(frame,ExpansionEffect.POWER))
        assertTrue(oldAccount.expansionProfile.fittingFactor(frame)>1f)
        assertEquals(2,oldAccount.expansionProfile.techniqueRank(frame))
        assertEquals(0,oldAccount.gems)
        assertEquals(0,oldAccount.freeTankUpgrades(frame))
        assertFalse(oldAccount.trainTankRank(frame,TankFitting.id(frame,2)))
        val saved=oldAccount.write()
        assertEquals(13,saved[2].toInt())
        assertNull(Ledger.read(saved.copyOf(saved.size-1)))
        val trainingStart = saved.size - CampaignBook.FRAMES * 2 - 33 - 32 - 64
        assertNull(Ledger.read(saved.clone().also{it[trainingStart]=4}))
        val loaded=Ledger.read(saved)!!
        assertEquals(0,loaded.freeTankUpgrades(frame))
        assertEquals(oldAccount.expansionProfile,loaded.expansionProfile)
        assertArrayEquals(saved,loaded.write())
        assertEquals(0,loaded.clearedHistory().freeTankUpgrades(frame))
    }

    @Test fun stageAndFinishXpReachTheSameLevelsAndFreeRanksAsGemTraining(){
        val played=account()
        val paid=account()
        val id=UUID(65,3);played.campaign.begin(id)
        assertTrue(played.campaign.award(StageReceipt(id,1,frame,4,0,0),0))
        assertEquals(2,played.campaign.finish(id,frame,false)!!.earned)
        assertNull(played.campaign.finish(id,frame,false))
        assertTrue(paid.buyTankLevel(paid.tankLevelQuote(frame)!!))
        assertEquals(paid.campaign.experience(frame),played.campaign.experience(frame))
        assertEquals(1,played.freeTankUpgrades(frame))
        val rank=TankFitting.id(frame,1)
        assertTrue(played.trainTankRank(frame,rank))
        assertTrue(paid.trainTankRank(frame,rank))
        val noAbility = mapOf(frame to dev.david.tessel.core.content.TankLoadout.DEFAULT
            .toggle(dev.david.tessel.core.content.TankLoadout.ABILITY))
        assertEquals(played.equippedProfile(noAbility),paid.equippedProfile(noAbility))
        assertTrue(played.abilityUnlocked(frame,0))
        assertFalse(paid.abilityUnlocked(frame,0))
        val paidRank=TankFitting.id(frame,2)
        assertTrue(played.buyTankResearch(frame,paidRank))
        assertEquals(0,played.freeTankUpgrades(frame))
    }

    @Test fun everyFrameUsesItsOwnQuoteAndLevelCap(){
        val l=Ledger().apply{setTestWallet(false,true);discoverEverything()}
        for(f in TankEvolution.entries){
            assertTrue(l.checkoutTank(f))
            assertEquals(0,l.freeTankUpgrades(f))
            for(level in 1 until CampaignBook.levels.size){
                val quote=l.tankLevelQuote(f)!!
                assertEquals(f,quote.frame)
                assertEquals(CampaignBook.levels[level]-CampaignBook.levels[level-1],quote.gems)
                assertTrue(l.buyTankLevel(quote))
                assertEquals(level,l.freeTankUpgrades(f))
            }
            assertTrue(l.prestigeEligible(f))
            assertNull(l.tankLevelQuote(f))
        }
        val loaded=Ledger.read(l.write())!!
        assertTrue(TankEvolution.entries.all{loaded.freeTankUpgrades(it)==9})
    }
}
