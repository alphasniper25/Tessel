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
    companion object{const val STANDARD_FLASH=-2}
    fun flash(c:Canvas,x:Float,y:Float,r:Float,alpha:Int){
        pen.color=0xffffd477.toInt();pen.alpha=alpha;pen.style=Paint.Style.FILL
        path.rewind();path.moveTo(x,y);path.lineTo(x+r*.26f,y-r*.27f);path.lineTo(x+r,y);path.lineTo(x+r*.26f,y+r*.27f);path.close()
        c.drawPath(path,pen)
    }
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private val colors=intArrayOf(0xffffbc60.toInt(),0xff83d6ff.toInt(),0xff75e3b9.toInt(),0xffd4acff.toInt())
    fun mount(c:Canvas,index:Int,x:Float,y:Float,r:Float,heading:Float){
        val item=Workshop.items.getOrNull(index)?:return
        c.save();c.translate(x,y);c.rotate(heading);c.scale(r,r)
        if(item.id<220){
            draw(c,index,-.43f,-.5f,.39f)
        }else{
            for(side in intArrayOfSides){
                c.save();c.scale(1f,side)
                pen.color=colors[item.palette];pen.style=Paint.Style.FILL
                when(item.id){
                    228->{c.drawRoundRect(-.34f,.65f,-.21f,1.11f,.05f,.05f,pen);c.drawOval(-.58f,.91f,.04f,1.20f,pen)}
                    229->{path.rewind();path.moveTo(-.92f,.62f);path.lineTo(.65f,.62f);path.lineTo(.91f,.83f);path.lineTo(.38f,1.07f);path.lineTo(-.84f,1.02f);path.close();c.drawPath(path,pen)
                        pen.color=0xff29343d.toInt();c.drawRoundRect(-.66f,.78f,.42f,.88f,.04f,.04f,pen)}
                    220->{c.drawRoundRect(-.65f,.65f,.54f,1.10f,.20f,.20f,pen)
                        pen.color=0xff26343b.toInt();c.drawRoundRect(-.41f,.77f,.31f,.96f,.07f,.07f,pen)}
                    221->{path.rewind();path.moveTo(.70f,0f);path.lineTo(1.13f,0f);path.lineTo(.79f,1.06f);path.lineTo(.51f,.79f);path.close();c.drawPath(path,pen)}
                    222->{path.rewind();path.moveTo(.03f,.63f);path.lineTo(-1.16f,1.18f);path.lineTo(-.77f,.46f);path.close();c.drawPath(path,pen)}
                }
                c.restore()
            }
        }
        c.restore()
    }
    private val intArrayOfSides=floatArrayOf(-1f,1f)
    fun mark(c:Canvas,index:Int,x:Float,y:Float,r:Float,heading:Float,alpha:Int){
        val item=Workshop.items.getOrNull(index)?:return
        c.save();c.translate(x,y);c.rotate(heading);c.scale(r,r)
        pen.color=colors[item.palette];pen.alpha=alpha.coerceIn(0,255);pen.style=Paint.Style.FILL
        for(side in intArrayOfSides){
            val y0=.52f*side
            when(item.variant){
                0->c.drawOval(-.53f,y0-.15f,.28f,y0+.15f,pen)
                1->c.drawRoundRect(-.74f,y0-.09f,.42f,y0+.09f,.09f,.09f,pen)
                else->c.drawRoundRect(-.19f,y0-.19f,.19f,y0+.19f,.06f,.06f,pen)
            }
        }
        if(item.id==223){pen.color=0xffffe2a2.toInt();pen.alpha=alpha/2;c.drawOval(-.30f,-.09f,.13f,.09f,pen)}
        c.restore()
    }
    fun draw(c:Canvas,index:Int,x:Float,y:Float,r:Float,phase:Float=0f,alpha:Int=220){
        val item=Workshop.items.getOrNull(index)?:return
        if(r<=0)return
        val v=item.variant
        pen.color=colors[item.palette];pen.alpha=alpha.coerceIn(0,255);pen.style=Paint.Style.STROKE;pen.strokeWidth=max(1f,r*.10f);pen.strokeCap=Paint.Cap.ROUND
        c.save();c.translate(x,y);c.scale(r,r);pen.strokeWidth=.095f;pen.strokeJoin=Paint.Join.ROUND
        if(item.pattern>0 && item.slot.ordinal<=2){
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
            FinishSlot.MUZZLE->{pen.style=Paint.Style.FILL
                if(item.id==226){
                    path.rewind();path.moveTo(-.12f,0f);path.lineTo(.35f,-.26f);path.lineTo(1.47f,0f);path.lineTo(.35f,.26f);path.close();c.drawPath(path,pen)
                    pen.color=0xffffedbb.toInt();pen.alpha=alpha;c.drawOval(.08f,-.075f,.87f,.075f,pen)
                }else if(item.id==227){
                    pen.style=Paint.Style.STROKE;pen.strokeWidth=.10f
                    for(i in 0..2){val at=.13f+i*.42f;val h=.34f-i*.07f;c.drawOval(at-.10f,-h,at+.10f,h,pen)}
                }else{
                c.drawOval(-.16f,-.16f,.16f,.16f,pen)
                for(i in 0..2+v){val angle=-42f+84f*i/(2+v);c.save();c.rotate(angle)
                    c.drawOval(.21f,-.07f,.96f,.07f,pen);c.restore()}
                }
            }
            FinishSlot.HIT->for(i in 0..2+v)c.drawArc(-.8f,-.8f,.8f,.8f,i*360f/(3+v)+phase*25,32f+v*5f,false,pen)
            FinishSlot.BREAK->{pen.style=Paint.Style.FILL
                for(i in 0..3+v){c.rotate(360f/(4+v));path.rewind();path.moveTo(.45f,-.13f);path.lineTo(.91f,.01f);path.lineTo(.55f,.18f);path.close();c.drawPath(path,pen)}
            }
            FinishSlot.DRONE->for(i in 0..1+v){val d=.3f+i*.18f;line(-d,-d,d,0f);line(d,0f,-d,d)}
        }
        c.restore()
    }
}

