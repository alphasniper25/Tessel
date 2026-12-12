package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.equipment.ArsenalVisualVariant
import kotlin.math.*

/** Original TESSEL vector motifs, reused at menu and combat scale. All drawing objects are pooled. */
class FinishArt{
    companion object {
        const val STANDARD_FLASH = -2
        const val STANDARD_TREAD = -3
        const val STANDARD_HIT = -4
        const val MELEE_CONTACT = -5
        const val BEAM_CONTACT = -6
        const val INCOMING_CONTACT = -7
        const val DRONE_PULSE = -8
        const val HEAL_PULSE = -9
        const val SHIELD_PULSE = -10

        fun functionalContact(index: Int): Boolean = index in SHIELD_PULSE..MELEE_CONTACT
        const val FLASH_SCALE = .70f
        fun muzzleScale(tipWidth:Float) = (.28f + tipWidth*.65f).coerceIn(.35f,.92f)
        fun impactRadius(phase: Float) = 13f + 10f * phase
    }

    fun body(c: Canvas, finishes: IntArray, x: Float, y: Float, radius: Float, heading: Float, opacity: Int = 255) {
        c.save()
        c.rotate(heading, x, y)
        for (slot in FinishSlot.TRIM.ordinal..FinishSlot.SKIN.ordinal) {
            val index = finishes[slot]
            if (index >= 0) draw(c, index, x, y, radius, alpha=220*opacity/255)
        }
        c.restore()
        val charm = finishes[FinishSlot.CHARM.ordinal]
        if (charm >= 0) mount(c, charm, x, y, radius, heading, opacity)
    }

    /** Single stroke trailing a projectile. Its head is the projectile's actual position. */
    fun trailColor(index: Int, fallback: Int): Int {
        val item = Workshop.items.getOrNull(index) ?: return fallback
        return if (item.slot == FinishSlot.DRONE) swatch(item) else fallback
    }

    fun shotTrail(c: Canvas, index: Int, x: Float, y: Float, ux: Float, uy: Float, radius: Float) {
        val item = Workshop.items.getOrNull(index) ?: return
        if (item.slot != FinishSlot.DRONE) return
        val length = radius * (2.1f + .18f * item.variant + .12f * item.pattern)
        pen.color = swatch(item)
        pen.alpha = 155
        pen.style = Paint.Style.STROKE
        pen.strokeCap = Paint.Cap.ROUND
        pen.strokeWidth = radius * .62f
        c.drawLine(x - ux * length, y - uy * length, x, y, pen)
    }

    fun contact(c: Canvas, index: Int, x: Float, y: Float, size: Float, phase: Float, tint: Int) {
        pen.style = Paint.Style.STROKE
        pen.color = tint
        pen.alpha = (232f * (1f - phase)).toInt().coerceIn(0,255)
        pen.strokeWidth = (size * .14f).coerceAtLeast(.65f)
        val span = size * (.6f + .38f * phase)
        when (index) {
            MELEE_CONTACT -> {
                c.drawLine(x - span * .9f,y + span * .48f,x + span * .2f,y - span * .55f,pen)
                c.drawLine(x - span * .2f,y + span * .63f,x + span * .88f,y - span * .4f,pen)
            }
            BEAM_CONTACT -> c.drawLine(x - span * .3f,y + span,x + span * .3f,y - span,pen)
            INCOMING_CONTACT -> {
                c.drawLine(x - span,y,x + span,y,pen)
                c.drawLine(x,y - span,x,y + span,pen)
            }
            DRONE_PULSE -> {
                c.drawArc(x-span,y-span,x+span,y+span,-75f,120f,false,pen)
                c.drawArc(x-span,y-span,x+span,y+span,105f,120f,false,pen)
            }
            HEAL_PULSE -> {
                val rise = size*(.4f+phase)
                c.drawLine(x-span*.63f,y-rise,x+span*.63f,y-rise,pen)
                c.drawLine(x,y-rise-span*.63f,x,y-rise+span*.63f,pen)
            }
            SHIELD_PULSE -> {
                val ring=span*2.7f
                c.drawArc(x-ring,y-ring,x+ring,y+ring,195f,150f,false,pen)
                c.drawArc(x-ring,y-ring,x+ring,y+ring,15f,150f,false,pen)
            }
        }
        pen.style = Paint.Style.FILL
    }

