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

    companion object {
        fun of(d:Difficulty)=entries[d.ordinal]
    }
}
