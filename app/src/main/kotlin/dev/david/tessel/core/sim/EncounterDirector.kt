package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance.Enemies.Encounters as Rules
import dev.david.tessel.core.content.*
import kotlin.math.*

/** Campaign set pieces. Tethered echoes in the finale keep their shorter original moves. */
class EncounterDirector(private val w: World) {
    companion object {
        const val AIM=1
        const val MIRROR=2
        const val EXPOSED=3
        const val IMPACT=4
        const val BROOD=5
        const val MAZE=6
        const val PLATES=7
        const val LANDING=8
        const val GATES=9
        const val CROSS=10
        const val RUSH=11
    }

    private val e get()=w.enemies
    private val p get()=w.players
    val field=EncounterField()
    val missiles=SiegeMissiles()

    fun clear() { field.clear(); missiles.life.fill(0) }

    fun think(i:Int,target:Int,scale:Float):Boolean {
        val type=e.type[i]
        if (e.elite[i]==Elite.TETHERED || type==Bestiary.CORE) return false
        if(target<0) return true
        val phase=e.battlePhase[i]
        val age=e.phaseTicks[i]
        val t=target
        e.kx[i]=0f; e.ky[i]=0f
        when(type) {
            Bestiary.HEXARCH -> gunner(i,t,scale,phase,w.stage==45)
            Bestiary.LANCER -> rammer(i,t,phase)
            Bestiary.APIARY -> brood(i,t,phase)
            Bestiary.GYRE -> maze(i,t,phase)
            Bestiary.RAMPART -> artillery(i,t,phase)
            Bestiary.PENDULUM -> twins(i,t,phase)
            Bestiary.LATTICE -> slipstream(i,t,phase)
            Bestiary.SOWER -> controller(i,t,phase)

            else -> return false
        }
        val r=Bestiary.of(type).radius
        e.x[i]=e.x[i].coerceIn(r,ARENA_W-r)
        e.y[i]=e.y[i].coerceIn(r,ARENA_H-r)
        return true
    }

    // Attack clocks are independent of hull and regular-wave multipliers.
    private val tempo get() = BossCombatTempo.of(w.difficulty)
    private fun warning() = tempo.warning
    private fun recover() = tempo.recovery

    private fun capacity(i:Int,phase:Int) = e.maxHp[i]*Rules.shieldLayerShare*phase
    fun shieldFraction(i:Int):Float = (e.reserve[i]/capacity(i,e.battlePhase[i])).coerceIn(0f,1f)
    fun absorbPlate(i:Int,damage:Float):Float {
        val used=min(e.reserve[i],damage)
        e.reserve[i]-=used
        return damage-used
    }

    private fun lock(i:Int,t:Int,lead:Float) {
        val maxStep=p.moveSpeed(t)*TICK_SECONDS
        val tx=p.x[t]+(p.x[t]-p.prevX[t]).coerceIn(-maxStep,maxStep)*TICK_HZ*lead
        val ty=p.y[t]+(p.y[t]-p.prevY[t]).coerceIn(-maxStep,maxStep)*TICK_HZ*lead
        e.angle[i]=atan2(ty-e.y[i],tx-e.x[i])
    }
    private fun step(i:Int,heading:Float,speed:Float) {
        e.x[i]+=cos(heading)*speed*TICK_SECONDS; e.y[i]+=sin(heading)*speed*TICK_SECONDS
    }
    /** Prefer a legal lateral move, then its two perpendicular alternatives.
     * Never teleport through a boundary just to escape a player's shot. */
    private fun maneuver(i:Int,heading:Float,speed:Float,avoidPanels:Boolean=false) {
        val r=Bestiary.of(e.type[i]).radius+3f
        for(k in 0..2) {
            val a=heading+when(k){1->PI.toFloat()/2;2->-PI.toFloat()/2;else->0f}
            val nx=e.x[i]+cos(a)*speed*TICK_SECONDS
            val ny=e.y[i]+sin(a)*speed*TICK_SECONDS
            if(nx !in r..(ARENA_W-r) || ny !in r..(ARENA_H-r))continue
            if(avoidPanels && field.contact(e.x[i],e.y[i],nx,ny,r)>=0)continue
            e.x[i]=nx;e.y[i]=ny;return
        }
        // At a corner, take a small step inward rather than staying pinned.
        val a=atan2(ARENA_H*.5f-e.y[i],ARENA_W*.5f-e.x[i])
        val nx=e.x[i]+cos(a)*speed*TICK_SECONDS
        val ny=e.y[i]+sin(a)*speed*TICK_SECONDS
        if(!avoidPanels || field.contact(e.x[i],e.y[i],nx,ny,r)<0){e.x[i]=nx;e.y[i]=ny}
    }

