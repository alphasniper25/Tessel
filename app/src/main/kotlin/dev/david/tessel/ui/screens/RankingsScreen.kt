package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.platform.account.RankingsPreview
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun RankingsScreen(preview: RankingsPreview? = null, onBack: () -> Unit) {
    val c = Theme.colors
    var period by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var difficulty by rememberSaveable { mutableIntStateOf(Difficulty.NORMAL.ordinal) }
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout)
            .padding(8.dp).testTag("rankings-screen"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            DepotAction("Home", onBack, Modifier.width(78.dp).fillMaxHeight())
            FitText("Global Rankings", 21f, c.ink, Modifier.weight(1f), bold = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Segmented(listOf("Weekly", "Monthly"), period, { period = it }, Modifier.weight(1f))
            Segmented(listOf("Solo", "Multiplayer"), mode, { mode = it }, Modifier.weight(1f))
        }
        Segmented(Difficulty.entries.map { it.name.lowercase().replaceFirstChar(Char::uppercaseChar) },
            difficulty, { difficulty = it }, Modifier.fillMaxWidth())
        Box(Modifier.fillMaxWidth().weight(1f).r4Panel().padding(12.dp), contentAlignment = Alignment.Center) {
            if (preview == null) {
                FitText("Online rankings are unavailable. Offline campaigns are available.", 16f, c.ink2,
                    maxLines = 2)
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FitText("Test rankings · Ends ${preview.endsAt}", 15f, c.accent, Modifier.fillMaxWidth())
                    for (entry in preview.entries)
                        FitText("#${entry.rank}  ${entry.alias} · Stage ${entry.stage} · ${entry.score}", 14f, c.ink,
                            Modifier.fillMaxWidth())
                }
            }
        }
    }
}
