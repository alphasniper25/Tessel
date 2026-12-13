package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.droneSpec
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Elite
import dev.david.tessel.core.content.PassiveExpansion
import dev.david.tessel.core.content.SpecializationFamily
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.UpgradeStat
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.SkillBonus
import dev.david.tessel.core.content.ExpansionProfile
import dev.david.tessel.core.content.RunLayers
import dev.david.tessel.core.content.GeneralTrack
import dev.david.tessel.core.content.ExpansionEffect
import dev.david.tessel.core.content.SignatureEffect
import dev.david.tessel.core.content.Techniques
import dev.david.tessel.core.content.TechniqueKind
import dev.david.tessel.core.content.TechniqueBoost
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalPassive
import dev.david.tessel.core.equipment.ArsenalRank
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.equipment.ArsenalStat
import kotlin.math.roundToInt

/** Ticks without a hit before Overclock kicks in. */
const val OVERCLOCK_TICKS = 8 * TICK_HZ

/*
 * Entity storage as parallel arrays. Removal swaps the last entry into the
 * hole, so indices move between ticks; ids do not.
 */

class PlayerState {
    internal val arsenalLoadouts = Array(MAX_PLAYERS) { ArsenalLoadout.EMPTY }
    private val arsenalProgress = arrayOfNulls<ArsenalRunProgress>(MAX_PLAYERS)
    internal val soloArsenal: ArsenalLoadout get() = arsenalLoadouts[0]
    internal val soloArsenalProgress: ArsenalRunProgress? get() = arsenalProgress[0]
    internal var campaignDifficulty: Difficulty = Difficulty.NORMAL
    internal fun calibratedArsenal(p: Int): Boolean = arsenalProgress[p] != null
    internal fun impossibleArsenal(p: Int): Boolean = calibratedArsenal(p) && campaignDifficulty == Difficulty.IMPOSSIBLE

    private val arsenalFactors = arrayOfNulls<Array<FloatArray>>(MAX_PLAYERS)
    private val arsenalBonuses = Array(MAX_PLAYERS) { IntArray(SkillBonus.entries.size) }

    internal fun applySoloArsenal(
        loadout: ArsenalLoadout,
        newRun: Boolean,
        progress: ArsenalRunProgress? = null,
    ) = applyArsenal(0, loadout, newRun, progress)

    internal fun applyArsenal(p: Int, loadout: ArsenalLoadout, newRun: Boolean, progress: ArsenalRunProgress?) {
        arsenalLoadouts[p] = loadout
        arsenalProgress[p] = progress
        if (progress == null) arsenalBonuses[p].fill(0) else progress.fillBonuses(arsenalBonuses[p])
        arsenalFactors[p] = if (loadout.items.isEmpty() && progress == null) null else Array(TankEvolution.entries.size) { frameId ->
            val frame = TankEvolution.entries[frameId]
            FloatArray(ArsenalStat.entries.size) { statId ->
                val stat = ArsenalStat.entries[statId]
                val learned = progress?.percent(loadout, stat, frame) ?: 0
                1f + (loadout.balancedBonus(stat, frame) + learned) / 100f
            }
        }
        if (newRun) {
            val gain = kotlin.math.ceil(maxHp[p] * loadout.balancedBonus(ArsenalStat.HULL, evolution[p]) / 100f).toInt()
            maxHp[p] += gain
            hp[p] += gain
        }
    }

    internal fun previewArsenal(source: PlayerState, seat: Int) {
        campaignDifficulty = source.campaignDifficulty
        arsenalLoadouts[0] = source.arsenalLoadouts[seat]
        arsenalProgress[0] = source.arsenalProgress[seat]
        arsenalFactors[0] = source.arsenalFactors[seat]
        source.arsenalBonuses[seat].copyInto(arsenalBonuses[0])
    }

    internal fun arsenalFactor(p: Int, stat: ArsenalStat): Float =
        arsenalFactors[p]?.get(evolution[p].ordinal)?.get(stat.ordinal) ?: 1f

    internal fun arsenalBonus(p: Int, stat: ArsenalStat): Float = (arsenalFactor(p, stat) - 1f) * 100f
    internal fun arsenalPoints(p: Int, stat: ArsenalStat): Int =
        kotlin.math.floor(arsenalBonus(p, stat) + .0001f).toInt()

    private fun weaponRateFactor(p: Int, drones: Boolean = false): Float {
        val rate = arsenalBonus(p, ArsenalStat.RELOAD) + arsenalBonus(p, ArsenalStat.FIRE_RATE)
        val droneRate = if (drones) arsenalBonus(p, ArsenalStat.DRONE_REPLACE) else 0f
        val cap = if (drones) B.Arsenal.ModifierLimits.droneRatePercent else B.Arsenal.ModifierLimits.weaponRatePercent
        return 1f + (rate + droneRate).coerceAtMost(cap.toFloat()) / 100f
    }

    internal fun equipmentExperience(p: Int): Int = arsenalPoints(p, ArsenalStat.EXPERIENCE)
    internal fun pickupEfficiency(p: Int): Int = arsenalPoints(p, ArsenalStat.PICKUP_EFFICIENCY) +
        (upgradeDelta(p, UpgradeStat.PICKUP_EFFICIENCY) * 100f).roundToInt()

    internal fun damageResistance(p: Int): Float =
        (arsenalBonus(p, ArsenalStat.RESISTANCE) * .01f + upgradeDelta(p, UpgradeStat.DAMAGE_RESISTANCE))
            .coerceAtMost(B.Arsenal.CombatTree.soloResistanceCapPercent * .01f)
    internal fun shopHeal(p: Int): Int =
        Upgrades.HEAL_AMOUNT + upgradeDelta(p, UpgradeStat.HEAL).toInt() + skill(p, SkillBonus.HEAL_POWER) +
            arsenalPoints(p, ArsenalStat.HEAL)

    private fun arsenalRank(p: Int, rank: ArsenalRank): Int =
        arsenalProgress[p]?.rank(rank) ?: 0

    private fun arsenalPassiveAmount(p: Int, passive: ArsenalPassive): Int =
        if (arsenalProgress[p]?.owns(passive) == true) passive.amount else 0

    private fun arsenalPassiveFactor(p: Int, passive: ArsenalPassive): Float =
        1f + arsenalPassiveAmount(p, passive) * .01f

