package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

import kotlin.math.pow
import kotlin.math.roundToInt

enum class UpgradeStat { DAMAGE, DAMAGE_BONUS, FIRE_RATE, VOLLEY, VELOCITY, PIERCE, RANGE, SPEED, SPEED_BONUS, MAX_HP, WEALTH, MAGNET, CALIBER, RAM, HEAL, REGEN, SHIELD_RECHARGE, DRONE_POWER, CRIT_CHANCE, CRIT_POWER }

data class StatEffect(val stat: UpgradeStat, val amount: Float)

class UpgradeDef(
    val name: String,
    val blurb: String,
    val basePrice: Int,
    val maxLevel: Int,
    /** What one level adds: a share of the base value, or a whole count for counted upgrades. */
    val step: Float,
    val family: CardFamily = CardFamily.GUN,
    val secondaryStep: Float = 0f,
    val stat: UpgradeStat,
    val secondaryStat: UpgradeStat? = null,
) {
    val effects = if (secondaryStat == null) listOf(StatEffect(stat, step)) else listOf(StatEffect(stat, step), StatEffect(secondaryStat, secondaryStep))
}

/** Everything the between-stage shop sells. Ids index into each player's level array. */
object Upgrades {
    const val DAMAGE = 0
    const val FIRE_RATE = 1
    const val MULTISHOT = 2
    const val VELOCITY = 3
    const val PIERCE = 4
    const val RANGE = 5
    const val SPEED = 6
    const val MAX_HEALTH = 7
    const val WEALTH = 8
    const val MAGNET = 9
    const val CALIBER = 10
    const val RAM_DAMAGE = 11
    const val HEAL_POWER = 12
    const val FIELD_MEDIC = 13
    const val AFTERBURNER = 14
    const val TITAN_PLATING = 15
    const val CORE_BREAKER = 16
    const val REGEN = 17
    const val SHIELD_RECHARGE = 18
    const val DRONE_POWER = 19
    const val RESERVE_POWER = 20
    const val RESERVE_HULL = 21
    const val RESERVE_DRIVE = 22
    const val SCAVENGER=23
    const val PHASE_CAPACITOR=24
    const val GUARDIAN_KIT=25
    const val DRONE_RELAY=26
    const val CRITICAL_CHANCE=27
    const val CRITICAL_DAMAGE=28
    const val CANNON_CYCLE=29
    const val CANNON_PAYLOAD=30

