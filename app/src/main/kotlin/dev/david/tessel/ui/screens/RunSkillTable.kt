package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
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
            LazyVerticalGrid(
                columns = GridCells.Adaptive(126.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(shop.skillRanks, key = { it.id }) { rank ->
                    val promote = rank.useful == 0 && rank.canPromote
                    SkillPurchaseButton(shop, rank, promote, spend)
                }
                items(shop.skillRanks.filter { it.useful > 0 && it.canPromote }, key = { -it.id - 1 }) { rank ->
                    SkillPurchaseButton(shop, rank, true, spend)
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
    promote: Boolean,
    spend: (Int, Boolean) -> Unit,
) {
    val title = if (promote) "Improve ${rank.name}" else rank.name
    val hasPurchase = promote || rank.useful > 0
    val cost = if (hasPurchase) " · ${if (promote) 1 else rank.cost} SP" else ""
    val preview = rank.statLine(shop, promotion = promote) ?: "${rank.owned}/${rank.capacity} ranks"
    DepotAction(
        "$title$cost\n$preview",
        { spend(rank.id, promote) },
        Modifier.height(58.dp),
        enabled = !shop.selfReady && if (promote) rank.canPromote else rank.canBuy,
    )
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