    val x = FloatArray(MAX_PLAYERS)
    val y = FloatArray(MAX_PLAYERS)
    val prevX = FloatArray(MAX_PLAYERS)
    val prevY = FloatArray(MAX_PLAYERS)
    val aimX = FloatArray(MAX_PLAYERS)
    val aimY = FloatArray(MAX_PLAYERS)
    val hp = IntArray(MAX_PLAYERS)
    val maxHp = IntArray(MAX_PLAYERS)
    val evolution = Array(MAX_PLAYERS) { TankEvolution.BASIC }
    val shieldCooldown = IntArray(MAX_PLAYERS)
    val ramMoveX=FloatArray(MAX_PLAYERS)
    val ramMoveY=FloatArray(MAX_PLAYERS)
    internal val ramEngaged=BooleanArray(MAX_PLAYERS)
    internal val sawSpeed=FloatArray(MAX_PLAYERS)
    internal val ramBudget=IntArray(MAX_PLAYERS)
    internal val ramBudgetUntil=IntArray(MAX_PLAYERS)
    val lastEvolutionStage = IntArray(MAX_PLAYERS)
    val upgradeSpent = Array(MAX_PLAYERS) { IntArray(Upgrades.count) }
    val character = Array(MAX_PLAYERS) { CharacterDef.BALANCED }
    val finishes = Array(MAX_PLAYERS) { IntArray(dev.david.tessel.core.content.FinishSlot.entries.size){-1} }
    val appearance = Array(MAX_PLAYERS) { dev.david.tessel.core.content.TankLook() }

    /** Ticks left during which contact does no damage. */
    val invuln = IntArray(MAX_PLAYERS)

    /** Ticks left of the red hit tint. */
    val hurt = IntArray(MAX_PLAYERS)

    /** Seconds until the next shot may leave. */
    val reload = FloatArray(MAX_PLAYERS)

    /** Ticks a partner has spent standing next to this downed player. */
    val revive = IntArray(MAX_PLAYERS)

    /** False for an empty seat, or for a player whose phone left the game. */
    val present = BooleanArray(MAX_PLAYERS)
    /** Coins in hand, spent in the shop. */
    val coins = IntArray(MAX_PLAYERS)

    /** Every coin picked up this run, spent or not. */
    val earned = IntArray(MAX_PLAYERS)
    val kills = IntArray(MAX_PLAYERS)

    /** Score points from kills; see Scoring. */
    val points = IntArray(MAX_PLAYERS)

    /** What took the last health, as a [Cause] code; -1 while standing. */
    val killedBy = IntArray(MAX_PLAYERS) { Cause.NONE }

    // For the run's statistics: bullets fired, damage dealt, hits taken, times downed, teammates revived.
    val fired = IntArray(MAX_PLAYERS)
    val dealt = FloatArray(MAX_PLAYERS)
    val taken = IntArray(MAX_PLAYERS)
    val downs = IntArray(MAX_PLAYERS)
    val revived = IntArray(MAX_PLAYERS)

    /** Shop upgrade levels, indexed by [Upgrades] id. */
    val levels = Array(MAX_PLAYERS) { IntArray(Upgrades.count) }
    val rankPowerBonus=Array(MAX_PLAYERS){IntArray(Upgrades.count)}
    val cardQuality=IntArray(MAX_PLAYERS)
    fun upgradeDelta(p:Int,stat:UpgradeStat)=Upgrades.delta(levels[p],stat,cardQuality[p],rankPowerBonus[p])
    val missionMask = IntArray(MAX_PLAYERS)

    fun alive(i: Int) = hp[i] > 0 && present[i]

    /** Upgrade levels bought so far, all kinds together. */
    fun bought(p: Int) = levels[p].sum() + (arsenalProgress[p]?.purchaseCount ?: 0)

    /** Perks taken, as a mask of [Perks] ids. */
    val perks = IntArray(MAX_PLAYERS)
    val startingSkillNodes=LongArray(MAX_PLAYERS)
    val expansionProfiles=Array(MAX_PLAYERS){ExpansionProfile.EMPTY}
    val runLayers = Array(MAX_PLAYERS) { RunLayers.EMPTY }
    val techniqueActive=IntArray(MAX_PLAYERS)
    val techniqueCooldown=IntArray(MAX_PLAYERS)
    val techniquePreview=BooleanArray(MAX_PLAYERS)
    var campaignAbilities=false
    val replicatedChoice=IntArray(MAX_PLAYERS){-1}
    val replicatedRank=IntArray(MAX_PLAYERS){-1}
    fun techniqueRank(p: Int): Int {
        if (replicatedRank[p] >= 0) return replicatedRank[p]
        if (techniquePreview[p]) return Techniques.MAX_RANK
        val frame = evolution[p]
        val profile = expansionProfiles[p]
        // A newly evolved hull carries its starter. An owned hull respects Unequip.
        return if (campaignAbilities && !profile.hasTank(frame)) 1 else profile.techniqueRank(frame)
    }
    fun activeKind(p:Int,kind:TechniqueKind)=techniqueActive[p]>0 && technique(p).kind==kind
    val defenseCooldown=IntArray(MAX_PLAYERS)
    fun counterShots(p:Int)=expansionProfiles[p].hasTank(evolution[p]) || has(p,Perks.POINT_DEFENSE)
    fun technique(p:Int)=Techniques.of(evolution[p],if(replicatedChoice[p]>=0)replicatedChoice[p] else expansionProfiles[p].choice(evolution[p]))
    private fun techniqueMultiplier(p:Int,boost:TechniqueBoost):Float{
        if(techniqueActive[p]<=0)return 1f
        val rank=techniqueRank(p);if(rank<=0)return 1f
        val def=technique(p);return if(def.boost==boost)def.multiplier(rank) else 1f
    }
    fun droneModes(p:Int)=if(evolution[p].drones || techniquePreview[p])Techniques.ALL_MODES else expansionProfiles[p].droneModes(evolution[p])
    fun droneMode(p:Int,requested:Int)=Techniques.allowedMode(droneModes(p),requested)
    fun expansionFactor(p:Int,effect:ExpansionEffect):Float {
        val base = expansionProfiles[p].factor(evolution[p],effect)
        if (runLayers[p].ranks == 0L) return base
        val track = when(effect) {
            ExpansionEffect.POWER -> GeneralTrack.DAMAGE
            ExpansionEffect.TEMPO -> GeneralTrack.RATE
            ExpansionEffect.MOBILITY -> GeneralTrack.MOVEMENT
            ExpansionEffect.REPAIR -> GeneralTrack.REPAIR
            ExpansionEffect.SIGNATURE -> return base
        }
        return base * runLayers[p].factor(track)
    }
    fun signatureFactor(p:Int,effect:SignatureEffect)=expansionProfiles[p].signatureFactor(evolution[p],effect)
    private val graphMasks=LongArray(MAX_PLAYERS)
    private val graphBonuses=Array(MAX_PLAYERS){IntArray(SkillBonus.entries.size)}
    fun skillMask(p:Int)=graphMasks[p]
    fun skill(p:Int,bonus:SkillBonus)=graphBonuses[p][bonus.ordinal]+arsenalBonuses[p][bonus.ordinal]
    fun setSkills(p:Int,mask:Long){graphMasks[p]=mask and SkillGraph.MASK;dev.david.tessel.core.content.ResearchProgress.fillCombined(graphMasks[p],startingSkillNodes[p],graphBonuses[p])}
    fun seedResearch(p:Int,mask:Long){
        val valid=dev.david.tessel.core.content.ResearchProgress.connectedMask(mask)
        startingSkillNodes[p]=valid
        val before=skill(p,SkillBonus.HEALTH)
        setSkills(p,skillMask(p) or valid)
        val gain=skill(p,SkillBonus.HEALTH)-before
        maxHp[p]+=gain;if(hp[p]>0)hp[p]=(hp[p]+gain).coerceAtMost(maxHp[p])
    }
    private fun skillFactor(p:Int,bonus:SkillBonus)=1f+skill(p,bonus)*.01f

