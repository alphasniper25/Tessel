package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import dev.david.tessel.core.rng.Rng
import java.io.File

private enum class Gear { EMPTY, LOW, MIXED, LEGENDARY, MYTHIC, REGEN, RESISTANCE, RAM_DAMAGE, REGEN_RESISTANCE }
private enum class Segment(val stage: Int, val seconds: Int) {
    EARLY(1, 180), MIDDLE(18, 180), LATE(33, 180), ENDURANCE(1, 2100)
}

private val meleeFrames = TankEvolution.entries.filter { it.melee }

private class RegenerationLab {
    private val world = World(1)
    private val input = Array(MAX_PLAYERS) { PlayerInput() }

    fun run(index: Int, seed: Long): List<Any> {
        val frame = meleeFrames[index % meleeFrames.size]
        val difficulty = Difficulty.entries[index / meleeFrames.size % Difficulty.entries.size]
        val pair = index % (meleeFrames.size * Difficulty.entries.size)
        val gear = Gear.entries[index / (meleeFrames.size * Difficulty.entries.size) % Gear.entries.size]
        val segment = Segment.entries[index / (meleeFrames.size * Difficulty.entries.size * Gear.entries.size)]
        val runSeed = seed + pair * 7_919L + segment.ordinal * 1_003_001L
        val p = world.players
        world.reset(1, runSeed, difficulty)
        world.enableExpandedSoloSkills()
        if (segment.stage > 1) world.skipTo(segment.stage)
        world.devSetFrame(frame)
        val equipment = gearLoadout(gear, Rng(runSeed xor 0x4D31L))
        p.applySoloArsenal(equipment, newRun = true, progress = ArsenalRunProgress.EMPTY)
        if (segment.stage > 1) seedRanks(segment)

        val startingRate = TICK_HZ.toFloat() / p.regenIntervalTicks(0)
        val startingImpact = p.ramDamage(0)
        val pilot = Agent(2, 0, Rng(runSeed xor 0x8851))
        var ticks = 0
        var shieldDown = 0
        var healed = 0
        var injuredTicks = 0
        var fightTicks = 0
        var incoming = 0
        var bossSpawn = -1
        var firstBossTicks = -1
        var rateSum = 0.0
        var purchasedRegen = p.levels[0][Upgrades.REGEN]

        while (!world.over && ticks < segment.seconds * TICK_HZ) {
            if (world.phase == Phase.SHOP) {
                buyUpgrades(gear)
                purchasedRegen = p.levels[0][Upgrades.REGEN]
                world.nextStage()
            }
            pilot.drive(world, 0, input[0])
            val aim = input[0]
            aim.fire = aim.aimX != 0f || aim.aimY != 0f
            if (aim.fire) {
                val retreat = p.hp[0] * 100 < p.maxHp[0] * 35 && ticks % (6 * TICK_HZ) < 2 * TICK_HZ
                val multiplier = if (retreat) -.85f else 1f
                aim.moveX = aim.aimX * multiplier
                aim.moveY = aim.aimY * multiplier
            }

            val hp = p.hp[0]
            val injured = hp < p.maxHp[0]
            val fighting = world.phase == Phase.FIGHT
            val interval = p.regenIntervalTicks(0)
            val recoveryDue = fighting && injured && p.regenProgress[0] + 1 >= interval
            if (fighting) {
                fightTicks++
                if (injured) injuredTicks++
                if (p.shieldCooldown[0] > 0) shieldDown++
                rateSum += TICK_HZ.toDouble() / interval
            }
            world.step(input)
            // Only the native passive clock can add HP during this combat step.
            // Shop healing is outside the measurement and the pilot avoids healing perks.
            val restored = if (recoveryDue && world.phase != Phase.CLEAR && p.regenProgress[0] == 0) 1 else 0
            healed += restored
            incoming += (hp + restored - p.hp[0]).coerceAtLeast(0)
            for (event in 0 until world.events.count) when (world.events.kind[event]) {
                Events.BOSS_IN -> if (bossSpawn < 0) bossSpawn = ticks
                Events.BOSS_DOWN -> if (firstBossTicks < 0 && bossSpawn >= 0) firstBossTicks = ticks - bossSpawn
            }
            world.events.clear()
            ticks++
        }
        return listOf(index, frame.name, difficulty.name, gear.name, segment.name, segment.stage, runSeed,
            equipment.items.size, startingRate, rateSum / fightTicks.coerceAtLeast(1),
            healed, healed * TICK_HZ.toFloat() / injuredTicks.coerceAtLeast(1), incoming, ticks,
            shieldDown.toDouble() / fightTicks.coerceAtLeast(1), startingImpact, p.dealt[0], purchasedRegen,
            world.stage, world.bossesDown, firstBossTicks, p.alive(0), world.victory)
    }

