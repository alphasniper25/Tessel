package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import dev.david.tessel.core.sim.World
import kotlin.math.max

/** Read-only rehearsal view. Positions and decisions remain owned by the simulation. */
internal class EnemyAiOverlay {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, world: World, view: Viewport) {
        val enemies = world.enemies
        val unit = max(1f, view.scale)
        paint.strokeWidth = 2f * unit
        paint.textSize = 12f * unit
        var drawn = 0
        for (i in 0 until enemies.count) {
            val x = view.screenX(enemies.x[i])
            val y = view.screenY(enemies.y[i])
            if (x < 0 || y < 0 || x > canvas.width || y > canvas.height) continue
            val sample = world.enemyAiSample(i) ?: continue
            val goalX = view.screenX(sample.steeringX)
            val goalY = view.screenY(sample.steeringY)
            val predictedX = view.screenX(sample.predictionX)
            val predictedY = view.screenY(sample.predictionY)
            paint.color = if (sample.dodging) 0xFFEAC064.toInt() else 0xFF66DBC6.toInt()
            canvas.drawLine(x, y, goalX, goalY, paint)
            canvas.drawCircle(goalX, goalY, 3f * unit, paint)
            canvas.drawText(sample.role.label, x + 5f * unit, y - 10f * unit, paint)
            paint.color = 0xFFB39AFA.toInt()
            canvas.drawLine(predictedX - 4f * unit, predictedY, predictedX + 4f * unit, predictedY, paint)
            canvas.drawLine(predictedX, predictedY - 4f * unit, predictedX, predictedY + 4f * unit, paint)
            if (++drawn == 32) break
        }
    }
}