    /** Second Wind spent this stage. */
    val windUsed = BooleanArray(MAX_PLAYERS)

    /** Ticks since this player was last hit, for Overclock. */
    val sinceHit = IntArray(MAX_PLAYERS)

    /** Ticks left of a surge from an elite. */
    val surge = IntArray(MAX_PLAYERS)

    /** Ticks left of a stun: no moving, no shooting. */
    val stun = IntArray(MAX_PLAYERS)
    val poisonTicks = IntArray(MAX_PLAYERS)
    val poisonSource = IntArray(MAX_PLAYERS) { -1 }

    fun has(p: Int, perk: Int) = perks[p] shr perk and 1 != 0

    fun selectedMode(p:Int) = if(expansionProfiles[p].hasTank(evolution[p])) Techniques.mode(evolution[p],expansionProfiles[p].modeIndex(evolution[p])) else null

    private fun finalFamily(p:Int)=if(has(p,Perks.FINAL_FORM))PassiveExpansion.family(evolution[p]) else null
    private fun finalMove(p:Int)=when(finalFamily(p)){
        SpecializationFamily.BASIC,SpecializationFamily.RAPID,SpecializationFamily.MELEE->B.Global.Evolution.finalFormHandling
        else->1f
    }
    fun damage(p: Int): Float {
        var d = scaled(p, UpgradeStat.DAMAGE, Balance.BULLET_DAMAGE) * character[p].damageScale * (1f + upgradeDelta(p,UpgradeStat.DAMAGE_BONUS))
        if (has(p, Perks.HEAVY_ROUNDS)) d *= B.Tanks.Perks.heavyRoundsDamage
        when(finalFamily(p)){
            SpecializationFamily.BASIC,SpecializationFamily.CANNON,SpecializationFamily.PRECISION,SpecializationFamily.DRONE -> d*=B.Global.Evolution.finalFormPower
            else -> Unit
        }
        if (calibratedArsenal(p)) d *= B.Arsenal.Campaign.projectileDamage
        if (impossibleArsenal(p)) d *= B.Arsenal.ImpossibleCampaign.projectileDamage
        d *= lastStandFactor(p)
        if (surge[p] > 0) d *= Elite.SURGE_DAMAGE
        return d * (selectedMode(p)?.damage ?: 1f) * evolution[p].damage * skillFactor(p,SkillBonus.DAMAGE) * expansionFactor(p,ExpansionEffect.POWER) * techniqueMultiplier(p,TechniqueBoost.POWER) * (if(evolution[p].drones) 1f + upgradeDelta(p,UpgradeStat.DRONE_POWER) else 1f) * arsenalFactor(p,ArsenalStat.DAMAGE)
    }

