package dev.david.tessel.core.sim
import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.ArsenalStat
import kotlin.math.*
import dev.david.tessel.core.balance.GameBalance as B
/** Fixed owner/slot pool. Simulation and damage are host-authoritative. */
class DroneWing {
    companion object { const val LIMIT=96;const val CAPACITY=MAX_PLAYERS*LIMIT;const val RADIUS=B.Tanks.DroneControl.wingRadius }
    val hp=IntArray(CAPACITY);val x=FloatArray(CAPACITY);val y=FloatArray(CAPACITY)
    private val radius=FloatArray(CAPACITY){RADIUS}
    private val hitSlots=IntArray(5)
    val prevX=FloatArray(CAPACITY);val prevY=FloatArray(CAPACITY);val angle=FloatArray(CAPACITY)
    val visualPulse=IntArray(CAPACITY)
    private val nextSpawn=IntArray(MAX_PLAYERS);private val contact=IntArray(CAPACITY)
    private var anyLiving=false
    private val screen=BooleanArray(MAX_PLAYERS)
    private val halfDamage=BooleanArray(CAPACITY)
    private val phased=BooleanArray(MAX_PLAYERS)
    private val liveSlots=IntArray(CAPACITY)
    private var liveCount=0
    private val collisionGrid=Grid(48f,0f,0f,ARENA_W,ARENA_H,CAPACITY)
    private var gridMargin=0f

