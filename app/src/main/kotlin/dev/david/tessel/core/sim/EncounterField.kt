package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance.Enemies.Encounters as Rules
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.Bestiary
import kotlin.math.*

/** Randomized 6-by-3 maze. A spanning tree joins every room before any barriers
 * are emitted. Moving sections retract inside their original footprint. */
class EncounterField {
    companion object { const val REMOTE_LASER_CONTACT=Int.MIN_VALUE }
    val ax=FloatArray(40); val ay=FloatArray(40)
    val bx=FloatArray(40); val by=FloatArray(40)
    var count=0; private set
    var harmful=false; private set
    var armed=false; private set
    var source=-1; private set
    private val edges=IntArray(27)
    private val parents=IntArray(18)
    private val closed=IntArray(27)
    private var closedCount=0
    private var lastSeed=-1
    private var lastPhase=0

    fun clear(){count=0;armed=false;harmful=false;source=-1}
    private fun root(cell:Int):Int{
        var i=cell
        while(parents[i]!=i){parents[i]=parents[parents[i]];i=parents[i]}
        return i
    }
    private fun maze(seed:Int, phase:Int){
        if(seed==lastSeed && phase==lastPhase)return
        lastSeed=seed;lastPhase=phase
        for(i in parents.indices)parents[i]=i
        for(i in edges.indices)edges[i]=i
        val random=java.util.Random(seed*1009L+phase)
        for(i in edges.lastIndex downTo 1){
            val j=random.nextInt(i+1);val temp=edges[i];edges[i]=edges[j];edges[j]=temp
        }
        closedCount=0
        for(edge in edges){
            val a=if(edge<15)edge/5*6+edge%5 else edge-15
            val b=a+if(edge<15)1 else 6
            val ra=root(a);val rb=root(b)
            if(ra!=rb)parents[ra]=rb else closed[closedCount++]=edge
        }
    }
    private fun panel(x1:Float,y1:Float,x2:Float,y2:Float){
        ax[count]=x1;ay[count]=y1;bx[count]=x2;by[count]=y2;count++
    }
    fun configure(type:Int,phase:Int,seed:Int,ticks:Int){
        count=0;source=type;harmful=type==Bestiary.GYRE && phase==3;armed=ticks>=Rules.warningTicks
        if(type==Bestiary.GYRE){
            maze(seed,phase)
            val cw=ARENA_W/6;val ch=ARENA_H/3
            for(k in 0 until closedCount){
                val edge=closed[k]
                val shift=if(phase>=2 && k%2==0)(1f+sin(ticks*.017f+k))*Rules.mazeShift*.5f else 0f
                if(edge<15){
                    val x=(edge%5+1)*cw;val y=edge/5*ch
                    panel(x,y+shift,x,y+ch)
                }else{
                    val x=(edge-15)%6*cw;val y=((edge-15)/6+1)*ch
                    panel(x+shift,y,x+cw,y)
                }
            }
        }else{
            for(k in 0 until 1+phase){
                val x=(k+1)*ARENA_W/(2+phase)
                val center=ARENA_H*(if((seed+k)%2==0).31f else .69f)+sin(ticks*(.018f+.004f*phase)+k)*Rules.mazeShift
                panel(x,0f,x,center-Rules.mazeHalfGap)
                panel(x,center+Rules.mazeHalfGap,x,ARENA_H)
            }
        }
    }
    fun fortify(x:Float,y:Float,phase:Int,age:Int){
        count=0;source=Bestiary.RAMPART;harmful=false;armed=age>=Rules.warningTicks
        // Side angles and the broad southern firing lane remain open to every frame.
        for(side in -1..1 step 2){
            val at=x+side*145f
            panel(at,y-55f,at,y+55f)
        }
        if(phase==3 && y>100f)panel(x-60f,y-90f,x+60f,y-90f)
    }
    /** Swept segment versus expanded axis-aligned panels, including tangential entry. */
    fun contact(x0:Float,y0:Float,x1:Float,y1:Float,r:Float):Int{
        if(!armed)return -1
        val margin=r+4f;val dx=x1-x0;val dy=y1-y0
        var first=2f;var result=-1
        for(k in 0 until count){
            val lx=ax[k]-margin;val rx=bx[k]+margin;val ty=ay[k]-margin;val byy=by[k]+margin
            if(max(x0,x1)<lx || min(x0,x1)>rx || max(y0,y1)<ty || min(y0,y1)>byy)continue
            val a=if(dx==0f)0f else (lx-x0)/dx;val b=if(dx==0f)1f else (rx-x0)/dx
            val c=if(dy==0f)0f else (ty-y0)/dy;val d=if(dy==0f)1f else (byy-y0)/dy
            val t=maxOf(0f,min(a,b),min(c,d))
            if(t<=minOf(1f,max(a,b),max(c,d)) && t<first){first=t;result=k}
        }
        return result
    }
    fun safeX(k:Int,old:Float,current:Float,r:Float)=if(ax[k]!=bx[k])current else (ax[k]+(if(old<ax[k])-1 else 1)*(r+4.5f)).coerceIn(r,ARENA_W-r)
    fun safeY(k:Int,old:Float,current:Float,r:Float)=if(ay[k]!=by[k])current else (ay[k]+(if(old<ay[k])-1 else 1)*(r+4.5f)).coerceIn(r,ARENA_H-r)
    fun constrain(w:World){
        if(!armed)return
        val p=w.players
        for(i in 0 until w.playerCount){
            if(!p.alive(i))continue
            var touched=false
            repeat(2){
                val k=contact(p.prevX[i],p.prevY[i],p.x[i],p.y[i],Balance.PLAYER_RADIUS)
                if(k>=0){
                    touched=true
                    p.x[i]=safeX(k,p.prevX[i],p.x[i],Balance.PLAYER_RADIUS)
                    p.y[i]=safeY(k,p.prevY[i],p.y[i],Balance.PLAYER_RADIUS)
                }
            }
            if(touched && harmful && p.invuln[i]==0)w.hurtPlayer(i,Cause.shot(source),1,allowRam=false,fixedDamage=true)
        }
    }
}