    private fun flank(i:Int,t:Int,speed:Float,side:Int,avoidPanels:Boolean=false) {
        val dx=p.x[t]-e.x[i];val dy=p.y[t]-e.y[i]
        val distance=hypot(dx,dy)
        val a=atan2(dy,dx)
        val phase=e.battlePhase[i]
        // A periodic close-pressure surge in later phases changes footwork, not HP or damage.
        val rage=phase>=2 && (e.phaseTicks[i]/180)%3==2
        val desired=tempo.preferredRange(phase,rage)
        val minimum=Bestiary.of(e.type[i]).radius+Balance.PLAYER_RADIUS+26f
        val angle=a+side*when{
            distance>desired+42f -> .30f+.07f*(3-tempo.ordinal)
            distance<minimum -> 2.45f
            distance<desired-60f -> if(tempo.ordinal>=2 || rage)1.65f else 2.05f
            else -> 1.35f
        }
        maneuver(i,angle,speed*(if(rage)1.12f else 1f),avoidPanels)
    }

    private fun fan(i:Int,angle:Float,count:Int,spread:Float,speed:Float) {
        val r=Bestiary.of(e.type[i]).radius
        for(k in 0 until count){
            val a=angle+(k-(count-1)*.5f)*spread
            w.spawnHostile(e.x[i]+cos(a)*r,e.y[i]+sin(a)*r,a,speed,e.type[i])
        }
    }

    private fun gunner(i:Int,t:Int,scale:Float,phase:Int,battery:Boolean) {
        val warn=warning()
        val burst=if(phase==1)0 else if(phase==2)10 else 20
        val period=warn+burst+tempo.pressureRecovery(phase)+(if(battery)8 else 0)
        val age=e.phaseTicks[i]-1
        val beat=age%period
        val side=if((age/period+e.id[i])%2==0)1 else -1
        val speed=(Bestiary.of(e.type[i]).speed*Rules.gunnerSpeedMultiplier*scale*tempo.motion).coerceIn(120f,290f)
        if(beat<warn/2 || beat>warn+burst)flank(i,t,speed,side)
        if(beat<warn/2)lock(i,t,Rules.aimLeadSeconds*tempo.lead)
        e.signal[i]=if(beat<=warn+burst)(if(battery) CROSS else AIM)else EXPOSED
        e.cue[i]=if(beat<warn)(beat+1f)/warn else 0f
        if(beat==warn || phase>=2 && beat==warn+10 || phase==3 && beat==warn+20){
            // A locked shot teaches a sidestep; subsequent shots bracket the old lane.
            val sweep=if(beat==warn)0f else if(beat==warn+10)side*.16f else -side*.20f
            val aim=e.angle[i]+sweep
            fan(i,aim,if(battery)3 else 1,.23f,if(battery)315f else 260f)
            if(battery)fan(i,aim+PI.toFloat(),3,.23f,285f)
        }
    }

