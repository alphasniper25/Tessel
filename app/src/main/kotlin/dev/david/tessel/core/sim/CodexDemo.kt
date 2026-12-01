package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import kotlin.math.*

/** An isolated, deterministic eight-second combat loop using the actual game rules.
 * No saves, ledger, network, account or live game World are accessed. */
class CodexDemo(val frame:TankEvolution,private val enemyType:Int?=null,val upgrade:Int?=null) {
    companion object { const val LOOP_TICKS=8*TICK_HZ }
    val world=World(seed=721L)
    private val input=Array(MAX_PLAYERS){PlayerInput()}
    var loops=0;private set
    var lastDamage=0; private set
    var projectileHit=false; private set
    var ranked=false; private set
    init { reset() }
    private fun reset() {
        world.reset(seed=721L)
        world.spawning=false
        world.practice=false // preserve actual melee contact mechanics
        world.invincible=enemyType==null
        world.players.evolution[0]=frame
        world.players.maxHp[0]=Balance.PLAYER_HP+frame.hullBonus
        world.players.hp[0]=world.players.maxHp[0]
        world.players.x[0]=ARENA_W*.43f;world.players.y[0]=ARENA_H*.5f
        world.players.remember()
        world.devSpeed.fill(if(enemyType==null).65f else 1f)
        lastDamage=0
        if(upgrade!=null){
            world.devSetUpgrade(upgrade,if(ranked)1 else 0)
            if(Upgrades.amount(upgrade,UpgradeStat.HEAL)>0 || upgrade==Upgrades.REGEN){
                world.players.hp[0]=1
                world.players.coins[0]=100
                if(upgrade==Upgrades.REGEN)world.players.regenProgress[0]=world.players.regenIntervalTicks(0)-90
            }
        }
        if(enemyType==Bestiary.CORE)world.core.begin()
        world.devHealth.fill(1f)
        input[0].clear()
        if(enemyType==null){for(i in 0..3)spawn(i)}else spawn(2)
    }
    private fun spawn(i:Int) {
        val a=(i%5-2)*.40f
        val reach=if(enemyType!=null && Bestiary.of(enemyType).move==Move.BOUNCE)Bestiary.of(enemyType).radius+12f
            else if(enemyType!=null)120f else if(frame.melee)100f else if(frame.drones)175f else 230f
        val px=world.players.x[0];val py=world.players.y[0]
        val j=world.spawnEnemy(enemyType?:if(i%3==0)Bestiary.SLAB else Bestiary.PIP,
            (px+cos(a)*reach).coerceIn(50f,ARENA_W-50f),(py+sin(a)*reach).coerceIn(50f,ARENA_H-50f))
        if(j>=0){
            val e=world.enemies
            if(enemyType!=null && Bestiary.of(enemyType).move==Move.PARK){
                // The normal parking destination can be at the opposite edge of the arena.
                e.vx[j]=e.x[j];e.vy[j]=e.y[j]
            }
            e.hp[j]*=1.5f;e.maxHp[j]=e.hp[j]
        }
    }
    /** Returns true when the visual effects should reset to begin a fresh loop. */
    fun advance(ticks:Int=2):Boolean {
        var resetLoop=false
        world.events.clear()
        repeat(ticks.coerceIn(1,8)) {
            if(world.over || world.tick>=if(upgrade==null)LOOP_TICKS else LOOP_TICKS/2){
                if(upgrade!=null)ranked=!ranked
                reset();loops++;resetLoop=true
            }
            if(world.tick%45==0 && world.enemies.count<(if(enemyType==null)4 else 1))spawn(world.tick/45)
            val p=world.players;val e=world.enemies
            val px=p.x[0];val py=p.y[0]
            var nearest=-1;var best=Float.MAX_VALUE
            for(i in 0 until e.count){val dx=e.x[i]-px;val dy=e.y[i]-py;val d=dx*dx+dy*dy;if(d<best){best=d;nearest=i}}
            val out=input[0];out.clear()
            if(nearest>=0){
                val dx=e.x[nearest]-px;val dy=e.y[nearest]-py
                val d=sqrt(dx*dx+dy*dy).coerceAtLeast(.01f)
                out.aimX=dx/d;out.aimY=dy/d;out.fire=enemyType==null&&!frame.melee
                if(enemyType!=null){
                    // Stay in the firing lane. Approach contact-only enemies that roam away.
                    val def=Bestiary.of(enemyType)
                    if(world.hostile.count>0 && lastDamage==0 && (def.attack==Attack.RING||def.attack==Attack.SPIRAL)){
                        val shots=world.hostile
                        val k=(0 until shots.count).minBy{hypot(shots.x[it]-px,shots.y[it]-py)}
                        val ax=shots.x[k]+shots.vx[k]*.12f-px;val ay=shots.y[k]+shots.vy[k]*.12f-py
                        val distance=hypot(ax,ay).coerceAtLeast(.01f)
                        out.moveX=ax/distance;out.moveY=ay/distance
                    }else if(def.attack==Attack.NONE && !def.boss){
                        out.moveX=out.aimX*.7f;out.moveY=out.aimY*.7f
                    }
                } else if(frame.melee){out.moveX=out.aimX;out.moveY=out.aimY}
                else {
                    val drift=sin(world.tick*.022f)*.33f
                    val retreat=if(d<100f)-.48f else if(d>260f).28f else 0f
                    out.moveX=-out.aimY*drift+out.aimX*retreat
                    out.moveY=out.aimX*drift+out.aimY*retreat
                }
            }
            if(upgrade!=null && world.tick==90 && Upgrades.amount(upgrade,UpgradeStat.HEAL)>0)world.shop.heal(world,0)
            val hp=p.hp[0]
            world.step(input)
            if(p.hp[0]<hp){
                lastDamage=hp-p.hp[0]
                val ev=world.events
                for(i in ev.count-1 downTo 0)if(ev.kind[i]==Events.PLAYER_HIT){
                    projectileHit=ev.ref[i]==1;break
                }
            }
        }
        return resetLoop
    }
}
