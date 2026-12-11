package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.Difficulty

/** Optional personal agreement whose modifiers and reward belong to one seat for one stage. */
enum class StageContract(val id: Int, val title: String, val objective: String) {
    GLASS(1, "Glass Cannon", "Clear with at least half hull remaining"),
    PURSUIT(2, "Pursuit Drill", "Clear with the listed minimum enemy defeats"),
    HEAVY(3, "Heavy Hull", "Clear with at least three quarters hull remaining");

    val damageFactor get() = when (this) {
        GLASS -> GameBalance.Contracts.glassDamage
        HEAVY -> GameBalance.Contracts.heavyDamage
        PURSUIT -> GameBalance.Contracts.pursuitDamage
    }

    val speedFactor get() = if (this == PURSUIT) GameBalance.Contracts.pursuitSpeed else 1f
    val damageShift get() = when (this) {
        GLASS -> GameBalance.Contracts.glassExtraHit
        HEAVY -> -GameBalance.Contracts.heavyHitReduction
        PURSUIT -> 0
    }

    fun gold(difficulty: Difficulty): Int =
        GameBalance.Contracts.baseGold + difficulty.ordinal * GameBalance.Contracts.goldPerDifficulty

    fun requiredKills(difficulty: Difficulty): Int =
        GameBalance.Contracts.pursuitKills + difficulty.ordinal * GameBalance.Contracts.killsPerDifficulty

    fun cleared(hp: Int, maximumHp: Int, kills: Int, difficulty: Difficulty): Boolean = hp > 0 && when (this) {
        GLASS -> hp * 2 >= maximumHp
        HEAVY -> hp * 4 >= maximumHp * 3
        PURSUIT -> kills >= requiredKills(difficulty)
    }

    companion object {
        fun fromId(id: Int) = entries.firstOrNull { it.id == id }

        fun offered(stage: Int): Boolean = stage >= GameBalance.Contracts.firstStage &&
            (stage - GameBalance.Contracts.firstStage) % GameBalance.Contracts.interval == 0
    }
}
