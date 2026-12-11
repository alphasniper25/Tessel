package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import dev.david.tessel.core.rng.Rng
import java.io.File

private val specialistStats = linkedMapOf(
    "empty" to emptyList(),
    "damage" to listOf(GearStat.DAMAGE, GearStat.DRONES, GearStat.IMPACT),
    "rate" to listOf(GearStat.FIRE_RATE, GearStat.RELOAD, GearStat.DRONE_REPLACE),
    "critical" to listOf(GearStat.CRIT_CHANCE, GearStat.CRIT_POWER),
    "piercing" to listOf(GearStat.PIERCE, GearStat.CALIBER),
    "economy" to listOf(GearStat.COIN_INCOME, GearStat.PICKUP_EFFICIENCY, GearStat.SHOP_DISCOUNT,
        GearStat.REROLL_DISCOUNT, GearStat.UPGRADE_LUCK),
    "regeneration" to listOf(GearStat.RECOVERY, GearStat.HEAL, GearStat.ABILITY_COOLDOWN),
    "defense" to listOf(GearStat.RESISTANCE, GearStat.HULL, GearStat.SHIELD_RECHARGE, GearStat.DRONE_HEALTH),
    "mixed-mythic" to emptyList(),
)

private fun equipSpecialist(world: World, build: Int, rng: Rng): Int {
    val focus = specialistStats.values.elementAt(build)
    val grade = ArsenalRarity.MYTHIC
    val items = if (build == 0) emptyList() else ArsenalSlot.available(grade).map { slot ->
        val item = ArsenalCatalog.generate(slot.id + 1L, rng.nextLong(), slot, grade,
            modifierCount = grade.modifierCapacity, maxValues = true)
        val available = focus.filter { ArsenalCatalog.canRollModifier(slot, it) }
        if (available.isEmpty()) item else item.copy(modifiers = List(item.modifierCapacity) {
            val stat = available[it % available.size]
            ArsenalModifier(stat, stat.rollRange(grade).last)
        })
    }
    world.players.applySoloArsenal(ArsenalLoadout(items), newRun = true, progress = ArsenalRunProgress.EMPTY)
    return items.size
}

fun main(args: Array<String>) {
    if (args[0] == "checksum") println(GameBalance.CHECKSUM)
    else runCampaignCalibration(args[2].toLong(), args[3].toInt(), args[4].toInt(), File(args[5]),
        specialistStats.keys.toList(), ::equipSpecialist, buySkill = { false })
}
