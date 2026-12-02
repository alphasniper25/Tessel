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
        assertEquals(4,first.distinct().size)
        assertEquals(4,first.map(Workshop::shelf).distinct().size)
        assertEquals(0L,Workshop.window(14_399_999L))
        assertEquals(1L,Workshop.window(14_400_000L))
        assertTrue(first.intersect(Workshop.stock(account,1).toSet()).isEmpty())
        assertEquals(Workshop.ids.toSet(),(0L until 200).flatMap{Workshop.stock(account,it)}.toSet())
        val id=first.first{!Workshop.owned(account,it)}
        val quote=Workshop.quote(id,0)!!
        assertFalse(account.checkout(quote,1))
        assertTrue(account.checkout(quote,0))
        assertFalse(account.checkout(quote,0))
    }

    @Test fun marksFollowMovementStayWhileStoppedThenFade(){
        val wake=AfterburnTrail()
        fun marks(t:Int)=buildList{wake.visible(t){x,_,_,_->add(x)}}
        wake.sample(123,1,1,10f,0f)
        wake.sample(123,1,3,20f,0f)
        assertEquals(listOf(10f),marks(3))
        wake.sample(123,1,18,20f,0f)
        assertEquals(listOf(10f),marks(18))
        assertTrue(marks(39).isEmpty())
        wake.sample(123,1,40,30f,0f)
        wake.sample(123,2,41,300f,0f)
        assertTrue(marks(41).isEmpty())
    }

    @Test fun lateCommonCardsGrowWithStageAndDifficultyAtABoundedRate(){
        val early=Upgrades.price(Upgrades.RESERVE_DRIVE,26,15,Difficulty.NORMAL)
        val late=Upgrades.price(Upgrades.RESERVE_DRIVE,26,45,Difficulty.NORMAL)
        val harder=Upgrades.price(Upgrades.RESERVE_DRIVE,26,45,Difficulty.entries.last())
        assertTrue(early<late && late<early*3)
        assertTrue(harder>late)
    }
}
