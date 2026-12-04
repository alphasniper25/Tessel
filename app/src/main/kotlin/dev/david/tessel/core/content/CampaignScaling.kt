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
    private fun impossiblePressure(stage:Int,difficulty:Difficulty): Float {
        if (difficulty != Difficulty.IMPOSSIBLE) return 0f
        val c = B.Global.Campaign
        return ((stage - c.impossibleRampStart).toFloat() /
            (c.impossibleRampEnd - c.impossibleRampStart)).coerceIn(0f,1f)
    }
    fun enemyPressure(stage:Int,difficulty:Difficulty) =
        1f + impossiblePressure(stage,difficulty) * B.Global.Campaign.impossibleLateEnemyBonus

    fun incomingHit(stage:Int,difficulty:Difficulty,hull:Int,damage:Int):Int {
        if (difficulty != Difficulty.IMPOSSIBLE) return damage
        val rules = B.Global.Campaign
        val lateStages = (stage - rules.lateHullStart).coerceIn(0,CoreRules.STAGE-rules.lateHullStart)
        val bonus = rules.impossibleLateHitBonus * lateStages / (CoreRules.STAGE-rules.lateHullStart)
        val scaled = (damage * rules.impossibleIncomingDamageScale).toInt().coerceAtLeast(1) + bonus
        val limit = (hull * rules.impossibleMaxHitHullShare).toInt()
        return minOf(scaled,limit,rules.impossibleHitCap).coerceAtLeast(1)
    }

    fun largeTeamHull(stage:Int,difficulty:Difficulty,seats:Int,boss:Boolean):Float {
        val c = B.Global.Campaign
        val extra = (seats - c.impossibleLargeTeamFrom).coerceAtLeast(0)
        if (extra == 0 || difficulty != Difficulty.IMPOSSIBLE) return 1f
        val perSeat = if (boss) c.impossibleLargeTeamBossPerSeat else c.impossibleLargeTeamEnemyPerSeat
        return 1f + extra * perSeat * impossiblePressure(stage,difficulty)
    }

    fun reviveSeconds(stage:Int,difficulty:Difficulty) = B.Global.Base.reviveSeconds +
        difficulty.ordinal * .5f + impossiblePressure(stage,difficulty) * (B.Global.Campaign.impossibleReviveExtraSeconds - .5f)

    fun repair(stage:Int,difficulty:Difficulty=Difficulty.NORMAL) = when {
        stage < 1 -> 0
        difficulty == Difficulty.EASY -> B.Global.Campaign.easyClearRepair
        difficulty == Difficulty.NORMAL -> B.Global.Campaign.normalClearRepair
        difficulty == Difficulty.HARD -> B.Global.Campaign.hardClearRepair
        else -> B.Global.Campaign.betweenStageRepair
    }
    fun hullGrowth(stage:Int)=if(stage in B.Global.Campaign.hullStart..B.Global.Campaign.hullEnd && stage%Bestiary.BOSS_EVERY==0) B.Global.Campaign.bossHullGain else 0
    fun damage(stage:Int,difficulty:Difficulty,boss:Boolean):Int {
        val late=if(difficulty==Difficulty.EASY){if(stage>=B.Global.Campaign.easyDamageStage)1 else 0}else if(stage>=B.Global.Campaign.damageStageTwo)2 else if(stage>=B.Global.Campaign.damageStageOne)1 else 0
        return late+if(boss&&stage>=B.Global.Campaign.bossDamageStage&&difficulty!=Difficulty.EASY)1 else 0
    }
}
