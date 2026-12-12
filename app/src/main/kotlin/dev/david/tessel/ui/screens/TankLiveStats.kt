package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Presentation scale for distance and speed. Physics and stat forecasts use world units. */
internal const val WORLD_UNITS_PER_METER = 48f

private fun displayNumber(value: Float, decimal: Boolean = false): String {
    val magnitude = abs(value)
    if (magnitude in 0f..<.01f && value != 0f) return if (value > 0f) "<0.01" else ">−0.01"
    val places = when {
        magnitude > 0f && magnitude < .1f -> 2
        magnitude > 0f && (magnitude < 1f || decimal) -> 1
        else -> return value.roundToInt().toString()
    }
    return String.format(Locale.US, "%.${places}f", value).trimEnd('0').trimEnd('.')
}

internal fun tankStatLabel(metric: TankMetric, frame: TankEvolution): String = when (metric) {
    TankMetric.DAMAGE -> when {
        frame == TankEvolution.FORTRESS -> "Full-speed blade damage"
        frame.melee -> "Ram damage"
        frame.drones -> "Drone impact damage"
        else -> "Damage per bullet"
    }
    TankMetric.SIZE -> "Bullet diameter"
    TankMetric.MAX_HP -> "Maximum HP"
    TankMetric.CRIT_POWER -> "Critical damage"
    TankMetric.SPEED -> "Movement speed"
    TankMetric.WEALTH -> "Coin gain bonus"
    TankMetric.RELOAD -> "Reload time"
    TankMetric.REGEN -> "HP regeneration"
    TankMetric.RAM_SIZE -> if (RamGeometry.weapon(frame)?.centered == true) "Ram shell diameter" else metric.label
    else -> metric.label
}

internal fun formatTankMetric(metric: TankMetric, value: Float): String {
    if (!value.isFinite()) return "—"
    return when (metric) {
        TankMetric.SIZE -> "${displayNumber(100f * value / (2f * Balance.PLAYER_RADIUS))}% of hull"
        TankMetric.RAM_REACH, TankMetric.RAM_SIZE ->
            "${String.format(Locale.US, "%.2f", value / WORLD_UNITS_PER_METER)} m"
        TankMetric.CRIT_POWER -> "${displayNumber(value * 100f)}%"
        TankMetric.RELOAD -> "${displayNumber(value, decimal = true)} s"
        TankMetric.REGEN -> "${String.format(Locale.US, "%.2f", if (value > 0f) 1f / value else 0f)} HP/s"
        else -> when (metric.unit) {
            "u/s" -> "${displayNumber(value / WORLD_UNITS_PER_METER)} m/s"
            "u" -> "${displayNumber(value / WORLD_UNITS_PER_METER)} m"
            "%" -> "${displayNumber(value)}%"
            "" -> displayNumber(value)
            else -> "${displayNumber(value)} ${metric.unit}"
        }
    }
}

private val priorityMetrics = listOf(
    TankMetric.DAMAGE, TankMetric.CRIT_CHANCE, TankMetric.CRIT_POWER, TankMetric.MAX_HP, TankMetric.SPEED,
)

