package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

import kotlin.math.pow
import kotlin.math.roundToInt

/** Economy bands are shared by all tank families. Coins and prices use the
 * same gentler denomination curve. Early affordability is retained; late
 * performance bonuses are deliberately smaller in real purchasing power. */
object CampaignEconomy {
    fun addCoins(balance: Int, income: Int): Int =
        (balance.toLong() + income).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    const val PRICE_GROWTH=B.Economy.priceGrowth
    const val PICKUP_GROWTH=B.Economy.pickupGrowth
    data class Band(val through:Int,val base:Int,val bonusCap:Int,val killBonus:Double,val pickupShare:Float)
    val bands=listOf(
        B.Economy.ClearBands.STAGE_1.let { Band(it.through, it.base, it.bonusCap, it.killBonus, it.pickupShare) },
        B.Economy.ClearBands.STAGE_5.let { Band(it.through, it.base, it.bonusCap, it.killBonus, it.pickupShare) },
        B.Economy.ClearBands.STAGE_15.let { Band(it.through, it.base, it.bonusCap, it.killBonus, it.pickupShare) },
        B.Economy.ClearBands.STAGE_30.let { Band(it.through, it.base, it.bonusCap, it.killBonus, it.pickupShare) },
        B.Economy.ClearBands.STAGE_50.let { Band(it.through, it.base, it.bonusCap, it.killBonus, it.pickupShare) }
    )
    // Interpolate anchors; no abrupt income cliff when a player enters a new zone.
    private val stageBands=Array(50){i->
        val stage=i+1
        val next=bands.indexOfFirst{stage<=it.through}
        if(next<=0)bands.first() else {
            val a=bands[next-1];val b=bands[next];val t=(stage-a.through).toDouble()/(b.through-a.through)
            Band(stage,(a.base+(b.base-a.base)*t).roundToInt(),(a.bonusCap+(b.bonusCap-a.bonusCap)*t).roundToInt(),
                a.killBonus+(b.killBonus-a.killBonus)*t,(a.pickupShare+(b.pickupShare-a.pickupShare)*t).toFloat())
        }
    }
    fun band(stage:Int)=stageBands[stage.coerceIn(1,50)-1]
    // Cache the fifty stage multipliers. Both shop screens and host checkout use the same quote.
    private val purchaseScales = DoubleArray(50) { index ->
        val early = minOf(index, B.Shop.cardRampStart - 1)
        (1.0 + early * B.Shop.cardStageStep.toDouble()) * B.Shop.lateCardGrowth.toDouble().pow(index - early)
    }
    fun shopShare(stage:Int):Double {
        val progress=(stage-1).coerceIn(0,B.Shop.fullDiscountStage-1).toDouble()/(B.Shop.fullDiscountStage-1)
        return B.Shop.earlyPriceShare+(B.Shop.latePriceShare-B.Shop.earlyPriceShare)*progress
    }
    fun purchaseScale(stage:Int) = purchaseScales[stage.coerceIn(1,50)-1]*shopShare(stage)
    fun priceScale(stage:Int)=PRICE_GROWTH.pow(stage.coerceIn(1,50)-1)
    fun pickupBase(stage:Int)=PICKUP_GROWTH.pow(stage.coerceIn(1,50)-1).toFloat()
    fun clearReward(stage:Int,collected:Int,kills:Int,difficulty:Difficulty, arsenal:Boolean=false,boss:Boolean=false):Int{
        val b=band(stage);val scale=priceScale(stage)
        val multiplier=B.Economy.DifficultyRewards[difficulty.ordinal].clearMultiplier
        val tuning = B.Arsenal.Campaign
        val base = if (arsenal) b.base * tuning.clearBase.toDouble() else b.base.toDouble()
        val bossReward = if (arsenal && boss) tuning.bossClearBase else 0
        val impossible = arsenal && difficulty == Difficulty.IMPOSSIBLE
        val pressure = B.Arsenal.ImpossibleCampaign
        val clear = base * if (impossible) pressure.clearBase else 1f
        val perKill = b.killBonus * (if (arsenal) tuning.killBonus else 1f) *
            (if (impossible) pressure.killBonus else 1f)
        val performanceCap = b.bonusCap * scale * if (impossible) pressure.performanceCap else 1f
        val extra = collected.coerceAtLeast(0) * b.pickupShare + kills.coerceAtLeast(0) * perKill * scale
        return (((clear + bossReward) * scale + extra.coerceAtMost(performanceCap)) * multiplier).roundToInt().coerceAtLeast(1)
    }
    // Each seat receives full pickup value up to a generous wave allowance.
    // Extra pickups still pay, but the marginal rate gradually falls from stage 10.
    private val pickupAllowances=LongArray(50){i->(B.Economy.pickupAllowance*priceScale(i+1)).roundToInt().toLong()}
    private val excessRates=IntArray(50){i->100-((i+1-B.Economy.excessStart).coerceIn(0,B.Economy.excessRamp)*B.Economy.excessReductionPercent/B.Economy.excessRamp)}
    fun pickupAllowance(stage:Int)=pickupAllowances[stage.coerceIn(1,50)-1]
    fun pickupPayout(stage:Int,raw:Long):Long{
        val value=raw.coerceAtLeast(0L)
        val allowance=pickupAllowance(stage)
        val rate=excessRates[stage.coerceIn(1,50)-1]
        val extra=(value-allowance).coerceAtLeast(0L)
        return minOf(value,allowance)+(extra/100)*rate+(extra%100)*rate/100
    }
    /** Base skill prices are stage-gated; the common ownership surcharge
     * is applied by SkillGraph, regardless of which route was chosen. */
    fun skillPrice(base:Int,stage:Int)=(base*priceScale(stage)*B.Economy.skillPriceScale*shopShare(stage)).roundToInt()
}
