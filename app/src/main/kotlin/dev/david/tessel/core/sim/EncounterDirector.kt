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
        if (e.elite[i]==Elite.TETHERED || type==Bestiary.CORE || type==Bestiary.PENDULUM) return false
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
            Bestiary.LATTICE -> slipstream(i,t,phase)
            Bestiary.SOWER -> {
                if(age==1) e.pattern[i]=w.rng.int(1,250)
                field.configure(type,phase,e.pattern[i],age)
                gunner(i,t,scale*.65f,phase,false)
                e.signal[i]=GATES
            }
            else -> return false
        }
        val r=Bestiary.of(type).radius
        e.x[i]=e.x[i].coerceIn(r,ARENA_W-r)
        e.y[i]=e.y[i].coerceIn(r,ARENA_H-r)
        return true
    }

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
    private fun fan(i:Int,angle:Float,count:Int,spread:Float,speed:Float) {
        val r=Bestiary.of(e.type[i]).radius
        for(k in 0 until count){
            val a=angle+(k-(count-1)*.5f)*spread
            w.spawnHostile(e.x[i]+cos(a)*r,e.y[i]+sin(a)*r,a,speed,e.type[i])
        }
    }

    private fun gunner(i:Int,t:Int,scale:Float,phase:Int,battery:Boolean) {
        val period=if(battery) 140-12*phase else 156-14*phase
        val beat=(e.phaseTicks[i]-1)%period
        val warn=Rules.warningTicks
        val direct=atan2(p.y[t]-e.y[i],p.x[t]-e.x[i])
        if(beat>=warn+14) {
            val switch=if((e.phaseTicks[i]/period)%2==0)1 else -1
            val radius=hypot(p.x[t]-e.x[i],p.y[t]-e.y[i])
            val direction=direct+switch*(if(radius>430f) .7f else if(radius<260f) 2.45f else 1.57f)
            step(i,direction,Bestiary.of(e.type[i]).speed*.6f*Rules.gunnerSpeedMultiplier*scale)
        }
        if(beat<warn/2) lock(i,t,Rules.aimLeadSeconds)
        e.signal[i]=if(beat<=warn+12) (if(battery) CROSS else AIM) else EXPOSED
        e.cue[i]=if(beat<warn) beat.toFloat()/warn else 0f
        if(beat==warn || phase>=2 && beat==warn+12 || phase==3 && beat==warn+24){
            fan(i,e.angle[i],if(battery) 3 else 1,.23f,if(battery) 350f else 225f)
            if(battery) fan(i,e.angle[i]+PI.toFloat(),3,.23f,300f)
            if(!battery && phase==3 && beat==warn) fan(i,e.angle[i]+PI.toFloat(),5,.76f,155f)
        }
    }

    private fun rammer(i:Int,t:Int,phase:Int) {
        val warn=Rules.warningTicks
        val run=45+phase*6
        if(e.phaseTicks[i]==1)e.timer[i]=0
        val beat=e.timer[i]++%(warn+run+Rules.recoveryTicks)
        when {
            beat<warn -> {
                if(beat<warn/2) lock(i,t,Rules.aimLeadSeconds*phase)
                e.signal[i]=AIM; e.cue[i]=(beat+1f)/warn
            }
            beat<warn+run -> {
                e.signal[i]=RUSH; e.cue[i]=0f
                step(i,e.angle[i],520f+80f*phase)
                val r=Bestiary.of(Bestiary.LANCER).radius
                if(e.x[i]<=r || e.x[i]>=ARENA_W-r || e.y[i]<=r || e.y[i]>=ARENA_H-r)e.timer[i]=warn+run
            }
            else -> {
                val rest=beat-warn-run
                e.signal[i]=if(phase>=2 && rest<40) IMPACT else EXPOSED
                e.cue[i]=if(e.signal[i]==IMPACT) .8f+.2f*rest/40f else 0f
                if(rest==0 && phase==3) fan(i,e.angle[i]+PI.toFloat(),5,.42f,180f)
                if(e.signal[i]==IMPACT) for(j in 0 until w.playerCount) if(p.alive(j)&&!w.remote[j]){
                    val dx=p.x[j]-e.x[i];val dy=p.y[j]-e.y[i]
                    val push=PendulumWave.displacement(e.cue[i],dx,dy)
                    p.x[j]=(p.x[j]+dx*push).coerceIn(Balance.PLAYER_RADIUS,ARENA_W-Balance.PLAYER_RADIUS)
                    p.y[j]=(p.y[j]+dy*push).coerceIn(Balance.PLAYER_RADIUS,ARENA_H-Balance.PLAYER_RADIUS)
                }
            }
        }
        if(beat==warn-1 && phase>=2)fan(i,e.angle[i]+PI.toFloat(),3,.35f,150f)
    }

    /** The count is scoped to this hive. Each phase pays for one finite brood. */
    fun guards(i:Int):Int {
        var count=0
        for(j in 0 until e.count) if(e.hp[j]>0 && e.type[j]==Bestiary.DRONE && e.pattern[j]==e.id[i]) count++
        return count
    }
    private fun brood(i:Int,t:Int,phase:Int) {
        val angle=atan2(p.y[t]-e.y[i],p.x[t]-e.x[i])
        step(i,angle+1.57f,46f+phase*6f)
        if(e.phaseTicks[i] == Rules.warningTicks){
            val count=when(phase){1->Rules.waveBase;2->(Rules.waveBase+Rules.waveFinal)/2;else->Rules.waveFinal}
            for(k in 0 until count){
                val angle=k*2f*PI.toFloat()/count
                val j=w.spawnEnemy(Bestiary.DRONE,(e.x[i]+cos(angle)*92).coerceIn(14f,ARENA_W-14),(e.y[i]+sin(angle)*92).coerceIn(14f,ARENA_H-14))
                if(j>=0){e.pattern[j]=e.id[i];e.signal[j]=BROOD}
            }
        }
        e.signal[i]=if(e.phaseTicks[i]<Rules.warningTicks || guards(i)>0) BROOD else EXPOSED
        e.cue[i]=if(e.phaseTicks[i]<Rules.warningTicks)e.phaseTicks[i].toFloat()/Rules.warningTicks else 0f
        if(e.phaseTicks[i]%(155-15*phase)==0){lock(i,t,.12f);fan(i,e.angle[i],phase*2-1,.24f,170f)}
    }

    private fun destination(i:Int,t:Int,far:Boolean) {
        val radius=Bestiary.of(e.type[i]).radius+18f
        var best=-1f
        for(k in 0 until 8){
            val a=k*PI.toFloat()/4+e.id[i]*.32f
            val x=if(far) (if(p.x[t]<ARENA_W*.5f)ARENA_W-125f else 125f) else (e.x[i]+cos(a)*270).coerceIn(radius,ARENA_W-radius)
            val y=if(far) ARENA_H*(.18f+.09f*k) else (e.y[i]+sin(a)*270).coerceIn(radius,ARENA_H-radius)
            if(!far && hypot(x-e.x[i],y-e.y[i])<140f)continue
            var safe=Float.MAX_VALUE
            for(j in 0 until w.playerCount)if(p.alive(j))safe=min(safe,hypot(x-p.x[j],y-p.y[j]))
            if(safe>best){best=safe;e.markX[i]=x;e.markY[i]=y}
        }
        if(best<radius+Balance.PLAYER_RADIUS){e.markX[i]=e.x[i];e.markY[i]=e.y[i]}
    }
    private fun teleport(i:Int){
        val keepOut=Bestiary.of(e.type[i]).radius+Balance.PLAYER_RADIUS+12f
        for(j in 0 until w.playerCount)if(p.alive(j) && hypot(p.x[j]-e.markX[i],p.y[j]-e.markY[i])<keepOut)return
        e.x[i]=e.markX[i];e.y[i]=e.markY[i];e.prevX[i]=e.x[i];e.prevY[i]=e.y[i]
    }
    private fun maze(i:Int,t:Int,phase:Int) {
        if(e.phaseTicks[i]==1){e.pattern[i]=0;e.timer[i]=0}
        if(e.pattern[i]==0 && e.hp[i]<e.maxHp[i]*(if(phase==1)1f else if(phase==2) .68f else .35f)){
            e.pattern[i]=w.rng.int(1,250);destination(i,t,true)
        }
        if(e.pattern[i]!=0){
            e.timer[i]++
            if(e.timer[i]==Rules.warningTicks)teleport(i)
            field.configure(Bestiary.GYRE,phase,e.pattern[i],e.timer[i])
            e.signal[i]=MAZE
        }else e.signal[i]=EXPOSED
        e.cue[i]=0f
        if(e.phaseTicks[i]%(150-phase*15)==0){lock(i,t,0f);fan(i,e.angle[i],phase,.20f,155f)}
    }

    private fun artillery(i:Int,t:Int,phase:Int){
        if(e.phaseTicks[i]==1)e.reserve[i]=capacity(i,phase)
        field.fortify(e.x[i],e.y[i],phase,e.phaseTicks[i])
        val period=170-20*phase
        val beat=(e.phaseTicks[i]-1)%period
        if(beat==0){
            e.markX[i]=p.x[t];e.markY[i]=p.y[t];lock(i,t,.1f)
        }
        e.signal[i]=PLATES
        e.cue[i]=if(beat<Rules.warningTicks)(beat+1f)/Rules.warningTicks else 0f
        if(beat==Rules.warningTicks){
            val radius=65f+8*phase
            for(j in 0 until w.playerCount)if(p.alive(j)&&p.invuln[j]==0&&hypot(p.x[j]-e.markX[i],p.y[j]-e.markY[i])<radius)
                w.hurtPlayer(j,Cause.shot(Bestiary.RAMPART),allowRam=false)
            for(k in 0 until phase*2+2)w.spawnHostile(e.markX[i],e.markY[i],k*2f*PI.toFloat()/(phase*2+2),135f,Bestiary.RAMPART)
            if(phase>=2)missiles.launch(e.x[i],e.y[i],e.angle[i],t)
        }
        if(phase==3 && beat==Rules.warningTicks+24)missiles.launch(e.x[i],e.y[i],e.angle[i]+.7f,t)
    }

    private fun slipstream(i:Int,t:Int,phase:Int){
        val period=190-24*phase
        val beat=(e.phaseTicks[i]-1)%period
        if(beat==0)destination(i,t,false)
        e.signal[i]=when {beat<Rules.warningTicks/2 -> MIRROR;beat<Rules.warningTicks -> LANDING;else -> EXPOSED}
        e.cue[i]=if(beat<Rules.warningTicks)(beat+1f)/Rules.warningTicks else 0f
        if(beat==Rules.warningTicks)teleport(i)
        if(beat==Rules.warningTicks+15){lock(i,t,0f);fan(i,e.angle[i],1,.1f,130f)}
        if(beat>Rules.warningTicks+36){
            val shots=w.bullets
            for(k in 0 until shots.count){
                val dx=e.x[i]-shots.x[k];val dy=e.y[i]-shots.y[k]
                val vx=shots.vx[k];val vy=shots.vy[k];val speed2=vx*vx+vy*vy
                if(speed2<1f)continue
                val at=(dx*vx+dy*vy)/speed2
                if(at !in 0f..0.36f || hypot(dx-vx*at,dy-vy*at)>65f)continue
                val evade=atan2(vy,vx)+if(vx*dy-vy*dx>=0)1.57f else -1.57f
                step(i,evade,105f+40f*phase)
                return
            }
            step(i,e.angle[i]+1.57f,50f*phase)
        }
    }
}