    fun impact(c: Canvas, index: Int, x: Float, y: Float, r: Float, phase: Float, alpha: Int, tint: Int = 0) {
        if (index != STANDARD_HIT) {
            draw(c, index, x, y, r, phase, alpha, tint = tint)
            return
        }
        pen.color = 0xffffe7ad.toInt()
        pen.alpha = alpha
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = max(1f, r * .12f)
        val reach = r * (.58f + .38f * phase)
        for (i in 0 until 4) {
            c.drawArc(x-reach, y-reach, x+reach, y+reach, i*90f-22f, 44f, false, pen)
        }
    }
    fun flash(c:Canvas,x:Float,y:Float,r:Float,alpha:Int){
        pen.color=0xffffd477.toInt();pen.alpha=alpha;pen.style=Paint.Style.FILL
        path.rewind();path.moveTo(x,y);path.lineTo(x+r*.26f,y-r*.27f);path.lineTo(x+r,y);path.lineTo(x+r*.26f,y+r*.27f);path.close()
        c.drawPath(path,pen)
    }
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private val colors=intArrayOf(0xffffbc60.toInt(),0xff83d6ff.toInt(),0xff75e3b9.toInt(),0xffd4acff.toInt())
    private fun swatch(item:dev.david.tessel.core.content.Finish)=Workshop.tint(item,
        if(item.templateId>=230)Workshop.paintColors[item.palette] else colors[item.palette])
    fun mount(c:Canvas,index:Int,x:Float,y:Float,r:Float,heading:Float,opacity:Int=255){
        val item=Workshop.items.getOrNull(index)?:return
        fun color(argb:Int){ pen.color=argb; pen.alpha=opacity }
        c.save();c.translate(x,y);c.rotate(heading);c.scale(r,r)
        if(item.templateId in 270..289){
            val n=item.pattern
            for(side in intArrayOfSides){
                c.save();c.scale(1f,side)
                color(swatch(item));pen.style=Paint.Style.FILL
                for(i in 0 until n){
                    val offset=(i-(n-1)*.5f)*.38f
                    c.save();c.translate(offset,.75f)
                    when(item.variant){
                        0->c.drawRoundRect(-.14f,-.09f,.14f,.22f,.04f,.04f,pen)
                        1->{path.rewind();path.moveTo(-.20f,.30f);path.lineTo(.18f,0f);path.lineTo(-.10f,-.09f);path.close();c.drawPath(path,pen)}
                        2->{pen.strokeWidth=.045f;c.drawLine(0f,0f,-.13f,.32f,pen);c.drawCircle(-.13f,.32f,.09f,pen)}
                        3->{c.drawRect(-.08f,0f,.08f,.30f,pen);c.drawOval(-.16f,.24f,.16f,.37f,pen)}
                        else->{c.drawOval(-.18f,-.10f,.18f,.24f,pen);color(0xff203344.toInt());c.drawCircle(0f,.10f,.065f,pen);color(swatch(item))}
                    };c.restore()
                };c.restore()
            }
        }else if(item.templateId<220){
            draw(c,index,-.43f,-.5f,.39f,alpha=220*opacity/255)
        }else{
            for(side in intArrayOfSides){
                c.save();c.scale(1f,side)
                color(swatch(item));pen.style=Paint.Style.FILL
                when(item.templateId){
                    228->{c.drawRoundRect(-.34f,.65f,-.21f,1.11f,.05f,.05f,pen);c.drawOval(-.58f,.91f,.04f,1.20f,pen)}
                    229->{path.rewind();path.moveTo(-.92f,.62f);path.lineTo(.65f,.62f);path.lineTo(.91f,.83f);path.lineTo(.38f,1.07f);path.lineTo(-.84f,1.02f);path.close();c.drawPath(path,pen)
                        color(0xff29343d.toInt());c.drawRoundRect(-.66f,.78f,.42f,.88f,.04f,.04f,pen)}
                    220->{c.drawRoundRect(-.65f,.65f,.54f,1.10f,.20f,.20f,pen)
                        color(0xff26343b.toInt());c.drawRoundRect(-.41f,.77f,.31f,.96f,.07f,.07f,pen)}
                    221->{path.rewind();path.moveTo(.70f,0f);path.lineTo(1.13f,0f);path.lineTo(.79f,1.06f);path.lineTo(.51f,.79f);path.close();c.drawPath(path,pen)}
                    222->{path.rewind();path.moveTo(.03f,.63f);path.lineTo(-1.16f,1.18f);path.lineTo(-.77f,.46f);path.close();c.drawPath(path,pen)}
                }
                c.restore()
            }
        }
        c.restore()
    }
    private val intArrayOfSides=floatArrayOf(-1f,1f)
    fun mark(c:Canvas,index:Int,x:Float,y:Float,r:Float,heading:Float,alpha:Int,lateral:Float=.69f,tint:Int=0,
             arsenalVariant:ArsenalVisualVariant?=null){
        val item=Workshop.items.getOrNull(index)
        c.save();c.translate(x,y);c.rotate(heading);c.scale(r,r)
        pen.color = if (tint != 0) tint else if (index == STANDARD_TREAD) 0xff859098.toInt() else item?.let(::swatch) ?: colors[0]
        pen.alpha=if(index==STANDARD_TREAD)alpha/2 else alpha.coerceIn(0,255)
        pen.style=Paint.Style.FILL
        for(side in intArrayOfSides){
            val rail=lateral*side
            when (arsenalVariant) {
                ArsenalVisualVariant.WAKE_ENERGY -> {
                    pen.strokeWidth = .045f
                    c.drawLine(-.50f, rail + side * .06f, -.11f, rail - side * .07f, pen)
                    c.drawLine(-.11f, rail - side * .07f, .29f, rail, pen)
                }
                ArsenalVisualVariant.WAKE_PARTICLES -> {
                    path.rewind()
                    path.moveTo(.23f,rail)
                    path.lineTo(-.21f,rail-.091f)
                    path.lineTo(-.49f,rail)
                    path.lineTo(-.21f,rail+.091f)
                    path.close()
                    c.drawPath(path, pen)
                }
                ArsenalVisualVariant.WAKE_STREAKS -> {
                    pen.strokeWidth = .064f
                    c.drawLine(-.21f, rail - .079f, .24f, rail - .079f, pen)
                    c.drawLine(-.48f, rail + .079f, -.032f, rail + .079f, pen)
                }
                else -> when(item?.variant){
                    0->c.drawOval(-.42f,rail-.13f,.23f,rail+.13f,pen)
                    1->c.drawRoundRect(-.52f,rail-.08f,.28f,rail+.08f,.07f,.07f,pen)
                    else->c.drawRoundRect(-.10f,rail-.19f,.10f,rail+.19f,.035f,.035f,pen)
                }
            }
        }
        c.restore()
    }
    fun draw(c:Canvas,index:Int,x:Float,y:Float,r:Float,phase:Float=0f,alpha:Int=220,tint:Int=0){
        val item=Workshop.items.getOrNull(index)?:return
        if(r<=0)return
        val v=item.variant
        pen.color=if(tint!=0)tint else swatch(item);pen.alpha=alpha.coerceIn(0,255);pen.style=Paint.Style.STROKE;pen.strokeWidth=max(1f,r*.10f);pen.strokeCap=Paint.Cap.ROUND
        c.save();c.translate(x,y);c.scale(r,r);pen.strokeWidth=.095f;pen.strokeJoin=Paint.Join.ROUND
        if(item.templateId>=230){
            val count=item.pattern
            when(item.slot){
                FinishSlot.MUZZLE->{
                    c.scale(1f-.45f*phase,1f-.30f*phase)
                    pen.strokeWidth=.09f
                    for(i in 0 until count){
                        val t=(i+1f)/count
                        val y=(i-(count-1)*.5f)*.19f
                        when(item.variant){
                            0->{pen.style=Paint.Style.FILL;c.drawOval(0f,y-.075f,1.30f-.35f*kotlin.math.abs(y),y+.075f,pen)}
                            1->{c.drawLine(0f,0f,.82f+t*.3f,.14f+t*.24f,pen);c.drawLine(0f,0f,.82f+t*.3f,-.14f-t*.24f,pen)}
                            2->{val x=.1f+t*.90f;val h=.42f-.18f*t;c.drawOval(x-.10f,-h,x+.10f,h,pen)}
                            3->{pen.style=Paint.Style.FILL;path.rewind();path.moveTo(0f,y-.1f);path.lineTo(1.5f-.25f*kotlin.math.abs(y),y*1.6f);path.lineTo(0f,y+.1f);path.close();c.drawPath(path,pen)}
                            else->{val h=.17f+t*.14f;c.drawArc(.04f,-h,1.35f,h,-78f,156f,false,pen)}
                        }
                    }
                }
                FinishSlot.HIT,FinishSlot.SKIN->{
                    val impact=item.slot==FinishSlot.HIT
                    val radius=if(impact).50f+phase*.47f else .68f
                    val arms=2+count
                    pen.strokeWidth=if(impact).11f else .085f
                    repeat(arms){
                        c.rotate(360f/arms)
                        when(item.variant){
                            0->c.drawArc(-radius,-radius,radius,radius,-60f/arms,120f/arms,false,pen)
                            1->{c.drawLine(radius*.42f,-.12f,radius,.14f,pen);c.drawLine(radius,.14f,radius*.73f,.24f,pen)}
                            2->c.drawCircle(radius,0f,.12f,pen)
                            3->c.drawRoundRect(radius*.4f,-.12f,radius,.12f,.06f,.06f,pen)
                            else->{c.drawLine(radius*.31f,0f,radius,0f,pen);c.drawLine(radius*.73f,-.12f,radius*.73f,.12f,pen)}
                        }
                    }
                }
                else->Unit
            }
            c.restore();return
        }
        if(item.pattern>0 && item.slot.ordinal<=2){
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
            FinishSlot.PAINT->Unit
            FinishSlot.TRIM->for(i in 0..3){c.drawArc(-.89f,-.89f,.89f,.89f,i*90f-(15f+v*5f),30f+v*10f,false,pen)}
            FinishSlot.SKIN->when(v){
                0->for(i in 0..1){
                    val offset=(i-.5f)*.38f
                    line(offset-.24f,-.42f,offset+.12f,0f)
                    line(offset+.12f,0f,offset-.24f,.42f)
                }
                1->for(side in intArrayOfSides)line(-.53f,side*.21f,.53f,side*.21f)
                else->for(side in intArrayOfSides){
                    line(-.54f,side*.31f,-.10f,side*.31f)
                    line(-.10f,side*.31f,.07f,side*.14f)
                    line(.07f,side*.14f,.54f,side*.14f)
                }
            }
            FinishSlot.CHARM->{c.rotate(phase*35);val n=3+v;path.rewind();for(i in 0 until 2*n){val a=i*Math.PI/n;val d=if(i%2==0).82f else .33f;val xx=cos(a).toFloat()*d;val yy=sin(a).toFloat()*d;if(i==0)path.moveTo(xx,yy)else path.lineTo(xx,yy)};path.close();c.drawPath(path,pen)}
            FinishSlot.TRAIL->for(i in 0..2){val a=(i-1)*.23f;line(-.12f,a,-.95f+v*.13f,-a+v*.07f)}
            FinishSlot.MUZZLE->{
                val reach=(1f-phase.coerceIn(0f,1f)*.60f)
                c.scale(reach,reach)
                if(item.templateId==227){
                    pen.style=Paint.Style.STROKE;pen.strokeWidth=.12f
                    for(i in 0..1){val at=.32f+i*.54f;val h=.34f-i*.11f;c.drawOval(at-.13f,-h,at+.13f,h,pen)}
                }else{
                    pen.style=Paint.Style.FILL
                    val length=if(item.templateId==226)1.55f else 1.02f+v*.16f
                    path.rewind();path.moveTo(0f,-.09f);path.lineTo(.19f,-.32f);path.lineTo(.43f,-.14f)
                    path.lineTo(length,0f);path.lineTo(.43f,.14f);path.lineTo(.19f,.32f);path.lineTo(0f,.09f);path.close()
                    c.drawPath(path,pen)
                    if(v==1)for(side in intArrayOfSides)c.drawLine(.10f,0f,.63f,.41f*side,pen)
                }
                pen.style=Paint.Style.FILL;pen.color=0xfffff4d0.toInt();pen.alpha=alpha.coerceIn(0,255)
                c.drawOval(-.04f,-.085f,.61f,.085f,pen)
            }
            FinishSlot.HIT->for(i in 0..2+v)c.drawArc(-.8f,-.8f,.8f,.8f,i*360f/(3+v)+phase*25,32f+v*5f,false,pen)
            FinishSlot.BREAK->{pen.style=Paint.Style.FILL
                for(i in 0..3+v){c.rotate(360f/(4+v));path.rewind();path.moveTo(.45f,-.13f);path.lineTo(.91f,.01f);path.lineTo(.55f,.18f);path.close();c.drawPath(path,pen)}
            }
            FinishSlot.DRONE->shotTrail(c,index,0f,0f,1f,0f,.26f)
        }
        c.restore()
    }
}

