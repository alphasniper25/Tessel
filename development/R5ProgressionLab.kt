package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.rng.Rng
import dev.david.tessel.core.stats.Ledger
import java.io.File
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType
import kotlin.math.max

private val gearNames = listOf("empty", "common", "uncommon", "mixed_rare", "epic", "legendary", "mythic", "stacked_mythic")
private enum class Policy {
    BEGINNER, ORDINARY, SKILLED, OPTIMIZE, RANDOM, ECONOMY, SAVER, DAMAGE, DEFENSE, RAM, DRONE, ZERO
}

private data class Scenario(val frame: TankEvolution, val difficulty: Difficulty, val gear: Int,
    val policy: Policy, val seed: Long)

/** Reuses the existing native repertoire while preserving a stable seed independent of worker count. */
private fun scenario(seed: Long, index: Int, cohort: String): Scenario {
    val frames = TankEvolution.entries
    val pairCount = frames.size * Difficulty.entries.size
    val pair = index % pairCount
    val block = index / pairCount
    val frame = frames[pair % frames.size]
    val difficulty = Difficulty.entries[pair / frames.size]
    val gear = if (cohort == "empty") 0 else (pair + block) % gearNames.size
    val policy = if (cohort == "empty") Policy.ZERO else Policy.entries[(pair / gearNames.size + block) % Policy.entries.size]
    return Scenario(frame, difficulty, gear, policy, seed + index * 1_000_003L)
}

private fun weight(id: Int, frame: TankEvolution, policy: Policy): Int = when {
    policy == Policy.ECONOMY && id in economy -> 15
    policy == Policy.DEFENSE && id in survival -> 15
    policy in listOf(Policy.DAMAGE, Policy.OPTIMIZE) && id in offense -> 15
    (policy == Policy.RAM || frame.melee) && id in ram -> 12
    (policy == Policy.DRONE || frame.drones) && id in drones -> 12
    id in survival || id == Upgrades.DAMAGE -> 8
    else -> 4
}

private val economy = setOf(Upgrades.WEALTH, Upgrades.MAGNET, Upgrades.PICKUP_EFFICIENCY)
private val survival = setOf(Upgrades.MAX_HEALTH, Upgrades.REGEN, Upgrades.DAMAGE_RESISTANCE)
private val offense = setOf(Upgrades.DAMAGE, Upgrades.FIRE_RATE, Upgrades.CRITICAL_CHANCE, Upgrades.CRITICAL_DAMAGE)
private val ram = setOf(Upgrades.RAM_DAMAGE, Upgrades.REGEN, Upgrades.SHIELD_RECHARGE)
private val drones = setOf(Upgrades.DRONE_POWER, Upgrades.DRONE_SPEED, Upgrades.FIRE_RATE)

private fun equip(world: World, case: Scenario, rng: Rng): Int {
    val profile = case.gear
    val body = ArsenalRarity.entries.getOrNull((profile - 1).coerceAtMost(ArsenalRarity.entries.lastIndex))
    val items = if (body == null || profile == 0) emptyList() else ArsenalSlot.available(body).map { slot ->
        val rarity = if (profile == 3 && slot != ArsenalSlot.BODY)
            ArsenalRarity.entries[rng.int(0, ArsenalRarity.EPIC.ordinal)] else body
        val item = ArsenalCatalog.generate(slot.id + 1L, rng.nextLong(), slot, rarity,
            modifierCount = if (profile == 7) rarity.modifierCapacity else null, maxValues = profile == 7)
        if (profile != 7 || r5Affinity(item) < 0) item else (1L..128L).asSequence().map { delta ->
            item.copy(id = 1L + slot.id * 128L + delta)
        }.firstOrNull { r5Affinity(it) == Upgrades.REGEN } ?: item
    }
    val loadout = ArsenalLoadout(items)
    if (world.playerCount == 1) world.players.applySoloArsenal(loadout, newRun = true, progress = ArsenalRunProgress.EMPTY)
    else for (seat in 0 until world.playerCount)
        world.players.applyArsenal(seat, loadout, newRun = true, progress = ArsenalRunProgress.EMPTY)
    return items.size
}

