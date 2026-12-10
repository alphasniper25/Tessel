package dev.david.tessel.platform.game

import dev.david.tessel.core.balance.GameBalance.Playtest.TankMotion as Tuning
import dev.david.tessel.core.sim.TICK_HZ
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Presentation state. Neither it nor its clock feeds back into the fixed-step simulation. */
internal class TankMotion {
    var hullHeading = 0f
        private set
    var weaponHeading = 0f
        private set
    var weaponX = 1f
        private set
    var weaponY = 0f
        private set
    var moving = false
        private set

    private var lastTime = Long.MIN_VALUE
    private var lastX = 0f
    private var lastY = 0f
    private var travelHeading = 0f
    private var previousAim = 0f
    private var stoppedMillis = 0f
    private var alignAtRest = false
    private var lastShotTick = -1
    private var pendingShot = false
    private var shotHeading = 0f

    fun clear() {
        lastTime = Long.MIN_VALUE
        lastShotTick = -1
        pendingShot = false
    }

    /** The launch direction comes from the same authoritative event as the projectile. */
    fun launch(tick: Int, x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite() || x * x + y * y < AIM_EPSILON_SQUARED) return
        shotHeading = heading(x, y)
        lastShotTick = tick
        pendingShot = true
    }

    fun update(timeNanos: Long, tick: Int, x: Float, y: Float, aimX: Float, aimY: Float, aiming: Boolean) {
        val dx = x - lastX
        val dy = y - lastY
        val travelledSquared = dx * dx + dy * dy
        val reset = lastTime == Long.MIN_VALUE || timeNanos < lastTime ||
            travelledSquared > Tuning.teleportDistance * Tuning.teleportDistance
        val aim = if (aimX * aimX + aimY * aimY >= AIM_EPSILON_SQUARED) heading(aimX, aimY) else previousAim
        val shotAge = if (lastShotTick < 0) Int.MAX_VALUE else tick - lastShotTick
        val pin = pendingShot && shotAge in 0..Tuning.launchAnchorTicks
        val aimingNow = aiming || abs(shortestTurn(previousAim, aim)) > AIM_CHANGE_DEGREES ||
            shotAge in 0..Tuning.aimAfterLaunchTicks
        pendingShot = false

        if (reset) {
            hullHeading = aim
            weaponHeading = if (pin) shotHeading else aim
            travelHeading = aim
            stoppedMillis = 0f
            moving = false
            alignAtRest = false
        } else {
            val elapsed = (timeNanos - lastTime) / 1_000_000f
            val dt = elapsed.coerceAtMost(Tuning.maxFrameMillis)
            if (elapsed > 0f) {
                val minimumSpeed = if (moving) Tuning.stopSpeed else Tuning.startSpeed
                val minimumDistance = minimumSpeed * elapsed / 1_000f
                if (travelledSquared >= minimumDistance * minimumDistance) {
                    travelHeading = heading(dx, dy)
                    moving = true
                    stoppedMillis = 0f
                } else if (moving) {
                    stoppedMillis += dt
                    if (stoppedMillis >= Tuning.stopDelayMillis) moving = false
                }
            }
            if (moving) {
                alignAtRest = false
                hullHeading = turn(hullHeading, travelHeading, dt, Tuning.hullHalfLifeMillis)
            } else if (aimingNow || alignAtRest) {
                hullHeading = turn(hullHeading, aim, dt, Tuning.hullHalfLifeMillis)
                alignAtRest = abs(shortestTurn(hullHeading, aim)) > SETTLED_DEGREES
            }
            // Between launches the weapon responds quickly and smoothly. The launch frame uses
            // the authoritative direction so the flash gets the same muzzle axis as the shot.
            weaponHeading = if (pin) shotHeading else turn(weaponHeading, aim, dt, Tuning.weaponHalfLifeMillis)
        }

        val angle = Math.toRadians(weaponHeading.toDouble())
        weaponX = cos(angle).toFloat()
        weaponY = sin(angle).toFloat()
        lastTime = timeNanos
        lastX = x
        lastY = y
        previousAim = aim
    }

    companion object {
        private const val AIM_EPSILON_SQUARED = .00001f
        private const val AIM_CHANGE_DEGREES = .20f
        private const val SETTLED_DEGREES = .10f
        private const val LN_TWO = .6931472f

        fun timeAtTick(tick: Int, blend: Float): Long =
            tick.toLong() * 1_000_000_000L / TICK_HZ + (blend * (1_000_000_000L / TICK_HZ)).toLong()

        internal fun shortestTurn(from: Float, to: Float): Float = (to - from + 540f) % 360f - 180f

        private fun heading(x: Float, y: Float): Float = Math.toDegrees(atan2(y, x).toDouble()).toFloat()

        private fun turn(from: Float, to: Float, elapsedMillis: Float, halfLife: Float): Float {
            val difference = shortestTurn(from, to)
            if (abs(difference) <= SETTLED_DEGREES) return to
            val advanced = from + difference * (1f - exp(-LN_TWO * elapsedMillis / halfLife))
            return (advanced + 540f) % 360f - 180f
        }
    }
}