/** Few, slow-turning projectiles; snapshots carry their actual positions. */
class SiegeMissiles {
    companion object { const val CAP = 3 }
    val x = FloatArray(CAP)
    val y = FloatArray(CAP)
    val heading = FloatArray(CAP)
    val life = IntArray(CAP)
    private val targets = IntArray(CAP)

    fun launch(px: Float, py: Float, aim: Float, target: Int) {
        val i = life.indexOf(0)
        if (i < 0) return
        x[i]=px; y[i]=py; heading[i]=aim; targets[i]=target; life[i]=3*TICK_HZ
    }

    fun step(w: World) {
        val p=w.players
        for (i in 0 until CAP) {
            if (life[i] <= 0) continue
            life[i]--
            val t=targets[i]
            if (life[i]>TICK_HZ/2 && t in 0 until w.playerCount && p.alive(t) && !p.activeKind(t,dev.david.tessel.core.content.TechniqueKind.STEALTH)) {
                val angle=atan2(p.y[t]-y[i],p.x[t]-x[i])-heading[i]
                val limit=Rules.missileTurn*TICK_SECONDS
                heading[i]+=atan2(sin(angle),cos(angle)).coerceIn(-limit,limit)
            }
            x[i]+=cos(heading[i])*Rules.missileSpeed*TICK_SECONDS
            y[i]+=sin(heading[i])*Rules.missileSpeed*TICK_SECONDS
            if (x[i] !in 0f..ARENA_W || y[i] !in 0f..ARENA_H) { life[i]=0; continue }
            for (j in 0 until w.playerCount) {
                if (!p.alive(j) || p.evolution[j].melee || p.invuln[j]>0) continue
                val dx=x[i]-p.x[j]; val dy=y[i]-p.y[j]
                if (dx*dx+dy*dy > (Balance.PLAYER_RADIUS+7f).pow(2)) continue
                w.hurtPlayer(j,Cause.shot(Bestiary.RAMPART),allowRam=false)
                life[i]=0
                break
            }
        }
    }
}
