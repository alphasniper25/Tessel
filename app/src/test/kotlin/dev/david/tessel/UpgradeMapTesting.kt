package dev.david.tessel

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades

internal fun ComposeContentTestRule.inspectUpgrade(frame: TankEvolution, upgrade: Int) {
    val actions = onNodeWithTag("upgrade-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
    val inspect = actions.single { it.label == "Inspect " + Upgrades.cardName(upgrade, frame) }
    runOnIdle { check(inspect.action()) }
}
