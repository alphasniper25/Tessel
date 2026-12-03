package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Account currency is separate from coins and garage credits. Only completed
 * scored runs award it; the same stable skill IDs seed a fresh campaign. */
object ResearchProgress {
    fun cleared(stage:Int,won:Boolean)=if(won)50 else (stage-1).coerceIn(0,49)
    fun reward(stage:Int,bosses:Int,won:Boolean,left:Boolean=false):Int =
        if(left)0 else (cleared(stage,won)*B.Economy.AccountGold.perStage+bosses.coerceIn(0,B.Economy.AccountGold.bossLimit)*B.Economy.AccountGold.perBoss+if(won)B.Economy.AccountGold.victory else 0)
    fun price(mask:Long,id:Int):Int = B.Permanent.OriginalPrices.goldScale*((SkillGraph.nodes[id].price+B.Permanent.OriginalPrices.priceDivisor-1)/B.Permanent.OriginalPrices.priceDivisor + SkillGraph.count(mask)/B.Permanent.OriginalPrices.ownershipStep).coerceAtLeast(B.Permanent.OriginalPrices.minimum)
    fun edgeReached(mask:Long)=SkillSector.entries.any{SkillGraph.owns(mask,it.ordinal*9+8)}
    /** Permanent bonuses are deliberately smaller; temporary purchases retain their full value. */
    fun fillPermanent(mask:Long,out:IntArray){
        SkillGraph.fill(mask,out)
        val divisor = B.Permanent.AccountBonuses.permanentDivisor
        for(b in SkillBonus.entries){val n=out[b.ordinal];out[b.ordinal]=when(b){
            SkillBonus.FREE_REFRESH,SkillBonus.HEAL_POWER->n.coerceAtMost(B.Permanent.AccountBonuses.permanentUtilityLimit)
            SkillBonus.HEALTH->((n+divisor-1)/divisor).coerceAtMost(B.Permanent.AccountBonuses.permanentHpLimit)
            else->(n+divisor-1)/divisor
        }}
    }
    fun bonuses(mask:Long)=IntArray(SkillBonus.entries.size).also{fillPermanent(mask,it)}
    fun fillCombined(mask:Long,starting:Long,out:IntArray){
        val permanent=mask and starting
        SkillGraph.fill(mask and permanent.inv(),out)
        if(permanent!=0L){val base=bonuses(permanent);for(i in out.indices)out[i]+=base[i]}
    }
    fun canBuy(mask:Long,id:Int,stage:Int,cores:Int)=
        SkillGraph.eligible(mask,id,stage)&&cores>=price(mask,id)
    /** Lobby input cannot introduce disconnected permanent skills. */
    fun connectedMask(raw:Long):Long{
        var result=0L
        repeat(SkillGraph.COUNT){
            var next=result
            for(n in SkillGraph.nodes)if(SkillGraph.owns(raw,n.id)&&SkillGraph.connected(result,n.id))next=next or SkillGraph.bit(n.id)
            if(next==result)return result
            result=next
        }
        return result
    }
}
