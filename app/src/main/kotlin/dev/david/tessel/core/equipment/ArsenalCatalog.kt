package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.PassiveExpansion
import dev.david.tessel.core.content.SpecializationFamily
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.rng.Rng

/** Slot order is part of the preset format. Append new slots in a new save format. */
enum class ArsenalSlot(val title: String) {
    ENGINE("Engine"), ARMOR("Armor"), BARREL("Barrel"), TRACKS("Tracks"), AMMO("Ammo"), MODULE("Module")
}

enum class ArsenalRarity(val id: Int, val title: String, val dailyOdds: Int) {
    COMMON(0, "Common", 50),
    UNCOMMON(1, "Uncommon", 27),
    RARE(2, "Rare", 14),
    EPIC(3, "Epic", 6),
    LEGENDARY(4, "Legendary", 2),
    MYTHIC(5, "Mythic", 1);

    /** These bounds also validate stored items. Revisit them with a save reader when tuning existing grades. */
    val rollRange: IntRange get() = (2 + id)..(4 + id)
    fun higher(): ArsenalRarity = entries.getOrElse(id + 1) { MYTHIC }
}

enum class ArsenalStat(val title: String) {
    MOVEMENT("Movement speed"), HULL("Starting maximum health"), DAMAGE("Damage"),
    RELOAD("Reload speed"), RANGE("Projectile range"), RECOVERY("Health recovery"),
    IMPACT("Ram damage"), DRONES("Drone damage")
}

enum class ArsenalAffinity(val title: String, val stat: ArsenalStat) {
    RAPID("Rapid-fire tanks", ArsenalStat.RELOAD),
    RAMMER("Rammer family", ArsenalStat.IMPACT),
    PRISM("Prism Railgun", ArsenalStat.RANGE),
    PRECISION("Precision tanks", ArsenalStat.RANGE),
    DRONE("Drone tanks", ArsenalStat.DRONES);

    fun matches(frame: TankEvolution): Boolean = when (this) {
        RAPID -> PassiveExpansion.family(frame) == SpecializationFamily.RAPID
        RAMMER -> frame.melee
        PRISM -> frame == TankEvolution.PRISM
        PRECISION -> frame.precisionCrit
        DRONE -> frame.drones
    }
}

/** Definition IDs are persisted. Give an incompatible slot or effect change a new ID. */
enum class ArsenalArchetype(
    val id: Int,
    val title: String,
    val slot: ArsenalSlot,
    val stat: ArsenalStat,
    val affinity: ArsenalAffinity? = null,
) {
    PULSE_ENGINE(1, "Pulse Engine", ArsenalSlot.ENGINE, ArsenalStat.MOVEMENT),
    SURGE_ENGINE(2, "Surge Engine", ArsenalSlot.ENGINE, ArsenalStat.MOVEMENT, ArsenalAffinity.RAPID),
    LAMINATE_ARMOR(3, "Laminate Armor", ArsenalSlot.ARMOR, ArsenalStat.HULL),
    IMPACT_ARMOR(4, "Impact Armor", ArsenalSlot.ARMOR, ArsenalStat.HULL, ArsenalAffinity.RAMMER),
    CALIBRATED_BARREL(5, "Calibrated Barrel", ArsenalSlot.BARREL, ArsenalStat.DAMAGE),
    RAIL_BARREL(6, "Rail Barrel", ArsenalSlot.BARREL, ArsenalStat.DAMAGE, ArsenalAffinity.PRISM),
    RALLY_TRACKS(7, "Rally Tracks", ArsenalSlot.TRACKS, ArsenalStat.MOVEMENT),
    BRACED_TRACKS(8, "Braced Tracks", ArsenalSlot.TRACKS, ArsenalStat.HULL),
    DENSE_AMMO(9, "Dense Ammo", ArsenalSlot.AMMO, ArsenalStat.DAMAGE),
    PIERCING_AMMO(10, "Piercing Ammo", ArsenalSlot.AMMO, ArsenalStat.DAMAGE, ArsenalAffinity.PRECISION),
    REPAIR_MODULE(11, "Repair Module", ArsenalSlot.MODULE, ArsenalStat.RECOVERY),
    FLEET_MODULE(12, "Fleet Module", ArsenalSlot.MODULE, ArsenalStat.HULL, ArsenalAffinity.DRONE);
}

data class ArsenalItem(
    val id: Long,
    val archetype: ArsenalArchetype,
    val rarity: ArsenalRarity,
    val percent: Int,
) {
    val slot: ArsenalSlot get() = archetype.slot
    val title: String get() = archetype.title

    init {
        require(id > 0 && percent in rarity.rollRange)
    }

    fun bonus(stat: ArsenalStat, frame: TankEvolution): Int {
        val base = if (stat == archetype.stat) percent else 0
        val affinity = archetype.affinity
        return base + if (affinity != null && affinity.stat == stat && affinity.matches(frame)) percent else 0
    }
}

object ArsenalCatalog {
    private val bySlot = ArsenalArchetype.entries.groupBy { it.slot }

    /** A seeded roll has no inventory or wallet side effects. IDs come from the receiving inventory. */
    fun generate(id: Long, seed: Long, slot: ArsenalSlot? = null, rarity: ArsenalRarity? = null): ArsenalItem {
        val rng = Rng(seed)
        val grade = rarity ?: dailyRarity(rng.int(1, 100))
        val pool = if (slot == null) ArsenalArchetype.entries else bySlot.getValue(slot)
        val type = pool[rng.int(0, pool.lastIndex)]
        return ArsenalItem(id, type, grade, rng.int(grade.rollRange.first, grade.rollRange.last))
    }

    internal fun dailyRarity(roll: Int): ArsenalRarity {
        require(roll in 1..100)
        var remaining = roll
        return ArsenalRarity.entries.first { grade ->
            remaining -= grade.dailyOdds
            remaining <= 0
        }
    }
}
