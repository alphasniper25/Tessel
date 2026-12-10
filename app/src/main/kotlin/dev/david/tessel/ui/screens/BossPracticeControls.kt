package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.CoreRules
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.dev.DevScenario
import dev.david.tessel.ui.components.Group
import dev.david.tessel.ui.components.PrimaryButton
import dev.david.tessel.ui.components.SecondaryButton
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Space
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun BossPracticeControls(
    difficulty: Difficulty,
    onDifficulty: (Difficulty) -> Unit,
    onStartRun: (Difficulty, DevScenario) -> Unit,
) {
    val c = Theme.colors
    var bossNumber by rememberSaveable { mutableIntStateOf(1) }
    var choosingBoss by rememberSaveable { mutableStateOf(false) }
    val bossStage = bossNumber * Bestiary.BOSS_EVERY
    Group(
        "Boss practice",
        footer = "Instant solo fight. A fresh, random combat build uses estimated earnings, actual earlier shop offers, evolution choices and perks. No saved progress or account rewards.",
    ) {
        Column(Modifier.fillMaxWidth().padding(Space.x3), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SecondaryButton(
                "Boss $bossNumber · ${Bestiary.encounterName(bossStage)} · Stage $bossStage",
                { choosingBoss = !choosingBoss }, Modifier.fillMaxWidth(),
            )
            if (choosingBoss) {
                val encounters = 1..(CoreRules.STAGE / Bestiary.BOSS_EVERY)
                for (pair in encounters.chunked(2)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (number in pair) {
                            val stage = number * Bestiary.BOSS_EVERY
                            SecondaryButton("$number · ${Bestiary.encounterName(stage)} · $stage", {
                                bossNumber = number
                                choosingBoss = false
                            }, Modifier.weight(1f), tint = if (number == bossNumber) c.accent else c.ink)
                        }
                    }
                }
            }
            Segmented(Difficulty.entries.map { it.label }, difficulty.ordinal, { onDifficulty(Difficulty.entries[it]) })
            PrimaryButton(
                "Fight ${Bestiary.encounterName(bossStage)} · Random build",
                { onStartRun(difficulty, DevScenario(bossStage = bossStage, randomBossBuild = true)) },
                Modifier.fillMaxWidth(),
            )
        }
    }
}
