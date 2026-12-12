package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.balance.GameBalance.Tanks.Ram
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal enum class RamWeapon(val heads: Int, val vertices: Int) {
    WEDGE(1, 5), TRIPLE(3, 5), SAW(0, 60), SPIKES(0, 24), PLATE(0, 8), DOUBLE(0, 12);

    val centered: Boolean get() = heads == 0
    val hasControl: Boolean get() = !centered || this == SAW
}

/** The same outline and hollow clearance apply to rendering and fixed-step contact. */
internal object RamGeometry {
    private val wedgeX = floatArrayOf(1f, .42f, 0f, 0f, .42f)
    private val wedgeY = floatArrayOf(0f, 1f, .64f, -.64f, -1f)
    private val outlines = Array(RamWeapon.entries.size) { i ->
        val weapon = RamWeapon.entries[i]
        FloatArray(weapon.vertices * 2) { entry ->
            val vertex = entry / 2
            val radius = when (weapon) {
                RamWeapon.SAW -> if (vertex % 3 == 1) 1f else .85f
                RamWeapon.SPIKES -> if (vertex % 2 == 0) 1f else .84f
                else -> 1f
            }
            val angle = 2 * PI * vertex / weapon.vertices
            (if (entry % 2 == 0) cos(angle) else sin(angle)).toFloat() * radius
        }
    }

    fun weapon(frame: TankEvolution): RamWeapon? = when (frame) {
        TankEvolution.RAMMER -> RamWeapon.WEDGE
        TankEvolution.SMASHER, TankEvolution.BLITZ -> RamWeapon.TRIPLE
        TankEvolution.FORTRESS -> RamWeapon.SAW
        TankEvolution.SPIKE -> RamWeapon.SPIKES
        TankEvolution.LANDMINE -> RamWeapon.PLATE
        TankEvolution.GUARDIAN -> RamWeapon.DOUBLE
        else -> null
    }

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

    fun outer(frame: TankEvolution, head: Float): Float = Balance.PLAYER_RADIUS + reach(frame, head)

    fun offset(frame: TankEvolution, headRadius: Float): Float = outer(frame, headRadius) - headRadius

    fun inner(weapon: RamWeapon): Float = if (weapon.centered) Ram.collarInnerRadius else 0f

    private fun depth(outer: Float, head: Float): Float = minOf(head * 1.55f, outer - Ram.floatingRamClearance)

    fun vertexX(weapon: RamWeapon, index: Int, outer: Float, head: Float): Float =
        if (weapon.centered) outlines[weapon.ordinal][index * 2] * outer
        else outer - depth(outer, head) * (1f - wedgeX[index])

    fun vertexY(weapon: RamWeapon, index: Int, outer: Float, head: Float): Float =
        if (weapon.centered) outlines[weapon.ordinal][index * 2 + 1] * outer else wedgeY[index] * head

    fun axisX(x: Float, y: Float, head: Int): Float = when (head) {
        0 -> x
        1 -> -.5f*x - .8660254f*y
        else -> -.5f*x + .8660254f*y
    }

    fun axisY(x: Float, y: Float, head: Int): Float = when (head) {
        0 -> y
        1 -> -.5f*y + .8660254f*x
        else -> -.5f*y - .8660254f*x
    }

    fun hits(weapon: RamWeapon, outer: Float, head: Float, aimX: Float, aimY: Float,
        x: Float, y: Float, radius: Float): Boolean {
        val distance = x*x + y*y
        val far = outer + radius
        if (distance > far*far) return false
        if (weapon.centered) {
            val clearance = (inner(weapon) - radius).coerceAtLeast(0f)
            return distance >= clearance*clearance &&
                overlaps(weapon, outer, head, x*aimX+y*aimY, y*aimX-x*aimY, radius)
        }
        for (index in 0 until weapon.heads) {
            val ax = axisX(aimX, aimY, index)
            val ay = axisY(aimX, aimY, index)
            val px = x*ax + y*ay
            val py = y*ax - x*ay
            if (px >= outer - depth(outer, head) - radius && abs(py) <= head+radius &&
                overlaps(weapon, outer, head, px, py, radius)) return true
        }
        return false
    }

    private fun overlaps(weapon: RamWeapon, outer: Float, head: Float, x: Float, y: Float, radius: Float): Boolean {
        var inside = false
        var ax = vertexX(weapon, weapon.vertices - 1, outer, head)
        var ay = vertexY(weapon, weapon.vertices - 1, outer, head)
        for (i in 0 until weapon.vertices) {
            val bx = vertexX(weapon, i, outer, head)
            val by = vertexY(weapon, i, outer, head)
            val dx = bx - ax
            val dy = by - ay
            val t = (((x - ax)*dx + (y - ay)*dy) / (dx*dx + dy*dy)).coerceIn(0f, 1f)
            val nx = x - ax - t*dx
            val ny = y - ay - t*dy
            if (nx*nx + ny*ny <= radius*radius) return true
            if ((ay > y) != (by > y) && x < ax + dx * (y - ay) / dy) inside = !inside
            ax = bx
            ay = by
        }
        return inside
    }
}
