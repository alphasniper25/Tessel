package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.equipment.ArsenalPassive
import dev.david.tessel.core.equipment.ArsenalPassiveBranch
import dev.david.tessel.core.equipment.ArsenalRunQuote
import dev.david.tessel.core.equipment.ArsenalRunShop
import dev.david.tessel.ui.components.CoinAmount
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun ArsenalTraining(arsenal: ArsenalRunShop, canSpend: Boolean, onSpend: (Int) -> Unit) {
    val colors = Theme.colors
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight().depotPanel()
                .verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FitText("Base skills", 16f, colors.ink, Modifier.fillMaxWidth(), true)
            for (quote in arsenal.ranks) ArsenalTrainingRow(quote, canSpend, onSpend)
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().depotPanel()
                .verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FitText("Equipment skills", 16f, colors.ink, Modifier.fillMaxWidth(), true)
            if (arsenal.equipment.isEmpty()) {
                FitText("Equip items before starting a campaign to unlock their skills.",
                    14f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            } else {
                for (quote in arsenal.equipment) ArsenalTrainingRow(quote, canSpend, onSpend)
            }
        }
    }
}

@Composable
private fun ArsenalTrainingRow(quote: ArsenalRunQuote, canSpend: Boolean, onSpend: (Int) -> Unit) {
    val colors = Theme.colors
    Row(
        Modifier.fillMaxWidth().depotPanel(colors.raised).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FitText("${quote.title} · ${quote.owned}", 14f, colors.ink, Modifier.fillMaxWidth(), true)
            FitText(quote.effect, 12f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        }
        ArsenalPurchaseButton(quote, canSpend, onSpend, Modifier.width(101.dp))
    }
}

@Composable
private fun ArsenalPurchaseButton(
    quote: ArsenalRunQuote,
    canSpend: Boolean,
    onSpend: (Int) -> Unit,
    modifier: Modifier,
) {
    val blocked = quote.blocked
    val label = when {
        quote.acquired || blocked == "Max rank" -> blocked ?: "Owned"
        !canSpend -> "Stage shop only"
        else -> blocked ?: "Buy · ${quote.price} coins"
    }
    DepotAction(label, { onSpend(quote.action) }, modifier.height(40.dp).testTag("arsenal-buy-${quote.action}"),
        enabled = canSpend && blocked == null, primary = blocked == null)
}

@Composable
internal fun ArsenalPassivesScreen(
    arsenal: ArsenalRunShop,
    coins: Int,
    canSpend: Boolean,
    onSpend: (Int) -> Unit,
    onBack: () -> Unit,
    backLabel: String,
) {
    val colors = Theme.colors
    BackHandler(onBack = onBack)
    AdaptiveMenu {
        Column(Modifier.fillMaxSize().background(colors.ground).menuBackGesture(onBack).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DepotAction(backLabel, onBack, Modifier.width(70.dp).fillMaxHeight())
                FitText("Campaign passives", 19f, colors.ink, Modifier.weight(1f), true)
                CoinAmount(coins)
            }
            ArsenalPassives(arsenal, canSpend, onSpend)
        }
    }
}

private val passivePositions = ArsenalPassive.entries.map { node ->
    val x = .15f + node.depth * .125f
    val y = .16f + node.depth * .13f
    val right = node.branch == ArsenalPassiveBranch.FIRING || node.branch == ArsenalPassiveBranch.MOBILITY
    val bottom = node.branch == ArsenalPassiveBranch.SURVIVAL || node.branch == ArsenalPassiveBranch.MOBILITY
    Offset(if (right) .5f + x else .5f - x, if (bottom) .5f + y else .5f - y)
}

@Composable
internal fun ArsenalPassives(arsenal: ArsenalRunShop, canSpend: Boolean, onSpend: (Int) -> Unit) {
    val colors = Theme.colors
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val choice = arsenal.passives[selected]
    val passive = ArsenalPassive.entries[selected]
    Row(Modifier.fillMaxSize().testTag("arsenal-passives"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.weight(.68f).fillMaxHeight().depotPanel().padding(horizontal = 4.dp)) {
            val nodeWidth = (maxWidth * .19f).coerceAtMost(96.dp)
            val nodeHeight = (maxHeight * .125f).coerceIn(23.dp, 38.dp)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Free passive hub" }) {
                val hub = center
                fun anchor(pos: Offset) = Offset(pos.x * size.width, pos.y * size.height)
                drawCircle(colors.accent, 7.dp.toPx(), hub)
                for (node in ArsenalPassive.entries) {
                    val start = node.previous?.let { anchor(passivePositions[it.ordinal]) } ?: hub
                    val end = anchor(passivePositions[node.ordinal])
                    drawLine(if (arsenal.passives[node.ordinal].acquired) colors.accent else colors.line,
                        start, end, 2.dp.toPx())
                }
            }
            for (node in ArsenalPassive.entries) {
                val pos = passivePositions[node.ordinal]
                val quote = arsenal.passives[node.ordinal]
                DepotAction(node.title, { selected = node.ordinal },
                    Modifier.offset(maxWidth * pos.x - nodeWidth / 2, maxHeight * pos.y - nodeHeight / 2)
                        .width(nodeWidth).height(nodeHeight).testTag("arsenal-passive-${node.ordinal}"),
                    primary = selected == node.ordinal || quote.acquired)
            }
        }
        Column(
            Modifier.weight(.32f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val branch = passive.branch.name.lowercase().replaceFirstChar { it.uppercase() }
            FitText("$branch · ${arsenal.passives.count { it.acquired }} / ${ArsenalPassive.entries.size} owned",
                14f, colors.accent, Modifier.fillMaxWidth())
            FitText(choice.title, 19f, colors.ink, Modifier.fillMaxWidth(), true)
            FitText(choice.effect, 15f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 3)
            ArsenalPurchaseButton(choice, canSpend, onSpend, Modifier.fillMaxWidth())
        }
    }
}
