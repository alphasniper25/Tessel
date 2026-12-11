package dev.david.tessel.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type
import java.util.Locale
import kotlin.math.abs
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
    else -> metric.label
}

internal fun formatTankMetric(metric: TankMetric, value: Float): String {
    if (!value.isFinite()) return "—"
    return when (metric) {
        TankMetric.SIZE -> "${displayNumber(100f * value / (2f * Balance.PLAYER_RADIUS))}% of hull"
        TankMetric.CRIT_POWER -> "${displayNumber(value * 100f)}%"
        TankMetric.SPEED, TankMetric.PROJECTILE_SPEED -> "${displayNumber(value / WORLD_UNITS_PER_METER)} m/s"
        TankMetric.RANGE, TankMetric.MAGNET, TankMetric.COMMAND_RANGE, TankMetric.DRONE_SIZE ->
            "${displayNumber(value / WORLD_UNITS_PER_METER)} m"
        TankMetric.RELOAD -> "${displayNumber(value, decimal = true)} s"
        else -> when (metric.unit) {
            "%" -> "${displayNumber(value)}%"
            "" -> displayNumber(value)
            else -> "${displayNumber(value)} ${metric.unit}"
        }
    }
}

private data class StatGroup(val title: String, val values: List<Pair<String, String>>)

private fun tankStatGroups(shop: ShopView): List<StatGroup> {
    val data = shop.ability ?: return emptyList()
    val frame = shop.frame
    val extras = data.liveExtras
    fun metrics(vararg keys: TankMetric) = keys.mapNotNull { metric ->
        data.metrics[metric.ordinal].takeIf { it.isFinite() }?.let {
            tankStatLabel(metric, frame) to formatTankMetric(metric, it)
        }
    }
    val reload = data.metrics[TankMetric.RELOAD.ordinal]
    val damage = data.metrics[TankMetric.DAMAGE.ordinal]
    val expectedCritical = 1f + data.metrics[TankMetric.CRIT_CHANCE.ordinal] * .01f *
        (data.metrics[TankMetric.CRIT_POWER.ordinal] - 1f)
    // Older co-op views send DPS and individual shot statistics in the existing packet.
    val projectiles = extras?.projectilesPerVolley
        ?: (data.metrics[TankMetric.DPS.ordinal] * reload / (damage * expectedCritical))
            .takeIf { it.isFinite() }?.roundToInt() ?: 0
    val fireRate = if (projectiles > 0 && reload.isFinite() && reload > 0f) {
        listOf("Shots per second" to displayNumber(projectiles / reload, decimal = true))
    } else emptyList()
    val resistance = extras?.let { listOf("Damage resistance" to "${displayNumber(it.resistancePercent)}%") }.orEmpty()
    val accountBonuses = extras?.let {
        listOf("Pickup efficiency bonus" to "${it.pickupEfficiencyPercent}%",
            "Experience gain bonus" to "${it.experiencePercent}%")
    }.orEmpty()
    val ability = extras?.ability?.let { name ->
        extras.recoverySeconds?.let { listOf(name to "${displayNumber(it)} s recovery") }
    }.orEmpty()
    return listOf(
        StatGroup("Offense", metrics(TankMetric.DAMAGE, TankMetric.DPS, TankMetric.CRIT_CHANCE, TankMetric.CRIT_POWER) + fireRate),
        StatGroup("Projectiles", metrics(TankMetric.PROJECTILE_SPEED, TankMetric.SIZE, TankMetric.RANGE, TankMetric.PIERCE, TankMetric.RELOAD) +
            if (projectiles > 1) listOf("Projectiles per volley" to projectiles.toString()) else emptyList()),
        StatGroup("Defense", metrics(TankMetric.HP, TankMetric.MAX_HP, TankMetric.REGEN, TankMetric.SHIELD, TankMetric.RETALIATION) + resistance),
        StatGroup("Mobility", metrics(TankMetric.SPEED)),
        StatGroup("Economy and utility", metrics(TankMetric.MAGNET, TankMetric.WEALTH, TankMetric.HEAL) + accountBonuses),
        StatGroup("Tank mechanics", metrics(
            TankMetric.DRONE_COUNT, TankMetric.DRONE_HP, TankMetric.DRONE_REPLACE, TankMetric.COMMAND_RANGE,
            TankMetric.DRONE_SIZE, TankMetric.DRONE_TARGETS,
        ) + ability),
    )
}

@Composable
fun TankShopStats(shop: ShopView, modifier: Modifier = Modifier) {
    val colors = Theme.colors
    if (shop.ability == null) {
        Text("Live stats unavailable", Type.subhead, colors.ink2)
        return
    }
    val sections = remember(shop.ability, shop.frame) { tankStatGroups(shop) }
    Column(modifier.fillMaxSize().testTag("tank-stats-dashboard"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val columns = if (maxWidth >= 630.dp) 3 else 2
            val groups = sections.chunked(if (columns == 3) 2 else 3)
            Row(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                for (column in groups) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (group in column) if (group.values.isNotEmpty()) LiveStatGroup(group)
                    }
                }
            }
        }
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

@Composable
private fun LiveStatGroup(group: StatGroup) {
    val colors = Theme.colors
    Column(Modifier.fillMaxWidth().depotPanel().padding(horizontal = 8.dp, vertical = 4.dp)) {
        FitText(group.title, 14f, colors.accent, Modifier.fillMaxWidth(), bold = true)
        for ((label, value) in group.values) {
            Row(Modifier.fillMaxWidth().height(17.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                FitText(label, 12f, colors.ink2, Modifier.weight(.60f))
                FitText(value, 12f, colors.ink, Modifier.weight(.40f), bold = true)
            }
        }
    }
}
