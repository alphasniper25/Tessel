package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import kotlin.math.*

// Authoritative enemy decision loop only. Fixed inputs avoid stage completion and spawn variation.
fun main() {
    val w = World(seed=78)
    w.reset(MAX_PLAYERS,78,Difficulty.IMPOSSIBLE)
    w.spawning=false
    val brains=Brains(w)
    val x=FloatArray(MAX_ENEMIES){ 80f+(it%32)*54f }
    val y=FloatArray(MAX_ENEMIES){ 65f+(it/32)*55f }
    for(i in x.indices) w.enemies.add(100+i,Bestiary.DOT,x[i],y[i],100f)
    for(i in 0 until MAX_BULLETS) {
        val angle=i*.65f
        w.bullets.add(500+i,55f+(i%36)*50f,50f+(i/36)*54f,cos(angle)*550f,sin(angle)*550f,180,1f,4f,0,0)
    }
    val nanos=LongArray(3000)
    for(t in 0 until nanos.size+1500) {
        x.copyInto(w.enemies.x); y.copyInto(w.enemies.y)
        w.adopt(t,50,Phase.FIGHT,0,MAX_PLAYERS,Difficulty.IMPOSSIBLE,-1,0f)
        val start=System.nanoTime()
        brains.think()
        val elapsed=System.nanoTime()-start
        if(t>=1500)nanos[t-1500]=elapsed
    }
    nanos.sort()
    println("enemy thinking,ms,ticks=${nanos.size},median=${nanos[nanos.size/2]/1e6},p95=${nanos[nanos.size*95/100]/1e6}")
}
