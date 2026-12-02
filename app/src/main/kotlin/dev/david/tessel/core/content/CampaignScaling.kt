package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Tunable campaign-only pacing; duel and tutorial retain their own damage rules. */
object CampaignScaling {
    const val TWIN_STAGE= B.Global.Campaign.twinStage
    const val TWIN_HP_SHARE= B.Global.Campaign.twinHpShare
    const val TWIN_FIRE_SHARE= B.Global.Campaign.twinFireShare
    /** Modest late-game relief offsets reduced purchasing power; no dynamic skill adjustment. */
    fun enemyHullFactor(stage:Int)=1f-B.Global.Campaign.enemyRelief*((stage-B.Global.Campaign.reliefStart).coerceIn(0,B.Global.Campaign.reliefSpan)/B.Global.Campaign.reliefSpan.toFloat())
    fun bossHullFactor(stage:Int)=1f-B.Global.Campaign.bossRelief*((stage-B.Global.Campaign.reliefStart).coerceIn(0,B.Global.Campaign.reliefSpan)/B.Global.Campaign.reliefSpan.toFloat())
    fun lateBossHealth(stage: Int, difficulty: Difficulty): Float {
        val c = B.Global.Campaign
        val progress = ((stage - c.bossRampStart).toFloat() / (c.bossRampEnd - c.bossRampStart)).coerceIn(0f,1f)
        val bonus = when (difficulty) {
            Difficulty.EASY -> c.lateBossEasy
            Difficulty.NORMAL -> c.lateBossNormal
            Difficulty.HARD -> c.lateBossHard
            Difficulty.IMPOSSIBLE -> c.lateBossImpossible
        }
        return 1f + progress * bonus
    }
    fun repair(stage:Int)=if(stage>=1) B.Global.Campaign.betweenStageRepair else 0
    fun hullGrowth(stage:Int)=if(stage in B.Global.Campaign.hullStart..B.Global.Campaign.hullEnd && stage%Bestiary.BOSS_EVERY==0) B.Global.Campaign.bossHullGain else 0
    fun damage(stage:Int,difficulty:Difficulty,boss:Boolean):Int {
        val late=if(difficulty==Difficulty.EASY){if(stage>=B.Global.Campaign.easyDamageStage)1 else 0}else if(stage>=B.Global.Campaign.damageStageTwo)2 else if(stage>=B.Global.Campaign.damageStageOne)1 else 0
        return late+if(boss&&stage>=B.Global.Campaign.bossDamageStage&&difficulty!=Difficulty.EASY)1 else 0
    }
}
