package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import dev.david.tessel.core.rng.Rng
import java.io.File

private val grades = ArsenalRarity.entries
private val labels = grades.map { it.name.lowercase() } + grades.map { "${it.name.lowercase()}-optimized" }

private fun capacityLoadout(world: World, build: Int, rng: Rng): Int {
    val grade = grades[build % grades.size]
    val optimized = build >= grades.size
    val frame = world.players.evolution[0]
    val offense = when {
        frame.melee -> listOf(GearStat.DAMAGE, GearStat.IMPACT, GearStat.SHIELD_RECHARGE)
        frame.drones -> listOf(GearStat.DRONE_SPEED, GearStat.DRONES, GearStat.DAMAGE, GearStat.DRONE_REPLACE)
        else -> listOf(GearStat.DAMAGE, GearStat.RELOAD, GearStat.FIRE_RATE, GearStat.CRIT_CHANCE, GearStat.CRIT_POWER)
    }
    val defense = listOf(GearStat.HULL, GearStat.RESISTANCE, GearStat.RECOVERY, GearStat.MOVEMENT)
    val items = ArsenalSlot.available(grade).map { slot ->
        val item = ArsenalCatalog.generate(slot.id + 1L, rng.nextLong(), slot, grade,
            modifierCount = if (optimized) grade.modifierCapacity else null, maxValues = optimized)
        val priorities = when (slot.parentCategory) {
            ArsenalSlot.BODY -> defense
            ArsenalSlot.ENGINE, ArsenalSlot.TRACKS -> listOf(GearStat.MOVEMENT, GearStat.RECOVERY)
            ArsenalSlot.MODULE -> listOf(GearStat.COIN_INCOME, GearStat.UPGRADE_LUCK, GearStat.SHOP_DISCOUNT)
            else -> offense
        }
        val focus = priorities.firstOrNull { ArsenalCatalog.canRollModifier(slot, it) }
        if (!optimized || focus == null) item else item.copy(modifiers = List(item.modifierCapacity) {
            ArsenalModifier(focus, focus.rollRange(grade).last)
        })
    }
    world.players.applySoloArsenal(ArsenalLoadout(items), newRun = true, progress = ArsenalRunProgress.EMPTY)
    return items.size
}

fun main(args: Array<String>) {
    if (args.first() == "checksum") {
        println(GameBalance.CHECKSUM)
        return
    }
    runCampaignCalibration(
        args[2].toLong(), args[3].toInt(), args[4].toInt(), File(args[5]), labels, ::capacityLoadout,
        buySkill = { false },
        extraStats = linkedMapOf(
            "movement" to { it.moveSpeed(0) },
            "resistance" to { it.arsenalBonus(0, GearStat.RESISTANCE) },
            "coin_gain" to { it.wealth(0) },
            "drone_speed_bonus" to { it.arsenalBonus(0, GearStat.DRONE_SPEED) },
        ),
    )
}
