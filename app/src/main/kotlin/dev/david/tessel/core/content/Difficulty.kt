package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/**
 * Chosen before a run. Each setting scales how many enemies come, how fast
 * they move, how much they take, how hard bosses are, how fast and how often
 * enemies shoot, how much health you start with and what coins are worth.
 *
 * Easy is meant for someone who has never played: the first boss should fall
 * on the first try. Normal is a fair fight. Hard and Impossible are for later.
 */
enum class Difficulty(
    val label: String,
    val blurb: String,
    val spawn: Float,
    val speed: Float,
    val toughness: Float,
    val bossToughness: Float,
    val shotSpeed: Float,
    val attackRate: Float,
    /** Health pips on top of the usual ten. */
    val bonusHp: Int,
    val coinValue: Float,
    /** What the run's score is multiplied by. */
    val score: Float,
) {
    EASY(
        "Easy", "Slower, softer enemies and more starting health.",
        spawn = B.Global.Difficulties.EASY.spawn, speed = B.Global.Difficulties.EASY.speed, toughness = B.Global.Difficulties.EASY.toughness, bossToughness = B.Global.Difficulties.EASY.bossToughness,
        shotSpeed = B.Global.Difficulties.EASY.shotSpeed, attackRate = B.Global.Difficulties.EASY.attackRate, bonusHp = B.Global.Difficulties.EASY.bonusHp, coinValue = B.Global.Difficulties.EASY.coinValue, score = B.Global.Difficulties.EASY.score,
    ),
    NORMAL(
        "Normal", "A fair fight.",
        spawn = B.Global.Difficulties.NORMAL.spawn, speed = B.Global.Difficulties.NORMAL.speed, toughness = B.Global.Difficulties.NORMAL.toughness, bossToughness = B.Global.Difficulties.NORMAL.bossToughness,
        shotSpeed = B.Global.Difficulties.NORMAL.shotSpeed, attackRate = B.Global.Difficulties.NORMAL.attackRate, bonusHp = B.Global.Difficulties.NORMAL.bonusHp, coinValue = B.Global.Difficulties.NORMAL.coinValue, score = B.Global.Difficulties.NORMAL.score,
    ),
    HARD(
        "Hard", "More enemies, faster and tougher. Less health.",
        spawn = B.Global.Difficulties.HARD.spawn, speed = B.Global.Difficulties.HARD.speed, toughness = B.Global.Difficulties.HARD.toughness, bossToughness = B.Global.Difficulties.HARD.bossToughness,
        shotSpeed = B.Global.Difficulties.HARD.shotSpeed, attackRate = B.Global.Difficulties.HARD.attackRate, bonusHp = B.Global.Difficulties.HARD.bonusHp, coinValue = B.Global.Difficulties.HARD.coinValue, score = B.Global.Difficulties.HARD.score,
    ),
    IMPOSSIBLE(
        "Impossible", "For maxed tanks. Bosses grow tougher and late hits take a share of your maximum hull.",
        spawn = B.Global.Difficulties.IMPOSSIBLE.spawn, speed = B.Global.Difficulties.IMPOSSIBLE.speed, toughness = B.Global.Difficulties.IMPOSSIBLE.toughness, bossToughness = B.Global.Difficulties.IMPOSSIBLE.bossToughness,
        shotSpeed = B.Global.Difficulties.IMPOSSIBLE.shotSpeed, attackRate = B.Global.Difficulties.IMPOSSIBLE.attackRate, bonusHp = B.Global.Difficulties.IMPOSSIBLE.bonusHp, coinValue = B.Global.Difficulties.IMPOSSIBLE.coinValue, score = B.Global.Difficulties.IMPOSSIBLE.score,
    ),
}
