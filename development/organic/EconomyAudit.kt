package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.RunEntry

fun main(){
    val l=Ledger()
    l.grantTestCurrency(1_000_000,100000)
    l.record(RunEntry(1,Difficulty.NORMAL,50,1000,10,10,100,10,1,-1,false,100,10,0,0,0,10,true))
    val start=l.gold
    for(s in SkillSector.entries)for(i in listOf(0,1,3,6,8))check(l.buyResearch(s.ordinal*9+i))
    println("One 30-node route to six historical sector ends costs ${start-l.gold} Gold.")
    repeat(60){for(n in SkillGraph.nodes)l.buyResearch(n.id)}
    println("Full permanent core costs ${start-l.gold} Gold.")
    val gold=l.gold;val gems=l.gems
    repeat(B.Organic.generalCycleLayers){layer->
        for(t in GeneralTrack.entries){check(l.buyLayer(t));repeat(GeneralProgress.PER_LAYER){check(l.buyRepeat(t))}}
        println("All seven tracks at layer ${layer+1}: ${gold-l.gold} Gold, ${gems-l.gems} Gems.")
    }
    check(l.prestige(null,0))
    for(r in 0..B.Organic.prestigeCap){
        val counts=OrganicResearch.prestigeCounts(r)
        println("Prestige $r grants $counts counts; universal power=${100*PassiveExpansion.percent(counts,0)}%, exact-type power=${100*PassiveExpansion.percent(counts,PassiveExpansion.frameId(TankEvolution.TWIN))}%.")
    }
    val f=TankEvolution.TWIN;val prior=l.gems
    check(l.buyTankCore());check(l.unlockTank(f))
    check(l.expansionProfile.techniqueRank(f)==1)
    for(n in 2..B.Organic.abilityMilestone)check(l.buyTankResearch(f,Techniques.rankId(f,n)))
    for(cycle in 0 until B.Organic.prestigeCap){
        val wallet=l.gems
        for(e in TankMastery.effects){
            val last=TankMastery.lastRank(l.tankRings(f))
            for(n in l.masteryRank(f,e)+1..last){
                if((n-1)%TankMastery.PER_LAYER==0)check(l.buyTankResearch(f,TankMastery.id(f,e,(n-1)/TankMastery.PER_LAYER+1,true)))
                check(l.buyTankResearch(f,TankMastery.id(f,e,n)))
            }
        }
        for(n in TankFitting.rank(f,l.expansions)+1..TankMastery.lastRank(l.tankRings(f)))check(l.buyTankResearch(f,TankFitting.id(f,n)))
        val run=java.util.UUID.randomUUID();check(l.campaign.begin(run));repeat(4){check(l.campaign.award(dev.david.tessel.core.stats.StageReceipt(run,it+1,f,40,0,0),0))}
        check(l.prestige(f,cycle));println("Twin prestige ${cycle+1}: cycle mastery ${wallet-l.gems} Gems, cumulative ${prior-l.gems} Gems.")
    }
}
