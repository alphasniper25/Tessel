package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.BarrelMount
import dev.david.tessel.core.content.EvolutionPreviewBounds
import dev.david.tessel.core.content.EvolutionPreviewGeometry
import dev.david.tessel.core.content.HullVisual
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.WeaponEffects
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.equipment.ArsenalCondition
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalMount
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalShape
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.equipment.ArsenalStat
import dev.david.tessel.core.equipment.ArsenalVisualVariant
import dev.david.tessel.core.equipment.ArsenalVisualVariant.*
import dev.david.tessel.core.equipment.ArsenalVisuals
import dev.david.tessel.design.mix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Visual slots are rebuilt only when the frozen loadout changes. Rank and rarity do not repaint a hull. */
class ArsenalGearAppearance private constructor(private val slots: Array<ArsenalItem?>, loadout: ArsenalLoadout) {
    private val colors = Array(slots.size) { i -> slots[i]?.let { ArsenalPalette.forItem(it) } }
    private val visuals = Array(slots.size) { i -> slots[i]?.let(ArsenalVisuals::forItem) }
    internal fun visual(slot: ArsenalSlot): ArsenalVisualVariant? = visuals[slot.ordinal]
    internal fun swatch(slot: ArsenalSlot): ArsenalPalette? = colors[slot.ordinal]
    internal val body = slots[ArsenalSlot.BODY.ordinal]?.let { ArsenalBodyVisual.of(it) }
    internal val muzzle = visual(ArsenalSlot.MUZZLE_EFFECT)?.finishIndex ?: -1
    internal val impact = visual(ArsenalSlot.IMPACT_EFFECT)?.finishIndex ?: -1
    internal val track = visual(ArsenalSlot.TRACK_EFFECT)?.finishIndex ?: -1
    internal val exhaust = swatch(ArsenalSlot.EXHAUST_EFFECT)?.color
    internal val ammo = swatch(ArsenalSlot.AMMO)?.color
    internal val shinyItems = loadout.items.filter { it.shiny != null && !it.broken }.sortedByDescending { it.rarity.id }
    private val ramRadii = FloatArray(TankEvolution.entries.size) { i ->
        val frame = TankEvolution.entries[i]
        if (!frame.melee) 0f else RamGeometry.baseRadius(frame) *
            RamGeometry.sizeScale(0f, loadout.balancedBonus(ArsenalStat.CALIBER, frame))
    }

    internal fun ramRadius(frame: TankEvolution): Float = ramRadii[frame.ordinal]

    internal fun hasPreviewMotion(frame: TankEvolution): Boolean =
        track >= 0 || exhaust != null || WeaponEffects.of(frame).let { weapon ->
            weapon.bulletMotifs && (impact >= 0 || muzzle >= 0) || weapon.mountedBarrel && ammo != null
        }

    internal fun previewBounds(
        frame: TankEvolution, hasCharm: Boolean = false,
        projectileRadius: Float = if (frame.melee) ramRadius(frame) else TankWeaponGeometry.baseRadius(frame),
        combatOrbit: Float = 0f, showWeapon: Boolean = false, lunge: Boolean = false,
    ): EvolutionPreviewBounds {
        val weapon = WeaponEffects.of(frame)
        val hasImpact = weapon.bulletMotifs && impact >= 0
        val reach = when {
            hasImpact || showWeapon -> ArsenalPreviewCycle.IMPACT_REACH
            weapon.mountedBarrel && ammo != null -> ArsenalPreviewCycle.PROJECTILE_REACH
            weapon.bulletMotifs && muzzle >= 0 -> .75f
            else -> 0f
        }
        val hullExtent = when {
            combatOrbit > 0f -> combatOrbit + .6f
            lunge -> 2.45f
            track >= 0 || exhaust != null -> 2.21f
            hasCharm -> 1.72f
            else -> ArsenalGearMounts.MAX_HULL_EXTENT
        }
        val aim = ArsenalGearMounts.PREVIEW_AIM
        return EvolutionPreviewGeometry.bounds(frame,
            projectileRadius = projectileRadius,
            aimX = aim, aimY = -aim, minimumHullExtent = hullExtent,
            weaponEffectReach = reach, weaponEffectMargin = if (hasImpact || showWeapon) .96f else .26f,
            ramPreviewPadding = if (lunge) .9f else 0f)
    }

    companion object {
        val EMPTY = ArsenalGearAppearance(arrayOfNulls(ArsenalSlot.entries.size), ArsenalLoadout.EMPTY)

        internal fun of(loadout: ArsenalLoadout): ArsenalGearAppearance {
            if (loadout.items.isEmpty()) return EMPTY
            val slots = arrayOfNulls<ArsenalItem>(ArsenalSlot.entries.size)
            for (item in loadout.items) slots[item.slot.ordinal] = item
            return ArsenalGearAppearance(slots, loadout)
        }
    }
}

/** Timing and distances for a stationary menu demonstration, in hull radii. */
internal object ArsenalPreviewCycle {
    const val PERIOD_MILLIS = 1_300L
    const val FRAME_INTERVAL_MILLIS = 32L
    const val MUZZLE_END = .14f
    const val SHOT_START = .08f
    const val IMPACT_START = .46f
    const val IMPACT_END = .83f
    const val PROJECTILE_REACH = 1.10f
    const val IMPACT_REACH = 1.29f

    fun phase(elapsedMillis: Long): Float =
        (elapsedMillis % PERIOD_MILLIS).toFloat() / PERIOD_MILLIS

