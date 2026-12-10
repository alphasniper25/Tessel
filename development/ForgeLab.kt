package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import dev.david.tessel.core.rng.Rng
import java.io.File

private const val ATTEMPT_CAP = 60
private val targets = mapOf(
    ArsenalSlot.ENGINE to GearStat.MOVEMENT,
    ArsenalSlot.BODY to GearStat.RESISTANCE,
    ArsenalSlot.BARREL to GearStat.FIRE_RATE,
    ArsenalSlot.TRACKS to GearStat.MAGNET,
    ArsenalSlot.AMMO to GearStat.CRIT_POWER,
    ArsenalSlot.MODULE to GearStat.COIN_INCOME,
    ArsenalSlot.SECONDARY_MODULE to GearStat.EXPERIENCE,
    ArsenalSlot.ADDITIONAL_MODULE to GearStat.REROLL_DISCOUNT,
)
private val scenarios = ArsenalRarity.entries.flatMap { rarity ->
    targets.entries.map { (slot, target) -> Triple(rarity, slot, target) }
}
private val crates = ArsenalMarket.crateOffers(ArsenalInventory())
private fun crateCost(currency: DepotCurrency) =
    crates.filter { it.currency == currency }.minOf { it.price.toDouble() / it.quantity }
private val goldCost = crateCost(DepotCurrency.GOLD)
private val gemCost = crateCost(DepotCurrency.GEMS)

private class ForgePilot(var item: ArsenalItem) {
    var gold = 0
    var gems = 0
    var rerolls = 0
    var repairs = 0
    var cracks = 0
    var fills = 0
    var durabilityUsed = 0
    var unchanged = 0

    fun checkout(action: ArsenalForgeAction) {
        val inventory = ArsenalInventory(items = mapOf(item.id to item), nextId = item.id + 1)
        val quote = requireNotNull(ArsenalForge.quote(inventory, item.id, action))
        check(quote.blocked == null) { quote.blocked.orEmpty() }
        val result = requireNotNull(ArsenalForge.commit(quote))
        val next = requireNotNull(result.item)
        gold += quote.gold
        gems += quote.gems
        when (action) {
            ArsenalForgeAction.REROLL -> {
                rerolls++
                if (result.cracked) cracks++
                if (!result.cracked && result.changedModifiers == 0) unchanged++
                durabilityUsed += item.durability - next.durability
            }
            ArsenalForgeAction.REPAIR -> repairs++
            ArsenalForgeAction.FILL -> fills++
            ArsenalForgeAction.DISMANTLE -> error("Pilot keeps its item until the report")
        }
        item = next
    }
}

private fun simulate(seed: Long, index: Int): List<Any> {
    val (rarity, slot, target) = scenarios[index % scenarios.size]
    check(ArsenalCatalog.canRollModifier(slot, target))
    val generated = ArsenalCatalog.generate(index + 1L, Rng(seed xor index.toLong()).nextLong(), slot, rarity)
    val goal = if (rarity < ArsenalRarity.RARE) 1 else 2
    val pilot = ForgePilot(generated)
    repeat(generated.modifierCapacity - generated.modifiers.size) { pilot.checkout(ArsenalForgeAction.FILL) }
    fun matches() = pilot.item.modifiers.count { it.stat == target }
    while (matches() < goal && pilot.rerolls < ATTEMPT_CAP) {
        if (pilot.item.cracked) pilot.checkout(ArsenalForgeAction.REPAIR)
        for ((position, modifier) in pilot.item.modifiers.withIndex()) {
            if (modifier.stat == target && !modifier.locked) {
                pilot.item = requireNotNull(ArsenalForge.setLocked(pilot.item, position, true))
            }
        }
        pilot.checkout(ArsenalForgeAction.REROLL)
    }

    val inventory = ArsenalInventory(items = mapOf(pilot.item.id to pilot.item), nextId = pilot.item.id + 1)
    val encoded = ArsenalFile.encode(inventory)
    check(ArsenalFile.decode(encoded) == inventory) { "Forge item failed the native inventory roundtrip" }
    val salvage = requireNotNull(ArsenalForge.quote(inventory, pilot.item.id, ArsenalForgeAction.DISMANTLE))
    val salvageRatio = salvage.goldReward / goldCost + salvage.gemReward / gemCost
    check(salvageRatio < 1.0) { "Simultaneous Gold and Gem salvage can return more than one crate" }
    return listOf(
        index, rarity.name, slot.name, target.name, goal, matches() >= goal, matches(), generated.modifiers.size,
        pilot.item.modifiers.size, pilot.gold, pilot.gems, pilot.rerolls, pilot.repairs, pilot.cracks,
        pilot.fills, pilot.durabilityUsed, pilot.unchanged, salvage.goldReward, salvage.gemReward, salvageRatio,
    )
}

fun main(args: Array<String>) {
    if (args.first() == "checksum") {
        println(GameBalance.CHECKSUM)
        return
    }
    val seed = args[2].toLong()
    File(args[5]).bufferedWriter().use { writer ->
        writer.appendLine("case,rarity,slot,target,goal,achieved,matches,initial_modifiers,final_modifiers,gold,gems,rerolls,repairs,cracks,fills,durability_used,unchanged,salvage_gold,salvage_gems,salvage_ratio")
        for (index in args[3].toInt() until args[4].toInt()) {
            writer.appendLine(simulate(seed, index).joinToString(","))
        }
    }
}
