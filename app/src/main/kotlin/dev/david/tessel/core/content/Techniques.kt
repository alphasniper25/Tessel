package dev.david.tessel.core.content

import kotlin.math.ceil
import java.util.Locale

/** Paid permanent licenses, separate from ordinary run evolutions.
 * Frame IDs, original rank IDs and mode IDs remain append-only. */
enum class TechniqueKind { AUTO_AIM, PULSE, WING_SURGE }
enum class TechniqueBoost { POWER, TEMPO, RANGE, DRONE_IMPACT, PULSE }
data class TechniqueDef(val name:String,val kind:TechniqueKind,val seconds:Int,val cooldown:Int,
    val boost:TechniqueBoost=when(kind){TechniqueKind.AUTO_AIM->TechniqueBoost.POWER;TechniqueKind.PULSE->TechniqueBoost.PULSE;TechniqueKind.WING_SURGE->TechniqueBoost.DRONE_IMPACT},val strengthCeilingBp:Int=2200){
    fun duration(rank:Int):Int{
        if(rank<=0)return 0
        if(kind==TechniqueKind.PULSE)return 1
        val n=rank.coerceIn(1,Techniques.MAX_RANK)-1
        return (seconds+(18*n+45*n*n/100+50)/100).coerceAtMost(60)
    }
    // Recovery starts after the active window. Even at rank 96, active time
    // stays below 39% duty cycle and both timers fit the existing wire.
    fun recovery(rank:Int)=maxOf((cooldown-(rank.coerceIn(1,Techniques.MAX_RANK)-1)/12).coerceAtLeast(18),
        ceil(duration(rank)*1.6f).toInt())
    fun boostBp(rank:Int):Int{
        val ceiling=if(boost==TechniqueBoost.PULSE)0 else strengthCeilingBp
        val r=rank.coerceIn(0,Techniques.MAX_RANK)
        return ceiling*r/(r+28)
    }
    fun multiplier(rank:Int)=1f+boostBp(rank)/10000f
    fun pulseReach(rank:Int)=85f+75f*rank.coerceIn(0,Techniques.MAX_RANK)/(rank.coerceIn(0,Techniques.MAX_RANK)+24f)
    fun pulseStrength(rank:Int)=.15f+.65f*rank.coerceIn(0,Techniques.MAX_RANK)/(rank.coerceIn(0,Techniques.MAX_RANK)+24f)
    fun pulsePush(rank:Int)=70f+135f*rank.coerceIn(0,Techniques.MAX_RANK)/(rank.coerceIn(0,Techniques.MAX_RANK)+24f)
    fun description(rank:Int):String{
        val bonus=String.format(Locale.US,"%.2f",boostBp(rank)/100f)
        val text=when(kind){
            TechniqueKind.AUTO_AIM->"${duration(rank)}s aim assist; manual aim takes priority. +$bonus% "+when(boost){
                TechniqueBoost.TEMPO->"firing rate";TechniqueBoost.RANGE->"projectile range";else->"shot damage"
            }+" while active."+if(rank>=Techniques.COUNTER_RANK)" Stronger shots can intercept hostile projectiles." else ""
            TechniqueKind.PULSE->"Pulse: ${(pulseStrength(rank)*100).toInt()}% ram impact within ${pulseReach(rank).toInt()} units. Pushes regular enemies, not bosses."
            TechniqueKind.WING_SURGE->"+$bonus% drone impact for ${duration(rank)}s. Physical drone limits remain."
        }
        return "$text ${recovery(rank)}s recovery after use."
    }
}
data class TechniquePurchase(val id:String,val sector:Int,val title:String,val price:Int,val parent:String)
object Techniques{
    const val MAX_RANK=96
    const val COUNTER_RANK=3 // Preserve every existing rank-three interception license.
    const val MAX_TIMER_TICKS=6000
    const val ASSAULT=1
    const val FOCUS=2
    const val GUARD=4
    const val ALL_MODES=7
    val droneSector get()=1+SpecializationFamily.DRONE.ordinal
    private val names=listOf("Target Assist","Twin Lock","Rapid Lock","Deadeye","Pulse","Triple Lock","Wide Lock","Rapid Track","Shell Lock","Precision Lock","Wing Surge","Shock Pulse","Repulse","Convergence","Fan Lock","Cross Lock","Guard Lock","Gatling Track","Suppress","Siege Lock","Battery Lock","Long Lock","Marksman Lock","Overlord Surge","Swarm Surge","Spike Pulse","Blitz Pulse","Seismic Pulse","Guardian Pulse","Fleet Surge","Prism Lock","Dread Surge","Tempest Lock")
    private val defs=TankEvolution.entries.map{f->
        val kind=when{f.melee->TechniqueKind.PULSE;f.drones->TechniqueKind.WING_SURGE;else->TechniqueKind.AUTO_AIM}
        val boost=when{
            f.melee->TechniqueBoost.PULSE
            f.drones->TechniqueBoost.DRONE_IMPACT
            f.precisionCrit||f.laser->TechniqueBoost.RANGE
            f.heavyCannon->TechniqueBoost.POWER
            PassiveExpansion.family(f)==SpecializationFamily.RAPID->TechniqueBoost.TEMPO
            else->TechniqueBoost.POWER
        }
        val ceiling=when{
            f.melee->0
            f.drones->3500
            f.precisionCrit||f.laser->2500
            f.heavyCannon->3200
            boost==TechniqueBoost.TEMPO->3000
            f.barrels>1->1800
            else->2200
        }
        TechniqueDef(names[f.ordinal],kind,if(f.melee)1 else 3,if(f.secret)40 else if(f.melee)30 else 36,boost,ceiling)
    }
    fun of(frame:TankEvolution)=defs[frame.ordinal]
    fun rankId(frame:TankEvolution,rank:Int)="${PassiveExpansion.frameId(frame)}:tech$rank"
    fun modeId(mode:Int)="${droneSector}:"+when(mode){1->"focus";2->"guard";else->error("Invalid drone command mode")}
    fun rankOf(frame:TankEvolution,id:String):Int{
        val rank=id.substringAfter(":tech","").toIntOrNull()?:return 0
        return if(rank in 1..MAX_RANK&&id==rankId(frame,rank))rank else 0
    }
    fun rankPrice(frame:TankEvolution,rank:Int):Int{
        require(rank in 1..MAX_RANK)
        val n=(rank-3).coerceAtLeast(0)
        return (if(frame.drones)when(rank){1->3;2->5;3->7;else->7+n/3+n*n/450}
            else when(rank){1->5;2->9;3->14;else->14+n/3+n*n/350})+(if(frame.secret)3 else 0)
    }
    fun purchase(id:String):TechniquePurchase?{
        if(id==modeId(1))return TechniquePurchase(id,droneSector,"Focus mode",4,PassiveExpansion.root(droneSector))
        if(id==modeId(2))return TechniquePurchase(id,droneSector,"Guard mode",5,PassiveExpansion.root(droneSector))
        val split=id.split(":");if(split.size!=2||!split[1].startsWith("tech"))return null
        val sector=split[0].toIntOrNull()?:return null
        val frame=TankEvolution.entries.getOrNull(sector-PassiveExpansion.FRAME_BASE)?:return null
        val rank=rankOf(frame,id);if(rank==0)return null
        return TechniquePurchase(id,sector,of(frame).name+" · Rank $rank",rankPrice(frame,rank),if(rank==1)PassiveExpansion.root(sector) else rankId(frame,rank-1))
    }
    fun canBuy(id:String,owned:Set<String>,gems:Int,hasCore:Boolean):Boolean{
        val n=purchase(id)?:return false
        return hasCore&&owned.size<PassiveExpansion.MAX_OWNED&&id !in owned&&n.parent in owned&&gems>=n.price
    }
    fun rank(frame:TankEvolution,owned:Set<String>)=(1..MAX_RANK).takeWhile{rankId(frame,it) in owned}.size
    fun modes(owned:Set<String>)=ASSAULT or (if(modeId(1) in owned)FOCUS else 0) or (if(modeId(2) in owned)GUARD else 0)
    fun allowedMode(mask:Int,requested:Int)=if(requested in 0..2&&mask and (1 shl requested)!=0)requested else 0
    // Legacy preview surfaces only show a small moving window, not 96 columns.
    fun visibleRanks(frame:TankEvolution,owned:Set<String>):IntRange{
        val next=(rank(frame,owned)+1).coerceAtMost(MAX_RANK)
        val start=(next-1).coerceIn(1,MAX_RANK-2)
        return start..start+2
    }
}
