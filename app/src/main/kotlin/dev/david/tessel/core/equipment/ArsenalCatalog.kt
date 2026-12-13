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
    val geometry: ArsenalGeometry,
    private val parent: ArsenalSlot? = null,
    private val minimumBodyGrade: Int? = null,
) {
    ENGINE(0, "Engine", true, 0, ArsenalGeometry(ArsenalShape.ENGINE, ArsenalMount.REAR)),
    BODY(1, "Body", true, 3, ArsenalGeometry(ArsenalShape.HULL, ArsenalMount.HULL)),
    BARREL(2, "Barrel", true, 4, ArsenalGeometry(ArsenalShape.BARREL, ArsenalMount.MUZZLE)),
    TRACKS(3, "Tracks", false, 6, ArsenalGeometry(ArsenalShape.TRACKS, ArsenalMount.SIDES)),
    AMMO(4, "Ammo", false, 8, ArsenalGeometry(ArsenalShape.AMMO, ArsenalMount.SHOT)),
    MODULE(5, "Module", false, 10, ArsenalGeometry(ArsenalShape.MODULE, ArsenalMount.CENTER)),
    REAR_VENTS(6, "Rear vents", true, 1, ArsenalGeometry(ArsenalShape.VENTS, ArsenalMount.REAR_PAIR), ENGINE, Balance.Arsenal.Capacity.rearVents),
    IMPACT_EFFECT(7, "Impact effect", false, 9, ArsenalGeometry(ArsenalShape.IMPACT, ArsenalMount.CONTACT), AMMO, Balance.Arsenal.Capacity.impactEffect),
    MUZZLE_EFFECT(8, "Muzzle effect", true, 5, ArsenalGeometry(ArsenalShape.MUZZLE, ArsenalMount.MUZZLE), BARREL, Balance.Arsenal.Capacity.muzzleEffect),
    TRACK_EFFECT(9, "Track effect", false, 7, ArsenalGeometry(ArsenalShape.WAKE, ArsenalMount.WAKE), TRACKS, Balance.Arsenal.Capacity.trackEffect),
    EXHAUST_EFFECT(10, "Exhaust effect", true, 2, ArsenalGeometry(ArsenalShape.EXHAUST, ArsenalMount.WAKE), ENGINE, Balance.Arsenal.Capacity.exhaustEffect),
    SECONDARY_MODULE(11, "Secondary module", false, 11, ArsenalGeometry(ArsenalShape.PAIRED_MODULE, ArsenalMount.MODULE_PAIR), MODULE, Balance.Arsenal.Capacity.secondaryModule),
    ADDITIONAL_MODULE(12, "Additional module", false, 12, ArsenalGeometry(ArsenalShape.RING_MODULE, ArsenalMount.CENTER), MODULE, Balance.Arsenal.Capacity.additionalModule);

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
    val modifierCapacity: Int get() = Balance.Arsenal.ModifierRarities[id].capacity
    val forgeDurability: Int get() = Balance.Arsenal.Forge[id].durability
    fun higher(): ArsenalRarity = entries.getOrElse(id + 1) { MYTHIC }
}

enum class ArsenalStat(val id: Int, val title: String, private val unit: String = "%") {
    MOVEMENT(0, "Movement speed"),
    HULL(1, "Starting maximum health"),
    DAMAGE(2, "Damage"),
    RELOAD(3, "Reload speed"),
    RANGE(4, "Projectile range"),
    RECOVERY(5, "Health regeneration"),
    IMPACT(6, "Ram damage"),
    DRONES(7, "Drone damage"),
    FIRE_RATE(8, "Fire rate"),
    VELOCITY(9, "Projectile speed"),
    CALIBER(10, "Projectile caliber"),
    PIERCE(11, "Extra targets pierced", ""),
    CRIT_CHANCE(12, "Critical chance", " pp"),
    CRIT_POWER(13, "Critical damage"),
    RESISTANCE(14, "Damage resistance"),
    MAGNET(15, "Magnet radius"),
    PICKUP_EFFICIENCY(16, "Pickup efficiency"),
    COIN_INCOME(17, "Enemy coin value"),
    SHOP_DISCOUNT(18, "Upgrade discount"),
    REROLL_DISCOUNT(19, "Reroll discount"),
    EXPERIENCE(20, "Tank experience"),
    DRONE_REPLACE(21, "Drone replacement rate"),
    DRONE_RANGE(22, "Drone command range"),
    DRONE_HEALTH(23, "Drone health"),
    SHIELD_RECHARGE(24, "Shield recharge rate"),
    ABILITY_COOLDOWN(25, "Ability cooldown reduction"),
    HEAL(26, "Shop heal amount", " HP"),
    UPGRADE_LUCK(27, "Upgrade rarity luck", " luck"),
    DRONE_SPEED(28, "Drone speed");