    fun progress(phase: Float, begin: Float, end: Float): Float? =
        if (phase >= begin && phase < end) (phase - begin) / (end - begin) else null
}

internal data class ArsenalBodyVisual(val shape: ArsenalBodyShape, val color: Int) {
    companion object {
        fun of(item: ArsenalItem): ArsenalBodyVisual {
            return ArsenalBodyVisual(ArsenalBodyShape.forItem(item.id, item.visualId), ArsenalPalette.forItem(item).color)
        }
    }
}

/** Local hull placements. Weapon mounts instead come from TankWeaponGeometry in TankArt. */
internal object ArsenalGearMounts {
    const val PREVIEW_AIM = .70710677f
    const val MAX_HULL_EXTENT = 1.26f
    const val BARREL_BACK = .214f
    const val RAIL_BACK = .315f

    data class Hull(
        val engineX: Float,
        val engineScale: Float,
        val trackY: Float,
        val trackHalfLength: Float,
        val trackHalfWidth: Float,
        val trackX: Float = 0f,
        val ventX: Float = engineX + .11f,
        val ventScale: Float = engineScale,
        val moduleScale: Float = 1f,
    )

    private val round = Hull(-.61f, 1f, .86f, .71f, .16f)
    private val square = Hull(-.46f, .78f, .71f, .67f, .16f)
    private val diamond = Hull(-.51f, .78f, .61f, .66f, .15f)
    private val hex = Hull(-.59f, 1f, .77f, .70f, .16f)
    private val pod = Hull(-.44f, .78f, .88f, .65f, .13f)
    private val byShape = HullVisual.entries.map { shape ->
        when (shape) {
            HullVisual.CLASS, HullVisual.CIRCLE -> round
            HullVisual.SQUARE -> square
            HullVisual.DIAMOND -> diamond
            HullVisual.HEXAGON -> hex
            HullVisual.CRAWLER, HullVisual.HOVER, HullVisual.WEDGE -> pod
        }
    }
    private val carrier = byShape.map { it.copy(trackHalfLength = it.trackHalfLength * .78f) }
    private val legacyBody = listOf(round, Hull(-.30f, .73f, .88f, .60f, .13f), hex, square,
        Hull(-.57f, .86f, .85f, .68f, .14f), round)
    private val byBody = ArsenalBodyShape.entries.associateWith { shape ->
        if (shape.legacy) legacyBody[shape.id] else visualLabMounts(shape)
    }
    private val bodyCarrier = byBody.mapValues { (_, hull) -> hull.copy(trackHalfLength = hull.trackHalfLength * .78f) }

    fun hull(frame: TankEvolution, shape: HullVisual, body: ArsenalBodyShape? = null): Hull =
        if (body != null) {
            (if (frame.drones) bodyCarrier else byBody).getValue(body)
        } else {
            (if (frame.drones) carrier else byShape)[shape.ordinal]
        }

    /** Fit the body-mounted pieces once, against a symmetric horizontal cross-section of the outline. */
    private fun visualLabMounts(shape: ArsenalBodyShape): Hull {
        val outline = shape.vertices
        val top = outline.indices.filter { it % 2 == 1 }.maxOf { outline[it] }
        val rear = outline.indices.filter { it % 2 == 0 }.minOf { outline[it] }
        val width = (top * .17f).coerceIn(.105f, .147f)
        val trackY = top * .84f
        val trackChord = chord(outline, trackY - width * .65f)
        val trackX = (trackChord.start + trackChord.endInclusive) * .5f
        val limit = sqrt(MAX_HULL_EXTENT * MAX_HULL_EXTENT - (trackY + width) * (trackY + width)) - abs(trackX)
        val trackLength = ((trackChord.endInclusive - trackChord.start) * .5f + .06f).coerceIn(.26f, minOf(.64f, limit))
        val engine = rear * .58f
        val vent = engine + .11f
        val engineScale = fit(outline, engine, -.23f, .17f, .218f)
        val ventScale = fit(outline, vent, -.124f, .088f, .318f)
        val moduleScale = fit(outline, 0f, -.20f, .055f, .487f)
        return Hull(engine, engineScale, trackY, trackLength, width, trackX, vent, ventScale, moduleScale)
    }

    private fun fit(outline: FloatArray, center: Float, left: Float, right: Float, height: Float): Float {
        for (scale in floatArrayOf(.92f, .83f, .74f, .65f, .56f)) {
            val span = chord(outline, height * scale)
            if (center + left * scale >= span.start && center + right * scale <= span.endInclusive) return scale
        }
        return .47f
    }

    private fun chord(outline: FloatArray, y: Float): ClosedFloatingPointRange<Float> {
        var minimum = Float.POSITIVE_INFINITY
        var maximum = Float.NEGATIVE_INFINITY
        var previous = outline.size - 2
        for (next in outline.indices step 2) {
            val y1 = outline[previous + 1]
            val y2 = outline[next + 1]
            if ((y1 <= y && y2 > y) || (y2 <= y && y1 > y)) {
                val x = outline[previous] + (outline[next] - outline[previous]) * ((y - y1) / (y2 - y1))
                minimum = minOf(minimum, x)
                maximum = maxOf(maximum, x)
            }
            previous = next
        }
        return minimum..maximum
    }

    fun hasProjectileMounts(frame: TankEvolution): Boolean = ArsenalMount.MUZZLE.supports(frame)

