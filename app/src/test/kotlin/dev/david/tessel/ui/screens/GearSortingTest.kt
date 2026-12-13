package dev.david.tessel.ui.screens

import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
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

    @Test fun groupsUseDisplayedAffinityAndSortRarityWithinEachGroup() {
        val common = matching(100, ArsenalArchetype.SURGE_ENGINE, ArsenalRarity.COMMON, Upgrades.MAGNET)
        val rare = matching(200, ArsenalArchetype.RALLY_TRACKS, ArsenalRarity.RARE, Upgrades.MAGNET)
        val mythic = matching(300, ArsenalArchetype.PULSE_EXHAUST, ArsenalRarity.MYTHIC, Upgrades.MAGNET)
        val growth = matching(400, ArsenalArchetype.SPOKED_VENTS, ArsenalRarity.RARE, Upgrades.WEALTH)
        val range = matching(500, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.MYTHIC, Upgrades.RANGE)
        val speed = matching(600, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.COMMON, Upgrades.SPEED)
        val items = listOf(speed, common, mythic, growth, rare, range)
        assertEquals(listOf(growth, mythic, rare, common, range, speed),
            sortGear(items, GearRarityOrder.Unranked, true, 0))
        assertEquals(listOf(growth, common, rare, mythic, range, speed),
            sortGear(items, GearRarityOrder.Lowest, true, 0))
        assertEquals(listOf(growth, mythic, rare, common, range, speed),
            sortGear(items, GearRarityOrder.Highest, true, 0, TankEvolution.RAMMER))
        assertEquals(Upgrades.SPEED, ArsenalUpgradeOpportunities.affinityFor(range, TankEvolution.RAMMER))
    }

    @Test fun shuffleKeepsRelativeOrderThroughFilteringAndUsesTheCurrentSeed() {
        val items = (1L..16L).map { item(it, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.COMMON) }
        val filtered = items.filter { it.id % 2 == 0L }
        val shuffled = sortGear(items, GearRarityOrder.Shuffle, false, 21)
        assertEquals(shuffled, sortGear(items.reversed(), GearRarityOrder.Shuffle, false, 21))
        assertEquals(shuffled.filter { it in filtered }, sortGear(filtered, GearRarityOrder.Shuffle, false, 21))
        val group = sortGear(items, GearRarityOrder.Shuffle, true, 21).groupBy { it.skillAffinity }
        for ((affinity, order) in group) assertEquals(shuffled.filter { it.skillAffinity == affinity }, order)
        assertNotEquals(shuffled, sortGear(items, GearRarityOrder.Shuffle, false, 22))
    }

    private fun item(id: Long, archetype: ArsenalArchetype, rarity: ArsenalRarity) =
        ArsenalItem(id, archetype, rarity, rarity.rollRange.first)

    private fun matching(start: Long, archetype: ArsenalArchetype, rarity: ArsenalRarity, affinity: Int) =
        (start until start + 100).asSequence().map { item(it, archetype, rarity) }.first { it.skillAffinity == affinity }
}