    fun fireRate(p: Int): Float {
        var r = scaled(p, UpgradeStat.FIRE_RATE, Balance.FIRE_RATE) * character[p].fireScale
        if (calibratedArsenal(p)) r *= B.Arsenal.Campaign.fireRate
        if (impossibleArsenal(p)) r *= B.Arsenal.ImpossibleCampaign.fireRate
        if (has(p, Perks.OVERCLOCK) && sinceHit[p] >= OVERCLOCK_TICKS) r *= B.Tanks.Perks.overclockRate
        if (has(p, Perks.HEAVY_ROUNDS)) r *= B.Tanks.Perks.heavyRoundsFire
        if (surge[p] > 0) r *= Elite.SURGE_FIRE
        when(finalFamily(p)){
            SpecializationFamily.RAPID,SpecializationFamily.MULTIBARREL -> r*=B.Global.Evolution.finalFormPower
            else -> Unit
        }
        return r * (selectedMode(p)?.rate ?: 1f) * evolution[p].rate * skillFactor(p,SkillBonus.FIRE_RATE) * expansionFactor(p,ExpansionEffect.TEMPO) * signatureFactor(p,SignatureEffect.FIRING) * techniqueMultiplier(p,TechniqueBoost.TEMPO) * weaponRateFactor(p)
    }
    fun volley(p: Int) = if (evolution[p] == TankEvolution.BASIC) 1 + upgradeDelta(p,UpgradeStat.VOLLEY).toInt() else evolution[p].barrels
    fun bulletSpeed(p: Int) = (if(finalFamily(p)==SpecializationFamily.PRECISION)B.Global.Evolution.finalFormHandling else 1f) * scaled(p, UpgradeStat.VELOCITY, Balance.BULLET_SPEED) * evolution[p].velocity * (1f + B.Shop.PassivePrices.bulletSpeedPerRank * runLayers[p].sideRank(RunLayers.VELOCITY)) * arsenalPassiveFactor(p, ArsenalPassive.VELOCITY) * arsenalFactor(p, ArsenalStat.VELOCITY)
    fun pierce(p: Int) = (if(finalFamily(p)==SpecializationFamily.CANNON || finalFamily(p)==SpecializationFamily.MULTIBARREL)1 else 0) + evolution[p].extraPierce + upgradeDelta(p,UpgradeStat.PIERCE).toInt() + (if (has(p, Perks.HEAVY_ROUNDS)) 1 else 0) + arsenalPassiveAmount(p, ArsenalPassive.PENETRATOR) + arsenalPoints(p, ArsenalStat.PIERCE)
    private fun fitting(p:Int)=expansionProfiles[p].fittingFactor(evolution[p])
    fun pulseReach(p:Int)=technique(p).pulseReach(techniqueRank(p).coerceAtLeast(1))*fitting(p)
    fun range(p: Int) = (selectedMode(p)?.range ?: 1f) * scaled(p, UpgradeStat.RANGE, Balance.BULLET_RANGE) * evolution[p].reach * skillFactor(p,SkillBonus.RANGE) * signatureFactor(p,SignatureEffect.RANGE) * techniqueMultiplier(p,TechniqueBoost.RANGE) * signatureFactor(p,SignatureEffect.FIRING) * (if(PassiveExpansion.signature(evolution[p])==SignatureEffect.CALIBER)fitting(p) else 1f) * arsenalFactor(p,ArsenalStat.RANGE)
    fun moveSpeed(p: Int) = finalMove(p) * techniqueMultiplier(p,TechniqueBoost.MOVEMENT) * (selectedMode(p)?.movement ?: 1f) * scaled(p, UpgradeStat.SPEED, Balance.PLAYER_SPEED) * character[p].speedScale * evolution[p].move * (1f + upgradeDelta(p,UpgradeStat.SPEED_BONUS)) * skillFactor(p,SkillBonus.SPEED) * expansionFactor(p,ExpansionEffect.MOBILITY) * signatureFactor(p,SignatureEffect.RAM_POWER) * (if (has(p, Perks.QUICK_FEET)) B.Tanks.Perks.quickFeetMove else 1f) * arsenalFactor(p,ArsenalStat.MOVEMENT) * if (hp[p] < maxHp[p]) arsenalPassiveFactor(p, ArsenalPassive.FOOTWORK) else 1f
    private fun lastStandFactor(p:Int)=if(has(p,Perks.LAST_STAND) && hp[p] in 1..2) B.Tanks.Perks.lastStandDamage else 1f
    fun ramDamage(p: Int): Float {
        val frame = evolution[p]
        if (!frame.melee) return 0f
        val impactRanks = upgradeDelta(p,UpgradeStat.RAM)
        val core = character[p].ramBase + impactRanks +
            frame.ram * (1f + upgradeDelta(p,UpgradeStat.DAMAGE) + B.Tanks.Combat.ramStatShare * impactRanks)
        val finalPower = if (has(p,Perks.FINAL_FORM)) B.Global.Evolution.finalFormPower else 1f
        val gear = arsenalFactor(p,ArsenalStat.DAMAGE) + arsenalFactor(p,ArsenalStat.IMPACT) - 1f
        return core * B.Tanks.Ram.damageScale * finalPower * techniqueMultiplier(p,TechniqueBoost.RAM) *
            (selectedMode(p)?.ram ?: 1f) * skillFactor(p,SkillBonus.DAMAGE) * expansionFactor(p,ExpansionEffect.POWER) *
            signatureFactor(p,SignatureEffect.RAM_POWER) * lastStandFactor(p) * gear
    }

    internal fun ramRadius(p: Int): Float = RamGeometry.baseRadius(evolution[p]) *
        RamGeometry.sizeScale(upgradeDelta(p,UpgradeStat.CALIBER),arsenalBonus(p,ArsenalStat.CALIBER))

    internal fun ramReach(p: Int): Float = RamGeometry.reach(evolution[p],ramRadius(p))

    internal fun ramKnockback(p: Int): Float {
        val profile = RamGeometry.profile(evolution[p]) ?: return 0f
        val growth = 1f + upgradeDelta(p,UpgradeStat.RAM)*B.Tanks.Ram.rankKnockbackShare +
            arsenalBonus(p,ArsenalStat.IMPACT)*.01f*B.Tanks.Ram.gearKnockbackShare
        return (profile.knockback * growth).coerceAtMost(B.Tanks.Ram.maximumKnockback)
    }

    internal fun ramContactTicks(p: Int): Int = RamGeometry.profile(evolution[p])?.contactTicks ?: 0

    internal fun ramStrikeDamage(p: Int): Float =
        ramDamage(p) * (RamGeometry.profile(evolution[p])?.impactScale ?: 0f)

    internal fun ramCommand(p: Int): Int = expansionProfiles[p].droneCommand(evolution[p])
    val regenProgress=IntArray(MAX_PLAYERS)
    fun damagePerSecond(p:Int) = damage(p) * volley(p) * fireRate(p) * (1f + criticalChance(p) * (criticalMultiplier(p)-1f))
    fun criticalChance(p:Int)=if(evolution[p].melee)0f else ((if(evolution[p].precisionCrit)B.Tanks.Combat.precisionCritChance else B.Tanks.Combat.critChance)+expansionProfiles[p].critTraining / 100f+upgradeDelta(p,UpgradeStat.CRIT_CHANCE)+ArsenalRank.CRIT.amount*arsenalRank(p,ArsenalRank.CRIT)*.0001f+arsenalBonus(p,ArsenalStat.CRIT_CHANCE)*.01f).coerceAtMost(B.Tanks.Combat.maxCritChance)
    fun criticalMultiplier(p: Int): Float {
        if (evolution[p].melee) return 1f
        val base = if (evolution[p].precisionCrit) B.Tanks.Combat.precisionCritMultiplier else B.Tanks.Combat.critMultiplier
        val multiplier = (base + expansionProfiles[p].critTraining * B.Organic.critPowerPerPoint +
            upgradeDelta(p, UpgradeStat.CRIT_POWER) + ArsenalRank.CRIT_POWER.amount * arsenalRank(p, ArsenalRank.CRIT_POWER) * .01f) *
            signatureFactor(p, SignatureEffect.CRITICAL)
        val withEquipment = multiplier + arsenalBonus(p, ArsenalStat.CRIT_POWER) * .01f
        return if (calibratedArsenal(p)) 1f + (withEquipment - 1f) * B.Arsenal.Campaign.criticalBonus else withEquipment
    }
    fun regenIntervalTicks(p:Int):Int = regenIntervalTicks(p, upgradeDelta(p,UpgradeStat.REGEN))

