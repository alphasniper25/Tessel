package dev.david.tessel.platform.ads

import android.app.Activity
import com.google.android.gms.ads.*
import com.google.android.gms.ads.rewarded.*
import com.google.android.ump.*
import kotlinx.coroutines.flow.MutableStateFlow

fun continueAds(activity:Activity):ContinueAds=TestUnitAds(activity)

/** Alpha uses Google's sample app and rewarded unit only. All entry points execute on the main thread. */
private class TestUnitAds(private val activity:Activity):ContinueAds{
    override val diagnostic=MutableStateFlow("Opt-in required")
    override val state=MutableStateFlow(AdState.OFF)
    private val consent=UserMessagingPlatform.getConsentInformation(activity)
    private var enabled=false
    private var generation=0
    private var ad:RewardedAd?=null
    private val valid get()=enabled&&!activity.isDestroyed&&!activity.isFinishing
    override fun enable(value:Boolean){
        enabled=value;val key=++generation;ad=null
        if(!valid){state.value=AdState.OFF;return}
        diagnostic.value="Updating consent";state.value=AdState.LOADING
        consent.requestConsentInfoUpdate(activity,ConsentRequestParameters.Builder().build(),{
            if(!valid||key!=generation)return@requestConsentInfoUpdate
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity){error->
                if(valid&&key==generation){
                    if(error!=null||!permitted()){diagnostic.value="Consent required"+(error?.let{" (UMP ${it.errorCode})"}?:"");state.value=AdState.PRIVACY} else load(key)
                }
            }
        },{error->if(valid&&key==generation){diagnostic.value="Consent update unavailable (UMP ${error.errorCode})"
            if(permitted())load(key) else state.value=AdState.UNAVAILABLE}})
    }
    private fun permitted():Boolean{
        val prefs=activity.getSharedPreferences(activity.packageName+"_preferences",0)
        val choices=prefs.getString("IABTCF_PurposeConsents",null)
        return consent.canRequestAds()&&(choices.isNullOrEmpty()||choices.first()=='1')
    }
    private fun load(key:Int){
        if(!valid||key!=generation||!permitted())return
        state.value=AdState.LOADING
        MobileAds.initialize(activity){
            activity.runOnUiThread{
                if(valid&&key==generation&&permitted())RewardedAd.load(activity,"ca-app-pub-3940256099942544/5224354917",AdRequest.Builder().build(),object:RewardedAdLoadCallback(){
                    override fun onAdLoaded(value:RewardedAd){if(valid&&key==generation){ad=value;diagnostic.value="Google demo rewarded unit ready";state.value=AdState.READY}}
                    override fun onAdFailedToLoad(error:LoadAdError){if(valid&&key==generation){diagnostic.value="Ad load failed (${error.domain} ${error.code})";state.value=AdState.UNAVAILABLE}}
                })
            }
        }
    }
    override fun privacy(){
        if(!valid)return
        if(consent.privacyOptionsRequirementStatus==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED)
            UserMessagingPlatform.showPrivacyOptionsForm(activity){enable(enabled)}
        else enable(true)
    }
    override fun show(placement:AdPlacement,result:(Boolean)->Unit){
        val one=ad
        if(!valid||one==null||!permitted()){result(false);return}
        val key=generation
        diagnostic.value="Showing ${placement.name.lowercase()} sample ad"
        ad=null;state.value=AdState.SHOWING
        val token=RewardDelivery{if(valid&&key==generation)result(it)}
        one.fullScreenContentCallback=object:FullScreenContentCallback(){
            override fun onAdDismissedFullScreenContent(){
                token.dismissed { settle -> activity.window.decorView.postDelayed({settle()},750L) }
                if(valid&&key==generation)load(key)
            }
            override fun onAdFailedToShowFullScreenContent(error:AdError){token.failed();if(valid&&key==generation)load(key)}
        }
        one.show(activity){token.earned()}
    }
    override fun close(){enable(false)}
}