    private val defs = arrayOf(
        UpgradeDef("Damage", "+15% base weapon damage: bullets, drones or ram impact", basePrice = B.Shop.Upgrades.DAMAGE.basePrice, maxLevel = B.Shop.Upgrades.DAMAGE.maxLevel, step = B.Shop.Upgrades.DAMAGE.step, stat = UpgradeStat.DAMAGE, secondaryStep = B.Shop.Upgrades.DAMAGE.secondaryStep),
        UpgradeDef("Fire Rate", "+10% shot or drone replacement rate", basePrice = B.Shop.Upgrades.FIRE_RATE.basePrice, maxLevel = B.Shop.Upgrades.FIRE_RATE.maxLevel, step = B.Shop.Upgrades.FIRE_RATE.step, stat = UpgradeStat.FIRE_RATE, secondaryStep = B.Shop.Upgrades.FIRE_RATE.secondaryStep),
        UpgradeDef("Multishot", "One more bullet per shot", basePrice = B.Shop.Upgrades.MULTISHOT.basePrice, maxLevel = B.Shop.Upgrades.MULTISHOT.maxLevel, step = B.Shop.Upgrades.MULTISHOT.step, stat = UpgradeStat.VOLLEY, secondaryStep = B.Shop.Upgrades.MULTISHOT.secondaryStep),
        UpgradeDef("Velocity", "+10% bullet speed", basePrice = B.Shop.Upgrades.VELOCITY.basePrice, maxLevel = B.Shop.Upgrades.VELOCITY.maxLevel, step = B.Shop.Upgrades.VELOCITY.step, stat = UpgradeStat.VELOCITY, secondaryStep = B.Shop.Upgrades.VELOCITY.secondaryStep),
        UpgradeDef("Pierce", "Bullets go through one more enemy", basePrice = B.Shop.Upgrades.PIERCE.basePrice, maxLevel = B.Shop.Upgrades.PIERCE.maxLevel, step = B.Shop.Upgrades.PIERCE.step, stat = UpgradeStat.PIERCE, secondaryStep = B.Shop.Upgrades.PIERCE.secondaryStep),
        UpgradeDef("Range", "+12% bullet range; drones gain half as much command range", basePrice = B.Shop.Upgrades.RANGE.basePrice, maxLevel = B.Shop.Upgrades.RANGE.maxLevel, step = B.Shop.Upgrades.RANGE.step, stat = UpgradeStat.RANGE, secondaryStep = B.Shop.Upgrades.RANGE.secondaryStep),
        UpgradeDef("Speed", "+6% move speed", basePrice = B.Shop.Upgrades.SPEED.basePrice, maxLevel = B.Shop.Upgrades.SPEED.maxLevel, step = B.Shop.Upgrades.SPEED.step, family = CardFamily.MOBILITY, stat = UpgradeStat.SPEED, secondaryStep = B.Shop.Upgrades.SPEED.secondaryStep),
        UpgradeDef("Max Health", "One more health pip, filled", basePrice = B.Shop.Upgrades.MAX_HEALTH.basePrice, maxLevel = B.Shop.Upgrades.MAX_HEALTH.maxLevel, step = B.Shop.Upgrades.MAX_HEALTH.step, family = CardFamily.HEALTH, stat = UpgradeStat.MAX_HP, secondaryStep = B.Shop.Upgrades.MAX_HEALTH.secondaryStep),
        UpgradeDef("Wealth", "+15% coin value", basePrice = B.Shop.Upgrades.WEALTH.basePrice, maxLevel = B.Shop.Upgrades.WEALTH.maxLevel, step = B.Shop.Upgrades.WEALTH.step, family = CardFamily.ECONOMY, stat = UpgradeStat.WEALTH, secondaryStep = B.Shop.Upgrades.WEALTH.secondaryStep),
        UpgradeDef("Magnet", "+25% coin pickup reach", basePrice = B.Shop.Upgrades.MAGNET.basePrice, maxLevel = B.Shop.Upgrades.MAGNET.maxLevel, step = B.Shop.Upgrades.MAGNET.step, family = CardFamily.ECONOMY, stat = UpgradeStat.MAGNET, secondaryStep = B.Shop.Upgrades.MAGNET.secondaryStep),
        UpgradeDef("Caliber", "+15% bullet size", basePrice = B.Shop.Upgrades.CALIBER.basePrice, maxLevel = B.Shop.Upgrades.CALIBER.maxLevel, step = B.Shop.Upgrades.CALIBER.step, stat = UpgradeStat.CALIBER, secondaryStep = B.Shop.Upgrades.CALIBER.secondaryStep),
        UpgradeDef("Ram Damage", "+1 retaliation damage; melee also gains 7.5% base impact per level", basePrice = B.Shop.Upgrades.RAM_DAMAGE.basePrice, maxLevel = B.Shop.Upgrades.RAM_DAMAGE.maxLevel, step = B.Shop.Upgrades.RAM_DAMAGE.step, family = CardFamily.RAM, stat = UpgradeStat.RAM, secondaryStep = B.Shop.Upgrades.RAM_DAMAGE.secondaryStep),
        UpgradeDef("Heal Power", "Shop healing restores one more pip", basePrice = B.Shop.Upgrades.HEAL_POWER.basePrice, maxLevel = B.Shop.Upgrades.HEAL_POWER.maxLevel, step = B.Shop.Upgrades.HEAL_POWER.step, family = CardFamily.HEALTH, stat = UpgradeStat.HEAL, secondaryStep = B.Shop.Upgrades.HEAL_POWER.secondaryStep),
        UpgradeDef("Field Medic", "Shop healing restores two extra pips", basePrice = B.Shop.Upgrades.FIELD_MEDIC.basePrice, maxLevel = B.Shop.Upgrades.FIELD_MEDIC.maxLevel, step = B.Shop.Upgrades.FIELD_MEDIC.step, family = CardFamily.HEALTH, stat = UpgradeStat.HEAL, secondaryStep = B.Shop.Upgrades.FIELD_MEDIC.secondaryStep),
        UpgradeDef("Afterburner", "+18% movement speed", basePrice = B.Shop.Upgrades.AFTERBURNER.basePrice, maxLevel = B.Shop.Upgrades.AFTERBURNER.maxLevel, step = B.Shop.Upgrades.AFTERBURNER.step, family = CardFamily.MOBILITY, stat = UpgradeStat.SPEED_BONUS, secondaryStep = B.Shop.Upgrades.AFTERBURNER.secondaryStep),
        UpgradeDef("Titan Plating", "+4 max HP, filled; +3 retaliation damage", basePrice = B.Shop.Upgrades.TITAN_PLATING.basePrice, maxLevel = B.Shop.Upgrades.TITAN_PLATING.maxLevel, step = B.Shop.Upgrades.TITAN_PLATING.step, family = CardFamily.RAM, secondaryStep = B.Shop.Upgrades.TITAN_PLATING.secondaryStep, stat = UpgradeStat.MAX_HP, secondaryStat = UpgradeStat.RAM),
        UpgradeDef("Core Breaker", "+80% bullet or drone impact damage", basePrice = B.Shop.Upgrades.CORE_BREAKER.basePrice, maxLevel = B.Shop.Upgrades.CORE_BREAKER.maxLevel, step = B.Shop.Upgrades.CORE_BREAKER.step, family = CardFamily.GUN, stat = UpgradeStat.DAMAGE_BONUS, secondaryStep = B.Shop.Upgrades.CORE_BREAKER.secondaryStep),
        UpgradeDef("Regeneration", "Recover health during combat; each level shortens the interval", basePrice = B.Shop.Upgrades.REGEN.basePrice, maxLevel = B.Shop.Upgrades.REGEN.maxLevel, step = B.Shop.Upgrades.REGEN.step, family=CardFamily.HEALTH, stat=UpgradeStat.REGEN, secondaryStep = B.Shop.Upgrades.REGEN.secondaryStep),
        UpgradeDef("Shield Recharge", "12% faster impact shield recovery", basePrice = B.Shop.Upgrades.SHIELD_RECHARGE.basePrice, maxLevel = B.Shop.Upgrades.SHIELD_RECHARGE.maxLevel, step = B.Shop.Upgrades.SHIELD_RECHARGE.step, family=CardFamily.RAM, stat=UpgradeStat.SHIELD_RECHARGE, secondaryStep = B.Shop.Upgrades.SHIELD_RECHARGE.secondaryStep),
        UpgradeDef("Drone Power", "+10% drone impact damage", basePrice = B.Shop.Upgrades.DRONE_POWER.basePrice, maxLevel = B.Shop.Upgrades.DRONE_POWER.maxLevel, step = B.Shop.Upgrades.DRONE_POWER.step, stat=UpgradeStat.DRONE_POWER, secondaryStep = B.Shop.Upgrades.DRONE_POWER.secondaryStep),
        UpgradeDef("Reserve Power", "+3% base damage / Rammer impact", basePrice = B.Shop.Upgrades.RESERVE_POWER.basePrice, maxLevel = B.Shop.Upgrades.RESERVE_POWER.maxLevel, step = B.Shop.Upgrades.RESERVE_POWER.step, stat=UpgradeStat.DAMAGE, secondaryStep = B.Shop.Upgrades.RESERVE_POWER.secondaryStep),
        UpgradeDef("Reserve Hull", "+1 filled health pip", basePrice = B.Shop.Upgrades.RESERVE_HULL.basePrice, maxLevel = B.Shop.Upgrades.RESERVE_HULL.maxLevel, step = B.Shop.Upgrades.RESERVE_HULL.step, family=CardFamily.HEALTH, stat=UpgradeStat.MAX_HP, secondaryStep = B.Shop.Upgrades.RESERVE_HULL.secondaryStep),
        UpgradeDef("Reserve Drive", "+1.5% movement speed", basePrice = B.Shop.Upgrades.RESERVE_DRIVE.basePrice, maxLevel = B.Shop.Upgrades.RESERVE_DRIVE.maxLevel, step = B.Shop.Upgrades.RESERVE_DRIVE.step, family=CardFamily.MOBILITY, stat=UpgradeStat.SPEED, secondaryStep = B.Shop.Upgrades.RESERVE_DRIVE.secondaryStep),
        UpgradeDef("Scavenger", "+30% pickup radius; +10% coin value", basePrice = B.Shop.Upgrades.SCAVENGER.basePrice, maxLevel = B.Shop.Upgrades.SCAVENGER.maxLevel, step = B.Shop.Upgrades.SCAVENGER.step, family=CardFamily.ECONOMY, stat=UpgradeStat.MAGNET,secondaryStat=UpgradeStat.WEALTH,secondaryStep = B.Shop.Upgrades.SCAVENGER.secondaryStep),
        UpgradeDef("Phase Capacitor", "+12% firing / drone refill rate; +10% projectile range (half for drones)", basePrice = B.Shop.Upgrades.PHASE_CAPACITOR.basePrice,maxLevel = B.Shop.Upgrades.PHASE_CAPACITOR.maxLevel,step = B.Shop.Upgrades.PHASE_CAPACITOR.step,stat=UpgradeStat.FIRE_RATE,secondaryStat=UpgradeStat.RANGE,secondaryStep = B.Shop.Upgrades.PHASE_CAPACITOR.secondaryStep),
        UpgradeDef("Guardian Kit", "+2 filled HP; +1 HP per shop heal",basePrice = B.Shop.Upgrades.GUARDIAN_KIT.basePrice,maxLevel = B.Shop.Upgrades.GUARDIAN_KIT.maxLevel,step = B.Shop.Upgrades.GUARDIAN_KIT.step,family=CardFamily.HEALTH,stat=UpgradeStat.MAX_HP,secondaryStat=UpgradeStat.HEAL,secondaryStep = B.Shop.Upgrades.GUARDIAN_KIT.secondaryStep),
        UpgradeDef("Drone Relay", "+25% drone impact damage",basePrice = B.Shop.Upgrades.DRONE_RELAY.basePrice,maxLevel = B.Shop.Upgrades.DRONE_RELAY.maxLevel,step = B.Shop.Upgrades.DRONE_RELAY.step,stat=UpgradeStat.DRONE_POWER, secondaryStep = B.Shop.Upgrades.DRONE_RELAY.secondaryStep),
        UpgradeDef("Critical Chance","+3 percentage points critical hit chance",basePrice = B.Shop.Upgrades.CRITICAL_CHANCE.basePrice,maxLevel = B.Shop.Upgrades.CRITICAL_CHANCE.maxLevel,step = B.Shop.Upgrades.CRITICAL_CHANCE.step,stat=UpgradeStat.CRIT_CHANCE, secondaryStep = B.Shop.Upgrades.CRITICAL_CHANCE.secondaryStep),
        UpgradeDef("Critical Damage","+0.15x critical hit multiplier",basePrice = B.Shop.Upgrades.CRITICAL_DAMAGE.basePrice,maxLevel = B.Shop.Upgrades.CRITICAL_DAMAGE.maxLevel,step = B.Shop.Upgrades.CRITICAL_DAMAGE.step,stat=UpgradeStat.CRIT_POWER, secondaryStep = B.Shop.Upgrades.CRITICAL_DAMAGE.secondaryStep),
        UpgradeDef("Cannon Cycle","+8% cannon firing rate",basePrice = B.Shop.Upgrades.CANNON_CYCLE.basePrice,maxLevel = B.Shop.Upgrades.CANNON_CYCLE.maxLevel,step = B.Shop.Upgrades.CANNON_CYCLE.step,stat=UpgradeStat.FIRE_RATE, secondaryStep = B.Shop.Upgrades.CANNON_CYCLE.secondaryStep),
        UpgradeDef("Heavy Payload","+8% base cannon damage; +10% projectile size",basePrice = B.Shop.Upgrades.CANNON_PAYLOAD.basePrice,maxLevel = B.Shop.Upgrades.CANNON_PAYLOAD.maxLevel,step = B.Shop.Upgrades.CANNON_PAYLOAD.step,stat=UpgradeStat.DAMAGE,secondaryStat=UpgradeStat.CALIBER,secondaryStep = B.Shop.Upgrades.CANNON_PAYLOAD.secondaryStep),
    )