class CosmeticBursts{
    private val n=Cosmetics.maxDecorations
    private val xs=FloatArray(n);private val ys=FloatArray(n);private val kinds=IntArray(n){-1};private val ticks=IntArray(n)
    private val angles=FloatArray(n)
    private var next=0
    fun add(index:Int,x:Float,y:Float,tick:Int,heading:Float=0f){if(index<0 && index!=FinishArt.STANDARD_FLASH)return;val i=next;next=(i+1)%n;xs[i]=x;ys[i]=y;kinds[i]=index;ticks[i]=tick;angles[i]=heading}
    fun draw(canvas:Canvas,art:FinishArt,view:Viewport,tick:Int){
        for(i in 0 until n){if(kinds[i]==-1)continue
            val age=tick-ticks[i];if(age !in 0..18){kinds[i]=-1;continue}
            val x=view.screenX(xs[i]);val y=view.screenY(ys[i])
            canvas.save();canvas.rotate(angles[i],x,y)
            val muzzle=kinds[i]==FinishArt.STANDARD_FLASH || Workshop.items.getOrNull(kinds[i])?.slot==FinishSlot.MUZZLE
            if(muzzle){
                if(age<7){
                    val r=(12f-age*.9f)*view.scale
                    if(kinds[i]==FinishArt.STANDARD_FLASH)art.flash(canvas,x,y,r,240-age*27)
                    else art.draw(canvas,kinds[i],x,y,r,age/7f,250-age*25)
                }else kinds[i]=-1
            }else art.draw(canvas,kinds[i],x,y,(4f+age*.55f)*view.scale,age/18f,(190-age*9))
            canvas.restore()
        }
    }
}
