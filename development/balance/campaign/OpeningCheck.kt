package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.rng.Rng

/** Unmodified starting profiles. Shop decisions take zero simulation ticks on both builds. */
fun main() {
    println("seed,skill,firstKill,firstShop,firstBuys,firstBoss,clearedBoss")
    for(i in 0 until 96) {
        val seed=80001L+i
        val w=World(seed)
        w.reset(1,seed,Difficulty.EASY)
        val rng=Rng(seed)
        val skill=i%3
        val bot=Agent(skill,i%4,rng)
        val inputs=Array(MAX_PLAYERS){PlayerInput()}
        var kill=-1
        var firstShop=-1
        var buys=0
        var boss=-1
        var clear=false
        while(!w.over && w.tick<60*60*12) {
            if(w.phase==Phase.SHOP) {
                val n=shop(w,0,i%4,skill,rng,false)
                if(firstShop<0){firstShop=w.tick;buys=n}
                if(w.stage==5){clear=true;break}
                w.nextStage()
            }
            bot.drive(w,0,inputs[0])
            if(w.tick%60==0 && w.enemies.count>0)w.activateTechnique(0)
            w.step(inputs)
            if(kill<0 && w.players.kills[0]>0)kill=w.tick
            if(boss<0 && w.boss>=0)boss=w.tick
            w.events.clear()
        }
        println("$seed,$skill,$kill,$firstShop,$buys,$boss,$clear")
    }
}
