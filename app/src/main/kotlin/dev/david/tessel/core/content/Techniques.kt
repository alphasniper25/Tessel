package dev.david.tessel.core.content

/** Paid permanent licenses, separate from ordinary run evolutions.
 * Frame IDs, rank IDs and mode IDs are append-only. */
enum class TechniqueKind { AUTO_AIM, PULSE, WING_SURGE }
data class TechniqueDef(val name:String,val kind:TechniqueKind,val seconds:Int,val cooldown:Int){
    private val MAX_LICENSE_RANK get()=Techniques.MAX_RANK
    fun duration(rank:Int)=if(kind==TechniqueKind.PULSE)1 else seconds+2*(rank.coerceIn(1,3)-1)
    fun recovery(rank:Int)=(cooldown-3*(rank.coerceIn(1,3)-1)).coerceAtLeast(18)
    fun description(rank:Int)=when(kind){
        TechniqueKind.AUTO_AIM->"${duration(rank)} s of automatic targeting; manual aim takes priority."+if(rank>=MAX_LICENSE_RANK)" Passive: stronger shots destroy hostile projectiles." else ""
        TechniqueKind.PULSE->"Pushes back nearby regular enemies and deals ${(25+10*rank)}% of ram impact. Bosses take damage but cannot be pushed."
        TechniqueKind.WING_SURGE->"+${10+5*rank}% drone impact for ${duration(rank)} s. Physical drone limits still apply."
    }
}
data class TechniquePurchase(val id:String,val sector:Int,val title:String,val price:Int,val parent:String)
object Techniques{
    const val MAX_RANK=3
    const val ASSAULT=1
    const val FOCUS=2
    const val GUARD=4
    const val ALL_MODES=7
    val droneSector get()=1+SpecializationFamily.DRONE.ordinal
    private val names=listOf("Target Assist","Twin Lock","Rapid Lock","Deadeye","Pulse","Triple Lock","Wide Lock","Rapid Track","Shell Lock","Precision Lock","Wing Surge","Shock Pulse","Repulse","Convergence","Fan Lock","Cross Lock","Guard Lock","Gatling Track","Suppress","Siege Lock","Battery Lock","Long Lock","Marksman Lock","Overlord Surge","Swarm Surge","Spike Pulse","Blitz Pulse","Seismic Pulse","Guardian Pulse","Fleet Surge","Prism Lock","Dread Surge","Tempest Lock")
    private val defs=TankEvolution.entries.map{f->
        val kind=when{f.melee->TechniqueKind.PULSE;f.drones->TechniqueKind.WING_SURGE;else->TechniqueKind.AUTO_AIM}
        val seconds=when{f.melee->1;f.secret->7;f.drones->5;f.heavyCannon->6;else->4+f.tier}
        TechniqueDef(names[f.ordinal],kind,seconds,if(f.secret)36 else if(f.melee)26 else 30)
    }
    fun of(frame:TankEvolution)=defs[frame.ordinal]
    fun rankId(frame:TankEvolution,rank:Int)="${PassiveExpansion.frameId(frame)}:tech$rank"
    fun modeId(mode:Int)="${droneSector}:"+when(mode){1->"focus";2->"guard";else->error("Invalid drone command mode")}
    fun purchase(id:String):TechniquePurchase?{
        if(id==modeId(1))return TechniquePurchase(id,droneSector,"Focus mode",4,PassiveExpansion.root(droneSector))
        if(id==modeId(2))return TechniquePurchase(id,droneSector,"Guard mode",5,PassiveExpansion.root(droneSector))
        val split=id.split(":");if(split.size!=2||!split[1].startsWith("tech"))return null
        val sector=split[0].toIntOrNull()?:return null
        val frame=TankEvolution.entries.getOrNull(sector-PassiveExpansion.FRAME_BASE)?:return null
        val rank=split[1].removePrefix("tech").toIntOrNull()?:return null
        if(rank !in 1..MAX_RANK||id!=rankId(frame,rank))return null
        val price=listOf(5,9,14)[rank-1]+if(frame.secret)3 else 0
        return TechniquePurchase(id,sector,of(frame).name+" · Rank $rank",price,if(rank==1)PassiveExpansion.root(sector) else rankId(frame,rank-1))
    }
    fun canBuy(id:String,owned:Set<String>,gems:Int,hasCore:Boolean):Boolean{
        val n=purchase(id)?:return false
        return hasCore&&owned.size<PassiveExpansion.MAX_OWNED&&id !in owned&&n.parent in owned&&gems>=n.price
    }
    fun rank(frame:TankEvolution,owned:Set<String>)=(1..MAX_RANK).takeWhile{rankId(frame,it) in owned}.size
    fun modes(owned:Set<String>)=ASSAULT or (if(modeId(1) in owned)FOCUS else 0) or (if(modeId(2) in owned)GUARD else 0)
    fun allowedMode(mask:Int,requested:Int)=if(requested in 0..2&&mask and (1 shl requested)!=0)requested else 0
}
