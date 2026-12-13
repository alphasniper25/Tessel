package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance.Arsenal.CombatTree.Economy.OutwardPricing
import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.equipment.ArsenalStat

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.CardFamily
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.SkillTree
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.RunLayers
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.equipment.ArsenalRunSummary
import dev.david.tessel.core.content.GeneralTrack
import dev.david.tessel.core.content.SkillBonus
import dev.david.tessel.core.content.UpgradeOffers
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.UpgradeStat
import kotlin.math.min
import kotlin.math.roundToInt

const val SHOP_SLOTS = 3

/** Wire 42 still carries the original shop counter, even in an XP campaign. */
internal fun xpHealsLeft(originalHealsLeft: Int): Int =
    if (originalHealsLeft == Upgrades.HEALS_PER_SHOP) 1 else 0

/** Three single-use offers per player; locks carry across stages, including their price. */
data class CurrentOfferQuote internal constructor(
    val slot: Int,
    val upgrade: Int,
    val rarity: CardRarity,
    val rank: Int,
    val price: Int,
    val generation: Long,
)

class Shop {
    private val previewPlayer=PlayerState()
    private val offerGeneration = LongArray(MAX_PLAYERS)
    private val promotionPreview = PlayerState()
    private val tiers = CardRarity.entries
    private val soloRankOrder = arrayOfNulls<List<CardRarity>>(Upgrades.count)
    private val rankTiers = Array(MAX_PLAYERS) { ByteArray(Upgrades.count * tiers.size) }
    private fun tierIndex(id: Int, tier: CardRarity) = id * tiers.size + tier.ordinal
    fun abilityData(w:World,p:Int)=AbilityShopData.capture(w,p,previewPlayer)
    private val stock = Array(MAX_PLAYERS) { IntArray(SHOP_SLOTS) { -1 } }
    private val locks = Array(MAX_PLAYERS) { BooleanArray(SHOP_SLOTS) }
    private val quotes = Array(MAX_PLAYERS) { IntArray(SHOP_SLOTS) }
    private val rerolls = IntArray(MAX_PLAYERS) // paid refreshes only
    private val freeUsed = IntArray(MAX_PLAYERS)
    private val heals = IntArray(MAX_PLAYERS)
    private val evolutions = Array(MAX_PLAYERS) { IntArray(TankEvolution.REWARD_SLOTS) { -1 } }
    private val offers = Array(MAX_PLAYERS) { IntArray(Perks.OFFERED) { -1 } }

    fun reset() {
        for (p in 0 until MAX_PLAYERS) {
            offerGeneration[p]++
            stock[p].fill(-1); locks[p].fill(false); quotes[p].fill(0); rankTiers[p].fill(0)
            if (p == 0) soloRankOrder.fill(null)
            offers[p].fill(-1); evolutions[p].fill(-1); rerolls[p] = 0; freeUsed[p] = 0; heals[p] = 0
        }
    }

    fun open(w: World) {
        for (p in 0 until w.playerCount) {
            rerolls[p] = 0
            freeUsed[p] = 0
            heals[p] = 0
            restock(w, p)
            offerPerks(w, p)
        }
    }

    /** After a boss stage a player is offered a choice of perks to take. */
    private fun offerPerks(w: World, p: Int, force:Boolean=false) {
        offers[p].fill(-1)
        if (!force && offerEvolution(w,p)) return
        val frame=w.players.evolution[p]
        if(!force && w.devBoss<0 && w.stage>=B.Global.Evolution.finalFormStage && w.stage%Bestiary.BOSS_EVERY==0 &&
            TankEvolution.options(frame,w.stage).isEmpty() && !w.players.has(p,Perks.FINAL_FORM)){
            offers[p][0]=Perks.FINAL_FORM
            return
        }
        if (!force && w.stage % Bestiary.BOSS_EVERY != 0 && w.devBoss < 0) return
        var n = 0
        val free = IntArray(Perks.count)
        for (k in Perks.bossCards) if (!w.players.has(p, k)) free[n++] = k
        for (slot in 0 until minOf(Perks.OFFERED, n)) {
            val pick = w.rng.int(slot, n - 1)
            val held = free[slot]
            free[slot] = free[pick]
            free[pick] = held
            offers[p][slot] = free[slot]
        }
    }

    /** Perk id offered in [slot], or -1. */
    fun perkOffer(p: Int, slot: Int) = offers[p][slot]

    fun rewardOffer(p: Int, slot: Int) = if (evolutions[p][0]>=0) evolutions[p][slot] else offers[p].getOrElse(slot){-1}
    fun perkPending(p: Int) = evolutions[p][0]>=0 || offers[p].any { it >= 0 }
    private fun offerEvolution(w: World,p: Int): Boolean {
        val out=evolutions[p]; out.fill(-1)
        val frame=w.players.evolution[p]
        if(frame==TankEvolution.BASIC && w.stage!=B.Global.Evolution.tierOne && w.stage!=B.Global.Evolution.tierTwo && w.stage!=B.Global.Evolution.tierThree && w.stage<B.Global.Evolution.secretStage) return false
        if(w.devBoss>=0 || w.stage%Bestiary.BOSS_EVERY!=0 || frame.tier>=TankEvolution.targetTier(w.stage)) return false
        // Stay Basic defers this milestone. Evolved seats can still have an earned tier to choose.
        if(frame==TankEvolution.BASIC && w.players.lastEvolutionStage[p]==w.stage) return false
        val options=TankEvolution.options(frame,w.stage)
        for(i in options.indices) out[i]=TankEvolution.REWARD_BASE+options[i].ordinal
        if(frame==TankEvolution.BASIC && options.isNotEmpty() && w.stage<TankEvolution.SECRET_STAGE) out[options.size]=TankEvolution.STAY_BASIC
        return options.isNotEmpty()
    }

    /** Resolve the exact reward the player saw, including on duplicated or delayed co-op input. */
    fun pickReward(w:World,p:Int,reward:Int):Boolean {
        if(w.phase!=Phase.SHOP || p !in 0 until w.playerCount || reward<0) return false
        val slot=(0 until TankEvolution.REWARD_SLOTS).firstOrNull { rewardOffer(p,it)==reward } ?: return false
        return pickPerk(w,p,slot)
    }

