package dev.david.tessel.core.sim

import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import dev.david.tessel.core.rng.Rng

internal fun roleEquip(world: World, profile: Int, rng: Rng): Int {
    val rarity = when (profile) {
        1 -> ArsenalRarity.COMMON
        2 -> ArsenalRarity.RARE
        3 -> ArsenalRarity.LEGENDARY
        4, 5 -> ArsenalRarity.MYTHIC
        else -> null
    }
    val items = if (rarity == null) emptyList() else ArsenalSlot.available(rarity).map { slot ->
        val grade = if (profile == 2 && slot != ArsenalSlot.BODY) ArsenalRarity.entries[rng.int(0, 4)] else rarity
        val item = ArsenalCatalog.generate(slot.id + 1L, rng.nextLong(), slot, grade,
            modifierCount = if (profile >= 4) grade.modifierCapacity else null, maxValues = profile >= 4)
        if (profile != 5 || item.modifierCapacity == 0) item else {
            val preferred = when (slot.parentCategory) {
                ArsenalSlot.ENGINE -> listOf(GearStat.FIRE_RATE, GearStat.RELOAD, GearStat.MOVEMENT)
                ArsenalSlot.BODY -> listOf(GearStat.HULL, GearStat.RESISTANCE, GearStat.RECOVERY)
                ArsenalSlot.BARREL -> listOf(GearStat.DAMAGE, GearStat.CRIT_CHANCE, GearStat.PIERCE)
                ArsenalSlot.AMMO -> listOf(GearStat.DAMAGE, GearStat.PIERCE, GearStat.CRIT_POWER)
                ArsenalSlot.TRACKS -> listOf(GearStat.MOVEMENT, GearStat.PICKUP_EFFICIENCY)
                else -> listOf(GearStat.RELOAD, GearStat.UPGRADE_LUCK, GearStat.COIN_INCOME, GearStat.SHOP_DISCOUNT)
            }.filter { ArsenalCatalog.canRollModifier(slot, it) }
            if (preferred.isEmpty()) item else item.copy(modifiers = List(item.modifierCapacity) {
                val stat = preferred[it % preferred.size]
                ArsenalModifier(stat, stat.rollRange(grade).last)
            })
        }
    }
    world.players.applySoloArsenal(ArsenalLoadout(items), newRun = true, progress = ArsenalRunProgress.EMPTY)
    return items.size
}