    fun barrelWidth(mount: BarrelMount, distanceFromTip: Float): Float =
        mount.tipWidth + (mount.width - mount.tipWidth) * (distanceFromTip / mount.length)

    fun rotateX(x: Float, y: Float, cos: Float, sin: Float): Float = x * cos - y * sin
    fun rotateY(x: Float, y: Float, cos: Float, sin: Float): Float = x * sin + y * cos
}

/** Native, normalized geometric overlays. Instances reuse all drawing primitives. */
internal class ArsenalGearArt {
    private val shiny = ShinyDecoration()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val finishes = FinishArt()
    private val forge = ArsenalForgeArt()

    fun drawBody(
        canvas: Canvas, shape: ArsenalBodyShape, x: Float, y: Float, radius: Float,
        body: Int, facet: Int, ground: Int, alpha: Int,
    ) {
        shape.outline(path, x, y, radius)
        color(body, alpha)
        canvas.drawPath(path, paint)
        canvas.save()
        canvas.clipPath(path)
        val facetReach = if (shape.legacy) 1f else 3f
        val seamReach = if (shape.legacy) 1f else 2.5f
        val seamX = x - radius * .5f * facetReach
        val seamY = radius * .8660254f * facetReach
        path.rewind()
        path.moveTo(x, y)
        path.lineTo(seamX, y - seamY)
        path.lineTo(x - radius * (if (shape.legacy) 2f else 3f), y - seamY)
        path.lineTo(x - radius * (if (shape.legacy) 2f else 3f), y + seamY)
        path.lineTo(seamX, y + seamY)
        path.close()
        color(facet, alpha)
        canvas.drawPath(path, paint)
        color(ground, alpha)
        paint.strokeWidth = radius * .08f
        canvas.drawLine(x, y, x + radius * (if (shape.legacy) 1f else 2f), y, paint)
        canvas.drawLine(x, y, x - radius * .5f * seamReach, y - radius * .8660254f * seamReach, paint)
        canvas.drawLine(x, y, x - radius * .5f * seamReach, y + radius * .8660254f * seamReach, paint)
        canvas.restore()
    }

    fun drawTracks(
        canvas: Canvas, x: Float, y: Float, radius: Float, heading: Float,
        mounts: ArsenalGearMounts.Hull, gear: ArsenalGearAppearance, alpha: Int,
    ) {
        val tint = gear.swatch(ArsenalSlot.TRACKS) ?: return
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(heading)
        canvas.scale(radius, radius)
        canvas.translate(mounts.trackX, 0f)
        tracks(canvas, mounts, gear.visual(ArsenalSlot.TRACKS), tint, alpha)
        canvas.restore()
    }

    private fun tracks(canvas: Canvas, mounts: ArsenalGearMounts.Hull, variant: ArsenalVisualVariant?, tint: ArsenalPalette, alpha: Int) {
        val length = mounts.trackHalfLength
        val width = mounts.trackHalfWidth
        for (side in -1..1 step 2) {
            val center = mounts.trackY * side
            color(EDGE, alpha)
            if (variant == TRACKS_ANGULAR) beveled(canvas, -length, center - width, length, center + width, .12f)
            else canvas.drawRoundRect(-length, center - width, length, center + width, .095f, .095f, paint)
            color(tint.shadow, alpha)
            if (variant == TRACKS_ANGULAR)
                beveled(canvas, -length + .05f, center - width + .043f, length - .05f, center + width - .043f, .08f)
            else canvas.drawRoundRect(-length + .05f, center - width + .043f, length - .05f,
                center + width - .043f, .059f, .059f, paint)
            color(tint.facet, alpha)
            paint.strokeWidth = if (variant == TRACKS_BRACED) .033f else .024f
            for (tread in -2..2) {
                val x = tread * length * .31f
                val inset = width * .62f
                when (variant) {
                    TRACKS_CHEVRON, TRACKS_ANGULAR -> {
                        canvas.drawLine(x - .07f, center - inset, x, center, paint)
                        canvas.drawLine(x, center, x - .07f, center + inset, paint)
                    }
                    TRACKS_SEGMENTED -> canvas.drawRoundRect(x - .065f, center - inset, x + .065f,
                        center + inset, .022f, .022f, paint)
                    TRACKS_ROLLER -> {
                        color(tint.facet, alpha)
                        canvas.drawCircle(x, center, width * .43f, paint)
                        color(tint.shadow, alpha)
                        canvas.drawCircle(x, center, width * .20f, paint)
                    }
                    else -> canvas.drawLine(x, center - inset, x, center + inset, paint)
                }
            }
        }
    }

