package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.WeaponEffects

enum class ArsenalShape {
    ENGINE, HULL, BARREL, TRACKS, AMMO, MODULE, VENTS, IMPACT, MUZZLE, WAKE, EXHAUST, PAIRED_MODULE, RING_MODULE
}

enum class ArsenalMount {
    HULL, REAR, SIDES, CENTER, REAR_PAIR, MODULE_PAIR, MUZZLE, SHOT, CONTACT, WAKE;

    fun supports(frame: TankEvolution): Boolean =
        if (this == MUZZLE || this == SHOT) WeaponEffects.of(frame).mountedBarrel else true
}

enum class ArsenalShapeVariant { STANDARD, SURGE, RAIL, BRACED, FLEET }

/** Reusable native templates; the renderer supplies the frame's actual local mounting coordinates. */
data class ArsenalGeometry(
    val shape: ArsenalShape,
    val mount: ArsenalMount,
    val variant: ArsenalShapeVariant = ArsenalShapeVariant.STANDARD,
)

/** Definitions may supply several innate bonuses in addition to the instance's rolled modifiers. */
data class ArsenalInnatePassive(val stat: ArsenalStat, val value: Int, val condition: ArsenalAffinity? = null) {
    init { require(value in 1..90) }

    fun label(): String = stat.formatValue(value) + (condition?.let { " for ${it.title}" } ?: "")

    fun bonus(target: ArsenalStat, frame: TankEvolution): Int =
        if (stat == target && (condition == null || condition.matches(frame))) value else 0
}

enum class ArsenalCondition(val label: String) {
    HEALTHY("Healthy"), CRACKED("Cracked"), BROKEN("Broken")
}
