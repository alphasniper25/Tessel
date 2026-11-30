package dev.david.tessel.core.content

import dev.david.tessel.core.sim.*
import dev.david.tessel.core.stats.*
import java.util.UUID

/** Deterministic participation assumptions. Calls the identical meter used by the host. */
fun main(){
    val id=UUID(57,1);val inputs=Array(MAX_PLAYERS){PlayerInput()}
    val frames=listOf(TankEvolution.BASIC,TankEvolution.TWIN,TankEvolution.OVERSEER,TankEvolution.OVERLORD,TankEvolution.PRISM,TankEvolution.DREADNOUGHT)
    for(f in frames)for(percent in listOf(35,65,90)){
        val each=Difficulty.entries.map{difficulty->
            val w=World(seed=57);w.reset(1,57,difficulty);w.players.evolution[0]=f
            val meter=CampaignProgress()
            repeat(STAGE_TICKS){t->meter.step(w,inputs,t<STAGE_TICKS*percent/100,0)}
            checkNotNull(meter.receipt(w,id,0)).xp
        }
        check(each.distinct().size==1)
        val xp=each.first();val clears=(CampaignBook.levels.last()+xp-1)/xp
        println("XP frame=$f tier=${f.tier} activity=$percent% xp/clear=$xp clears-to-10=$clears (all four difficulties)")
    }
    val l=Ledger();check(l.buyTankCore().not());l.grantTestCurrency(10000,300)
    check(l.buyTankCore());for(f in OrganicResearch.starters)check(l.unlockTank(f))
    val m=TankSpecializationMap.network(l)
    val first=m.majors.maxOf{kotlin.math.hypot(it.x,it.y)}
    val previous=OrganicResearch.starters.maxOf{val p=TankSpecializationMap.root(it);64f*kotlin.math.hypot(p.x,p.y)}
    check(first<previous*.25f)
    println("Starter extent=$first world units; Build 56 extent=$previous; visible majors=${m.majors.size}.")
}
