package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.content.CoreRules
import kotlin.math.*

/** Local projectile perception for the authoritative world. Reuses one grid for the whole wave. */
internal class ImpossibleEvasion {
    private val shots = Grid(112f,0f,0f,ARENA_W,ARENA_H,MAX_BULLETS)
    private var horizon = 0f
    private var sight = 0f
    private var reaction = 1
    var steering = 0f
        private set
    var aimLead = 0f
        private set

    fun prepare(w:World) {
        val ai = B.Enemies.ImpossibleAi
        val progress = ((w.stage-1).toFloat()/(CoreRules.STAGE-1)).coerceIn(0f,1f)
        reaction = (ai.reactionStartTicks + (ai.reactionEndTicks-ai.reactionStartTicks)*progress).roundToInt()
        horizon = ai.lookaheadStart + (ai.lookaheadEnd-ai.lookaheadStart)*progress
        sight = ai.sightStart + (ai.sightEnd-ai.sightStart)*progress
        steering = ai.steeringStart + (ai.steeringEnd-ai.steeringStart)*progress
        aimLead = ai.aimLeadStart + (ai.aimLeadEnd-ai.aimLeadStart)*progress
        val b = w.bullets
        if (b.count == 0) return
        shots.clear()
        for (j in 0 until b.count) if (b.life[j] > 0) shots.insert(j,b.x[j],b.y[j])
    }

    fun steer(w:World,i:Int,vx:Float,vy:Float,radius:Float) {
        val e = w.enemies
        if ((w.tick+e.id[i]) % reaction != 0) return
        e.dodgeX[i]=0f
        e.dodgeY[i]=0f
        val b=w.bullets
        val x=e.x[i]
        val y=e.y[i]
        var earliest=Float.POSITIVE_INFINITY
        for (row in shots.row(y-sight)..shots.row(y+sight)) for (col in shots.col(x-sight)..shots.col(x+sight)) {
            var j=shots.head[row*shots.cols+col]
            var sampled=0
            while (j>=0 && sampled++<B.Enemies.ImpossibleAi.cellSampleLimit) {
                val bullet=j
                j=shots.next[j]
                val dx=b.x[bullet]-x
                val dy=b.y[bullet]-y
                if(dx*dx+dy*dy>sight*sight || b.lastHit[bullet]==e.id[i]) continue
                val rx=b.vx[bullet]-vx
                val ry=b.vy[bullet]-vy
                val speedSq=rx*rx+ry*ry
                if(speedSq<1f) continue
                val t=-(dx*rx+dy*ry)/speedSq
                if(t<=0f || t>=earliest || t>horizon || t>b.life[bullet]*TICK_SECONDS) continue
                val gap=radius+b.radius[bullet]+B.Enemies.ImpossibleAi.clearance
                val missX=dx+t*rx
                val missY=dy+t*ry
                if(missX*missX+missY*missY>gap*gap) continue
                val inv=1f/sqrt(speedSq)
                var nx=-ry*inv
                var ny=rx*inv
                val side=nx*missX+ny*missY
                if(side>0.01f || abs(side)<=0.01f && (e.id[i] and 1)!=0) { nx=-nx; ny=-ny }
                val nextX=x+nx*gap
                val nextY=y+ny*gap
                if(nextX<radius || nextX>ARENA_W-radius || nextY<radius || nextY>ARENA_H-radius) {
                    nx=-nx
                    ny=-ny
                }
                earliest=t
                e.dodgeX[i]=nx
                e.dodgeY[i]=ny
            }
        }
    }
}
