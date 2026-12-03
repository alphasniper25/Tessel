package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.platform.game.GameSurfaceView
import dev.david.tessel.platform.store.*
import dev.david.tessel.ui.theme.*
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35],qualifiers="w914dp-h411dp-land-night-240dpi")
class PauseGlyphTest {
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()

    @Test fun pauseBarsScaleTogetherAndStayInsideEveryRotatedShape() {
        var placement by mutableStateOf(ButtonPlacement(.5f,.5f))
        var ink=0
        var taps=0
        ui.setContent { TesselTheme {
            ink=Theme.colors.ink.toArgb()
            BattleControls(mapOf(BattleButton.PAUSE to placement),TankEvolution.BASIC,
                GameSurfaceView.TechniqueView(),false,{taps++},{})
        } }
        val node=ui.onNodeWithContentDescription("Pause")
        for(form in ButtonForm.entries) for(angle in 0 until if(form==ButtonForm.BENT) 8 else 1) {
            var smallHeight=0
            for(scale in listOf(ButtonPlacement.MIN_SCALE,ButtonPlacement.MAX_SCALE)) {
                ui.runOnIdle { placement=ButtonPlacement(.5f,.5f,scale,form,angle) }
                val image=node.captureToImage().asAndroidBitmap()
                val xs=mutableSetOf<Int>()
                val ys=mutableSetOf<Int>()
                for(y in 0 until image.height) for(x in 0 until image.width) if(image.getPixel(x,y)==ink) {
                    xs.add(x);ys.add(y)
                }
                val label="$form $angle $scale"
                val span=min(image.width,image.height)
                val bend=form==ButtonForm.BENT
                val height=ys.size
                assertEquals(label,span*if(bend) .22f else .42f,height.toFloat(),3f)
                assertEquals(label,2,xs.count { it-1 !in xs })
                val shift=if(bend)span*.125f else 0f
                val radians=angle*PI/4
                assertEquals(label,image.width*.5f-shift*sin(radians).toFloat(),(xs.min()+xs.max())*.5f,2f)
                assertEquals(label,image.height*.5f+shift*cos(radians).toFloat(),(ys.min()+ys.max())*.5f,2f)
                if(scale==ButtonPlacement.MIN_SCALE) smallHeight=height else assertTrue(label,height>smallHeight*1.8f)
            }
        }
        node.performClick()
        assertEquals(1,taps)
    }
}