    fun drawHull(
        canvas: Canvas, x: Float, y: Float, radius: Float, frame: TankEvolution,
        mounts: ArsenalGearMounts.Hull, gear: ArsenalGearAppearance, alpha: Int,
    ) {
        val engineTint = gear.swatch(ArsenalSlot.ENGINE)
        val moduleTint = gear.swatch(ArsenalSlot.MODULE)
        val ventTint = gear.swatch(ArsenalSlot.REAR_VENTS)
        val secondary = gear.swatch(ArsenalSlot.SECONDARY_MODULE)
        val additional = gear.swatch(ArsenalSlot.ADDITIONAL_MODULE)
        if (engineTint == null && moduleTint == null && ventTint == null && secondary == null && additional == null) return
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(radius, radius)
        if (ventTint != null) {
            canvas.save()
            canvas.translate(mounts.ventX, 0f)
            canvas.scale(mounts.ventScale, mounts.ventScale)
            vents(canvas, gear.visual(ArsenalSlot.REAR_VENTS), ventTint, alpha)
            canvas.restore()
        }
        if (engineTint != null) {
            canvas.save()
            canvas.translate(mounts.engineX, 0f)
            canvas.scale(mounts.engineScale, mounts.engineScale)
            engine(canvas, gear.visual(ArsenalSlot.ENGINE), engineTint, alpha)
            canvas.restore()
        }
        canvas.scale(mounts.moduleScale, mounts.moduleScale)
        if (secondary != null) modulePair(canvas, gear.visual(ArsenalSlot.SECONDARY_MODULE), secondary, alpha)
        if (additional != null) moduleRing(canvas, gear.visual(ArsenalSlot.ADDITIONAL_MODULE), additional, alpha)
        if (moduleTint != null) {
            val variant = gear.visual(ArsenalSlot.MODULE)
            module(canvas, variant, moduleTint, alpha)
            if (frame.drones && variant == MODULE_FLEET) {
                color(moduleTint.facet, alpha)
                canvas.drawCircle(0f, .36f, .04f, paint)
                canvas.drawCircle(0f, -.36f, .04f, paint)
            }
        }
        canvas.restore()
    }

    /** Two flush recesses within the rear hull footprint, lit along their forward edges. */
    private fun vents(canvas: Canvas, variant: ArsenalVisualVariant?, tint: ArsenalPalette, alpha: Int) {
        for (side in -1..1 step 2) {
            val y = side * .272f
            color(EDGE, alpha)
            val angular = variant == VENTS_ANGULAR
            if (angular) beveled(canvas, -.124f, y - .052f, .088f, y + .052f, .035f)
            else canvas.drawRoundRect(-.124f, y - .046f, .088f, y + .046f, .012f, .012f, paint)
            color(tint.shadow, alpha)
            if (angular) beveled(canvas, -.105f, y - .027f, .066f, y + .027f, .018f)
            else canvas.drawRect(-.108f, y - .023f, .071f, y + .023f, paint)
            color(tint.facet, alpha)
            when (variant) {
                VENTS_RECTANGULAR -> for (slot in -1..1)
                    canvas.drawRect(slot * .053f - .011f, y - .022f, slot * .053f + .011f, y + .022f, paint)
                VENTS_DIVIDED -> for (slot in -1..1 step 2)
                    canvas.drawRect(slot * .047f - .031f, y - .012f, slot * .047f + .031f, y + .012f, paint)
                VENTS_ANGULAR -> beveled(canvas, .019f, y - .019f, .066f, y + .019f, .012f)
                else -> canvas.drawRect(.032f, y - .023f, .071f, y + .023f, paint)
            }
        }
    }

    private fun modulePair(canvas: Canvas, variant: ArsenalVisualVariant?, tint: ArsenalPalette, alpha: Int) {
        for (side in -1..1 step 2) {
            val y = .42f * side
            color(EDGE, alpha)
            if (variant == SECONDARY_FINS) beveled(canvas, -.20f, y - .067f, .055f, y + .067f, .052f)
            else canvas.drawRoundRect(-.20f, y - .067f, .055f, y + .067f, .05f, .05f, paint)
            color(tint.color, alpha)
            when (variant) {
                SECONDARY_FINS -> beveled(canvas, -.16f, y - .033f, .022f, y + .033f, .028f)
                SECONDARY_SENSORS -> {
                    canvas.drawCircle(-.13f, y, .032f, paint)
                    canvas.drawCircle(-.045f, y, .038f, paint)
                }
                else -> canvas.drawRoundRect(-.16f, y - .033f, .022f, y + .033f, .03f, .03f, paint)
            }
        }
    }

    private fun moduleRing(canvas: Canvas, variant: ArsenalVisualVariant?, tint: ArsenalPalette, alpha: Int) {
        if (variant == ADDITIONAL_CENTER) {
            color(EDGE, alpha)
            beveled(canvas, -.31f, -.31f, .31f, .31f, .15f)
            color(tint.shadow, alpha)
            beveled(canvas, -.265f, -.265f, .265f, .265f, .13f)
            color(tint.facet, alpha)
            canvas.drawRoundRect(-.13f, -.13f, .13f, .13f, .04f, .04f, paint)
            return
        }
        color(EDGE, alpha)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .081f
        ring(canvas, variant)
        color(tint.facet, alpha)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .038f
        ring(canvas, variant)
        paint.style = Paint.Style.FILL
    }

    private fun ring(canvas: Canvas, variant: ArsenalVisualVariant?) {
        if (variant == ADDITIONAL_SEGMENTS) {
            for (segment in 0..3) canvas.drawArc(-.34f, -.34f, .34f, .34f, segment * 90f + 12f, 66f, false, paint)
        } else canvas.drawCircle(0f, 0f, .34f, paint)
    }

