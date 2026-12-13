package dev.david.tessel.ui.screens

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.rng.Rng
import kotlin.random.Random

internal enum class GearRarityOrder(val label: String) {
    Unranked("Rarity"),
    Highest("Rarity: Highest"),
    Lowest("Rarity: Lowest"),
    Shuffle("Rarity: Shuffle");

    fun next(): GearRarityOrder = if (this == Shuffle) Highest else entries[ordinal + 1]
}

internal fun sortGear(
    items: List<ArsenalItem>, rarity: GearRarityOrder, groupAffinities: Boolean, shuffleSeed: Long,
    frame: TankEvolution = TankEvolution.BASIC,
): List<ArsenalItem> {
    val order = when (rarity) {
        GearRarityOrder.Unranked -> if (groupAffinities) compareByDescending<ArsenalItem> { it.rarity.id }
            else compareBy<ArsenalItem> { it.id }
        GearRarityOrder.Highest -> compareByDescending<ArsenalItem> { it.rarity.id }
        GearRarityOrder.Lowest -> compareBy<ArsenalItem> { it.rarity.id }
        GearRarityOrder.Shuffle -> {
            val shuffledRanks = items.associate { it.id to Rng(shuffleSeed xor it.id).nextLong() }
            compareBy<ArsenalItem> { shuffledRanks.getValue(it.id) }
        }
    }.thenBy { it.id }
    if (!groupAffinities) return items.sortedWith(order)

    val affinities = items.associate { item ->
        item.id to Upgrades.xpName(ArsenalUpgradeOpportunities.affinityFor(item, frame), frame)
    }
    return items.sortedWith(compareBy<ArsenalItem> { affinities.getValue(it.id) }.then(order))
}

internal class GearSortState {
    var rarity by mutableStateOf(GearRarityOrder.Unranked)
        private set
    var groupAffinities by mutableStateOf(false)
        private set
    var shuffleSeed by mutableLongStateOf(0L)
        private set

    fun cycleRarity() {
        rarity = rarity.next()
        if (rarity == GearRarityOrder.Shuffle) shuffleSeed = Random.nextLong()
    }

    fun toggleAffinities() {
        groupAffinities = !groupAffinities
    }

    companion object {
        val Saver = listSaver<GearSortState, Any>(
            save = { listOf(it.rarity.name, it.groupAffinities, it.shuffleSeed) },
            restore = { saved ->
                GearSortState().apply {
                    rarity = GearRarityOrder.valueOf(saved[0] as String)
                    groupAffinities = saved[1] as Boolean
                    shuffleSeed = saved[2] as Long
                }
            },
        )
    }
}

@Composable
internal fun rememberGearSort(vararg inputs: Any?): GearSortState =
    rememberSaveable(*inputs, saver = GearSortState.Saver) { GearSortState() }

@Composable
internal fun GearSortButtons(
    sort: GearSortState, tag: String, rarityModifier: Modifier, affinityModifier: Modifier, enabled: Boolean,
    onChange: () -> Unit = {},
) {
    DepotAction(sort.rarity.label, {
        onChange()
        sort.cycleRarity()
    }, rarityModifier.testTag("$tag-rarity"), enabled = enabled)
    DepotAction(if (sort.groupAffinities) "Affinity: Grouped" else "Affinity: Off", {
        onChange()
        sort.toggleAffinities()
    }, affinityModifier.testTag("$tag-affinity"), enabled = enabled, primary = sort.groupAffinities)
}
