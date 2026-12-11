package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.rng.Rng
import java.io.File

/**
 * Paired opening runs using the production world, shop, guns and enemy reward rules.
 * All frames start available to the pilot. Run caps are a sampling boundary, not a balance rule.
 */
private class CampaignCalibration(
    private val seed: Long, private val labels: List<String>,
    private val equip: (World, Int, Rng) -> Int,
    private val buySkill: (World) -> Boolean,
    private val extraStats: Collection<(PlayerState) -> Number>,
) {
    private val world = World(seed)
    private val input = Array(MAX_PLAYERS) { PlayerInput() }

    fun scenario(index: Int): List<Any> {
        val frames = TankEvolution.entries
        val frame = frames[index % frames.size]
        val difficulty = Difficulty.entries[index / frames.size % Difficulty.entries.size]
        val build = index / (frames.size * Difficulty.entries.size) % labels.size
        val trial = index / (frames.size * Difficulty.entries.size * labels.size)
        val caseSeed = seed + trial * 1_000_003L + index % (frames.size * Difficulty.entries.size) * 7919L
        val rng = Rng(caseSeed)
        world.reset(1, caseSeed, difficulty)
        world.devSetFrame(frame)
        val pilot = world.players
        val equipped = equip(world, build, rng)
        val ai = Agent(2, 0, Rng(caseSeed xor 0xA1))
        val damage = pilot.damage(0)
        val fireRate = pilot.fireRate(0)
        val dps = pilot.damagePerSecond(0)
        val critPower = pilot.criticalMultiplier(0)
        val critChance = pilot.criticalChance(0)
        val pierce = pilot.pierce(0)
        val regenTicks = pilot.regenIntervalTicks(0)
        val rarities = IntArray(CardRarity.entries.size)
        fun recordOffers() {
            for (slot in 0 until SHOP_SLOTS) {
                if (world.shop.item(0, slot) >= 0) rarities[world.shop.rarity(0, slot).ordinal]++
            }
        }
        val ram = pilot.ramDamage(0)
        val drone = pilot.droneImpact(0)
        val maxHp = pilot.maxHp[0]
        val openingStats = extraStats.map { it(pilot) }
        val shop = world.shop
        var ticks = 0
        var firstWallet = -1
        var firstAffordable = -1
        var firstRerollPrice = -1
        var firstBossSpawn = -1
        var bossTime = -1
        var bossIncome = -1
        var bossStartIncome = 0
        var shops = 0
        var offersAffordable = 0
        var buys = 0
        var skills = 0
        var rerolls = 0
        var firstPurchaseStage = -1
        while (!world.over && ticks < TICK_HZ * 180) {
            if (world.isBossStage() && firstBossSpawn < 0 &&
                (0 until world.enemies.count).any { Bestiary.of(world.enemies.type[it]).boss }) {
                firstBossSpawn = ticks
                bossStartIncome = pilot.earned[0]
            }
            if (world.bossesDown > 0 && bossTime < 0) bossTime = ticks - firstBossSpawn
            if (world.phase == Phase.SHOP) {
                if (world.bossesDown > 0) {
                    bossIncome = pilot.earned[0] - bossStartIncome
                    break
                }
                shops++
                val reward = (0 until TankEvolution.REWARD_SLOTS).firstOrNull {
                    val id = shop.rewardOffer(0, it)
                    id >= 0 && (id == TankEvolution.STAY_BASIC || TankEvolution.fromReward(id) == null)
                }
                if (reward != null) shop.pickPerk(world, 0, reward)
                val eligible = (0 until SHOP_SLOTS).count { shop.canBuy(world, 0, it) }
                if (firstWallet < 0) {
                    firstWallet = pilot.coins[0]
                    firstAffordable = eligible
                    firstRerollPrice = shop.rerollPrice(world, 0)
                }
                offersAffordable += eligible
                recordOffers()
                if ((shops + index % frames.size) % 3 == 0 && shop.canReroll(world, 0)) {
                    val cheapest = (0 until SHOP_SLOTS).filter { shop.canBuy(world, 0, it) }
                        .minOfOrNull { shop.price(world, 0, it) } ?: 0
                    if (pilot.coins[0] - shop.rerollPrice(world, 0) >= cheapest && shop.reroll(world, 0)) {
                        rerolls++
                        recordOffers()
                    }
                }
                repeat(4) { attempt ->
                    val card = (0 until SHOP_SLOTS).filter { shop.canBuy(world, 0, it) }.maxByOrNull {
                        val weight = when (shop.item(0, it)) {
                            Upgrades.DAMAGE, Upgrades.MAX_HEALTH, Upgrades.RAM_DAMAGE, Upgrades.DRONE_POWER -> 6
                            Upgrades.FIRE_RATE, Upgrades.REGEN, Upgrades.SHIELD_RECHARGE -> 5
                            else -> 3
                        }
                        weight * shop.levelsBought(world, 0, it).toDouble() / shop.price(world, 0, it).coerceAtLeast(1)
                    }
                    if (card != null && shop.buy(world, 0, card)) {
                        buys++
                        if (firstPurchaseStage < 0) firstPurchaseStage = world.stage
                    } else if (attempt <= 1 && shop.canReroll(world, 0) &&
                        pilot.coins[0] >= shop.rerollPrice(world, 0) + 60) {
                        if (shop.reroll(world, 0)) {
                            rerolls++
                            recordOffers()
                        }
                    }
                }
                if (buySkill(world)) {
                    skills++
                    if (firstPurchaseStage < 0) firstPurchaseStage = world.stage
                }
                if (pilot.hp[0] <= pilot.maxHp[0] - 3 && shop.canHeal(world, 0)) shop.heal(world, 0)
                world.nextStage()
            }
            ai.drive(world, 0, input[0])
            world.step(input)
            world.events.clear()
            ticks++
        }
        return listOf(index, frame.name, difficulty.name, labels[build],
            equipped, caseSeed, damage, fireRate, dps, critPower, ram, drone, maxHp, ticks,
            pilot.alive(0), pilot.hp[0], pilot.dealt[0], pilot.fired[0], pilot.taken[0], pilot.kills[0],
            pilot.earned[0], pilot.coins[0], firstWallet, firstAffordable, firstRerollPrice, shops,
            offersAffordable, buys, skills, rerolls, firstPurchaseStage, world.stage, bossTime, bossIncome,
            critChance, pierce, regenTicks, *rarities.toTypedArray()) + openingStats
    }
}

