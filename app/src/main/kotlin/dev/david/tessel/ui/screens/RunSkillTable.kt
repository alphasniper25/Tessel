package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.core.sim.xpTankMetric
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.SkillRankView
import java.util.Locale
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*

private val groups = listOf(
    "Damage" to listOf(0, 11, 19), "Rate" to listOf(1, 18, 29),
    "Reach" to listOf(3, 5, 26), "Power" to listOf(2, 4, 16, 30),
    "Size" to listOf(10), "Critical" to listOf(27, 28), "Hull" to listOf(7, 21),
    "Recovery" to listOf(12, 13, 17), "Guard" to listOf(15, 24, 25, 31),
    "Speed" to listOf(6, 14, 33), "Collect" to listOf(9, 32),
    "XP yield" to listOf(8, 20, 22, 23),
)

@Composable
internal fun RunSkillTable(
    shop: ShopView,
    spend: (Int, Boolean) -> Unit,
    heal: () -> Unit,
    reward: (Int) -> Unit,
    advance: () -> Unit,
    save: () -> Unit,
) {
    var selected by remember(shop.stage) { mutableIntStateOf(-1) }
    BackHandler { if (selected >= 0) selected = -1 else save() }
    val c = Theme.colors
    val focused = groups.getOrNull(selected)
    val ranks = shop.skillRanks.associateBy { it.id }
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Stage ${shop.stage} · ${shop.frame.label}", Type.headline, c.ink, Modifier.weight(1f))
            Text("LV ${shop.runLevel} · ${shop.skillPoints} SP", Type.headline, c.accent)
        }
        if (shop.perkOffers.isNotEmpty()) {
            Text("Choose your stage reward", Type.subhead, c.ink)
            for (choice in shop.perkOffers) {
                DepotAction(choice.name, { reward(choice.id) }, Modifier.fillMaxWidth().height(38.dp))
            }
            Spacer(Modifier.weight(1f))
        } else if (focused == null) {
            for ((row, cards) in groups.chunked(4).withIndex()) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for ((column, group) in cards.withIndex()) {
                        val actions = group.second.mapNotNull(ranks::get)
                        val owned = actions.sumOf { it.owned }
                        val cap = actions.sumOf { it.capacity }
                        val summary = actions.firstNotNullOfOrNull { it.statLine(shop) }
                        val label = "${group.first}\n${summary ?: "$owned/$cap · ${actions.sumOf { it.useful }} left"}"
                        DepotAction(label, { selected = row * 4 + column },
                            Modifier.weight(1f).fillMaxHeight(), enabled = actions.isNotEmpty())
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DepotAction("Skill table", { selected = -1 }, Modifier.height(36.dp))
                Text(focused.first, Type.headline, c.ink)
            }
            for (action in focused.second.mapNotNull(ranks::get)) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("${action.name} · ${action.owned}/${action.capacity} · ${action.useful} LEFT",
                            Type.subhead, c.ink, maxLines = 1)
                        action.statLine(shop)?.let { Text(it, Type.footnote, c.accent, maxLines = 1) }
                        if (action.canPromote) action.statLine(shop, promotion = true)?.let {
                            Text("Improve: $it", Type.footnote, c.ink2, maxLines = 1)
                        }
                        Text(action.effect, Type.footnote, c.ink2, maxLines = 2)
                    }
                    SecondaryButton("Rank · ${action.cost} SP", { spend(action.id, false) }, enabled = action.canBuy && !shop.selfReady)
                    if (action.canPromote && !shop.selfReady) {
                        SecondaryButton("Improve · 1 SP", { spend(action.id, true) })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DepotAction("Save and leave", save, Modifier.weight(1f).height(42.dp))
            DepotAction("Repair +${shop.healAmount}", heal, Modifier.weight(1f).height(42.dp), enabled = shop.canHeal && !shop.selfReady)
            DepotAction(if (!shop.coop) "Next stage" else if (shop.selfReady) "Cancel ready" else "Ready", advance, Modifier.weight(1f).height(42.dp), enabled = shop.perkOffers.isEmpty(), primary = true)
        }
    }
}

private fun SkillRankView.statLine(shop: ShopView, promotion: Boolean = false): String? {
    val metric = xpTankMetric(id, shop.frame)
    val current = preview?.current ?: metric?.let { shop.ability?.metrics?.getOrNull(it.ordinal) } ?: return null
    if (!current.isFinite()) return null
    val currentText = formatSkillValue(id, metric, current)
    val next = if (promotion) preview?.promotion else preview?.nextRank
    return if (next != null && next.isFinite()) {
        "$currentText → ${formatSkillValue(id, metric, next)}"
    } else if (!promotion) currentText else null
}

private fun formatSkillValue(id: Int, metric: TankMetric?, value: Float): String {
    fun decimal(number: Float) = String.format(Locale.US, "%.2f", number).trimEnd('0').trimEnd('.')
    return when {
        id == Upgrades.WEALTH -> "${decimal(value)} XP/drop"
        id == Upgrades.MULTISHOT -> "${value.toInt()} shots/volley"
        metric == TankMetric.RELOAD && value > 0f -> "${decimal(1f / value)} volleys/s"
        metric == TankMetric.DAMAGE -> "${decimal(value)} dmg"
        metric == TankMetric.CRIT_POWER || metric == TankMetric.REGEN || metric == TankMetric.SIZE ->
            formatTankMetric(metric, value)
        metric?.unit == "u/s" -> "${decimal(value / WORLD_UNITS_PER_METER)} m/s"
        metric?.unit == "u" -> "${decimal(value / WORLD_UNITS_PER_METER)} m"
        metric?.unit == "%" -> "${decimal(value)}%"
        metric != null && metric.unit.isNotEmpty() -> "${decimal(value)} ${metric.unit}"
        else -> decimal(value)
    }
}