    fun regenPerSecond(p:Int):Float = TICK_HZ.toFloat() / regenIntervalTicks(p)

    private fun baseRegenSeconds(p:Int):Int {
        val characterSeconds=character[p].regenSeconds.takeIf{it>0} ?: B.Tanks.Combat.defaultRegen
        val classSeconds=evolution[p].regenSeconds.takeIf{it>0} ?: B.Tanks.Combat.defaultRegen
        return minOf(characterSeconds,classSeconds)
    }

    private fun rangedRegenSeconds(p:Int,rank:Int):Int =
        (baseRegenSeconds(p)-B.Tanks.Combat.regenStep*rank).coerceAtLeast(B.Tanks.Combat.rangedBaseRegenFloor)

    private fun regenIntervalTicks(p:Int,rankPower:Float):Int {
        val training=expansionFactor(p,ExpansionEffect.REPAIR)
        val gear=arsenalFactor(p,ArsenalStat.RECOVERY)
        if(evolution[p].melee){
            val tuning=B.Tanks.Ram.Regeneration
            val rate=tuning.baseRateMultiplier/baseRegenSeconds(p)+rankPower*(tuning.rankRate+rankPower*tuning.rankAcceleration)
            val gearedRate=rate*training*(1f+(gear-1f)*tuning.gearBonusMultiplier)
            return (TICK_HZ/gearedRate).roundToInt().coerceAtLeast(tuning.minimumIntervalTicks)
        }
        val seconds=rangedRegenSeconds(p,rankPower.toInt())
        return (seconds*TICK_HZ/(training*gear)).toInt().coerceAtLeast(B.Tanks.Combat.rangedRegenFloor*TICK_HZ)
    }
    fun shieldTicks(p:Int,extra:Float=0f) = if(!evolution[p].melee)0 else (evolution[p].shieldSeconds*TICK_HZ / ((1f+upgradeDelta(p,UpgradeStat.SHIELD_RECHARGE)+extra)*expansionFactor(p,ExpansionEffect.TEMPO)*arsenalFactor(p,ArsenalStat.SHIELD_RECHARGE))).toInt().coerceAtLeast(B.Tanks.Combat.minShieldTicks)
    fun ramMoving(p:Int)=ramMoveX[p]*ramMoveX[p]+ramMoveY[p]*ramMoveY[p]>.0001f
    fun droneImpact(p:Int)=evolution[p].droneSpec?.let{(selectedMode(p)?.impact ?: 1f)*damage(p)*it.impact*signatureFactor(p,SignatureEffect.DRONE_POWER)*techniqueMultiplier(p,TechniqueBoost.DRONE_IMPACT)*arsenalFactor(p,ArsenalStat.DRONES)}?:0f
    fun droneCapacity(p:Int):Int {
        val frame=evolution[p]
        val base=frame.droneSpec?.cap ?: return 0
        return if(frame==TankEvolution.SWARM && activeKind(p,TechniqueKind.SWARM_BROOD))base*2 else base
    }
    fun droneCommandRange(p:Int,extra:Float=0f):Float {
        val spec=evolution[p].droneSpec?:return 0f
        return (spec.reach*fitting(p)*(1f+(upgradeDelta(p,UpgradeStat.RANGE)+extra)*B.Tanks.DroneControl.rangeBonusShare+skill(p,SkillBonus.RANGE)*(.01f*B.Tanks.DroneControl.rangeBonusShare))*arsenalFactor(p,ArsenalStat.DRONE_RANGE)).coerceAtMost(B.Tanks.Combat.maxDroneRange)
    }
    fun droneReplacementTicks(p:Int,extra:Float=0f,temporary:Boolean=true):Int {
        val spec=evolution[p].droneSpec?:return 0
        var rate=(1f+upgradeDelta(p,UpgradeStat.FIRE_RATE)+extra)*character[p].fireScale*skillFactor(p,SkillBonus.FIRE_RATE)*expansionFactor(p,ExpansionEffect.TEMPO)*weaponRateFactor(p, drones = true)
        if (calibratedArsenal(p)) rate *= B.Arsenal.Campaign.fireRate
        if (impossibleArsenal(p)) rate *= B.Arsenal.ImpossibleCampaign.fireRate
        if(has(p,Perks.HEAVY_ROUNDS))rate*=B.Tanks.Perks.heavyRoundsFire
        if(temporary&&has(p,Perks.OVERCLOCK)&&sinceHit[p]>=OVERCLOCK_TICKS)rate*=B.Tanks.Perks.overclockRate
        if(temporary&&surge[p]>0)rate*=Elite.SURGE_FIRE
        val floor=if(evolution[p]==TankEvolution.MOTHERSHIP)B.Tanks.Combat.mothershipRefillFloorTicks else B.Tanks.Combat.minRefillTicks
        return (spec.respawn*TICK_HZ/rate.coerceIn(B.Tanks.Combat.minDroneRate,B.Tanks.Combat.maxDroneRate)).toInt().coerceAtLeast(floor)
    }
    fun usefulCardLevels(p:Int,id:Int,requested:Int,expandedSolo:Boolean=false,rankStrength:Float=1f):Int {
        if(requested<=0||!Upgrades.offered(id,evolution[p],expandedSolo))return 0
        if(id==Upgrades.DAMAGE_RESISTANCE){
            val current=damageResistance(p)
            val limit=B.Arsenal.CombatTree.soloResistanceCapPercent*.01f
            val step=Upgrades.amount(id,UpgradeStat.DAMAGE_RESISTANCE) * rankStrength
            return (1..requested).lastOrNull{(current+step*it).coerceAtMost(limit)>(current+step*(it-1)).coerceAtMost(limit)+.0001f}?:0
        }
        if(id==Upgrades.SHIELD_RECHARGE){
            val delta=Upgrades.amount(id,UpgradeStat.SHIELD_RECHARGE) * rankStrength
            return (1..requested).lastOrNull{shieldTicks(p,it*delta)<shieldTicks(p,(it-1)*delta)}?:0
        }
        if(evolution[p].melee && id==Upgrades.CALIBER){
            val current=upgradeDelta(p,UpgradeStat.CALIBER)
            val gear=arsenalBonus(p,ArsenalStat.CALIBER)
            val step=Upgrades.amount(id,UpgradeStat.CALIBER) * rankStrength
            return (1..requested).lastOrNull {
                RamGeometry.sizeScale(current+step*it,gear)>RamGeometry.sizeScale(current+step*(it-1),gear)+.0001f
            } ?: 0
        }
        if(id==Upgrades.CRITICAL_CHANCE){
            val step=Upgrades.amount(id,UpgradeStat.CRIT_CHANCE) * rankStrength
            return (1..requested).lastOrNull{(criticalChance(p)+step*it).coerceAtMost(B.Tanks.Combat.maxCritChance)>(criticalChance(p)+step*(it-1)).coerceAtMost(B.Tanks.Combat.maxCritChance)+.0001f}?:0
        }
        if(evolution[p].drones&&id==Upgrades.PIERCE){
            if (rankStrength == 1f) return minOf(requested,(5-droneTargets(p)).coerceAtLeast(0))
            return (1..requested).lastOrNull {
                droneTargets(p,it*rankStrength)>droneTargets(p,(it-1)*rankStrength)
            } ?: 0
        }
        if(id==Upgrades.REGEN){
            val current=upgradeDelta(p,UpgradeStat.REGEN)
            if(!evolution[p].melee && rankStrength == 1f) return (1..requested).lastOrNull{
                rangedRegenSeconds(p,current.toInt()+it)<rangedRegenSeconds(p,current.toInt()+it-1)
            } ?: 0
            val step=Upgrades.amount(id,UpgradeStat.REGEN) * rankStrength
            return (1..requested).lastOrNull{
                regenIntervalTicks(p,current+step*it)<regenIntervalTicks(p,current+step*(it-1))
            } ?: 0
        }
        if(!evolution[p].drones)return requested
        val fire=Upgrades.amount(id,UpgradeStat.FIRE_RATE) * rankStrength
        val range=Upgrades.amount(id,UpgradeStat.RANGE) * rankStrength
        if(fire==0f&&range==0f)return requested
        var useful=0
        for(n in 1..requested){
            val faster=fire>0f&&droneReplacementTicks(p,fire*n,false)<droneReplacementTicks(p,fire*(n-1),false)
            val farther=range>0f&&droneCommandRange(p,range*n)>droneCommandRange(p,range*(n-1))+.001f
            if(faster||farther)useful=n
        }
        return useful
    }
    fun wealth(p: Int) = (runLayers[p].factor(GeneralTrack.FORTUNE)-1f) + upgradeDelta(p,UpgradeStat.WEALTH)+(if(has(p,Perks.SIPHON))B.Tanks.Perks.siphonShare else 0f) + arsenalBonus(p,ArsenalStat.COIN_INCOME)*.01f
    fun magnet(p: Int) = scaled(p, UpgradeStat.MAGNET, Balance.MAGNET_RADIUS) * arsenalFactor(p, ArsenalStat.MAGNET) * skillFactor(p,SkillBonus.PICKUP) * (1f + .015f * runLayers[p].sideRank(0)) * if (has(p, Perks.MAGNET_CORE)) B.Tanks.Perks.magnetFactor else 1f
    fun droneRadius(p:Int)=(if(evolution[p]==TankEvolution.MOTHERSHIP)B.Tanks.DroneControl.fleetRadiusScale else 1f)*scaled(p,UpgradeStat.CALIBER,DroneWing.RADIUS)*signatureFactor(p,SignatureEffect.DRONE_RADIUS)*signatureFactor(p,SignatureEffect.DRONE_POWER)*arsenalFactor(p,ArsenalStat.CALIBER)
    internal fun droneSpeed(p:Int):Float {
        val frame=evolution[p]
        val spec=frame.droneSpec ?: return 0f
        val velocity=(bulletSpeed(p)/(Balance.BULLET_SPEED*frame.velocity)).coerceIn(1f,3f)
        val cruise=spec.speed*(if(has(p,Perks.FINAL_FORM))B.Global.Evolution.finalFormHandling else 1f)*
            (1f+(velocity-1f)*B.Tanks.DroneControl.velocityShare)
        return maxOf(cruise,moveSpeed(p)*B.Tanks.DroneControl.escortSpeedRatio)*
            (if(activeKind(p,TechniqueKind.WING_SURGE))B.Abilities.Curves.wingSpeedMultiplier else 1f)*
            arsenalFactor(p,ArsenalStat.DRONE_SPEED)*(1f+upgradeDelta(p,UpgradeStat.DRONE_SPEED))
    }
    fun droneHealth(p: Int): Int {
        val base = evolution[p].droneSpec?.hp ?: return 0
        return kotlin.math.ceil(base * arsenalFactor(p, ArsenalStat.DRONE_HEALTH)).toInt()
    }
    fun droneTargets(p:Int, extra:Float=0f)=if(evolution[p].drones)(1+(upgradeDelta(p,UpgradeStat.PIERCE)+extra).toInt()+arsenalPoints(p,ArsenalStat.PIERCE)+if(has(p,Perks.HEAVY_ROUNDS))1 else 0).coerceIn(1,5) else 0
    // Snapshot radius is the current weapon's physical contact radius.
    fun bulletRadius(p: Int) = when {
        evolution[p].drones -> droneRadius(p)
        // The existing snapshot radius is the active weapon geometry for every class.
        evolution[p].melee -> ramRadius(p)
        else -> (if(activeKind(p,TechniqueKind.RAIL_BURST))B.Abilities.Curves.railWidthMultiplier else 1f)*scaled(p, UpgradeStat.CALIBER, dev.david.tessel.core.content.TankWeaponGeometry.baseRadius(evolution[p]))*signatureFactor(p,SignatureEffect.CALIBER)*(if(PassiveExpansion.signature(evolution[p])!=SignatureEffect.CALIBER)fitting(p) else 1f)*arsenalFactor(p,ArsenalStat.CALIBER)
    }
    // A joining phone uses the actual host radius, not its partial replica ranks.
    val remoteVisualRadius=FloatArray(MAX_PLAYERS)
    fun visualBulletRadius(p:Int)=remoteVisualRadius[p].takeIf{it>0f}?:bulletRadius(p)

