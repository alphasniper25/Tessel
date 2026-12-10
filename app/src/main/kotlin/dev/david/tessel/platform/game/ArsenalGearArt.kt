package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import dev.david.tessel.core.content.BarrelMount
import dev.david.tessel.core.content.HullVisual
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalSlot

/** Visual slots are rebuilt only when the frozen loadout changes. Rank and rarity do not repaint a hull. */
class ArsenalGearAppearance private constructor(private val slots: Array<ArsenalArchetype?>) {
    internal operator fun get(slot: ArsenalSlot): ArsenalArchetype? = slots[slot.ordinal]

    companion object {
        val EMPTY = ArsenalGearAppearance(arrayOfNulls(ArsenalSlot.entries.size))

        internal fun of(loadout: ArsenalLoadout): ArsenalGearAppearance {
            if (loadout.items.isEmpty()) return EMPTY
            val slots = arrayOfNulls<ArsenalArchetype>(ArsenalSlot.entries.size)
            for (item in loadout.items) slots[item.slot.ordinal] = item.archetype
            return ArsenalGearAppearance(slots)
        }
    }
}

/** Local hull placements. Weapon mounts instead come from TankWeaponGeometry in TankArt. */
internal object ArsenalGearMounts {
    const val PREVIEW_AIM = .70710677f
    const val MAX_HULL_EXTENT = 1.26f
    const val BARREL_BACK = .214f
    const val RAIL_BACK = .315f
    const val AMMO_BACK = .126f

    data class Hull(
        val armorRadius: Float,
        val engineX: Float,
        val trackY: Float,
        val trackHalfLength: Float,
        val trackHalfWidth: Float,
    )

    private val round = Hull(.79f, -.61f, .86f, .71f, .16f)
    private val square = Hull(.57f, -.46f, .71f, .67f, .16f)
    private val diamond = Hull(.56f, -.51f, .61f, .66f, .15f)
    private val hex = Hull(.68f, -.59f, .77f, .70f, .16f)
    private val pod = Hull(.38f, -.44f, .88f, .65f, .13f)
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

    fun hull(frame: TankEvolution, shape: HullVisual): Hull =
        if (frame.drones) carrier[shape.ordinal] else byShape[shape.ordinal]

    fun hasProjectileMounts(frame: TankEvolution): Boolean = !frame.melee && !frame.drones

    fun barrelWidth(mount: BarrelMount, distanceFromTip: Float): Float =
        mount.tipWidth + (mount.width - mount.tipWidth) * (distanceFromTip / mount.length)

    fun rotateX(x: Float, y: Float, cos: Float, sin: Float): Float = x * cos - y * sin
    fun rotateY(x: Float, y: Float, cos: Float, sin: Float): Float = x * sin + y * cos
}

