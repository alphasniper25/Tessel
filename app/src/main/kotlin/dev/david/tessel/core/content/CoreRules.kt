package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Every number of the final fight. Distances are arena units, times are in seconds. */
object CoreRules {
    /** The stage that ends in the Core. */
    const val STAGE = 50
    /** The final arena is driven by telegraphed hazards and reinforcement waves, not constant crowd spam. */
    const val STEADY_SPAWNS = B.Enemies.Core.steadySpawns
    const val HARD_STEADY_SPAWNS = B.Enemies.Core.hardSteadySpawns
    const val REINFORCEMENT_SPAWNS = B.Enemies.Core.reinforcementSpawns
    /** Avoid compounding the ordinary boss-repeat multiplier on all nine final-fight bosses. */
    const val FINAL_ROUND_SCALE = B.Enemies.Core.finalRoundScale

    /** Health, before the usual boss scaling. The second form has less. */
    val HP_FIRST = B.Enemies.Types.CORE.hp
    const val HP_SECOND = B.Enemies.Core.hpSecond

    /** A borrowed boss has this share of its usual health. */
    const val ESCORT_HP = B.Enemies.Core.escortHp

    // Grid strikes.
    const val CELL = 112f
    const val WARN_SECONDS = B.Enemies.Core.warnSeconds
    const val HIT_SECONDS = B.Enemies.Core.hitSeconds
    const val STUN_SECONDS = B.Enemies.Core.stunSeconds

    /** Gap between strikes at the start of the first form, and how much faster it gets. */
    const val STRIKE_GAP = B.Enemies.Core.strikeGap
    const val STRIKE_GAP_MIN = B.Enemies.Core.strikeGapMin

    /** Every second of the fight makes the first form this much faster; losing health adds up to [HURRY_BY_HEALTH]. */
    const val HURRY_PER_SECOND = B.Enemies.Core.hurryPerSecond
    const val HURRY_BY_HEALTH = B.Enemies.Core.hurryByHealth
    fun hurry(seconds:Float, healthShare:Float) = 1f + HURRY_PER_SECOND*seconds + HURRY_BY_HEALTH*(1f-healthShare)
    fun strikeGap(speed:Float, slower:Float=1f) = maxOf(STRIKE_GAP_MIN, STRIKE_GAP*slower/speed)

    /** The second form strikes this much less often, since eight bosses are already out. */
    const val SECOND_FORM_SLOWER = B.Enemies.Core.secondFormSlower

    // Perk theft.
    const val FIRST_THEFT_SECONDS = B.Enemies.Core.firstTheftSeconds
    const val THEFT_GAP = B.Enemies.Core.theftGap
    const val THEFT_GAP_MIN = B.Enemies.Core.theftGapMin
    const val THEFT_GAP_SHRINK = B.Enemies.Core.theftGapShrink

    // The second form.
    const val TRANSFORM_SECONDS = B.Enemies.Core.transformSeconds
    const val SENT_OUT = B.Enemies.Core.sentOut
    const val BUBBLE_RX = 560f
    const val BUBBLE_RY = 255f
    const val BUBBLE_RADIUS = 60f

    /** A boss below this share of its health flies back to be mended. */
    const val RECALL_BELOW = B.Enemies.Core.recallBelow

    /** Share of its health a boss in its bubble regains each second, and the share at which it goes out again. */
    const val MEND_PER_SECOND = B.Enemies.Core.mendPerSecond
    const val READY_AT = B.Enemies.Core.readyAt
    const val RECALL_SPEED = B.Enemies.Core.recallSpeed

    /** Health a strike takes, by difficulty. */
    fun strikeDamage(d: Difficulty) = when (d) {
        Difficulty.EASY -> B.Enemies.StrikeDamage.easy
        Difficulty.NORMAL, Difficulty.HARD -> B.Enemies.StrikeDamage.normalAndHard
        Difficulty.IMPOSSIBLE -> B.Enemies.StrikeDamage.impossible
    }
}