    private fun scaled(p: Int, stat: UpgradeStat, base: Float) = base * (1f + upgradeDelta(p,stat))

    /** [bonusHp] comes from the difficulty: Easy starts with more health, Impossible with less. */
    fun reset(count: Int, bonusHp: Int = 0) {
        arsenalLoadouts.fill(ArsenalLoadout.EMPTY)
        arsenalProgress.fill(null)
        campaignDifficulty = Difficulty.NORMAL
        arsenalFactors.fill(null)
        for (seat in arsenalBonuses) seat.fill(0)
        for (i in 0 until MAX_PLAYERS) {
            // A lone player starts dead centre, a team stands in a row around it.
            x[i] = ARENA_W / 2f + (i - (count - 1) / 2f) * 70f
            y[i] = ARENA_H / 2f
            prevX[i] = x[i]
            prevY[i] = y[i]
            aimX[i] = 1f
            aimY[i] = 0f
            character[i] = CharacterDef.BALANCED
            evolution[i] = TankEvolution.BASIC
            defenseCooldown[i]=0
            shieldCooldown[i] = 0
            ramMoveX[i]=0f;ramMoveY[i]=0f;ramEngaged[i]=false;regenProgress[i]=0;remoteVisualRadius[i]=0f
            sawSpeed[i]=0f;ramBudget[i]=0;ramBudgetUntil[i]=0
            lastEvolutionStage[i] = 0
            upgradeSpent[i].fill(0)
            finishes[i].fill(-1)
            appearance[i] = dev.david.tessel.core.content.TankLook()
            maxHp[i] = (Balance.PLAYER_HP + bonusHp).coerceAtLeast(1)
            hp[i] = if (i < count) maxHp[i] else 0
            invuln[i] = 0
            hurt[i] = 0
            reload[i] = 0f
            revive[i] = 0
            present[i] = i < count
            coins[i] = 0
            earned[i] = 0
            kills[i] = 0
            points[i] = 0
            killedBy[i] = Cause.NONE
            fired[i] = 0
            dealt[i] = 0f
            taken[i] = 0
            downs[i] = 0
            revived[i] = 0
            levels[i].fill(0)
            missionMask[i] = 0
            perks[i] = 0
            rankPowerBonus[i].fill(0);cardQuality[i]=0;runLayers[i]=RunLayers.EMPTY;startingSkillNodes[i]=0L;expansionProfiles[i]=ExpansionProfile.EMPTY;techniqueActive[i]=0;techniqueCooldown[i]=0;techniquePreview[i]=false;replicatedChoice[i]=-1;replicatedRank[i]=-1;setSkills(i,0L)
            windUsed[i] = false
            sinceHit[i] = OVERCLOCK_TICKS
            surge[i] = 0
            stun[i] = 0
            poisonTicks[i] = 0
            poisonSource[i] = -1
        }
    }