    val count get() = defs.size
    fun firstStage(id:Int)=if (id in 0 until count) B.Shop.Upgrades[id].firstStage else 1
    fun availableAt(id: Int, stage: Int) = id in 0 until count && stage>=firstStage(id)
    fun offered(id: Int, frame: TankEvolution): Boolean {
        if(id !in 0 until count)return false
        if(id==CRITICAL_CHANCE||id==CRITICAL_DAMAGE)return !frame.melee
        if(id==CANNON_CYCLE||id==CANNON_PAYLOAD)return frame.heavyCannon
        if(id==MULTISHOT || id==VELOCITY) return false
        if(id==SHIELD_RECHARGE) return frame.melee
        if(id==DRONE_POWER || id==DRONE_RELAY) return frame.drones
        if(id==PHASE_CAPACITOR && frame.melee)return false
        if(frame.melee && (id==FIRE_RATE || id==PIERCE || id==RANGE || id==CALIBER || id==CORE_BREAKER)) return false
        if(!frame.melee && id==RAM_DAMAGE) return false
        return true
    }
    /** Mixed hull upgrades stay useful to all frames, but retaliation is melee-only. */
    fun family(id:Int,frame:TankEvolution)=if(id==TITAN_PLATING&&!frame.melee)CardFamily.HEALTH else of(id).family
    // The rank ID, price and ownership stay the same when the weapon changes.
    fun cardName(id:Int,frame:TankEvolution):String=when{
        frame.drones->when(id){
            DAMAGE->"Damage"; FIRE_RATE->"Reload"; RANGE->"Range"
            PIERCE->"Penetration";CALIBER->"Caliber"
            CORE_BREAKER->"Core Breaker"; RESERVE_POWER->"Reserve Power"
            else->defs[id].name
        }
        frame.melee->when(id){DAMAGE->"Ram Impact";RESERVE_POWER->"Reserve Impact";RAM_DAMAGE->"Impact Force";else->defs[id].name}
        else->if(id==PIERCE)"Penetration" else defs[id].name
    }
    fun cardBlurb(id:Int,levels:Int,frame:TankEvolution):String{
        val n=levels.coerceAtLeast(1)
        if(id==TITAN_PLATING&&!frame.melee)return "+4 max HP, filled"
        if(frame.drones)return when(id){
            DAMAGE->"+${15*n}% base drone impact damage"
            FIRE_RATE->"+${10*n}% drone replacement rate"
            RANGE->"+${6*n}% base drone command range"
            PIERCE->"Hit $n additional overlapping ${if(n==1)"enemy" else "enemies"} per drone attack"
            CALIBER->"+${15*n}% base drone contact and interception radius"
            CORE_BREAKER->"+80% drone impact damage multiplier"
            RESERVE_POWER->"+${3*n}% base drone impact damage"
            DRONE_POWER->"+${10*n}% drone impact damage multiplier"
            DRONE_RELAY->"+25% drone impact damage multiplier"
            PHASE_CAPACITOR->"+12% drone replacement rate; +5% base command range"
            else->blurb(id,levels)
        }
        if(frame.melee)return when(id){
            DAMAGE->"+${15*n}% base ram impact while moving into enemies"
            RESERVE_POWER->"+${3*n}% base ram impact while moving into enemies"
            RAM_DAMAGE->"+$n impact damage; +${(7.5f*n).roundToInt()}% base ram impact"
            TITAN_PLATING->"+4 max HP, filled; +3 impact damage and +22.5% base ram impact"
            else->blurb(id,levels)
        }
        return when(id){DAMAGE->"+${15*n}% damage per bullet";CORE_BREAKER->"+80% bullet damage";else->blurb(id,levels)}
    }
    fun runCap(id: Int) = B.Shop.Upgrades[id].runCap