    private val tuning get() = Balance.Arsenal.ModifierStats[id]
    val cap: Int get() = tuning.cap

    fun rollRange(rarity: ArsenalRarity): IntRange {
        if (tuning.minimum == tuning.maximum) return tuning.minimum..tuning.maximum
        val strength = Balance.Arsenal.ModifierRarities[rarity.id].strengthPercent
        return (tuning.minimum * strength / 100).coerceAtLeast(1)..(tuning.maximum * strength / 100)
    }

    fun formatValue(value: Int): String = "+${value}${unit} ${title}"
    fun formatValue(value: Float): String = "+${formatArsenalValue(value)}${unit} ${title}"

    internal fun weight(slot: ArsenalSlot): Int = when (slot) {
        ArsenalSlot.ENGINE -> tuning.engine
        ArsenalSlot.BODY -> tuning.body
        ArsenalSlot.BARREL -> tuning.barrel
        ArsenalSlot.TRACKS -> tuning.tracks
        ArsenalSlot.AMMO -> tuning.ammo
        ArsenalSlot.MODULE, ArsenalSlot.SECONDARY_MODULE, ArsenalSlot.ADDITIONAL_MODULE -> tuning.module
        ArsenalSlot.REAR_VENTS -> tuning.rearVents
        ArsenalSlot.IMPACT_EFFECT -> tuning.impactEffect
        ArsenalSlot.MUZZLE_EFFECT -> tuning.muzzleEffect
        ArsenalSlot.TRACK_EFFECT -> tuning.trackEffect
        ArsenalSlot.EXHAUST_EFFECT -> tuning.exhaustEffect
    }

    companion object {
        private val byId = entries.associateBy { it.id }
        fun fromId(id: Int): ArsenalStat? = byId[id]
    }
}

enum class ArsenalAffinity(val id: Int, val title: String, val stat: ArsenalStat) {
    RAPID(1, "Rapid-fire tanks", ArsenalStat.RELOAD),
    RAMMER(2, "Rammer family", ArsenalStat.IMPACT),
    PRISM(3, "Prism Railgun", ArsenalStat.RANGE),
    PRECISION(4, "Precision tanks", ArsenalStat.RANGE),
    DRONE(5, "Drone tanks", ArsenalStat.DRONES);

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
    val isVisualEffect: Boolean = false,
    val hasTraining: Boolean = true,
    val hasPassive: Boolean = true,
    val affectsUpgradeTree: Boolean = true,
    val geometry: ArsenalGeometry = slot.geometry,
    val innatePassives: List<ArsenalInnatePassive> = emptyList(),
) {
    PULSE_ENGINE(1, "Pulse Engine", ArsenalSlot.ENGINE, ArsenalStat.MOVEMENT),
    SURGE_ENGINE(2, "Surge Engine", ArsenalSlot.ENGINE, ArsenalStat.MOVEMENT, ArsenalAffinity.RAPID,
        geometry = ArsenalSlot.ENGINE.geometry.copy(variant = ArsenalShapeVariant.SURGE)),
    LAMINATE_ARMOR(3, "Laminate Body", ArsenalSlot.BODY, ArsenalStat.HULL),
    IMPACT_ARMOR(4, "Impact Body", ArsenalSlot.BODY, ArsenalStat.HULL, ArsenalAffinity.RAMMER),
    CALIBRATED_BARREL(5, "Calibrated Barrel", ArsenalSlot.BARREL, ArsenalStat.DAMAGE),
    RAIL_BARREL(6, "Rail Barrel", ArsenalSlot.BARREL, ArsenalStat.DAMAGE, ArsenalAffinity.PRISM,
        geometry = ArsenalSlot.BARREL.geometry.copy(variant = ArsenalShapeVariant.RAIL)),
    RALLY_TRACKS(7, "Rally Tracks", ArsenalSlot.TRACKS, ArsenalStat.MOVEMENT),
    BRACED_TRACKS(8, "Braced Tracks", ArsenalSlot.TRACKS, ArsenalStat.HULL,
        geometry = ArsenalSlot.TRACKS.geometry.copy(variant = ArsenalShapeVariant.BRACED)),
    DENSE_AMMO(9, "Dense Ammo", ArsenalSlot.AMMO, ArsenalStat.DAMAGE),
    PIERCING_AMMO(10, "Piercing Ammo", ArsenalSlot.AMMO, ArsenalStat.DAMAGE, ArsenalAffinity.PRECISION),
    REPAIR_MODULE(11, "Repair Module", ArsenalSlot.MODULE, ArsenalStat.RECOVERY),
    FLEET_MODULE(12, "Fleet Module", ArsenalSlot.MODULE, ArsenalStat.HULL, ArsenalAffinity.DRONE,
        geometry = ArsenalSlot.MODULE.geometry.copy(variant = ArsenalShapeVariant.FLEET)),
    SPOKED_VENTS(13, "Spoked Vents", ArsenalSlot.REAR_VENTS, ArsenalStat.MOVEMENT,
        isVisualEffect = true, hasTraining = false, hasPassive = false, affectsUpgradeTree = false),
    ARC_IMPACT(14, "Arc Impact", ArsenalSlot.IMPACT_EFFECT, ArsenalStat.IMPACT,
        isVisualEffect = true, hasTraining = false, hasPassive = false, affectsUpgradeTree = false),
    NEEDLE_MUZZLE(15, "Needle Muzzle", ArsenalSlot.MUZZLE_EFFECT, ArsenalStat.RELOAD,
        isVisualEffect = true, hasTraining = false, hasPassive = false, affectsUpgradeTree = false),
    SLIPSTREAM_TRAIL(16, "Slipstream Trail", ArsenalSlot.TRACK_EFFECT, ArsenalStat.MOVEMENT,
        isVisualEffect = true, hasTraining = false, hasPassive = false, affectsUpgradeTree = false),
    PULSE_EXHAUST(17, "Pulse Exhaust", ArsenalSlot.EXHAUST_EFFECT, ArsenalStat.MOVEMENT,
        isVisualEffect = true, hasTraining = false, hasPassive = false, affectsUpgradeTree = false),
    SUPPORT_MODULE(18, "Support Module", ArsenalSlot.SECONDARY_MODULE, ArsenalStat.RECOVERY),
    COMMAND_MODULE(19, "Command Module", ArsenalSlot.ADDITIONAL_MODULE, ArsenalStat.HULL, ArsenalAffinity.DRONE)
}