    /** New-run-only character selection. */
    fun chooseCharacter(p: Int, def: CharacterDef, bonusHp: Int) {
        require(p in 0 until MAX_PLAYERS && present[p])
        character[p] = def
        maxHp[p] = (Balance.PLAYER_HP + bonusHp + def.extraHp).coerceAtLeast(1)
        hp[p] = maxHp[p]
    }

    fun remember() {
        x.copyInto(prevX)
        y.copyInto(prevY)
    }
}

class BulletPool(private val capacity: Int) {
    val id = IntArray(capacity)
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val prevX = FloatArray(capacity)
    val prevY = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val life = IntArray(capacity)
    val damage = FloatArray(capacity)
    val penetration = FloatArray(capacity)
    /** Host-authoritative single-use interception power, never affects enemy-hit reports. */
    val counterPower = FloatArray(capacity)
    val radius = FloatArray(capacity)
    val owner = IntArray(capacity)

    /** For enemy shots: the type of enemy that fired it, or -1. */
    val source = IntArray(capacity)

    /** Enemies it may still pass through. */
    val pierce = IntArray(capacity)

    /** Id of the enemy it last went through, so a piercing bullet does not hit the same one twice. */
    val lastHit = IntArray(capacity)
    private val hitCount = IntArray(capacity)
    private val hitHistory = IntArray(capacity * 64)
    fun hasHit(i:Int, enemy:Int):Boolean { if(lastHit[i]==enemy)return true; for(k in 0 until hitCount[i])if(hitHistory[i*64+k]==enemy)return true;return false }
    fun recordHit(i:Int,enemy:Int){lastHit[i]=enemy;val n=hitCount[i];if(n<64){hitHistory[i*64+n]=enemy;hitCount[i]=n+1}}

    var count = 0
        private set

    fun add(id: Int, x: Float, y: Float, vx: Float, vy: Float, life: Int, damage: Float, radius: Float, pierce: Int, owner: Int): Int {
        if (count == capacity) return -1
        val i = count++
        this.id[i] = id
        this.x[i] = x
        this.y[i] = y
        prevX[i] = x
        prevY[i] = y
        this.vx[i] = vx
        this.vy[i] = vy
        this.life[i] = life
        this.damage[i] = damage
        penetration[i] = 0f
        counterPower[i]=0f
        this.radius[i] = radius
        this.pierce[i] = pierce
        lastHit[i] = -1
        hitCount[i]=0
        this.owner[i] = owner
        source[i] = -1
        return i
    }

    fun remember() {
        x.copyInto(prevX, endIndex = count)
        y.copyInto(prevY, endIndex = count)
    }

    /** Drops every bullet whose life ran out. */
    fun sweep() {
        for (i in count - 1 downTo 0) if (life[i] <= 0) removeAt(i)
    }

    fun clear() {
        count = 0
    }

    private fun removeAt(i: Int) {
        val last = --count
        if (i == last) return
        id[i] = id[last]
        x[i] = x[last]
        y[i] = y[last]
        prevX[i] = prevX[last]
        prevY[i] = prevY[last]
        vx[i] = vx[last]
        vy[i] = vy[last]
        life[i] = life[last]
        damage[i] = damage[last]
        penetration[i] = penetration[last]
        counterPower[i]=counterPower[last]
        radius[i] = radius[last]
        pierce[i] = pierce[last]
        lastHit[i] = lastHit[last]
        hitCount[i]=hitCount[last]
        hitHistory.copyInto(hitHistory,i*64,last*64,last*64+hitCount[last])
        owner[i] = owner[last]
        source[i] = source[last]
    }
}

class EnemyPool(private val capacity: Int) {
    val id = IntArray(capacity)
    val type = IntArray(capacity)
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val prevX = FloatArray(capacity)
    val prevY = FloatArray(capacity)

    // Host-only steering, carried with the enemy when the pool compacts.
    val dodgeX = FloatArray(capacity)
    val dodgeY = FloatArray(capacity)

