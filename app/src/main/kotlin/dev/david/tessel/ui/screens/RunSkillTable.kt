package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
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

private enum class SkillGroup(val title: String, vararg val ids: Int) {
    DAMAGE("Damage", Upgrades.DAMAGE),
    TIMING("Fire rate", Upgrades.FIRE_RATE),
    BALLISTICS("Ballistics", Upgrades.RANGE, Upgrades.VELOCITY, Upgrades.PIERCE),
    PATTERN("Shot pattern", Upgrades.MULTISHOT, Upgrades.CALIBER),
    CRITICAL("Critical hits", Upgrades.CRITICAL_CHANCE, Upgrades.CRITICAL_DAMAGE),
    CANNON("Cannon", Upgrades.CANNON_CYCLE, Upgrades.CANNON_PAYLOAD),
    DRONES("Drones", Upgrades.DRONE_POWER, Upgrades.DRONE_SPEED, Upgrades.DRONE_RELAY),
    IMPACT("Impact & shield", Upgrades.RAM_DAMAGE, Upgrades.SHIELD_RECHARGE),
    MOBILITY("Mobility", Upgrades.SPEED),
    HULL("Hull", Upgrades.MAX_HEALTH),
    RECOVERY("Recovery", Upgrades.REGEN, Upgrades.HEAL_POWER),
    GROWTH("Growth", Upgrades.WEALTH),
    PICKUP("Pickup", Upgrades.MAGNET),
}

private data class SkillCategory(val group: SkillGroup, val ranks: List<SkillRankView>)

@Composable
internal fun RunSkillTable(
    shop: ShopView,
    spend: (Int, Boolean) -> Unit,
    heal: () -> Unit,
    reward: (Int) -> Unit,
    advance: () -> Unit,
    save: () -> Unit,
) {
    var openGroup by rememberSaveable { mutableStateOf<String?>(null) }
    val ranksById = shop.skillRanks.filter {
        (it.capacity > 0 || it.owned > 0) && Upgrades.offeredForXp(it.id) && !Upgrades.isReserve(it.id)
    }.associateBy { it.id }
    val categories = SkillGroup.entries.mapNotNull { group ->
        group.ids.asIterable().mapNotNull(ranksById::get).takeIf { it.isNotEmpty() }?.let { SkillCategory(group, it) }
    }
    val selected = categories.firstOrNull { it.group.name == openGroup }.takeIf { shop.perkOffers.isEmpty() }
    BackHandler { if (selected == null) save() else openGroup = null }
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
            val workspace = Modifier.weight(1f).fillMaxWidth()
            if (selected != null) {
                Column(workspace, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.height(36.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FitText(selected.group.title, 19f, c.ink, Modifier.weight(1f), bold = true)
                        DepotAction("All skills", { openGroup = null }, Modifier.width(116.dp).fillMaxHeight())
                    }
                    SkillGrid(selected.ranks, Modifier.weight(1f).fillMaxWidth()) { rank, cell ->
                        SkillPurchaseButton(shop, rank, cell, spend, showDescription = true)
                    }
                }
            } else if (categories.isEmpty()) {
                Box(workspace, contentAlignment = Alignment.Center) {
                    Text("No skills available", Type.subhead, c.ink2)
                }
            } else {
                SkillGrid(categories, workspace) { category, cell ->
                    Column(cell.testTag("run-skill-group"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (category.ranks.size > 1) {
                            Row(Modifier.fillMaxWidth().height(23.dp).clip(RoundedCornerShape(4.dp)).background(c.raised)
                                .testTag("run-skill-group-${category.group.name.lowercase()}")
                                .clickable(role = Role.Button, onClickLabel = "Open ${category.group.title}") {
                                    openGroup = category.group.name
                                }.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                FitText(category.group.title, 11f, c.ink, Modifier.weight(1f), bold = true)
                                FitText("${category.ranks.size} ›", 11f, c.accent, bold = true)
                            }
                        }
                        SkillPurchaseButton(shop, category.ranks.first(), Modifier.weight(1f).fillMaxWidth(), spend)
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
private fun <T> SkillGrid(items: List<T>, modifier: Modifier, content: @Composable (T, Modifier) -> Unit) {
    BoxWithConstraints(modifier) {
        val columns = minOf(items.size, if (maxWidth < 550.dp) 3 else 4)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (row in items.chunked(columns)) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (item in row) content(item, Modifier.weight(1f).fillMaxHeight())
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun SkillPurchaseButton(
    shop: ShopView,
    rank: SkillRankView,
    modifier: Modifier,
    spend: (Int, Boolean) -> Unit,
    showDescription: Boolean = false,
) {
    val c = Theme.colors
    val remaining = (rank.capacity - rank.owned).coerceAtLeast(0)
    val purchase = remaining > 0 && rank.canBuy && shop.skillPoints >= rank.cost
    val promote = !purchase && rank.canPromote && shop.skillPoints > 0
    val atCurrentLimit = remaining > 0 && rank.useful <= 0 && !purchase
    val enabled = !shop.selfReady && (purchase || promote)
    val metric = xpTankMetric(rank.id, shop.frame)
    val current = rank.preview?.current ?: metric?.let { shop.ability?.metrics?.getOrNull(it.ordinal) }
    val next = if (promote) rank.preview?.promotion else rank.preview?.nextRank
    val currentText = current?.takeIf(Float::isFinite)?.let { formatSkillValue(rank.id, metric, it, shop) }
    val nextText = next?.takeIf(Float::isFinite)?.let { formatSkillValue(rank.id, metric, it, shop) }
    val cost = if (promote) 1 else rank.cost
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.clip(shape).background(c.surface).border(1.dp, if (enabled) c.accent.copy(alpha = .65f) else c.line, shape)
            .testTag("run-skill-rank-${rank.id}")
            .clickable(enabled = enabled, role = Role.Button,
                onClickLabel = if (promote) "Promote ${rank.name}" else "Buy ${rank.name} rank") { spend(rank.id, promote) }
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(13.dp)) {
                upgradeGlyph(rank.id, center, size.minDimension * .4f, if (enabled) c.accent else c.ink2)
            }
            FitText(rank.name, 12f, c.ink, Modifier.weight(1f), bold = true)
            FitText("${rank.owned} / ${rank.capacity}", 12f, c.ink, bold = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            FitText(currentText ?: "—", 18f, c.ink, Modifier.weight(1f), bold = true)
            if (rank.gearBonus != null && rank.gearBonus > 0) FitText("Gear +${rank.gearBonus}", 10f, c.ink2)
            FitText(if (remaining == 0) "MAXED" else "$remaining LEFT", 10f, if (remaining == 0) c.accent else c.ink2, bold = true)
            if (remaining > 0 || promote) {
                FitText(if (promote) "Promote" else "+", if (promote) 10f else 17f,
                    if (enabled) c.accent else c.ink3,
                    Modifier.background(if (enabled) c.pill else c.track, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp),
                    bold = true)
            }
        }
        if (remaining > 0 || promote) {
            val effect = when {
                atCurrentLimit && !promote -> "At current limit"
                nextText != null -> "→ $nextText"
                else -> rank.effect
            }
            FitText("$effect · $cost SP", 10.5f, c.ink2, Modifier.fillMaxWidth())
        }
        if (showDescription && rank.effect.isNotBlank() && (nextText != null || remaining == 0 || atCurrentLimit)) {
            FitText(rank.effect, 13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        }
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
