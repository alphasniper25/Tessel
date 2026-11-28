package dev.david.tessel.core.content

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
        UpgradeDef("Damage", "+15% base weapon damage: bullets, drones or ram impact", basePrice = 10, maxLevel = 25, step = 0.15f, stat = UpgradeStat.DAMAGE),
        UpgradeDef("Fire Rate", "+10% shot or drone replacement rate", basePrice = 13, maxLevel = 20, step = 0.10f, stat = UpgradeStat.FIRE_RATE),
        UpgradeDef("Multishot", "One more bullet per shot", basePrice = 31, maxLevel = 8, step = 1f, stat = UpgradeStat.VOLLEY),
        UpgradeDef("Velocity", "+10% bullet speed", basePrice = 7, maxLevel = 10, step = 0.10f, stat = UpgradeStat.VELOCITY),
        UpgradeDef("Pierce", "Bullets go through one more enemy", basePrice = 28, maxLevel = 5, step = 1f, stat = UpgradeStat.PIERCE),
        UpgradeDef("Range", "+12% bullet range; drones gain half as much command range", basePrice = 7, maxLevel = 10, step = 0.12f, stat = UpgradeStat.RANGE),
        UpgradeDef("Speed", "+6% move speed", basePrice = 10, maxLevel = 10, step = 0.06f, family = CardFamily.MOBILITY, stat = UpgradeStat.SPEED),
        UpgradeDef("Max Health", "One more health pip, filled", basePrice = 21, maxLevel = 10, step = 1f, family = CardFamily.HEALTH, stat = UpgradeStat.MAX_HP),
        UpgradeDef("Wealth", "+15% coin value", basePrice = 18, maxLevel = 10, step = 0.15f, family = CardFamily.ECONOMY, stat = UpgradeStat.WEALTH),
        UpgradeDef("Magnet", "+25% coin pickup reach", basePrice = 6, maxLevel = 8, step = 0.25f, family = CardFamily.ECONOMY, stat = UpgradeStat.MAGNET),
        UpgradeDef("Caliber", "+15% bullet size", basePrice = 8, maxLevel = 8, step = 0.15f, stat = UpgradeStat.CALIBER),
        UpgradeDef("Ram Damage", "+1 retaliation damage; melee also gains 7.5% base impact per level", basePrice = 15, maxLevel = 15, step = 1f, family = CardFamily.RAM, stat = UpgradeStat.RAM),
        UpgradeDef("Heal Power", "Shop healing restores one more pip", basePrice = 17, maxLevel = 5, step = 1f, family = CardFamily.HEALTH, stat = UpgradeStat.HEAL),
        UpgradeDef("Field Medic", "Shop healing restores two extra pips", basePrice = 22, maxLevel = 1, step = 2f, family = CardFamily.HEALTH, stat = UpgradeStat.HEAL),
        UpgradeDef("Afterburner", "+18% movement speed", basePrice = 46, maxLevel = 1, step = 0.18f, family = CardFamily.MOBILITY, stat = UpgradeStat.SPEED_BONUS),
        UpgradeDef("Titan Plating", "+4 max HP, filled; +3 retaliation damage", basePrice = 112, maxLevel = 1, step = 4f, family = CardFamily.RAM, secondaryStep = 3f, stat = UpgradeStat.MAX_HP, secondaryStat = UpgradeStat.RAM),
        UpgradeDef("Core Breaker", "+80% bullet or drone impact damage", basePrice = 168, maxLevel = 1, step = 0.8f, family = CardFamily.GUN, stat = UpgradeStat.DAMAGE_BONUS),
        UpgradeDef("Regeneration", "Recover health during combat; each level shortens the interval", basePrice=20, maxLevel=3, step=1f, family=CardFamily.HEALTH, stat=UpgradeStat.REGEN),
        UpgradeDef("Shield Recharge", "12% faster impact shield recovery", basePrice=23, maxLevel=4, step=.12f, family=CardFamily.RAM, stat=UpgradeStat.SHIELD_RECHARGE),
        UpgradeDef("Drone Power", "+10% drone impact damage", basePrice=18, maxLevel=5, step=.10f, stat=UpgradeStat.DRONE_POWER),
        UpgradeDef("Reserve Power", "+3% base damage / Rammer impact", basePrice=30, maxLevel=40, step=.03f, stat=UpgradeStat.DAMAGE),
        UpgradeDef("Reserve Hull", "+1 filled health pip", basePrice=52, maxLevel=12, step=1f, family=CardFamily.HEALTH, stat=UpgradeStat.MAX_HP),
        UpgradeDef("Reserve Drive", "+1.5% movement speed", basePrice=28, maxLevel=30, step=.015f, family=CardFamily.MOBILITY, stat=UpgradeStat.SPEED),
        UpgradeDef("Scavenger", "+30% pickup radius; +10% coin value", basePrice=30, maxLevel=1, step=.30f, family=CardFamily.ECONOMY, stat=UpgradeStat.MAGNET,secondaryStat=UpgradeStat.WEALTH,secondaryStep=.10f),
        UpgradeDef("Phase Capacitor", "+12% firing / drone refill rate; +10% projectile range (half for drones)", basePrice=43,maxLevel=1,step=.12f,stat=UpgradeStat.FIRE_RATE,secondaryStat=UpgradeStat.RANGE,secondaryStep=.10f),
        UpgradeDef("Guardian Kit", "+2 filled HP; +1 HP per shop heal",basePrice=54,maxLevel=1,step=2f,family=CardFamily.HEALTH,stat=UpgradeStat.MAX_HP,secondaryStat=UpgradeStat.HEAL,secondaryStep=1f),
        UpgradeDef("Drone Relay", "+25% drone impact damage",basePrice=72,maxLevel=1,step=.25f,stat=UpgradeStat.DRONE_POWER),
        UpgradeDef("Critical Chance","+3 percentage points critical hit chance",basePrice=17,maxLevel=5,step=.03f,stat=UpgradeStat.CRIT_CHANCE),
        UpgradeDef("Critical Damage","+0.15x critical hit multiplier",basePrice=18,maxLevel=5,step=.15f,stat=UpgradeStat.CRIT_POWER),
        UpgradeDef("Cannon Cycle","+8% cannon firing rate",basePrice=15,maxLevel=5,step=.08f,stat=UpgradeStat.FIRE_RATE),
        UpgradeDef("Heavy Payload","+8% base cannon damage; +10% projectile size",basePrice=22,maxLevel=5,step=.08f,stat=UpgradeStat.DAMAGE,secondaryStat=UpgradeStat.CALIBER,secondaryStep=.10f),
    )

    val count get() = defs.size
    fun firstStage(id:Int)=if(id in RESERVE_POWER..RESERVE_DRIVE)15 else 1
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
    fun runCap(id: Int) = when(id) { DAMAGE -> 12; FIRE_RATE -> 10; PIERCE -> 3; WEALTH -> 5; MAX_HEALTH -> 7; else -> defs[id].maxLevel }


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
        (defs[id].basePrice * (if (id in RESERVE_POWER..RESERVE_DRIVE) 1.16 else LEVEL_GROWTH).pow(level) * inflation(stage)).roundToInt()

    fun inflation(stage: Int) = CampaignEconomy.priceScale(stage)

    private const val LEVEL_GROWTH = 1.23

    const val HEAL_AMOUNT = 3
    const val HEALS_PER_SHOP = 2

    /** Keeps pace with shop inflation, so a heal always costs about the same number of kills. */
    fun healPrice(stage: Int) = (8 * inflation(stage)).roundToInt()

    fun rerollPrice(stage: Int, rerolls: Int) = ((REROLL_BASE + REROLL_STEP * rerolls) * inflation(stage)).roundToInt()

    private const val REROLL_BASE = 3
    private const val REROLL_STEP = 2
}
