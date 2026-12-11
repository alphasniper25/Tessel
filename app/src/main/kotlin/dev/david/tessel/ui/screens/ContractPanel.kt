package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.sim.StageContract
import dev.david.tessel.ui.theme.Theme
import kotlin.math.roundToInt

@Composable
internal fun ContractPanel(difficulty: Difficulty, stage: Int, close: () -> Unit, accept: (StageContract) -> Unit) {
    val c = Theme.colors
    R4Modal("Stage $stage contracts", close, wide = true, widthFraction = .92f) {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (contract in StageContract.entries) {
                Column(Modifier.weight(1f).fillMaxHeight().r4Panel().padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FitText(contract.title, 15f, c.ink, Modifier.fillMaxWidth(), bold = true)
                    val goal = if (contract == StageContract.PURSUIT) {
                        "Defeat ${contract.requiredKills(difficulty)} enemies and clear"
                    } else contract.objective
                    FitText(goal, 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                    val damage = ((contract.damageFactor - 1f) * 100).roundToInt()
                    val adjustment = when (contract) {
                        StageContract.GLASS -> "+$damage% damage · +${contract.damageShift} HP lost per hit"
                        StageContract.HEAVY -> "$damage% damage · ${-contract.damageShift} less HP lost per hit"
                        StageContract.PURSUIT -> "+$damage% damage · ${((contract.speedFactor - 1f) * 100).roundToInt()}% movement"
                    }
                    FitText(adjustment, 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 3)
                    Spacer(Modifier.weight(1f))
                    DepotAction("Accept · ${contract.gold(difficulty)} Gold", { accept(contract) },
                        Modifier.fillMaxWidth().height(40.dp).testTag("accept-contract-${contract.id}"), primary = true)
                }
            }
        }
        FitText("One stage. Miss the objective and continue without the bonus.", 12f, c.ink2,
            Modifier.fillMaxWidth(), maxLines = 2)
    }
}