    private val intercepted=IntArray(65536){Int.MIN_VALUE}
    private val targetSlot=IntArray(CAPACITY){-1}
    // Scratch arrays are reused for one owner at a time; no per-tick allocations.
    private val attackCandidates=IntArray(MAX_ENEMIES)
    private val attackEligible=BooleanArray(MAX_ENEMIES)
    private val attackLoad=IntArray(MAX_ENEMIES)
    private val ownerDistance=FloatArray(MAX_ENEMIES)
    private val bossSlots=IntArray(MAX_ENEMIES)
    private val guarding=BooleanArray(CAPACITY)
    private val guardX=FloatArray(CAPACITY)
    private val guardY=FloatArray(CAPACITY)
    private val threatSlots=IntArray(B.Tanks.DroneControl.guardCandidateCount)
    private val threatTimes=FloatArray(threatSlots.size)
    private val frames=IntArray(MAX_PLAYERS){-1};private val target=IntArray(CAPACITY){-1}
    val manualLeader = IntArray(MAX_PLAYERS) { -1 }
    fun firstLiving(p: Int): Int {
        for (i in p * LIMIT until (p + 1) * LIMIT) if (hp[i] > 0) return i
        return -1
    }
    fun count(p:Int):Int{var n=0;for(i in p*LIMIT until (p+1)*LIMIT)if(hp[i]>0)n++;return n}
    /** Stable entity ID, not the mutable compact-pool index. Useful for host-side diagnostics. */
    internal fun assignedEnemyId(slot:Int):Int = if(hp[slot]>0)target[slot] else -1
    fun clearOwner(p:Int){manualLeader[p]=-1;for(i in p*LIMIT until (p+1)*LIMIT){hp[i]=0;guarding[i]=false;radius[i]=RADIUS;target[i]=-1;targetSlot[i]=-1;contact[i]=0;visualPulse[i]=0};nextSpawn[p]=0;frames[p]=-1}
    fun clear(){for(p in 0 until MAX_PLAYERS)clearOwner(p);anyLiving=false;intercepted.fill(Int.MIN_VALUE)}
    fun interceptedRecently(id:Int,tick:Int):Boolean {val whenHit=intercepted[id and 65535];return whenHit!=Int.MIN_VALUE && tick-whenHit in 0..(8*TICK_HZ)}
    fun markIntercepted(id:Int,tick:Int){intercepted[id and 65535]=tick}
    fun step(w:World,inputs:Array<PlayerInput>){
        val pl=w.players;val e=w.enemies;anyLiving=false;liveCount=0;gridMargin=0f
        var hasOwner=false;for(p in 0 until w.playerCount){if(pl.alive(p)&&pl.evolution[p].drones&&!w.duel.on)hasOwner=true else if(frames[p]>=0)clearOwner(p)}
        if(!hasOwner)return
        var bossCount=0;for(j in 0 until e.count)if(Bestiary.of(e.type[j]).boss)bossSlots[bossCount++]=j
        for(p in 0 until w.playerCount){
            val f=pl.evolution[p];val s=f.droneSpec
            if(s==null||!pl.alive(p)||w.duel.on){if(frames[p]>=0)clearOwner(p);continue}
            if(frames[p]!=f.ordinal){clearOwner(p);frames[p]=f.ordinal}
            val base=p*LIMIT;val px=pl.x[p];val py=pl.y[p]
            val bodyRadius=pl.droneRadius(p)
            val velocity=(pl.bulletSpeed(p)/(Balance.BULLET_SPEED*f.velocity)).coerceIn(1f,3f)
            val cruise=s.speed*(if(pl.has(p,Perks.FINAL_FORM))B.Global.Evolution.finalFormHandling else 1f)*(1f+(velocity-1f)*B.Tanks.DroneControl.velocityShare)
            val speed=maxOf(cruise,pl.moveSpeed(p)*B.Tanks.DroneControl.escortSpeedRatio)*
                (if(pl.activeKind(p,TechniqueKind.WING_SURGE)) B.Abilities.Curves.wingSpeedMultiplier else 1f) *
                pl.arsenalFactor(p, ArsenalStat.DRONE_SPEED)
            val fleet=f==TankEvolution.MOTHERSHIP
            val cap=pl.droneCapacity(p)
            screen[p]=pl.selectedMode(p)==TankMode.SCREEN
            phased[p]=pl.activeKind(p,TechniqueKind.PHASE_WING)
            if(f==TankEvolution.SWARM && cap==s.cap)for(k in cap until cap*2)hp[base+k]=0
            for(k in 0 until cap)radius[base+k]=bodyRadius
            val spacing=(bodyRadius*2f+4f)*(bodyRadius*2f+4f)
            val order = pl.expansionProfiles[p].droneCommand(f)
            val manual = order == Techniques.MANUAL_COMMAND
            val mode = if (manual) order else pl.droneMode(p,order)
            val reach=if(mode==2 && !fleet)min(pl.droneCommandRange(p),B.Tanks.DroneControl.guardRange) else pl.droneCommandRange(p)
            val live=count(p)
            val needsReplacement=live<cap
            if(needsReplacement && nextSpawn[p]>0 && pl.stun[p]==0)nextSpawn[p]--
            if(needsReplacement && nextSpawn[p]==0 && pl.stun[p]==0){
                var launched=0
                val mounts=TankWeaponGeometry.mounts(f)
                val replacementTicks=pl.droneReplacementTicks(p)
                val batch=if(fleet)4 else if(cap>s.cap)cap else 1
                for(k in 0 until cap){val i=base+k;if(hp[i]>0)continue
                val mount=mounts[if(fleet)k/4 else k%mounts.size]
                val ax=pl.aimX[p];val ay=pl.aimY[p]
                val dx=mount.directionX(ax,ay);val dy=mount.directionY(ax,ay)
                x[i]=(px+mount.muzzleX(ax,ay)*Balance.PLAYER_RADIUS+dx*bodyRadius*.45f).coerceIn(bodyRadius,ARENA_W-bodyRadius)
                y[i]=(py+mount.muzzleY(ax,ay)*Balance.PLAYER_RADIUS+dy*bodyRadius*.45f).coerceIn(bodyRadius,ARENA_H-bodyRadius)
                prevX[i]=x[i];prevY[i]=y[i];angle[i]=atan2(dy,dx);hp[i]=pl.droneHealth(p);guarding[i]=false;halfDamage[i]=false;contact[i]=15;target[i]=-1;targetSlot[i]=-1;visualPulse[i]=12
                w.events.add(Events.DRONE_LAUNCH,p,x[i],y[i])
                nextSpawn[p]=replacementTicks;if(++launched>=batch)break
            }}
            val previousLeader = manualLeader[p]
            val leader = when {
                !manual -> -1
                previousLeader in base until base + cap && hp[previousLeader] > 0 -> previousLeader
                else -> firstLiving(p)
            }
            manualLeader[p] = leader
            val input = inputs[p]
            val steering = manual && pl.stun[p] == 0 && input.fire &&
                input.aimX * input.aimX + input.aimY * input.aimY > .0001f
            val guardLimit=if(manual || phased[p] || pl.stun[p]>0 || mode==0)0 else threatSlots.size
            if(guardLimit==0 || w.hostile.count==0) guarding.fill(false,base,base+cap)
            else if((w.tick+p)%B.Tanks.DroneControl.guardPlanTicks==0)
                planBlocks(w,p,s,cap,mode,speed,guardLimit)
            planAttacks(w,p,cap,mode,manual,reach)
            val hitLimit=pl.droneTargets(p)
            for(k in 0 until cap){val i=base+k;if(hp[i]<=0)continue
                anyLiving=true;prevX[i]=x[i];prevY[i]=y[i];if(contact[i]>0)contact[i]--;if(visualPulse[i]>0)visualPulse[i]--
                val sector=if(fleet)k/4 else 0
                val assigned=targetSlot[i]
                // Another drone may have killed this target earlier in the same tick.
                val wingTarget=if(assigned in 0 until e.count && e.id[assigned]==target[i] && eligible(w,assigned))assigned else -1
                val a=(if(fleet)sector/24f+(k%4)*.009f else k.toFloat()/cap)*2f*PI.toFloat()+w.tick*TICK_SECONDS*.85f
                val orbitX=cos(a);val orbitY=sin(a)
                var tx=px+orbitX*s.orbit;var ty=py+orbitY*s.orbit
                if (manual) {
                    target[i] = -1
                    targetSlot[i] = -1
                    if (steering && leader >= 0) {
                        if (i == leader) {
                            tx = px + pl.aimX[p] * reach
                            ty = py + pl.aimY[p] * reach
                        } else {
                            // A compact trailing formation with deterministic slots, including fleet reserves.
                            val rank = (i - leader + cap) % cap
                            val row = sqrt(rank.toFloat()).toInt()
                            val lane = rank - row * row - row
                            val gap = bodyRadius * 2.2f + 2f
                            tx = x[leader] - (pl.aimX[p] * row + pl.aimY[p] * lane) * gap
                            ty = y[leader] - (pl.aimY[p] * row - pl.aimX[p] * lane) * gap
                        }
                    }
                } else if(guarding[i]){
                    tx=guardX[i];ty=guardY[i];target[i]=-1;targetSlot[i]=-1
                }else if(wingTarget>=0){
                    val ex=e.x[wingTarget];val ey=e.y[wingTarget]
                    val dx=ex-x[i];val dy=ey-y[i]
                    val distance=sqrt(dx*dx+dy*dy)
                    val lead=min(B.Tanks.DroneControl.attackLeadSeconds,
                        ((distance-bodyRadius-Bestiary.of(e.type[wingTarget]).radius)/speed.coerceAtLeast(1f)).coerceAtLeast(0f))
                    val lx=(ex-e.prevX[wingTarget])*TICK_HZ*lead
                    val ly=(ey-e.prevY[wingTarget])*TICK_HZ*lead
                    val capLead=B.Tanks.DroneControl.maxLeadDistance
                    val limit=if(lx*lx+ly*ly>capLead*capLead)capLead/sqrt(lx*lx+ly*ly) else 1f
                    tx=ex+lx*limit;ty=ey+ly*limit
                    if(fleet){tx+=orbitX*bodyRadius*1.5f;ty+=orbitY*bodyRadius*1.5f}
                    target[i]=e.id[wingTarget];targetSlot[i]=wingTarget
                }else{
                    target[i]=-1;targetSlot[i]=-1
                }
                val ox=x[i]-px;val oy=y[i]-py;if(ox*ox+oy*oy>(reach+85f)*(reach+85f)){tx=px;ty=py;target[i]=-1;targetSlot[i]=-1}
                var dx=tx.coerceIn(bodyRadius,ARENA_W-bodyRadius)-x[i];var dy=ty.coerceIn(bodyRadius,ARENA_H-bodyRadius)-y[i]
                val bank=if(fleet)base+(k/4)*4 else base
                for(q in bank until if(fleet)bank+4 else base+cap){if(q==i||hp[q]<=0)continue;val sx=x[i]-x[q];val sy=y[i]-y[q];val ds=sx*sx+sy*sy;if(ds in .01f..spacing){dx+=sx*(spacing-ds)/ds.coerceAtLeast(16f);dy+=sy*(spacing-ds)/ds.coerceAtLeast(16f)}}
                val d=sqrt(dx*dx+dy*dy);if(d>.01f){val travel=min(d,speed*TICK_SECONDS);x[i]=(x[i]+dx/d*travel).coerceIn(bodyRadius,ARENA_W-bodyRadius);y[i]=(y[i]+dy/d*travel).coerceIn(bodyRadius,ARENA_H-bodyRadius);angle[i]=atan2(dy,dx)}
                liveSlots[liveCount++]=i
                if(contact[i]>0)continue
                // Penetration uses the existing pierce rank. One physical
                // contact can hit several DISTINCT overlapping targets, once each.
                // Still one cooldown and one durability cost per attack.
                var hits = 0
                // Each regular enemy occupies one grid cell. Bosses use a separate list.
                w.forEnemiesNear(x[i], y[i], bodyRadius + Bestiary.maxRegularRadius) { j ->
                    if (hits < hitLimit && touches(w, j, i)) hitSlots[hits++] = j
                }
                for (b in 0 until bossCount) {
                    if (hits == hitLimit) break
                    val j = bossSlots[b]
                    if (touches(w, j, i)) hitSlots[hits++] = j
                }
                if(hits>0){
                    val hit=hitSlots[0];val hx=e.x[hit]-x[i];val hy=e.y[hit]-y[i];val dist=sqrt(hx*hx+hy*hy).coerceAtLeast(.1f)
                    val damage=pl.droneImpact(p)
                    for(k in 0 until hits){
                        val j=hitSlots[k];if(!eligible(w,j))continue
                        val dx=e.x[j]-x[i];val dy=e.y[j]-y[i];val len=sqrt(dx*dx+dy*dy).coerceAtLeast(.1f)
                        w.damageEnemy(j,damage,dx/len,dy/len,p,drone=true)
                    }
                    pl.fired[p]++;if(!phased[p])hp[i]--;contact[i]=(s.contact*TICK_HZ).toInt();visualPulse[i]=12
                    w.events.add(Events.DRONE_STRIKE,p,x[i],y[i],hx/dist,hy/dist)
                    x[i]=(x[i]-hx/dist*24f).coerceIn(bodyRadius,ARENA_W-bodyRadius);y[i]=(y[i]-hy/dist*24f).coerceIn(bodyRadius,ARENA_H-bodyRadius)
                }
            }
        }
        if (liveCount > 32) {
            collisionGrid.clear()
            for (n in 0 until liveCount) {
                val i = liveSlots[n]
                collisionGrid.insert(i, x[i], y[i])
                gridMargin = max(gridMargin, radius[i] + max(abs(x[i]-prevX[i]), abs(y[i]-prevY[i])))
            }
        }
    }
    /**
     * Automatic swarm tactics: cover distinct reachable targets before reinforcing
     * an already assigned target. Distance and a small commitment bonus select
     * the best target at the same load, so nearby drones form natural squads.
     * Full redistribution every eight ticks; dead/out-of-range targets are
     * replaced immediately. Pool compaction is resolved by stable enemy ID.
     * Manual formation and the existing Focus/Guard defensive allocation stay intact.
     */
    private fun planAttacks(w:World,p:Int,cap:Int,mode:Int,manual:Boolean,reach:Float) {
        val base=p*LIMIT
        val pl=w.players
        val e=w.enemies
        if(manual || mode==2 || pl.stun[p]>0){
            target.fill(-1,base,base+cap);targetSlot.fill(-1,base,base+cap)
            return
        }
        val px=pl.x[p];val py=pl.y[p]
        val reach2=reach*reach
        val leash2=(reach+85f)*(reach+85f)
        attackEligible.fill(false,0,e.count)
        attackLoad.fill(0,0,e.count)
        var candidates=0
        for(j in 0 until e.count){
            if(!eligible(w,j))continue
            val dx=e.x[j]-px;val dy=e.y[j]-py
            val d2=dx*dx+dy*dy
            if(d2>=reach2)continue
            attackCandidates[candidates++]=j
            attackEligible[j]=true;ownerDistance[j]=d2
        }
        if(candidates==0){
            target.fill(-1,base,base+cap);targetSlot.fill(-1,base,base+cap)
            return
        }
        val rebalance=(w.tick+p)%8==0
        // Count existing valid commitments first. Ineligible guard/escort slots
        // never reserve an enemy, nor do drones outside their command leash.
        for(k in 0 until cap){
            val i=base+k
            val dx=x[i]-px;val dy=y[i]-py
            if(hp[i]<=0 || guarding[i] || mode==1 && k%2==0 || dx*dx+dy*dy>leash2){
                target[i]=-1;targetSlot[i]=-1
                continue
            }
            if(rebalance){targetSlot[i]=-1;continue}
            var j=targetSlot[i]
            if(j !in 0 until e.count || !attackEligible[j] || e.id[j]!=target[i]){
                j=-1
                if(target[i]>=0)for(n in 0 until candidates){
                    val candidate=attackCandidates[n]
                    if(e.id[candidate]==target[i]){j=candidate;break}
                }
            }
            targetSlot[i]=j
            if(j>=0)attackLoad[j]++ else target[i]=-1
        }
        for(k in 0 until cap){
            val i=base+k
            if(hp[i]<=0 || guarding[i] || mode==1 && k%2==0 || targetSlot[i]>=0)continue
            val ox=x[i]-px;val oy=y[i]-py
            if(ox*ox+oy*oy>leash2)continue
            var best=-1
            var load=Int.MAX_VALUE
            var score=Float.POSITIVE_INFINITY
            for(n in 0 until candidates){
                val j=attackCandidates[n]
                val count=attackLoad[j]
                if(count>load)continue
                val dx=e.x[j]-x[i];val dy=e.y[j]-y[i]
                val cost=dx*dx+dy*dy+.2f*ownerDistance[j]-(if(target[i]==e.id[j])4225f else 0f)
                if(count<load || cost<score){
                    load=count;score=cost;best=j
                }
            }
            if(best>=0){
                targetSlot[i]=best;target[i]=e.id[best];attackLoad[best]++
            }
        }
    }

