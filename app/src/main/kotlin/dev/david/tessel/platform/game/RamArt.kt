package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.RamWeapon
import dev.david.tessel.core.content.TankEvolution
import kotlin.math.atan2

/** Reuses the native contact outlines, leaving the body and shield on their own layers. */
internal class RamArt {
    private val face = Path()
    private val highlight = Path()
    private val oval = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun draw(canvas: Canvas, x: Float, y: Float, radius: Float, ax: Float, ay: Float,
        frame: TankEvolution, head: Float, body: Int, facet: Int, ground: Int, alpha: Int, running: Boolean,
        activity: Float) {
        val weapon = RamGeometry.weapon(frame) ?: return
        val size = head.takeIf { it > 0f } ?: RamGeometry.baseRadius(frame)
        val outer = RamGeometry.outer(frame,size)
        val scale = radius/Balance.PLAYER_RADIUS
        val heading = Math.toDegrees(atan2(ay,ax).toDouble()).toFloat()
        canvas.save()
        canvas.translate(x,y)
        canvas.rotate(heading)
        canvas.scale(scale,scale)
        face.rewind()
        for (i in 0 until weapon.vertices) {
            val vx = RamGeometry.vertexX(weapon,i,outer,size)
            val vy = RamGeometry.vertexY(weapon,i,outer,size)
            if (i == 0) face.moveTo(vx,vy) else face.lineTo(vx,vy)
        }
        face.close()
        border.color = ground
        border.alpha = alpha
        border.strokeWidth = .85f
        if (weapon.centered) {
            val inner = RamGeometry.inner(weapon)
            face.fillType = Path.FillType.EVEN_ODD
            face.addCircle(0f,0f,inner,Path.Direction.CW)
            fill.color = body
            fill.alpha = alpha
            canvas.drawPath(face,fill)
            canvas.drawPath(face,border)
            canvas.save()
            canvas.clipPath(face)
            fill.color = facet
            fill.alpha = if (running) alpha else alpha*2/3
            oval.set(-outer,-outer,outer,outer)
            repeat(3) { i -> canvas.drawArc(oval, i*120f+12f, 35f, true, fill) }
            if (running) {
                val speed = activity.coerceIn(0f,1f)
                val edge = inner + (outer-inner)*.65f
                oval.set(-edge,-edge,edge,edge)
                border.color=facet
                border.alpha=(alpha*(.36f+speed*.28f)).toInt()
                border.strokeWidth=.57f+speed*.78f
                val sweep=if(weapon==RamWeapon.SAW) 6f+speed*37f else 10f+speed*20f
                repeat(3){i->canvas.drawArc(oval,i*120f+24f,sweep,false,border)}
            }
            if (weapon == RamWeapon.DOUBLE) {
                border.strokeWidth = 1.65f
                canvas.drawCircle(0f,0f,inner+(outer-inner)*.43f,border)
                border.color = facet
                border.alpha = alpha
                border.strokeWidth = .75f
                canvas.drawCircle(0f,0f,inner+(outer-inner)*.24f,border)
            }
            canvas.restore()
        } else {
            face.fillType = Path.FillType.WINDING
            highlight.rewind()
            highlight.moveTo(outer,0f)
            highlight.lineTo(RamGeometry.vertexX(weapon,1,outer,size),size)
            highlight.lineTo(RamGeometry.vertexX(weapon,2,outer,size),size*.64f)
            highlight.lineTo(RamGeometry.vertexX(weapon,3,outer,size),0f)
            highlight.close()
            repeat(weapon.heads) {
                fill.color = body
                fill.alpha = alpha
                canvas.drawPath(face,fill)
                fill.color = facet
                fill.alpha = (alpha*(.67f+.33f*activity.coerceIn(0f,1f))).toInt()
                canvas.drawPath(highlight,fill)
                canvas.drawPath(face,border)
                canvas.rotate(120f)
            }
        }
        canvas.restore()
    }
}
