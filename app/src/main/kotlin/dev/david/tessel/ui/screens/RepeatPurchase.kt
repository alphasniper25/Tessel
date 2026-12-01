package dev.david.tessel.ui.screens

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*

/** A short tap buys once. Holding repeats the current quote until the button is disabled or released. */
@Composable
internal fun Modifier.repeatPurchase(enabled:Boolean,action:()->Unit):Modifier {
    val latest by rememberUpdatedState(action)
    return this.semantics {
        role=Role.Button
        if(!enabled)disabled()
        onClick {if(enabled)latest();enabled}
    }.onKeyEvent { e->
        val activate=e.key==Key.Enter || e.key==Key.Spacebar || e.key==Key.DirectionCenter
        if(activate && enabled && e.type==KeyEventType.KeyUp)latest()
        activate && enabled
    }.focusable(enabled).pointerInput(enabled){
        if(!enabled)return@pointerInput
        awaitEachGesture {
            awaitFirstDown().consume()
            var wait=viewConfiguration.longPressTimeoutMillis
            var count=0
            while(true){
                val released=withTimeoutOrNull(wait){
                    val up=waitForUpOrCancellation()
                    up?.consume()
                    up!=null
                }
                if(released!=null){
                    if(released && count==0)latest()
                    break
                }
                latest()
                count++
                wait=(220L-18L*count).coerceAtLeast(58L)
            }
        }
    }
}
