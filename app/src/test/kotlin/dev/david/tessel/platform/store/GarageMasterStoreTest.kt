package dev.david.tessel.platform.store

import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalFile
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalPreset
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GarageMasterStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun bodyRarityProvidesTheApprovedDirectSlotsInDescriptorOrder() {
        assertEquals((0..5).toList(), ArsenalSlot.base.map { it.id })
        assertEquals(ArsenalSlot.BODY, ArsenalSlot.fromId(1))
        assertEquals(ArsenalSlot.base, ArsenalSlot.available(null))
        assertEquals(listOf(6, 7, 8, 10, 12, 13), ArsenalRarity.entries.map { ArsenalSlot.available(it).size })
        val full = ArsenalSlot.available(ArsenalRarity.MYTHIC)
        assertEquals(
            listOf(ArsenalSlot.ENGINE, ArsenalSlot.REAR_VENTS, ArsenalSlot.EXHAUST_EFFECT, ArsenalSlot.BODY,
                ArsenalSlot.BARREL, ArsenalSlot.MUZZLE_EFFECT),
            full.filter { it.isLeft },
        )
        assertEquals(
            listOf(ArsenalSlot.TRACKS, ArsenalSlot.TRACK_EFFECT, ArsenalSlot.AMMO, ArsenalSlot.IMPACT_EFFECT,
                ArsenalSlot.MODULE, ArsenalSlot.SECONDARY_MODULE, ArsenalSlot.ADDITIONAL_MODULE),
            full.filterNot { it.isLeft },
        )
        assertEquals(ArsenalSlot.ENGINE, ArsenalSlot.REAR_VENTS.parentCategory)
        assertEquals(ArsenalSlot.AMMO, ArsenalSlot.IMPACT_EFFECT.parentCategory)
        assertEquals(ArsenalSlot.MODULE, ArsenalSlot.ADDITIONAL_MODULE.parentCategory)
    }

    @Test fun draftAndCommitPruneOnlyUnsupportedReferencesInTheTargetPreset() {
        val file = File(folder.root, "arsenal.dat")
        val mythic = ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC, 9)
        val rare = ArsenalItem(2, ArsenalArchetype.IMPACT_ARMOR, ArsenalRarity.RARE, 5)
        val engine = ArsenalItem(3, ArsenalArchetype.PULSE_ENGINE, ArsenalRarity.COMMON, 3)
        val vents = ArsenalItem(4, ArsenalArchetype.SPOKED_VENTS, ArsenalRarity.COMMON, 3)
        val addon = ArsenalItem(5, ArsenalArchetype.COMMAND_MODULE, ArsenalRarity.EPIC, 6)
        val legacy = listOf(mythic, rare, engine, vents, addon).associateBy { it.id }
        file.writeBytes(ArsenalFile.encode(ArsenalInventory(items = legacy, nextId = 6)))

        assertEquals(5, file.readBytes()[4].toInt())

        val store = ArsenalStore(file)
        val owned = store.state.value.items
        val updatedVents = owned.getValue(vents.id)
        assertEquals(vents, updatedVents.copy(modifiers = emptyList()))
        assertEquals(1, updatedVents.modifiers.size)
        assertNull(store.state.value.draftLoadout(0, vents.slot, vents.id))
        assertFalse(store.equip(0, addon.slot, addon.id))
        assertTrue(store.equip(0, mythic.slot, mythic.id))
        assertTrue(store.equip(0, engine.slot, engine.id))
        assertTrue(store.equip(0, vents.slot, vents.id))
        assertTrue(store.equip(0, addon.slot, addon.id))
        assertTrue(store.equip(2, mythic.slot, mythic.id))
        assertTrue(store.equip(2, addon.slot, addon.id))
        val initial = store.state.value
        val frozen = initial.snapshot()
        assertNull(initial.draftLoadout(0, ArsenalSlot.MODULE, addon.id))
        assertNull(initial.draftLoadout(0, addon.slot, 999L))
        val proposed = initial.draftLoadout(0, ArsenalSlot.BODY, rare.id)!!
        assertEquals(setOf(rare, engine, updatedVents), proposed.items.toSet())
        assertEquals(8, proposed.availableSlots().size)
        assertEquals(initial, store.state.value)

        assertTrue(store.equip(0, ArsenalSlot.BODY, rare.id))
        assertEquals(proposed, store.state.value.snapshot())
        assertTrue(addon in frozen.items)
        assertTrue(store.state.value.isProtected(addon.id))
        assertNull(store.fusionQuote(listOf(addon.id, engine.id)))
        assertEquals(setOf(mythic, addon), store.state.value.snapshot(2).items.toSet())
        assertEquals(owned, store.state.value.items)

        val reopened = ArsenalStore(file)
        assertEquals(9, file.readBytes()[4].toInt())
        assertEquals(store.state.value, reopened.state.value)
        assertTrue(reopened.equip(0, ArsenalSlot.BODY, null))
        assertEquals(ArsenalSlot.base, reopened.state.value.availableSlots(0))
        assertEquals(listOf(engine), reopened.state.value.snapshot(0).items)
        assertEquals(owned, reopened.state.value.items)
        assertTrue(reopened.state.value.isProtected(addon.id))
    }

    @Test fun existingArmorReadsAsBodyWithTheSameInstanceAndModifiers() {
        val legacyBody = ArsenalItem(72, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.EPIC, 7)
        val initial = ArsenalInventory(
            items = mapOf(legacyBody.id to legacyBody),
            favorites = setOf(legacyBody.id),
            presets = listOf(
                ArsenalPreset("Original", mapOf(ArsenalSlot.ARMOR to legacyBody.id)),
                ArsenalPreset("Second", emptyMap()),
                ArsenalPreset("Third", emptyMap()),
            ),
            nextId = 73,
        )
        val bytes = ArsenalFile.encode(initial)
        assertEquals(4, bytes[4].toInt())
        val loaded = ArsenalFile.decode(bytes)!!
        assertEquals(legacyBody.id, loaded.presets[0][ArsenalSlot.BODY])
        assertEquals(listOf(legacyBody), loaded.snapshot(0).items)
        assertTrue(loaded.isProtected(legacyBody.id))
        assertEquals(10, loaded.availableSlots(0).size)
        assertArrayEquals(bytes, ArsenalFile.encode(loaded))
    }
}
