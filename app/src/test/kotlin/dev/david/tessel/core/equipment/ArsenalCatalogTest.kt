package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.TankEvolution
import org.junit.Assert.*
import org.junit.Test

class ArsenalCatalogTest {
    @Test fun rollsRepeatWithinEachSlotAndGrade() {
        val definitions = mutableSetOf<ArsenalArchetype>()
        for (slot in ArsenalSlot.entries) {
            for (grade in ArsenalRarity.entries) {
                for (seed in 1L..20L) {
                    val item = ArsenalCatalog.generate(1, seed, slot, grade)
                    assertEquals(slot, item.slot)
                    assertEquals(grade, item.rarity)
                    assertTrue(item.percent in grade.rollRange)
                    assertTrue(item.modifiers.isNotEmpty())
                    assertEquals(grade.modifierCapacity, item.modifierCapacity)
                    assertTrue(item.modifiers.all {
                        ArsenalCatalog.canRollModifier(slot, it.stat) && it.value in it.stat.rollRange(grade)
                    })
                    assertEquals(item, ArsenalCatalog.generate(1, seed, slot, grade))
                    definitions.add(item.archetype)
                }
            }
        }
        assertEquals(ArsenalArchetype.entries.toSet(), definitions)
        val distribution = (1..100).groupingBy(ArsenalCatalog::dailyRarity).eachCount()
        assertEquals(ArsenalRarity.entries.associateWith { it.dailyOdds }, distribution)
    }

    @Test fun maximumAndEmptyRollsStayWithinTheRarityAndCategoryEligibility() {
        val duplicates = mutableSetOf<ArsenalStat>()
        for (slot in ArsenalSlot.entries) for (rarity in ArsenalRarity.entries) {
            val empty = ArsenalCatalog.generate(1, 45, slot, rarity, modifierCount = 0)
            val full = ArsenalCatalog.generate(1, 45, slot, rarity, modifierCount = 6, maxValues = true)
            assertEquals(empty.archetype, full.archetype)
            assertEquals(empty.rarity, full.rarity)
            assertEquals(full.modifierCapacity, full.modifiers.size)
            assertTrue(empty.modifiers.isEmpty())
            for (modifier in full.modifiers) {
                assertTrue(ArsenalCatalog.canRollModifier(slot, modifier.stat))
                assertEquals(modifier.stat.rollRange(rarity).last, modifier.value)
            }
            duplicates += full.modifiers.groupingBy { it.stat }.eachCount().filterValues { it > 1 }.keys
        }
        assertTrue(duplicates.isNotEmpty())
    }

    @Test fun specializationReevaluatesAfterEvolutionAndKeepsUniversalModifier() {
        val item = ArsenalItem(1, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.COMMON, 3)
        val loadout = ArsenalLoadout(listOf(item))
        assertEquals(3, loadout.bonus(ArsenalStat.DAMAGE, TankEvolution.BASIC))
        assertEquals(3, loadout.bonus(ArsenalStat.DAMAGE, TankEvolution.PRISM))
        assertEquals(0, loadout.bonus(ArsenalStat.RANGE, TankEvolution.BASIC))
        assertEquals(3, loadout.bonus(ArsenalStat.RANGE, TankEvolution.PRISM))
        val summaries = item.combinedModifiers().associateBy { it.stat }
        assertNull(summaries.getValue(ArsenalStat.DAMAGE).condition)
        assertEquals(ArsenalAffinity.PRISM, summaries.getValue(ArsenalStat.RANGE).condition)
    }

    @Test fun duplicateModifierSummaryUsesTheCombatCapAndReducedStacking() {
        val item = ArsenalItem(
            1, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.MYTHIC, 9,
            modifiers = List(6) { ArsenalModifier(ArsenalStat.DAMAGE, 12) },
        )
        val combined = item.combinedModifiers().single()
        val loadout = ArsenalLoadout(listOf(item))
        assertEquals(ArsenalStat.DAMAGE, combined.stat)
        assertEquals(loadout.balancedBonus(combined.stat, TankEvolution.BASIC), combined.value, .0001f)
        assertTrue(combined.value < 72f)
    }

    @Test fun mixedFusionWarnsForHigherMaterialsAndMythicCapsOutput() {
        val materials = listOf(
            ArsenalItem(1, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.MYTHIC, 9),
            ArsenalItem(2, ArsenalArchetype.IMPACT_ARMOR, ArsenalRarity.COMMON, 2),
        )
        val inventory = ArsenalInventory(items = materials.associateBy { it.id }, nextId = 3)
        val quote = inventory.fusionQuote(listOf(2, 1))!!
        assertEquals(ArsenalRarity.UNCOMMON, quote.output.rarity)
        assertTrue(quote.consumesHigherRarity)
        assertTrue(quote.gold > 0)
        assertEquals(quote, inventory.fusionQuote(listOf(1, 2)))
        assertNull(inventory.fusionQuote(listOf(1, 1)))
        assertNull(inventory.fusionQuote(listOf(1, 2, 3)))
        val mythic = inventory.copy(items = materials.associate { it.id to it.copy(rarity = ArsenalRarity.MYTHIC, percent = 9) })
        assertEquals(ArsenalRarity.MYTHIC, mythic.fusionQuote(listOf(1, 2))!!.output.rarity)
    }
}