data class ArsenalModifier(
    val stat: ArsenalStat,
    val value: Int,
    val locked: Boolean = false,
    val legacyAffinity: ArsenalAffinity? = null,
) {
    init { require(value in 1..90) }

    fun bonus(target: ArsenalStat, frame: TankEvolution): Int {
        val primary = if (stat == target) value else 0
        return primary + if (legacyAffinity?.stat == target && legacyAffinity.matches(frame)) value else 0
    }
}

private fun legacyArsenalModifiers(archetype: ArsenalArchetype, percent: Int): List<ArsenalModifier> =
    if (!archetype.isVisualEffect) listOf(ArsenalModifier(archetype.stat, percent, legacyAffinity = archetype.affinity))
    else emptyList()

data class ArsenalItem(
    val id: Long,
    val archetype: ArsenalArchetype,
    val rarity: ArsenalRarity,
    val percent: Int,
    val paletteId: Int? = null,
    val modifiers: List<ArsenalModifier> = legacyArsenalModifiers(archetype, percent),
    val durability: Int = rarity.forgeDurability,
    val broken: Boolean = false,
    val forgeRevision: Long = 0,
    // Historical codec bit. Acquisition metadata does not change item behavior.
    val testOnly: Boolean = false,
    val visualId: Int? = null,
    val shiny: ArsenalShiny? = null,
    internal val themedSkillAffinity: Boolean = false,
) {
    val skillAffinity: Int get() = dev.david.tessel.core.content.ArsenalUpgradeOpportunities.affinity(this)
    val slot: ArsenalSlot get() = archetype.slot
    val title: String get() = archetype.title
    val condition: ArsenalCondition
        get() = when {
            broken -> ArsenalCondition.BROKEN
            durability == 0 -> ArsenalCondition.CRACKED
            else -> ArsenalCondition.HEALTHY
        }
    val modifierCapacity: Int get() = rarity.modifierCapacity
    val usesLegacyModifiers: Boolean get() = modifiers == legacyArsenalModifiers(archetype, percent)
    internal val canAdvanceForgeRevision: Boolean get() = forgeRevision < ArsenalForgeCodec.MAX_REVISION

    init {
        require(id > 0 && percent in rarity.rollRange)
        require(paletteId == null || paletteId in 0 until ArsenalPalette.SIZE && paletteId < 0xffff)
        require(visualId == null || visualId in 0 until 0xffff)
        require(shiny == null || rarity.id >= ArsenalRarity.EPIC.id && (visualId ?: 0) < ArsenalVisualWord.NO_SHAPE)
        require(durability in 0..255 && (!broken || durability == 0) && forgeRevision >= 0L)
        require(modifiers.size <= modifierCapacity)
    }

    fun bonus(stat: ArsenalStat, frame: TankEvolution): Int =
        if (broken) 0 else modifiers.sumOf { it.bonus(stat, frame) } + archetype.innatePassives.sumOf { it.bonus(stat, frame) }
}

