package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.balance.GameBalance.Tanks.Ram

/** Circular striking face shared by the fixed-step contact test and native drawing. */
internal object RamGeometry {
    fun profile(frame: TankEvolution): GameBalance.RamFrameTuning? = when (frame) {
        TankEvolution.RAMMER -> Ram.Frames.RAMMER
        TankEvolution.SMASHER -> Ram.Frames.SMASHER
        TankEvolution.FORTRESS -> Ram.Frames.FORTRESS
        TankEvolution.SPIKE -> Ram.Frames.SPIKE
        TankEvolution.BLITZ -> Ram.Frames.BLITZ
        TankEvolution.LANDMINE -> Ram.Frames.LANDMINE
        TankEvolution.GUARDIAN -> Ram.Frames.GUARDIAN
        else -> null
    }

    fun baseRadius(frame: TankEvolution): Float = profile(frame)?.headRadius ?: 0f

    fun sizeScale(rankCaliber: Float, gearCaliberPercent: Float): Float =
        (1f + rankCaliber * Ram.rankCaliberShare + gearCaliberPercent * .01f * Ram.gearCaliberShare)
            .coerceIn(1f, Ram.maximumSizeScale)

    fun reach(frame: TankEvolution, headRadius: Float): Float {
        val profile = profile(frame) ?: return 0f
        return profile.reach * (headRadius / profile.headRadius).coerceIn(1f, Ram.maximumSizeScale)
    }

    fun offset(frame: TankEvolution, headRadius: Float): Float =
        Balance.PLAYER_RADIUS + reach(frame, headRadius) - headRadius
}
