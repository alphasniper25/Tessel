package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Three deterministic, frame-local Gem lanes. Existing expansion IDs and
 * profile counts remain valid. A purchased layer is a gateway, not a buff;
 * every stat rank adds exactly one existing frame-specific profile count. */
internal data class MasteryPurchase(val frame:TankEvolution,val effect:ExpansionEffect,val number:Int,val gate:Boolean){
    val sector get()=PassiveExpansion.frameId(frame)
    val layer get()=if(gate)number else (number-1)/TankMastery.PER_LAYER+1
    val id get()=TankMastery.id(frame,effect,number,gate)
    val label get()=when(effect){
        ExpansionEffect.POWER->when{frame.drones->"Drone impact";frame.melee->"Ram damage";frame.heavyCannon->"Shell damage";else->"Bullet damage"}
        ExpansionEffect.TEMPO->when{frame.drones->"Drone replacement";frame.melee->"Shield recharge";else->"Reload speed"}
        else->when(PassiveExpansion.signature(frame)){
            SignatureEffect.RAM_POWER->"Charge speed"
            SignatureEffect.FIRING->"Projectile range"
            SignatureEffect.DRONE_POWER->"Drone diameter"
            else->PassiveExpansion.signature(frame).label
        }
    }
    val price get()=if(gate){val n=number-1;B.Permanent.Mastery.gateBase+B.Permanent.Mastery.gateStep*n+n*n/B.Permanent.Mastery.gateQuadraticDivisor+frame.tier}
        else B.Permanent.Mastery.rankBase+(number-1)/B.Permanent.Mastery.rankPriceInterval+(layer-1)
    val name get()=if(gate)"$label · Layer $number" else "$label · Rank $number"
    val parent get()=when{
        gate&&number==1->PassiveExpansion.root(sector)
        gate->TankMastery.id(frame,effect,(number-1)*TankMastery.PER_LAYER)
        (number-1)%TankMastery.PER_LAYER==0->TankMastery.id(frame,effect,layer,true)
        else->TankMastery.id(frame,effect,number-1)
    }
    fun expansionNode()=ExpansionNode(id,sector,id.substringAfter(':'),effect,price,name)
}
internal object TankMastery{
    const val PER_LAYER=B.Permanent.Mastery.ranksPerLayer
    const val MAX_RANK=B.Permanent.Mastery.rankLimit
    const val MAX_LAYER=(MAX_RANK+PER_LAYER-1)/PER_LAYER
    const val RINGS=3
    fun lastRank(ring:Int)=when(ring){
        1 -> B.Organic.ringOneLayers*PER_LAYER
        2 -> B.Organic.ringTwoLayers*PER_LAYER
        3 -> MAX_RANK
        else -> error("Invalid tank research ring $ring")
    }
    fun firstRank(ring:Int)=if(ring==1)1 else lastRank(ring-1)+1
    val effects=listOf(ExpansionEffect.POWER,ExpansionEffect.TEMPO,ExpansionEffect.SIGNATURE)
    fun id(frame:TankEvolution,effect:ExpansionEffect,n:Int,gate:Boolean=false)="${PassiveExpansion.frameId(frame)}:m${effect.ordinal}${if(gate)'g' else 'r'}$n"
    fun roots(frame:TankEvolution)=effects.map{id(frame,it,1,true)}
    fun purchase(id:String):MasteryPurchase?{
        val split=id.split(':');if(split.size!=2)return null
        val frame=TankEvolution.entries.getOrNull((split[0].toIntOrNull()?:return null)-PassiveExpansion.FRAME_BASE)?:return null
        val path=split[1]
        if(path.length<4||path[0]!='m')return null
        val effect=ExpansionEffect.entries.getOrNull(path[1].digitToIntOrNull()?:return null)?:return null
        if(effect !in effects)return null
        val gate=when(path[2]){'g'->true;'r'->false;else->return null}
        val n=path.substring(3).toIntOrNull()?:return null
        if(n !in 1..(if(gate)MAX_LAYER else MAX_RANK)||id!=id(frame,effect,n,gate))return null
        return MasteryPurchase(frame,effect,n,gate)
    }
    fun children(id:String):List<ExpansionNode>{
        val n=purchase(id)?:return emptyList()
        val next=when{
            n.gate->id(n.frame,n.effect,(n.number-1)*PER_LAYER+1)
            n.number==MAX_RANK->return emptyList()
            n.number%PER_LAYER==0->id(n.frame,n.effect,n.number/PER_LAYER+1,true)
            else->id(n.frame,n.effect,n.number+1)
        }
        return listOf(purchase(next)!!.expansionNode())
    }
}

/** A fourth, exact-frame stat. Its save IDs do not change the three historical mastery slots. */
internal object TankFitting {
    const val SLOT=4
    fun label(frame:TankEvolution)=when{
        frame.melee->"Pulse reach"
        frame.drones->"Command range"
        PassiveExpansion.signature(frame)==SignatureEffect.CALIBER->"Projectile range"
        else->"Projectile size"
    }
    fun id(f:TankEvolution,n:Int)="${PassiveExpansion.frameId(f)}:fit$n"
    fun number(id:String,f:TankEvolution):Int? {
        val n=id.substringAfter(":fit","").toIntOrNull() ?: return null
        return n.takeIf{it in 1..TankMastery.MAX_RANK && id==id(f,n)}
    }
    fun frame(id:String):TankEvolution? {
        if(":fit" !in id)return null
        val sector=id.substringBefore(':').toIntOrNull() ?: return null
        return TankEvolution.entries.getOrNull(sector-PassiveExpansion.FRAME_BASE)?.takeIf{number(id,it)!=null}
    }
    fun rank(f:TankEvolution,owned:Set<String>):Int {
        var low=0;var high=TankMastery.MAX_RANK
        while(low<high){
            val mid=(low+high+1)/2
            if(id(f,mid) in owned)low=mid else high=mid-1
        }
        return low
    }
    fun price(f:TankEvolution,rank:Int)=MasteryPurchase(f,ExpansionEffect.SIGNATURE,rank,false).price
    fun parent(f:TankEvolution,n:Int)=if(n==1)PassiveExpansion.root(PassiveExpansion.frameId(f)) else id(f,n-1)
}
