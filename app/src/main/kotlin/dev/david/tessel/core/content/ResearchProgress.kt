package dev.david.tessel.core.content

/** Account currency is separate from coins and garage credits. Only completed
 * scored runs award it; the same stable skill IDs seed a fresh campaign. */
object ResearchProgress {
    fun cleared(stage:Int,won:Boolean)=if(won)50 else (stage-1).coerceIn(0,49)
    fun reward(stage:Int,bosses:Int,won:Boolean,left:Boolean=false):Int =
        if(left)0 else (cleared(stage,won)*2+bosses.coerceIn(0,10)*5+if(won)25 else 0)
    fun price(mask:Long,id:Int):Int = ((SkillGraph.nodes[id].price+5)/6 + SkillGraph.count(mask)/4).coerceAtLeast(8)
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
