package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Append-only track ordinals. The first four counters are exactly the v5
 * ledger lanes; the three new account-economy lanes do not enter Wire 36.
 * All six core sectors have their own major terminal Gem gate. */
enum class GeneralTrack(val title:String,val effect:ExpansionEffect?,val coreId:Int,val angle:Float,val glyph:SkillBonus){
    DAMAGE("Damage",ExpansionEffect.POWER,53,2.83f,SkillBonus.DAMAGE),
    RATE("Firing / replacement",ExpansionEffect.TEMPO,53,2.38f,SkillBonus.FIRE_RATE),
    REPAIR("Repair",ExpansionEffect.REPAIR,35,.52f,SkillBonus.HEAL_POWER),
    MOVEMENT("Movement",ExpansionEffect.MOBILITY,44,1.57f,SkillBonus.SPEED),
    REFRESH("Expansion efficiency",null,8,-2.618f,SkillBonus.REROLL_DISCOUNT),
    FORTUNE("Fortune",null,17,-1.571f,SkillBonus.LUCK),
    TRADE("Trade",null,26,-.524f,SkillBonus.CARD_DISCOUNT);
    val sector get()=SkillGraph.nodes[coreId].sector
    val accountOnly get()=effect==null
}
object GeneralProgress{
    const val LEGACY_TRACKS=4
    const val PER_LAYER=B.Permanent.General.ranksPerLayer
    const val MAX_RANK=B.Permanent.General.rankLimit
    const val MAX_EFFECTIVE=B.Permanent.General.effectiveRankLimit
    val tracks=GeneralTrack.entries
    fun layer(rank:Int)=rank/PER_LAYER
    fun valid(rank:Int,gates:Int)=rank in 0..MAX_RANK&&gates in (layer(rank)+if(rank%PER_LAYER==0)0 else 1)..(layer(rank)+if(rank<MAX_RANK)1 else 0)
    private fun quadraticPrice(n: Long, base: Int, linear: Int, divisor: Int, cap: Int): Int =
        (base + linear * n + n * n / divisor).coerceAtMost(cap.toLong()).toInt()

    fun goldPrice(rank: Int): Int = with(B.Permanent.RepeatGold) {
        quadraticPrice(rank.coerceIn(0, MAX_RANK).toLong(), base, linear, quadraticDivisor, Int.MAX_VALUE)
    }
    fun gemPrice(gates: Int): Int = with(B.Permanent.LayerGems) {
        quadraticPrice(gates.coerceIn(0, MAX_RANK / PER_LAYER + 1).toLong(), base, linear, quadraticDivisor, PassiveExpansion.MAX_GEMS)
    }
    /** Provisional basis-point account bonuses: diminishing returns, small
     * independent ceilings. Exact account prices are calculated by Ledger. */
    fun accountBonusBp(track:GeneralTrack,rank:Int):Int{
        val cap=when(track){GeneralTrack.REFRESH->B.Permanent.AccountBonuses.refreshCeilingBp;GeneralTrack.FORTUNE->B.Permanent.AccountBonuses.fortuneCeilingBp;GeneralTrack.TRADE->B.Permanent.AccountBonuses.tradeCeilingBp;else->0}
        val n=rank.coerceIn(0,MAX_EFFECTIVE)
        return cap*n/(n+B.Permanent.AccountBonuses.halfRank)
    }
    fun discount(price:Int,bp:Int)=((price.toLong()*(10000-bp.coerceIn(0,2000))+9999)/10000).coerceIn(1,Int.MAX_VALUE.toLong()).toInt()
    fun goldPrice(rank:Int,tradeRank:Int)=discount(goldPrice(rank),accountBonusBp(GeneralTrack.TRADE,tradeRank))
    fun gemPrice(gates:Int,refreshRank:Int)=discount(gemPrice(gates),accountBonusBp(GeneralTrack.REFRESH,refreshRank))
    fun reward(base:Int,fortuneRank:Int)=(base.toLong()*(10000+accountBonusBp(GeneralTrack.FORTUNE,fortuneRank))/10000).coerceIn(0,Int.MAX_VALUE.toLong()).toInt()
    fun canGate(mask:Long,track:GeneralTrack,rank:Int,gates:Int,gems:Int,refreshRank:Int=0)=
        valid(rank,gates)&&rank<MAX_RANK&&rank%PER_LAYER==0&&gates==layer(rank)&&
        (rank>0||SkillGraph.owns(mask,track.coreId))&&gems>=gemPrice(gates,refreshRank)
    fun canRank(rank:Int,gates:Int,gold:Int,tradeRank:Int=0)=valid(rank,gates)&&rank<MAX_RANK&&rank<gates.toLong()*PER_LAYER&&gold>=goldPrice(rank,tradeRank)
}
