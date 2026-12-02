package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.design.mix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.max

/** Miniature tank-like triangular drones, shared by live and preview rendering.
 * Cached paints/paths; no objects allocated per drone. Geometry is visual only:
 * the supplied simulation radius, heading, health and pulse are unchanged. */
internal class DroneArt{
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val line=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        style=Paint.Style.STROKE;strokeJoin=Paint.Join.ROUND;strokeCap=Paint.Cap.ROUND
    }
    private val hull=Path()
    private val facet=Path()
    private val trim=Path()
    fun draw(c:Canvas,x:Float,y:Float,r:Float,a:Float,frame:TankEvolution,body:Int,accent:Int,ground:Int,health:Float,pulse:Float=0f){
        if(!r.isFinite()||r<=0f)return
        if(frame==TankEvolution.MOTHERSHIP){
            // The fleet may have 768 visible scouts. Two reusable triangles per unit.
            val dx=cos(a)*r;val dy=sin(a)*r
            val rearX=x-dx*.55f;val rearY=y-dy*.55f
            hull.rewind();hull.moveTo(x+dx,y+dy)
            hull.lineTo(rearX-dy*.82f,rearY+dx*.82f);hull.lineTo(rearX+dy*.82f,rearY-dx*.82f);hull.close()
            fill.color=body;c.drawPath(hull,fill)
            facet.rewind();facet.moveTo(x+dx,y+dy);facet.lineTo(rearX,rearY)
            facet.lineTo(rearX+dy*.82f,rearY-dx*.82f);facet.close()
            fill.color=if(pulse>.5f)0xFFF9E494.toInt() else accent;c.drawPath(facet,fill)
            return
        }
        val save=c.save()
        val flash=pulse.coerceIn(0f,1f)
        c.translate(x,y);c.rotate(a*180f/PI.toFloat());c.scale(r,r)
        // Each type is a recognizable triangle. Rear corners fit within the
        // physical radius rather than adding oversized wings or lobes.
        val rear=when(frame){
            TankEvolution.SWARM->-.48f
            TankEvolution.OVERSEER->-.51f
            TankEvolution.OVERLORD->-.54f
            else->-.55f
        }
        val half=when(frame){
            TankEvolution.SWARM->.65f
            TankEvolution.OVERSEER->.75f
            TankEvolution.OVERLORD->.80f
            else->.83f
        }
        val tip=if(frame==TankEvolution.SWARM).99f else .97f
        val elite=frame==TankEvolution.DREADNOUGHT
        val heavy=elite||frame==TankEvolution.MOTHERSHIP
        val energy=if(elite)mix(accent,0xFFB5A2FF.toInt(),.40f) else accent

        // Two short, quiet exhaust marks behind the flat rear of the craft.
        // They are not a second hull or a projectile.
        line.color=energy;line.alpha=(90+110*flash).toInt()
        line.strokeWidth=.13f
        val exhaust=half*.36f
        val trail=rear-.24f-.25f*flash
        c.drawLine(rear-.035f,-exhaust,trail,-exhaust,line)
        c.drawLine(rear-.035f,exhaust,trail,exhaust,line)

        hull.reset()
        hull.moveTo(tip,0f)
        hull.lineTo(rear,half)
        hull.lineTo(rear,-half)
        hull.close()
        fill.color=body;fill.alpha=255;c.drawPath(hull,fill)

        // Faceted armor, following the same two-tone language as TankArt.
        // Exactly three outer corners; all details sit inside the silhouette.
        facet.reset()
        facet.moveTo(tip,0f);facet.lineTo(rear,-half);facet.lineTo(-.11f,0f);facet.close()
        fill.color=accent;fill.alpha=255;c.drawPath(facet,fill)
        facet.reset()
        facet.moveTo(rear,-half);facet.lineTo(rear,half);facet.lineTo(-.11f,0f);facet.close()
        fill.color=mix(body,ground,.18f);c.drawPath(facet,fill)

        line.color=ground;line.alpha=255;line.strokeWidth=.085f;c.drawPath(hull,line)
        line.color=accent;line.strokeWidth=.045f;c.drawPath(hull,line)

        // Small circular turret/core makes the drone read as a tiny tank.
        // Keep the triangle dominant, particularly at combat scale.
        val core=if(heavy).215f else .18f
        fill.color=ground;c.drawCircle(-.09f,0f,core,fill)
        fill.color=energy;c.drawCircle(-.09f,0f,core*.62f,fill)
        fill.color=mix(energy,0xFFFFFFFF.toInt(),.35f)
        c.drawCircle(-.13f,-.045f,core*.20f,fill)

        // A short nose seam and inset heavy trim add character without
        // changing the triangle's outer dimensions.
        if(r>=8f){
            line.color=ground;line.alpha=220;line.strokeWidth=.065f
            c.drawLine(.33f,0f,.65f,0f,line)
        }
        if(heavy){
            trim.reset()
            trim.moveTo(.70f,0f)
            trim.lineTo(rear+.10f,half*.74f)
            trim.lineTo(rear+.10f,-half*.74f)
            trim.close()
            line.color=energy;line.alpha=if(elite)230 else 170;line.strokeWidth=.055f
            c.drawPath(trim,line)
        }
        if(flash>0f){
            line.color=energy;line.alpha=(170*flash).toInt();line.strokeWidth=.10f
            c.drawCircle(0f,0f,1.15f+(1f-flash)*.42f,line)
        }
        line.alpha=255
        c.restoreToCount(save)
        // Health stays horizontal in world/screen space, independent of aim.
        val hp=health.coerceIn(0f,1f)
        if(hp<.999f){
            val h=max(1f,r*.13f)
            fill.color=ground;fill.alpha=255
            c.drawRoundRect(x-r,y+r+h,x+r,y+r+2*h,h*.5f,h*.5f,fill)
            if(hp>0f){
                fill.color=accent
                c.drawRoundRect(x-r,y+r+h,x-r+2*r*hp,y+r+2*h,h*.5f,h*.5f,fill)
            }
        }
        fill.alpha=255
    }
}
