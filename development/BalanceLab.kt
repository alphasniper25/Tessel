package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import dev.david.tessel.core.rng.Rng
import dev.david.tessel.core.stats.Ledger
import java.io.File

/** Disposable scenarios around the production rules. Scenario indices never depend on shard order. */
private class BalanceLab(private val seed: Long, private val garage: Boolean) {
    private val world = World(seed)
    private val input = Array(MAX_PLAYERS) { PlayerInput() }
    private val frames = TankEvolution.entries
    private val difficulties = Difficulty.entries
    private val mastery by lazy { Ledger().apply { maxTankTree() }.equippedProfile(emptyMap(), false) }

    private fun random(index: Int) = Rng(seed xor ((index + 1L) * 0x4F1BBCDCBFA54001L))

    private fun build(index: Int, rng: Rng): ArsenalLoadout {
        if (index % 12 == 0) return ArsenalLoadout.EMPTY
        val body = ArsenalCatalog.generate(2, rng.nextLong(), ArsenalSlot.BODY,
            if (index % 3 == 0) null else ArsenalRarity.entries[(index / 3) % ArsenalRarity.entries.size])
        val slots = if (garage) ArsenalSlot.available(body.rarity) else ArsenalSlot.base
        val equipmentSeed = rng.nextLong()
        val items = slots.mapNotNull { slot ->
            val roll = Rng(equipmentSeed xor (slot.ordinal.toLong() * 0x4F1BBCDCBFA54001L))
            if (slot == ArsenalSlot.BODY) body
            else if (index % 12 == 1 && roll.int(0, 2) != 0) null
            else {
                val grade = if (index % 12 >= 10) ArsenalRarity.MYTHIC else null
                ArsenalCatalog.generate(slot.ordinal + 1L, roll.nextLong(), slot, grade,
                    modifierCount = if (index % 12 == 11) grade?.modifierCapacity else null, maxValues = index % 12 == 11)
            }
        }
        return ArsenalLoadout(items)
    }

    private fun setUp(index: Int, frame: TankEvolution, difficulty: Difficulty, rng: Rng): ArsenalLoadout {
        val loadout = build(index, random(index xor 0x0BADC0DE))
        world.reset(1, rng.nextLong(), difficulty)
        val pilot = world.players
        pilot.chooseCharacter(0, CharacterDef.entries[(index / 11) % CharacterDef.entries.size], difficulty.bonusHp)
        if (index % 4 == 2) pilot.expansionProfiles[0] = mastery
        world.devSetFrame(frame)
        pilot.applySoloArsenal(loadout, newRun = true, progress = ArsenalRunProgress.EMPTY)
        return loadout
    }

    fun equipment(index: Int): List<Any> {
        val frame = frames[index % frames.size]
        val loadout = build(index, random(index))
        val pilot = world.players
        // Avoid a full world reset for the fast stat-only sample.
        pilot.reset(1, 0)
        pilot.evolution[0] = frame
        pilot.applySoloArsenal(loadout, newRun = true)
        return listOf(index, frame.name, loadout.items.find { it.slot == ArsenalSlot.BODY }?.rarity?.name ?: "EMPTY",
            loadout.items.size, loadout.bonus(GearStat.DAMAGE, frame), loadout.bonus(GearStat.MOVEMENT, frame),
            loadout.bonus(GearStat.RECOVERY, frame), loadout.bonus(GearStat.HULL, frame),
            pilot.damagePerSecond(0), pilot.ramDamage(0), pilot.droneImpact(0), pilot.maxHp[0], pilot.moveSpeed(0),
            pilot.regenIntervalTicks(0), pilot.pierce(0), loadout.items.joinToString("|") { "${it.archetype.id}:${it.rarity.id}:${it.percent}" })
    }