    private fun engine(canvas: Canvas, variant: ArsenalVisualVariant?, tint: ArsenalPalette, alpha: Int) {
        if (variant == ENGINE_TWIN) {
            for (side in -1..1 step 2) {
                val y = side * .11f
                color(EDGE, alpha)
                canvas.drawRoundRect(-.23f, y - .102f, .17f, y + .102f, .042f, .042f, paint)
                color(tint.shadow, alpha)
                canvas.drawRoundRect(-.19f, y - .073f, .13f, y + .073f, .027f, .027f, paint)
                color(tint.facet, alpha)
                canvas.drawRoundRect(-.14f, y - .021f, .064f, y + .021f, .019f, .019f, paint)
            }
            return
        }
        val angled = variant == ENGINE_BEVELED
        color(EDGE, alpha)
        if (angled) beveled(canvas, -.23f, -.218f, .17f, .218f, .086f)
        else canvas.drawRoundRect(-.23f, -.218f, .17f, .218f, .066f, .066f, paint)
        color(tint.shadow, alpha)
        if (angled) beveled(canvas, -.19f, -.177f, .13f, .177f, .067f)
        else canvas.drawRoundRect(-.19f, -.177f, .13f, .177f, .047f, .047f, paint)
        color(tint.facet, alpha)
        paint.strokeWidth = .039f
        val surge = variant == ENGINE_SURGE
        val vents = if (surge) 2 else 1
        for (vent in -vents..vents) {
            val y = vent * if (surge) .064f else .093f
            if (angled) {
                val offset = kotlin.math.abs(vent) * .028f
                canvas.drawLine(-.144f + offset, y, .064f - offset, y, paint)
            } else canvas.drawLine(-.144f, y, .064f, y, paint)
        }
    }

    private fun module(canvas: Canvas, variant: ArsenalVisualVariant?, tint: ArsenalPalette, alpha: Int) {
        color(EDGE, alpha)
        hexagon(.279f)
        canvas.drawPath(path, paint)
        color(tint.shadow, alpha)
        hexagon(.226f)
        canvas.drawPath(path, paint)
        color(tint.facet, alpha)
        when (variant) {
            MODULE_FLEET -> for (y in -1..1) canvas.drawCircle(-.02f * y * y, y * .087f, .039f, paint)
            MODULE_DIAMOND -> diamond(canvas, .137f)
            MODULE_PAIRED -> for (side in -1..1 step 2)
                canvas.drawRoundRect(-.115f, side * .067f - .028f, .115f, side * .067f + .028f, .020f, .020f, paint)
            else -> {
                paint.strokeWidth = .052f
                canvas.drawLine(-.106f, 0f, .106f, 0f, paint)
                canvas.drawLine(0f, -.106f, 0f, .106f, paint)
            }
        }
    }

    private fun beveled(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, corner: Float) {
        path.rewind()
        path.moveTo(l + corner, t)
        path.lineTo(r - corner, t)
        path.lineTo(r, t + corner)
        path.lineTo(r, b - corner)
        path.lineTo(r - corner, b)
        path.lineTo(l + corner, b)
        path.lineTo(l, b - corner)
        path.lineTo(l, t + corner)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun diamond(canvas: Canvas, radius: Float) {
        path.rewind()
        path.moveTo(radius, 0f)
        path.lineTo(0f, radius)
        path.lineTo(-radius, 0f)
        path.lineTo(0f, -radius)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun hexagon(radius: Float) {
        val h = .8660254f * radius
        path.rewind()
        path.moveTo(radius, 0f)
        path.lineTo(radius * .5f, h)
        path.lineTo(-radius * .5f, h)
        path.lineTo(-radius, 0f)
        path.lineTo(-radius * .5f, -h)
        path.lineTo(radius * .5f, -h)
        path.close()
    }

    fun drawMuzzle(
        canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float,
        radius: Float, mount: BarrelMount, gear: ArsenalGearAppearance, alpha: Int,
    ) {
        val tint = gear.swatch(ArsenalSlot.BARREL)
        if (tint != null) {
            muzzleBand(canvas, x, y, dx, dy, radius, mount, ArsenalGearMounts.BARREL_BACK,
                .44f, .098f, tint.color, alpha)
            val variant = gear.visual(ArsenalSlot.BARREL)
            if (variant == BARREL_RAIL) {
                muzzleBand(canvas, x, y, dx, dy, radius, mount, ArsenalGearMounts.RAIL_BACK,
                    .40f, .046f, tint.facet, alpha)
            }
            sleeve(canvas, x, y, dx, dy, radius, mount, variant, tint, alpha)
        }
    }

    private fun sleeve(
        canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float, radius: Float, mount: BarrelMount,
        variant: ArsenalVisualVariant?, tint: ArsenalPalette, alpha: Int,
    ) {
        when (variant) {
            BARREL_REINFORCED -> {
                muzzleBand(canvas, x, y, dx, dy, radius, mount, .36f, .49f, .16f, tint.shadow, alpha)
                muzzleBand(canvas, x, y, dx, dy, radius, mount, .31f, .48f, .045f, tint.facet, alpha)
            }
            BARREL_STEPPED -> {
                muzzleBand(canvas, x, y, dx, dy, radius, mount, .40f, .42f, .16f, tint.shadow, alpha)
                muzzleBand(canvas, x, y, dx, dy, radius, mount, .51f, .45f, .070f, tint.facet, alpha)
            }
            BARREL_RIBBED -> for (rib in 0..2) {
                muzzleBand(canvas, x, y, dx, dy, radius, mount, .34f + rib * .1f, .44f, .035f, tint.facet, alpha)
            }
            BARREL_TAPERED, BARREL_SPLIT -> {
                val back = if (variant == BARREL_TAPERED) .71f else .59f
                val width = ArsenalGearMounts.barrelWidth(mount,back)*radius
                val tip = mount.tipWidth*radius
                val sx=x-dx*radius*back
                val sy=y-dy*radius*back
                val tx=x-dx*radius*.11f
                val ty=y-dy*radius*.11f
                for(i in 0..1){
                    val side=if(i==0)-1f else 1f
                    path.rewind()
                    path.moveTo(sx-dy*width*.51f*side,sy+dx*width*.51f*side)
                    path.lineTo(sx-dy*width*.19f*side,sy+dx*width*.19f*side)
                    path.lineTo(tx-dy*tip*.16f*side,ty+dx*tip*.16f*side)
                    path.lineTo(tx-dy*tip*.48f*side,ty+dx*tip*.48f*side)
                    path.close()
                    color(if(side>0f)tint.facet else tint.color,alpha)
                    canvas.drawPath(path,paint)
                }
            }
            else -> Unit
        }
    }

    private fun muzzleBand(
        canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float, radius: Float,
        mount: BarrelMount, back: Float, widthRatio: Float, thickness: Float, color: Int, alpha: Int,
    ) {
        band(canvas, x, y, dx, dy, radius * back,
            radius * ArsenalGearMounts.barrelWidth(mount, back) * widthRatio,
            radius * thickness, color, alpha)
    }

    private fun band(
        canvas: Canvas, x: Float, y: Float, dx: Float, dy: Float, back: Float,
        halfWidth: Float, thickness: Float, color: Int, alpha: Int,
    ) {
        val bx = x - dx * back
        val by = y - dy * back
        color(color, alpha)
        paint.strokeWidth = thickness
        canvas.drawLine(bx - dy * halfWidth, by + dx * halfWidth,
            bx + dy * halfWidth, by - dx * halfWidth, paint)
    }

    fun exhaust(
        canvas: Canvas, color: Int, x: Float, y: Float, radius: Float, heading: Float, alpha: Int,
        variant: ArsenalVisualVariant? = null,
    ) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(heading)
        canvas.scale(radius, radius)
        color(color, alpha)
        when (variant) {
            EXHAUST_RINGS -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = .039f
                for (ring in 0..2) {
                    val at = .14f - .23f * ring
                    val height = .088f + .035f * ring
                    canvas.drawOval(at - .054f, -height, at + .054f, height, paint)
                }
                paint.style = Paint.Style.FILL
            }
            EXHAUST_SPARKS -> {
                paint.strokeWidth = .027f
                for (side in -1..1) {
                    canvas.drawLine(.19f, side * .026f, -.29f + .09f * abs(side), side * .123f, paint)
                }
            }
            EXHAUST_PARTICLES -> {
                path.rewind()
                path.moveTo(.20f,0f)
                path.lineTo(-.13f,-.13f)
                path.lineTo(-.50f,0f)
                path.lineTo(-.13f,.13f)
                path.close()
                canvas.drawPath(path,paint)
            }
            else -> flame(canvas, color, alpha)
        }
        canvas.restore()
    }

