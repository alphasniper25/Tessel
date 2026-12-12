package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

import kotlin.math.ceil
import kotlin.math.roundToInt
import java.util.Locale

private fun modePercent(multiplier: Float) = ((multiplier - 1f) * 100).roundToInt().let {
    if (it >= 0) "+$it%" else "−${-it}%"
}

enum class TankMode(val title:String, val description:String, val damage:Float=1f, val rate:Float=1f,
                    val range:Float=1f, val movement:Float=1f, val ram:Float=1f, val impact:Float=1f) {
    ALTERNATE("Alternating fire","Fire each barrel in order at the same total shot rate."),
    STREAMLINE("Streamline","${modePercent(B.Abilities.Modes.Streamline.damage)} shot damage, ${modePercent(B.Abilities.Modes.Streamline.rate)} firing rate.",damage=B.Abilities.Modes.Streamline.damage,rate=B.Abilities.Modes.Streamline.rate),
    LONG_SHOT("Long shot","${modePercent(B.Abilities.Modes.LongShot.range)} projectile range, ${modePercent(B.Abilities.Modes.LongShot.rate)} firing rate.",range=B.Abilities.Modes.LongShot.range,rate=B.Abilities.Modes.LongShot.rate),
    HEAVY_SHELL("Heavy shell","${modePercent(B.Abilities.Modes.HeavyShell.damage)} shell damage, ${modePercent(B.Abilities.Modes.HeavyShell.rate)} firing rate.",damage=B.Abilities.Modes.HeavyShell.damage,rate=B.Abilities.Modes.HeavyShell.rate),
    RAM_STANCE("Ram stance","${modePercent(B.Abilities.Modes.RamStance.ram)} ram impact, ${modePercent(B.Abilities.Modes.RamStance.movement)} movement speed.",ram=B.Abilities.Modes.RamStance.ram,movement=B.Abilities.Modes.RamStance.movement),
    STRIKE_WING("Strike wing","${modePercent(B.Abilities.Modes.StrikeWing.impact)} drone impact, ${modePercent(B.Abilities.Modes.StrikeWing.movement)} movement speed.",impact=B.Abilities.Modes.StrikeWing.impact,movement=B.Abilities.Modes.StrikeWing.movement),
    STANDARD("Standard","Balanced handling and output."),
    VOLLEY("Simultaneous","All barrels fire together."),
    BULWARK("Bulwark","Absorbs one enemy hit every ${B.Abilities.Curves.bulwarkSeconds} seconds. ${modePercent(B.Abilities.Modes.Bulwark.movement)} movement speed, ${modePercent(B.Abilities.Modes.Bulwark.rate)} firing rate.",rate=B.Abilities.Modes.Bulwark.rate,movement=B.Abilities.Modes.Bulwark.movement),
    RECON("Recon","${modePercent(B.Abilities.Modes.Recon.movement)} movement speed, ${modePercent(B.Abilities.Modes.Recon.damage)} shot damage.",movement=B.Abilities.Modes.Recon.movement,damage=B.Abilities.Modes.Recon.damage),
    SCREEN("Escort screen","Intercept two shots per drone HP. ${modePercent(B.Abilities.Modes.Screen.impact)} drone impact.",impact=B.Abilities.Modes.Screen.impact),
    INTERCEPT("Interceptor","${modePercent(B.Abilities.Modes.Intercept.movement)} movement speed, ${modePercent(B.Abilities.Modes.Intercept.ram)} ram damage.",movement=B.Abilities.Modes.Intercept.movement,ram=B.Abilities.Modes.Intercept.ram)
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
        if(kind in limitedWindows)return seconds + (rank.coerceIn(1,Techniques.MAX_RANK)-1)/B.Abilities.Curves.limitedRanksPerSecond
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
    private fun repairPercent(rank:Int) = B.Abilities.Curves.repairBasePercent.toDouble() +
        B.Abilities.Curves.repairPercentPerRank.toDouble() * rank.coerceIn(1,Techniques.MAX_RANK)
    fun heal(maxHp:Int, rank:Int) = ceil(maxHp * repairPercent(rank) / 100.0).toInt()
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
            TechniqueKind.BARREL_CYCLE -> "+$bonus% shot damage for ${duration(rank)}s while active."
            TechniqueKind.STREAMLINE -> "+$bonus% firing rate for ${duration(rank)}s while active."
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
            TechniqueKind.RAIL_BURST->"Rail pulses cut a lane ${B.Abilities.Curves.railWidthMultiplier}× their normal width for ${duration(rank)}s."
            TechniqueKind.SHOCKWAVE->"Blast enemies outward within ${reach.toInt()} units and deflect incoming shots. Bosses resist the push."
            TechniqueKind.PHASE_WING->"Drones phase through hostile shots and take no contact wear for ${duration(rank)}s. Shots can continue toward the hull."
            TechniqueKind.SWARM_BROOD->"Launch a reserve wing of ${B.Tanks.Drones.SWARM.cap} drones for ${duration(rank)}s. Survivors return when the window ends."
            TechniqueKind.RAPID_FIRE->"+$bonus% firing rate for ${duration(rank)}s."
            TechniqueKind.FIELD_REPAIR->"Instantly restores ${repairPercent(rank).toInt()}% of maximum hull, rounded up."
            TechniqueKind.DRIVE_SURGE->"+$bonus% movement speed for ${duration(rank)}s."
            TechniqueKind.WING_SURGE->"+$bonus% drone impact for ${duration(rank)}s. Drones fly ${((B.Abilities.Curves.wingSpeedMultiplier-1f)*100).toInt()}% faster while active."
        }
        return "$text ${recovery(rank)}s recovery after use."
    }
}