    private fun rammer(i:Int,t:Int,phase:Int) {
        val warn=tempo.lancerWarning()
        val run=45+phase*6
        val impact=if(phase>=2)24 else 0
        val restTicks=impact+recover()+20
        if(e.phaseTicks[i]==1)e.timer[i]=0
        val beat=e.timer[i]++%(warn+run+restTicks)
        when {
            beat<warn -> {
                if(beat<(if(tempo.ordinal>=2)warn*3/4 else warn/2))lock(i,t,Rules.aimLeadSeconds*tempo.lead*(1f+.18f*phase))
                e.signal[i]=AIM;e.cue[i]=(beat+1f)/warn
            }
            beat<warn+run -> {
                e.signal[i]=RUSH;e.cue[i]=0f
                step(i,e.angle[i],tempo.lancerSpeed(phase))
                val r=Bestiary.of(Bestiary.LANCER).radius
                if(e.x[i]<=r || e.x[i]>=ARENA_W-r || e.y[i]<=r || e.y[i]>=ARENA_H-r)e.timer[i]=warn+run
            }
            else -> {
                val rest=beat-warn-run
                e.signal[i]=if(rest<impact) IMPACT else EXPOSED
                e.cue[i]=if(rest<impact) .8f+.2f*rest/impact else 0f
                if(rest==0 && phase==3) {
                    fan(i,e.angle[i]+PI.toFloat()/2,3,.32f,180f)
                    fan(i,e.angle[i]-PI.toFloat()/2,3,.32f,180f)
                }
                if(rest<impact)for(j in 0 until w.playerCount)if(p.alive(j)&&!w.remote[j]){
                    val dx=p.x[j]-e.x[i];val dy=p.y[j]-e.y[i]
                    val push=PendulumWave.displacement(e.cue[i],dx,dy)
                    p.x[j]=(p.x[j]+dx*push).coerceIn(Balance.PLAYER_RADIUS,ARENA_W-Balance.PLAYER_RADIUS)
                    p.y[j]=(p.y[j]+dy*push).coerceIn(Balance.PLAYER_RADIUS,ARENA_H-Balance.PLAYER_RADIUS)
                }
                // Get off the wall after the punish window; do not loop into zero-length charges.
                if(rest>=impact+recover()/2){
                    val toward=atan2(ARENA_H*.5f-e.y[i],ARENA_W*.5f-e.x[i])
                    maneuver(i,toward,135f*tempo.motion*(if(tempo.ordinal==3)1.35f else 1f))
                }
            }
        }
    }

    /** The live count is scoped to this hive, including surviving drones from earlier phases. */
    fun guards(i:Int):Int {
        var count=0
        for(j in 0 until e.count) if(e.hp[j]>0 && e.type[j]==Bestiary.DRONE && e.pattern[j]==e.id[i]) count++
        return count
    }
    private fun brood(i:Int,t:Int,phase:Int) {
        val age=e.phaseTicks[i]
        val warn=warning()
        val period=tempo.broodVolleyTicks(phase)
        val beat=(age-1)%period
        val side=if(((age-1)/period)%2==0)1 else -1
        flank(i,t,(105f+phase*14f)*tempo.motion,side)
        if(age==1)e.reserve[i]=1f
        val live=guards(i)
        // Unlimited replenishment over time, but bounded concurrent entities and shots.
        // Repeated waves cannot reset the original six-second shield window.
        if(age>=warn && (age-warn)%tempo.broodSummonTicks(phase)==0){
            val count=minOf(tempo.broodWave(phase),
                (tempo.broodLimit(phase)-live).coerceAtLeast(0),
                (MAX_ENEMIES-20-e.count).coerceAtLeast(0))
            for(k in 0 until count){
                val angle=k*2f*PI.toFloat()/count+age*.018f
                val j=w.spawnEnemy(Bestiary.DRONE,(e.x[i]+cos(angle)*92).coerceIn(14f,ARENA_W-14),(e.y[i]+sin(angle)*92).coerceIn(14f,ARENA_H-14))
                if(j>=0){
                    e.pattern[j]=e.id[i];e.signal[j]=BROOD
                    e.battlePhase[j]=phase
                    // Stagger the initial volley rather than putting the whole swarm on one tick.
                    e.timer[j]=12+(k*7)%tempo.broodDroneVolleyTicks(phase)
                    val cap=6f+phase*3f+w.stage*.18f
                    e.hp[j]=min(e.hp[j],cap);e.maxHp[j]=e.hp[j]
                }
            }
        }
        val remaining=guards(i)
        if(age>warn && (remaining==0 || age>=warn+6*TICK_HZ))e.reserve[i]=0f
        val guarded=age<warn || (e.reserve[i]>0f && remaining>0)
        e.signal[i]=if(guarded)BROOD else EXPOSED
        val aimTicks=minOf(warn,period-12)
        if(beat<aimTicks/2)lock(i,t,.22f*tempo.lead)
        e.cue[i]=if(beat<aimTicks)(beat+1f)/aimTicks else 0f
        if(beat==aimTicks)fan(i,e.angle[i],phase*2+1+tempo.ordinal,.21f,195f)
    }

