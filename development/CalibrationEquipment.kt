package dev.david.tessel.core.sim

import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.rng.Rng

internal fun calibrationEquip(world: World, build: Int, rng: Rng): Int {
    val rarity = when (build) {
        1 -> ArsenalRarity.RARE
        2 -> ArsenalRarity.LEGENDARY
        3 -> ArsenalRarity.MYTHIC
        else -> null
    }
    val slots = if (rarity != null) ArsenalSlot.available(rarity) else emptyList()
    val items = slots.map { slot ->
        val grade = if (build == 1 && slot != ArsenalSlot.BODY) ArsenalRarity.entries[rng.int(0, 3)] else rarity
        val item = ArsenalCatalog.generate(slot.id + 1L, rng.nextLong(), slot, grade)
        if (build == 3) item.copy(percent = item.rarity.rollRange.last) else item
    }
    world.players.applySoloArsenal(ArsenalLoadout(items), newRun = true, progress = ArsenalRunProgress.EMPTY)
    return items.size
}

internal fun calibrationSkill(world: World): Boolean {
    val current = world.shop.arsenalRunShop(world, 0)
    if (current != null) return current.ranks.any { it.blocked == null && world.shop.buySkill(world, 0, it.action) }
    return SkillGraph.nodes.any { world.shop.buySkill(world, 0, it.id) }
}
