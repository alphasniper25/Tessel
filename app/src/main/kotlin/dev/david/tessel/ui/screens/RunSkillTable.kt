package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.core.sim.xpTankMetric
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.SkillRankView
import java.util.Locale
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*

@Composable
internal fun RunSkillTable(
    shop: ShopView,
    spend: (Int, Boolean) -> Unit,
    heal: () -> Unit,
    reward: (Int) -> Unit,
    advance: () -> Unit,
    save: () -> Unit,
) {
    BackHandler(onBack = save)
    val c = Theme.colors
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
        } else {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val ranks = shop.skillRanks
                if (ranks.isEmpty()) return@BoxWithConstraints
                val columns = (1..minOf(8, ranks.size)).maxBy { count ->
                    val rows = (ranks.size + count - 1) / count
                    minOf(maxWidth.value / count / 1.65f, maxHeight.value / rows)
                }
                val rows = ranks.chunked(columns)
                val scale = (minOf(maxWidth.value / columns / 1.65f, maxHeight.value / rows.size) / 58f)
                    .coerceIn(.60f, 1.2f)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (row in rows) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (rank in row) {
                                SkillPurchaseButton(shop, rank, scale, Modifier.weight(1f).fillMaxHeight(), spend)
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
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

@Composable
private fun SkillPurchaseButton(
    shop: ShopView,
    rank: SkillRankView,
    scale: Float,
    modifier: Modifier,
    spend: (Int, Boolean) -> Unit,
) {
    val c = Theme.colors
    val promote = !rank.canBuy && rank.canPromote
    val enabled = !shop.selfReady && (rank.canBuy || promote)
    val metric = xpTankMetric(rank.id, shop.frame)
    val current = rank.preview?.current ?: metric?.let { shop.ability?.metrics?.getOrNull(it.ordinal) }
    val next = if (promote) rank.preview?.promotion else rank.preview?.nextRank
    val currentText = current?.takeIf(Float::isFinite)?.let { formatSkillValue(rank.id, metric, it, shop) }
    val nextText = next?.takeIf(Float::isFinite)?.let { formatSkillValue(rank.id, metric, it, shop) }
    val cost = if (rank.useful > 0 || promote) " · ${if (promote) 1 else rank.cost} SP" else ""
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.clip(shape).background(c.track).border(1.dp, if (enabled) c.accent else c.line, shape)
            .clickable(enabled = enabled, role = Role.Button) { spend(rank.id, promote) }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            FitText(rank.name, 9f * scale, c.ink2, Modifier.weight(1f), bold = true)
            FitText("${rank.owned}/${rank.capacity}", 8f * scale, c.ink2)
        }
        FitText(currentText ?: "—", 24f * scale, if (enabled) c.ink else c.ink2, bold = true)
        val change = if (nextText == null) "" else "→ $nextText"
        FitText((if (promote) "Improve $change" else change) + cost, 8.5f * scale, c.ink2)
    }
}

private fun formatSkillValue(id: Int, metric: TankMetric?, value: Float, shop: ShopView): String {
    fun decimal(number: Float) = String.format(Locale.US, "%.2f", number).trimEnd('0').trimEnd('.')
    return when {
        id == Upgrades.WEALTH -> "×${decimal(1f + value)}"
        id == Upgrades.PIERCE && !shop.frame.drones -> decimal(value)
        id == Upgrades.CALIBER && metric == TankMetric.SIZE -> "${decimal(value * 100f)}%"
        id == Upgrades.MULTISHOT -> "${value.toInt()} shots/volley"
        metric == TankMetric.RELOAD && value > 0f -> "${decimal(1f / value)} volleys/s"
        metric == TankMetric.DAMAGE -> decimal(value)
        metric == TankMetric.CRIT_POWER || metric == TankMetric.REGEN || metric == TankMetric.SIZE ->
            formatTankMetric(metric, value)
        metric?.unit == "u/s" -> "${decimal(value / WORLD_UNITS_PER_METER)} m/s"
        metric?.unit == "u" -> "${decimal(value / WORLD_UNITS_PER_METER)} m"
        metric?.unit == "%" -> "${decimal(value)}%"
        metric != null && metric.unit.isNotEmpty() -> "${decimal(value)} ${metric.unit}"
        else -> decimal(value)
    }
}