    fun combat(index: Int, bosses: Boolean, campaign: Boolean): List<Any> {
        val frame = if (campaign || bosses) TankEvolution.BASIC else frames[index % frames.size]
        val difficulty = difficulties[(if (campaign || bosses) index else index / frames.size) % difficulties.size]
        val rng = random(index)
        val loadout = setUp(index, frame, difficulty, rng)
        val pilot = world.players
        val initialFrame = if (bosses) {
            val bossStage = (index / difficulties.size % (CoreRules.STAGE / Bestiary.BOSS_EVERY) + 1) * Bestiary.BOSS_EVERY
            world.startRandomBossRehearsal(bossStage)
            pilot.evolution[0]
        } else {
            if (!campaign) {
                val stage = WAVE_STAGES[(index / (frames.size * difficulties.size)) % WAVE_STAGES.size]
                if (index % 4 == 3 && stage > 1) {
                    world.skipTo(stage - 1)
                    world.devOpenShop()
                    pilot.coins[0] = 2_500
                    shop(world, 0, index % 4, index % 3, rng, secret = false)
                    world.nextStage()
                } else world.skipTo(stage)
            }
            frame
        }
        val startStage = world.stage
        val startHealth = pilot.maxHp[0]
        val startingDamage = pilot.dealt[0]
        val startingKills = pilot.kills[0]
        val startingCoins = pilot.earned[0]
        val startingBosses = world.bossesDown
        val ai = Agent(index % 3, (index / 3) % 4, rng)
        val maxTicks = TICK_HZ * when {
            campaign -> 960
            bosses -> 45
            else -> 9
        }
        var ticks = 0
        var bought = 0
        while (!world.over && ticks < maxTicks) {
            if (world.phase == Phase.SHOP) {
                if (!campaign) break
                bought += shop(world, 0, index % 4, index % 3, rng, index % 4 == 0)
                world.nextStage()
            }
            ai.drive(world, 0, input[0])
            if ((campaign || bosses) && ticks % 120 == 0) world.activateTechnique(0)
            world.step(input)
            world.events.clear()
            ticks++
        }
        return listOf(index, initialFrame.name, pilot.evolution[0].name, difficulty.name, startStage, world.stage,
            loadout.items.size, ticks, pilot.alive(0), world.victory, pilot.hp[0], startHealth,
            pilot.dealt[0] - startingDamage, pilot.taken[0], pilot.kills[0] - startingKills,
            pilot.earned[0] - startingCoins, world.bossesDown - startingBosses, bought,
            world.shop.arsenalRunSummary(world, 0)?.purchaseCount ?: 0, pilot.magnet(0))
    }

    fun pickup(index: Int): List<Any> {
        val rng = random(index)
        val frame = frames[index % frames.size]
        val difficulty = difficulties[index / frames.size % difficulties.size]
        setUp(index, frame, difficulty, rng)
        world.skipTo(1 + index % (CoreRules.STAGE - 1))
        world.devAllow(BooleanArray(Bestiary.size))
        val pilot = world.players
        val magnet = pilot.magnet(0)
        val raw = 1 + index % 40
        val distance = (index % 23 + 1) * magnet / 16f
        world.coins.add(1, pilot.x[0] + distance, pilot.y[0], 0f, 0f, raw)
        var ticks = 0
        while (world.coins.count > 0 && ticks < 150 && !world.over) {
            world.step(input)
            world.events.clear()
            ticks++
        }
        return listOf(index, frame.name, difficulty.name, world.stage, magnet, distance, raw, pilot.earned[0], ticks)
    }

