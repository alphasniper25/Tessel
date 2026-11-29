package dev.david.tessel.core.sim
import dev.david.tessel.core.content.*
import kotlin.math.*
/** Fixed owner/slot pool. Simulation and damage are host-authoritative. */
class DroneWing {
    companion object { const val LIMIT=8;const val CAPACITY=MAX_PLAYERS*LIMIT;const val RADIUS=8f }
    val hp=IntArray(CAPACITY);val x=FloatArray(CAPACITY);val y=FloatArray(CAPACITY)
    private val radius=FloatArray(CAPACITY){RADIUS}
    private val hitSlots=IntArray(5)
    val prevX=FloatArray(CAPACITY);val prevY=FloatArray(CAPACITY);val angle=FloatArray(CAPACITY)
    val visualPulse=IntArray(CAPACITY)
    private val nextSpawn=IntArray(MAX_PLAYERS);private val contact=IntArray(CAPACITY)
    private var anyLiving=false
    private val intercepted=IntArray(65536){Int.MIN_VALUE}
    private val targetSlot=IntArray(CAPACITY){-1}
    private val bossSlots=IntArray(MAX_ENEMIES)
    private val guardSlot=IntArray(MAX_PLAYERS){-1}
    private val guardX=FloatArray(MAX_PLAYERS)
    private val guardY=FloatArray(MAX_PLAYERS)
    private val frames=IntArray(MAX_PLAYERS){-1};private val target=IntArray(CAPACITY){-1}
    fun count(p:Int):Int{var n=0;for(i in p*LIMIT until (p+1)*LIMIT)if(hp[i]>0)n++;return n}
    fun clearOwner(p:Int){for(i in p*LIMIT until (p+1)*LIMIT){hp[i]=0;radius[i]=RADIUS;target[i]=-1;targetSlot[i]=-1;contact[i]=0;visualPulse[i]=0};nextSpawn[p]=0;frames[p]=-1;guardSlot[p]=-1}
    fun clear(){for(p in 0 until MAX_PLAYERS)clearOwner(p);anyLiving=false;intercepted.fill(Int.MIN_VALUE)}
    fun interceptedRecently(id:Int,tick:Int):Boolean {val whenHit=intercepted[id and 65535];return whenHit!=Int.MIN_VALUE && tick-whenHit in 0..(8*TICK_HZ)}
    fun markIntercepted(id:Int,tick:Int){intercepted[id and 65535]=tick}
    fun step(w:World,inputs:Array<PlayerInput>){
        val pl=w.players;val e=w.enemies;anyLiving=false
        var hasOwner=false;for(p in 0 until w.playerCount){if(pl.alive(p)&&pl.evolution[p].drones&&!w.duel.on)hasOwner=true else if(frames[p]>=0)clearOwner(p)}
        if(!hasOwner)return
        var bossCount=0;for(j in 0 until e.count)if(Bestiary.of(e.type[j]).boss)bossSlots[bossCount++]=j
        for(p in 0 until w.playerCount){
            val f=pl.evolution[p];val s=f.droneSpec
            if(s==null||!pl.alive(p)||w.duel.on){if(frames[p]>=0)clearOwner(p);continue}
            if(frames[p]!=f.ordinal){clearOwner(p);frames[p]=f.ordinal}
            val base=p*LIMIT;val px=pl.x[p];val py=pl.y[p]
            val bodyRadius=pl.droneRadius(p)
            for(k in 0 until s.cap)radius[base+k]=bodyRadius
            val spacing=(bodyRadius*2f+4f)*(bodyRadius*2f+4f)
            val mode=pl.droneMode(p,inputs[p].specialMode)
            val reach=if(mode==2)min(pl.droneCommandRange(p),180f) else pl.droneCommandRange(p)
            if(count(p)<s.cap && nextSpawn[p]>0 && pl.stun[p]==0)nextSpawn[p]--
            if(nextSpawn[p]==0&&pl.stun[p]==0){for(k in 0 until s.cap){val i=base+k;if(hp[i]>0)continue
                val mount=TankWeaponGeometry.mounts(f)[k]
                val ax=pl.aimX[p];val ay=pl.aimY[p]
                val dx=mount.directionX(ax,ay);val dy=mount.directionY(ax,ay)
                x[i]=(px+mount.muzzleX(ax,ay)*Balance.PLAYER_RADIUS+dx*bodyRadius*.45f).coerceIn(bodyRadius,ARENA_W-bodyRadius)
                y[i]=(py+mount.muzzleY(ax,ay)*Balance.PLAYER_RADIUS+dy*bodyRadius*.45f).coerceIn(bodyRadius,ARENA_H-bodyRadius)
                prevX[i]=x[i];prevY[i]=y[i];angle[i]=atan2(dy,dx);hp[i]=s.hp;contact[i]=15;target[i]=-1;visualPulse[i]=12
                w.events.add(Events.DRONE_LAUNCH,p,x[i],y[i])
                nextSpawn[p]=pl.droneReplacementTicks(p);break
            }}
            val input=inputs[p];val manual=mode!=2&&pl.stun[p]==0&&(mode==1||(input.fire&&input.aimX*input.aimX+input.aimY*input.aimY>.01f))
            val aim=atan2(pl.aimY[p],pl.aimX[p]);val cx=px+cos(aim)*reach*.8f;val cy=py+sin(aim)*reach*.8f
            // Scan once per owner, not once per drone: every unit can attack.
            // A manual aim prefers the aim cone, but never leaves the wing idle
            // when a different attackable enemy is already inside command range.
            var nearest=-1;var aimed=-1
            var best=reach*reach;var bestAim=reach*reach
            if(pl.stun[p]==0)for(j in 0 until e.count){
                if(!eligible(w,j))continue
                val dx=e.x[j]-px;val dy=e.y[j]-py;val ds=dx*dx+dy*dy
                if(ds<best){best=ds;nearest=j}
                val along=dx*pl.aimX[p]+dy*pl.aimY[p]
                if(manual&&ds<bestAim&&along>0f&&along*along>=ds*.80f){bestAim=ds;aimed=j}
            }
            // Focus is a deliberate directional command. Assault remains the
            // familiar automatic attack with manual priority; Guard protects.
            val attackTarget=if(aimed>=0)aimed else if(mode==1)-1 else nearest
            if(pl.stun[p]>0||(mode!=2&&(manual||attackTarget>=0)))guardSlot[p]=-1
            else if((w.tick+p)%6==0)selectGuard(w,p,s)
            for(k in 0 until s.cap){val i=base+k;if(hp[i]<=0)continue
                anyLiving=true;prevX[i]=x[i];prevY[i]=y[i];if(contact[i]>0)contact[i]--;if(visualPulse[i]>0)visualPulse[i]--
                val a=k*2f*PI.toFloat()/s.cap+w.tick*TICK_SECONDS*.85f
                var tx=px+cos(a)*s.orbit;var ty=py+sin(a)*s.orbit
                if(mode==2&&i==guardSlot[p]&&pl.stun[p]==0){
                    tx=guardX[p];ty=guardY[p];target[i]=-1;targetSlot[i]=-1
                }else if(attackTarget>=0){
                    tx=e.x[attackTarget];ty=e.y[attackTarget]
                    target[i]=e.id[attackTarget];targetSlot[i]=attackTarget
                }else if(manual){
                    tx=cx+cos(a)*24f;ty=cy+sin(a)*24f
                    target[i]=-1;targetSlot[i]=-1
                }else{
                    target[i]=-1;targetSlot[i]=-1
                    if(i==guardSlot[p]&&pl.stun[p]==0){tx=guardX[p];ty=guardY[p]}
                }
                val ox=x[i]-px;val oy=y[i]-py;if(ox*ox+oy*oy>(reach+85f)*(reach+85f)){tx=px;ty=py;target[i]=-1}
                var dx=tx.coerceIn(bodyRadius,ARENA_W-bodyRadius)-x[i];var dy=ty.coerceIn(bodyRadius,ARENA_H-bodyRadius)-y[i]
                for(q in base until base+s.cap){if(q==i||hp[q]<=0)continue;val sx=x[i]-x[q];val sy=y[i]-y[q];val ds=sx*sx+sy*sy;if(ds in .01f..spacing){dx+=sx*(spacing-ds)/ds.coerceAtLeast(16f);dy+=sy*(spacing-ds)/ds.coerceAtLeast(16f)}}
                val d=sqrt(dx*dx+dy*dy);if(d>.01f){val travel=min(d,s.speed*TICK_SECONDS);x[i]=(x[i]+dx/d*travel).coerceIn(bodyRadius,ARENA_W-bodyRadius);y[i]=(y[i]+dy/d*travel).coerceIn(bodyRadius,ARENA_H-bodyRadius);angle[i]=atan2(dy,dx)}
                if(contact[i]>0)continue
                // Penetration uses the existing pierce rank. One physical
                // contact can hit several DISTINCT overlapping targets, once each.
                // Still one cooldown and one durability cost per attack.
                var hits=0;val limit=pl.droneTargets(p)
                fun include(j:Int){
                    if(hits>=limit||!touches(w,j,i))return
                    for(k in 0 until hits)if(hitSlots[k]==j)return
                    hitSlots[hits++]=j
                }
                w.forEnemiesNear(x[i],y[i],bodyRadius+Bestiary.maxRegularRadius){j->include(j)}
                for(kb in 0 until bossCount){if(hits>=limit)break;include(bossSlots[kb])}
                if(hits>0){
                    val hit=hitSlots[0];val hx=e.x[hit]-x[i];val hy=e.y[hit]-y[i];val dist=sqrt(hx*hx+hy*hy).coerceAtLeast(.1f)
                    val damage=pl.droneImpact(p)
                    for(k in 0 until hits){
                        val j=hitSlots[k];if(!eligible(w,j))continue
                        val dx=e.x[j]-x[i];val dy=e.y[j]-y[i];val len=sqrt(dx*dx+dy*dy).coerceAtLeast(.1f)
                        w.damageEnemy(j,damage,dx/len,dy/len,p,drone=true)
                    }
                    pl.fired[p]++;hp[i]--;contact[i]=(s.contact*TICK_HZ).toInt();visualPulse[i]=12
                    w.events.add(Events.DRONE_STRIKE,p,x[i],y[i],hx/dist,hy/dist)
                    x[i]=(x[i]-hx/dist*24f).coerceIn(bodyRadius,ARENA_W-bodyRadius);y[i]=(y[i]-hy/dist*24f).coerceIn(bodyRadius,ARENA_H-bodyRadius)
                }
            }
        }
    }
    private fun eligible(w:World,j:Int):Boolean {
        val e=w.enemies;val type=e.type[j]
        if(e.hp[j]<=0 || w.core.docked(j)) return false
        if(Bestiary.of(type).boss && (e.mode[j]==0 || (type==Bestiary.GYRE && e.mode[j]==1 && e.elite[j]!=Elite.TETHERED))) return false
        return type!=Bestiary.CORE || (e.mode[j]!=2 && w.core.hazards.hidden==0)
    }
    private fun touches(w:World,j:Int,i:Int):Boolean{if(!eligible(w,j))return false;val e=w.enemies;val r=radius[i]+Bestiary.of(e.type[j]).radius;val dx=e.x[j]-x[i];val dy=e.y[j]-y[i];return dx*dx+dy*dy<r*r}
    /** With no attackable target, one idle drone may intercept a predicted shot.
     * No dedicated guard group; every drone is available when enemies are in range. */
    private fun selectGuard(w:World,p:Int,s:DroneSpec){
        guardSlot[p]=-1
        val h=w.hostile
        val px=w.players.x[p];val py=w.players.y[p]
        var bestTime=.32f
        var gx=0f;var gy=0f
        for(i in 0 until h.count){
            if(h.life[i]<=0)continue
            val ox=h.x[i]-px;val oy=h.y[i]-py
            val vx=h.vx[i];val vy=h.vy[i]
            val a=vx*vx+vy*vy
            if(a<1f)continue
            val t=-(ox*vx+oy*vy)/a
            if(t<=0f||t>=bestTime)continue
            val tx=ox+vx*t;val ty=oy+vy*t
            if(tx*tx+ty*ty>30f*30f)continue
            // Guard at an inner ring ahead of the tank, not by chasing distant bullets.
            val len=sqrt(ox*ox+oy*oy).coerceAtLeast(.001f)
            if(len>240f)continue
            val ring=min(s.orbit*.82f,65f)
            gx=px+ox/len*ring;gy=py+oy/len*ring;bestTime=t
        }
        if(bestTime>=.32f)return
        val base=p*LIMIT
        var nearest=Float.POSITIVE_INFINITY
        for(k in 0 until s.cap){
            val i=base+k;if(hp[i]<=0)continue
            val dx=x[i]-gx;val dy=y[i]-gy;val dist=dx*dx+dy*dy
            if(dist<nearest){nearest=dist;guardSlot[p]=i}
        }
        guardX[p]=gx;guardY[p]=gy
    }
    /** Consume exactly one HP from the first living drone touched along the bullet's path. */
    fun interceptSwept(ax:Float,ay:Float,bx:Float,by:Float,radius:Float,before:Float=Float.POSITIVE_INFINITY):Int {
        if(!anyLiving)return -1
        var best=before;var slot=-1
        for(i in 0 until CAPACITY){
            if(hp[i]<=0)continue
            val t=contactTime(ax,ay,bx,by,prevX[i],prevY[i],x[i],y[i],radius+this.radius[i])
            if(t<best){best=t;slot=i}
        }
        if(slot>=0){hp[slot]--;visualPulse[slot]=12}
        return slot
    }
    fun intercept(px:Float,py:Float,radius:Float)=interceptSwept(px,py,px,py,radius)>=0
}
