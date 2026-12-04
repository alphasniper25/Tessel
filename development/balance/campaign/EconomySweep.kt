package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import kotlin.math.roundToLong

/** Independent price / reward cases. No AI, estimated win probabilities, or forced game outcomes. */
fun main() {
    var scenarios = 0L
    var fullyFunded = 0L
    var earlyAffordable = 0L
    var earlyCases = 0L
    for (mode in Difficulty.entries) for (stage in 1 until CoreRules.STAGE) {
        for (seats in listOf(1,2,4,8)) for (wealth in listOf(0.0,0.5,1.0,2.0)) {
            val value = CampaignEconomy.pickupBase(stage) * mode.coinValue * (1.0 + wealth)
            // Representative shopping basket: rank 6 damage, rank 12 reserve drive once eligible,
            // one heal and one reroll. Compare per-seat income against actual checkout functions.
            val utility = if (Upgrades.availableAt(Upgrades.RESERVE_DRIVE,stage)) Upgrades.RESERVE_DRIVE else Upgrades.SPEED
            val basket = Upgrades.price(Upgrades.DAMAGE,6,stage,mode) +
                Upgrades.price(utility, minOf(12,Upgrades.runCap(utility)-1),stage,mode) +
                Upgrades.healPrice(stage) + Upgrades.rerollPrice(stage,0)
            var previous = -1L
            for (drops in 0 until 2048) {
                val raw = (drops * value / seats).roundToLong()
                val paid = CampaignEconomy.pickupPayout(stage,raw)
                val reward = StageRewards.coins(stage,paid.toInt(),drops/(3*seats),mode)
                val total = paid + reward
                check(paid in 0..raw && total >= previous && total <= Int.MAX_VALUE && basket > 0)
                previous = total
                if (total >= basket) fullyFunded++
                if (stage == 1) {
                    earlyCases++
                    if (total >= Upgrades.price(Upgrades.DAMAGE,0,stage,mode)) earlyAffordable++
                }
                scenarios++
            }
        }
    }
    println("cases=$scenarios basketFunded=$fullyFunded firstCardAffordable=$earlyAffordable/$earlyCases")
    for (stage in listOf(1,5,15,30,40,49)) {
        val mode = Difficulty.NORMAL
        val raw = (100 * CampaignEconomy.pickupBase(stage) * mode.coinValue).roundToLong()
        val paid = CampaignEconomy.pickupPayout(stage,raw)
        val reward = StageRewards.coins(stage,paid.toInt(),40,mode)
        val price = Upgrades.price(Upgrades.DAMAGE,6,stage,mode)
        println("stage=$stage raw=$raw paid=$paid clear=$reward damage6=$price")
    }
}