    private fun eligible(w:World,j:Int):Boolean {
        val e=w.enemies;val type=e.type[j]
        return e.hp[j]>0f && w.canDamageEnemy(j) && (type!=Bestiary.CORE || w.core.hazards.hidden==0)
    }
    private fun touches(w:World,j:Int,i:Int):Boolean{if(!eligible(w,j))return false;val e=w.enemies;val r=radius[i]+Bestiary.of(e.type[j]).radius;val dx=e.x[j]-x[i];val dy=e.y[j]-y[i];return dx*dx+dy*dy<r*r}
    /** Rank threats once per owner, then assign reachable intercepts in deadline order. */
    private fun planBlocks(w:World,p:Int,s:DroneSpec,cap:Int,mode:Int,speed:Float,limit:Int) {
        val base=p*LIMIT
        guarding.fill(false,base,base+cap)
        threatSlots.fill(-1)
        threatTimes.fill(Float.POSITIVE_INFINITY)
        val rules=B.Tanks.DroneControl
        val pl=w.players
        val px=pl.x[p]; val py=pl.y[p]
        val pvx=(px-pl.prevX[p])*TICK_HZ
        val pvy=(py-pl.prevY[p])*TICK_HZ
        val h=w.hostile
        for(j in 0 until h.count) {
            if(h.life[j]<=0) continue
            val dx=h.x[j]-px; val dy=h.y[j]-py
            if(dx*dx+dy*dy>rules.guardThreatRange*rules.guardThreatRange) continue
            val vx=h.vx[j]-pvx; val vy=h.vy[j]-pvy
            val vv=vx*vx+vy*vy
            if(vv<1f) continue
            val t=-(dx*vx+dy*vy)/vv
            if(t<=0f || t>rules.guardLookahead || t>h.life[j]*TICK_SECONDS || t>=threatTimes.last()) continue
            val mx=dx+vx*t; val my=dy+vy*t
            val reach=min(rules.guardTolerance,Balance.PLAYER_RADIUS+h.radius[j])
            if(mx*mx+my*my>reach*reach) continue
            var at=threatSlots.lastIndex
            while(at>0 && t<threatTimes[at-1]) {
                threatTimes[at]=threatTimes[at-1]; threatSlots[at]=threatSlots[at-1]; at--
            }
            threatTimes[at]=t
            threatSlots[at]=j
        }
        var assigned=0
        for(idx in threatSlots.indices) {
            val j=threatSlots[idx]
            if(j<0 || assigned>=limit) break
            val vx=h.vx[j]-pvx; val vy=h.vy[j]-pvy
            val relativeSpeed=sqrt(vx*vx+vy*vy)
            val ring=min(s.orbit*rules.guardOrbitShare,rules.guardOrbitCap)
            // Prefer a forward interception. Fall back to the last safe point before the hull.
            for(attempt in 0..1) {
                val offset=if(attempt==0)ring else Balance.PLAYER_RADIUS+h.radius[j]
                val t=(threatTimes[idx]-offset/relativeSpeed).coerceAtLeast(0f)
                val tx=h.x[j]+h.vx[j]*t; val ty=h.y[j]+h.vy[j]*t
                var best=-1
                var nearest=Float.POSITIVE_INFINITY
                for(k in 0 until cap) {
                    val i=base+k
                    if(hp[i]<=0 || guarding[i] || mode==1 && k%2!=0) continue
                    val dx=x[i]-tx; val dy=y[i]-ty
                    val d2=dx*dx+dy*dy
                    val travel=speed*t+radius[i]+h.radius[j]
                    if(d2<=travel*travel && d2<nearest) {nearest=d2;best=i}
                }
                if(best>=0) {
                    guarding[best]=true; guardX[best]=tx; guardY[best]=ty; assigned++
                    break
                }
            }
        }
    }

