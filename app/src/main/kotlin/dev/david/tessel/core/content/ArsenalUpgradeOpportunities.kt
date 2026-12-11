package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance.Arsenal.CombatTree
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot

/** Frozen campaign equipment opens ranks in existing lanes and modestly favors matching offers. */
internal object ArsenalUpgradeOpportunities {
    private val bySlot = mapOf(
        ArsenalSlot.ENGINE to setOf(Upgrades.SPEED, Upgrades.AFTERBURNER),
        ArsenalSlot.BODY to setOf(Upgrades.MAX_HEALTH, Upgrades.TITAN_PLATING, Upgrades.REGEN,
            Upgrades.SHIELD_RECHARGE, Upgrades.DAMAGE_RESISTANCE),
        ArsenalSlot.BARREL to setOf(Upgrades.FIRE_RATE, Upgrades.RANGE, Upgrades.CALIBER, Upgrades.CANNON_CYCLE),
        ArsenalSlot.AMMO to setOf(Upgrades.DAMAGE, Upgrades.VELOCITY, Upgrades.PIERCE, Upgrades.CORE_BREAKER,
            Upgrades.CRITICAL_DAMAGE, Upgrades.CANNON_PAYLOAD, Upgrades.RAM_DAMAGE),
        ArsenalSlot.TRACKS to setOf(Upgrades.SPEED, Upgrades.MAGNET, Upgrades.AFTERBURNER, Upgrades.PICKUP_EFFICIENCY),
        ArsenalSlot.MODULE to setOf(Upgrades.WEALTH, Upgrades.MAGNET, Upgrades.HEAL_POWER, Upgrades.FIELD_MEDIC,
            Upgrades.SCAVENGER, Upgrades.DRONE_POWER, Upgrades.DRONE_RELAY, Upgrades.PHASE_CAPACITOR,
            Upgrades.GUARDIAN_KIT, Upgrades.DRONE_SPEED),
    )
    private val damageLanes = setOf(Upgrades.DAMAGE, Upgrades.FIRE_RATE, Upgrades.PIERCE, Upgrades.DRONE_POWER)
    private fun rarityGrade(rarity: ArsenalRarity) = rarity.id + 1

    fun grade(loadout: ArsenalLoadout, upgrade: Int): Int = loadout.items.maxOfOrNull { item ->
        if (item.archetype.affectsUpgradeTree && bySlot[item.slot.parentCategory]?.contains(upgrade) == true) {
            rarityGrade(item.rarity)
        } else 0
    } ?: 0

    fun capacity(upgrade: Int, grade: Int, expandedSolo: Boolean = false): Int {
        val base = Upgrades.runCap(upgrade, expandedSolo)
        val bonus = when {
            grade >= rarityGrade(ArsenalRarity.LEGENDARY) -> CombatTree.legendaryExtraSlots
            grade >= rarityGrade(ArsenalRarity.RARE) -> CombatTree.rareExtraSlots
            else -> 0
        }
        val bounded = if (upgrade in damageLanes) minOf(bonus, CombatTree.directDamageExtraSlots) else bonus
        return (base + bounded).coerceAtMost(Upgrades.of(upgrade).maxLevel)
    }

    fun rarityBoostBp(grade: Int) = grade * CombatTree.rarityChanceBpPerGrade
    fun familyWeightBoostBp(grade: Int) = grade * CombatTree.familyWeightBpPerGrade

    fun laneLabel(slot: ArsenalSlot): String = when (slot.parentCategory) {
        ArsenalSlot.ENGINE -> "movement"
        ArsenalSlot.BODY -> "defense and recovery"
        ArsenalSlot.BARREL -> "weapon handling"
        ArsenalSlot.AMMO -> "damage and projectiles"
        ArsenalSlot.TRACKS -> "mobility and pickup"
        else -> "utility, economy and drones"
    }
}
