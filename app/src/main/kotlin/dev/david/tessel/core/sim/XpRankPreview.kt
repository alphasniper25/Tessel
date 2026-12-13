package dev.david.tessel.core.sim

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades

/** Run XP is stored in thousandths. Growth is shared, equipment XP applies to its wearer. */
internal fun combatXp(players: PlayerState, seat: Int, base: Long, growth: Float): Long {
    val experience = players.equipmentExperience(seat).coerceAtLeast(0)
    return (base * (1.0 + experience / 100.0) * (1.0 + growth)).toLong()
}

internal fun growth(players: PlayerState, seat: Int) = players.wealth(seat).coerceAtLeast(0f)

internal fun pickupXp(players: PlayerState, seat: Int, teamGrowth: Float = growth(players, seat)): Long =
    combatXp(players, seat, 8_000L + 80L * players.pickupEfficiency(seat).coerceAtLeast(0), teamGrowth)

internal fun penetrationBudget(damage: Float, ranks: Int): Float =
    damage * (1f + .8f * ranks / (1f + ranks))

internal fun remainingPenetration(budget: Float, rawDamage: Float, hp: Float, dealt: Float): Float =
    if (dealt >= hp && hp > 0f) (budget - rawDamage * hp / dealt).coerceAtLeast(0f) else 0f

data class XpRankPreview(val current: Float, val nextRank: Float, val promotion: Float)

internal fun xpTankMetric(id: Int, frame: TankEvolution): TankMetric? = when (id) {
    Upgrades.DAMAGE, Upgrades.CORE_BREAKER, Upgrades.CANNON_PAYLOAD, Upgrades.DRONE_POWER,
    Upgrades.DRONE_RELAY -> TankMetric.DAMAGE
    Upgrades.RAM_DAMAGE -> TankMetric.DAMAGE.takeIf { frame.melee }
    Upgrades.FIRE_RATE, Upgrades.PHASE_CAPACITOR, Upgrades.CANNON_CYCLE -> when {
        frame.drones -> TankMetric.DRONE_REPLACE
        frame.melee -> null
        else -> TankMetric.RELOAD
    }
    Upgrades.RANGE -> when {
        frame.drones -> TankMetric.COMMAND_RANGE
        frame.melee -> null
        else -> TankMetric.RANGE
    }
    Upgrades.VELOCITY -> TankMetric.PROJECTILE_SPEED
    Upgrades.PIERCE -> TankMetric.PIERCE
    Upgrades.SPEED, Upgrades.AFTERBURNER -> TankMetric.SPEED
    Upgrades.MAX_HEALTH, Upgrades.TITAN_PLATING, Upgrades.GUARDIAN_KIT -> TankMetric.MAX_HP
    Upgrades.MAGNET, Upgrades.SCAVENGER -> TankMetric.MAGNET
    Upgrades.CALIBER -> when {
        frame.drones -> TankMetric.DRONE_SIZE
        frame.melee -> TankMetric.RAM_SIZE
        else -> TankMetric.SIZE
    }
    Upgrades.HEAL_POWER, Upgrades.FIELD_MEDIC -> TankMetric.HEAL
    Upgrades.REGEN -> TankMetric.REGEN
    Upgrades.SHIELD_RECHARGE -> TankMetric.SHIELD
    Upgrades.CRITICAL_CHANCE -> TankMetric.CRIT_CHANCE
    Upgrades.CRITICAL_DAMAGE -> TankMetric.CRIT_POWER
    Upgrades.DAMAGE_RESISTANCE -> TankMetric.DAMAGE_RESISTANCE
    Upgrades.PICKUP_EFFICIENCY -> TankMetric.PICKUP_EFFICIENCY
    Upgrades.DRONE_SPEED -> TankMetric.DRONE_SPEED
    else -> null
}

internal fun xpStatValue(players: PlayerState, id: Int, metrics: FloatArray, teammateGrowth: Float): Float = when (id) {
    Upgrades.WEALTH -> maxOf(growth(players, 0), teammateGrowth)
    Upgrades.PIERCE -> if (players.evolution[0].drones) players.droneTargets(0).toFloat()
        else penetrationBudget(players.damage(0), players.pierce(0))
    Upgrades.CALIBER -> {
        val frame = players.evolution[0]
        if (frame.drones || frame.melee) metrics[xpTankMetric(id, frame)!!.ordinal]
        else players.bulletRadius(0) / dev.david.tessel.core.content.TankWeaponGeometry.baseRadius(frame)
    }
    Upgrades.MULTISHOT -> players.volley(0).toFloat()
    else -> xpTankMetric(id, players.evolution[0])?.let { metrics[it.ordinal] } ?: Float.NaN
}