    fun loot(index: Int): List<Any> {
        val rng = random(index)
        val ledger = Ledger().apply { grantTestCurrency(2_000, 100) }
        val empty = ArsenalInventory()
        val crates = ArsenalMarket.crateOffers(empty)
        val offer = crates[index % crates.size]
        val gold = if (offer.currency == DepotCurrency.GOLD) offer.price else 0
        val gems = if (offer.currency == DepotCurrency.GEMS) offer.price else 0
        check(ledger.spendAccount(gold, gems))
        val firstId = index.toLong() * 32 + 1
        val items = List(offer.quantity) { ArsenalMarket.crateItem(firstId + it, offer.currency, offer.category) }
        check(offer.currency != DepotCurrency.GEMS || items.all { it.rarity >= ArsenalRarity.RARE })
        check(offer.category == null || items.all { it.slot.parentCategory == offer.category })
        val salvageRatio = items.sumOf { item ->
            val tuning = GameBalance.Arsenal.Forge[item.rarity.id]
            tuning.dismantleGold / goldCrateUnitPrice + tuning.dismantleGems / gemCrateUnitPrice
        } / offer.quantity
        check(salvageRatio < 1.0)
        val materials = if (items.size >= 2) items.take(2) else items + ArsenalMarket.crateItem(firstId + 16, offer.currency)
        val inventory = ArsenalInventory(items = materials.associateBy { it.id }, nextId = firstId + 17)
        val quote = checkNotNull(inventory.fusionQuote(materials.map { it.id }))
        val favored = inventory.copy(favorites = setOf(materials[0].id))
        check(favored.fusionQuote(materials.map { it.id }) == null)
        check(inventory.fusionQuote(List(2) { materials[0].id }) == null)
        val bound = inventory.copy(presets = listOf(ArsenalPreset("Other", mapOf(materials[0].slot to materials[0].id))))
        check(bound.fusionQuote(materials.map { it.id }) == null)
        val emptyWallet = Ledger()
        check(!emptyWallet.spendAccount(2_000, 100))
        val fused = ledger.spendAccount(gold = quote.gold)
        val roll = rng.int(1, 100)
        return listOf(index, offer.currency.name, offer.quantity, offer.price, quote.gold, fused,
            quote.output.rarity.name, ledger.gold, ledger.gems, roll, items.joinToString("|") { it.rarity.name },
            items.joinToString("|") { it.slot.name }, offer.category?.name ?: "GENERAL", offer.productId, salvageRatio)
    }

    companion object {
        private val goldCrateUnitPrice = GameBalance.Arsenal.Crates.standard.bundlePrice / 10.0
        private val gemCrateUnitPrice = GameBalance.Arsenal.Crates.legendary.bundlePrice / 10.0
        private val WAVE_STAGES = listOf(1, 4, 9, 14, 21, 29, 34, 41, 46)
    }
}

private val headers = mapOf(
    "equipment" to "case,frame,body,slots,damage_pct,movement_pct,recovery_pct,hull_pct,gun_dps,ram_impact,drone_impact,hp,movement,regen_ticks,pierce,build",
    "combat" to "case,initial_frame,final_frame,difficulty,start_stage,end_stage,slots,ticks,alive,victory,hp,max_hp,dealt,hits,kills,coins,bosses,shop_buys,training_buys,magnet",
    "pickup" to "case,frame,difficulty,stage,magnet,distance,raw,paid,ticks",
    "loot" to "case,currency,quantity,price,fusion_price,fused,fusion_rarity,gold_left,gems_left,roll,rarities,slots,category,product,salvage_ratio",
)

fun main(args: Array<String>) {
    val kind = args[0]
    val seed = args[2].toLong()
    val start = args[3].toInt()
    val end = args[4].toInt()
    if (kind == "checksum") {
        println(GameBalance.CHECKSUM)
        return
    }
    val lab = BalanceLab(seed, args[1] == "garage")
    val header = headers.getValue(if (kind in listOf("campaign", "boss")) "combat" else kind)
    File(args[5]).bufferedWriter().use { writer ->
        writer.appendLine(header)
        for (index in start until end) {
            val row = when (kind) {
                "equipment" -> lab.equipment(index)
                "boss" -> lab.combat(index, bosses = true, campaign = false)
                "campaign" -> lab.combat(index, bosses = false, campaign = true)
                "combat" -> lab.combat(index, bosses = false, campaign = false)
                "pickup" -> lab.pickup(index)
                "loot" -> lab.loot(index)
                else -> error("Unknown scenario $kind")
            }
            writer.appendLine(row.joinToString(","))
        }
    }
}
