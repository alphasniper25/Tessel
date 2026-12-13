package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.TankEvolution
import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

class ArsenalAffinityRollTest {
    private val offense = setOf(Upgrades.DAMAGE, Upgrades.FIRE_RATE, Upgrades.PIERCE, Upgrades.CRITICAL_DAMAGE)

    @Test fun weaponAndHitSlotsMostlyRollOffenseWhileOtherSlotsRollSupport() {
        val weapons = setOf(ArsenalSlot.BARREL, ArsenalSlot.AMMO, ArsenalSlot.MUZZLE_EFFECT, ArsenalSlot.IMPACT_EFFECT)
        for (slot in ArsenalSlot.entries) {
            val count = (1L..500L).count { ArsenalCatalog.generate(it, it, slot).skillAffinity in offense }
            if (slot in weapons) assertTrue("$slot offensive rolls: $count", count in 320..430)
            else assertEquals(slot.name, 0, count)
        }
    }

    @Test fun generatedAffinitySurvivesPersistenceAndUsesTheExistingCoopRecordSize() {
        val item = (1L..500).asSequence().map {
            ArsenalCatalog.generate(it, it, ArsenalSlot.BARREL, ArsenalRarity.MYTHIC)
        }.first { it.skillAffinity == Upgrades.DAMAGE }.copy(forgeRevision = 19L)
        val oldItem = item.copy(id = 600L, themedSkillAffinity = false)
        val inventory = ArsenalInventory(items = mapOf(item.id to item, oldItem.id to oldItem), nextId = 601L)
        val decoded = requireNotNull(ArsenalFile.decode(ArsenalFile.encode(inventory)))
        assertEquals(item, decoded.items.getValue(item.id))
        assertEquals(oldItem, decoded.items.getValue(oldItem.id))
        assertEquals(oldItem.skillAffinity, decoded.items.getValue(oldItem.id).skillAffinity)
        assertEquals("Skill Affinity: Damage +6", ArsenalUpgradeOpportunities.label(item, TankEvolution.BASIC))
        val loadout = ArsenalLoadout(listOf(item))
        assertEquals(6, ArsenalUpgradeOpportunities.extraRanks(loadout, TankEvolution.BASIC, Upgrades.DAMAGE))
        val wire = ByteBuffer.allocate(loadout.coopBytes())
        loadout.writeCoop(wire)
        assertFalse(wire.hasRemaining())
        wire.flip()
        assertEquals(loadout, ArsenalLoadout.readCoop(wire))
    }
}