    private fun seedRanks(segment: Segment) {
        val late = segment == Segment.LATE
        val ranks = listOf(Upgrades.DAMAGE to if (late) 6 else 3, Upgrades.MAX_HEALTH to if (late) 5 else 3,
            Upgrades.REGEN to if (late) 3 else 2, Upgrades.SPEED to 3, Upgrades.CALIBER to 3,
            Upgrades.RAM_DAMAGE to 3, Upgrades.SHIELD_RECHARGE to 2)
        for ((id, count) in ranks) world.devSetUpgrade(id, count)
        if (late) world.players.rankPowerBonus[0][Upgrades.REGEN] = 45
    }

    private fun buyUpgrades(gear: Gear) {
        val shop = world.shop
        val p = world.players
        val stay = (0 until TankEvolution.REWARD_SLOTS).firstOrNull {
            shop.rewardOffer(0, it) == TankEvolution.STAY_BASIC
        }
        if (stay != null) shop.pickPerk(world, 0, stay)
        repeat(2) {
            if (p.hp[0] <= p.maxHp[0] - 3 && shop.canHeal(world, 0)) shop.heal(world, 0)
        }
        repeat(4) {
            val slot = (0 until SHOP_SLOTS).filter { shop.canBuy(world, 0, it) }.maxByOrNull {
                val weight = when (shop.item(0, it)) {
                    Upgrades.REGEN -> if (gear == Gear.REGEN || gear == Gear.REGEN_RESISTANCE) 20 else 9
                    Upgrades.RAM_DAMAGE, Upgrades.DAMAGE -> 12
                    Upgrades.MAX_HEALTH, Upgrades.CALIBER, Upgrades.SHIELD_RECHARGE -> 9
                    Upgrades.DAMAGE_RESISTANCE -> if (gear == Gear.RESISTANCE || gear == Gear.REGEN_RESISTANCE) 17 else 7
                    else -> 3
                }
                weight.toFloat() / shop.price(world, 0, it)
            } ?: return
            shop.buy(world, 0, slot)
        }
    }
}

private fun gearLoadout(profile: Gear, rng: Rng): ArsenalLoadout {
    val rarity = when (profile) {
        Gear.EMPTY -> return ArsenalLoadout.EMPTY
        Gear.LOW -> ArsenalRarity.COMMON
        Gear.MIXED -> ArsenalRarity.RARE
        Gear.LEGENDARY -> ArsenalRarity.LEGENDARY
        else -> ArsenalRarity.MYTHIC
    }
    val objectives = when (profile) {
        Gear.REGEN -> listOf(GearStat.RECOVERY)
        Gear.RESISTANCE -> listOf(GearStat.RESISTANCE)
        Gear.RAM_DAMAGE -> listOf(GearStat.IMPACT, GearStat.DAMAGE)
        Gear.REGEN_RESISTANCE -> listOf(GearStat.RECOVERY, GearStat.RESISTANCE)
        else -> emptyList()
    }
    return ArsenalLoadout(ArsenalSlot.available(rarity).map { slot ->
        val tier = if (profile == Gear.MIXED && slot != ArsenalSlot.BODY)
            ArsenalRarity.entries[rng.int(0, 4)] else rarity
        val item = ArsenalCatalog.generate(slot.id + 1L, rng.nextLong(), slot, tier,
            modifierCount = if (objectives.isEmpty()) null else tier.modifierCapacity,
            maxValues = objectives.isNotEmpty())
        val eligible = objectives.filter { ArsenalCatalog.canRollModifier(slot, it) }
        if (eligible.isEmpty()) item else item.copy(modifiers = List(item.modifierCapacity) {
            val stat = eligible[(it + slot.id) % eligible.size]
            ArsenalModifier(stat, stat.rollRange(tier).last)
        })
    })
}

fun main(args: Array<String>) {
    if (args[0] == "checksum") {
        println(GameBalance.CHECKSUM)
        return
    }
    val count = meleeFrames.size * Difficulty.entries.size * Gear.entries.size * Segment.entries.size
    val lab = RegenerationLab()
    File(args[5]).bufferedWriter().use { writer ->
        writer.appendLine("case,frame,difficulty,loadout,segment,start_stage,seed,slots,starting_regen_hp_s," +
            "mean_regen_hp_s,regenerated_hp,realized_injured_hp_s,incoming_hp,ticks,shield_downtime," +
            "starting_ram_damage,damage_dealt,regen_ranks,stage,bosses,boss_ticks,alive,victory")
        for (index in args[3].toInt() until args[4].toInt()) {
            require(index in 0 until count)
            writer.appendLine(lab.run(index, args[2].toLong()).joinToString(","))
        }
    }
}