    // Compiled once. The hot simulation traverses only the relevant effect(s), without filtering or allocation.
    private class Contribution(val id: Int, val amount: Float)
    private val byStat = Array(UpgradeStat.entries.size) { i ->
        defs.flatMapIndexed { id, def -> def.effects.filter { it.stat.ordinal == i }.map { Contribution(id, it.amount) } }.toTypedArray()
    }

    fun delta(levels: IntArray, stat: UpgradeStat): Float {
        var result = 0f
        for (c in byStat[stat.ordinal]) result += levels[c.id] * c.amount
        return result
    }

    /** Used when buying a card with an immediate effect, or setting up a developer run. */
    fun amount(id: Int, stat: UpgradeStat): Float {
        val d = defs[id]
        return (if (d.stat == stat) d.step else 0f) + (if (d.secondaryStat == stat) d.secondaryStep else 0f)
    }

    /** What [levels] levels bought together add, for a rare upgrade's card. */
    fun blurb(id: Int, levels: Int): String {
        if(id==CRITICAL_CHANCE)return "+${3*levels} percentage points critical hit chance"
        if(id==CRITICAL_DAMAGE)return "+${(15*levels)/100f}x critical hit multiplier"
        if(id==CANNON_CYCLE)return "+${8*levels}% cannon firing rate"
        if(id==CANNON_PAYLOAD)return "+${8*levels}% base cannon damage; +${10*levels}% projectile size"
        if (levels <= 1) return defs[id].blurb
        if(id==REGEN) return "+$levels regeneration levels"
        if(id==SHIELD_RECHARGE) return "+${12*levels}% shield recharge rate"
        if(id==DRONE_POWER) return "+${10*levels}% drone damage"
        val pct = { step: Float -> "+${(step * 100 * levels).roundToInt()}%" }
        val more = when (levels) {
            2 -> "Two"
            3 -> "Three"
            else -> "$levels"
        }
        return when (id) {
            DAMAGE -> "${pct(defs[id].step)} damage per bullet"
            FIRE_RATE -> "${pct(defs[id].step)} firing / drone replacement rate"
            MULTISHOT -> "$more more bullets per shot"
            VELOCITY -> "${pct(defs[id].step)} bullet speed"
            PIERCE -> "Bullets go through ${more.lowercase()} more enemies"
            RANGE -> "${pct(defs[id].step)} bullet range (half for drones)"
            SPEED -> "${pct(defs[id].step)} move speed"
            MAX_HEALTH -> "$more more health pips, filled"
            WEALTH -> "${pct(defs[id].step)} coin value"
            MAGNET -> "${pct(defs[id].step)} coin pickup reach"
            CALIBER -> "${pct(defs[id].step)} bullet size"
            RAM_DAMAGE -> "+$levels retaliation; +${(7.5f*levels).roundToInt()}% Rammer base impact"
            HEAL_POWER -> "Shop healing restores $levels more pips"
            RESERVE_POWER -> "${3*levels}% more base damage / impact"
            RESERVE_HULL -> "+$levels filled health pips"
            RESERVE_DRIVE -> "+${1.5f*levels}% movement speed"
            else -> defs[id].blurb
        }
    }

