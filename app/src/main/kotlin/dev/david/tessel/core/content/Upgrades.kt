package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.balance.GameBalance.Arsenal.CombatTree.SoloRepeatableStrength

import kotlin.math.pow
import kotlin.math.roundToInt

enum class UpgradeStat { DAMAGE, DAMAGE_BONUS, FIRE_RATE, VOLLEY, VELOCITY, PIERCE, RANGE, SPEED, SPEED_BONUS, MAX_HP, WEALTH, MAGNET, CALIBER, RAM, HEAL, REGEN, SHIELD_RECHARGE, DRONE_POWER, CRIT_CHANCE, CRIT_POWER, DAMAGE_RESISTANCE, PICKUP_EFFICIENCY, DRONE_SPEED }

data class StatEffect(val stat: UpgradeStat, val amount: Float)

class UpgradeDef(
    val name: String,
    val blurb: String,
    tuning: B.UpgradeTuning,
    val family: CardFamily = CardFamily.GUN,
    val stat: UpgradeStat,
    val secondaryStat: UpgradeStat? = null,
) {
    val basePrice = tuning.basePrice
    val maxLevel = tuning.maxLevel
    val step = tuning.step
    val secondaryStep = tuning.secondaryStep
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
    // Expanded shop overlays use retired wire lanes. Historic reserve stats keep their old IDs and values.
    const val UPGRADE_LUCK = RESERVE_POWER
    const val FREE_REROLL = RESERVE_DRIVE
    const val SCAVENGER=23
    const val PHASE_CAPACITOR=24
    const val GUARDIAN_KIT=25
    const val DRONE_RELAY=26
    const val CRITICAL_CHANCE=27
    const val CRITICAL_DAMAGE=28
    const val CANNON_CYCLE=29
    const val CANNON_PAYLOAD=30
    // The original co-op packet has a fixed 31-lane payload.
    const val COOP_UPGRADE_COUNT=31
    const val DAMAGE_RESISTANCE=31
    const val PICKUP_EFFICIENCY=32
    const val DRONE_SPEED=33

    private val defs = arrayOf(
        UpgradeDef("Damage", "+15% base weapon damage: bullets, drones or ram impact", B.Shop.Upgrades.DAMAGE, stat = UpgradeStat.DAMAGE),
        UpgradeDef("Fire Rate", "+10% shot or drone replacement rate", B.Shop.Upgrades.FIRE_RATE, stat = UpgradeStat.FIRE_RATE),
        UpgradeDef("Multishot", "One more bullet per shot", B.Shop.Upgrades.MULTISHOT, stat = UpgradeStat.VOLLEY),
        UpgradeDef("Projectile Speed", "+10% bullet speed", B.Shop.Upgrades.VELOCITY, stat = UpgradeStat.VELOCITY),
        UpgradeDef("Pierce", "Bullets go through one more enemy", B.Shop.Upgrades.PIERCE, stat = UpgradeStat.PIERCE),
        UpgradeDef("Range", "+12% bullet range; drones gain half as much command range", B.Shop.Upgrades.RANGE, stat = UpgradeStat.RANGE),
        UpgradeDef("Speed", "+6% move speed", B.Shop.Upgrades.SPEED, family = CardFamily.MOBILITY, stat = UpgradeStat.SPEED),
        UpgradeDef("Max Health", "One more health pip, filled", B.Shop.Upgrades.MAX_HEALTH, family = CardFamily.HEALTH, stat = UpgradeStat.MAX_HP),
        UpgradeDef("Wealth", "+15% coin value", B.Shop.Upgrades.WEALTH, family = CardFamily.ECONOMY, stat = UpgradeStat.WEALTH),
        UpgradeDef("Magnet", "+25% coin pickup reach", B.Shop.Upgrades.MAGNET, family = CardFamily.ECONOMY, stat = UpgradeStat.MAGNET),
        UpgradeDef("Caliber", "+15% bullet size", B.Shop.Upgrades.CALIBER, stat = UpgradeStat.CALIBER),
        UpgradeDef("Ram Damage", "+1 retaliation damage; melee also gains 7.5% base impact per level", B.Shop.Upgrades.RAM_DAMAGE, family = CardFamily.RAM, stat = UpgradeStat.RAM),
        UpgradeDef("Heal Power", "Shop healing restores one more pip", B.Shop.Upgrades.HEAL_POWER, family = CardFamily.HEALTH, stat = UpgradeStat.HEAL),
        UpgradeDef("Field Medic", "Shop healing restores two extra pips", B.Shop.Upgrades.FIELD_MEDIC, family = CardFamily.HEALTH, stat = UpgradeStat.HEAL),
        UpgradeDef("Afterburner", "+18% movement speed", B.Shop.Upgrades.AFTERBURNER, family = CardFamily.MOBILITY, stat = UpgradeStat.SPEED_BONUS),
        UpgradeDef("Titan Plating", "+4 max HP, filled; +3 retaliation damage", B.Shop.Upgrades.TITAN_PLATING, family = CardFamily.RAM, stat = UpgradeStat.MAX_HP, secondaryStat = UpgradeStat.RAM),
        UpgradeDef("Core Breaker", "+80% bullet or drone impact damage", B.Shop.Upgrades.CORE_BREAKER, family = CardFamily.GUN, stat = UpgradeStat.DAMAGE_BONUS),
        UpgradeDef("Regeneration", "Recover health during combat; each level shortens the interval", B.Shop.Upgrades.REGEN, family=CardFamily.HEALTH, stat=UpgradeStat.REGEN),
        UpgradeDef("Shield Recharge", "12% faster impact shield recovery", B.Shop.Upgrades.SHIELD_RECHARGE, family=CardFamily.RAM, stat=UpgradeStat.SHIELD_RECHARGE),
        UpgradeDef("Drone Power", "+10% drone impact damage", B.Shop.Upgrades.DRONE_POWER, stat=UpgradeStat.DRONE_POWER),
        UpgradeDef("Reserve Power", "+3% base damage / Rammer impact", B.Shop.Upgrades.RESERVE_POWER, stat=UpgradeStat.DAMAGE),
        UpgradeDef("Reserve Hull", "+1 filled health pip", B.Shop.Upgrades.RESERVE_HULL, family=CardFamily.HEALTH, stat=UpgradeStat.MAX_HP),
        UpgradeDef("Reserve Drive", "+1.5% movement speed", B.Shop.Upgrades.RESERVE_DRIVE, family=CardFamily.MOBILITY, stat=UpgradeStat.SPEED),
        UpgradeDef("Scavenger", "+30% pickup radius; +10% coin value", B.Shop.Upgrades.SCAVENGER, family=CardFamily.ECONOMY, stat=UpgradeStat.MAGNET,secondaryStat=UpgradeStat.WEALTH),
        UpgradeDef("Phase Capacitor", "+12% firing / drone refill rate; +10% projectile range (half for drones)", B.Shop.Upgrades.PHASE_CAPACITOR,stat=UpgradeStat.FIRE_RATE,secondaryStat=UpgradeStat.RANGE),
        UpgradeDef("Guardian Kit", "+2 filled HP; +1 HP per shop heal", B.Shop.Upgrades.GUARDIAN_KIT,family=CardFamily.HEALTH,stat=UpgradeStat.MAX_HP,secondaryStat=UpgradeStat.HEAL),
        UpgradeDef("Drone Relay", "+25% drone impact damage", B.Shop.Upgrades.DRONE_RELAY,stat=UpgradeStat.DRONE_POWER),
        UpgradeDef("Critical Chance","+3 percentage points critical hit chance", B.Shop.Upgrades.CRITICAL_CHANCE,stat=UpgradeStat.CRIT_CHANCE),
        UpgradeDef("Critical Damage","+0.15x critical hit multiplier", B.Shop.Upgrades.CRITICAL_DAMAGE,stat=UpgradeStat.CRIT_POWER),
        UpgradeDef("Cannon Cycle","+8% cannon firing rate", B.Shop.Upgrades.CANNON_CYCLE,stat=UpgradeStat.FIRE_RATE),
        UpgradeDef("Heavy Payload","+8% base cannon damage; +10% projectile size", B.Shop.Upgrades.CANNON_PAYLOAD,stat=UpgradeStat.DAMAGE,secondaryStat=UpgradeStat.CALIBER),
        UpgradeDef("Damage Resistance", "Reduces incoming campaign damage", B.Shop.Upgrades.DAMAGE_RESISTANCE,
            family=CardFamily.HEALTH,stat=UpgradeStat.DAMAGE_RESISTANCE),
        UpgradeDef("Pickup Efficiency", "Recovers additional coins from collected pickups", B.Shop.Upgrades.PICKUP_EFFICIENCY,
            family=CardFamily.ECONOMY,stat=UpgradeStat.PICKUP_EFFICIENCY),
        UpgradeDef("Drone Speed", "Increases drone movement speed", B.Shop.Upgrades.DRONE_SPEED,stat=UpgradeStat.DRONE_SPEED),
    )

    val count get() = defs.size
    private val retiredXpSkills = setOf(FIELD_MEDIC, AFTERBURNER, TITAN_PLATING, CORE_BREAKER,
        UPGRADE_LUCK, FREE_REROLL, SCAVENGER, PHASE_CAPACITOR, GUARDIAN_KIT, DAMAGE_RESISTANCE, PICKUP_EFFICIENCY)
    internal fun offeredForXp(id: Int) = id in 0 until count && !isReserve(id) && id !in retiredXpSkills
    internal fun xpName(id: Int, frame: TankEvolution): String = when {
        id == WEALTH -> "Growth"
        id == PIERCE && !frame.drones -> "Penetration"
        else -> cardName(id, frame, false)
    }
    fun firstStage(id:Int)=if (id in 0 until count) B.Shop.Upgrades[id].firstStage else 1
    fun availableAt(id: Int, stage: Int) = id in 0 until count && stage>=firstStage(id)
    private enum class Availability { ALL, NON_MELEE, MELEE, HEAVY, DRONE, RETIRED }
    private val availability = Array(count) { Availability.valueOf(B.Shop.Upgrades[it].availability) }
    fun isReserve(id: Int): Boolean = id in RESERVE_POWER..RESERVE_DRIVE
    fun offered(id: Int, frame: TankEvolution, expandedSolo: Boolean = false): Boolean {
        if (expandedSolo && isReserve(id)) return false
        if (!expandedSolo && id >= COOP_UPGRADE_COUNT) return false
        if (expandedSolo && id == VELOCITY) return !frame.melee && !frame.drones
        return when (availability.getOrNull(id)) {
            Availability.ALL -> true
            Availability.NON_MELEE -> !frame.melee
            Availability.MELEE -> frame.melee
            Availability.HEAVY -> frame.heavyCannon
            Availability.DRONE -> frame.drones
            Availability.RETIRED, null -> false
        }
    }

    fun retainsPurchased(id: Int, frame: TankEvolution, expandedSolo: Boolean): Boolean =
        isReserve(id) || offered(id, frame, expandedSolo) || frame == TankEvolution.BASIC && (id == MULTISHOT || id == VELOCITY)
    /** Mixed hull upgrades stay useful to all frames, but retaliation is melee-only. */
    fun isUtility(id: Int) = id == UPGRADE_LUCK || id == FREE_REROLL
    fun utilityCapacity(id: Int) = if (isUtility(id)) B.Arsenal.CombatTree.Economy.utilityNodes else 0
    fun utilityStage(rank: Int): Int = with(B.Arsenal.CombatTree.Economy) {
        utilityFirstStage + (rank.coerceAtLeast(1) - 1) * utilityRankInterval
    }
    fun utilityBlurb(id: Int): String = when (id) {
        UPGRADE_LUCK -> "+${B.Arsenal.CombatTree.Economy.luckPerNode} percentage points each to Epic and Legendary roll odds."
        FREE_REROLL -> "One more free offer refresh per stage, within the shared allowance cap."
        else -> ""
    }

    fun family(id:Int,frame:TankEvolution,utility:Boolean=false)=when {
        utility && isUtility(id) -> CardFamily.ECONOMY
        id==TITAN_PLATING&&!frame.melee -> CardFamily.HEALTH
        id==CALIBER&&frame.melee -> CardFamily.RAM
        else -> of(id).family
    }
    // The rank ID, price and ownership stay the same when the weapon changes.
    fun cardName(id:Int,frame:TankEvolution,utility:Boolean=false):String=when{
        utility && id == UPGRADE_LUCK -> "Upgrade Luck"
        utility && id == FREE_REROLL -> "Free Reroll"
        frame.drones->when(id){
            DAMAGE->"Damage"; FIRE_RATE->"Reload"; RANGE->"Range"
            PIERCE->"Penetration";CALIBER->"Caliber"
            CORE_BREAKER->"Core Breaker"; RESERVE_POWER->"Reserve Power"
            else->defs[id].name
        }
        frame.melee->when(id){DAMAGE->"Ram Impact";RESERVE_POWER->"Reserve Impact";RAM_DAMAGE->"Impact Force";CALIBER->"Ram Size";else->defs[id].name}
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
            DAMAGE->"+${15*n}% base ram impact"
            RESERVE_POWER->"+${3*n}% base ram impact"
            RAM_DAMAGE->"Improves ram damage and knockback"
            CALIBER->"Widens the striking face and extends its reach"
            TITAN_PLATING->"+4 max HP, filled; +3 impact damage and +22.5% base ram impact"
            else->blurb(id,levels)
        }
        return when(id){DAMAGE->"+${15*n}% damage per bullet";CORE_BREAKER->"+80% bullet damage";else->blurb(id,levels)}
    }
    private val expandedDirect = setOf(DAMAGE,FIRE_RATE,PIERCE,RANGE,SPEED,MAX_HEALTH,WEALTH,MAGNET,CALIBER,RAM_DAMAGE,
        HEAL_POWER,REGEN,SHIELD_RECHARGE,DRONE_POWER,CRITICAL_CHANCE,CRITICAL_DAMAGE,CANNON_CYCLE,CANNON_PAYLOAD)

    fun runCap(id: Int, expandedSolo: Boolean = false): Int {
        val tuning = B.Shop.Upgrades[id]
        val extra = if (expandedSolo && id in expandedDirect) B.Arsenal.CombatTree.soloRankBonus else 0
        return (tuning.runCap + extra).coerceAtMost(tuning.maxLevel)
    }


    private fun soloOpeningRanks(capacity: Int) =
        (capacity * B.Arsenal.CombatTree.soloOpeningRanksPercent / 100).coerceAtLeast(1)

    fun soloRankLimit(capacity: Int, stage: Int): Int {
        val opening = soloOpeningRanks(capacity)
        val span = B.Arsenal.CombatTree.soloFinalRankStage - 1
        return opening + (capacity - opening) * (stage - 1).coerceIn(0, span) / span
    }

    fun soloRankStage(rank: Int, capacity: Int): Int {
        val opening = soloOpeningRanks(capacity)
        if (rank <= opening || rank > capacity) return 1
        val later = capacity - opening
        val span = B.Arsenal.CombatTree.soloFinalRankStage - 1
        return 1 + ((rank - opening) * span + later - 1) / later
    }

    // Compiled once. The hot simulation traverses only the relevant effect(s), without filtering or allocation.
    private class Contribution(val id: Int, val amount: Float)
    private val byStat = Array(UpgradeStat.entries.size) { i ->
        defs.flatMapIndexed { id, def -> def.effects.filter { it.stat.ordinal == i }.map { Contribution(id, it.amount) } }.toTypedArray()
    }

    fun delta(levels:IntArray,stat:UpgradeStat,quality:Int=0,finish:IntArray?=null):Float {
        var result=0f
        for(c in byStat[stat.ordinal]){
            val ranks=levels[c.id]
            if(ranks==0)continue
            val tier=if(quality==0)null else UpgradeOffers.quality(quality,c.id)
            result+=ranks*(if(tier==null)c.amount else scaledAmount(c.id,stat,c.amount,tier))
            val finalCode=finish?.get(c.id)?.toInt() ?: 0
            if(finalCode>0)result+=qualityBonus(c.amount,stat,finalCode)
        }
        return result
    }

    private fun scaledAmount(id:Int,stat:UpgradeStat,base:Float,tier:CardRarity):Float {
        val amount=base*UpgradeOffers.powerScale(id,tier)
        return if(stat==UpgradeStat.MAX_HP || stat==UpgradeStat.HEAL)amount.roundToInt().toFloat() else amount
    }
    private fun qualityBonus(base:Float,stat:UpgradeStat,percent:Int):Float {
        val extra = base * percent / 100f
        return if(stat==UpgradeStat.MAX_HP || stat==UpgradeStat.HEAL)extra.roundToInt().toFloat() else extra
    }
    /** New solo repeatable ranks store their resolved bonus. Older ranks and quality cards keep theirs. */
    fun offerStrengthPercent(id: Int, tier: CardRarity, expandedSolo: Boolean = false): Int {
        if (!expandedSolo || UpgradeOffers.hasQuality(id)) return tier.strengthPercent
        return when (tier) {
            CardRarity.COMMON -> SoloRepeatableStrength.common
            CardRarity.UNCOMMON -> SoloRepeatableStrength.uncommon
            CardRarity.RARE -> SoloRepeatableStrength.rare
            CardRarity.EPIC -> SoloRepeatableStrength.epic
            CardRarity.LEGENDARY -> SoloRepeatableStrength.legendary
            CardRarity.MYTHIC -> SoloRepeatableStrength.mythic
        }
    }

    fun rankPower(id:Int, ranks:Int, tier:CardRarity, expandedSolo:Boolean=false):Int =
        if (UpgradeOffers.hasQuality(id)) 0 else ranks * (offerStrengthPercent(id,tier,expandedSolo) - 100)
    fun bonusHp(id:Int,percent:Int)=qualityBonus(amount(id,UpgradeStat.MAX_HP),UpgradeStat.MAX_HP,percent).toInt()
    fun purchaseHp(id:Int,ranks:Int,tier:CardRarity)=(ranks*scaledAmount(id,UpgradeStat.MAX_HP,amount(id,UpgradeStat.MAX_HP),tier)).toInt()

    fun offerBlurb(id:Int,ranks:Int,frame:TankEvolution,tier:CardRarity,expandedSolo:Boolean=false):String {
        if(!UpgradeOffers.hasQuality(id)){
            val strength = offerStrengthPercent(id,tier,expandedSolo)
            return if (strength == 100) cardBlurb(id,ranks,frame)
                else if (ranks == 1) "One slot at $strength% of standard rank strength"
                else "$ranks × $strength% rank strength"
        }
        fun amountFor(stat:UpgradeStat)=scaledAmount(id,stat,amount(id,stat),tier)
        fun pct(stat:UpgradeStat,factor:Float=1f):String {
            val tenths=(amountFor(stat)*factor*1000f).roundToInt()
            return if(tenths%10==0)"${tenths/10}%" else "${tenths/10}.${tenths%10}%"
        }
        return when(id){
            FIELD_MEDIC -> "+${amountFor(UpgradeStat.HEAL).toInt()} HP per shop heal"
            AFTERBURNER -> "+${pct(UpgradeStat.SPEED_BONUS)} movement speed"
            TITAN_PLATING -> "+${amountFor(UpgradeStat.MAX_HP).toInt()} filled HP"+if(frame.melee)" · +${"%.1f".format(java.util.Locale.US,amountFor(UpgradeStat.RAM))} ram damage" else ""
            CORE_BREAKER -> "+${pct(UpgradeStat.DAMAGE_BONUS)} "+if(frame.drones)"drone impact damage" else "bullet damage"
            SCAVENGER -> "+${pct(UpgradeStat.MAGNET)} pickup radius · +${pct(UpgradeStat.WEALTH)} coin value"
            PHASE_CAPACITOR -> if(frame.drones)"+${pct(UpgradeStat.FIRE_RATE)} replacement rate · +${pct(UpgradeStat.RANGE,.5f)} command range"
                else "+${pct(UpgradeStat.FIRE_RATE)} firing rate · +${pct(UpgradeStat.RANGE)} range"
            GUARDIAN_KIT -> "+${amountFor(UpgradeStat.MAX_HP).toInt()} filled HP · +${amountFor(UpgradeStat.HEAL).toInt()} HP per heal"
            else -> "+${pct(UpgradeStat.DRONE_POWER)} drone impact damage"
        }
    }

    /** Used when buying a card with an immediate effect, or setting up a developer run. */
    fun amount(id: Int, stat: UpgradeStat): Float {
        val d = defs[id]
        return (if (d.stat == stat) d.step else 0f) + (if (d.secondaryStat == stat) d.secondaryStep else 0f)
    }

    /** What [levels] levels bought together add, for a rare upgrade's card. */
    fun blurb(id: Int, levels: Int): String {
        if(id in DAMAGE_RESISTANCE..DRONE_SPEED) {
            val tenths = (defs[id].step * levels * 1000f).roundToInt()
            val percent = if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
            return when(id) {
                DAMAGE_RESISTANCE -> "+$percent percentage points damage resistance"
                PICKUP_EFFICIENCY -> "+$percent percentage points pickup efficiency"
                else -> "+$percent% drone movement speed"
            }
        }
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
    fun price(id:Int,level:Int,stage:Int,difficulty:Difficulty=Difficulty.NORMAL):Int {
        val step=(if(id in RESERVE_POWER..RESERVE_DRIVE)B.Shop.reserveGrowth else LEVEL_GROWTH)-1.0
        val wave=CampaignEconomy.purchaseScale(stage)
        val mode=1.0+(difficulty.ordinal-Difficulty.NORMAL.ordinal)*B.Shop.difficultyPriceStep
        return (defs[id].basePrice*(1.0+step*level.coerceAtLeast(0))*wave*mode).roundToInt().coerceAtLeast(1)
    }

    fun inflation(stage: Int) = CampaignEconomy.priceScale(stage)

    private const val LEVEL_GROWTH = B.Shop.levelGrowth

    const val HEAL_AMOUNT = B.Shop.healAmount
    const val HEALS_PER_SHOP = B.Shop.healsPerShop

    /** Keeps pace with shop inflation, so a heal always costs about the same number of kills. */
    fun healPrice(stage: Int) = (B.Shop.healBase * inflation(stage)*CampaignEconomy.shopShare(stage)).roundToInt().coerceAtLeast(1)

    fun rerollPrice(stage: Int, rerolls: Int) = ((REROLL_BASE + REROLL_STEP.toLong() * rerolls.coerceAtLeast(0)) * inflation(stage)*CampaignEconomy.shopShare(stage)).roundToInt().coerceAtLeast(1)

    private const val REROLL_BASE = B.Shop.rerollBase
    private const val REROLL_STEP = B.Shop.rerollStep
}
