package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.Workshop
import kotlin.math.*

/** Original TESSEL vector motifs, reused at menu and combat scale. All drawing objects are pooled. */
class FinishArt{
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private val colors=intArrayOf(0xffffbc60.toInt(),0xff83d6ff.toInt(),0xff75e3b9.toInt(),0xffd4acff.toInt())
    fun draw(c:Canvas,index:Int,x:Float,y:Float,r:Float,phase:Float=0f,alpha:Int=220){
        val item=Workshop.items.getOrNull(index)?:return
        if(r<=0)return
        val v=item.variant
        pen.color=colors[item.palette];pen.alpha=alpha.coerceIn(0,255);pen.style=Paint.Style.STROKE;pen.strokeWidth=max(1f,r*.10f);pen.strokeCap=Paint.Cap.ROUND
        c.save();c.translate(x,y);c.scale(r,r);pen.strokeWidth=.095f
        if(item.pattern>0){
            c.rotate((item.pattern-1)*11f)
            pen.strokeWidth=.065f
            for(i in 0..item.pattern){
                val angle=(i*2*Math.PI/(item.pattern+1))
                val ax=.57f*cos(angle).toFloat();val ay=.57f*sin(angle).toFloat()
                if(v==0)c.drawCircle(ax,ay,.09f,pen)
                else if(v==1)c.drawRect(ax-.07f,ay-.07f,ax+.07f,ay+.07f,pen)
                else c.drawLine(ax,ay,ax*1.35f,ay*1.35f,pen)
            }
        }
        fun line(a:Float,b:Float,d:Float,e:Float)=c.drawLine(a,b,d,e,pen)
        when(item.slot){
            FinishSlot.TRIM->for(i in 0..3){c.drawArc(-.89f,-.89f,.89f,.89f,i*90f+v*9f,30f+v*10f,false,pen)}
            FinishSlot.SKIN->for(i in 0..v+1){val y0=-.45f+i*.28f;line(-.57f,y0,.02f,y0+.22f);line(.02f,y0+.22f,.54f,y0-.06f)}
            FinishSlot.CHARM->{c.rotate(phase*35);val n=3+v;path.rewind();for(i in 0 until 2*n){val a=i*Math.PI/n;val d=if(i%2==0).82f else .33f;val xx=cos(a).toFloat()*d;val yy=sin(a).toFloat()*d;if(i==0)path.moveTo(xx,yy)else path.lineTo(xx,yy)};path.close();c.drawPath(path,pen)}
            FinishSlot.TRAIL->for(i in 0..2){val a=(i-1)*.23f;line(-.12f,a,-.95f+v*.13f,-a+v*.07f)}
            FinishSlot.MUZZLE->for(i in 0..2+v){val a=(-.75f+1.5f*i/(2+v));line(.12f,0f,cos(a),sin(a)*.8f)}
            FinishSlot.HIT->for(i in 0..2+v)c.drawArc(-.8f,-.8f,.8f,.8f,i*360f/(3+v)+phase*25,32f+v*5f,false,pen)
            FinishSlot.BREAK->for(i in 0..3+v){c.rotate(360f/(4+v));line(.32f,-.11f,.8f,.03f);line(.8f,.03f,.54f,.17f)}
            FinishSlot.DRONE->for(i in 0..1+v){val d=.3f+i*.18f;line(-d,-d,d,0f);line(d,0f,-d,d)}
        }
        c.restore()
    }
}

class CosmeticBursts{
    private val n=Cosmetics.maxDecorations
    private val xs=FloatArray(n);private val ys=FloatArray(n);private val kinds=IntArray(n){-1};private val ticks=IntArray(n)
    private var next=0
    fun add(index:Int,x:Float,y:Float,tick:Int){if(index<0)return;val i=next;next=(i+1)%n;xs[i]=x;ys[i]=y;kinds[i]=index;ticks[i]=tick}
    fun draw(canvas:Canvas,art:FinishArt,view:Viewport,tick:Int){
        for(i in 0 until n){if(kinds[i]<0)continue
            val age=tick-ticks[i];if(age !in 0..18){kinds[i]=-1;continue}
            art.draw(canvas,kinds[i],view.screenX(xs[i]),view.screenY(ys[i]),(4f+age*.55f)*view.scale,age/18f,(190-age*9))
        }
    }
}