internal fun runCampaignCalibration(
    seed: Long, start: Int, end: Int, output: File,
    labels: List<String> = listOf("empty", "mixed", "legendary", "mythic"),
    equip: (World, Int, Rng) -> Int = ::calibrationEquip,
    buySkill: (World) -> Boolean = ::calibrationSkill,
    extraStats: Map<String, (PlayerState) -> Number> = emptyMap(),
) {
    val lab = CampaignCalibration(seed, labels, equip, buySkill, extraStats.values)
    output.bufferedWriter().use { writer ->
        writer.appendLine("case,frame,difficulty,loadout,slots,seed,damage,fire_rate,dps,crit_power,ram,drone,max_hp,ticks," +
            "alive,hp,dealt,shots,taken,kills,income,wallet,first_wallet,first_affordable,first_reroll_price,shops," +
             "affordable,card_buys,skill_buys,rerolls,first_purchase_stage,end_stage,boss_ticks,boss_income," +
            "crit_chance,pierce,regen_ticks," + CardRarity.entries.joinToString(",") { "offers_${it.name.lowercase()}" } +
            extraStats.keys.joinToString("") { ",$it" })
        for (index in start until end) writer.appendLine(lab.scenario(index).joinToString(","))
    }
}

fun main(args: Array<String>) {
    if (args[0] == "checksum") println(GameBalance.CHECKSUM)
    else runCampaignCalibration(args[2].toLong(), args[3].toInt(), args[4].toInt(), File(args[5]))
}
