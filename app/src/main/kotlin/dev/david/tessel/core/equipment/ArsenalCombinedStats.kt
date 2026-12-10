package dev.david.tessel.core.equipment

import dev.david.tessel.core.balance.GameBalance
import java.util.Locale

data class ArsenalCombinedModifier(
    val stat: ArsenalStat,
    val value: Float,
    val condition: ArsenalAffinity? = null,
) {
    fun label(): String = stat.formatValue(value) + (condition?.let { " for ${it.title}" } ?: "")
}

internal fun ArsenalStat.stack(strongest: Int, total: Int): Float =
    (strongest + (total - strongest) * GameBalance.Arsenal.Campaign.stackContribution)
        .coerceAtMost(cap.toFloat())

internal fun formatArsenalValue(value: Float): String =
    String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')

/** Unconditional totals and separate frame-dependent deltas, using the combat stacking rule. */
fun ArsenalItem.combinedModifiers(): List<ArsenalCombinedModifier> = buildList {
    for (stat in ArsenalStat.entries) {
        val rolled = modifiers.map { if (it.stat == stat) it.value else 0 }
        val innate = archetype.innatePassives.filter { it.stat == stat }
        val unconditioned = innate.filter { it.condition == null }.map { it.value }
        val baseTotal = stat.displayStack(rolled + unconditioned)
        if (baseTotal > 0) add(ArsenalCombinedModifier(stat, baseTotal))
        for (affinity in ArsenalAffinity.entries) {
            val conditioned = innate.filter { it.condition == affinity }.map { it.value }
            if (affinity.stat != stat && conditioned.isEmpty()) continue
            val combined = modifiers.mapIndexed { index, modifier ->
                rolled[index] + if (affinity.stat == stat && modifier.legacyAffinity == affinity) modifier.value else 0
            } + unconditioned + conditioned
            val delta = stat.displayStack(combined) - baseTotal
            if (delta > 0) add(ArsenalCombinedModifier(stat, delta, affinity))
        }
    }
}

private fun ArsenalStat.displayStack(values: List<Int>): Float {
    val value = stack(values.maxOrNull() ?: 0, values.sum())
    return when (this) {
        ArsenalStat.PIERCE, ArsenalStat.HEAL, ArsenalStat.UPGRADE_LUCK,
        ArsenalStat.EXPERIENCE, ArsenalStat.PICKUP_EFFICIENCY -> kotlin.math.floor(value + .0001f)
        else -> value
    }
}