    /** Knockback velocity, decays every tick. */
    val kx = FloatArray(capacity)
    val ky = FloatArray(capacity)
    val hp = FloatArray(capacity)
    internal val ramHitAt = Array(MAX_PLAYERS) { IntArray(capacity) }
    internal val ramKnockbackAt = IntArray(capacity)

    /** Ticks left of the white hit flash. */
    val flash = IntArray(capacity)

    /** Facing in radians; only shapes that are not round use it. */
    val angle = FloatArray(capacity)
    val maxHp = FloatArray(capacity)

    /** Own velocity, for things that keep a heading (bouncers, chargers) or a target point (parkers). */
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)

    /** Ticks until the next attack. */
    val timer = IntArray(capacity)

    /** Step in a routine (charging, parked, a boss phase) and ticks spent in it. */
    val mode = IntArray(capacity)
    val modeTicks = IntArray(capacity)
    val battlePhase = IntArray(capacity)
    val signal = IntArray(capacity)
    val pattern = IntArray(capacity)
    val reserve = FloatArray(capacity)
    val markX = FloatArray(capacity)
    val markY = FloatArray(capacity)
    val reflectAt = IntArray(capacity)
    val phaseTicks = IntArray(capacity)

    /** Free per-routine value: orbit direction, spiral angle, children released. */
    val aux = FloatArray(capacity)

    /** 0..1 build-up before an attack, drawn so nothing fires without warning. */
    val cue = FloatArray(capacity)

    /** An [Elite] trait, or 0. */
    val elite = IntArray(capacity)
    internal val eliteAidBudget = FloatArray(capacity)
    internal val eliteRecoveryReceived = FloatArray(capacity)
    internal val eliteAidAt = IntArray(capacity)
    internal val eliteAidPulseUntil = IntArray(capacity)

    var count = 0
        private set

    fun add(id: Int, type: Int, x: Float, y: Float, hp: Float): Int {
        if (count == capacity) return -1
        val i = count++
        this.id[i] = id
        this.type[i] = type
        this.x[i] = x
        this.y[i] = y
        prevX[i] = x
        prevY[i] = y
        kx[i] = 0f
        ky[i] = 0f
        dodgeX[i] = 0f
        dodgeY[i] = 0f
        this.hp[i] = hp
        maxHp[i] = hp
        flash[i] = 0
        angle[i] = 0f
        vx[i] = 0f
        vy[i] = 0f
        timer[i] = 0
        mode[i] = 0
        modeTicks[i] = 0
        battlePhase[i] = 1
        signal[i] = 0
        pattern[i] = 0
        reserve[i] = 0f
        markX[i] = 0f
        markY[i] = 0f
        reflectAt[i] = 0
        phaseTicks[i] = 0
        aux[i] = 0f
        cue[i] = 0f
        elite[i] = 0
        eliteAidBudget[i] = 0f
        eliteRecoveryReceived[i] = 0f
        eliteAidAt[i] = 0
        eliteAidPulseUntil[i] = 0
        for (seat in ramHitAt.indices) ramHitAt[seat][i] = 0
        ramKnockbackAt[i] = 0
        return i
    }

    fun remember() {
        x.copyInto(prevX, endIndex = count)
        y.copyInto(prevY, endIndex = count)
    }

    fun sweep() {
        for (i in count - 1 downTo 0) if (hp[i] <= 0f) removeAt(i)
    }

    fun clear() {
        count = 0
    }

    private fun removeAt(i: Int) {
        val last = --count
        if (i == last) return
        id[i] = id[last]
        type[i] = type[last]
        x[i] = x[last]
        y[i] = y[last]
        prevX[i] = prevX[last]
        prevY[i] = prevY[last]
        kx[i] = kx[last]
        ky[i] = ky[last]
        for (seat in ramHitAt.indices) ramHitAt[seat][i] = ramHitAt[seat][last]
        ramKnockbackAt[i] = ramKnockbackAt[last]
        hp[i] = hp[last]
        maxHp[i] = maxHp[last]
        flash[i] = flash[last]
        angle[i] = angle[last]
        vx[i] = vx[last]
        vy[i] = vy[last]
        timer[i] = timer[last]
        mode[i] = mode[last]
        modeTicks[i] = modeTicks[last]
        battlePhase[i] = battlePhase[last]
        signal[i] = signal[last]
        pattern[i] = pattern[last]
        reserve[i] = reserve[last]
        markX[i] = markX[last]
        markY[i] = markY[last]
        reflectAt[i] = reflectAt[last]
        phaseTicks[i] = phaseTicks[last]
        aux[i] = aux[last]
        cue[i] = cue[last]
        elite[i] = elite[last]
        eliteAidBudget[i] = eliteAidBudget[last]
        eliteRecoveryReceived[i] = eliteRecoveryReceived[last]
        eliteAidAt[i] = eliteAidAt[last]
        eliteAidPulseUntil[i] = eliteAidPulseUntil[last]
        dodgeX[i] = dodgeX[last]
        dodgeY[i] = dodgeY[last]
    }
}

class CoinPool(private val capacity: Int) {
    val id = IntArray(capacity)
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val prevX = FloatArray(capacity)
    val prevY = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    val value = IntArray(capacity)

    /** Player the coin is flying to, or -1 while it lies on the floor. */
    val target = IntArray(capacity)

    var count = 0
        private set

    fun add(id: Int, x: Float, y: Float, vx: Float, vy: Float, value: Int): Int {
        if (count == capacity) return -1
        val i = count++
        this.id[i] = id
        this.x[i] = x
        this.y[i] = y
        prevX[i] = x
        prevY[i] = y
        this.vx[i] = vx
        this.vy[i] = vy
        this.value[i] = value
        target[i] = -1
        return i
    }

    fun remember() {
        x.copyInto(prevX, endIndex = count)
        y.copyInto(prevY, endIndex = count)
    }

    fun sweep() {
        for (i in count - 1 downTo 0) if (value[i] <= 0) removeAt(i)
    }

    fun clear() {
        count = 0
    }

    private fun removeAt(i: Int) {
        val last = --count
        if (i == last) return
        id[i] = id[last]
        x[i] = x[last]
        y[i] = y[last]
        prevX[i] = prevX[last]
        prevY[i] = prevY[last]
        vx[i] = vx[last]
        vy[i] = vy[last]
        value[i] = value[last]
        target[i] = target[last]
    }
}