internal fun tankLiveTiles(shop: ShopView): List<Pair<String, String>> {
    val data = shop.ability ?: return emptyList()
    val frame = shop.frame
    val extras = data.liveExtras
    fun metric(key: TankMetric) = data.metrics.getOrNull(key.ordinal) ?: Float.NaN
    fun formatted(key: TankMetric) = metric(key).takeIf { it.isFinite() }?.let {
        tankStatLabel(key, frame) to formatTankMetric(key, it)
    }

    val reload = metric(TankMetric.RELOAD)
    val damage = metric(TankMetric.DAMAGE)
    val expectedCritical = 1f + metric(TankMetric.CRIT_CHANCE) * .01f * (metric(TankMetric.CRIT_POWER) - 1f)
    // Older co-op views send DPS and individual shot statistics in the existing packet.
    val projectiles = if (frame.melee || frame.drones) 0 else extras?.projectilesPerVolley
        ?: (metric(TankMetric.DPS) * reload / (damage * expectedCritical))
            .takeIf { it.isFinite() }?.roundToInt() ?: 0
    return buildList {
        formatted(TankMetric.DAMAGE)?.let(::add)
        if (projectiles > 0 && reload.isFinite() && reload > 0f) {
            add("Shots per second" to displayNumber(projectiles / reload, decimal = true))
        }
        priorityMetrics.drop(1).mapNotNullTo(this, ::formatted)
        TankMetric.entries.filterNot { it in priorityMetrics }.mapNotNullTo(this, ::formatted)
        if (projectiles > 1) add("Projectiles per volley" to projectiles.toString())
        if (frame.projectileArmor > 0) add("Projectile armor" to frame.projectileArmor.toString())
        if (extras != null) {
            if (none { it.first == "Damage resistance" }) {
                add("Damage resistance" to "${displayNumber(extras.resistancePercent)}%")
            }
            if (none { it.first == "Pickup efficiency bonus" }) {
                add("Pickup efficiency bonus" to "${extras.pickupEfficiencyPercent}%")
            }
            add("Experience gain bonus" to "${extras.experiencePercent}%")
            val ability = extras.ability
            val recovery = extras.recoverySeconds
            if (ability != null && recovery != null) add(ability to "${displayNumber(recovery)} s recovery")
        }
    }
}

@Composable
fun TankShopStats(shop: ShopView, modifier: Modifier = Modifier) {
    val colors = Theme.colors
    if (shop.ability == null) {
        Text("Live stats unavailable", Type.subhead, colors.ink2)
        return
    }
    val tiles = remember(shop.ability, shop.frame) { tankLiveTiles(shop) }
    Column(modifier.fillMaxSize().testTag("tank-stats-dashboard"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LiveStatGrid(tiles, Modifier.weight(1f).fillMaxWidth())
        val effects = shop.arsenal?.activeEquipment.orEmpty()
        if (effects.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (effect in effects) FitText(effect, 12f, colors.ink, Modifier.width(214.dp).depotPanel().padding(4.dp), maxLines = 2)
            }
        }
    }
}

/** Restores the native grid's aspect-ratio scoring and same-sized cells. Balance a short row with unpainted margins. */
@Composable
private fun LiveStatGrid(tiles: List<Pair<String, String>>, modifier: Modifier) {
    if (tiles.isEmpty()) return
    BoxWithConstraints(modifier.testTag("tank-stat-grid")) {
        val gap = 4.dp
        val count = tiles.size
        val columns = (1..min(6, count)).maxByOrNull { candidate ->
            val rows = (count + candidate - 1) / candidate
            val width = (maxWidth - gap * (candidate - 1)).value / candidate
            val height = (maxHeight - gap * (rows - 1)).value / rows
            min(width / 2.5f, height)
        } ?: 1
        val rows = (count + columns - 1) / columns
        val cellWidth = with(LocalDensity.current) {
            ((maxWidth - gap * (columns - 1)) / columns).toPx().toInt().toDp()
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            var start = 0
            repeat(rows) { row ->
                val rowSize = count / rows + if (row < count % rows) 1 else 0
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                ) {
                    for ((label, value) in tiles.subList(start, start + rowSize)) {
                        LiveStatCell(label, value, Modifier.width(cellWidth).fillMaxHeight())
                    }
                }
                start += rowSize
            }
        }
    }
}

@Composable
private fun LiveStatCell(label: String, value: String, modifier: Modifier) {
    val colors = Theme.colors
    Column(
        modifier.testTag("tank-stat-tile").clip(RoundedCornerShape(8.dp)).background(colors.raised)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        FitText(label, 12f, colors.ink2, Modifier.weight(.46f).fillMaxWidth())
        FitText(value, 18f, colors.ink, Modifier.weight(.54f).fillMaxWidth(), bold = true)
    }
}