object ArsenalCatalog {
    private const val EFFECT_MIGRATION_SEED = 0x5445535345464645L
    private const val APPEARANCE_SEED = 0x5445535341505045L
    private val bySlot = ArsenalArchetype.entries.groupBy { it.slot }
    private val byCategory = ArsenalArchetype.entries.groupBy { it.slot.parentCategory }

    /** A seeded roll has no inventory or wallet side effects. IDs come from the receiving inventory. */
    fun generate(
        id: Long, seed: Long, slot: ArsenalSlot? = null, rarity: ArsenalRarity? = null,
        modifierCount: Int? = null, maxValues: Boolean = false, category: ArsenalSlot? = null,
    ): ArsenalItem {
        val rng = Rng(seed)
        val grade = rarity ?: dailyRarity(rng.int(1, 100))
        require(category == null || category in ArsenalSlot.base)
        require(slot == null || category == null || slot.parentCategory == category)
        val pool = when {
            slot != null -> bySlot.getValue(slot)
            category != null -> byCategory.getValue(category)
            else -> ArsenalArchetype.entries
        }
        val type = pool[rng.int(0, pool.lastIndex)]
        val legacyValue = rng.int(grade.rollRange.first, grade.rollRange.last)
        val capacity = grade.modifierCapacity
        val full = Balance.Arsenal.ModifierRarities[grade.id].fillChancePercent
        val count = modifierCount?.coerceIn(0, capacity) ?: (0 until capacity).count { it == 0 || rng.int(1, 100) <= full }
        val rolls = List(count) {
            val roll = requireNotNull(rollModifier(type.slot, grade, rng))
            if (maxValues) roll.copy(value = roll.stat.rollRange(grade).last) else roll
        }
        val appearance = Rng(seed xor APPEARANCE_SEED)
        val palette = ArsenalPalette.roll(appearance.nextLong()).id
        val visualSeed = appearance.nextLong()
        val visual = if (type.slot == ArsenalSlot.BODY) ArsenalBodyGeometry.forRoll(visualSeed).id
            else ArsenalVisuals.roll(type.slot, visualSeed, id)
        return ArsenalItem(id, type, grade, legacyValue, paletteId = palette, modifiers = rolls, visualId = visual,
            shiny = ArsenalVisuals.rollShiny(seed,grade), themedSkillAffinity = true)
    }

    /** Old effect pieces had no rolls. Seed their first modifier once from their persisted identity. */
    internal fun migrateLegacyEffect(item: ArsenalItem): ArsenalItem {
        if (!item.archetype.isVisualEffect || item.modifiers.isNotEmpty()) return item
        val rng = Rng(EFFECT_MIGRATION_SEED xor item.id xor (item.archetype.id.toLong() shl 32))
        val modifier = requireNotNull(rollModifier(item.slot, item.rarity, rng))
        return item.copy(modifiers = listOf(modifier))
    }

    private val modifierPools = ArsenalSlot.entries.associateWith { slot ->
        ArsenalStat.entries.filter { it.weight(slot) > 0 }
    }

    fun canRollModifier(slot: ArsenalSlot, stat: ArsenalStat): Boolean = stat in modifierPools.getValue(slot)

    fun rollModifier(slot: ArsenalSlot, rarity: ArsenalRarity, rng: Rng): ArsenalModifier? {
        val pool = modifierPools.getValue(slot)
        if (pool.isEmpty()) return null
        var pick = rng.int(1, pool.sumOf { it.weight(slot) })
        val stat = pool.first { pick -= it.weight(slot); pick <= 0 }
        val range = stat.rollRange(rarity)
        return ArsenalModifier(stat, rng.int(range.first, range.last))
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
