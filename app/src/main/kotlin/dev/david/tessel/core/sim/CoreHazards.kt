package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B

import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.Difficulty
import kotlin.math.*

/** Fixed-size final-boss hazard template. No entity allocation and no client hit guessing. */
class CoreHazards(private val w: World) {
    val x=FloatArray(CAP);val y=FloatArray(CAP);private val life=IntArray(CAP)
    private val lastBeamHit=IntArray(MAX_PLAYERS){-TICK_HZ}
    private val guards=IntArray(3){-1}
    fun isGuard(id:Int)=hidden>0 && id in guards
    var count=0;private set
    var shield=0f;private set
    private var shieldMax=0f
    private var quiet=0
    var hidden=0;private set
    var warning=0;private set
    var headX=0f;private set
    var headY=0f;private set
    private var elapsed=0;private var nextBeam=B.Enemies.CoreHazards.initialBeamDelay*TICK_HZ;private var firing=0;private var target=-1;private var form=0;private var waved=false
    val beamActive get()=warning>0 || firing>0 || count>0
    val shieldShare get()=if(shieldMax>0f) (shield/shieldMax).coerceIn(0f,1f) else 0f
    fun reset(){guards.fill(-1);lastBeamHit.fill(-TICK_HZ);count=0;shield=0f;shieldMax=0f;quiet=0;hidden=0;warning=0;headX=0f;headY=0f;elapsed=0;nextBeam=B.Enemies.CoreHazards.initialBeamDelay*TICK_HZ;firing=0;target=-1;form=0;waved=false}
    fun show(s:Float,h:Int,ww:Int,hx:Float,hy:Float,n:Int,xs:FloatArray,ys:FloatArray){shieldMax=1f;shield=s;hidden=h;warning=ww;headX=hx;headY=hy;count=n;xs.copyInto(x,endIndex=n);ys.copyInto(y,endIndex=n)}
    fun openAfterRelay(){shield=0f;quiet=-B.Enemies.Encounters.recoveryTicks}
    fun absorb(damage:Float):Float {if(hidden>0)return 0f;quiet=0;val used=min(shield,damage);shield-=used;return damage-used}
    fun tick(i:Int,phase:Int){
        val e=w.enemies;val p=w.players
        if(phase!=form){reset();form=phase;shieldMax=e.maxHp[i]*B.Enemies.CoreHazards.shieldHullShare;shield=shieldMax}
        elapsed++
        if(++quiet>B.Enemies.CoreHazards.shieldQuietSeconds*TICK_HZ) shield=min(shieldMax,shield+shieldMax/(B.Enemies.CoreHazards.shieldRefillSeconds*TICK_HZ))
        if(hidden>0){
            hidden--
            if((0 until e.count).none { e.hp[it]>0f && e.id[it] in guards }) hidden=0
            if(hidden==0){for(j in 0 until e.count)if(e.id[j] in guards)e.signal[j]=0;shield=0f;quiet=-B.Enemies.Encounters.recoveryTicks;nextBeam=max(nextBeam,B.Enemies.Encounters.recoveryTicks)}
        }
        if(!waved && e.hp[i]<e.maxHp[i]*B.Enemies.CoreHazards.reinforcementHullShare){
            waved=true;hidden=B.Enemies.Encounters.coreObjectiveTicks;warning=0;firing=0;count=0
            val extras=when(w.difficulty){Difficulty.EASY,Difficulty.NORMAL->3;Difficulty.HARD->5;Difficulty.IMPOSSIBLE->7}
            repeat(3+extras){k->
                val a=if(k<3)k*2f*PI.toFloat()/3 else (k-3+.5f)*2f*PI.toFloat()/extras
                val sx=ARENA_W/2+cos(a)*(ARENA_W*.43f)
                val sy=ARENA_H/2+sin(a)*(ARENA_H*.40f)
                val j=w.spawnEnemy(if(k<3)Bestiary.SLAB else Bestiary.PIP,sx,sy)
                if(k<3 && j>=0){
                    guards[k]=e.id[j];e.signal[j]=EncounterDirector.BROOD
                    // Guard targets are a timing objective, not another Impossible-health boss.
                    e.hp[j]=min(e.hp[j],24f+w.stage*.8f);e.maxHp[j]=e.hp[j]
                }
            }
        }
        if(nextBeam>0)nextBeam--
        if(hidden==0 && !beamActive && w.core.strike==CoreFight.STRIKE_NONE && nextBeam==0){
            val pressure=when(w.difficulty){
                dev.david.tessel.core.content.Difficulty.HARD -> .85f
                dev.david.tessel.core.content.Difficulty.IMPOSSIBLE -> .65f
                else -> 1f
            }
            nextBeam=(B.Enemies.CoreHazards.beamInterval*TICK_HZ*pressure).toInt()
            target=w.nearestPlayer(e.x[i],e.y[i],visibleOnly=true); if(target>=0){warning=(TICK_HZ*pressure).toInt();val dx=p.x[target]-e.x[i];val dy=p.y[target]-e.y[i];val d=sqrt(dx*dx+dy*dy).coerceAtLeast(.1f);val at=(d-B.Enemies.CoreHazards.beamLead).coerceAtLeast(0f);headX=e.x[i]+dx/d*at;headY=e.y[i]+dy/d*at}
        }
        if(warning>0 && --warning==0) firing=B.Enemies.CoreHazards.beamSeconds*TICK_HZ
        if(firing>0 && hidden==0){
            firing--
            if(target in 0 until w.playerCount && p.alive(target) && !p.activeKind(target,dev.david.tessel.core.content.TechniqueKind.STEALTH)){
                val lead=when(w.difficulty){Difficulty.HARD->.12f;Difficulty.IMPOSSIBLE->.24f;else->0f}*TICK_HZ
                val cap=p.moveSpeed(target)*TICK_SECONDS
                val tx=(p.x[target]+(p.x[target]-p.prevX[target]).coerceIn(-cap,cap)*lead).coerceIn(0f,ARENA_W)
                val ty=(p.y[target]+(p.y[target]-p.prevY[target]).coerceIn(-cap,cap)*lead).coerceIn(0f,ARENA_H)
                val dx=tx-headX;val dy=ty-headY
                val d=sqrt(dx*dx+dy*dy).coerceAtLeast(.01f)
                val v=min(d,B.Enemies.CoreHazards.beamSpeed*TICK_SECONDS)
                headX+=dx/d*v;headY+=dy/d*v
            }
            if(firing%B.Enemies.CoreHazards.trailStep==0 && count<CAP){x[count]=headX;y[count]=headY;life[count]=B.Enemies.CoreHazards.trailLife*TICK_HZ;count++}
        }
        var j=0
        while(j<count){if(--life[j]<=0){val k=--count;for(q in j until k){x[q]=x[q+1];y[q]=y[q+1];life[q]=life[q+1]};continue};j++}
        for(a in 0 until w.playerCount){
            if(!p.alive(a)||p.invuln[a]>0 || w.tick-lastBeamHit[a]<TICK_HZ)continue
            for(k in 0 until count){val dx=p.x[a]-x[k];val dy=p.y[a]-y[k];val r=RADIUS+Balance.PLAYER_RADIUS*.65f
                if(dx*dx+dy*dy<r*r){lastBeamHit[a]=w.tick;w.hurtPlayer(a,Cause.shot(Bestiary.CORE),if(w.difficulty==dev.david.tessel.core.content.Difficulty.EASY)B.Enemies.CoreHazards.easyHit else B.Enemies.CoreHazards.otherHit,allowRam=false,fixedDamage=true);break}}
        }
    }
    companion object {const val CAP=24;const val RADIUS=20f}
}
