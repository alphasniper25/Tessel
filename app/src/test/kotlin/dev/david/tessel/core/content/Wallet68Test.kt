package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.LedgerStore
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.util.UUID

class Wallet68Test {
    @Test fun tankAndResearchPurchasesUseTheSelectedTestCurrencyWithoutSavingItsBalance() {
        val ledger = Ledger()
        val frame = TankEvolution.BASIC
        ledger.setTestWallet(gold = true, gems = false)
        assertTrue(ledger.canSpendAccount(DepotCurrency.GOLD, 1000))
        assertFalse(ledger.canSpendAccount(DepotCurrency.GOLD, -1))
        assertFalse(ledger.canSpendAccount(DepotCurrency.GEMS, 1))
        assertFalse(ledger.checkoutTank(frame))

        ledger.setTestWallet(gold = false, gems = true)
        assertFalse(ledger.canSpendAccount(DepotCurrency.GOLD, 1))
        assertTrue(ledger.canSpendAccount(DepotCurrency.GEMS, ledger.tankCheckoutPrice(frame)))
        assertFalse(ledger.canSpendAccount(DepotCurrency.GEMS, -1))
        assertTrue(ledger.checkoutTank(frame))
        assertTrue(ledger.buyTankLevel(ledger.tankLevelQuote(frame)!!))
        assertTrue(ledger.unlockPassiveCore())
        assertFalse(ledger.buyResearch(1))

        ledger.setTestWallet(gold = true, gems = false)
        assertTrue(ledger.buyResearch(1))
        val power = TankMastery.id(frame, ExpansionEffect.POWER, 1)
        assertTrue(ledger.trainTankRank(frame, power))
        val loaded = Ledger.read(ledger.write())!!
        assertEquals(0, loaded.gold)
        assertEquals(0, loaded.gems)
        assertTrue(loaded.ownsTank(frame))
        assertTrue(SkillGraph.owns(loaded.researchSkills, 1))
        assertEquals(1, loaded.masteryRank(frame, ExpansionEffect.POWER))
        assertFalse(loaded.buyTankLevel(loaded.tankLevelQuote(frame)!!))

        val nextLevel = loaded.tankLevelQuote(frame)!!
        loaded.grantTestCurrency(150, nextLevel.gems)
        loaded.setTestWallet(gold = true, gems = false)
        assertTrue(loaded.buyTankLevel(nextLevel))
        loaded.setTestWallet(gold = false, gems = false)
        assertEquals(150, loaded.gold)
        assertEquals(0, loaded.gems)
    }

    @Test fun previousSaveAddsWalletOnlyWhenNeededAndDuplicateTotalsSurviveRestart(){
        val old=Ledger().apply{grantTestCurrency(321,7)}.write()
        val account=Ledger.read(old)!!
        assertArrayEquals(old,account.write())
        assertTrue(account.openPurchaseWallet())
        val id=account.purchaseWallet!!
        assertFalse(account.applyPurchaseTotals(UUID.randomUUID(),1000,20))
        assertFalse(account.applyPurchaseTotals(id,Long.MAX_VALUE,0))
        assertTrue(account.applyPurchaseTotals(id,1000,20))
        val loaded=Ledger.read(account.write())!!
        assertEquals(id,loaded.purchaseWallet)
        assertTrue(loaded.applyPurchaseTotals(id,1000,20))
        assertTrue(loaded.applyPurchaseTotals(id,0,0))
        assertEquals(1321,loaded.gold);assertEquals(27,loaded.gems)
        assertTrue(loaded.applyPurchaseTotals(id,1000,60))
        assertEquals(67,loaded.gems)
    }
    @Test fun gemAdAndCoinAdShareQuotaAndOnlyPayTheSelectedCurrency(){
        val l=Ledger()
        assertTrue(l.campaign.reserveAd(1,111,2,true))
        val reloaded=Ledger.read(l.write())!!
        assertFalse(reloaded.redeemShopAd(1,111,30,2))
        assertTrue(reloaded.redeemShopAd(1,111,1,2,true))
        assertFalse(reloaded.redeemShopAd(1,111,1,2,true))
        assertTrue(reloaded.campaign.reserveAd(1,222,2))
        assertTrue(reloaded.redeemShopAd(1,222,30,2))
        assertEquals(1,reloaded.gems);assertEquals(30,reloaded.gold)
        assertFalse(reloaded.campaign.reserveAd(1,333,2,true))
        assertTrue(reloaded.campaign.reserveAd(2,333,2,true))
    }
    @Test fun hardwareTogglesOnlyItsSlotAndSurvivesReopeningTheStore(){
        val file=Files.createTempDirectory("garage68").resolve("ledger").toFile()
        val seed=Ledger().apply{grantTestCurrency(1000,100);migrateGarage(0)}
        for(id in listOf(226,228,229))check(seed.checkout(Workshop.quote(id)!!,0))
        file.writeBytes(seed.write())
        val store=LedgerStore(file)
        for(id in listOf(226,228,229,229))assertTrue(store.equipFinish(id))
        val saved=LedgerStore(file).state.value
        assertEquals(-1,saved.campaign.selected(FinishSlot.CHARM.ordinal))
        assertEquals(126,saved.campaign.selected(FinishSlot.MUZZLE.ordinal))
        assertTrue(Workshop.owned(saved,229))
        for(id in 26..28)assertEquals(id,TankLook.fromCode(TankLook(body=id).code()).body)
    }
}