    private fun destination(i:Int,t:Int,far:Boolean) {
        val radius=Bestiary.of(e.type[i]).radius+18f
        var best=-Float.MAX_VALUE
        // At maze creation, assess the upcoming armed geometry. Candidate room centers
        // and interior offsets are safe from panel overlap and allow useful firing lanes.
        for(k in 0 until (if(far)90 else 8)){
            val a=k*PI.toFloat()/4+e.id[i]*.32f
            val room=k%18
            val offset=k/18
            val x=if(far) (room%6+.5f)*ARENA_W/6+when(offset){1->70f;2->-70f;else->0f} else (e.x[i]+cos(a)*270).coerceIn(radius,ARENA_W-radius)
            val y=if(far) (room/6+.5f)*ARENA_H/3+when(offset){3->60f;4->-60f;else->0f} else (e.y[i]+sin(a)*270).coerceIn(radius,ARENA_H-radius)
            val travel=hypot(x-e.x[i],y-e.y[i])
            if(travel<140f || x !in radius..ARENA_W-radius || y !in radius..ARENA_H-radius)continue
            if(far && field.contact(x,y,x,y,radius)>=0)continue
            var safe=Float.MAX_VALUE
            for(j in 0 until w.playerCount)if(p.alive(j))safe=min(safe,hypot(x-p.x[j],y-p.y[j]))
            if(safe<radius+Balance.PLAYER_RADIUS+35f)continue
            val desired=tempo.preferredRange(e.battlePhase[i])
            val score=if(far){
                val sight=field.contact(x,y,p.x[t],p.y[t],Balance.HOSTILE_RADIUS)<0
                (if(sight)1500f else 0f)-abs(hypot(x-p.x[t],y-p.y[t])-desired)+min(travel,700f)*.12f
            }else 1000f-abs(hypot(x-p.x[t],y-p.y[t])-desired)
            if(score>best){best=score;e.markX[i]=x;e.markY[i]=y}
        }
        if(best==-Float.MAX_VALUE){e.markX[i]=e.x[i];e.markY[i]=e.y[i]}
    }

    private fun teleport(i:Int){
        val keepOut=Bestiary.of(e.type[i]).radius+Balance.PLAYER_RADIUS+12f
        for(j in 0 until w.playerCount)if(p.alive(j) && hypot(p.x[j]-e.markX[i],p.y[j]-e.markY[i])<keepOut)return
        e.x[i]=e.markX[i];e.y[i]=e.markY[i];e.prevX[i]=e.x[i];e.prevY[i]=e.y[i]
    }
    private fun maze(i:Int,t:Int,phase:Int) {
        val cycle=Rules.warningTicks+recover()*2+70-phase*9
        if(e.phaseTicks[i]==1 || e.timer[i]>=cycle){
            e.pattern[i]=w.rng.int(1,250);e.timer[i]=0
            field.configure(Bestiary.GYRE,phase,e.pattern[i],Rules.warningTicks)
            destination(i,t,true)
        }
        val age=++e.timer[i]
        field.configure(Bestiary.GYRE,phase,e.pattern[i],age)
        e.signal[i]=MAZE
        if(age==Rules.warningTicks){
            val r=Bestiary.of(Bestiary.GYRE).radius
            if(field.contact(e.markX[i],e.markY[i],e.markX[i],e.markY[i],r)<0)teleport(i)
            lock(i,t,.15f*tempo.lead)
        }
        if(age>Rules.warningTicks+24){
            val side=if(e.pattern[i]%2==0)1 else -1
            flank(i,t,(115f+phase*18f)*tempo.motion,side,true)
        }
        e.cue[i]=if(age<Rules.warningTicks)age.toFloat()/Rules.warningTicks else 0f
        if(age==Rules.warningTicks+15 || phase>=2 && age==Rules.warningTicks+34)
            fan(i,e.angle[i],phase*2-1,.22f,180f)
    }