    fun pickPerk(w: World, p: Int, slot: Int): Boolean {
        if (p !in 0 until w.playerCount) return false
        if(evolutions[p][0]>=0){
            val chosen=evolutions[p].getOrElse(slot){-1}
            val pl=w.players
            if(chosen==TankEvolution.STAY_BASIC && pl.evolution[p]==TankEvolution.BASIC){
                pl.lastEvolutionStage[p]=w.stage; evolutions[p].fill(-1); offers[p].fill(-1); return true
            }
            val next=TankEvolution.fromReward(chosen) ?: return false
            if(next !in TankEvolution.options(pl.evolution[p],w.stage)) return false
            // Refund legacy multishot; pre-evolution gun cards have a use in melee except these incompatible effects.
            for(u in 0 until Upgrades.count) if(!Upgrades.retainsPurchased(u,next,w.expandedSoloSkills) && pl.levels[p][u]>0){
                // Refund actual spend; legacy saves estimate from uninflated base prices.
                val xp = w.xpFor(p)
                val paid = pl.upgradeSpent[p][u]
                if (xp != null) {
                    if (paid > 0) xp.refund(paid)
                } else pl.coins[p] = dev.david.tessel.core.content.CampaignEconomy.addCoins(pl.coins[p],
                    (paid * (if (w.expandedSoloSkills) 1.0 else B.Shop.refundShare)).toInt())
                pl.upgradeSpent[p][u]=0
                pl.levels[p][u]=0;pl.rankPowerBonus[p][u]=0
                rankTiers[p].fill(0, tierIndex(u, CardRarity.COMMON), tierIndex(u, CardRarity.MYTHIC) + 1)
                if (p == 0) soloRankOrder[u] = null
                pl.cardQuality[p]=UpgradeOffers.withQuality(pl.cardQuality[p],u,null)
            }
            val hpGain=(next.hullBonus-pl.evolution[p].hullBonus).coerceAtLeast(0)
            pl.maxHp[p]+=hpGain; if(pl.hp[p]>0) pl.hp[p]=min(pl.maxHp[p],pl.hp[p]+hpGain)
            pl.evolution[p]=next; pl.techniqueActive[p]=0; pl.techniqueCooldown[p]=0; pl.shieldCooldown[p]=0; pl.lastEvolutionStage[p]=w.stage
            offers[p].fill(-1)
            if(!offerEvolution(w,p)){
                if(w.stage>=B.Global.Evolution.finalFormStage && TankEvolution.options(next,w.stage).isEmpty() && !pl.has(p,Perks.FINAL_FORM))offers[p][0]=Perks.FINAL_FORM
                restock(w,p)
            }
            return true
        }
        val k = offers.getOrNull(p)?.getOrNull(slot) ?: return false
        if (k < 0 || w.players.has(p,k)) return false
        val pl = w.players
        if (k !in Perks.bossCards && k!=Perks.FINAL_FORM) return false
        pl.perks[p] = pl.perks[p] or (1 shl k)
        if (k == Perks.THICK_SKIN) {
            pl.maxHp[p] += 2
            pl.hp[p] = min(pl.hp[p] + 2, pl.maxHp[p])
        }
        offers[p].fill(-1)
        for(slot in 0 until SHOP_SLOTS)fitSlot(w,p,slot)
        return true
    }

    /** Separate, optional coin purchase; never consumes an upgrade card or creates a forced reward. */
    private fun canSpendSkill(w:World,p:Int) =
        w.phase==Phase.SHOP && !w.duel.on && p in 0 until w.playerCount && w.players.present[p]
    internal fun arsenalRunSummary(w: World, p: Int): ArsenalRunSummary? {
        val pl = w.players
        if (p != 0 || w.playerCount != 1) return null
        if (pl.soloArsenalProgress == null && pl.soloArsenal.items.isEmpty()) return null
        return (pl.soloArsenalProgress ?: dev.david.tessel.core.equipment.ArsenalRunProgress.EMPTY)
            .summary(pl.soloArsenal, pl.evolution[p])
    }

    fun canBuySkill(w:World,p:Int,id:Int):Boolean {
        if (id < 0 || !canSpendSkill(w,p)) return false
        if (w.players.calibratedArsenal(p)) return false
        if (id < SkillGraph.COUNT) return SkillGraph.canBuy(w.players.skillMask(p),id,w.stage,w.players.coins[p])
        if (id >= RunLayers.SIDE_ACTION) {
            val encoded = id - RunLayers.SIDE_ACTION
            val branch = encoded % RunLayers.sideParents.size
            val state = w.players.runLayers[p]
            val rank = state.sideRank(branch)
            return w.stage >= SkillGraph.FIRST_STAGE && encoded / RunLayers.sideParents.size == rank &&
                rank < state.sideLimit(branch) && w.players.coins[p] >= RunLayers.rankPrice(rank,w.stage)
        }
        val track = RunLayers.track(id)
        val state = w.players.runLayers[p]
        return w.stage >= SkillGraph.FIRST_STAGE && state.rank(track) == RunLayers.expectedRank(id) &&
            state.rank(track) < state.limit(track) && w.players.coins[p] >= state.price(track,w.stage)
    }
    fun buySkill(w:World,p:Int,id:Int):Boolean {
        if(!canBuySkill(w,p,id))return false
        val pl=w.players
        if (id >= RunLayers.SIDE_ACTION) {
            val branch = (id - RunLayers.SIDE_ACTION) % RunLayers.sideParents.size
            val state = pl.runLayers[p]
            pl.coins[p] -= RunLayers.rankPrice(state.sideRank(branch),w.stage)
            pl.runLayers[p] = state.nextSide(branch)
            if (branch == 1) {
                pl.maxHp[p]++
                if (pl.hp[p] > 0) pl.hp[p]++
            }
            return true
        }
        if (id >= SkillGraph.COUNT) {
            val track = RunLayers.track(id)
            val state = pl.runLayers[p]
            pl.coins[p] -= state.price(track,w.stage)
            pl.runLayers[p] = state.next(track)
            if (directPromotions(w)) for (slot in 0 until SHOP_SLOTS) {
                if (!isPromotion(p, slot)) continue
                val candidates = (0 until Upgrades.count).filter { id -> available(w, p, id) &&
                    remainingLevels(w, p, id) > 0 && (0 until SHOP_SLOTS).none { it != slot && item(p, it) == id } }
                stock[p][slot] = if (candidates.isEmpty()) -1 else drawOffer(w, p, candidates, gearGrades(w, p))
                locks[p][slot] = false
                quotes[p][slot] = 0
            }
            for(slot in 0 until SHOP_SLOTS)fitSlot(w,p,slot)
            return true
        }
        val node=SkillGraph.nodes[id]
        pl.coins[p]-=SkillGraph.price(pl.skillMask(p),id)
        pl.setSkills(p,pl.skillMask(p) or SkillGraph.bit(id))
        if(node.bonus==SkillBonus.HEALTH){
            pl.maxHp[p]+=node.amount
            if(pl.hp[p]>0)pl.hp[p]=min(pl.maxHp[p],pl.hp[p]+node.amount)
        }
        for(slot in 0 until SHOP_SLOTS)fitSlot(w,p,slot)
        return true
    }

