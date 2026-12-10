package dev.david.tessel.ui.screens

import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GearSortingTest {
    @Test fun rarityCycleIncludesEveryItemAndBreaksTiesById() {
        val items = listOf(
            item(3, ArsenalArchetype.RALLY_TRACKS, ArsenalRarity.COMMON),
            item(2, ArsenalArchetype.RALLY_TRACKS, ArsenalRarity.MYTHIC),
            item(1, ArsenalArchetype.RALLY_TRACKS, ArsenalRarity.MYTHIC),
        )
        val highest = GearRarityOrder.Unranked.next()
        val lowest = highest.next()
        val shuffle = lowest.next()
        assertEquals(GearRarityOrder.Highest, highest)
        assertEquals(GearRarityOrder.Lowest, lowest)
        assertEquals(GearRarityOrder.Shuffle, shuffle)
        assertEquals(highest, shuffle.next())
        assertEquals(listOf(1L, 2L, 3L), sortGear(items, highest, false, 0).map { it.id })
        assertEquals(listOf(3L, 1L, 2L), sortGear(items, lowest, false, 0).map { it.id })
    }

    @Test fun effectGroupsUseStatsAndAffinityForGameplayAndSlotForVisuals() {
        val items = listOf(
            item(1, ArsenalArchetype.SURGE_ENGINE, ArsenalRarity.COMMON),
            item(2, ArsenalArchetype.RALLY_TRACKS, ArsenalRarity.RARE),
            item(3, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.MYTHIC),
            item(4, ArsenalArchetype.PULSE_EXHAUST, ArsenalRarity.MYTHIC),
            item(5, ArsenalArchetype.SPOKED_VENTS, ArsenalRarity.RARE),
            item(6, ArsenalArchetype.SPOKED_VENTS, ArsenalRarity.COMMON),
        ).reversed()
        val grouped = sortGear(items, GearRarityOrder.Unranked, true, 0)
        val highest = sortGear(items, GearRarityOrder.Highest, true, 0)
        val lowest = sortGear(items, GearRarityOrder.Lowest, true, 0)
        assertEquals(listOf(2L, 3L, 1L, 5L, 6L, 4L), grouped.map { it.id })
        assertEquals(listOf(3L, 2L, 1L, 5L, 6L, 4L), highest.map { it.id })
        assertEquals(listOf(2L, 3L, 1L, 6L, 5L, 4L), lowest.map { it.id })
    }

    @Test fun shuffleKeepsRelativeOrderThroughFilteringAndUsesTheCurrentSeed() {
        val items = (1L..16L).map { item(it, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.COMMON) }
        val filtered = items.filter { it.id % 2 == 0L }
        val shuffled = sortGear(items, GearRarityOrder.Shuffle, false, 21)
        assertEquals(shuffled, sortGear(items.reversed(), GearRarityOrder.Shuffle, false, 21))
        assertEquals(shuffled.filter { it in filtered }, sortGear(filtered, GearRarityOrder.Shuffle, false, 21))
        assertEquals(shuffled, sortGear(items, GearRarityOrder.Shuffle, true, 21))
        assertNotEquals(shuffled, sortGear(items, GearRarityOrder.Shuffle, false, 22))
    }

    private fun item(id: Long, archetype: ArsenalArchetype, rarity: ArsenalRarity) =
        ArsenalItem(id, archetype, rarity, rarity.rollRange.first)
}