private fun reachPreferred(frame: TankEvolution, target: TankEvolution): Boolean {
    var child = target
    while (true) {
        if (child == frame) return true
        if (child == TankEvolution.BASIC) return false
        child = TankEvolution.fromId(child.parent)
    }
}

private fun chooseReward(world: World, target: TankEvolution, synthetic: Boolean) {
    val shop = world.shop
    val options = (0 until TankEvolution.REWARD_SLOTS).filter { shop.rewardOffer(0, it) >= 0 }
    val evolution = options.filter { TankEvolution.fromReward(shop.rewardOffer(0, it)) != null }
    if (options.isEmpty()) return
    val stay = options.firstOrNull { shop.rewardOffer(0, it) == TankEvolution.STAY_BASIC }
    val preferred = evolution.firstOrNull { reachPreferred(TankEvolution.fromReward(shop.rewardOffer(0, it))!!, target) }
    val slot = when {
        preferred != null && !synthetic -> preferred
        stay != null && (synthetic || target.secret || target == TankEvolution.BASIC) -> stay
        evolution.isEmpty() -> options.first()
        !synthetic -> evolution.first()
        else -> null
    }
    if (slot != null) check(shop.pickPerk(world, 0, slot))
    if (synthetic && shop.perkPending(0)) shop.devReward(world, DevReward.NONE)
    if (shop.perkPending(0) && !synthetic) chooseReward(world, target, synthetic)
}

private data class DirectQuote(val id: Int, val rank: Int, val from: CardRarity, val price: Int)

private class ShopTelemetry {
    val stages = ArrayList<String>(50)
    val rarities = IntArray(CardRarity.entries.size)
    val promotionRarities = IntArray(CardRarity.entries.size)
    var purchases = 0
    var promotions = 0
    var rerolls = 0
    var spent = 0
    var promotionSpent = 0
    var rankSpent = 0
    var rerollSpent = 0
    var firstCapped = 0
    var firstNoOffers = 0
    var longestNoOffers = 0
    var streak = 0
    var precedingIncome = 0

