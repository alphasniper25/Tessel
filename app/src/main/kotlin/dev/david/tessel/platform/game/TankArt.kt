package dev.david.tessel.platform.game

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.GarageCatalog
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.HullVisual
import dev.david.tessel.core.content.SkinVisual
import kotlin.math.*

/** Shared, allocation-free geometry for the garage preview and game. Radius is visual only. */
class TankArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val oval = RectF()
    private val SIDES=floatArrayOf(-1f,1f)
    private val hull = Path()
    private val facetPath = Path()
    private val barrelPath = Path()
    private val gearArt = ArsenalGearArt()
    private val cosmeticFacets = IntArray(GarageCatalog.items.size) { i -> dev.david.tessel.design.mix(GarageCatalog.items[i].color, 0xFFFFFFFF.toInt(), .25f) }
    private val roundX = floatArrayOf(1f, -.5f, -.5f)
    private val roundY = floatArrayOf(0f, .8660254f, -.8660254f)
    private val vertices = HullVisual.entries.map { shape ->
        val n = if (shape == HullVisual.HEXAGON) 6 else 4
        val start = if (shape == HullVisual.SQUARE) PI/4 else -PI/2
        FloatArray(n*2) { i -> val a=start+(i/2)*2*PI/n; if(i%2==0) cos(a).toFloat() else sin(a).toFloat() }
    }
    fun draw(c: Canvas, x: Float, y: Float, r: Float, ax: Float, ay: Float, character: CharacterDef, look: TankLook, defaultBody: Int, defaultFacet: Int, ground: Int, hurt: Boolean = false, alpha: Int = 255, evolution: TankEvolution = TankEvolution.BASIC, shieldCooldown: Int = 0, barrelCount:Int=evolution.barrels,projectileRadius:Float=TankWeaponGeometry.baseRadius(evolution),hullHeading:Float?=null,paintOverride:Int?=null,overlaySkin:Boolean=false, gear: ArsenalGearAppearance = ArsenalGearAppearance.EMPTY, ramHeadRadius: Float = gear.ramRadius(evolution)) {
        val savedPaint = GarageCatalog.items.getOrNull(look.paint)?.color ?: 0
        val equipmentBody = gear.body
        // An equipped Body supplies its palette in previews and combat. Older paint
        // choices remain available when there is no equipped Body.
        val paint = equipmentBody?.color ?: paintOverride ?: savedPaint
        val body = if (paint == 0 || hurt) defaultBody else paint
        val facet = when {
            paint == 0 || hurt -> defaultFacet
            equipmentBody != null || paintOverride != null -> dev.david.tessel.design.mix(paint, -1, .25f)
            else -> cosmeticFacets[look.paint]
        }
        val bodySuppliesPaint = equipmentBody != null
        val weaponBody = if (bodySuppliesPaint) defaultBody else body
        val weaponFacet = if (bodySuppliesPaint) defaultFacet else facet
        line.color = weaponBody; line.alpha = alpha; line.strokeCap = Paint.Cap.ROUND; line.strokeWidth = r * .5f
        // Normalize the aim once; all positions are derived from the same
        // physical mount as the shot simulation, with flat muzzle faces.
        val aimLen=hypot(ax,ay)
        val ux=if(aimLen>.0001f)ax/aimLen else 1f
        val uy=if(aimLen>.0001f)ay/aimLen else 0f
        val heading = hullHeading ?: Math.toDegrees(atan2(uy, ux).toDouble()).toFloat()
        val shape = GarageCatalog.hull(look, character)
        val gearMounts = if (gear === ArsenalGearAppearance.EMPTY) null else ArsenalGearMounts.hull(evolution, shape, equipmentBody?.shape)
        val weaponGear = gearMounts != null && ArsenalGearMounts.hasProjectileMounts(evolution)
        val fittedTracks = equipmentBody?.shape?.legacy == false
        if (gearMounts != null && !fittedTracks) gearArt.drawTracks(c, x, y, r, heading, gearMounts, gear, alpha)
        val mounts=TankWeaponGeometry.mounts(evolution,barrelCount,projectileRadius)
        val turret=GarageCatalog.items[look.turret]
        if(TankWeaponGeometry.usesYoke(evolution)&&mounts.size>1){
            // A rigid transverse weapon carrier is a child of the rotating hull.
            // Every root is attached even when a large caliber widens the turret.
            val left=mounts.first();val right=mounts.last()
            val lx=x+(ux*left.rootX-uy*left.rootY)*r;val ly=y+(uy*left.rootX+ux*left.rootY)*r
            val rx=x+(ux*right.rootX-uy*right.rootY)*r;val ry=y+(uy*right.rootX+ux*right.rootY)*r
            line.color=weaponBody;line.alpha=alpha;line.strokeCap=Paint.Cap.ROUND
            line.strokeWidth=max(.38f,mounts.maxOf{it.width}*.68f)*r
            c.drawLine(lx,ly,rx,ry,line)
            line.color=weaponFacet;line.strokeWidth=r*.11f;c.drawLine(lx,ly,rx,ry,line)
        }
        for(k in mounts.indices){
            val m=mounts[k]
            val dx=m.directionX(ux,uy);val dy=m.directionY(ux,uy)
            val bx = x + ArsenalGearMounts.rotateX(m.rootX, m.rootY, ux, uy) * r
            val by = y + ArsenalGearMounts.rotateY(m.rootX, m.rootY, ux, uy) * r
            val tx=x+m.muzzleX(ux,uy)*r;val ty=y+m.muzzleY(ux,uy)*r
            val w0=m.width*r*.5f;val w1=m.tipWidth*r*.5f
            barrelPath.reset()
            barrelPath.moveTo(bx-dy*w0,by+dx*w0)
            barrelPath.lineTo(tx-dy*w1,ty+dx*w1)
            barrelPath.lineTo(tx+dy*w1,ty-dx*w1)
            barrelPath.lineTo(bx+dy*w0,by-dx*w0)
            barrelPath.close()
            fill.color=weaponBody;fill.alpha=alpha;c.drawPath(barrelPath,fill)
            line.color=ground;line.alpha=alpha;line.strokeCap=Paint.Cap.BUTT;line.strokeWidth=r*.055f
            c.drawPath(barrelPath,line)
            // Dark muzzle slot sits just inside the physical endpoint.
            val ix=tx-dx*r*.06f;val iy=ty-dy*r*.06f
            c.drawLine(ix-dy*w1*.75f,iy+dx*w1*.75f,ix+dy*w1*.75f,iy-dx*w1*.75f,line)
            if(evolution==TankEvolution.BASIC&&look.turret!=4){
                // Owned turret cosmetics change the sleeve detail only, not
                // the firing position or number of effective barrels.
                val t=(turret.barrelLength/1.65f).coerceIn(.50f,1f)
                line.color=weaponFacet;line.alpha=alpha;line.strokeWidth=r*.085f
                val sx=tx-dx*r*(.12f+.20f*t);val sy=ty-dy*r*(.12f+.20f*t)
                c.drawLine(sx-dy*w1*.78f,sy+dx*w1*.78f,sx+dy*w1*.78f,sy-dx*w1*.78f,line)
                if(turret.barrels>1){
                    line.strokeWidth=r*.045f
                    c.drawLine(sx-dx*r*.12f,sy-dy*r*.12f,tx-dx*r*.12f,ty-dy*r*.12f,line)
                }
            }
            if (weaponGear) gearArt.drawMuzzle(c, tx, ty, dx, dy, r, m, gear, alpha)
        }
        if (evolution.melee) {
            val worldToPx = r / Balance.PLAYER_RADIUS
            val face = ramHeadRadius * worldToPx
            val offset = RamGeometry.offset(evolution, ramHeadRadius) * worldToPx
            val headX = x + ux * offset
            val headY = y + uy * offset
            line.strokeCap = Paint.Cap.ROUND
            line.strokeWidth = face * 1.12f
            line.color = ground; line.alpha = alpha
            c.drawLine(x, y, headX, headY, line)
            line.strokeWidth = face * .78f
            line.color = weaponBody; line.alpha = alpha
            c.drawLine(x, y, headX, headY, line)
            fill.color = ground; fill.alpha = alpha
            c.drawCircle(headX, headY, face, fill)
            fill.color = weaponBody; fill.alpha = alpha
            c.drawCircle(headX, headY, face * .84f, fill)
            oval.set(headX - face * .82f, headY - face * .82f, headX + face * .82f, headY + face * .82f)
            fill.color = weaponFacet; fill.alpha = alpha
            c.drawArc(oval, Math.toDegrees(atan2(uy, ux).toDouble()).toFloat() - 64f, 128f, false, fill)
        }
        c.save()
        c.rotate(heading, x, y)
        fill.color = body; fill.alpha = alpha
        if (equipmentBody != null) {
            gearArt.drawBody(c, equipmentBody.shape, x, y, r, body, facet, ground, alpha)
            // Fitted rails overlap the side plates; draw them on the hull without applying its rotation twice.
            if (fittedTracks && gearMounts != null) gearArt.drawTracks(c, x, y, r, 0f, gearMounts, gear, alpha)
        } else if (shape==HullVisual.CRAWLER || shape==HullVisual.HOVER || shape==HullVisual.WEDGE) {
            c.save();c.translate(x,y);c.scale(r,r)
            for(side in SIDES){
                c.save();c.scale(1f,side)
                fill.color=body;fill.alpha=alpha
                when(shape){
                    HullVisual.CRAWLER->{
                        c.drawRoundRect(-.91f,.44f,.83f,.95f,.19f,.19f,fill)
                        fill.color=ground;fill.alpha=alpha
                        for(i in 0..4)c.drawRoundRect(-.76f+i*.32f,.56f,-.64f+i*.32f,.83f,.035f,.035f,fill)
                    }
                    HullVisual.HOVER->{
                        c.drawOval(-.86f,.40f,.7f,1.02f,fill)
                        fill.color=facet;fill.alpha=alpha;c.drawOval(-.61f,.56f,.40f,.85f,fill)
                    }
                    else->{
                        hull.rewind();hull.moveTo(.99f,0f);hull.lineTo(-.71f,.96f);hull.lineTo(-.91f,.57f);hull.lineTo(-.61f,0f);hull.close();c.drawPath(hull,fill)
                    }
                }
                c.restore()
            }
            fill.color=facet;fill.alpha=alpha
            c.drawRoundRect(-.72f,-.48f,.64f,.48f,.22f,.22f,fill)
            fill.color=ground;fill.alpha=alpha;c.drawCircle(0f,0f,.39f,fill)
            fill.color=body;fill.alpha=alpha;c.drawCircle(0f,0f,.29f,fill)
            c.restore()
        } else if (shape == HullVisual.CIRCLE) {
            c.drawCircle(x,y,r,fill); fill.color=facet; fill.alpha=alpha
            oval.set(x-r,y-r,x+r,y+r); c.drawArc(oval, 120f, 120f, true, fill)
            line.color=ground; line.alpha=alpha; line.strokeCap=Paint.Cap.BUTT; line.strokeWidth=r*.08f
            for (k in 0..2) c.drawLine(x,y,x+roundX[k]*r,y+roundY[k]*r,line)
        } else {
            val v = vertices[shape.ordinal]; val n = v.size/2
            hull.reset(); facetPath.reset(); facetPath.moveTo(x,y)
            for(k in 0 until n) { val px=x+v[k*2]*r; val py=y+v[k*2+1]*r
                if(k==0) hull.moveTo(px,py) else hull.lineTo(px,py)
                if(k<=2) facetPath.lineTo(px,py) }
            hull.close(); facetPath.close(); c.drawPath(hull,fill); fill.color=facet; fill.alpha=alpha; c.drawPath(facetPath,fill)
        }
        line.color=ground; line.alpha=alpha; line.strokeWidth=r*.10f
        if(!overlaySkin && GarageCatalog.items[look.skin].pattern==SkinVisual.STRIPE) c.drawLine(x-r*.63f,y,x+r*.63f,y,line)
        if(!overlaySkin && GarageCatalog.items[look.skin].pattern==SkinVisual.RING) c.drawCircle(x,y,r*.58f,line)
        if(evolution.secret){
            // Shared angular elite chassis, with a different energy accent for each weapon.
            val energy=when(evolution){
                TankEvolution.PRISM->0xFF61DCE8.toInt()
                TankEvolution.DREADNOUGHT->0xFFB5A2FF.toInt()
                else->0xFFFFD16C.toInt()
            }
            line.strokeCap=Paint.Cap.ROUND
            line.color=ground;line.alpha=alpha;line.strokeWidth=r*.17f
            c.drawCircle(x,y,r*.79f,line)
            line.color=energy;line.strokeWidth=r*.095f
            c.drawCircle(x,y,r*.79f,line)
            hull.reset()
            for(k in 0 until 6){val a=k*PI.toFloat()/3f+PI.toFloat()/6f
                val hx=x+cos(a)*r*.56f;val hy=y+sin(a)*r*.56f
                if(k==0)hull.moveTo(hx,hy)else hull.lineTo(hx,hy)}
            hull.close();line.color=facet;line.strokeWidth=r*.065f;c.drawPath(hull,line)
            fill.color=energy;fill.alpha=alpha;c.drawCircle(x,y,r*.19f,fill)
            for(k in 0 until 3){val a=k*2f*PI.toFloat()/3f
                val dx=cos(a);val dy=sin(a);line.color=energy;line.strokeWidth=r*.12f
                c.drawLine(x+dx*r*.83f,y+dy*r*.83f,x+dx*r*1.01f,y+dy*r*1.01f,line)}
        }
        if (gearMounts != null) gearArt.drawHull(c, x, y, r, evolution, gearMounts, gear, alpha)
        if(evolution.melee){
            line.color=if(shieldCooldown==0) facet else body;line.alpha=if(shieldCooldown==0) 255 else 100
            line.strokeWidth=r*.11f;oval.set(x-r*1.35f,y-r*1.35f,x+r*1.35f,y+r*1.35f)
            c.drawArc(oval,-90f,if(shieldCooldown==0) 360f else (360f*(1f-shieldCooldown/(evolution.shieldSeconds*60f))).coerceIn(0f,360f),false,line)
        }
        c.restore()
        fill.alpha=255; line.alpha=255
    }
}
