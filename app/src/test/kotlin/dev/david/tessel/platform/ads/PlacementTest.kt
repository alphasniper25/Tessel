package dev.david.tessel.platform.ads

import dev.david.tessel.core.stats.Ledger
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class PlacementTest{
    private class FakeAds:ContinueAds{
        override val diagnostic=MutableStateFlow("Automated adapter")
        override val state=MutableStateFlow(AdState.OFF)
        var shown:AdPlacement?=null
        var delivery:RewardDelivery?=null
        override fun enable(value:Boolean){state.value=if(value)AdState.LOADING else AdState.OFF}
        override fun privacy(){state.value=AdState.LOADING}
        override fun show(placement:AdPlacement,result:(Boolean)->Unit){
            check(state.value==AdState.READY);state.value=AdState.SHOWING;shown=placement
            delivery=RewardDelivery(result)
        }
        override fun close(){delivery?.failed();delivery=null;enable(false)}
    }
    @Test fun onlyExplicitReadyPlacementPaysItsOwnReward(){
        val ads=FakeAds();val l=Ledger();var revives=0
        val enable={ads.enable(true)}
        fun watch(p:AdPlacement,earn:()->Unit)=ads.requestRewarded(p,enable,earn)
        watch(AdPlacement.CONTINUE){revives++};assertNull(ads.shown);assertEquals(AdState.LOADING,ads.state.value)
        ads.state.value=AdState.READY
        watch(AdPlacement.DIAGNOSTIC){};ads.delivery!!.earned();assertEquals(0,revives)
        ads.state.value=AdState.READY;check(l.campaign.reserveAd(3,58,2))
        watch(AdPlacement.SHOP){l.redeemShopAd(3,58,30,2)}
        assertEquals(AdPlacement.SHOP,ads.shown);ads.delivery!!.earned();ads.delivery!!.earned()
        assertEquals(30,l.gold);assertEquals(0,revives)
        ads.state.value=AdState.READY;watch(AdPlacement.CONTINUE){revives++}
        val dismissed=ads.delivery!!;dismissed.dismissed{it()};dismissed.earned();assertEquals(0,revives)
        ads.state.value=AdState.READY;watch(AdPlacement.CONTINUE){revives++};ads.delivery!!.earned()
        assertEquals(1,revives);assertEquals(30,l.gold)
    }
}