    fun store(world: World, case: Scenario, rng: Rng, synthetic: Boolean, bossTicks: Int) {
        val shop = world.shop
        val player = world.players
        chooseReward(world, case.frame, synthetic)
        val frame = player.evolution[0]
        val preDamage = player.damagePerSecond(0)
        val bank = player.coins[0]
        val offers = (0 until SHOP_SLOTS).count { shop.item(0, it) >= 0 }
        val affordable = (0 until SHOP_SLOTS).count { shop.canBuy(world, 0, it) }
        val current = (0 until Upgrades.count).filter { shop.offered(world, 0, it) }
        val owned = current.sumOf { r5Owned(world, it) }
        val capacity = current.sumOf { r5Capacity(world, 0, it) }
        val ready = current.filter { shop.available(world, 0, it) }.sumOf { shop.remainingLevels(world, 0, it) }
        val promotionOffers = (0 until SHOP_SLOTS).count { r5Promotion(world, 0, it) } +
            current.sumOf { id -> r5Ranks(world, id).withIndex().count { (i, tier) ->
                r5Quote(world, id, i + 1, tier) != null
            } }
        val future = r5Future(world, 0)
        check(future || ready == 0 && promotionOffers == 0) { "A reachable upgrade was reported complete at stage ${world.stage}" }
        if (firstCapped == 0 && !future) firstCapped = world.stage
        if (affordable == 0) {
            if (firstNoOffers == 0) firstNoOffers = world.stage
            longestNoOffers = max(longestNoOffers, ++streak)
        } else streak = 0
        if (case.policy != Policy.ZERO && player.hp[0] * 2 < player.maxHp[0] && shop.canHeal(world, 0))
            shop.heal(world, 0)
        var actions = 0
        var promoted = 0
        var refreshes = 0
        var free = 0
        var stagePromotionSpent = 0
        var stageRankSpent = 0
        var stageRerollSpent = 0
        var stageFreeRerolls = 0
        val budget = if (case.policy == Policy.BEGINNER) 2 else 7
        if (case.policy != Policy.ZERO) for (choice in 0 until budget) {
            val candidates = (0 until SHOP_SLOTS).filter { s ->
                shop.canBuy(world, 0, s) && (case.policy != Policy.SAVER || shop.rarity(0, s) >= CardRarity.EPIC)
            }
            val slot = if (case.policy == Policy.RANDOM && candidates.isNotEmpty()) candidates[rng.int(0, candidates.lastIndex)]
                else candidates.maxByOrNull {
                    val id = shop.item(0, it)
                    val target = Upgrades.offerStrengthPercent(id, shop.rarity(0, it), world.expandedSoloSkills)
                    val from = r5PromotionFrom(world, 0, it)
                    val effect = if (from != null)
                        target - Upgrades.offerStrengthPercent(id, from, world.expandedSoloSkills)
                    else target * shop.levelsBought(world, 0, it)
                    weight(id, frame, case.policy) * effect.coerceAtLeast(0).toDouble() / shop.price(world, 0, it).coerceAtLeast(1)
                }
            if (slot != null) {
                val promotion = r5Promotion(world, 0, slot)
                val grade = shop.rarity(0, slot).ordinal
                val price = shop.price(world, 0, slot)
                check(shop.buy(world, 0, slot))
                check(player.coins[0] >= 0)
                if (price == 0) free++
                if (promotion) {
                    promoted++
                    promotionRarities[grade]++
                    stagePromotionSpent += price
                } else {
                    actions++
                    rarities[grade]++
                    stageRankSpent += price
                }
            } else if (refreshes < 2 && case.policy != Policy.BEGINNER && shop.canReroll(world, 0) &&
                player.coins[0] >= shop.rerollPrice(world, 0) * 2L) {
                val before = player.coins[0]
                if (!shop.reroll(world, 0)) break
                val charge = before - player.coins[0]
                stageRerollSpent += charge
                if (charge == 0) stageFreeRerolls++
                refreshes++
            } else break
        }
        val promotionBudget = when (case.policy) {
            Policy.ZERO, Policy.BEGINNER -> 0
            Policy.OPTIMIZE, Policy.ECONOMY -> if (world.stage >= 30) 16 else 5
            else -> if (world.stage >= 30) 8 else 3
        }
        for (attempt in 0 until promotionBudget) {
            val quote = current.asSequence().flatMap { id ->
                // Earlier ranks of the same rarity cost less for the same stat gain.
                r5Ranks(world, id).withIndex().distinctBy { it.value }.asSequence().mapNotNull { (i, tier) ->
                    val cost = r5Quote(world, id, i + 1, tier) ?: return@mapNotNull null
                    DirectQuote(id, i + 1, tier, cost)
                }
            }.filter { it.price <= player.coins[0] }.maxByOrNull {
                val next = CardRarity.entries[it.from.ordinal + 1]
                val delta = Upgrades.offerStrengthPercent(it.id, next, world.expandedSoloSkills) -
                    Upgrades.offerStrengthPercent(it.id, it.from, world.expandedSoloSkills)
                weight(it.id, frame, case.policy) * delta.toDouble() / it.price
            } ?: break
            check(r5Promote(world, quote.id, quote.rank, quote.from))
            promoted++
            promotionRarities[quote.from.ordinal + 1]++
            stagePromotionSpent += quote.price
        }
        val recordedRanks = current.flatMap { r5Ranks(world, it) }
        val shopSpend = bank - player.coins[0]
        purchases += actions
        promotions += promoted
        rerolls += refreshes
        spent += shopSpend
        promotionSpent += stagePromotionSpent
        rankSpent += stageRankSpent
        rerollSpent += stageRerollSpent
        if (firstCapped == 0 && !r5Future(world, 0)) firstCapped = world.stage
        val income = player.earned[0] - precedingIncome
        precedingIncome = player.earned[0]
        stages += listOf(world.stage, frame.name, owned, capacity, ready, offers, affordable, promotionOffers,
            if (future) 1 else 0, actions, promoted, refreshes, free, income, shopSpend, player.coins[0],
            player.damagePerSecond(0), player.damagePerSecond(0) - preDamage, player.hp[0], player.maxHp[0],
            player.taken[0], bossTicks, stagePromotionSpent, stageRankSpent, stageRerollSpent,
            recordedRanks.count { it.name == "LEGENDARY" }, recordedRanks.count { it.name == "MYTHIC" },
            recordedRanks.size, stageFreeRerolls, refreshes - stageFreeRerolls).joinToString(":")
    }
}

