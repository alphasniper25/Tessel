package dev.david.tessel.core.sim

import kotlin.math.abs
import kotlin.math.sqrt

/** Two broad arcs leave safe lanes to the left and right of the boss. */
object PendulumWave {
    fun radius(cue:Float)=if(cue<.79f)76f else 76f+((cue-.80f)/.20f).coerceIn(0f,1f)*250f
    fun displacement(cue:Float,dx:Float,dy:Float):Float{
        if(cue<.79f || abs(dy)<abs(dx)*.58f)return 0f
        val distance=sqrt(dx*dx+dy*dy)
        return if(distance>1f && abs(distance-radius(cue))<=24f)7f/distance else 0f
    }
}
