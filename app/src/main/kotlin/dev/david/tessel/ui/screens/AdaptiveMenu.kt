package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.david.tessel.platform.game.ScreenFit

/** Uniform, bounded density adjustment for compact landscape screens. Native
 * measurement and hit testing use the same density. Keep fontScale and
 * cutout insets; gameplay and the portrait Arsenal never use this wrapper. */
@Composable
internal fun AdaptiveMenu(content:@Composable ()->Unit){
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)){
        val d=LocalDensity.current
        val scale=ScreenFit.menuScale(maxWidth.value,maxHeight.value)
        CompositionLocalProvider(LocalDensity provides Density(d.density*scale,d.fontScale)){content()}
    }
}
