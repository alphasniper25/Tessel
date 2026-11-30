package dev.david.tessel.platform.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AdState(val label:String){ OFF("Rewarded ads off"),LOADING("Loading test ad"),READY("Watch test ad · Continue"),SHOWING("Ad in progress"),UNAVAILABLE("Ad unavailable"),PRIVACY("Consent required") }
enum class AdPlacement { CONTINUE, SHOP, DIAGNOSTIC }
interface ContinueAds{
    val diagnostic:StateFlow<String>
    val state:StateFlow<AdState>
    fun enable(value:Boolean)
    fun privacy()
    fun show(placement:AdPlacement,result:(Boolean)->Unit)
    fun close()
}
/** An explicit user tap starts consent, retries inventory or displays exactly one placement. */
fun ContinueAds.requestRewarded(placement:AdPlacement,optIn:()->Unit,earned:()->Unit){
    when(state.value){
        AdState.OFF->optIn()
        AdState.PRIVACY->privacy()
        AdState.UNAVAILABLE->enable(true)
        AdState.READY->show(placement){if(it)earned()}
        AdState.LOADING,AdState.SHOWING->Unit
    }
}
class DisabledContinueAds:ContinueAds{
    override val diagnostic=MutableStateFlow("Sample provider unavailable in this build")
    override val state=MutableStateFlow(AdState.OFF)
    override fun enable(value:Boolean){}
    override fun privacy(){}
    override fun show(placement:AdPlacement,result:(Boolean)->Unit){result(false)}
    override fun close(){}
}

/** A display token accepts one earned callback. Dismissal starts a short grace period for reordered callbacks. */
class RewardDelivery(private val finish:(Boolean)->Unit) {
    private var ended=false
    @Synchronized private fun settle(earned:Boolean) {
        if(!ended){ended=true;finish(earned)}
    }
    fun earned()=settle(true)
    fun failed()=settle(false)
    fun dismissed(afterGrace: (()->Unit)->Unit)=afterGrace { settle(false) }
}
