package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import kotlin.math.*

// One projectile per independent wave. IDs stagger perception across reaction ticks.
private val idle = Array(MAX_PLAYERS) { PlayerInput() }

private fun dodgeTrial(stage:Int,seed:Int,difficulty:Difficulty):Boolean {
    val w = World(seed=seed.toLong())
    w.reset(1,seed.toLong(),difficulty)
    w.spawning=false
    w.adopt(1,stage,Phase.FIGHT,0,1,difficulty,-1,0f)
    val x=w.players.x[0]+300f
    val y=w.players.y[0]
    val enemy=w.enemies.add(100+seed,Bestiary.DOT,x,y,100f)
    w.bullets.add(900,x-115f,y+(seed%13-6),450f+(seed%5)*30f,0f,75,1f,4f,0,0)
    repeat(35) { w.step(idle) }
    return w.enemies.hp[enemy] == 100f
}

private fun defenseTrial(seed:Int):Int {
    val w=World(seed=seed.toLong())
    w.spawning=false
    w.players.evolution[0]=TankEvolution.MOTHERSHIP
    val p=w.players
    val d=w.droneWing
    w.step(idle)
    val angle=(seed%24)*2f*PI.toFloat()/24f
    val cx=p.x[0]
    val cy=p.y[0]
    // Attackers are already engaged away from the hull. Two escorts face crossing lanes.
    for(i in 0 until DroneWing.LIMIT) {
        d.hp[i]=0
        if(i==0 || i==4) {
            val a=if(i==0)angle else angle+PI.toFloat()/2f
            d.hp[i]=6
            val offset=(if(seed%2==0)1 else -1)*(18+seed%9)
            d.x[i]=cx+cos(a)*42f-sin(a)*offset
            d.y[i]=cy+sin(a)*42f+cos(a)*offset
            d.prevX[i]=d.x[i]; d.prevY[i]=d.y[i]
        }
    }
    for(lane in 0..1) {
        val a=angle+lane*PI.toFloat()/2f
        val speed=285f+seed%6*7f
        w.hostile.add(300+lane,cx+cos(a)*126f,cy+sin(a)*126f,-cos(a)*speed,-sin(a)*speed,80,1f,4f,0,-1)
    }
    var blocks=0
    repeat(36) {
        w.events.clear()
        w.step(idle)
        for(i in 0 until w.events.count) if(w.events.kind[i]==Events.DRONE_BLOCK) blocks++
    }
    return blocks
}

// A target crosses a wing's path at a constant speed. Measure time to first physical impact.
private fun attackTrial(seed:Int):Int {
    val w=World(seed=seed.toLong())
    w.spawning=false
    w.players.evolution[0]=TankEvolution.OVERSEER
    w.step(idle)
    val d=w.droneWing
    val px=w.players.x[0]; val py=w.players.y[0]
    val j=w.spawnEnemy(Bestiary.DOT,px+150f+(seed%12)*3f,py-65f)
    val e=w.enemies
    d.x[0]=px; d.y[0]=py
    for(i in 1 until DroneWing.LIMIT) d.hp[i]=0
    val vy=1.6f+(seed%11)*.08f
    for(t in 1..90) {
        e.prevY[j]=e.y[j]; e.y[j]+=vy
        w.adopt(t,1,Phase.FIGHT,0,1,Difficulty.NORMAL,-1,0f)
        // The wing uses the world's collision grid; measure geometry independently here.
        w.droneWing.step(w,idle)
        val reach=w.players.droneRadius(0)+Bestiary.of(Bestiary.DOT).radius
        if(hypot(d.x[0]-e.x[j],d.y[0]-e.y[j])<=reach) return t
    }
    return 91
}

fun main() {
    for(difficulty in listOf(Difficulty.NORMAL,Difficulty.IMPOSSIBLE)) for(stage in listOf(1,10,25,40,50)) {
        println("dodge,$difficulty,$stage,${(0 until 96).count { dodgeTrial(stage,it,difficulty) }},96")
    }
    val attacks=(0 until 96).map(::attackTrial).sorted()
    println("attack,median-ticks,${attacks[48]},contacts,${attacks.count { it<91 }}")
    val blocks=(0 until 96).map(::defenseTrial)
    println("escort,blocks,${blocks.sum()},192")
    println("escort,both,${blocks.count { it==2 }},96")
}
