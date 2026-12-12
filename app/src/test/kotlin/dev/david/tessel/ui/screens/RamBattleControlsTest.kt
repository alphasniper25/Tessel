package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.platform.game.GameSurfaceView
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class RamBattleControlsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun freeRamCommandsShowTheirStateWithoutActivatingTheClassAbility() {
        var frame by mutableStateOf(TankEvolution.SMASHER)
        var command by mutableIntStateOf(0)
        var activations = 0
        ui.setContent { TesselTheme {
            BattleControls(emptyMap(),frame,GameSurfaceView.TechniqueView(rank = 1, droneCommand = command),
                true, {}, { activations++ }, { command = it })
        } }
        val ram = ui.onNodeWithContentDescription("Ram rotation")
        ram.assertIsDisplayed().assert(state("Manual")).performClick()
        ram.assert(state("Auto Rotate")).performClick()
        ram.assert(state("Manual"))
        ui.runOnIdle { frame = TankEvolution.FORTRESS }
        ram.assertDoesNotExist()
        val saw = ui.onNodeWithContentDescription("Saw blade")
        saw.assertIsDisplayed().assert(state("Blade On")).performClick()
        saw.assert(state("Blade Off")).performClick()
        saw.assert(state("Blade On"))
        ui.runOnIdle { frame = TankEvolution.GUARDIAN }
        saw.assertDoesNotExist()
        ram.assertDoesNotExist()
        ui.runOnIdle { assertEquals(0, activations) }
    }

    private fun state(label: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,label)
}