    fun of(id: Int) = defs[id]

    /**
     * Each level costs 23% more than the one before, and everything costs
     * more each stage, because coins are worth more each stage too. Buying the
     * same upgrade later costs more; a locked card retains its quoted price.
     */
    fun price(id: Int, level: Int, stage: Int) =
        (defs[id].basePrice * (if (id in RESERVE_POWER..RESERVE_DRIVE) B.Shop.reserveGrowth else LEVEL_GROWTH).pow(level) * inflation(stage)).roundToInt()

    fun inflation(stage: Int) = CampaignEconomy.priceScale(stage)

    private const val LEVEL_GROWTH = B.Shop.levelGrowth

    const val HEAL_AMOUNT = B.Shop.healAmount
    const val HEALS_PER_SHOP = B.Shop.healsPerShop

    /** Keeps pace with shop inflation, so a heal always costs about the same number of kills. */
    fun healPrice(stage: Int) = (B.Shop.healBase * inflation(stage)).roundToInt()

    fun rerollPrice(stage: Int, rerolls: Int) = ((REROLL_BASE + REROLL_STEP.toLong() * rerolls.coerceAtLeast(0)) * inflation(stage)).roundToInt()

    private const val REROLL_BASE = B.Shop.rerollBase
    private const val REROLL_STEP = B.Shop.rerollStep
}
