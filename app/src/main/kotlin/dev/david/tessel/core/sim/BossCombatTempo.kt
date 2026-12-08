package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance.Enemies.Encounters as Rules
import dev.david.tessel.core.content.Difficulty

/** Boss-specific attack pacing. Keep a readable warning and punish window at every difficulty.
 * This is intentionally separate from regular-wave enemy health, damage and spawn pressure. */
internal enum class BossCombatTempo(val warning:Int,val recovery:Int,val motion:Float,val lead:Float) {
    EASY(Rules.warningTicks+8,58,.85f,.75f),
    NORMAL(Rules.warningTicks,46,1f,1f),
    HARD(Rules.warningTicks-10,36,1.14f,1.18f),
    IMPOSSIBLE(Rules.warningTicks-16,28,1.28f,1.35f);

    /** Close pressure increases across both difficulty and health phases. */
    fun preferredRange(phase:Int,rage:Boolean=false):Float =
        (365f-48f*ordinal-37f*(phase-1)-(if(rage)35f else 0f)).coerceAtLeast(125f)

    fun pressureRecovery(phase:Int):Int = (recovery-4*(phase-1)).coerceAtLeast(20)
    fun lancerSpeed(phase:Int):Float =
        ((520f+80f*phase)*motion*(when(this){HARD->1.12f;IMPOSSIBLE->1.32f;else->1f})).coerceAtMost(1150f)
    fun lancerWarning():Int = when(this){HARD->30;IMPOSSIBLE->24;else->warning}
    fun lancerShowsLine():Boolean = this==EASY
    fun broodWave(phase:Int):Int = 6+3*(phase-1)+2*ordinal
    fun broodLimit(phase:Int):Int = 18+6*(phase-1)+6*ordinal
    fun broodSummonTicks(phase:Int):Int = 300-40*ordinal-45*(phase-1)
    fun broodVolleyTicks(phase:Int):Int = 130-16*ordinal-16*(phase-1)
    fun broodDroneVolleyTicks(phase:Int):Int = 132-18*ordinal-12*(phase-1)
    fun broodDroneShots(phase:Int):Int = 1+((ordinal+phase-1)/2).coerceAtMost(3)

    companion object {
        fun of(d:Difficulty)=entries[d.ordinal]
    }
}
