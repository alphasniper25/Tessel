package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.RamWeapon
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.content.droneSpec
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.DroneWing
import dev.david.tessel.design.mix
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/** Fit a demonstration of the native weapon layout in the class previews. */
internal class TankCombatPreview(
    val frame: TankEvolution,
    val projectileRadius: Float = if (frame.melee) RamGeometry.baseRadius(frame) else TankWeaponGeometry.baseRadius(frame),
    private val droneRadius: Float = DroneWing.RADIUS,
    volleysPerSecond: Float = 1000f / ArsenalPreviewCycle.PERIOD_MILLIS,
) {
    val projectileMounts = TankWeaponGeometry.projectileMounts(frame, projectileRadius = projectileRadius)
    private val ports = TankWeaponGeometry.mounts(frame)
    private val spec = frame.droneSpec
    internal val droneCount = spec?.cap ?: 0
    private val fleet = frame == TankEvolution.MOTHERSHIP
    private val orbit = spec?.let { (it.orbit / Balance.PLAYER_RADIUS).coerceIn(2.05f, 3.2f) } ?: 0f
    // Keep fast volleys legible at menu frame rates while retaining their relative pacing.
    private val volleyMillis = (1000f / volleysPerSecond.coerceAtLeast(.1f)).roundToLong().coerceIn(650L, 2000L)
    private val finishes = FinishArt()
    private val drones = DroneArt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun bounds(gear: ArsenalGearAppearance, hasCharm: Boolean) = gear.previewBounds(
        frame, hasCharm, projectileRadius, combatOrbit = orbit,
        showWeapon = projectileMounts.isNotEmpty(), lunge = RamGeometry.weapon(frame) == RamWeapon.WEDGE,
    )

    fun hullOffset(elapsed: Long?): Float {
        if (RamGeometry.weapon(frame) != RamWeapon.WEDGE || elapsed == null) return 0f
        val phase = ArsenalPreviewCycle.phase(elapsed)
        val progress = ArsenalPreviewCycle.progress(phase, 0f, .83f) ?: return 0f
        return sin(progress * PI).toFloat() * .54f
    }

    fun weaponTurn(elapsed: Long?): Float {
        if (!frame.melee || RamGeometry.weapon(frame) == RamWeapon.WEDGE || elapsed == null) return 0f
        val degrees=(elapsed*.001*RamGeometry.profile(frame)!!.rotationDegrees)%360
        return (PI*degrees/180).toFloat()
    }

    fun draw(
        canvas: Canvas, gear: ArsenalGearAppearance, x: Float, y: Float, radius: Float,
        aimX: Float, aimY: Float, body: Int, facet: Int, elapsed: Long?,
    ) {
        val phase = elapsed?.let(ArsenalPreviewCycle::phase)
        when {
            spec != null -> drawWing(canvas, gear, x, y, radius, aimX, aimY, body, facet, elapsed)
            frame.melee -> {
                val hit = if (phase == null) .32f else ArsenalPreviewCycle.progress(phase, .36f, .74f)
                if (hit != null) {
                    val scale = radius / Balance.PLAYER_RADIUS
                    val front = (Balance.PLAYER_RADIUS + RamGeometry.reach(frame, projectileRadius)) * scale
                    impact(canvas, gear, x + aimX * front, y + aimY * front, projectileRadius * scale, hit, facet)
                }
            }
            else -> drawVolley(canvas, gear, x, y, radius, aimX, aimY, facet,
                elapsed?.let { (it % volleyMillis).toFloat() / volleyMillis })
        }
    }

    private fun drawVolley(
        canvas: Canvas, gear: ArsenalGearAppearance, x: Float, y: Float, radius: Float,
        aimX: Float, aimY: Float, ink: Int, phase: Float?,
    ) {
        val ammo = gear.ammo ?: ink
        val flash = if (phase == null) .22f else ArsenalPreviewCycle.progress(phase, 0f, ArsenalPreviewCycle.MUZZLE_END)
        val flight = if (phase == null) .52f else ArsenalPreviewCycle.progress(
            phase, ArsenalPreviewCycle.SHOT_START, ArsenalPreviewCycle.IMPACT_START,
        )
        val hit = if (phase == null) .28f.takeIf { gear.impact >= 0 } else ArsenalPreviewCycle.progress(
            phase, ArsenalPreviewCycle.IMPACT_START, ArsenalPreviewCycle.IMPACT_END,
        )
        val shotRadius = TankWeaponGeometry.shotArtRadius(frame, projectileRadius) * radius / Balance.PLAYER_RADIUS
        for (mount in projectileMounts) {
            val mx = x + radius * mount.muzzleX(aimX, aimY)
            val my = y + radius * mount.muzzleY(aimX, aimY)
            val dx = mount.directionX(aimX, aimY)
            val dy = mount.directionY(aimX, aimY)
            if (flash != null && gear.muzzle >= 0) {
                val size = 10.7f * radius / Balance.PLAYER_RADIUS * FinishArt.muzzleScale(mount.tipWidth) * FinishArt.FLASH_SCALE
                canvas.save()
                canvas.rotate(Math.toDegrees(atan2(dy, dx).toDouble()).toFloat(), mx, my)
                finishes.draw(canvas, gear.muzzle, mx, my, size, flash, (240 * (1f - flash)).toInt(),
                    tint = gear.swatch(ArsenalSlot.MUZZLE_EFFECT)?.color ?: 0)
                canvas.restore()
            }
            if (flight != null) {
                val travel = radius * ArsenalPreviewCycle.IMPACT_REACH * flight
                shot(canvas, mx + dx * travel, my + dy * travel, dx, dy, shotRadius, ammo)
            }
            if (hit != null) {
                val travel = radius * ArsenalPreviewCycle.IMPACT_REACH
                impact(canvas, gear, mx + dx * travel, my + dy * travel, radius * .82f, hit, ammo)
            }
        }
    }

    private fun shot(canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float, radius: Float, ammo: Int) {
        paint.color = ammo
        if (frame.laser) {
            val length = radius * 3.5f
            paint.alpha = 100
            paint.strokeWidth = 2.3f * radius
            canvas.drawLine(x - dx * length, y - dy * length, x + dx * length, y + dy * length, paint)
            paint.alpha = 225
            paint.strokeWidth = 1.35f * radius
            canvas.drawLine(x - dx * length, y - dy * length, x + dx * length, y + dy * length, paint)
            paint.color = mix(ammo, -1, .32f)
            paint.strokeWidth = .5f * radius
            canvas.drawLine(x - dx * length, y - dy * length, x + dx * length, y + dy * length, paint)
        } else {
            if (!frame.heavyCannon) {
                paint.alpha = 135
                paint.strokeWidth = radius
                canvas.drawLine(x - dx * radius * 2f, y - dy * radius * 2f, x, y, paint)
            }
            paint.alpha = 245
            canvas.drawCircle(x, y, radius, paint)
            if (frame.heavyCannon) {
                paint.color = mix(ammo, -1, .23f)
                canvas.drawCircle(x, y, radius * .68f, paint)
            }
        }
    }

    private fun drawWing(
        canvas: Canvas, gear: ArsenalGearAppearance, x: Float, y: Float, radius: Float,
        aimX: Float, aimY: Float, body: Int, facet: Int, elapsed: Long?,
    ) {
        val ammo = gear.swatch(ArsenalSlot.AMMO)
        val color = ammo?.color ?: body
        val accent = ammo?.facet ?: facet
        val seconds = (elapsed ?: 2600L) / 1000f
        val scale = radius * droneRadius / Balance.PLAYER_RADIUS
        if (gear.impact >= 0) {
            val phase = elapsed?.let(ArsenalPreviewCycle::phase)
            val hit = if (phase == null) .28f else ArsenalPreviewCycle.progress(phase, .58f, .90f)
            if (hit != null) {
                val reach = orbit * radius
                impact(canvas, gear, x + aimX * reach, y + aimY * reach, .54f * radius, hit, color)
            }
        }
        for (index in 0 until droneCount) {
            val sector = if (fleet) index / 4 else index
            val port = ports[if (fleet) sector else index % ports.size]
            // Same sector assignment as DroneWing. Short presentation distances keep the fleet in frame.
            val launch = ((seconds - sector * (if (fleet) .036f else .088f)) / .66f).coerceIn(0f, 1f)
            if (launch == 0f) continue
            val spacing = if (fleet) sector / 24f + (index % 4) * .009f else index.toFloat() / droneCount
            val angle = (2 * PI * spacing + seconds * .85f).toFloat()
            val distance = orbit + if (fleet) (index % 4 - 1.5f) * .14f else 0f
            val mx = port.muzzleX(aimX, aimY)
            val my = port.muzzleY(aimX, aimY)
            val tx = cos(angle) * distance
            val ty = sin(angle) * distance
            val heading = if (launch < 1f) atan2(ty - my, tx - mx) else angle + (PI / 2).toFloat()
            drones.draw(canvas, x + radius * (mx + (tx - mx) * launch),
                y + radius * (my + (ty - my) * launch), scale, heading, color, accent, 1f, 1f - launch, false)
        }
    }

    private fun impact(canvas: Canvas, gear: ArsenalGearAppearance, x: Float, y: Float, scale: Float, phase: Float, tint: Int) {
        val alpha = (245f * (1f - .76f * phase)).toInt()
        if (gear.impact >= 0) {
            finishes.impact(canvas, gear.impact, x, y, scale * (.54f + .46f * phase), phase, alpha,
                tint = gear.swatch(ArsenalSlot.IMPACT_EFFECT)?.color ?: 0)
        } else {
            paint.color = tint
            paint.alpha = alpha
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = scale * .11f
            canvas.drawCircle(x, y, scale * (.21f + .50f * phase), paint)
            paint.style = Paint.Style.FILL
        }
    }
}
