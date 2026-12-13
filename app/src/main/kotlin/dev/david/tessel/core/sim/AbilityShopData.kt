package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.ArsenalStat
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** The real simulation's values, with unsupported metrics hidden, never fake
 * generic percentages. Shared by both shop layouts and by multiplayer. */
enum class TankMetric(val label:String,val unit:String){
    HP("Health",""), MAX_HP("Max health",""), DAMAGE("Bullet damage",""),
    DPS("Damage per second",""), RELOAD("Reload","s"), RANGE("Weapon range","u"),
    SIZE("Projectile diameter","u"), PIERCE("Extra pierce",""), CRIT_CHANCE("Critical chance","%"),
    CRIT_POWER("Critical multiplier","x"), DRONE_REPLACE("Drone replacement","s"), DRONE_COUNT("Drone capacity",""),
    DRONE_HP("Drone durability","HP"), COMMAND_RANGE("Command range","u"), SHIELD("Shield recharge","s"),
    REGEN("Regeneration per HP","s"), SPEED("Movement","u/s"), WEALTH("Coin value bonus","%"),
    MAGNET("Pickup radius","u"), HEAL("Shop heal","HP"), RETALIATION("Retaliation",""), PROJECTILE_SPEED("Bullet speed","u/s"), DRONE_SIZE("Drone diameter","u"), DRONE_TARGETS("Targets / contact",""),
    DAMAGE_RESISTANCE("Damage resistance","%"), PICKUP_EFFICIENCY("Pickup efficiency bonus","%"), DRONE_SPEED("Drone speed","u/s"),
    RAM_REACH("Ram reach beyond hull","u"), RAM_SIZE("Ram head diameter","u"),
    RAM_KNOCKBACK("Ram knockback","u/s"), RAM_CONTACT("Ram contact interval","s")
}
/** Additional native workshop values alongside the shared metrics. */
data class TankLiveExtras(
    val projectilesPerVolley: Int,
    val resistancePercent: Float,
    val pickupEfficiencyPercent: Int,
    val experiencePercent: Int,
    val ability: String? = null,
    val recoverySeconds: Float? = null,
)

