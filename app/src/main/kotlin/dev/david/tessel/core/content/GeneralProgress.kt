package dev.david.tessel.core.content

/** Four independent repeatable lanes. Each layer has eight Gold upgrades;
 * a Gem gate opens only the next layer of that lane. No additional tokens.
 * Compact counters keep the save and network footprint independent of depth. */
enum class GeneralTrack(val title:String,val effect:ExpansionEffect,val coreId:Int,val angle:Float){
    DAMAGE("Damage",ExpansionEffect.POWER,53,-.42f),
    RATE("Firing / replacement",ExpansionEffect.TEMPO,53,.38f),
    REPAIR("Repair",ExpansionEffect.REPAIR,35,1.52f),
    MOVEMENT("Movement",ExpansionEffect.MOBILITY,44,2.77f);
}
object GeneralProgress{
    const val PER_LAYER=8
    const val MAX_RANK=1_000_000
    const val MAX_EFFECTIVE=255
    val tracks=GeneralTrack.entries
    fun layer(rank:Int)=rank/PER_LAYER
    fun valid(rank:Int,gates:Int)=rank in 0..MAX_RANK&&gates in (layer(rank)+if(rank%PER_LAYER==0)0 else 1)..(layer(rank)+if(rank<MAX_RANK)1 else 0)
    fun goldPrice(rank:Int):Int{
        val n=rank.toLong().coerceIn(0,MAX_RANK.toLong())
        return (120+20*n+n*n/8).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
    fun gemPrice(gates:Int):Int{
        val n=gates.toLong().coerceIn(0,MAX_RANK.toLong()/PER_LAYER+1)
        return (6+4*n+n*n/3).coerceAtMost(PassiveExpansion.MAX_GEMS.toLong()).toInt()
    }
    fun canGate(mask:Long,track:GeneralTrack,rank:Int,gates:Int,gems:Int)=
        valid(rank,gates)&&rank<MAX_RANK&&rank%PER_LAYER==0&&gates==layer(rank)&&
        (rank>0||SkillGraph.owns(mask,track.coreId))&&gems>=gemPrice(gates)
    fun canRank(rank:Int,gates:Int,gold:Int)=valid(rank,gates)&&rank<MAX_RANK&&rank<gates.toLong()*PER_LAYER&&gold>=goldPrice(rank)
}