    private fun flame(canvas: Canvas, tint: Int, alpha: Int) {
        path.rewind()
        path.moveTo(.27f, -.072f)
        path.lineTo(-.18f, -.10f)
        path.lineTo(-.53f, 0f)
        path.lineTo(-.18f, .10f)
        path.lineTo(.27f, .072f)
        path.close()
        canvas.drawPath(path, paint)
        color(mix(tint, -1, .50f), alpha)
        paint.strokeWidth = .039f
        canvas.drawLine(-.28f, 0f, .17f, 0f, paint)
    }

    fun previewWake(
        canvas: Canvas, gear: ArsenalGearAppearance, x: Float, y: Float,
        radius: Float, heading: Float, mounts: ArsenalGearMounts.Hull, phase: Float? = null,
    ) {
        if (gear.track < 0 && gear.exhaust == null) return
        val angle = Math.toRadians(heading.toDouble())
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        for (sample in 0..2) {
            if (gear.track >= 0) {
                val age = ((phase ?: .035f) * 3f + sample / 3f) % 1f
                val distance = radius * (mounts.trackHalfLength - mounts.trackX + .20f + age * .62f)
                val alpha = (205f * (1f - age)).toInt()
                finishes.mark(canvas, gear.track, x - distance * dx, y - distance * dy, radius, heading,
                    alpha, lateral = mounts.trackY, tint = gear.swatch(ArsenalSlot.TRACK_EFFECT)?.color ?: 0,
                    arsenalVariant = gear.visual(ArsenalSlot.TRACK_EFFECT))
            }
            val exhaustColor = gear.exhaust
            if (exhaustColor != null) {
                val age = ((phase ?: .06f) * 4f + sample / 3f) % 1f
                val origin = -mounts.engineX + .23f * mounts.engineScale
                val distance = radius * (origin + age * .83f)
                exhaust(canvas, exhaustColor, x - distance * dx, y - distance * dy,
                    radius * (.86f - .17f * age), heading, (210f * (1f - age)).toInt(),
                    gear.visual(ArsenalSlot.EXHAUST_EFFECT))
            }
        }
    }

