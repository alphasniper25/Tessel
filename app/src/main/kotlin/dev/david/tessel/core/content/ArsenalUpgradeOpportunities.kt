package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance.Arsenal.CombatTree
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.rng.Rng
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

    private val sharedAffinities = intArrayOf(Upgrades.SPEED, Upgrades.REGEN, Upgrades.WEALTH,
        Upgrades.MAGNET, Upgrades.MAX_HEALTH, Upgrades.HEAL_POWER)
    private val weaponAffinities = intArrayOf(Upgrades.DAMAGE, Upgrades.DAMAGE,
        Upgrades.FIRE_RATE, Upgrades.PIERCE, Upgrades.CRITICAL_DAMAGE)
    private val weaponSlots = setOf(ArsenalSlot.BARREL, ArsenalSlot.AMMO, ArsenalSlot.MUZZLE_EFFECT, ArsenalSlot.IMPACT_EFFECT)
    private val mobilityAffinities = intArrayOf(Upgrades.SPEED, Upgrades.SPEED, Upgrades.MAGNET, Upgrades.WEALTH)
    private val defenseAffinities = intArrayOf(Upgrades.MAX_HEALTH, Upgrades.MAX_HEALTH, Upgrades.REGEN,
        Upgrades.SHIELD_RECHARGE, Upgrades.HEAL_POWER)
    private val utilityAffinities = intArrayOf(Upgrades.WEALTH, Upgrades.MAGNET, Upgrades.HEAL_POWER,
        Upgrades.REGEN, Upgrades.MAX_HEALTH)

    /** Market previews and purchased gear share appearance rolls; older gear retains its original pool. */
    fun affinity(item: ArsenalItem): Int {
        val identity = item.visualId?.let { (it.toLong() shl 16) xor (item.paletteId ?: 0).toLong() } ?: item.id
        val random = Rng(0x534B494C4C414646L xor identity xor (item.archetype.id.toLong() shl 40))
        if (item.themedSkillAffinity) {
            val pool = when {
                item.slot in weaponSlots -> if (random.int(1, 4) <= 3) weaponAffinities else sharedAffinities
                item.slot.parentCategory == ArsenalSlot.BODY -> defenseAffinities
                item.slot.parentCategory == ArsenalSlot.MODULE -> utilityAffinities
                else -> mobilityAffinities
            }
            return pool[random.int(0, pool.lastIndex)]
        }
        val themed = bySlot[item.slot.parentCategory].orEmpty().filterNot(UpgradeOffers::hasQuality)
        val pool = sharedAffinities.asList() + themed.flatMap { listOf(it, it) }
        return pool[random.int(0, pool.lastIndex)]
    }

    fun affinityFor(item: ArsenalItem, frame: TankEvolution): Int = affinity(item).let { id ->
        when {
            Upgrades.offered(id, frame, expandedSolo = true) -> id
            item.themedSkillAffinity && id in weaponAffinities -> Upgrades.DAMAGE
            else -> Upgrades.SPEED
        }
    }

    fun extraRanks(loadout: ArsenalLoadout, frame: TankEvolution, upgrade: Int): Int =
        loadout.items.sumOf { item ->
            if (!item.broken && affinityFor(item, frame) == upgrade) rarityGrade(item.rarity) else 0
        }

    fun label(item: ArsenalItem, frame: TankEvolution? = null): String {
        val displayedFrame = frame ?: TankEvolution.BASIC
        val id = if (frame == null) affinity(item) else affinityFor(item, frame)
        return "Skill Affinity: ${Upgrades.xpName(id, displayedFrame)} +${rarityGrade(item.rarity)}"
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