/** Native, normalized geometric overlays. Instances reuse all drawing primitives. */
internal class ArsenalGearArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val oval = RectF()

    fun drawTracks(
        canvas: Canvas, x: Float, y: Float, radius: Float, heading: Float,
        mounts: ArsenalGearMounts.Hull, gear: ArsenalGearAppearance, alpha: Int,
    ) {
        val item = gear[ArsenalSlot.TRACKS] ?: return
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(heading)
        canvas.scale(radius, radius)
        tracks(canvas, mounts, item == ArsenalArchetype.BRACED_TRACKS, alpha)
        canvas.restore()
    }

    private fun tracks(canvas: Canvas, mounts: ArsenalGearMounts.Hull, braced: Boolean, alpha: Int) {
        val length = mounts.trackHalfLength
        val width = mounts.trackHalfWidth
        for (side in -1..1 step 2) {
            val center = mounts.trackY * side
            color(EDGE, alpha)
            canvas.drawRoundRect(-length, center - width, length, center + width, .095f, .095f, paint)
            color(STEEL, alpha)
            canvas.drawRoundRect(-length + .05f, center - width + .043f, length - .05f,
                center + width - .043f, .059f, .059f, paint)
            color(LIGHT_STEEL, alpha)
            paint.strokeWidth = if (braced) .033f else .024f
            for (tread in -2..2) {
                val x = tread * length * .31f
                canvas.drawLine(x, center - width * .62f, x, center + width * .62f, paint)
            }
        }
    }

    fun drawHull(
        canvas: Canvas, x: Float, y: Float, radius: Float, shape: HullVisual, frame: TankEvolution,
        mounts: ArsenalGearMounts.Hull, gear: ArsenalGearAppearance, alpha: Int,
    ) {
        val armorItem = gear[ArsenalSlot.ARMOR]
        val engineItem = gear[ArsenalSlot.ENGINE]
        val moduleItem = gear[ArsenalSlot.MODULE]
        if (armorItem == null && engineItem == null && moduleItem == null) return
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(radius, radius)
        if (armorItem != null) {
            // Tighten the sweep on the older shallow cosmetic hulls.
            armor(canvas, mounts.armorRadius, armorItem == ArsenalArchetype.IMPACT_ARMOR, alpha,
                shallow = shape == HullVisual.CRAWLER || shape == HullVisual.HOVER || shape == HullVisual.WEDGE)
        }
        if (engineItem != null) {
            canvas.save()
            canvas.translate(mounts.engineX, 0f)
            if (mounts.armorRadius < .6f) canvas.scale(.78f, .78f)
            engine(canvas, engineItem == ArsenalArchetype.SURGE_ENGINE, alpha)
            canvas.restore()
        }
        if (moduleItem != null) {
            module(canvas, moduleItem == ArsenalArchetype.FLEET_MODULE, alpha)
            if (frame.drones && moduleItem == ArsenalArchetype.FLEET_MODULE) {
                color(TEAL, alpha)
                canvas.drawCircle(0f, .36f, .04f, paint)
                canvas.drawCircle(0f, -.36f, .04f, paint)
            }
        }
        canvas.restore()
    }

    private fun armor(canvas: Canvas, radius: Float, impact: Boolean, alpha: Int, shallow: Boolean = false) {
        oval.set(-radius, -radius, radius, radius)
        color(EDGE, alpha)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (impact) .16f else .129f
        val sweep = if (shallow) 34f else 50f
        for (sector in 0..2) canvas.drawArc(oval, 60f + 120f * sector - sweep / 2f, sweep, false, paint)
        color(if (impact) LIGHT_STEEL else STEEL, alpha)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (impact) .105f else .082f
        for (sector in 0..2) canvas.drawArc(oval, 60f + 120f * sector - sweep / 2f, sweep, false, paint)
        paint.style = Paint.Style.FILL
    }

    private fun engine(canvas: Canvas, surge: Boolean, alpha: Int) {
        color(EDGE, alpha)
        canvas.drawRoundRect(-.23f, -.218f, .17f, .218f, .066f, .066f, paint)
        color(STEEL, alpha)
        canvas.drawRoundRect(-.19f, -.177f, .13f, .177f, .047f, .047f, paint)
        color(TEAL, alpha)
        paint.strokeWidth = .039f
        val vents = if (surge) 2 else 1
        for (vent in -vents..vents) {
            val y = vent * if (surge) .064f else .093f
            canvas.drawLine(-.144f, y, .064f, y, paint)
        }
    }

    private fun module(canvas: Canvas, fleet: Boolean, alpha: Int) {
        color(EDGE, alpha)
        hexagon(.279f)
        canvas.drawPath(path, paint)
        color(STEEL, alpha)
        hexagon(.226f)
        canvas.drawPath(path, paint)
        color(TEAL, alpha)
        if (fleet) {
            for (y in -1..1) canvas.drawCircle(-.02f * y * y, y * .087f, .039f, paint)
        } else {
            paint.strokeWidth = .052f
            canvas.drawLine(-.106f, 0f, .106f, 0f, paint)
            canvas.drawLine(0f, -.106f, 0f, .106f, paint)
        }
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
        val barrel = gear[ArsenalSlot.BARREL]
        val ammo = gear[ArsenalSlot.AMMO]
        if (barrel != null) {
            muzzleBand(canvas, x, y, dx, dy, radius, mount, ArsenalGearMounts.BARREL_BACK,
                .44f, .098f, STEEL, alpha)
            if (barrel == ArsenalArchetype.RAIL_BARREL) {
                muzzleBand(canvas, x, y, dx, dy, radius, mount, ArsenalGearMounts.RAIL_BACK,
                    .40f, .046f, LIGHT_STEEL, alpha)
            }
        }
        if (ammo != null) {
            muzzleBand(canvas, x, y, dx, dy, radius, mount, ArsenalGearMounts.AMMO_BACK,
                .38f, .045f, ammoColor(ammo), alpha)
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

    fun drawIcon(canvas: Canvas, item: ArsenalItem, x: Float, y: Float, radius: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(radius, radius)
        when (item.slot) {
            ArsenalSlot.ENGINE -> {
                canvas.scale(3.55f, 3.55f)
                engine(canvas, item.archetype == ArsenalArchetype.SURGE_ENGINE, 255)
            }
            ArsenalSlot.ARMOR -> {
                color(EDGE, 255)
                hexagon(.94f)
                canvas.drawPath(path, paint)
                armor(canvas, .70f, item.archetype == ArsenalArchetype.IMPACT_ARMOR, 255)
                color(STEEL, 255)
                hexagon(.44f)
                canvas.drawPath(path, paint)
            }
            ArsenalSlot.TRACKS -> {
                canvas.rotate(-38f)
                tracks(canvas, ArsenalGearMounts.Hull(.65f, -.5f, .37f, .84f, .23f),
                    item.archetype == ArsenalArchetype.BRACED_TRACKS, 255)
            }
            ArsenalSlot.BARREL -> {
                canvas.rotate(-42f)
                color(EDGE, 255)
                canvas.drawRoundRect(-.88f, -.33f, .84f, .33f, .12f, .12f, paint)
                color(STEEL, 255)
                canvas.drawRoundRect(-.78f, -.232f, .73f, .232f, .07f, .07f, paint)
                band(canvas, .83f, 0f, 1f, 0f, .28f, .271f, .15f, LIGHT_STEEL, 255)
                if (item.archetype == ArsenalArchetype.RAIL_BARREL) {
                    band(canvas, .83f, 0f, 1f, 0f, .55f, .233f, .07f, TEAL, 255)
                }
            }
            ArsenalSlot.AMMO -> {
                canvas.rotate(-42f)
                for (lane in -1..1) {
                    val y = lane * .38f
                    val tip = .81f - lane * lane * .14f
                    color(EDGE, 255)
                    canvas.drawRoundRect(-.84f, y - .15f, tip, y + .15f, .14f, .14f, paint)
                    color(STEEL, 255)
                    canvas.drawRoundRect(-.73f, y - .087f, tip - .08f, y + .087f, .084f, .084f, paint)
                    band(canvas, tip, y, 1f, 0f, .28f, .088f, .072f, ammoColor(item.archetype), 255)
                }
            }
            ArsenalSlot.MODULE -> {
                canvas.scale(3.16f, 3.16f)
                module(canvas, item.archetype == ArsenalArchetype.FLEET_MODULE, 255)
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
        private val STEEL = 0xFF849297.toInt()
        private val LIGHT_STEEL = 0xFFB7C2C2.toInt()
        private val TEAL = 0xFF62C6B9.toInt()
        private val LIGHT_TEAL = 0xFFA3DBCF.toInt()

        fun ammoColor(item: ArsenalArchetype): Int =
            if (item == ArsenalArchetype.PIERCING_AMMO) LIGHT_TEAL else TEAL
    }
}
