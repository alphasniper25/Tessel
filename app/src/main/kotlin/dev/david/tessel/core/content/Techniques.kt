package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

import kotlin.math.ceil
import java.util.Locale

enum class TankMode(val title:String, val description:String, val damage:Float=1f, val rate:Float=1f,
                    val range:Float=1f, val movement:Float=1f, val ram:Float=1f, val impact:Float=1f) {
    ALTERNATE("Alternating fire","Fire each barrel in order at the same total shot rate."),
    STREAMLINE("Streamline","+15% shot damage, −10% firing rate.",damage=1.15f,rate=.9f),
    LONG_SHOT("Long shot","+20% projectile range, −10% firing rate.",range=1.20f,rate=.90f),
    HEAVY_SHELL("Heavy shell","+20% shell damage, −15% firing rate.",damage=1.20f,rate=.85f),
    RAM_STANCE("Ram stance","+20% ram impact, −10% movement speed.",ram=1.20f,movement=.9f),
    STRIKE_WING("Strike wing","+15% drone impact, −10% movement speed.",impact=1.15f,movement=.9f),
    STANDARD("Standard","Balanced handling and output."),
    VOLLEY("Simultaneous","All barrels fire together."),
    BULWARK("Bulwark","Absorbs one enemy hit every 8 seconds. Movement and fire rate are 15% slower.",rate=.85f,movement=.85f),
    RECON("Recon","+25% movement speed, −15% shot damage.",movement=1.25f,damage=.85f),
    SCREEN("Escort screen","Intercept two shots per drone HP. Drone impact is 20% lower.",impact=.8f),
    INTERCEPT("Interceptor","+25% movement speed, −15% ram damage.",movement=1.25f,ram=.85f)
}

/** Paid permanent licenses, separate from ordinary run evolutions.
 * Frame IDs, original rank IDs and mode IDs remain append-only. */