    fun previewShot(
        canvas: Canvas, gear: ArsenalGearAppearance, frame: TankEvolution,
        x: Float, y: Float, radius: Float, aimX: Float, aimY: Float, phase: Float? = null,
    ) {
        val weapon = WeaponEffects.of(frame)
        if (!weapon.mountedBarrel || gear.ammo == null && (!weapon.bulletMotifs || gear.muzzle < 0 && gear.impact < 0)) return
        val mounts = TankWeaponGeometry.projectileMounts(frame)
        val flash = if (phase == null) .2f else ArsenalPreviewCycle.progress(phase, 0f, ArsenalPreviewCycle.MUZZLE_END)
        if (weapon.bulletMotifs && gear.muzzle >= 0 && flash != null) {
            for (mount in mounts) {
                val mx = x + radius * mount.muzzleX(aimX, aimY)
                val my = y + radius * mount.muzzleY(aimX, aimY)
                val dx = mount.directionX(aimX, aimY)
                val dy = mount.directionY(aimX, aimY)
                val heading = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                val size = 10.7f * radius / Balance.PLAYER_RADIUS * FinishArt.muzzleScale(mount.tipWidth) * FinishArt.FLASH_SCALE
                canvas.save()
                canvas.rotate(heading, mx, my)
                finishes.draw(canvas, gear.muzzle, mx, my, size, flash, (240 * (1f - flash)).toInt(),
                    tint = gear.swatch(ArsenalSlot.MUZZLE_EFFECT)?.color ?: 0)
                canvas.restore()
            }
        }
        // A single representative trajectory prevents multi-barrel samples from concealing the tank.
        val mount = mounts.maxByOrNull { it.tipX - .45f * abs(it.tipY) } ?: return
        val dx = mount.directionX(aimX, aimY)
        val dy = mount.directionY(aimX, aimY)
        val mx = x + mount.muzzleX(aimX, aimY) * radius
        val my = y + mount.muzzleY(aimX, aimY) * radius
        val flight = if (phase == null) .50f else ArsenalPreviewCycle.progress(
            phase, ArsenalPreviewCycle.SHOT_START, ArsenalPreviewCycle.IMPACT_START)
        if (flight != null) {
            gear.ammo?.let { ammo ->
                val native = TankWeaponGeometry.baseRadius(frame)
                val r = TankWeaponGeometry.shotArtRadius(frame, native) * radius / Balance.PLAYER_RADIUS
                val distance = radius * (.12f + (ArsenalPreviewCycle.PROJECTILE_REACH - .12f) * flight)
                val bx = mx + dx * distance
                val by = my + dy * distance
                color(ammo, 245)
                if (frame.laser) {
                    paint.strokeWidth = 1.35f * r
                    canvas.drawLine(bx - dx * 1.5f * r, by - dy * 1.5f * r,
                        bx + dx * 1.5f * r, by + dy * 1.5f * r, paint)
                } else {
                    canvas.drawCircle(bx, by, r, paint)
                    if (frame.heavyCannon) {
                        color(mix(ammo, -1, .23f), 245)
                        canvas.drawCircle(bx, by, r * .68f, paint)
                    }
                }
            }
        }
        val hit = if (phase == null) .36f else ArsenalPreviewCycle.progress(
            phase, ArsenalPreviewCycle.IMPACT_START, ArsenalPreviewCycle.IMPACT_END)
        if (weapon.bulletMotifs && gear.impact >= 0 && hit != null) {
            val impactScale = FinishArt.impactRadius(hit) * .68f * radius / Balance.PLAYER_RADIUS
            val distance = radius * ArsenalPreviewCycle.IMPACT_REACH
            finishes.impact(canvas, gear.impact, mx + dx * distance, my + dy * distance,
                impactScale, hit, (245f * (1f - .76f * hit)).toInt(),
                tint = gear.swatch(ArsenalSlot.IMPACT_EFFECT)?.color ?: 0)
        }
    }

    fun drawIcon(
        canvas: Canvas, item: ArsenalItem, x: Float, y: Float, radius: Float,
        motion: ArsenalForgeMotion? = null, previous: ArsenalCondition = item.condition, phase: Float = 1f,
        shinyTime: Long = 0L, shinyBudget: ShinyBudget? = null,
    ) {
        val tint = ArsenalPalette.forItem(item)
        canvas.save()
        canvas.translate(x, y)
        val shrink = when {
            motion == ArsenalForgeMotion.BREAK -> ((phase - .34f) / .66f).coerceIn(0f, 1f)
            motion == ArsenalForgeMotion.REPAIR && previous == ArsenalCondition.BROKEN -> 1f - phase
            item.broken -> 1f
            else -> 0f
        }
        val scale = radius * (1f - .21f * shrink)
        canvas.scale(scale, scale)
        forge.draw(canvas, item.id, item.condition, motion, previous, phase) { iconGeometry(canvas, item, tint) }
        if (motion != null) forge.sparks(canvas, motion, phase,
            if (motion == ArsenalForgeMotion.BREAK) 0xFFFF6262.toInt() else tint.facet)
        canvas.restore()
        if (item.shiny != null && motion != ArsenalForgeMotion.BREAK) {
            shiny.badge(canvas,x+radius*.80f,y-radius*.80f,radius*.21f,tint.facet)
            shinyBudget?.let { shiny.emit(canvas,item,tint,x,y,radius*.72f,shinyTime,it) }
        }
    }

