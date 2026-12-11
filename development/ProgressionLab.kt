package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.core.rng.Rng
import java.io.File

private val milestones = listOf(5, 10, 20, 30, 40, 50)
private val fields = listOf("purchases", "ranks", "remaining", "affordable", "income", "coins", "damage", "dps", "hp", "resist", "capped")
private val policies = listOf("foundation", "balanced", "critical", "defensive", "economy", "specialized")

private fun weight(id: Int, frame: TankEvolution, policy: Int): Int {
    val specialty = when {
        frame.melee -> Upgrades.RAM_DAMAGE
        frame.drones -> Upgrades.DRONE_POWER
        else -> Upgrades.FIRE_RATE
    }
    return when {
        policy == 2 && id in listOf(Upgrades.CRITICAL_CHANCE, Upgrades.CRITICAL_DAMAGE) -> 12
        policy == 3 && id in listOf(Upgrades.MAX_HEALTH, Upgrades.REGEN, Upgrades.DAMAGE_RESISTANCE) -> 12
        policy == 4 && id in listOf(Upgrades.WEALTH, Upgrades.MAGNET, Upgrades.PICKUP_EFFICIENCY) -> 12
        id == specialty -> if (policy == 5) 12 else 7
        id == Upgrades.DAMAGE || id == Upgrades.MAX_HEALTH -> 7
        else -> 4
    }
}

private fun progression(case: Int, seed: Long): List<Any> {
    val frames = TankEvolution.entries
    val difficulties = Difficulty.entries
    val pair = case % (frames.size * difficulties.size)
    val profile = case / (frames.size * difficulties.size) % policies.size
    val frame = frames[pair % frames.size]
    val difficulty = difficulties[pair / frames.size]
    val runSeed = seed + pair * 7919L + profile * 1_000_003L
    val world = World(runSeed)
    world.reset(1, runSeed, difficulty)
    enableRoleCampaignFeatures(world)
    world.devSetFrame(frame)
    roleEquip(world, profile, Rng(runSeed xor 0x5E71))
    val player = world.players
    val shop = world.shop
    val result = mutableListOf<Any>(case, frame.name, difficulty.name, policies[profile], runSeed)
    var purchases = 0

    // Native rehearsal estimates skipped combat income while running the real shop.
    world.startBossRehearsal(50, true)
    while (world.stage < 50 && world.phase == Phase.SHOP) {
        val reward = (0 until TankEvolution.REWARD_SLOTS).firstOrNull {
            val id = shop.rewardOffer(0, it)
            id >= 0 && (id == TankEvolution.STAY_BASIC || TankEvolution.fromReward(id) == null)
        }
        if (reward != null) shop.pickPerk(world, 0, reward)
        if (shop.perkPending(0)) shop.devReward(world, DevReward.NONE)
        val affordable = (0 until SHOP_SLOTS).count { shop.canBuy(world, 0, it) }
        var rerolled = false
        for (attempt in 0 until 8) {
            val best = (0 until SHOP_SLOTS).filter { shop.canBuy(world, 0, it) }.maxByOrNull {
                val id = shop.item(0, it)
                weight(id, frame, profile) * shop.rarity(0, it).strengthPercent *
                    shop.levelsBought(world, 0, it).toDouble() / shop.price(world, 0, it).coerceAtLeast(1)
            }
            if (best != null) {
                check(shop.buy(world, 0, best))
                purchases++
            } else if (!rerolled && shop.canReroll(world, 0) && player.coins[0] >= 3L * shop.rerollPrice(world, 0)) {
                rerolled = shop.reroll(world, 0)
                if (!rerolled) break
            } else break
        }
        // Sample Stage 50 on entry, just after the last regular shop.
        if (world.stage in milestones || world.stage == 49) {
            val branches = (0 until Upgrades.count).filter { shop.offered(world, 0, it) }
            val remaining = branches.sumOf { (shop.rankCapacity(world, 0, it) - player.levels[0][it]).coerceAtLeast(0) }
            result.addAll(listOf(purchases, branches.sumOf { player.levels[0][it] }, remaining, affordable,
                player.earned[0], player.coins[0], player.damage(0), player.damagePerSecond(0), player.maxHp[0],
                player.damageResistance(0), branches.count { shop.remainingLevels(world, 0, it) == 0 }))
        }
        world.advanceBossRehearsal()
    }
    check(result.size == 5 + milestones.size * fields.size)
    return result
}

fun main(args: Array<String>) {
    if (args[0] == "checksum") {
        println(GameBalance.CHECKSUM)
        return
    }
    val seed = args[2].toLong()
    File(args[5]).bufferedWriter().use { writer ->
        writer.appendLine((listOf("case", "frame", "difficulty", "policy", "seed") +
            milestones.flatMap { stage -> fields.map { "${it}_${stage}" } }).joinToString(","))
        for (case in args[3].toInt() until args[4].toInt()) {
            writer.appendLine(progression(case, seed).joinToString(","))
        }
    }
}