    /** Only called by the isolated developer scenario runner. Real purchases still use canBuy(). */
    fun devStock(w:World,requested:List<Int>){
        require(w.playerCount==1&&w.phase==Phase.SHOP)
        offerGeneration[0]++
        val original=stock[0].copyOf()
        stock[0].fill(-1);locks[0].fill(false);quotes[0].fill(0)
        val used=mutableSetOf<Int>()
        for(slot in 0 until SHOP_SLOTS){
            val raw=requested.getOrElse(slot){-1};val id=CardCode.item(raw)
            if(id>=0&&offered(w,0,id)&&remainingLevels(w,0,id)>0&&used.add(id))stock[0][slot]=CardCode.pack(id,offerTier(w,0,id,CardCode.tier(raw)))
        }
        // Preserve the original random choices where they do not conflict with a forced node.
        for(slot in 0 until SHOP_SLOTS){
            if(stock[0][slot]>=0)continue
            val id=CardCode.item(original[slot])
            if(id>=0&&offered(w,0,id)&&remainingLevels(w,0,id)>0&&used.add(id))stock[0][slot]=original[slot]
        }
        for(slot in 0 until SHOP_SLOTS){
            if(item(0,slot)>=0)continue
            val candidates=(0 until Upgrades.count).filter { id->
                id !in used&&available(w,0,id)&&
                    remainingLevels(w,0,id)>0
            }
            if(candidates.isNotEmpty()){
                val id=candidates[w.rng.int(0,candidates.lastIndex)]
                stock[0][slot]=CardCode.pack(id,CardRarity.COMMON);used.add(id)
            }
        }
    }

    fun devReward(w:World,mode:dev.david.tessel.core.dev.DevReward){
        require(w.playerCount==1&&w.phase==Phase.SHOP)
        if(mode==dev.david.tessel.core.dev.DevReward.AUTO)return
        offers[0].fill(-1);evolutions[0].fill(-1)
        when(mode){
            dev.david.tessel.core.dev.DevReward.PERKS->offerPerks(w,0,true)
            dev.david.tessel.core.dev.DevReward.EVOLUTION->{
                val frame=w.players.evolution[0]
                val choices=TankEvolution.options(frame,w.stage)
                for(i in choices.indices)evolutions[0][i]=TankEvolution.REWARD_BASE+choices[i].ordinal
                if(frame==TankEvolution.BASIC&&choices.isNotEmpty()&&w.stage<TankEvolution.SECRET_STAGE&&choices.size<TankEvolution.REWARD_SLOTS)
                    evolutions[0][choices.size]=TankEvolution.STAY_BASIC
            }
            else->Unit
        }
    }

    fun item(p: Int, slot: Int) = CardCode.item(stock.getOrNull(p)?.getOrNull(slot) ?: -1)
    fun raw(p: Int, slot: Int) = CardCode.ordinary(stock[p][slot])
    fun isPromotion(p: Int, slot: Int) = CardCode.isPromotion(stock[p][slot])

    fun promotionFrom(w: World, p: Int, slot: Int): CardRarity? =
        if (w.expandedSoloSkills && isPromotion(p, slot)) tiers.getOrNull(rarity(p, slot).ordinal - 1) else null

    private fun usedRanks(w: World, p: Int, id: Int): Int {
        val player = w.players
        val owned = player.levels[p][id]
        if (owned == 0) return 0
        val start = tierIndex(id, CardRarity.COMMON)
        val known = tiers.sumOf { rankTiers[p][tierIndex(id, it)].toInt() }
        if (known == owned) return owned
        // Old saves only recorded aggregate strength. Keep that total intact and infer
        // an adjacent-tier distribution for the untracked ranks, once per lane.
        rankTiers[p].fill(0, start, start + tiers.size)
        if (p == 0) soloRankOrder[id] = null
        if (UpgradeOffers.hasQuality(id)) {
            val quality = UpgradeOffers.quality(player.cardQuality[p], id) ?: UpgradeOffers.referenceRarity(id) ?: CardRarity.COMMON
            rankTiers[p][tierIndex(id, quality)] = owned.toByte()
        } else {
            val total = player.rankPowerBonus[p][id]
            val average = total.toFloat() / owned
            val left = tiers.lastOrNull { Upgrades.rankPower(id, 1, it, true) <= average } ?: CardRarity.COMMON
            val right = tiers.getOrNull(left.ordinal + 1)
            val lower = Upgrades.rankPower(id, 1, left, true)
            val upperCount = if (right == null) 0 else {
                val upper = Upgrades.rankPower(id, 1, right, true)
                ((total - lower * owned).toFloat() / (upper - lower).coerceAtLeast(1)).roundToInt().coerceIn(0, owned)
            }
            rankTiers[p][tierIndex(id, left)] = (owned - upperCount).toByte()
            if (right != null) rankTiers[p][tierIndex(id, right)] = upperCount.toByte()
        }
        return owned
    }

    fun directPromotions(w: World): Boolean = w.expandedSoloSkills && w.playerCount == 1

    private fun promotionTarget(w: World, p: Int, id: Int): CardRarity? {
        if (directPromotions(w) || !w.expandedSoloSkills || !w.progressionPromotions || utility(w, id) || !offered(w, p, id) || usedRanks(w, p, id) == 0) return null
        val old = tiers.take(CardRarity.LEGENDARY.ordinal).firstOrNull { rankTiers[p][tierIndex(id, it)] > 0 } ?: return null
        val target = tiers[old.ordinal + 1]
        val player = w.players
        val scratch = promotionPreview
        scratch.previewArsenal(player, p)
        scratch.evolution[0] = player.evolution[p]
        scratch.character[0] = player.character[p]
        scratch.perks[0] = player.perks[p] and (1 shl Perks.LAST_STAND).inv()
        scratch.runLayers[0] = player.runLayers[p]
        scratch.expansionProfiles[0] = player.expansionProfiles[p]
        scratch.startingSkillNodes[0] = player.startingSkillNodes[p]
        scratch.setSkills(0, player.skillMask(p))
        player.levels[p].copyInto(scratch.levels[0])
        player.rankPowerBonus[p].copyInto(scratch.rankPowerBonus[0])
        scratch.cardQuality[0] = player.cardQuality[p]
        scratch.hp[0] = player.hp[p]
        scratch.maxHp[0] = player.maxHp[p]
        val before = AbilityShopData.values(scratch, 0)
        applyUpgrade(scratch, 0, id, 0, target, old, true)
        val after = AbilityShopData.values(scratch, 0)
        // Statistics include the actual caps and integer rounding, so a paid promotion has an effect.
        return target.takeIf { before.indices.any { i ->
            before[i].isFinite() && after[i].isFinite() && kotlin.math.abs(after[i] - before[i]) > .0001f
        } }
    }