enum class TechniqueKind { AUTO_AIM, PULSE, WING_SURGE, BARREL_CYCLE, STREAMLINE, OVERCHARGE, FIELD_REPAIR, DRIVE_SURGE, SPECIALIST, STEALTH, RAIL_BURST, SHOCKWAVE, PHASE_WING, SWARM_BROOD, RAPID_FIRE }
enum class TechniqueBoost { POWER, TEMPO, RANGE, DRONE_IMPACT, PULSE, MOVEMENT, RAM }
data class TechniqueDef(val name:String,val kind:TechniqueKind,val seconds:Int,val cooldown:Int,
    val boost:TechniqueBoost, val strengthCeilingBp:Int,val deflects:Boolean=false){
    private companion object {
        val limitedWindows=setOf(TechniqueKind.STEALTH,TechniqueKind.RAIL_BURST,TechniqueKind.RAPID_FIRE,
            TechniqueKind.PHASE_WING,TechniqueKind.SWARM_BROOD)
    }
    val mode:TankMode get() = when(kind) {
        TechniqueKind.BARREL_CYCLE -> TankMode.ALTERNATE
        TechniqueKind.STREAMLINE -> TankMode.STREAMLINE
        TechniqueKind.OVERCHARGE -> TankMode.HEAVY_SHELL
        TechniqueKind.PULSE -> TankMode.RAM_STANCE
        TechniqueKind.WING_SURGE -> TankMode.STRIKE_WING
        TechniqueKind.STEALTH, TechniqueKind.RAIL_BURST, TechniqueKind.SHOCKWAVE, TechniqueKind.PHASE_WING, TechniqueKind.SWARM_BROOD, TechniqueKind.RAPID_FIRE, TechniqueKind.SPECIALIST, TechniqueKind.FIELD_REPAIR, TechniqueKind.DRIVE_SURGE, TechniqueKind.AUTO_AIM -> TankMode.LONG_SHOT
    }

    fun duration(rank:Int):Int{
        if(rank<=0)return 0
        if(kind==TechniqueKind.FIELD_REPAIR)return 0
        if(kind==TechniqueKind.PULSE || kind==TechniqueKind.SHOCKWAVE)return 1
        if(kind in limitedWindows)return seconds + (rank.coerceIn(1,Techniques.MAX_RANK)-1)/40
        val n=rank.coerceIn(1,Techniques.MAX_RANK)-1
        return (seconds+(B.Abilities.Curves.durationLinear*n+B.Abilities.Curves.durationQuadratic*n*n/100+50)/100).coerceAtMost(B.Abilities.Curves.maxSeconds)
    }
    // Recovery starts after the active window. Even at rank 96, active time
    // stays below 39% duty cycle and both timers fit the existing wire.
    fun recovery(rank:Int)=maxOf((cooldown-(rank.coerceIn(1,Techniques.MAX_RANK)-1)/B.Abilities.Curves.cooldownRanksPerSecond).coerceAtLeast(B.Abilities.Curves.minRecovery),
        ceil(duration(rank)*B.Abilities.Curves.recoveryRatio).toInt())
    fun boostBp(rank:Int):Int{
        val ceiling=if(boost==TechniqueBoost.PULSE)0 else strengthCeilingBp
        val r=rank.coerceIn(0,Techniques.MAX_RANK)
        val startingBonus = if(kind==TechniqueKind.RAPID_FIRE && r>0) 10000 else if(kind==TechniqueKind.SPECIALIST && r>0) 2500 else if (kind == TechniqueKind.DRIVE_SURGE && r > 0) 3000 else if (r > 0 && (kind == TechniqueKind.STREAMLINE || kind == TechniqueKind.OVERCHARGE)) 1500 else 0
        return startingBonus + (ceiling - startingBonus) * r / (r + B.Abilities.Curves.strengthHalfRank)
    }
    fun heal(maxHp:Int, rank:Int) = ceil(maxHp * (.22 + .0013 * rank.coerceIn(1,Techniques.MAX_RANK))).toInt()
    fun multiplier(rank:Int)=1f+boostBp(rank)/10000f
    fun pulseReach(rank:Int)=B.Abilities.Curves.pulseBaseReach+B.Abilities.Curves.pulseBonusReach*rank.coerceIn(0,Techniques.MAX_RANK)/(rank.coerceIn(0,Techniques.MAX_RANK)+B.Abilities.Curves.pulseHalfRank)
    fun pulseStrength(rank:Int)=B.Abilities.Curves.pulseBasePower+B.Abilities.Curves.pulseBonusPower*rank.coerceIn(0,Techniques.MAX_RANK)/(rank.coerceIn(0,Techniques.MAX_RANK)+B.Abilities.Curves.pulseHalfRank)
    fun pulsePush(rank:Int)=B.Abilities.Curves.pulseBasePush+B.Abilities.Curves.pulseBonusPush*rank.coerceIn(0,Techniques.MAX_RANK)/(rank.coerceIn(0,Techniques.MAX_RANK)+B.Abilities.Curves.pulseHalfRank)
    fun description(rank:Int,reach:Float=pulseReach(rank)):String{
        val bonus=String.format(Locale.US,"%.2f",boostBp(rank)/100f)
        val text=when(kind){
            TechniqueKind.AUTO_AIM->"${duration(rank)}s aim assist; manual aim takes priority. +$bonus% "+when(boost){
                TechniqueBoost.TEMPO->"firing rate";TechniqueBoost.RANGE->"projectile range";else->"shot damage"
            }+" while active."
            TechniqueKind.BARREL_CYCLE -> "+$bonus% shot damage for ${duration(rank)}s in the selected mode."
            TechniqueKind.STREAMLINE -> "+$bonus% firing rate for ${duration(rank)}s in the selected mode."
            TechniqueKind.OVERCHARGE -> "+$bonus% shot damage for ${duration(rank)}s."
            TechniqueKind.PULSE->"Pulse: ${(pulseStrength(rank)*100).toInt()}% ram impact within ${reach.toInt()} units. Pushes regular enemies."+if(deflects)" Returns up to ${B.Abilities.Curves.deflectLimit} incoming shots." else ""
            TechniqueKind.SPECIALIST -> "+$bonus% ${when(boost){
                TechniqueBoost.TEMPO->"firing rate"
                TechniqueBoost.RANGE->"projectile range"
                TechniqueBoost.RAM->"ram damage"
                TechniqueBoost.DRONE_IMPACT->"drone impact"
                else->"projectile damage"
            }} for ${duration(rank)}s."
            TechniqueKind.STEALTH->"Enemies lose their target for ${duration(rank)}s. Incoming shots can still hit."
            TechniqueKind.RAIL_BURST->"Rail pulses cut a lane five times their normal width for ${duration(rank)}s."
            TechniqueKind.SHOCKWAVE->"Blast enemies outward within ${reach.toInt()} units and deflect incoming shots. Bosses resist the push."
            TechniqueKind.PHASE_WING->"Drones phase through hostile shots and take no contact wear for ${duration(rank)}s. Shots can continue toward the hull."
            TechniqueKind.SWARM_BROOD->"Launch a reserve wing of eight drones for ${duration(rank)}s. Survivors return when the window ends."
            TechniqueKind.RAPID_FIRE->"+$bonus% firing rate for ${duration(rank)}s."
            TechniqueKind.FIELD_REPAIR->"Instantly restores ${(22 + .13 * rank.coerceIn(1,Techniques.MAX_RANK)).toInt()}% of maximum hull, rounded up."
            TechniqueKind.DRIVE_SURGE->"+$bonus% movement speed for ${duration(rank)}s."
            TechniqueKind.WING_SURGE->"+$bonus% drone impact for ${duration(rank)}s. Drones fly 25% faster while active."
        }
        return "$text ${recovery(rank)}s recovery after use."
    }
}
data class TechniquePurchase(val id:String,val sector:Int,val title:String,val price:Int,val parent:String)
object Techniques{
    const val MAX_RANK=B.Abilities.rankLimit
    const val MAX_TIMER_TICKS=6000
    const val ASSAULT=1
    const val FOCUS=2
    const val GUARD=4
    const val ALL_MODES=7
    val droneSector get()=1+SpecializationFamily.DRONE.ordinal
    private val defs = TankEvolution.entries.map { frame ->
        val entry = B.Abilities.Frames[frame.ordinal]
        val profile = when (entry.profile) {
            "BASIC" -> B.Abilities.Profiles.BASIC
            "MULTIBARREL" -> B.Abilities.Profiles.MULTIBARREL
            "RAPID" -> B.Abilities.Profiles.RAPID
            "PRECISION" -> B.Abilities.Profiles.PRECISION
            "MELEE" -> B.Abilities.Profiles.MELEE
            "CANNON" -> B.Abilities.Profiles.CANNON
            "DRONE" -> B.Abilities.Profiles.DRONE
            else -> error("Unknown ability profile " + entry.profile)
        }
        TechniqueDef(entry.name, TechniqueKind.valueOf(profile.kind), profile.baseSeconds,
            if (entry.cooldownOverride == 0) profile.cooldownSeconds else entry.cooldownOverride,
            TechniqueBoost.valueOf(profile.boost), if (entry.strengthOverrideBp < 0) profile.strengthCeilingBp else entry.strengthOverrideBp, frame==TankEvolution.RAMMER)
    }
    private val fieldRepair = TechniqueDef("Field repair",TechniqueKind.FIELD_REPAIR,0,45,TechniqueBoost.PULSE,0)
    private val driveSurge = TechniqueDef("Drive surge",TechniqueKind.DRIVE_SURGE,5,32,TechniqueBoost.MOVEMENT,4800)
    private val specialist = TankEvolution.entries.map { frame ->
        when {
            frame.laser -> TechniqueDef("Broadside rail",TechniqueKind.RAIL_BURST,4,36,TechniqueBoost.POWER,5000)
            frame.precisionCrit -> TechniqueDef("Silent running",TechniqueKind.STEALTH,4,35,TechniqueBoost.MOVEMENT,2800)
            frame.heavyCannon -> TechniqueDef("Rapid fire",TechniqueKind.RAPID_FIRE,4,34,TechniqueBoost.TEMPO,16000)
            frame==TankEvolution.SWARM -> TechniqueDef("Swarm hatch",TechniqueKind.SWARM_BROOD,6,40,TechniqueBoost.DRONE_IMPACT,1800)
            frame.drones -> TechniqueDef("Phase wing",TechniqueKind.PHASE_WING,3,38,TechniqueBoost.DRONE_IMPACT,1800)
            frame.melee || frame==TankEvolution.BASIC -> TechniqueDef("Repulsor wave",TechniqueKind.SHOCKWAVE,1,32,TechniqueBoost.PULSE,0,true)
            else -> when(PassiveExpansion.family(frame)){
            SpecializationFamily.BASIC -> TechniqueDef("Rangefinder",TechniqueKind.SPECIALIST,8,35,TechniqueBoost.RANGE,6000)
            SpecializationFamily.MULTIBARREL -> TechniqueDef("Rolling barrage",TechniqueKind.SPECIALIST,5,39,TechniqueBoost.TEMPO,6000)
            SpecializationFamily.RAPID -> TechniqueDef("Pressure feed",TechniqueKind.SPECIALIST,6,40,TechniqueBoost.POWER,5500)
            SpecializationFamily.PRECISION -> TechniqueDef("Long focus",TechniqueKind.SPECIALIST,9,38,TechniqueBoost.RANGE,8500)
            SpecializationFamily.CANNON -> TechniqueDef("Breech loader",TechniqueKind.SPECIALIST,4,44,TechniqueBoost.TEMPO,8000)
            SpecializationFamily.DRONE -> TechniqueDef("Wing command",TechniqueKind.SPECIALIST,7,40,TechniqueBoost.DRONE_IMPACT,7000)
            SpecializationFamily.MELEE -> TechniqueDef("Ramming charge",TechniqueKind.SPECIALIST,5,36,TechniqueBoost.RAM,8000)
            }
        }
    }
    fun mode(frame:TankEvolution,index:Int):TankMode {
        val multi=frame.barrels>1 && !frame.drones
        return when(index){
            0 -> if(multi) TankMode.VOLLEY else TankMode.STANDARD
            1 -> if(multi) TankMode.ALTERNATE else of(frame).mode
            2 -> when {
                frame.drones -> TankMode.SCREEN
                frame.melee -> TankMode.INTERCEPT
                frame.precisionCrit || frame.laser -> TankMode.RECON
                else -> TankMode.BULWARK
            }
            else -> error("Invalid tank mode")
        }
    }
    val earlyLevels=listOf(1,2,4,9)
    val taskStages=listOf(0,2,5,8)
    val unlockGems=listOf(0,4,8,12)
    val unlockLevels = listOf(1,4,7,9)
    fun of(frame:TankEvolution, choice:Int=0) = when(choice) {
        1 -> fieldRepair
        2 -> driveSurge
        3 -> specialist[frame.ordinal]
        else -> defs[frame.ordinal]
    }
    fun rankId(frame:TankEvolution,rank:Int)="${PassiveExpansion.frameId(frame)}:tech$rank"
    fun modeId(mode:Int)="${droneSector}:"+when(mode){1->"focus";2->"guard";else->error("Invalid drone command mode")}
    fun rankOf(frame:TankEvolution,id:String):Int{
        val rank=id.substringAfter(":tech","").toIntOrNull()?:return 0
        return if(rank in 1..MAX_RANK&&id==rankId(frame,rank))rank else 0
    }
    fun rankPrice(frame:TankEvolution,rank:Int):Int{
        require(rank in 1..MAX_RANK)
        val n=(rank-3).coerceAtLeast(0)
        val price = if (frame.drones) B.Abilities.Prices.DRONE else B.Abilities.Prices.STANDARD
        val base = when (rank) {
            1 -> price.first
            2 -> price.second
            else -> price.third + n / price.linearDivisor + n * n / price.quadraticDivisor
        }
        return base + if (frame.secret) B.Abilities.secretSurcharge else 0
    }
    fun purchase(id:String):TechniquePurchase?{
        if(id==modeId(1))return TechniquePurchase(id,droneSector,"Focus mode",B.Abilities.focusPrice,PassiveExpansion.root(droneSector))
        if(id==modeId(2))return TechniquePurchase(id,droneSector,"Guard mode",B.Abilities.guardPrice,PassiveExpansion.root(droneSector))
        val split=id.split(":");if(split.size!=2||!split[1].startsWith("tech"))return null
        val sector=split[0].toIntOrNull()?:return null
        val frame=TankEvolution.entries.getOrNull(sector-PassiveExpansion.FRAME_BASE)?:return null
        val rank=rankOf(frame,id);if(rank==0)return null
        return TechniquePurchase(id,sector,of(frame).name+" · Rank $rank",rankPrice(frame,rank),if(rank==1)PassiveExpansion.root(sector) else rankId(frame,rank-1))
    }
    fun canBuy(id:String,owned:Set<String>,gems:Int,hasCore:Boolean):Boolean{
        val n=purchase(id)?:return false
        return hasCore&&owned.size<PassiveExpansion.MAX_OWNED&&id !in owned&&hasParent(n,owned)&&gems>=n.price && !(n.id.endsWith(":tech1") && n.parent in owned)
    }
    fun rank(frame:TankEvolution,owned:Set<String>):Int {
        if(PassiveExpansion.root(PassiveExpansion.frameId(frame)) !in owned)return 0
        return 1+(2..MAX_RANK).takeWhile{rankId(frame,it) in owned}.size
    }
    fun hasParent(item:TechniquePurchase, owned:Set<String>):Boolean {
        if(item.parent in owned)return true
        val frame=TankEvolution.entries.getOrNull(item.sector-PassiveExpansion.FRAME_BASE) ?: return false
        return item.id==rankId(frame,2) && PassiveExpansion.root(item.sector) in owned
    }
    fun modes(owned:Set<String>)=ASSAULT or (if(modeId(1) in owned)FOCUS else 0) or (if(modeId(2) in owned)GUARD else 0)
    fun allowedMode(mask:Int,requested:Int)=if(requested in 0..2&&mask and (1 shl requested)!=0)requested else 0
    // Legacy preview surfaces only show a small moving window, not 96 columns.
    fun visibleRanks(frame:TankEvolution,owned:Set<String>):IntRange{
        val next=(rank(frame,owned)+1).coerceAtMost(MAX_RANK)
        val start=(next-1).coerceIn(1,MAX_RANK-2)
        return start..start+2
    }
}
