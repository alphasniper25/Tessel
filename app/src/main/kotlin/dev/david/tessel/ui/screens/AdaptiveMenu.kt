package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import dev.david.tessel.platform.game.ScreenFit

/** Uniform, bounded density adjustment for compact landscape screens. Native
 * measurement and hit testing use the same density. Keep fontScale and
 * cutout insets; gameplay never uses this wrapper. */
@Composable
internal fun AdaptiveMenu(content:@Composable ()->Unit){
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)){
        val d=LocalDensity.current
        val scale=ScreenFit.menuScale(maxWidth.value,maxHeight.value)
        CompositionLocalProvider(LocalDensity provides Density(d.density*scale,d.fontScale)){content()}
    }
}

@Composable
internal fun Modifier.slideTabs(page:Int,count:Int,select:(Int)->Unit):Modifier {
    val latest by rememberUpdatedState(select)
    return pointerInput(page,count){
        var distance=0f
        detectHorizontalDragGestures(onDragStart={distance=0f},onDragEnd={
            val step=when{distance < -40.dp.toPx()->1;distance > 40.dp.toPx()->-1;else->0}
            if(step!=0)latest((page+step).coerceIn(0,count-1))
        }){change,dx->distance+=dx;change.consume()}
    }
}

internal fun Modifier.menuBackGesture(back:()->Unit):Modifier=pointerInput(back){
    awaitEachGesture {
        val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
        if(down.position.x>22.dp.toPx())return@awaitEachGesture
        var slide=false
        var complete=false
        do {
            val p=awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull{it.id==down.id}?:break
            val offset=p.position-down.position
            if(!slide && kotlin.math.abs(offset.y)>14.dp.toPx())break
            if(offset.x>14.dp.toPx())slide=true
            if(slide)p.consume()
            complete=slide && offset.x>66.dp.toPx()
        }while(p.pressed)
        if(complete)back()
    }
}