    fun drawShiny(canvas:Canvas,gear:ArsenalGearAppearance,x:Float,y:Float,radius:Float,
        heading:Float,time:Long,budget:ShinyBudget) {
        if (budget.left==0 || gear.shinyItems.isEmpty()) return
        val radians=(heading*PI/180).toFloat()
        val dx=cos(radians)
        val dy=sin(radians)
        val count=minOf(gear.shinyItems.size,dev.david.tessel.core.balance.GameBalance.Arsenal.Shiny.maxEmittersPerTank)
        for(i in 0 until count){
            val item=gear.shinyItems[i]
            val palette=gear.swatch(item.slot) ?: continue
            val rear=item.slot in REAR_SHINY
            val ahead=item.slot==ArsenalSlot.BARREL || item.slot==ArsenalSlot.MUZZLE_EFFECT
            val along=if(rear)-.68f else if(ahead).62f else 0f
            val side=if(item.slot==ArsenalSlot.TRACKS).50f else 0f
            shiny.emit(canvas,item,palette,x+(dx*along-dy*side)*radius,y+(dy*along+dx*side)*radius,
                radius*.65f,time,budget)
        }
    }

    private fun iconGeometry(canvas: Canvas, item: ArsenalItem, tint: ArsenalPalette) {
        val geometry = item.archetype.geometry
        val variant = ArsenalVisuals.forItem(item)
        canvas.save()
        when (geometry.shape) {
            ArsenalShape.ENGINE -> {
                canvas.scale(3.55f, 3.55f)
                engine(canvas, variant, tint, 255)
            }
            ArsenalShape.HULL -> {
                val body = ArsenalBodyVisual.of(item)
                drawBody(canvas, body.shape, 0f, 0f, .95f, body.color, mix(body.color, -1, .25f), EDGE, 255)
            }
            ArsenalShape.TRACKS -> {
                canvas.rotate(-38f)
                tracks(canvas, ArsenalGearMounts.Hull(-.5f, 1f, .37f, .84f, .23f),
                    variant, tint, 255)
            }
            ArsenalShape.BARREL -> {
                canvas.rotate(-42f)
                color(EDGE, 255)
                canvas.drawRoundRect(-.88f, -.33f, .84f, .33f, .12f, .12f, paint)
                color(tint.shadow, 255)
                canvas.drawRoundRect(-.78f, -.232f, .73f, .232f, .07f, .07f, paint)
                band(canvas, .83f, 0f, 1f, 0f, .28f, .271f, .15f, tint.color, 255)
                if (variant == BARREL_RAIL) {
                    band(canvas, .83f, 0f, 1f, 0f, .55f, .233f, .07f, tint.facet, 255)
                }
                sleeve(canvas, .83f, 0f, 1f, 0f, 1.3f, SLEEVE_ICON, variant, tint, 255)
            }
            ArsenalShape.AMMO -> {
                canvas.rotate(-42f)
                for (lane in -1..1) {
                    val y = lane * .38f
                    val tip = .81f - lane * lane * .14f
                    color(EDGE, 255)
                    canvas.drawRoundRect(-.84f, y - .15f, tip, y + .15f, .14f, .14f, paint)
                    color(tint.shadow, 255)
                    canvas.drawRoundRect(-.73f, y - .087f, tip - .08f, y + .087f, .084f, .084f, paint)
                    band(canvas, tip, y, 1f, 0f, .28f, .088f, .072f, tint.facet, 255)
                }
            }
            ArsenalShape.MODULE -> {
                canvas.scale(3.16f, 3.16f)
                module(canvas, variant, tint, 255)
            }
            ArsenalShape.VENTS -> {
                canvas.scale(2.75f, 2.75f)
                vents(canvas, variant, tint, 255)
            }
            ArsenalShape.IMPACT -> finishes.impact(canvas, impactFinish(item), 0f, 0f, .95f, .5f, 255, tint.color)
            ArsenalShape.MUZZLE -> finishes.draw(canvas, muzzleFinish(item), -.62f, 0f, 1.03f, .2f, 255, tint.color)
            ArsenalShape.WAKE -> {
                canvas.rotate(-38f)
                for (offset in -1..1) finishes.mark(canvas, trackFinish(item), offset * .46f, 0f,
                    .96f, 0f, 220, tint = tint.color, arsenalVariant = variant)
            }
            ArsenalShape.EXHAUST -> exhaust(canvas, tint.color, .1f, 0f, 1.65f, -38f, 255, variant)
            ArsenalShape.PAIRED_MODULE -> {
                canvas.scale(1.7f, 1.7f)
                modulePair(canvas, variant, tint, 255)
            }
            ArsenalShape.RING_MODULE -> {
                canvas.scale(2.15f, 2.15f)
                moduleRing(canvas, variant, tint, 255)
            }
        }
        canvas.restore()
    }

    private fun color(color: Int, alpha: Int) {
        paint.color = color
        paint.alpha = alpha
        paint.style = Paint.Style.FILL
    }

    companion object {
        private val EDGE = 0xFF253139.toInt()

        private val SLEEVE_ICON = BarrelMount(-.50f, 0f, 0f, 1.33f, .41f)
        private val REAR_SHINY = setOf(ArsenalSlot.ENGINE,ArsenalSlot.REAR_VENTS,ArsenalSlot.EXHAUST_EFFECT)

        // Stable finish IDs select the native motif. The equipment does not grant old shop items.
        fun muzzleFinish(item: ArsenalItem): Int = ArsenalVisuals.forItem(item)?.finishIndex ?: -1
        fun impactFinish(item: ArsenalItem): Int = ArsenalVisuals.forItem(item)?.finishIndex ?: -1
        fun trackFinish(item: ArsenalItem): Int = ArsenalVisuals.forItem(item)?.finishIndex ?: -1
    }
}
