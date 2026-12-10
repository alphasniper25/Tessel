package dev.david.tessel.ui.screens

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
    items: List<ArsenalItem>, rarity: GearRarityOrder, groupEffects: Boolean, shuffleSeed: Long,
): List<ArsenalItem> {
    val order = when (rarity) {
        GearRarityOrder.Unranked -> compareBy<ArsenalItem> { it.id }
        GearRarityOrder.Highest -> compareByDescending<ArsenalItem> { it.rarity.id }
        GearRarityOrder.Lowest -> compareBy<ArsenalItem> { it.rarity.id }
        GearRarityOrder.Shuffle -> {
            val shuffledRanks = items.associate { it.id to Rng(shuffleSeed xor it.id).nextLong() }
            compareBy<ArsenalItem> { shuffledRanks.getValue(it.id) }
        }
    }.thenBy { it.id }
    if (!groupEffects) return items.sortedWith(order)

    // Gameplay effects share a group when their innate stat and conditional bonus match.
    // Visual equipment has no gameplay stat and groups by the exact effect slot instead.
    val byEffect = compareBy<ArsenalItem>(
        { !it.archetype.gameplay },
        { it.archetype.stat.takeIf { _ -> it.archetype.gameplay } },
        { it.archetype.affinity.takeIf { _ -> it.archetype.gameplay } },
        { it.slot.takeUnless { _ -> it.archetype.gameplay } },
    )
    return items.sortedWith(byEffect.then(order))
}

internal class GearSortState {
    var rarity by mutableStateOf(GearRarityOrder.Unranked)
        private set
    var groupEffects by mutableStateOf(false)
        private set
    var shuffleSeed by mutableLongStateOf(0L)
        private set

    fun cycleRarity() {
        rarity = rarity.next()
        if (rarity == GearRarityOrder.Shuffle) shuffleSeed = Random.nextLong()
    }

    fun toggleEffects() {
        groupEffects = !groupEffects
    }

    companion object {
        val Saver = listSaver<GearSortState, Any>(
            save = { listOf(it.rarity.name, it.groupEffects, it.shuffleSeed) },
            restore = { saved ->
                GearSortState().apply {
                    rarity = GearRarityOrder.valueOf(saved[0] as String)
                    groupEffects = saved[1] as Boolean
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
    sort: GearSortState, tag: String, rarityModifier: Modifier, effectModifier: Modifier, enabled: Boolean,
    onChange: () -> Unit = {},
) {
    DepotAction(sort.rarity.label, {
        onChange()
        sort.cycleRarity()
    }, rarityModifier.testTag("$tag-rarity"), enabled = enabled)
    DepotAction(if (sort.groupEffects) "Effect: Grouped" else "Effect: Off", {
        onChange()
        sort.toggleEffects()
    }, effectModifier.testTag("$tag-effect"), enabled = enabled, primary = sort.groupEffects)
}