internal enum class TankAbilityMissionKind { NONE, CLEAR_STAGES, STAGE_KILLS, CLEAR_BOSS }

internal data class TankAbilityMission(val kind: TankAbilityMissionKind, val target: Int) {
    fun completed(clears: Int, stage: Int = 0, kills: Int = 0, bosses: Int = 0): Boolean = when (kind) {
        TankAbilityMissionKind.NONE -> false
        TankAbilityMissionKind.CLEAR_STAGES -> clears >= target
        TankAbilityMissionKind.STAGE_KILLS -> kills >= target
        TankAbilityMissionKind.CLEAR_BOSS -> bosses > 0 && stage >= target
    }

    fun achieved(progress: ClassAbilityProgress): Int = when (kind) {
        TankAbilityMissionKind.NONE -> 0
        TankAbilityMissionKind.CLEAR_STAGES -> progress.clears
        TankAbilityMissionKind.STAGE_KILLS -> progress.bestKills
        TankAbilityMissionKind.CLEAR_BOSS -> progress.deepestBoss
    }.coerceAtMost(target)

    fun requirement(frame: TankEvolution): String = when (kind) {
        TankAbilityMissionKind.NONE -> "Included with this class."
        TankAbilityMissionKind.CLEAR_STAGES -> "Clear $target ${if (target == 1) "stage" else "stages"} as ${frame.label}."
        TankAbilityMissionKind.STAGE_KILLS -> "Clear a stage as ${frame.label} after defeating $target enemies in it."
        TankAbilityMissionKind.CLEAR_BOSS -> "Clear a boss stage from stage $target onward as ${frame.label}."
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
    const val MANUAL_COMMAND=3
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
            TechniqueBoost.valueOf(profile.boost), if (entry.strengthOverrideBp < 0) profile.strengthCeilingBp else entry.strengthOverrideBp, false)
    }
    private val fieldRepair = B.Abilities.Specialists.FieldRepair.let { TechniqueDef("Field repair",TechniqueKind.FIELD_REPAIR,it.seconds,it.cooldown,TechniqueBoost.PULSE,it.strengthBp) }
    private val driveSurge = B.Abilities.Specialists.DriveSurge.let { TechniqueDef("Drive surge",TechniqueKind.DRIVE_SURGE,it.seconds,it.cooldown,TechniqueBoost.MOVEMENT,it.strengthBp) }
    private val specialist = TankEvolution.entries.map { frame ->
        when {
            frame.laser -> B.Abilities.Specialists.BroadsideRail.let { TechniqueDef("Broadside rail",TechniqueKind.RAIL_BURST,it.seconds,it.cooldown,TechniqueBoost.POWER,it.strengthBp) }
            frame.precisionCrit -> B.Abilities.Specialists.SilentRunning.let { TechniqueDef("Silent running",TechniqueKind.STEALTH,it.seconds,it.cooldown,TechniqueBoost.MOVEMENT,it.strengthBp) }
            frame.heavyCannon -> B.Abilities.Specialists.RapidFire.let { TechniqueDef("Rapid fire",TechniqueKind.RAPID_FIRE,it.seconds,it.cooldown,TechniqueBoost.TEMPO,it.strengthBp) }
            frame==TankEvolution.SWARM -> B.Abilities.Specialists.SwarmHatch.let { TechniqueDef("Swarm hatch",TechniqueKind.SWARM_BROOD,it.seconds,it.cooldown,TechniqueBoost.DRONE_IMPACT,it.strengthBp) }
            frame.drones -> B.Abilities.Specialists.PhaseWing.let { TechniqueDef("Phase wing",TechniqueKind.PHASE_WING,it.seconds,it.cooldown,TechniqueBoost.DRONE_IMPACT,it.strengthBp) }
            frame.melee || frame==TankEvolution.BASIC -> B.Abilities.Specialists.RepulsorWave.let { TechniqueDef("Repulsor wave",TechniqueKind.SHOCKWAVE,it.seconds,it.cooldown,TechniqueBoost.PULSE,it.strengthBp,true) }
            else -> when(PassiveExpansion.family(frame)){
            SpecializationFamily.BASIC -> B.Abilities.Specialists.Rangefinder.let { TechniqueDef("Rangefinder",TechniqueKind.SPECIALIST,it.seconds,it.cooldown,TechniqueBoost.RANGE,it.strengthBp) }
            SpecializationFamily.MULTIBARREL -> B.Abilities.Specialists.RollingBarrage.let { TechniqueDef("Rolling barrage",TechniqueKind.SPECIALIST,it.seconds,it.cooldown,TechniqueBoost.TEMPO,it.strengthBp) }
            SpecializationFamily.RAPID -> B.Abilities.Specialists.PressureFeed.let { TechniqueDef("Pressure feed",TechniqueKind.SPECIALIST,it.seconds,it.cooldown,TechniqueBoost.POWER,it.strengthBp) }
            SpecializationFamily.PRECISION -> B.Abilities.Specialists.LongFocus.let { TechniqueDef("Long focus",TechniqueKind.SPECIALIST,it.seconds,it.cooldown,TechniqueBoost.RANGE,it.strengthBp) }
            SpecializationFamily.CANNON -> B.Abilities.Specialists.BreechLoader.let { TechniqueDef("Breech loader",TechniqueKind.SPECIALIST,it.seconds,it.cooldown,TechniqueBoost.TEMPO,it.strengthBp) }
            SpecializationFamily.DRONE -> B.Abilities.Specialists.WingCommand.let { TechniqueDef("Wing command",TechniqueKind.SPECIALIST,it.seconds,it.cooldown,TechniqueBoost.DRONE_IMPACT,it.strengthBp) }
            SpecializationFamily.MELEE -> B.Abilities.Specialists.RammingCharge.let { TechniqueDef("Ramming charge",TechniqueKind.SPECIALIST,it.seconds,it.cooldown,TechniqueBoost.RAM,it.strengthBp) }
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
    private val unlocks = (0..3).map { B.Abilities.Unlocks[it] }
    internal val abilityMissions = unlocks.map {
        TankAbilityMission(TankAbilityMissionKind.valueOf(it.mission), it.missionTarget)
    }
    val earlyLevels = unlocks.map { it.earlyLevel }
    val taskStages = unlocks.map { it.clearStages }
    val unlockGems = unlocks.map { it.gems }
    val unlockLevels = unlocks.map { it.freeLevel }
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

internal fun techniqueBlock(kind:TechniqueKind,hp:Int,maxHp:Int,stun:Int):String? = when {
    hp<=0 -> "Down"
    stun>0 -> "Stunned"
    kind==TechniqueKind.FIELD_REPAIR && hp>=maxHp -> "Hull full"
    else -> null
}