    /** Intercept the first living, solid drone along the bullet path, before any earlier hull hit. */
    fun interceptSwept(ax:Float,ay:Float,bx:Float,by:Float,radius:Float,before:Float=Float.POSITIVE_INFINITY):Int {
        if(!anyLiving)return -1
        var best=before;var slot=-1
        fun check(i:Int){
            if(hp[i]<=0 || phased[i/LIMIT])return
            val t=contactTime(ax,ay,bx,by,prevX[i],prevY[i],x[i],y[i],radius+this.radius[i])
            if(t<best || t==best && slot>=0 && i<slot){best=t;slot=i}
        }
        if(liveCount<=32){
            for(n in 0 until liveCount)check(liveSlots[n])
        }else{
            val g=collisionGrid
            val margin=radius+gridMargin
            for(row in g.row(min(ay,by)-margin)..g.row(max(ay,by)+margin))
                for(col in g.col(min(ax,bx)-margin)..g.col(max(ax,bx)+margin)){
                    var i=g.head[row*g.cols+col]
                    while(i>=0){check(i);i=g.next[i]}
                }
        }
        if(slot>=0){
            if (screen[slot / LIMIT]) {
                if (halfDamage[slot]) hp[slot]--
                halfDamage[slot] = !halfDamage[slot]
            } else {
                hp[slot]--
            }
            visualPulse[slot]=12
        }
        return slot
    }
    fun intercept(px:Float,py:Float,radius:Float)=interceptSwept(px,py,px,py,radius)>=0
}