    private fun directPromotionLane(w: World, p: Int, id: Int): Boolean =
        directPromotions(w) && w.progressionPromotions && p == 0 &&
            id in 0 until Upgrades.count && !utility(w, id) && offered(w, p, id)

    fun promotionPrice(w: World, p: Int, id: Int, rank: Int, from: CardRarity): Int? {
        if (!directPromotionLane(w, p, id) || from >= CardRarity.LEGENDARY ||
            rank <= 0 || ownedRarities(w, p, id).getOrNull(rank - 1) != from) return null
        return outwardPrice(w, p, id, rank, tiers[from.ordinal + 1], promotion = true)
    }

    fun promote(w: World, p: Int, id: Int, rank: Int, from: CardRarity): Boolean {
        if (w.phase != Phase.SHOP || p != 0 || perkPending(p)) return false
        val paid = promotionPrice(w, p, id, rank, from) ?: return false
        if (w.players.coins[p] < paid) return false
        val ranks = ownedRarities(w, p, id)
        val target = tiers[from.ordinal + 1]
        spend(w.players, p, id, paid)
        rankTiers[p][tierIndex(id, from)]--
        rankTiers[p][tierIndex(id, target)]++
        soloRankOrder[id] = ranks.toMutableList().apply { set(rank - 1, target) }
        applyUpgrade(w.players, p, id, 0, target, from, expanded = true)
        return true
    }

