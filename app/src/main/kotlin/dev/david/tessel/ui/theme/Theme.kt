package dev.david.tessel.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import dev.david.tessel.design.MenuTheme

private val LocalColors = staticCompositionLocalOf { MenuTheme.ORIGINAL.toColors() }

@Composable
fun TesselTheme(theme: MenuTheme = MenuTheme.ORIGINAL, content: @Composable () -> Unit) {
    val colors = remember(theme) { theme.toColors() }
    CompositionLocalProvider(LocalColors provides colors, content = content)
}

object Theme {
    val colors: Colors
        @Composable @ReadOnlyComposable
        get() = LocalColors.current
}
