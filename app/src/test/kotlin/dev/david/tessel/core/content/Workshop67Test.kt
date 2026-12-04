package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.AfterburnTrail
import org.junit.Assert.*
import org.junit.Test

class Workshop67Test {
    @Test fun colorsChangeAtFourHoursAndExpiredQuotesCannotCharge(){
        val account=Ledger().apply{migrateGarage(0);grantTestCurrency(1000,100)}
        account.campaign.acceptWindow(0,Workshop.snapshot(account))
        val first=Workshop.stock(account,0)
        assertEquals(30,first.distinct().size)
        assertTrue(first.groupBy(Workshop::shelf).values.all{it.size==6})
        assertTrue(first.filter{Workshop.shelf(it)==Workshop.Shelf.COLORS}.all{Workshop.item(it)?.slot==FinishSlot.PAINT || GarageCatalog.items.getOrNull(it)?.slot==CosmeticSlot.PAINT})
        assertEquals(5,first.map(Workshop::shelf).distinct().size)
        assertEquals(0L,Workshop.window(14_399_999L))
        assertEquals(1L,Workshop.window(14_400_000L))
        assertTrue(first.intersect(Workshop.stock(account,1).toSet()).isEmpty())
        assertEquals(Workshop.ids.toSet(),(0L until 200).flatMap{Workshop.stock(account,it)}.toSet())
        val id=first.first{!Workshop.owned(account,it)}
        val quote=Workshop.offers(account,0).first{it.id==id}
        assertTrue(quote.price<Workshop.quote(id)!!.price)
        val before=account.gold
        assertFalse(account.checkout(quote,1))
        assertTrue(account.checkout(quote,0))
        assertFalse(account.checkout(quote,0))
        assertEquals(before-quote.price,account.gold)
        val colors=Workshop.offers(account,0).filter{Workshop.shelf(it.id)==Workshop.Shelf.COLORS}
        assertEquals(5,colors.size);assertTrue(colors.any{it.price<Workshop.quote(it.id)!!.price})
    }

    @Test fun everyRotationHasUniqueAffordableQuotesAndNoOwnedItems() {
        val ledger=Ledger().apply { migrateGarage(0);grantTestCurrency(100000,1000) }
        val seen=mutableSetOf<Int>()
        for(window in 0L until 1024L) {
            ledger.campaign.acceptWindow(window,Workshop.snapshot(ledger))
            val offers=Workshop.offers(ledger,window)
            assertEquals(offers.size,offers.map { it.id }.toSet().size)
            for(quote in offers) {
                assertFalse(Workshop.owned(ledger,quote.id))
                assertTrue(quote.price in 1..Workshop.quote(quote.id)!!.price)
                seen+=quote.id
            }
            if(window%7==0L && offers.isNotEmpty()) {
                val quote=offers[(window%offers.size).toInt()]
                assertTrue(ledger.checkout(quote,window))
                assertFalse(ledger.checkout(quote,window))
            }
        }
        assertEquals(Workshop.ids.toSet(),seen)
    }

    @Test fun premiumChassisAndEveryShelfChargeTheirDisplayedPrice(){
        val l=Ledger().apply{migrateGarage(0);grantTestCurrency(20000,1000)}
        for(id in 26..28)assertEquals(DepotCurrency.GEMS,Workshop.quote(id)!!.currency)
        l.campaign.acceptWindow(0,Workshop.snapshot(l))
        for(shelf in Workshop.Shelf.entries) {
            repeat(6){
                val prices=Workshop.offers(l,0).filter{Workshop.shelf(it.id)==shelf}
                val q=prices.single{it.price<Workshop.quote(it.id)!!.price}
                val before=if(q.currency==DepotCurrency.GEMS)l.gems else l.gold
                assertFalse(l.checkout(q.copy(price=q.price+1),0))
                assertTrue(l.checkout(q,0))
                val after=if(q.currency==DepotCurrency.GEMS)l.gems else l.gold
                assertEquals(q.price,before-after)
                assertFalse(Workshop.offers(l,0).any{it.id==q.id})
            }
        }
        assertTrue(Workshop.offers(l,0).isEmpty())
    }

    @Test fun bulkStatPurchaseMatchesPreviewAndRespectsSingleFrameTierAndBudget(){
        val l=Ledger().apply{grantTestCurrency(0,2500)}
        val f=TankEvolution.BASIC
        assertTrue(l.checkoutTank(f))
        val ability=Techniques.rank(f,l.expansions)
        val before=l.gems
        val quote=l.copy(false).upgradeTankStats(f)
        assertTrue(quote.ranks>0)
        assertEquals(quote,l.upgradeTankStats(f))
        assertEquals(before-quote.gems,l.gems)
        assertEquals(0,l.upgradeTankStats(f).ranks)
        assertEquals(ability,Techniques.rank(f,l.expansions))
        val restored=Ledger.read(l.write())!!
        assertEquals(0,restored.upgradeTankStats(TankEvolution.TWIN).ranks)
        for(effect in TankMastery.effects)assertTrue(restored.masteryRank(f,effect)<=TankMastery.lastRank(1))
    }

    @Test fun marksFollowMovementStayWhileStoppedThenFade(){
        val wake=AfterburnTrail()
        fun marks(t:Int)=buildList{wake.visible(t){x,_,_,_->add(x)}}
        wake.sample(123,1,1,10f,0f)
        wake.sample(123,1,3,20f,0f)
        val moving=marks(3)
        assertTrue(moving.isNotEmpty());assertTrue(moving.all{it<20f})
        wake.sample(123,1,18,20f,0f)
        assertEquals(moving,marks(18))
        assertTrue(marks(39).isEmpty())
        wake.sample(123,1,40,30f,0f)
        wake.sample(123,2,41,300f,0f)
        assertTrue(marks(41).isEmpty())
    }

    @Test fun lateCommonCardsGrowWithStageAndDifficultyAtABoundedRate(){
        val early=Upgrades.price(Upgrades.RESERVE_DRIVE,26,15,Difficulty.NORMAL)
        val late=Upgrades.price(Upgrades.RESERVE_DRIVE,26,45,Difficulty.NORMAL)
        val harder=Upgrades.price(Upgrades.RESERVE_DRIVE,26,45,Difficulty.entries.last())
        assertTrue(late in (early*7)..(early*8))
        assertTrue(harder>late)
    }
}
