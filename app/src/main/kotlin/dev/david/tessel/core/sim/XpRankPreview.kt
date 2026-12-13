package dev.david.tessel.core.sim

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.UpgradeStat
import dev.david.tessel.core.content.Upgrades

/** Fixed-point run XP awarded by a pickup, shared by simulation and forecasts. */
internal fun pickupXp(players: PlayerState, seat: Int): Long {
    val wealth = players.upgradeDelta(seat, UpgradeStat.WEALTH).coerceAtLeast(0f)
    val experience = players.equipmentExperience(seat).coerceAtLeast(0)
    return ((8_000L + 80L * experience) * (1.0 + wealth)).toLong()
}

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

internal fun xpStatValue(players: PlayerState, id: Int, metrics: FloatArray): Float = when (id) {
    Upgrades.WEALTH -> pickupXp(players, 0) / 1000f
    Upgrades.MULTISHOT -> players.volley(0).toFloat()
    else -> xpTankMetric(id, players.evolution[0])?.let { metrics[it.ordinal] } ?: Float.NaN
}