    private fun artillery(i:Int,t:Int,phase:Int){
        if(e.phaseTicks[i]==1)e.reserve[i]=capacity(i,phase)
        val warn=warning()
        val period=warn+tempo.pressureRecovery(phase)+30
        val beat=(e.phaseTicks[i]-1)%period
        if(beat==0){
            val lead=.18f*tempo.lead*TICK_HZ
            val cap=p.moveSpeed(t)*TICK_SECONDS
            e.markX[i]=(p.x[t]+(p.x[t]-p.prevX[t]).coerceIn(-cap,cap)*lead).coerceIn(0f,ARENA_W)
            e.markY[i]=(p.y[t]+(p.y[t]-p.prevY[t]).coerceIn(-cap,cap)*lead).coerceIn(0f,ARENA_H)
            lock(i,t,.18f*tempo.lead)
        }
        if(beat>warn+14){
            val side=if(e.phaseTicks[i]/period%2==0)1 else -1
            flank(i,t,95f*tempo.motion,side)
        }
        field.fortify(e.x[i],e.y[i],phase,e.phaseTicks[i])
        e.signal[i]=PLATES
        e.cue[i]=if(beat<warn)(beat+1f)/warn else 0f
        if(beat==warn){
            val radius=65f+8*phase
            for(j in 0 until w.playerCount)if(p.alive(j)&&p.invuln[j]==0&&hypot(p.x[j]-e.markX[i],p.y[j]-e.markY[i])<radius)
                w.hurtPlayer(j,Cause.shot(Bestiary.RAMPART),allowRam=false)
            for(k in 0 until phase*2+2)w.spawnHostile(e.markX[i],e.markY[i],k*2f*PI.toFloat()/(phase*2+2),135f,Bestiary.RAMPART)
            if(phase>=2)missiles.launch(e.x[i],e.y[i],e.angle[i],t)
        }
        if(phase==3 && beat==warn+24)missiles.launch(e.x[i],e.y[i],e.angle[i]+.7f,t)
    }

