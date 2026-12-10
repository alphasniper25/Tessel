package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import dev.david.tessel.core.equipment.ArsenalCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class ArsenalForgeMotion(val durationMillis: Int) {
    FORGE(800), BREAK(850), REPAIR(720)
}

/**
 * Draws the normal equipment artwork through both sides of one procedural seam. Cracks use its
 * actual alpha as a mask, so existing and future silhouettes share the same damage geometry.
 */
internal class ArsenalForgeArt {
    private val crack = Path()
    private val left = Path()
    private val right = Path()
    private val xs = FloatArray(7)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val withinSilhouette = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    private var preparedId = Long.MIN_VALUE

    fun draw(
        canvas: Canvas, id: Long, condition: ArsenalCondition, motion: ArsenalForgeMotion?,
        previous: ArsenalCondition, phase: Float, drawArtwork: () -> Unit,
    ) {
        val progress = phase.coerceIn(0f, 1f)
        val separation = when (motion) {
            ArsenalForgeMotion.BREAK -> ((progress - .34f) / .66f).coerceIn(0f, 1f)
            ArsenalForgeMotion.REPAIR -> if (previous == ArsenalCondition.BROKEN) 1f - progress else 0f
            else -> if (condition == ArsenalCondition.BROKEN) 1f else 0f
        }
        val wear = when (motion) {
            ArsenalForgeMotion.FORGE -> if (progress < .70f) previous else condition
            ArsenalForgeMotion.BREAK -> previous
            ArsenalForgeMotion.REPAIR -> if (progress < .82f) previous else condition
            null -> condition
        }
        canvas.save()
        if (motion == ArsenalForgeMotion.FORGE || motion == ArsenalForgeMotion.BREAK && progress < .34f) {
            val impact = sin(progress * PI.toFloat() * 4f)
            canvas.scale(1f - .04f * kotlin.math.abs(impact), 1f - .04f * kotlin.math.abs(impact))
            canvas.rotate(2.2f * impact)
        }
        if (separation > 0f || wear != ArsenalCondition.HEALTHY) prepare(id)
        if (separation > 0f) {
            section(canvas, left, -1, separation, drawArtwork)
            section(canvas, right, 1, separation, drawArtwork)
        } else if (wear == ArsenalCondition.CRACKED || wear == ArsenalCondition.BROKEN) {
            canvas.saveLayer(-1.4f, -1.4f, 1.4f, 1.4f, null)
            drawArtwork()
            paint.xfermode = withinSilhouette
            paint.color = 0xFF162029.toInt()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = .045f
            if (motion == ArsenalForgeMotion.REPAIR) paint.alpha = (255f * (1f - progress / .82f)).toInt()
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(crack, paint)
            paint.xfermode = null
            paint.style = Paint.Style.FILL
            canvas.restore()
        } else drawArtwork()
        canvas.restore()
    }

    private fun section(canvas: Canvas, region: Path, side: Int, progress: Float, drawArtwork: () -> Unit) {
        canvas.save()
        canvas.translate(.22f * progress * side, .065f * progress * side)
        canvas.rotate(11f * progress * side)
        canvas.clipPath(region)
        drawArtwork()
        canvas.restore()
    }

    private fun prepare(id: Long) {
        if (preparedId == id) return
        preparedId = id
        for (i in xs.indices) {
            val offset = ((id ushr (i * 3)) and 3L).toFloat() * .018f
            xs[i] = if (i % 2 == 0) .13f + offset else -.12f - offset
        }
        crack.rewind()
        crack.moveTo(xs[0], row(0))
        for (i in 1 until xs.size) crack.lineTo(xs[i], row(i))
        crack.moveTo(xs[2], row(2))
        crack.lineTo(.40f, .06f)
        crack.lineTo(.65f, -.19f)
        crack.moveTo(xs[3], row(3))
        crack.lineTo(-.45f, .24f)
        for ((section, edge) in listOf(left to -2f, right to 2f)) {
            section.rewind()
            section.moveTo(edge, row(0))
            for (i in xs.indices) section.lineTo(xs[i], row(i))
            section.lineTo(edge, row(xs.lastIndex))
            section.close()
        }
    }

    private fun row(index: Int): Float = -1.4f + index * (2.8f / xs.lastIndex)

    fun sparks(canvas: Canvas, motion: ArsenalForgeMotion, phase: Float, accent: Int) {
        val progress = if (motion == ArsenalForgeMotion.BREAK) (phase - .34f) / .66f else phase
        if (progress < 0f || progress >= 1f) return
        paint.color = accent
        paint.alpha = (202f * (1f - progress)).toInt()
        for (index in 0 until 12) {
            val angle = index * (PI / 6)
            val travel = (.28f + progress * .86f) * if (index % 2 == 0) 1f else .83f
            val x = cos(angle).toFloat() * travel
            val y = sin(angle).toFloat() * travel
            val size = .024f * (1f - progress)
            canvas.drawRect(x - size, y - size, x + size, y + size, paint)
        }
        paint.alpha = 255
    }
}