class CosmeticBursts{
    private val n=Cosmetics.maxDecorations
    private val xs=FloatArray(n);private val ys=FloatArray(n);private val kinds=IntArray(n){-1};private val ticks=IntArray(n)
    private val angles=FloatArray(n)
    private val tints=IntArray(n)
    private val mounted=BooleanArray(n)
    private val widths=FloatArray(n){1f}
    private var next=0
    private var active=0
    internal fun clear() {
        kinds.fill(-1)
        next = 0
        active = 0
    }
    fun add(index: Int, x: Float, y: Float, tick: Int, heading: Float = 0f, tint: Int = 0) {
        if (index < 0 && index != FinishArt.STANDARD_FLASH && index != FinishArt.STANDARD_HIT &&
            !FinishArt.functionalContact(index)) return
        val i = next
        next = (i + 1) % n
        if (kinds[i] == -1) active++
        xs[i] = x
        ys[i] = y
        mounted[i] = false
        widths[i] = 1f
        kinds[i] = index
        ticks[i] = tick
        angles[i] = heading
        tints[i] = tint
    }
    fun barrel(index:Int,m:dev.david.tessel.core.content.BarrelMount,tick:Int,tint:Int=0){
        val i=next
        add(index,m.tipX,m.tipY,tick,Math.toDegrees(m.angle.toDouble()).toFloat(),tint)
        mounted[i]=true;widths[i]=FinishArt.muzzleScale(m.tipWidth)
    }
    fun draw(canvas:Canvas,art:FinishArt,view:Viewport,tick:Int,tankX:Float=0f,tankY:Float=0f,aimX:Float=1f,aimY:Float=0f){

        if(active==0)return
        for(i in 0 until n){if(kinds[i]==-1)continue
            val age=tick-ticks[i];if(age !in 0..18){kinds[i]=-1;active--;continue}
            val barrel=mounted[i]
            val rTank=dev.david.tessel.core.content.Balance.PLAYER_RADIUS
            val x=view.screenX(if(barrel)tankX+(xs[i]*aimX-ys[i]*aimY)*rTank else xs[i])
            val y=view.screenY(if(barrel)tankY+(xs[i]*aimY+ys[i]*aimX)*rTank else ys[i])
            val heading=if(barrel)Math.toDegrees(atan2(aimY,aimX).toDouble()).toFloat() else 0f
            canvas.save();canvas.rotate(heading+angles[i],x,y)
            val muzzle=kinds[i]==FinishArt.STANDARD_FLASH || Workshop.items.getOrNull(kinds[i])?.slot==FinishSlot.MUZZLE
            if (FinishArt.functionalContact(kinds[i])) {
                if (age < 11) art.contact(canvas,kinds[i],x,y,7.5f*view.scale,age/11f,tints[i])
                else { kinds[i] = -1; active-- }
            } else if(muzzle){
                if(age<5){
                    val r=(12f-age*1.3f)*view.scale*widths[i]*FinishArt.FLASH_SCALE
                    if(kinds[i]==FinishArt.STANDARD_FLASH)art.flash(canvas,x,y,r,240-age*27)
                    else art.draw(canvas,kinds[i],x,y,r,age/5f,250-age*36,tint=tints[i])
                }else {kinds[i]=-1;active--}
            }else if(Workshop.items.getOrNull(kinds[i])?.slot==FinishSlot.DRONE){
                if(age<5)art.shotTrail(canvas,kinds[i],x+age*view.scale,y,1f,0f,(2.3f-age*.25f)*view.scale)
                else {kinds[i]=-1;active--}
            }else if(kinds[i]==FinishArt.STANDARD_HIT || Workshop.items.getOrNull(kinds[i])?.slot==FinishSlot.HIT){
                val phase=age/18f
                art.impact(canvas,kinds[i],x,y,FinishArt.impactRadius(phase)*view.scale,phase,245-age*11,tint=tints[i])
            }else art.draw(canvas,kinds[i],x,y,(4f+age*.55f)*view.scale,age/18f,(190-age*9))
            canvas.restore()
        }
    }
}