    private fun twins(i:Int,t:Int,phase:Int){
        if(e.phaseTicks[i]==1 && phase==1)e.pattern[i]=if(e.x[i]<ARENA_W*.5f)0 else 1
        val direction=if((e.phaseTicks[i]/210)%2==0)1f else -1f
        e.aux[i]+=direction*(.85f+.18f*phase)*tempo.motion*TICK_SECONDS
        val tx=ARENA_W*.5f+cos(e.aux[i])*520f
        val ty=ARENA_H*.5f+sin(e.aux[i])*260f
        val distance=hypot(tx-e.x[i],ty-e.y[i])
        if(distance>5f)maneuver(i,atan2(ty-e.y[i],tx-e.x[i]),min(distance*TICK_HZ,225f*tempo.motion))
        val warn=warning()
        val period=warn+recover()+24
        val age=e.phaseTicks[i]-1
        val offset=if(e.pattern[i]==1)18 else 0
        val beat=(age+period-offset)%period
        // Both independently telegraph their own line, staggered rather than one unavoidable crossfire.
        if(beat<warn/2)lock(i,t,.2f*tempo.lead)
        e.signal[i]=if(beat<=warn+10)AIM else EXPOSED
        e.cue[i]=if(beat<warn)(beat+1f)/warn else 0f
        if(beat==warn)fan(i,e.angle[i],if(phase==1)3 else 5,.24f,230f)
        if(phase==3 && beat==warn+10)fan(i,e.angle[i]+(if(e.pattern[i]==0).38f else -.38f),3,.25f,205f)
        // Alternating recovery pulses have the same horizontal safe lanes on host and guest.
        val pulse=beat-warn-12
        if(phase>=2 && ((age+period-offset)/period)%2==0 && pulse in 0..27){
            e.signal[i]=IMPACT
            e.cue[i]=if(pulse<12).52f+.25f*pulse/12 else .8f+.2f*(pulse-12)/15
            if(e.cue[i]>=.79f)for(j in 0 until w.playerCount)if(p.alive(j)&&!w.remote[j]){
                val dx=p.x[j]-e.x[i];val dy=p.y[j]-e.y[i]
                val push=PendulumWave.displacement(e.cue[i],dx,dy)
                val r=Balance.PLAYER_RADIUS
                p.x[j]=(p.x[j]+dx*push).coerceIn(r,ARENA_W-r)
                p.y[j]=(p.y[j]+dy*push).coerceIn(r,ARENA_H-r)
            }
        }
    }

    private fun controller(i:Int,t:Int,phase:Int){
        val age=e.phaseTicks[i]
        if(age==1)e.pattern[i]=w.rng.int(1,250)
        field.configure(Bestiary.SOWER,phase,e.pattern[i],age)
        val warn=warning()
        val period=warn+tempo.pressureRecovery(phase)+18
        val beat=(age-1)%period
        val side=if((age/period)%2==0)1 else -1
        if(beat<warn/2 || beat>warn+10)flank(i,t,(135f+20f*phase)*tempo.motion,side,true)
        if(beat<warn/2)lock(i,t,.22f*tempo.lead)
        e.signal[i]=GATES
        e.cue[i]=if(beat<warn)(beat+1f)/warn else 0f
        if(beat==warn)fan(i,e.angle[i],if(phase==1)1 else 3,.32f,235f)
        if(phase==3 && beat==warn+10)fan(i,e.angle[i]+side*.5f,3,.23f,210f)
    }

    private fun slipstream(i:Int,t:Int,phase:Int){
        val warn=warning()
        val period=warn+tempo.pressureRecovery(phase)+48-phase*5
        val beat=(e.phaseTicks[i]-1)%period
        if(beat==0)destination(i,t,false)
        // The entire landing warning is readable and damageable; no arbitrary mirror immunity.
        e.signal[i]=if(beat<warn)LANDING else EXPOSED
        e.cue[i]=if(beat<warn)(beat+1f)/warn else 0f
        if(beat==warn){teleport(i);lock(i,t,.2f*tempo.lead)}
        if(beat==warn+15)fan(i,e.angle[i],if(phase==1)1 else 3,.22f,195f)
        if(phase==3 && beat==warn+26)fan(i,e.angle[i]+.4f,3,.2f,185f)
        if(beat>warn+36){
            val shots=w.bullets
            // Late-phase sidestep is bounded to recovery and never removes the landing opening.
            if(phase>=2 && w.difficulty.ordinal>=Difficulty.HARD.ordinal)for(k in 0 until shots.count){
                val dx=e.x[i]-shots.x[k];val dy=e.y[i]-shots.y[k]
                val vx=shots.vx[k];val vy=shots.vy[k];val speed2=vx*vx+vy*vy
                if(speed2<1f)continue
                val at=(dx*vx+dy*vy)/speed2
                if(at !in 0f..0.28f || hypot(dx-vx*at,dy-vy*at)>65f)continue
                val evade=atan2(vy,vx)+if(vx*dy-vy*dx>=0)1.57f else -1.57f
                maneuver(i,evade,180f*tempo.motion)
                return
            }
            flank(i,t,130f*tempo.motion,if(e.id[i]%2==0)1 else -1)
        }
    }


}