    private fun spend(player: PlayerState, seat: Int, id: Int, coins: Int) {
        player.coins[seat] -= coins
        player.upgradeSpent[seat][id] = (player.upgradeSpent[seat][id].toLong() + coins)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    internal fun applyUpgrade(player: PlayerState, seat: Int, id: Int, levels: Int,
        tier: CardRarity, from: CardRarity?, expanded: Boolean,
    ) {
        val previous = player.rankPowerBonus[seat][id]
        val power = if (from == null) Upgrades.rankPower(id, levels, tier, expanded)
            else Upgrades.rankPower(id, 1, tier, expanded) - Upgrades.rankPower(id, 1, from, expanded)
        player.rankPowerBonus[seat][id] += power
        player.levels[seat][id] += levels
        val previousQuality = UpgradeOffers.quality(player.cardQuality[seat], id)
        player.cardQuality[seat] = UpgradeOffers.withQuality(player.cardQuality[seat], id, tier)
        val hp = if (from == null) Upgrades.purchaseHp(id, levels, tier)
            else if (UpgradeOffers.hasQuality(id)) Upgrades.purchaseHp(id, player.levels[seat][id], tier) -
                Upgrades.purchaseHp(id, player.levels[seat][id], previousQuality ?: from) else 0
        val added = hp + Upgrades.bonusHp(id, player.rankPowerBonus[seat][id]) - Upgrades.bonusHp(id, previous)
        if (added > 0) {
            player.maxHp[seat] += added
            player.hp[seat] = min(player.hp[seat] + added, player.maxHp[seat])
        }
    }
    fun rarity(p: Int, slot: Int) = CardCode.tier(raw(p, slot))
    fun isRare(p: Int, slot: Int) = rarity(p, slot) == CardRarity.RARE
    fun locked(p: Int, slot: Int) = locks[p][slot]

    internal fun opportunityGrade(w: World, p: Int, upgrade: Int): Int =
        ArsenalUpgradeOpportunities.grade(w.players.arsenalLoadouts[p], upgrade)

    fun utilityEnabled(w: World) = w.expandedSoloSkills && w.progressionUtilities

    private fun utility(w: World, id: Int) = utilityEnabled(w) && Upgrades.isUtility(id)

    fun ownedRanks(w: World, p: Int, id: Int): Int = if (utility(w, id))
        rankTiers[p][tierIndex(id, CardRarity.COMMON)].toInt() else w.players.levels[p][id]

    fun ownedRarities(w: World, p: Int, id: Int): List<CardRarity> {
        if (!w.expandedSoloSkills || !offered(w, p, id)) return emptyList()
        if (!utility(w, id)) usedRanks(w, p, id)
        if (directPromotions(w)) soloRankOrder[id]?.takeIf { it.size == ownedRanks(w, p, id) }?.let { return it }
        return tiers.flatMap { tier -> List(rankTiers[p][tierIndex(id, tier)].toInt()) { tier } }
    }

    fun targetRank(w: World, p: Int, slot: Int): Int {
        val id = item(p, slot)
        if (id < 0) return 0
        val source = promotionFrom(w, p, slot) ?: return ownedRanks(w, p, id) + 1
        return ownedRarities(w, p, id).count { it.ordinal <= source.ordinal }
    }

    fun luckPoints(w: World, p: Int): Int = (w.players.skill(p, SkillBonus.LUCK) +
        w.players.arsenalPoints(p, ArsenalStat.UPGRADE_LUCK) +
        if (utilityEnabled(w)) ownedRanks(w, p, Upgrades.UPGRADE_LUCK) * B.Arsenal.CombatTree.Economy.luckPerNode else 0)
        .coerceIn(0, B.Shop.maxLuckShift)

    fun eligibleOfferCount(w: World, p: Int): Int = (0 until Upgrades.count).count { id ->
        available(w, p, id) && (remainingLevels(w, p, id) > 0 || promotionTarget(w, p, id) != null)
    }

    internal fun rankCapacity(w: World, p: Int, upgrade: Int): Int = if (utility(w, upgrade)) {
        Upgrades.utilityCapacity(upgrade)
    } else if (w.expandedSoloSkills) {
        val extra = if (w.progressionAffinities) ArsenalUpgradeOpportunities.extraRanks(
            w.players.arsenalLoadouts[p], w.players.evolution[p], upgrade) else 0
        maxOf(w.players.levels[p][upgrade], Upgrades.runCap(upgrade, true) + extra).coerceAtMost(127)
    } else ArsenalUpgradeOpportunities.capacity(upgrade, opportunityGrade(w, p, upgrade))

    fun structuralCapacity(w: World, p: Int, upgrade: Int): Int = rankCapacity(w, p, upgrade)

    fun futureProgression(w: World, p: Int): Boolean = (0 until Upgrades.count).any { id ->
        offered(w, p, id) && (usefulLevels(w, p, id, legacyLock = true) > 0 || promotionTarget(w, p, id) != null ||
            directPromotionLane(w, p, id) && ownedRarities(w, p, id).any { it < CardRarity.LEGENDARY })
    }

    internal fun offered(w: World, p: Int, upgrade: Int): Boolean =
        utility(w, upgrade) || Upgrades.offered(upgrade, w.players.evolution[p], w.expandedSoloSkills)

    internal fun remainingLevels(w: World, p: Int, upgrade: Int): Int =
        usefulLevels(w, p, upgrade, legacyLock = false)

    private fun usefulLevels(w: World, p: Int, upgrade: Int, legacyLock: Boolean): Int {
        val capacity = rankCapacity(w, p, upgrade)
        if (utility(w, upgrade)) {
            val limit = if (legacyLock || directPromotions(w)) capacity else (1..capacity).count { Upgrades.utilityStage(it) <= w.stage }
            return (limit - ownedRanks(w, p, upgrade)).coerceAtLeast(0)
        }
        val limit = if (w.xpFor(p) == null && w.expandedSoloSkills && !legacyLock && !directPromotions(w)) {
            Upgrades.soloRankLimit(capacity, w.stage)
        } else capacity
        val strength = if (w.xpFor(p) == null) 1f
            else 1f + Upgrades.rankPower(upgrade, 1, xpRankGrade(w), expandedSolo = true) / 100f
        return w.players.usefulCardLevels(p, upgrade, (limit - w.players.levels[p][upgrade]).coerceAtLeast(0),
            w.expandedSoloSkills, strength)
    }

    fun reservesOpen(w: World, p: Int): Boolean {
        if (w.expandedSoloSkills) return false
        if (Upgrades.availableAt(Upgrades.RESERVE_POWER,w.stage)) return true
        val reserves = Upgrades.RESERVE_POWER..Upgrades.RESERVE_DRIVE
        val player = w.players
        return reserves.any { player.levels[p][it] > 0 } ||
            (0 until Upgrades.count).none { it !in reserves && Upgrades.availableAt(it,w.stage) &&
                Upgrades.offered(it,player.evolution[p]) && remainingLevels(w,p,it) > 0 }
    }
    internal fun available(w: World,p: Int,id: Int) = offered(w,p,id) &&
        (if (w.xpFor(p) != null) Upgrades.offeredForXp(id)
        else if (directPromotions(w)) true
        else if (utility(w, id)) w.stage >= Upgrades.utilityStage(1)
        else Upgrades.availableAt(id,w.stage) || (Upgrades.isReserve(id) && reservesOpen(w,p)))

    fun levelsBought(w: World, p: Int, slot: Int): Int {
        val u = item(p, slot)
        // A locked offer from an earlier build remains redeemable at its saved quote.
        return if (u >= 0 && !isPromotion(p, slot) && usefulLevels(w, p, u, legacyLock = locked(p, slot)) > 0) 1 else 0
    }

    private fun offerTier(w:World,p:Int,id:Int,tier:CardRarity):CardRarity {
        if (utility(w, id)) return CardRarity.COMMON
        val fitted=tier
        // Drone command range and replacement time have hard caps. At a cap, choose
        // the cheapest variant that produces the rolled offer's exact combat values.
        if(id!=Upgrades.PHASE_CAPACITOR || !w.players.evolution[p].drones)return fitted
        val pl=w.players
        fun range(t:CardRarity)=pl.droneCommandRange(p,Upgrades.amount(id,UpgradeStat.RANGE)*UpgradeOffers.powerScale(id,t))
        fun refill(t:CardRarity)=pl.droneReplacementTicks(p,Upgrades.amount(id,UpgradeStat.FIRE_RATE)*UpgradeOffers.powerScale(id,t),false)
        val reach=range(fitted)
        val ticks=refill(fitted)
        return CardRarity.entries.first{it.ordinal<=fitted.ordinal && range(it)==reach && refill(it)==ticks}
    }

    private fun fitSlot(w:World,p:Int,slot:Int){
        val id=item(p,slot)
        if(id<0 || isPromotion(p,slot))return
        val current=rarity(p,slot)
        val fitted=offerTier(w,p,id,current)
        if(fitted!=current){
            stock[p][slot]=CardCode.pack(id,fitted)
            if(locked(p,slot))quotes[p][slot]=minOf(quotes[p][slot],calculatePrice(w,p,slot))
        }
    }

    fun maxed(w: World, p: Int, slot: Int): Boolean {
        val id = item(p, slot)
        if (id < 0) return true
        return if (isPromotion(p, slot)) promotionTarget(w, p, id) != rarity(p, slot)
        else levelsBought(w, p, slot) == 0
    }

    private fun calculatePrice(w: World, p: Int, slot: Int): Int {
        val u = item(p, slot)
        if (u < 0) return 0
        if (maxed(w, p, slot)) return 1
        val tier = rarity(p, slot)
        return if (directPromotions(w)) outwardPrice(w, p, u, ownedRanks(w, p, u) + 1, tier)
        else legacyPrice(w, p, u, tier, isPromotion(p, slot))
    }

    internal fun outwardPrice(w: World, p: Int, id: Int, rank: Int, tier: CardRarity, promotion: Boolean = false): Int {
        require(rank in 1..127)
        val depth = rank - 1
        val price = with(OutwardPricing) {
            val curveDepth = (rank - curvatureAfterRank).coerceAtLeast(0)
            val outward = 1 + depth * linearGrowth + curveDepth * curveDepth * curvature
            val rarity = if (promotion) with(OutwardPricing.PromotionFactors) {
                when (tier) {
                    CardRarity.UNCOMMON -> toUncommon
                    CardRarity.RARE -> toRare
                    CardRarity.EPIC -> toEpic
                    CardRarity.LEGENDARY -> toLegendary
                    else -> error("Invalid direct promotion target $tier")
                }
            } else with(OutwardPricing.PurchaseFactors) {
                when (tier) {
                    CardRarity.COMMON -> common
                    CardRarity.UNCOMMON -> uncommon
                    CardRarity.RARE -> rare
                    CardRarity.EPIC -> epic
                    CardRarity.LEGENDARY -> legendary
                    CardRarity.MYTHIC -> mythic
                }
            }
            Upgrades.price(id, 0, w.stage, w.difficulty) * outward * rarity * UpgradeOffers.powerScale(id, tier)
        }
        // Keep strictly increasing quotes even when discounts put adjacent prices in the same integer coin.
        val rarityStep = tier.ordinal - if (promotion) 1 else 0
        return (applyDiscounts(w, p, price).roundToInt().coerceAtLeast(1).toLong() + depth + rarityStep)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun legacyPrice(w: World, p: Int, id: Int, tier: CardRarity, promotion: Boolean): Int {
        val owned = ownedRanks(w, p, id)
        var total = Upgrades.price(id, owned, w.stage, w.difficulty).toDouble()
        total *= tier.premium * UpgradeOffers.powerScale(id, tier)
        if (w.expandedSoloSkills) with(B.Arsenal.CombatTree.Economy) {
            total *= if (promotion) promotionBase + (tier.ordinal - 1) * promotionStep
                else 1 + (owned * newRankGrowth).coerceAtMost(newRankGrowthCap)
        }
        return applyDiscounts(w, p, total).roundToInt().coerceAtLeast(1)
    }

    private fun applyDiscounts(w: World, p: Int, price: Double): Double {
        var total = price
        if (w.players.has(p, Perks.HAGGLER)) total *= B.Shop.hagglerMultiplier
        if(w.players.character[p] == dev.david.tessel.core.content.CharacterDef.BALANCED) total *= B.Shop.balancedMultiplier
        total *= 1.0 - w.players.skill(p,SkillBonus.CARD_DISCOUNT)*.01
        total *= w.players.runLayers[p].discount(GeneralTrack.TRADE)
        if (w.players.calibratedArsenal(p)) total *= B.Arsenal.Campaign.cardPrice
        if (w.players.impossibleArsenal(p)) total *= B.Arsenal.ImpossibleCampaign.cardPrice
        total *= 1.0 - w.players.arsenalBonus(p, ArsenalStat.SHOP_DISCOUNT) * .01
        return total
    }

    fun price(w: World, p: Int, slot: Int): Int =
        if (locked(p, slot)) minOf(quotes[p][slot],calculatePrice(w,p,slot)) else calculatePrice(w, p, slot)

    fun setLocked(w: World, p: Int, slot: Int, value: Boolean): Boolean {
        if (p !in 0 until w.playerCount || slot !in 0 until SHOP_SLOTS || maxed(w, p, slot)) return false
        if (value == locks[p][slot]) return false
        if (value) quotes[p][slot] = calculatePrice(w, p, slot) else quotes[p][slot] = 0
        locks[p][slot] = value
        return true
    }

    fun canBuy(w: World, p: Int, slot: Int) = w.xpFor(p) == null && p in 0 until w.playerCount && slot in 0 until SHOP_SLOTS &&
        !perkPending(p) && available(w,p,item(p,slot)) && !maxed(w, p, slot) && w.players.coins[p] >= price(w, p, slot)

    fun currentOffer(w: World, p: Int, slot: Int): CurrentOfferQuote? {
        if (p !in 0 until w.playerCount || slot !in 0 until SHOP_SLOTS) return null
        val id = item(p, slot)
        if (id < 0 || isPromotion(p, slot) || levelsBought(w, p, slot) != 1) return null
        return CurrentOfferQuote(slot, id, rarity(p, slot), targetRank(w, p, slot), price(w, p, slot), offerGeneration[p])
    }

    fun buyCurrent(w: World, p: Int, quote: CurrentOfferQuote): Boolean =
        w.phase == Phase.SHOP && currentOffer(w, p, quote.slot) == quote && buy(w, p, quote.slot)

    fun buy(w: World, p: Int, slot: Int): Boolean {
        if (!canBuy(w, p, slot)) return false
        val u = item(p, slot)
        val pl = w.players
        val n = levelsBought(w, p, slot)
        val paid=price(w,p,slot)
        spend(pl, p, u, paid)
        val tier = rarity(p, slot)
        val from = promotionFrom(w, p, slot)
        if (utility(w, u)) {
            rankTiers[p][tierIndex(u, CardRarity.COMMON)]++
        } else {
            if (w.expandedSoloSkills) {
                if (directPromotions(w)) soloRankOrder[u] = ownedRarities(w, p, u) + tier
                else usedRanks(w, p, u)
                if (from != null) rankTiers[p][tierIndex(u, from)]--
                rankTiers[p][tierIndex(u, tier)]++
            }
            applyUpgrade(pl, p, u, n, tier, from, w.expandedSoloSkills)
        }
        stock[p][slot] = -1
        locks[p][slot] = false
        quotes[p][slot] = 0
        for(other in 0 until SHOP_SLOTS)fitSlot(w,p,other)
        return true
    }

    internal fun xpRankCost(id: Int) = when (id) {
        Upgrades.CORE_BREAKER, Upgrades.TITAN_PLATING, Upgrades.DRONE_RELAY -> 2
        else -> 1
    }

    internal fun xpRankGrade(w: World) = if (w.stage >= 5) CardRarity.LEGENDARY else CardRarity.EPIC

    internal fun xpRankAvailable(w: World, seat: Int, id: Int): Boolean =
        Upgrades.offeredForXp(id) && !utility(w, id) && available(w, seat, id) && remainingLevels(w, seat, id) > 0

    internal fun canBuyXpRank(w: World, id: Int, seat: Int = 0): Boolean {
        val wallet = w.xpFor(seat) ?: return false
        return w.phase == Phase.SHOP && !perkPending(seat) && xpRankAvailable(w, seat, id) && wallet.unspent >= xpRankCost(id)
    }

    internal fun buyXpRank(w: World, id: Int, seat: Int = 0): Boolean {
        if (!canBuyXpRank(w, id, seat)) return false
        val wallet = w.xpFor(seat) ?: return false
        val cost = xpRankCost(id)
        if (!wallet.spend(cost)) return false
        val tier = if (utility(w, id)) CardRarity.COMMON else xpRankGrade(w)
        if (directPromotions(w)) soloRankOrder[id] = ownedRarities(w, seat, id) + tier
        rankTiers[seat][tierIndex(id, tier)]++
        if (!utility(w, id)) applyUpgrade(w.players, seat, id, 1, tier, null, expanded = true)
        w.players.upgradeSpent[seat][id] += cost
        return true
    }

    internal fun xpPromotion(w: World, id: Int, seat: Int = 0): Int? {
        if (w.xpFor(seat) == null || !Upgrades.offeredForXp(id) || !offered(w, seat, id) || utility(w, id)) return null
        return ownedRarities(w, seat, id).indexOfFirst { it < CardRarity.LEGENDARY }.takeIf { it >= 0 }
    }

    internal fun promoteXpRank(w: World, id: Int, seat: Int = 0): Boolean {
        val wallet = w.xpFor(seat) ?: return false
        if (w.phase != Phase.SHOP || perkPending(seat)) return false
        val rank = xpPromotion(w, id, seat) ?: return false
        val ranks = ownedRarities(w, seat, id)
        val from = ranks[rank]
        if (!wallet.spend(1)) return false
        val target = tiers[from.ordinal + 1]
        rankTiers[seat][tierIndex(id, from)]--
        rankTiers[seat][tierIndex(id, target)]++
        if (directPromotions(w)) soloRankOrder[id] = ranks.toMutableList().apply { set(rank, target) }
        applyUpgrade(w.players, seat, id, 0, target, from, expanded = true)
        w.players.upgradeSpent[seat][id]++
        return true
    }

    fun healPrice(w: World,p:Int=0) = (Upgrades.healPrice(w.stage)*(1.0-B.Shop.PassivePrices.healDiscountPerRank*w.players.runLayers[p].sideRank(RunLayers.MEDICINE))*(1.0-w.players.skill(p,SkillBonus.HEAL_DISCOUNT)*.01)).roundToInt().coerceAtLeast(1)

    fun healAmount(w: World, p: Int) = if (w.cataclysmPrototype)
        (w.players.shopHeal(p) * B.Enemies.RoleAi.cataclysmHealScale).toInt().coerceAtLeast(1) else w.players.shopHeal(p)

    fun healsLeft(p: Int) = Upgrades.HEALS_PER_SHOP - heals[p]

    fun healsLeft(w: World, p: Int) = if (w.xpFor(p) != null) xpHealsLeft(healsLeft(p)) else healsLeft(p)

    fun canHeal(w: World, p: Int) =
        p in 0 until w.playerCount && healsLeft(w, p) > 0 && w.players.hp[p] < w.players.maxHp[p] &&
            (w.xpFor(p) != null || w.players.coins[p] >= healPrice(w, p))

    fun heal(w: World, p: Int): Boolean {
        if (!canHeal(w, p)) return false
        val pl = w.players
        if (w.xpFor(p) == null) pl.coins[p] -= healPrice(w,p)
        pl.hp[p] = min(pl.hp[p] + healAmount(w, p), pl.maxHp[p])
        heals[p]++
        return true
    }

    fun freeRefreshesLeft(w: World, p: Int): Int {
        val legacy = w.players.skill(p, SkillBonus.FREE_REFRESH)
        val budget = if (utilityEnabled(w)) with(B.Arsenal.CombatTree.Economy) {
            (legacy + ownedRanks(w, p, Upgrades.FREE_REROLL) * freeRerollsPerNode).coerceAtMost(freeRerollCap)
        } else legacy
        return (budget - freeUsed[p]).coerceAtLeast(0)
    }
    fun rerollPrice(w: World, p: Int): Int =
        if(freeRefreshesLeft(w,p)>0)0 else (Upgrades.rerollPrice(w.stage,rerolls[p])*(1.0-w.players.skill(p,SkillBonus.REROLL_DISCOUNT)*.01)*w.players.runLayers[p].discount(GeneralTrack.REFRESH)*
            (if(rerolls[p]==0 && w.players.has(p,Perks.SECOND_LOOK))B.Tanks.Perks.firstRerollPercent/100.0 else 1.0)*
            (if (w.players.calibratedArsenal(p)) B.Arsenal.Campaign.rerollPrice else 1f) *
            (1.0 - w.players.arsenalBonus(p, ArsenalStat.REROLL_DISCOUNT) * .01)).roundToInt().coerceAtLeast(1)

    fun canReroll(w: World, p: Int) = p in 0 until w.playerCount &&
        !perkPending(p) && (directPromotions(w) || (0 until SHOP_SLOTS).any { !locked(p,it) || maxed(w,p,it) }) && w.players.coins[p] >= rerollPrice(w, p) &&
        (0 until Upgrades.count).any { u -> available(w,p,u) && (remainingLevels(w,p,u)>0 || promotionTarget(w,p,u)!=null) &&
            (directPromotions(w) || (0 until SHOP_SLOTS).none { slot -> locked(p, slot) && !maxed(w,p,slot) && item(p, slot) == u }) }

    fun reroll(w: World, p: Int): Boolean {
        if (!canReroll(w, p)) return false
        val price=rerollPrice(w,p)
        w.players.coins[p]-=price
        if(price==0)freeUsed[p]++ else rerolls[p]++
        restock(w, p)
        return true
    }

    internal fun keep(cp: Checkpoint) {
        cp.utilityShop = cp.expandedSoloSkills && (0 until cp.players).any { seat ->
            (0 until SHOP_SLOTS).any { Upgrades.isUtility(item(seat, it)) } ||
                rankTiers[seat][tierIndex(Upgrades.UPGRADE_LUCK, CardRarity.COMMON)] > 0 ||
                rankTiers[seat][tierIndex(Upgrades.FREE_REROLL, CardRarity.COMMON)] > 0
        }
        for (p in 0 until cp.players) {
            stock[p].copyInto(cp.stock[p])
            if (cp.expandedSoloSkills) rankTiers[p].copyInto(cp.rankTiers[p])
            if (p == 0 && cp.players == 1 && cp.expandedSoloSkills) soloRankOrder.copyInto(cp.rankOrder)
            locks[p].copyInto(cp.locked[p])
            quotes[p].copyInto(cp.quotes[p])
            cp.stockSaved[p] = true
            offers[p].copyInto(cp.perkOffer[p])
            cp.rerolls[p] = rerolls[p]
            cp.freeRerollsUsed[p] = freeUsed[p]
            cp.heals[p] = heals[p]
        }
    }

    /** Puts back the stock a [Checkpoint] kept; a seat with none gets a fresh one. */
    internal fun bringBack(w: World, cp: Checkpoint) {
        for (p in 0 until cp.players) {
            rerolls[p] = cp.rerolls[p]
            freeUsed[p] = cp.freeRerollsUsed[p]
            heals[p] = cp.heals[p]
            cp.stock[p].copyInto(stock[p])
            offerGeneration[p]++
            cp.rankTiers[p].copyInto(rankTiers[p])
            if (p == 0) cp.rankOrder.copyInto(soloRankOrder)
            cp.locked[p].copyInto(locks[p])
            cp.quotes[p].copyInto(quotes[p])
            if (!cp.stockSaved[p]) restock(w, p)
            cp.perkOffer[p].copyInto(offers[p])
            for(i in offers[p].indices)if(SkillTree.isNode(offers[p][i]) || offers[p][i]==Perks.POINT_DEFENSE)offers[p][i]=-1
            if(offerEvolution(w,p)) offers[p].fill(-1)
            // An alpha.10 shop with no remaining cards receives the current
            // stock for its mode once, when still using its original save layout.
            if(cp.loadedUpgradeCount <= Upgrades.RESERVE_POWER && Upgrades.availableAt(Upgrades.RESERVE_POWER, w.stage) &&
                (0 until SHOP_SLOTS).all { maxed(w,p,it) }) restock(w,p)
            // Replace an unsold reserve offer in its own position. Other saved offers,
            // quotes, purchased slots and reroll counters stay as the player left them.
            if (w.expandedSoloSkills) for (slot in 0 until SHOP_SLOTS) {
                if (!Upgrades.isReserve(item(p,slot)) || cp.utilityShop && Upgrades.isUtility(item(p,slot))) continue
                val candidates = (0 until Upgrades.count).filter { u -> available(w,p,u) &&
                    remainingLevels(w,p,u)>0 && (0 until SHOP_SLOTS).none { item(p,it)==u } }
                stock[p][slot] = if (candidates.isEmpty()) -1 else drawOffer(w,p,candidates,gearGrades(w,p))
                locks[p][slot] = false
                quotes[p][slot] = 0
            }
            for(slot in 0 until SHOP_SLOTS) if(locks[p][slot] && maxed(w,p,slot)) {
                locks[p][slot]=false; quotes[p][slot]=0; stock[p][slot]=-1
            }
            if (directPromotions(w)) for (slot in 0 until SHOP_SLOTS) {
                if (!isPromotion(p, slot)) continue
                val candidates = (0 until Upgrades.count).filter { id -> available(w, p, id) &&
                    remainingLevels(w, p, id) > 0 && (0 until SHOP_SLOTS).none { it != slot && item(p, it) == id } }
                stock[p][slot] = if (candidates.isEmpty()) -1 else drawOffer(w, p, candidates, gearGrades(w, p))
                locks[p][slot] = false
                quotes[p][slot] = 0
            }
            for(slot in 0 until SHOP_SLOTS)fitSlot(w,p,slot)
            // Old saved offers may contain retired cards.
            for(slot in 0 until SHOP_SLOTS) if(item(p,slot)>=0 && !available(w,p,item(p,slot))) {
                val available=(0 until Upgrades.count).filter { u -> available(w,p,u) && remainingLevels(w,p,u)>0 && (0 until SHOP_SLOTS).none{item(p,it)==u} }
                stock[p][slot]=if(available.isEmpty()) -1 else CardCode.pack(available[w.rng.int(0,available.lastIndex)],CardRarity.COMMON)
                locks[p][slot]=false;quotes[p][slot]=0
            }
        }
    }

    private fun restock(w: World, p: Int) {
        offerGeneration[p]++
        val used = BooleanArray(Upgrades.count)
        // Reserve every retained offer before drawing anything, even a lock in the last slot.
        for (slot in 0 until SHOP_SLOTS) {
            val u = item(p, slot)
            fitSlot(w,p,slot)
            if (!directPromotions(w) && locked(p, slot) && u >= 0 && available(w,p,u) && !maxed(w, p, slot)) used[u] = true
            else { locks[p][slot] = false; stock[p][slot] = -1; quotes[p][slot] = 0 }
        }
        val gear = gearGrades(w,p)
        for (slot in 0 until SHOP_SLOTS) {
            if (locked(p, slot)) continue
            val candidates = (0 until Upgrades.count).filter { !used[it] && available(w,p,it) }
            val available = candidates.filter { remainingLevels(w,p,it)>0 }
            val promotions = if (!directPromotions(w) && (slot == 2 || available.isEmpty())) candidates.mapNotNull { id ->
                promotionTarget(w, p, id)?.let { CardCode.promotion(id, it) }
            } else emptyList()
            val offer = when {
                promotions.isNotEmpty() -> promotions[w.rng.int(0, promotions.lastIndex)]
                available.isNotEmpty() -> drawOffer(w,p,available,gear)
                else -> continue
            }
            used[CardCode.item(offer)] = true
            stock[p][slot] = offer
        }
    }

    private fun gearGrades(w: World, p: Int): IntArray? =
        if (w.players.arsenalLoadouts[p].items.isNotEmpty())
            IntArray(Upgrades.count) { opportunityGrade(w,p,it) } else null

    private fun drawOffer(w: World, p: Int, available: List<Int>, gear: IntArray?): Int {
        val character = w.players.character[p]
        val luck = luckPoints(w, p)
        var tier = CardRarity.roll(w.rng, luck, mythic = directPromotions(w))
        var pool = available.filter { UpgradeOffers.inDrawPool(it, tier) }
        // Only if every starter is capped/retained: still offer an eligible fixed-rarity upgrade.
        if (pool.isEmpty()) {
            tier = UpgradeOffers.referenceRarity(available.first())!!
            pool = available.filter { UpgradeOffers.inDrawPool(it, tier) }
        }
        // Roll family first: adding more cards to a family does not inflate its odds.
        val families = CardFamily.entries.filter { family -> pool.any { Upgrades.family(it,w.players.evolution[p],utilityEnabled(w)) == family } }
        fun weight(family: CardFamily): Int {
            val frame = w.players.evolution[p]
            val base = character.weight(family) * when {
                frame.melee && (family == CardFamily.RAM || family == CardFamily.HEALTH) -> 3
                !frame.melee && frame.tier > 0 && family == CardFamily.GUN -> 2
                else -> 1
            }
            if (gear == null) return base
            val grade = pool.filter { Upgrades.family(it, frame,utilityEnabled(w)) == family }.maxOf { gear[it] }
            return base * (10000 + ArsenalUpgradeOpportunities.familyWeightBoostBp(grade))
        }
        val weights = families.map(::weight)
        var ticket = w.rng.int(1, weights.sum())
        val family = families[weights.indexOfFirst { ticket -= it; ticket <= 0 }]
        val candidates = pool.filter { Upgrades.family(it,w.players.evolution[p],utilityEnabled(w)) == family }
        val u = candidates[w.rng.int(0, candidates.lastIndex)]
        val quality=if(UpgradeOffers.hasQuality(u))CardRarity.roll(w.rng,luck,mythic = directPromotions(w)) else tier
        val boost = w.players.runLayers[p].sideRank(RunLayers.RARITY) * B.Shop.PassivePrices.qualityBoostBpPerRank +
            ArsenalUpgradeOpportunities.rarityBoostBp(gear?.get(u) ?: 0)
        val boosted = if(boost>0 && quality.ordinal < CardRarity.LEGENDARY.ordinal && w.rng.int(1,10000)<=boost)
            CardRarity.entries[quality.ordinal+1] else quality
        return CardCode.pack(u,offerTier(w,p,u,boosted))
    }
}