class AbilityShopData(
    val ranks:IntArray,val caps:IntArray,val metrics:FloatArray,val forecasts:Array<FloatArray>,
    val opportunityGrades: List<Int> = emptyList(),
    val liveExtras: TankLiveExtras? = null,
    val expandedSolo: Boolean = false,
    val contractsOffered: Boolean = false,
    val ownedRarities: List<List<CardRarity>> = emptyList(),
    val luckPoints: Int = 0,
    val rarityWeights: List<Int> = emptyList(),
    val eligibleOfferCount: Int = -1,
    val promotionPrices: List<List<Int?>> = emptyList(),
    val directPromotions: Boolean = false,
    val xpPreviews: List<XpRankPreview> = emptyList(),
){
    val utilityEnabled: Boolean get() = expandedSolo && opportunityGrades.getOrNull(Upgrades.RESERVE_HULL) == 6
    val revisedProgression: Boolean get() = expandedSolo && opportunityGrades.getOrNull(Upgrades.RESERVE_POWER) == 6
    val futureProgression: Boolean get() = revisedProgression && opportunityGrades.getOrNull(Upgrades.RESERVE_DRIVE) == 1

    companion object{
        private const val LEGACY_METRIC_COUNT = 24
        private const val EXPANDED_PACKET = 255
        internal fun values(p:PlayerState,seat:Int):FloatArray{
            val f=p.evolution[seat]
            val a=FloatArray(TankMetric.entries.size){Float.NaN}
            fun put(k:TankMetric,v:Float){a[k.ordinal]=v}
            put(TankMetric.HP,p.hp[seat].toFloat());put(TankMetric.MAX_HP,p.maxHp[seat].toFloat())
            put(TankMetric.DAMAGE,when{f.drones->p.droneImpact(seat);f.melee->p.ramStrikeDamage(seat);else->p.damage(seat)})
            // The wire and forecasts store seconds per HP. The adaptive Stats screen displays HP/s.
            put(TankMetric.REGEN,p.regenIntervalTicks(seat)/TICK_HZ.toFloat())
            put(TankMetric.SPEED,p.moveSpeed(seat));put(TankMetric.WEALTH,p.wealth(seat)*100f)
            put(TankMetric.MAGNET,p.magnet(seat))
            put(TankMetric.HEAL,p.shopHeal(seat).toFloat())
            put(TankMetric.DAMAGE_RESISTANCE,p.damageResistance(seat)*100f)
            put(TankMetric.PICKUP_EFFICIENCY,p.pickupEfficiency(seat).toFloat())
            if(f.melee){
                put(TankMetric.SHIELD,p.shieldTicks(seat)/TICK_HZ.toFloat())
                put(TankMetric.RAM_REACH,p.ramReach(seat))
                val shell = RamGeometry.weapon(f)?.centered == true
                put(TankMetric.RAM_SIZE,2f*(if (shell) RamGeometry.outer(f,p.ramRadius(seat)) else p.ramRadius(seat)))
                put(TankMetric.RAM_KNOCKBACK,p.ramKnockback(seat))
                put(TankMetric.RAM_CONTACT,p.ramContactTicks(seat)/TICK_HZ.toFloat())
            }
            else if(f.drones){
                val d=f.droneSpec!!
                put(TankMetric.DRONE_REPLACE,p.droneReplacementTicks(seat)/TICK_HZ.toFloat())
                put(TankMetric.DRONE_COUNT,d.cap.toFloat());put(TankMetric.DRONE_HP,p.droneHealth(seat).toFloat())
                put(TankMetric.COMMAND_RANGE,p.droneCommandRange(seat))
                put(TankMetric.DRONE_SIZE,p.droneRadius(seat)*2f);put(TankMetric.DRONE_TARGETS,p.droneTargets(seat).toFloat())
                put(TankMetric.DRONE_SPEED,p.droneSpeed(seat))
            }else{
                put(TankMetric.DPS,p.damagePerSecond(seat));put(TankMetric.RELOAD,1f/p.fireRate(seat))
                put(TankMetric.RANGE,p.range(seat));put(TankMetric.SIZE,p.bulletRadius(seat)*2f)
                put(TankMetric.PIERCE,p.pierce(seat).toFloat());put(TankMetric.PROJECTILE_SPEED,p.bulletSpeed(seat))
            }
            if(!f.melee){put(TankMetric.CRIT_CHANCE,p.criticalChance(seat)*100f);put(TankMetric.CRIT_POWER,p.criticalMultiplier(seat))}
            return a
        }
        fun capture(w:World,seat:Int,scratch:PlayerState):AbilityShopData{
            val pl=w.players;val f=pl.evolution[seat];val ranks=IntArray(Upgrades.count) { w.shop.ownedRanks(w, seat, it) }
            val caps=IntArray(Upgrades.count){id->
                if(!w.shop.offered(w,seat,id)||(!w.shop.available(w,seat,id)&&ranks[id]==0))-1
                else ranks[id]+w.shop.remainingLevels(w,seat,id)
            }

            scratch.runLayers[0]=pl.runLayers[seat]
            scratch.previewArsenal(pl,seat)
            scratch.evolution[0]=f;scratch.character[0]=pl.character[seat];scratch.perks[0]=pl.perks[seat]
            scratch.startingSkillNodes[0]=pl.startingSkillNodes[seat];scratch.setSkills(0,pl.skillMask(seat));scratch.expansionProfiles[0]=pl.expansionProfiles[seat];scratch.surge[0]=0;scratch.sinceHit[0]=0;scratch.techniqueActive[0]=0
            // Show permanent run upgrades. Low-health, no-hit and active ability bonuses expire during play.
            scratch.perks[0]=scratch.perks[0] and (1 shl Perks.LAST_STAND).inv()
            pl.rankPowerBonus[seat].copyInto(scratch.rankPowerBonus[0]);pl.levels[seat].copyInto(scratch.levels[0]);scratch.cardQuality[0]=pl.cardQuality[seat]
            scratch.hp[0]=pl.hp[seat];scratch.maxHp[0]=pl.maxHp[seat]
            val metrics=values(scratch,0)
            fun resetPreview() {
                pl.rankPowerBonus[seat].copyInto(scratch.rankPowerBonus[0]);scratch.cardQuality[0]=pl.cardQuality[seat]
                pl.levels[seat].copyInto(scratch.levels[0]);scratch.hp[0]=pl.hp[seat];scratch.maxHp[0]=pl.maxHp[seat]
            }
            val forecasts=Array(SHOP_SLOTS){slot->
                val id=w.shop.item(seat,slot);val levels=w.shop.levelsBought(w,seat,slot)
                resetPreview()
                if (id >= 0 && !w.shop.maxed(w, seat, slot) && w.shop.offered(w, seat, id)) {
                    if (!(w.shop.utilityEnabled(w) && Upgrades.isUtility(id))) w.shop.applyUpgrade(scratch, 0, id, levels, w.shop.rarity(seat, slot),
                        w.shop.promotionFrom(w, seat, slot), w.expandedSoloSkills)
                }
                values(scratch,0)
            }
            resetPreview()
            val teammateGrowth = (0 until w.playerCount).maxOf { other ->
                if (other != seat && pl.present[other]) growth(pl, other) else 0f
            }
            val xpPreviews = if (w.xpFor(seat) == null) emptyList() else List(Upgrades.count) { id ->
                val current = xpStatValue(scratch, id, metrics, teammateGrowth)
                fun projected(levels: Int, tier: CardRarity, from: CardRarity? = null): Float {
                    w.shop.applyUpgrade(scratch, 0, id, levels, tier, from, expanded = true)
                    val value = xpStatValue(scratch, id, values(scratch, 0), teammateGrowth)
                    resetPreview()
                    return value
                }
                val next = if (current.isFinite() && w.shop.xpRankAvailable(w, seat, id)) projected(1, w.shop.xpRankGrade(w)) else Float.NaN
                val from = w.shop.xpPromotion(w, id, seat)?.let { w.shop.ownedRarities(w, seat, id)[it] }
                val promotion = if (from != null && current.isFinite()) {
                    projected(0, CardRarity.entries[from.ordinal + 1], from)
                } else Float.NaN
                XpRankPreview(current, next, promotion)
            }
            // The retired reserve lanes are absent in expanded campaigns. Their existing grade bytes
            // carry feature detection without changing snapshot length or the older decoder.
            val grades = if (w.expandedSoloSkills) List(Upgrades.count) { id ->
                when (id) {
                    Upgrades.RESERVE_POWER -> if (w.progressionAffinities) 6 else 0
                    Upgrades.RESERVE_DRIVE -> if (w.shop.futureProgression(w, seat)) 1 else 0
                    Upgrades.RESERVE_HULL -> if (w.shop.utilityEnabled(w)) 6 else 0
                    else -> w.shop.opportunityGrade(w, seat, id)
                }
            } else if (pl.arsenalLoadouts[seat].items.isNotEmpty())
                List(Upgrades.count) { w.shop.opportunityGrade(w, seat, it) } else emptyList()
            val rank = pl.techniqueRank(seat)
            val ability = pl.technique(seat).takeIf { rank > 0 }
            val recovery = ability?.let {
                val reduction = pl.arsenalBonus(seat, ArsenalStat.ABILITY_COOLDOWN) * .01f
                val ticks = (it.recovery(rank) * TICK_HZ * (1f - reduction)).roundToInt()
                ticks.coerceAtLeast(dev.david.tessel.core.balance.GameBalance.Arsenal.ModifierLimits.minimumCooldownTicks) /
                    TICK_HZ.toFloat()
            }
            val extras = TankLiveExtras(
                projectilesPerVolley = if (f.drones || f.melee) 0 else pl.volley(seat),
                resistancePercent = pl.damageResistance(seat) * 100f,
                pickupEfficiencyPercent = pl.pickupEfficiency(seat),
                experiencePercent = pl.equipmentExperience(seat),
                ability = ability?.name,
                recoverySeconds = recovery,
            )
            val luck = w.shop.luckPoints(w, seat)
            val ownedRarities = List(Upgrades.count) { w.shop.ownedRarities(w, seat, it) }
            return AbilityShopData(ranks,caps,metrics,forecasts,grades,extras,w.expandedSoloSkills,
                w.coopContractsAllowed && StageContract.offered(w.stage + 1),
                ownedRarities = ownedRarities, luckPoints = luck,
                rarityWeights = CardRarity.weights(luck, mythic = w.shop.directPromotions(w)),
                eligibleOfferCount = w.shop.eligibleOfferCount(w, seat),
                promotionPrices = if (w.shop.directPromotions(w)) ownedRarities.mapIndexed { id, owned ->
                    owned.mapIndexed { i, tier -> w.shop.promotionPrice(w, seat, id, i + 1, tier) }
                } else emptyList(),
                directPromotions = w.shop.directPromotions(w), xpPreviews = xpPreviews)
        }
        fun read(buf:ByteBuffer):AbilityShopData{
            val expanded = buf.get(buf.position()).toInt() and 255 == EXPANDED_PACKET
            val flags = if (expanded) { buf.get(); buf.get().toInt() } else 0
            require(flags in 0..1)
            val upgrades = if (expanded) Upgrades.count else Upgrades.COOP_UPGRADE_COUNT
            val metricCount = if (expanded) TankMetric.entries.size else LEGACY_METRIC_COUNT
            val ranks=IntArray(Upgrades.count){if(it<upgrades)buf.get().toInt() and 255 else 0}
            val caps=IntArray(Upgrades.count){if(it<upgrades)buf.get().toInt() else -1}
            fun readMetrics()=FloatArray(TankMetric.entries.size){if(it<metricCount)buf.float else Float.NaN}
            val metrics=readMetrics()
            val forecasts=Array(SHOP_SLOTS){readMetrics()}
            val count = if (expanded) buf.get().toInt() else 0
            require(count == 0 || count == Upgrades.count)
            val grades = List(count) { buf.get().toInt().also { require(it in 0..6) } }
            return AbilityShopData(ranks,caps,metrics,forecasts,grades,expandedSolo=expanded,contractsOffered=flags==1)
        }
    }
    fun write(buf:ByteBuffer){
        val upgrades = if (expandedSolo) Upgrades.count else Upgrades.COOP_UPGRADE_COUNT
        val metricCount = if (expandedSolo) TankMetric.entries.size else LEGACY_METRIC_COUNT
        if (expandedSolo) buf.put(EXPANDED_PACKET.toByte()).put(if (contractsOffered) 1 else 0)
        for(i in 0 until upgrades)buf.put(ranks[i].coerceIn(0,127).toByte())
        for(i in 0 until upgrades)buf.put(caps[i].coerceIn(-1,127).toByte())
        for(i in 0 until metricCount)buf.putFloat(metrics[i])
        for(row in forecasts)for(i in 0 until metricCount)buf.putFloat(row[i])
        if (expandedSolo) {
            buf.put(opportunityGrades.size.toByte())
            for(grade in opportunityGrades)buf.put(grade.toByte())
        }
    }
}
