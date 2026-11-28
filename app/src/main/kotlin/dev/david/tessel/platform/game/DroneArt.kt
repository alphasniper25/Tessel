package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.david.tessel.core.content.TankEvolution
import kotlin.math.PI
import kotlin.math.max

/** Small geometric aircraft with family silhouettes, visible rear engines
 * and a readable durability strip. Uses cached paints and paths. */
internal class DroneArt{
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val line=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeJoin=Paint.Join.ROUND}
    private val hull=Path();private val facet=Path()
    fun draw(c:Canvas,x:Float,y:Float,r:Float,a:Float,frame:TankEvolution,body:Int,accent:Int,ground:Int,health:Float,pulse:Float=0f){
        val save=c.save()
        c.translate(x,y);c.rotate(a*180f/PI.toFloat());c.scale(r,r)
        val broad=when(frame){TankEvolution.SWARM->.58f;TankEvolution.OVERSEER->.72f;TankEvolution.OVERLORD->.87f;else->.96f}
        val tip=if(frame==TankEvolution.SWARM)1.10f else .99f
        val engine=if(frame==TankEvolution.DREADNOUGHT)0xFFB5A2FF.toInt() else accent
        // Short engine trail, not a misleading projectile.
        fill.color=engine;fill.alpha=(85+100*pulse.coerceIn(0f,1f)).toInt()
        c.drawOval(-1.85f,-.21f,-.63f,.21f,fill)
        fill.alpha=255
        hull.reset();hull.moveTo(tip,0f);hull.lineTo(.18f,broad);hull.lineTo(-.62f,broad*.92f)
        hull.lineTo(-.46f,.28f);hull.lineTo(-.86f,0f);hull.lineTo(-.46f,-.28f);hull.lineTo(-.62f,-broad*.92f);hull.lineTo(.18f,-broad);hull.close()
        fill.color=body;c.drawPath(hull,fill)
        line.color=ground;line.alpha=255;line.strokeWidth=.11f;c.drawPath(hull,line)
        facet.reset();facet.moveTo(tip,0f);facet.lineTo(.18f,-broad);facet.lineTo(-.46f,-.28f);facet.lineTo(-.12f,0f);facet.close()
        fill.color=accent;fill.alpha=220;c.drawPath(facet,fill);fill.alpha=255
        line.color=accent;line.strokeWidth=.09f;c.drawPath(hull,line)
        fill.color=ground;c.drawOval(-.28f,-.22f,.33f,.22f,fill)
        fill.color=engine;c.drawOval(-.18f,-.12f,.25f,.12f,fill)
        if(frame==TankEvolution.MOTHERSHIP||frame==TankEvolution.DREADNOUGHT){
            line.color=engine;line.strokeWidth=.13f
            c.drawLine(-.48f,broad*.54f,.22f,broad*.54f,line)
            c.drawLine(-.48f,-broad*.54f,.22f,-broad*.54f,line)
        }
        if(pulse>0f){line.color=engine;line.alpha=(170*pulse.coerceIn(0f,1f)).toInt();line.strokeWidth=.10f;c.drawCircle(0f,0f,1.15f+(1f-pulse.coerceIn(0f,1f))*.42f,line);line.alpha=255}
        c.restoreToCount(save)
        if(health<.999f){
            val h=max(1f,r*.13f);fill.color=ground;fill.alpha=255;c.drawRoundRect(x-r,y+r+h,x+r,y+r+2*h,h*.5f,h*.5f,fill)
            fill.color=accent;c.drawRoundRect(x-r,y+r+h,x-r+2*r*health,y+r+2*h,h*.5f,h*.5f,fill)
        }
    }
}
