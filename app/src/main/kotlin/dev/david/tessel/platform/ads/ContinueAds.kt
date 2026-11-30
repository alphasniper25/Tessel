package dev.david.tessel.platform.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AdState(val label:String){ OFF("Rewarded ads off"),LOADING("Loading test ad"),READY("Watch test ad · Continue"),SHOWING("Ad in progress"),UNAVAILABLE("Ad unavailable"),PRIVACY("Consent required") }
interface ContinueAds{
    val state:StateFlow<AdState>
    fun enable(value:Boolean)
    fun privacy()
    fun show(result:(Boolean)->Unit)
    fun close()
}
class DisabledContinueAds:ContinueAds{
    override val state=MutableStateFlow(AdState.OFF)
    override fun enable(value:Boolean){}
    override fun privacy(){}
    override fun show(result:(Boolean)->Unit){result(false)}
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
