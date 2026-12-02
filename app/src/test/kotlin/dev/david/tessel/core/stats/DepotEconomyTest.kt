package dev.david.tessel.core.stats

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class DepotEconomyTest{
    private fun run(left:Boolean=false)=RunEntry(1L,Difficulty.IMPOSSIBLE,50,1500,100,100,1000,10,1,-1,left,1000,100,0,0,0,5,!left)
    @Test fun legacyWalletAndOwnedPartsMigrateOnlyOnce(){
        val l=Ledger();l.record(run())
        val old=l.write().let{it.copyOf(it.size-17-(Ledger.V6_TAIL+(Ledger.V7_EXTRA+dev.david.tessel.core.stats.CampaignBook.BYTES))).also{b->b[2]=3}}
        val restored=Ledger.read(old)!!
        val mask=GarageCatalog.defaultMask or (1 shl 1)
        val expected=restored.gold+GarageCatalog.balance(restored.totals,mask)
        assertTrue(restored.migrateGarage(mask));assertEquals(expected,restored.gold.toLong());assertTrue(restored.ownsCosmetic(1))
        assertFalse(restored.migrateGarage(mask));val saved=Ledger.read(restored.write())!!
        assertFalse(saved.migrateGarage(mask));assertEquals(expected,saved.gold.toLong());assertTrue(saved.ownsCosmetic(1))
    }
    @Test fun currenciesAndPurchasesAreSeparateAndPersist(){
        val l=Ledger();repeat(6){l.record(run())};l.migrateGarage(GarageCatalog.defaultMask)
        val gold=l.gold;val gems=l.gems
        assertTrue(l.buyCosmetic(1));assertEquals(gold-40,l.gold);assertEquals(gems,l.gems)
        assertFalse(l.buyCosmetic(1));assertFalse(l.buyCosmetic(-1))
        assertTrue(l.buyCosmetic(24));assertEquals(gold-40,l.gold);assertEquals(gems-8,l.gems)
        val back=Ledger.read(l.write())!!;assertTrue(back.ownsCosmetic(1));assertTrue(back.ownsCosmetic(24));assertEquals(l.gems,back.gems)
        val broke=Ledger();broke.migrateGarage(GarageCatalog.defaultMask);assertFalse(broke.buyCosmetic(1));assertFalse(broke.buyCosmetic(24))
        assertEquals(6,DepotCatalog.packs(DepotCurrency.GOLD).size);assertEquals(6,DepotCatalog.packs(DepotCurrency.GEMS).size)
        assertEquals(3,DepotCatalog.GOLD_AD_LIMIT);assertEquals(1,DepotCatalog.GEM_AD_LIMIT)
    }
    @Test fun unlimitedTestWalletDoesNotSerializeFakeBalances(){
        val l=Ledger();l.migrateGarage(GarageCatalog.defaultMask)
        val gold=l.gold;val gems=l.gems
        l.setTestWallet(true,true)
        assertEquals(Int.MAX_VALUE,l.gold);assertEquals(Int.MAX_VALUE,l.gems)
        assertTrue(l.buyCosmetic(1));assertTrue(l.buyCosmetic(24))
        assertFalse(l.buyCosmetic(24))
        val saved=Ledger.read(l.write())!!
        assertEquals(gold,saved.gold);assertEquals(gems,saved.gems)
        assertTrue(saved.ownsCosmetic(1));assertTrue(saved.ownsCosmetic(24))
        l.setTestWallet(false,false)
        assertEquals(gold,l.gold);assertEquals(gems,l.gems)
    }
    @Test fun dailyLocalClaimsPersistAndCannotRepeatOrGoBackwards(){
        var l=Ledger();assertTrue(l.claimDaily(100L));assertEquals(100,l.gold)
        assertFalse(l.claimDaily(100L));assertFalse(l.claimDaily(99L))
        l=Ledger.read(l.write())!!;assertFalse(l.claimDaily(100L))
        for(day in 101L..106L)assertTrue(l.claimDaily(day))
        assertEquals(1400,l.gold);assertEquals(3,l.gems);assertEquals(0,l.dailyIndex)
        val reset=l.clearedHistory();assertFalse(reset.claimDaily(106L));assertTrue(reset.claimDaily(107L))
    }
}