private data class IncomeSamples(val earned: IntArray) {
    fun sample(rng: Rng) = earned[rng.int(0, earned.lastIndex)]
}

private class ProgressionPilot(seed: Long, private val variant: String,
    private val maxTicks: Int, private val calibrated: Map<Pair<Difficulty, Int>, IncomeSamples>) {
    private val world = World(seed)
    private val inputs = Array(MAX_PLAYERS) { PlayerInput() }
    private val mastery by lazy { Ledger().apply { maxTankTree() }.equippedProfile(emptyMap(), false) }

    fun run(index: Int, c: Scenario, fast: Boolean, team: Boolean): List<Any> {
        val rng = Rng(c.seed xor 0x524535L)
        val play = Agent(c.policy.ordinal.coerceAtMost(2), (c.policy.ordinal / 2) % 4, Rng(c.seed), currentRam = true)
        val partner = Agent(1, 0, Rng(c.seed xor 0x53454154L), currentRam = true)
        world.reset(if (team && !fast) 2 else 1, c.seed, c.difficulty)
        if (world.playerCount == 1) world.enableExpandedSoloSkills() else world.enableCoopCampaignSkills()
        configureR5(world, variant)
        world.players.campaignAbilities = true
        // Full pilots start in the production starting hull; all-frame fixtures are fast only.
        if (fast) world.devSetFrame(c.frame)
        if (c.gear >= 3) world.players.expansionProfiles[0] = mastery
        val gear = equip(world, c, rng)
        val receipts = ShopTelemetry()
        var ticks = 0
        var abilities = 0
        var bossStart = -1
        var calibratedShops = 0
        if (fast) {
            var modeledEarned = 0
            var modeledBank = 0
            world.startBossRehearsal(50, true)
            while (world.phase == Phase.SHOP) {
                val source = calibrated[c.difficulty to world.stage]
                if (calibrated.isNotEmpty()) {
                    val income = source?.sample(rng) ?: (world.players.earned[0] - modeledEarned)
                    world.players.earned[0] = modeledEarned + income
                    world.players.coins[0] = CampaignEconomy.addCoins(modeledBank, income)
                    if (source != null) calibratedShops++
                }
                receipts.store(world, c, rng, synthetic = true, bossTicks = -1)
                modeledEarned = world.players.earned[0]
                modeledBank = world.players.coins[0]
                world.advanceBossRehearsal()
            }
        } else {
            while (!world.over && ticks < maxTicks) {
                if (world.boss >= 0 && bossStart < 0) bossStart = ticks
                if (world.phase == Phase.SHOP) {
                    receipts.store(world, c, rng, synthetic = false, bossTicks = if (bossStart < 0) -1 else ticks - bossStart)
                    if (world.playerCount > 1) shop(world, 1, 1, 1, rng, secret = false)
                    bossStart = -1
                    world.nextStage()
                }
                play.drive(world, 0, inputs[0])
                if (world.playerCount > 1) partner.drive(world, 1, inputs[1])
                if (inputs[0].fire && ticks % 90 == 0 && world.activateTechnique(0)) abilities++
                world.step(inputs)
                world.events.clear()
                ticks++
            }
        }
        val outcome = when {
            fast -> "modeled"
            world.victory -> "victory"
            world.over -> "defeat"
            else -> "timeout"
        }
        return listOf(index, c.seed, c.frame.name, world.players.evolution[0].name, c.difficulty.name,
            gearNames[c.gear], gear, c.policy.name.lowercase(), variant, outcome, ticks, world.stage,
            receipts.purchases, receipts.promotions, receipts.rerolls, receipts.spent, receipts.firstCapped,
            receipts.firstNoOffers, receipts.longestNoOffers, abilities, calibratedShops,
            receipts.promotionSpent, receipts.rankSpent, receipts.rerollSpent,
            receipts.rarities.joinToString(":"), receipts.promotionRarities.joinToString(":"), receipts.stages.joinToString("|"))
    }
}

