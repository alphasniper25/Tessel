package dev.david.tessel.core.equipment

import dev.david.tessel.core.balance.GameBalance as Balance
import dev.david.tessel.core.content.PassiveExpansion
import dev.david.tessel.core.content.SpecializationFamily
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.rng.Rng

/** IDs 0–5 are the exact on-disk order in legacy presets. Presentation order is independent. */
enum class ArsenalSlot(
    val id: Int,
    val title: String,
    val isLeft: Boolean,
    private val order: Int,
    private val parent: ArsenalSlot? = null,
    private val minimumBodyGrade: Int? = null,
) {
    ENGINE(0, "Engine", true, 0),
    BODY(1, "Body", true, 3),
    BARREL(2, "Barrel", true, 4),
    TRACKS(3, "Tracks", false, 6),
    AMMO(4, "Ammo", false, 8),
    MODULE(5, "Module", false, 10),
    REAR_VENTS(6, "Rear vents", true, 1, ENGINE, Balance.Arsenal.Capacity.rearVents),
    IMPACT_EFFECT(7, "Impact effect", false, 9, AMMO, Balance.Arsenal.Capacity.impactEffect),
    MUZZLE_EFFECT(8, "Muzzle effect", true, 5, BARREL, Balance.Arsenal.Capacity.muzzleEffect),
    TRACK_EFFECT(9, "Track effect", false, 7, TRACKS, Balance.Arsenal.Capacity.trackEffect),
    EXHAUST_EFFECT(10, "Exhaust effect", true, 2, ENGINE, Balance.Arsenal.Capacity.exhaustEffect),
    SECONDARY_MODULE(11, "Secondary module", false, 11, MODULE, Balance.Arsenal.Capacity.secondaryModule),
    ADDITIONAL_MODULE(12, "Additional module", false, 12, MODULE, Balance.Arsenal.Capacity.additionalModule);

    val parentCategory: ArsenalSlot get() = parent ?: this
    val minBodyRarity: ArsenalRarity? get() = minimumBodyGrade?.let { ArsenalRarity.entries[it] }

    companion object {
        /** The old Armor name still resolves to its unchanged stored ID. */
        val ARMOR: ArsenalSlot = BODY
        val base: List<ArsenalSlot> = listOf(ENGINE, BODY, BARREL, TRACKS, AMMO, MODULE)
        private val byId = entries.associateBy { it.id }
        private val byBody = ArsenalRarity.entries.map { grade ->
            entries.filter { it.minimumBodyGrade == null || grade.id >= it.minimumBodyGrade }.sortedBy { it.order }
        }

        fun fromId(id: Int): ArsenalSlot? = byId[id]
        fun available(body: ArsenalRarity?): List<ArsenalSlot> = if (body == null) base else byBody[body.id]
    }
}

enum class ArsenalRarity(val id: Int, val title: String, val dailyOdds: Int) {
    COMMON(0, "Common", Balance.Arsenal.Rarity.common),
    UNCOMMON(1, "Uncommon", Balance.Arsenal.Rarity.uncommon),
    RARE(2, "Rare", Balance.Arsenal.Rarity.rare),
    EPIC(3, "Epic", Balance.Arsenal.Rarity.epic),
    LEGENDARY(4, "Legendary", Balance.Arsenal.Rarity.legendary),
    MYTHIC(5, "Mythic", Balance.Arsenal.Rarity.mythic);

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
    val gameplay: Boolean = true,
) {
    PULSE_ENGINE(1, "Pulse Engine", ArsenalSlot.ENGINE, ArsenalStat.MOVEMENT),
    SURGE_ENGINE(2, "Surge Engine", ArsenalSlot.ENGINE, ArsenalStat.MOVEMENT, ArsenalAffinity.RAPID),
    LAMINATE_ARMOR(3, "Laminate Body", ArsenalSlot.BODY, ArsenalStat.HULL),
    IMPACT_ARMOR(4, "Impact Body", ArsenalSlot.BODY, ArsenalStat.HULL, ArsenalAffinity.RAMMER),
    CALIBRATED_BARREL(5, "Calibrated Barrel", ArsenalSlot.BARREL, ArsenalStat.DAMAGE),
    RAIL_BARREL(6, "Rail Barrel", ArsenalSlot.BARREL, ArsenalStat.DAMAGE, ArsenalAffinity.PRISM),
    RALLY_TRACKS(7, "Rally Tracks", ArsenalSlot.TRACKS, ArsenalStat.MOVEMENT),
    BRACED_TRACKS(8, "Braced Tracks", ArsenalSlot.TRACKS, ArsenalStat.HULL),
    DENSE_AMMO(9, "Dense Ammo", ArsenalSlot.AMMO, ArsenalStat.DAMAGE),
    PIERCING_AMMO(10, "Piercing Ammo", ArsenalSlot.AMMO, ArsenalStat.DAMAGE, ArsenalAffinity.PRECISION),
    REPAIR_MODULE(11, "Repair Module", ArsenalSlot.MODULE, ArsenalStat.RECOVERY),
    FLEET_MODULE(12, "Fleet Module", ArsenalSlot.MODULE, ArsenalStat.HULL, ArsenalAffinity.DRONE),
    SPOKED_VENTS(13, "Spoked Vents", ArsenalSlot.REAR_VENTS, ArsenalStat.MOVEMENT, gameplay = false),
    ARC_IMPACT(14, "Arc Impact", ArsenalSlot.IMPACT_EFFECT, ArsenalStat.IMPACT, gameplay = false),
    NEEDLE_MUZZLE(15, "Needle Muzzle", ArsenalSlot.MUZZLE_EFFECT, ArsenalStat.RELOAD, gameplay = false),
    SLIPSTREAM_TRAIL(16, "Slipstream Trail", ArsenalSlot.TRACK_EFFECT, ArsenalStat.MOVEMENT, gameplay = false),
    PULSE_EXHAUST(17, "Pulse Exhaust", ArsenalSlot.EXHAUST_EFFECT, ArsenalStat.MOVEMENT, gameplay = false),
    SUPPORT_MODULE(18, "Support Module", ArsenalSlot.SECONDARY_MODULE, ArsenalStat.RECOVERY),
    COMMAND_MODULE(19, "Command Module", ArsenalSlot.ADDITIONAL_MODULE, ArsenalStat.HULL, ArsenalAffinity.DRONE);

    val hasTraining: Boolean get() = gameplay
    val hasPassive: Boolean get() = gameplay
}

data class ArsenalItem(
    val id: Long,
    val archetype: ArsenalArchetype,
    val rarity: ArsenalRarity,
    val percent: Int,
    val paletteId: Int? = null,
) {
    val slot: ArsenalSlot get() = archetype.slot
    val title: String get() = archetype.title

    init {
        require(id > 0 && percent in rarity.rollRange)
        require(paletteId == null || paletteId in 0 until ArsenalPalette.SIZE)
    }

    fun bonus(stat: ArsenalStat, frame: TankEvolution): Int {
        if (!archetype.gameplay) return 0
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
