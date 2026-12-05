package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.david.tessel.design.mix
import kotlin.math.cos
import kotlin.math.sin

/** An equilateral triangle centered on its collision circle, with one optional leader edge. */
internal class DroneArt {
    private val hull = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun draw(canvas: Canvas, x: Float, y: Float, radius: Float, angle: Float, body: Int,
             accent: Int, health: Float, pulse: Float, leader: Boolean) {
        if (!radius.isFinite() || radius <= 0f) return
        val dx = cos(angle) * radius
        val dy = sin(angle) * radius
        val backX = x - dx * .5f
        val backY = y - dy * .5f
        val side = .8660254f
        hull.rewind()
        hull.moveTo(x + dx, y + dy)
        hull.lineTo(backX - dy * side, backY + dx * side)
        hull.lineTo(backX + dy * side, backY - dx * side)
        hull.close()
        paint.style = Paint.Style.FILL
        paint.color = when {
            leader -> mix(accent, -1, .7f)
            pulse > .5f -> mix(body, accent, .7f)
            else -> mix(body, accent, .28f)
        }
        paint.alpha = (190 + 65 * health.coerceIn(0f, 1f)).toInt()
        canvas.drawPath(hull, paint)
        if (leader) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (radius * .15f).coerceIn(.75f, 2f)
            paint.color = accent
            canvas.drawPath(hull, paint)
        }
    }
}