private fun loadIncome(path: String?): Map<Pair<Difficulty, Int>, IncomeSamples> {
    if (path.isNullOrEmpty()) return emptyMap()
    return File(path).useLines { lines ->
        lines.drop(1).map { row ->
            val fields = row.split(',')
            require(fields.size == 3)
            (Difficulty.valueOf(fields[0]) to fields[1].toInt()) to fields[2].toInt()
        }.groupBy({ it.first }, { it.second }).mapValues { IncomeSamples(it.value.toIntArray()) }
    }
}

private fun verifyEmptyEarlyRammerShop(seed: Long, variant: String) {
    val world = World(seed)
    world.reset(1, seed, Difficulty.EASY)
    world.enableExpandedSoloSkills()
    configureR5(world, variant)
    world.devSetFrame(TankEvolution.RAMMER)
    world.skipTo(6)
    world.devOpenShop()
    val staged = world.capture().apply {
        coins[0] = 263
        stockSaved[0] = true
        stock[0].fill(-1)
        val lanes = (0 until Upgrades.count).filter { world.shop.offered(world, 0, it) }
        for (id in lanes) {
            levels[0][id] = Upgrades.soloRankLimit(r5Capacity(world, 0, id), 6)
        }
    }
    world.restore(staged, seed, allowArsenal = true) { true }
    check((0 until SHOP_SLOTS).all { world.shop.item(0, it) < 0 })
    check(r5Future(world, 0)) { "Stage-six Rammer empty shelf incorrectly reports complete progression" }
    check(world.players.coins[0] == 263)
}

fun main(args: Array<String>) {
    if (args[0] == "checksum") {
        println(GameBalance.CHECKSUM)
        return
    }
    val seed = args[2].toLong()
    val total = args[4].toInt()
    val maxTicks = args[7].toInt() * TICK_HZ
    val cohort = args[6]
    val variant = args[1]
    val fast = args[0] != "progression-validate"
    if (args[0] == "progression-regression") verifyEmptyEarlyRammerShop(seed, variant)
    val calibration = loadIncome(args.getOrNull(8))
    val pilot = ProgressionPilot(seed, variant, maxTicks, calibration)
    File(args[5]).bufferedWriter().use { writer ->
        writer.appendLine("case,seed,target_frame,final_frame,difficulty,gear,items,policy,variant,outcome,ticks,end_stage," +
            "purchases,promotions,rerolls,spent,first_cap,first_unaffordable,longest_unaffordable,abilities,calibrated_shops," +
            "promotion_spent,rank_spent,reroll_spent," +
            "purchase_rarities,promotion_rarities,shops")
        for (index in args[3].toInt() until total) {
            writer.appendLine(pilot.run(index, scenario(seed, index, cohort), fast, team = cohort == "team").joinToString(","))
        }
    }
    val processCpu = (ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean)
        ?.processCpuTime ?: -1
    val heapPeak = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }.sumOf { it.peakUsage.used }
    println("R5_WORKER $processCpu $heapPeak")
}
