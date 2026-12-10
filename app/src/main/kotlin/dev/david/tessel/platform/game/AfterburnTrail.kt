package dev.david.tessel.platform.game

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** World-space stamps, shared by local play and the local multiplayer seat. */
internal class AfterburnTrail {
    private val capacity=32
    private val ticks=IntArray(capacity){-1}
    private val xs=FloatArray(capacity)
    private val ys=FloatArray(capacity)
    private val angles=FloatArray(capacity)
    private var next=0
    private var lastTick=-1
    private var lastStage=-1
    private var lastItem=-1
    private var lastX=0f
    private var lastY=0f

    private var remainder=0f
    fun sample(item:Int,stage:Int,tick:Int,x:Float,y:Float,hullHeading:Float?=null){
        val dx=x-lastX
        val dy=y-lastY
        val distance=kotlin.math.hypot(dx,dy)
        if(stage!=lastStage || item!=lastItem || tick<lastTick || distance>100f || lastTick<0){
            ticks.fill(-1);lastStage=stage;lastItem=item;lastTick=tick;lastX=x;lastY=y
            remainder=0f
            return
        }
        if(tick==lastTick)return
        lastTick=tick
        if(distance>.001f){
            val ux=dx/distance;val uy=dy/distance
            if(item!=-1){
                val radius=dev.david.tessel.core.content.Balance.PLAYER_RADIUS
                val spacing=radius*.48f
                val angle=hullHeading?:Math.toDegrees(atan2(dy,dx).toDouble()).toFloat()
                val radians=Math.toRadians(angle.toDouble())
                val rearX=cos(radians).toFloat()*radius*.75f
                val rearY=sin(radians).toFloat()*radius*.75f
                var at=spacing-remainder
                while(at<=distance){
                    ticks[next]=tick;xs[next]=lastX+ux*at-rearX;ys[next]=lastY+uy*at-rearY;angles[next]=angle
                    next=(next+1)%capacity;at+=spacing
                }
                remainder=(remainder+distance)%spacing
            }
        }
        lastX=x;lastY=y
    }

    inline fun visible(tick:Int,stamp:(Float,Float,Float,Int)->Unit){
        for(offset in 0 until capacity){
            val i=(next+offset)%capacity
            val age=tick-ticks[i]
            if(ticks[i]>=0 && age in 0 until 36)stamp(xs[i],ys[i],angles[i],(36-age)*4)
        }
    }
}
