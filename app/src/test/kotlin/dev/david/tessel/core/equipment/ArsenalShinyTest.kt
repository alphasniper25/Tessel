package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.TankEvolution
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class ArsenalShinyTest {
    @Test fun onlyApprovedRaritiesRollShinyAtTheirIndependentOdds() {
        val expected=listOf(0,0,0,4,8,12)
        val samples=12000
        for(rarity in ArsenalRarity.entries){
            assertEquals(expected[rarity.id],ArsenalVisuals.shinyChance(rarity))
            val styles=(0 until samples).mapNotNull{seed->ArsenalVisuals.rollShiny(seed.toLong(),rarity)}
            val percent=100.0*styles.size/samples
            if(rarity.id<ArsenalRarity.EPIC.id) assertTrue(styles.isEmpty()) else {
                assertEquals(expected[rarity.id].toDouble(),percent,.8)
                assertEquals(ArsenalShiny.entries.toSet(),styles.toSet())
                val item=(1L..500L).map{seed->ArsenalCatalog.generate(seed,seed,ArsenalSlot.BARREL,rarity)}
                    .first{it.shiny!=null}
                val plain=item.copy(shiny=null)
                assertEquals(item.skillAffinity,plain.skillAffinity)
                for(frame in TankEvolution.entries)for(stat in ArsenalStat.entries)
                    assertEquals(plain.bonus(stat,frame),item.bonus(stat,frame))
            }
        }
    }

    @Test fun currentAndOpaqueLegacyAppearanceWordsRoundTripAcrossInventoryAndLoadouts() {
        for(style in ArsenalShiny.entries)for(slot in listOf(ArsenalSlot.BODY,ArsenalSlot.BARREL,ArsenalSlot.AMMO)){
            val rarity=ArsenalRarity.MYTHIC
            val item=ArsenalCatalog.generate(1L,92L,slot,rarity).copy(shiny=style)
            val initial=ArsenalInventory(items=mapOf(item.id to item),nextId=2)
            val bytes=ArsenalFile.encode(initial)
            assertEquals(initial,ArsenalFile.decode(bytes))
            val opaque=ArsenalVisualWord.encode(item)
            val downgraded=item.copy(visualId=opaque,shiny=null)
            assertArrayEquals(bytes,ArsenalFile.encode(initial.copy(items=mapOf(item.id to downgraded))))
            val loadout=ArsenalLoadout(listOf(item))
            val plain=ArsenalLoadout(listOf(item.copy(shiny=null)))
            assertEquals(plain.coopBytes(),loadout.coopBytes())
            val wire=ByteBuffer.allocate(loadout.coopBytes()).order(ByteOrder.LITTLE_ENDIAN)
            loadout.writeCoop(wire)
            wire.flip()
            assertEquals(loadout,ArsenalLoadout.readCoop(wire))
            assertFalse(wire.hasRemaining())
        }
        val untagged=ArsenalCatalog.generate(1L,11L,ArsenalSlot.BARREL,ArsenalRarity.MYTHIC)
            .copy(visualId=0xfefe,shiny=null)
        val legacy=ArsenalInventory(items=mapOf(1L to untagged),nextId=2)
        val unmodified=ArsenalFile.encode(legacy)
        assertEquals(legacy,ArsenalFile.decode(unmodified))
    }

    @Test fun appendedBarrelShapesKeepLegacyFallbackAndExistingIds() {
        val vintage=ArsenalItem(1,ArsenalArchetype.RAIL_BARREL,ArsenalRarity.MYTHIC,8)
        assertEquals(ArsenalVisualVariant.BARREL_RAIL,ArsenalVisuals.forItem(vintage))
        assertEquals((0..6).toList(),ArsenalVisualVariant.entries.filter{it.slot==ArsenalSlot.BARREL}.map{it.id})
        assertEquals(ArsenalVisualVariant.BARREL_TAPERED,ArsenalVisuals.forItem(vintage.copy(visualId=5)))
        assertEquals(ArsenalVisualVariant.BARREL_SPLIT,ArsenalVisuals.forItem(vintage.copy(visualId=6)))
    }

    @Test fun forgedAndDismantledShinyEquipmentUsesTheSameRulesAndRewards() {
        val item=ArsenalCatalog.generate(1L,916L,ArsenalSlot.BARREL,ArsenalRarity.LEGENDARY)
            .copy(shiny=ArsenalShiny.NATURE)
        val plain=item.copy(shiny=null)
        val state=ArsenalInventory(items=mapOf(1L to item),nextId=2)
        val other=state.copy(items=mapOf(1L to plain))
        val reroll=ArsenalForge.quote(state,1L,ArsenalForgeAction.REROLL)!!
        val normalReroll=ArsenalForge.quote(other,1L,ArsenalForgeAction.REROLL)!!
        val changed=ArsenalForge.commit(reroll)!!.item!!
        assertEquals(item.shiny,changed.shiny)
        assertEquals(ArsenalForge.commit(normalReroll)!!.item,changed.copy(shiny=null))
        val salvage=ArsenalForge.quote(state,1L,ArsenalForgeAction.DISMANTLE)!!
        val normalSalvage=ArsenalForge.quote(other,1L,ArsenalForgeAction.DISMANTLE)!!
        assertEquals(normalSalvage.goldReward,salvage.goldReward)
        assertEquals(normalSalvage.gemReward,salvage.gemReward)
    }
}
