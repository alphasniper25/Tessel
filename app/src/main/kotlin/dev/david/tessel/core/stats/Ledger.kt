package dev.david.tessel.core.stats
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.content.WorkshopQuote
import dev.david.tessel.core.content.SkillSector
import dev.david.tessel.core.content.SkillGraph

import dev.david.tessel.core.balance.GameBalance as B

import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.GarageCatalog
import dev.david.tessel.core.content.DepotCatalog
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.PassiveExpansion
import dev.david.tessel.core.content.ExpansionProfile
import dev.david.tessel.core.content.TankFitting
import dev.david.tessel.core.content.Techniques
import dev.david.tessel.core.content.TankAbilityRoster
import dev.david.tessel.core.content.TankMastery
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.TankLoadout
import dev.david.tessel.core.content.GeneralProgress
import dev.david.tessel.core.content.GeneralTrack
import dev.david.tessel.core.content.OrganicResearch
import dev.david.tessel.core.content.ExpansionEffect
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal val RunEntry.teamRewardPercent: Int
    get() = 100 + if (players > 1 && !left && (stage > 1 || won)) B.Economy.AccountGold.coopBonusPercent else 0

/** One finished run, as this phone's player had it. */
class RunEntry(
    /** Wall clock when it ended, in milliseconds. */
    val endedAt: Long,
    val difficulty: Difficulty,
    val stage: Int,
    val seconds: Int,
    val score: Int,
    val kills: Int,
    val coins: Int,
    val bosses: Int,
    val players: Int,
    /** A [dev.david.tessel.core.sim.Cause] code for what ended the run, or -1 when that is not known. */
    val killedBy: Int,
    /** The player walked away from it instead of losing. */
    val left: Boolean,
    val damage: Int,
    val shots: Int,
    val hitsTaken: Int,
    val downed: Int,
    val revives: Int,
    val upgrades: Int,
    /** The run ended with the Core and its bosses beaten. */
    val won: Boolean = false,
)

/** Everything added up over every run. */
class Totals {
    var runs = 0
    var seconds = 0
    var kills = 0
    var damage = 0
    var shots = 0
    var coins = 0
    var hitsTaken = 0
    var downed = 0
    var revives = 0
    var upgrades = 0
    var bosses = 0
    var deepest = 0
    var pvpPlayed = 0
    var pvpWins = 0
    var completed = 0

    fun add(e: RunEntry) {
        runs++
        seconds += e.seconds
        kills += e.kills
        damage += e.damage
        shots += e.shots
        coins += e.coins
        hitsTaken += e.hitsTaken
        downed += e.downed
        revives += e.revives
        upgrades += e.upgrades
        bosses += e.bosses
        if (e.won) completed++
        if (e.stage > deepest) deepest = e.stage
    }

    fun copy() = Totals().also {
        it.runs = runs; it.seconds = seconds; it.kills = kills; it.damage = damage; it.shots = shots
        it.coins = coins; it.hitsTaken = hitsTaken; it.downed = downed; it.revives = revives
        it.upgrades = upgrades; it.bosses = bosses; it.deepest = deepest
        it.pvpPlayed = pvpPlayed; it.pvpWins = pvpWins; it.completed = completed
    }
}

/** The best solo run on one difficulty. */
class Best(val score: Int, val stage: Int, val seconds: Int)

/**
 * What a phone is playing right now: which kinds of enemy it has met, beaten
 * and been beaten by. Filled on the game thread and handed to the [Ledger]
 * whenever the run reaches a safe point, so a long run is never lost whole.
 */
class Tally {
    val seen = BooleanArray(Bestiary.size)
    val firstStage = IntArray(Bestiary.size)
    val defeated = IntArray(Bestiary.size)
    val killedYou = IntArray(Bestiary.size)
    var playedTankMask=0L;private set
    var tankMask=0L;private set
    var cardMask=0L;private set
    var perkMask=0;private set
    fun discoverFinalBasic(frame:TankEvolution,stage:Int){
        if(frame==TankEvolution.BASIC && stage>=TankEvolution.SECRET_STAGE){
            for(secret in TankEvolution.entries)if(secret.secret){
                val bit=1L shl secret.ordinal
                if(tankMask and bit==0L){tankMask=tankMask or bit;dirty=true}
            }
        }
    }
    fun discover(frame:TankEvolution,levels:IntArray?=null,perks:Int=0){
        val played=1L shl frame.ordinal
        if(playedTankMask and played==0L){playedTankMask=playedTankMask or played;dirty=true}
        val a=tankMask;val b=cardMask;val c=perkMask
        tankMask=tankMask or (1L shl frame.ordinal)
        levels?.forEachIndexed{i,n->if(n>0&&i<Upgrades.count&&i<64)cardMask=cardMask or (1L shl i)}
        perkMask=perkMask or (perks and ((1 shl dev.david.tessel.core.content.Perks.count)-1))
        if(a!=tankMask||b!=cardMask||c!=perkMask)dirty=true
    }
    private var dirty = false

    fun see(type: Int, stage: Int) {
        if (type !in 0 until Bestiary.size || seen[type]) return
        seen[type] = true
        firstStage[type] = stage
        dirty = true
    }

    fun defeat(type: Int, stage: Int) {
        if (type !in 0 until Bestiary.size) return
        see(type, stage)
        defeated[type]++
        dirty = true
    }

    fun slain(type: Int, stage: Int) {
        if (type !in 0 until Bestiary.size) return
        see(type, stage)
        killedYou[type]++
        dirty = true
    }

    fun snapshot()=Tally().also{copy->
        seen.copyInto(copy.seen); firstStage.copyInto(copy.firstStage)
        defeated.copyInto(copy.defeated); killedYou.copyInto(copy.killedYou)
        copy.playedTankMask=playedTankMask;copy.tankMask=tankMask;copy.cardMask=cardMask;copy.perkMask=perkMask;copy.dirty=dirty
    }
    val isEmpty get() = !dirty

    fun clear() {
        seen.fill(false)
        firstStage.fill(0)
        defeated.fill(0)
        killedYou.fill(0)
        playedTankMask=0;tankMask=0;cardMask=0;perkMask=0
        dirty = false
    }
}

/**
 * The player's history on this phone: finished runs, lifetime totals, the best
 * score per difficulty and the logbook of enemies. Kept in one small file.
 */
class Ledger {
    internal var arsenalInventory: dev.david.tessel.core.equipment.ArsenalInventory? = null

    fun canSpendAccount(currency: DepotCurrency, price: Int): Boolean =
        price >= 0 && when (currency) {
            DepotCurrency.GOLD -> infiniteGold || researchCores >= price
            DepotCurrency.GEMS -> infiniteGems || gemBalance >= price
        }

    internal fun spendAccount(gold: Int = 0, gems: Int = 0): Boolean {
        if (!canSpendAccount(DepotCurrency.GOLD, gold) || !canSpendAccount(DepotCurrency.GEMS, gems)) return false
        if (!infiniteGold) researchCores -= gold
        if (!infiniteGems) gemBalance -= gems
        return true
    }

    private fun spendAccount(currency: DepotCurrency, price: Int): Boolean = when (currency) {
        DepotCurrency.GOLD -> spendAccount(gold = price)
        DepotCurrency.GEMS -> spendAccount(gems = price)
    }

    internal val canEarnAccountRewards get() = !infiniteGold && !infiniteGems

    internal fun creditAccount(gold: Int, gems: Int): Boolean {
        if (gold < 0 || gems < 0 || !canEarnAccountRewards ||
            gold > Int.MAX_VALUE - researchCores || gems > PassiveExpansion.MAX_GEMS - gemBalance
        ) return false
        researchCores += gold
        gemBalance += gems
        return true
    }

    /** Credit a conservative current equivalent because old saves do not record historical prices. */
    internal fun creditRetiredResearch() {
        val base = SkillGraph.nodes.sumOf {
            if (it.id % 9 != 0 && SkillGraph.owns(researchSkills, it.id))
                dev.david.tessel.core.content.ResearchProgress.price(0L,it.id).toLong() else 0L
        }
        val ranks = GeneralTrack.entries.sumOf { track ->
            val count = effectiveRank(track).coerceAtMost(B.Organic.generalCycleLayers*GeneralProgress.PER_LAYER)
            (0 until count).sumOf { rank ->
                scaled(GeneralProgress.goldPrice(rank,GeneralProgress.MAX_RANK), B.Organic.generalGoldPercent).toLong()
            }
        }
        researchCores = (researchCores.toLong()+base+ranks).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    var campaign=CampaignBook(); private set
    val cycleRanks get()=B.Organic.generalCycleLayers*GeneralProgress.PER_LAYER
    val coreRemaining get()=SkillGraph.COUNT-SkillGraph.count(researchSkills)
    val ranksRemaining get()=GeneralTrack.entries.sumOf{(cycleRanks-rank(it)).coerceAtLeast(0)}
    val gatesRemaining get()=GeneralTrack.entries.sumOf{(B.Organic.generalCycleLayers-gates(it)).coerceAtLeast(0)}
    fun redeemShopAd(day:Long,token:Long,reward:Int,limit:Int,gems:Boolean=false):Boolean{
        if(infiniteGold||infiniteGems||reward<=0)return false
        if(if(gems)gemBalance>PassiveExpansion.MAX_GEMS-reward else researchCores>Int.MAX_VALUE-reward)return false
        if(!campaign.redeemAd(day,token,limit,gems))return false
        if(gems)gemBalance+=reward else researchCores+=reward
        return true
    }
    fun claimTask(m:TaskMetric,milestone:Boolean,day:Long,expected:Long):Boolean{
        if (!canEarnAccountRewards) return false
        val prize=CampaignBook.prize(m,milestone)
        if(prize.gold>Int.MAX_VALUE-researchCores||prize.gems>PassiveExpansion.MAX_GEMS-gemBalance)return false
        if(!campaign.claim(m,milestone,day,expected))return false
        researchCores+=prize.gold;gemBalance+=prize.gems;return true
    }
    private fun completeTankLevels(frame:TankEvolution):Int {
        var levels=0
        while(true){
            val quote=tankLevelQuote(frame) ?: return levels
            if(!buyTankLevel(quote))return levels
            levels++
        }
    }

    /** Restart the combat progression that seeds a new run. Keep receipts, wallets and career records. */
    internal fun resetCombatProgress() {
        accountXpAtReset = dev.david.tessel.core.content.AccountProgress.xp(totals)
        researchSkills = 0L
        researchStage = 0
        expansions = emptySet()
        discoveredTanks = 1L shl TankEvolution.BASIC.ordinal
        tankCore = false
        generalPrestige = 0
        bridgeMask = 0L
        repeatRanks.fill(0)
        repeatGates.fill(0)
        carryRanks.fill(0)
        carryGates.fill(0)
        framePrestige.fill(0)
        usedTankUpgrades.fill(0)
        veteran.fill(0)
        veteranGates.fill(0)
        campaign.resetTankProgress()
    }

    /** Finite developer purchases use exactly the same gates and IDs as manual checkout. */
    fun completeCycle(frame:TankEvolution?):Int{
        if(!infiniteGold||!infiniteGems)return 0
        var bought=0
        if(frame==null){
            if(unlockPassiveCore())bought++
            repeat(SkillGraph.COUNT){
                var changed=false
                for(n in SkillGraph.nodes)if(buyResearch(n.id)){bought++;changed=true}
                if(!changed)return@repeat
            }
            for(t in GeneralTrack.entries)repeat(B.Organic.generalCycleLayers){
                if(buyLayer(t))bought++
                repeat(GeneralProgress.PER_LAYER){if(buyRepeat(t))bought++}
            }
        }else{
            if(frame.secret&&!knowsTank(frame))return 0
            if(buyTankCore())bought++
            val path=generateSequence(frame){OrganicResearch.parent(it)}.toList().asReversed()
            for(f in path)if(unlockTank(f))bought++
            if(!ownsTank(frame))return bought
            bought+=completeTankLevels(frame)
            for(e in TankMastery.effects)for(n in 1..TankMastery.MAX_RANK){
                if((n-1)%8==0&&buyTankResearch(frame,TankMastery.id(frame,e,(n-1)/8+1,true)))bought++
                if(buyTankResearch(frame,TankMastery.id(frame,e,n)))bought++
            }
            for(n in 1..TankMastery.lastRank(tankRings(frame)))if(buyTankResearch(frame,TankFitting.id(frame,n)))bought++
            for(n in 1..Techniques.MAX_RANK)if(buyTankResearch(frame,Techniques.rankId(frame,n)))bought++
            for(b in OrganicResearch.bridges)if(b.applies(frame)&&buyBridge(b.id))bought++
        }
        return bought
    }
    /** Developer-only catalogue flags. Encounter and victory counters remain real gameplay history. */
    internal fun discoverEverything():Int {
        val added=(TankEvolution.entries.size-java.lang.Long.bitCount(discoveredTanks))+
            (Upgrades.count-java.lang.Long.bitCount(discoveredCards))+
            (Perks.count-Integer.bitCount(discoveredPerks))+seen.count{!it}
        discoveredTanks=(1L shl TankEvolution.entries.size)-1
        discoveredCards=(1L shl Upgrades.count)-1
        discoveredPerks=(1 shl Perks.count)-1
        seen.fill(true)
        return added
    }

    /** Finite entitlements for every current shop item, frame, license and general level.
     * Build the expansion set once. Copying it for each rank takes quadratic time. */
    internal fun buyEverything():Int {
        var changed=discoverEverything()
        val previousGold=infiniteGold
        val previousGems=infiniteGems
        setTestWallet(true,true)
        try {
            if(!garageMigrated)migrateGarage(cosmeticOwned)
            for(id in Workshop.ids)if(checkout(Workshop.quote(id)!!,0))changed++
            changed+=coreRemaining
            for(node in SkillGraph.nodes)researchSkills=researchSkills or SkillGraph.bit(node.id)
            for(track in GeneralTrack.entries){
                changed+=(cycleRanks-rank(track)).coerceAtLeast(0)+(B.Organic.generalCycleLayers-gates(track)).coerceAtLeast(0)
                repeatRanks[track.ordinal]=maxOf(rank(track),cycleRanks)
                repeatGates[track.ordinal]=maxOf(gates(track),B.Organic.generalCycleLayers)
            }
            // The final prestige cycle stays fully trained, including on an existing save.
            changed += prestigeLimit(null) - generalPrestige
            generalPrestige = prestigeLimit(null)
            changed += fillTankTree()
            return changed
        } finally {setTestWallet(previousGold,previousGems)}
    }
    /** Tester shortcut for the tank tree. Keep unrelated account progress and the real wallet intact. */
    internal fun maxTankTree():Int {
        val gold=infiniteGold
        val gems=infiniteGems
        setTestWallet(true,true)
        return try { fillTankTree() } finally { setTestWallet(gold,gems) }
    }
    private fun fillTankTree():Int {
        var changed=0
        val mask=(1L shl TankEvolution.entries.size)-1
        changed+=java.lang.Long.bitCount(mask and discoveredTanks.inv())
        discoveredTanks=discoveredTanks or mask
        if(buyTankCore())changed++
        val all=expansions.toMutableSet()
        for(sector in 1 until PassiveExpansion.sectorCount){
            val root=PassiveExpansion.root(sector)
            all.add(root)
            var frontier=listOf(root)
            repeat(B.Organic.legacyPurchaseDepth){
                frontier=frontier.flatMap{PassiveExpansion.children(it)}.map{it.id}
                all.addAll(frontier)
            }
        }
        for(frame in TankEvolution.entries){
            for(effect in TankMastery.effects){
                for(gate in 1..TankMastery.MAX_LAYER)all.add(TankMastery.id(frame,effect,gate,true))
                for(rank in 1..TankMastery.MAX_RANK)all.add(TankMastery.id(frame,effect,rank))
            }
            for(rank in 1..TankMastery.MAX_RANK)all.add(TankFitting.id(frame,rank))
            for(rank in 1..Techniques.MAX_RANK)all.add(Techniques.rankId(frame,rank))
        }
        all.add(Techniques.modeId(1));all.add(Techniques.modeId(2))
        changed+=all.size-expansions.size
        expansions=all
        for(frame in TankEvolution.entries){
            changed+=prestigeLimit(frame)-level(frame)
            framePrestige[frame.ordinal]=prestigeLimit(frame)
            changed+=completeTankLevels(frame)
            for (ability in TankAbilityRoster.forClass(frame)) {
                val choice = ability.choice
                if (!abilityUnlocked(frame,choice)) {
                    campaign.unlockAbility(frame,choice)
                    changed++
                }
            }
        }
        for(link in OrganicResearch.bridges)if(buyBridge(link.id))changed++
        return changed
    }
    /** Newest first, at most [MAX_RUNS]. */
    val runs = ArrayList<RunEntry>()
    val totals = Totals()
    // Keep the serialized research balance and legacy accessor for compatibility.
    var researchCores=0; private set
    internal var infiniteGold=false;private set
    internal var infiniteGems=false;private set
    fun setTestWallet(gold:Boolean,gems:Boolean){infiniteGold=gold;infiniteGems=gems}
    var purchaseWallet:java.util.UUID?=null
        private set
    private var creditedCoins=0L
    private var creditedGems=0L
    fun openPurchaseWallet():Boolean {
        if(purchaseWallet!=null)return false
        purchaseWallet=java.util.UUID.randomUUID()
        return true
    }
    /** The verifier returns lifetime totals. Duplicate and out-of-order receipts cannot add currency twice. */
    fun applyPurchaseTotals(wallet:java.util.UUID,coins:Long,gems:Long):Boolean{
        if(wallet!=purchaseWallet || coins<0 || gems<0)return false
        val addCoins=(coins-creditedCoins).coerceAtLeast(0)
        val addGems=(gems-creditedGems).coerceAtLeast(0)
        if(addCoins>Int.MAX_VALUE-researchCores || addGems>PassiveExpansion.MAX_GEMS-gemBalance)return false
        researchCores+=addCoins.toInt();gemBalance+=addGems.toInt()
        creditedCoins=maxOf(creditedCoins,coins);creditedGems=maxOf(creditedGems,gems)
        return true
    }
    /** The old verifier stored lifetime paid totals, but tracked spending in a combined wallet. */
    internal fun preBetaPurchaseLedger() = Ledger().also { next ->
        next.purchaseWallet = purchaseWallet
        next.creditedCoins = creditedCoins
        next.creditedGems = creditedGems
        next.researchCores = minOf(researchCores.toLong(), creditedCoins).toInt()
        next.gemBalance = minOf(gemBalance.toLong(), creditedGems).toInt()
        next.arsenalInventory = dev.david.tessel.core.equipment.ArsenalInventory()
    }

    val gold get()=if(infiniteGold)Int.MAX_VALUE else researchCores
    var cosmeticOwned=GarageCatalog.defaultMask; private set
    var garageMigrated=false; private set
    var lastDailyDay=-1L; private set
    var dailyIndex=0; private set
    private var accountXpAtReset = 0L
    val accountXp get() = (dev.david.tessel.core.content.AccountProgress.xp(totals) - accountXpAtReset).coerceAtLeast(0)
    var researchSkills=0L; private set
    var researchStage=0; private set
    private var gemBalance=0
    val gems get()=if(infiniteGems)Int.MAX_VALUE else gemBalance
    var expansions:Set<String> = emptySet(); private set
    var discoveredTanks=1L;private set
    var discoveredCards=0L;private set
    var discoveredPerks=0;private set
    private val repeatRanks=IntArray(GeneralTrack.entries.size)
    private val repeatGates=IntArray(GeneralTrack.entries.size)
    var tankCore = false
        private set
    var generalPrestige = 0
        private set
    private var bridgeMask = 0L
    private val framePrestige = IntArray(STORED_FRAMES)
    private val usedTankUpgrades = IntArray(STORED_FRAMES)
    private val carryRanks = IntArray(GeneralTrack.entries.size)
    private val carryGates = IntArray(GeneralTrack.entries.size)
    // A v6 paid mastery remains an entitlement even during a subsequent reset.
    private val veteran = IntArray(STORED_FRAMES * TankMastery.effects.size)
    private val veteranGates = IntArray(veteran.size)
    private fun lane(f: TankEvolution, e: ExpansionEffect) = f.ordinal * TankMastery.effects.size + TankMastery.effects.indexOf(e)
    fun veteranRank(f: TankEvolution, e: ExpansionEffect) = veteran[lane(f,e)]
    fun veteranGate(f: TankEvolution, e: ExpansionEffect) = veteranGates[lane(f,e)]
    fun carried(t: GeneralTrack) = carryRanks[t.ordinal]
    fun carriedGates(t:GeneralTrack)=carryGates[t.ordinal]
    fun level(frame: TankEvolution?) = frame?.let { framePrestige[it.ordinal] } ?: generalPrestige
    fun tankRings(frame:TankEvolution)=(1+level(frame)).coerceAtMost(TankMastery.RINGS)
    private fun lifetimeTankLevels(frame:TankEvolution)=
        level(frame)*CampaignBook.levels.lastIndex+CampaignBook.level(campaign.experience(frame))-1
    fun mobilityFromPlay(frame:TankEvolution)=lifetimeTankLevels(frame)/B.Organic.levelsPerMobilityCount
    fun freeTankUpgrades(frame:TankEvolution)=lifetimeTankLevels(frame)-usedTankUpgrades[frame.ordinal]

    fun tankLevelQuote(frame:TankEvolution):TankLevelQuote? {
        if(!ownsTank(frame))return null
        val xp=campaign.experience(frame)
        val progress=CampaignBook.levelProgress(xp)
        if(progress.full)return null
        return TankLevelQuote(frame,level(frame),xp,progress.remaining*B.Playtest.Xp.gemsPerMissingXp)
    }

    fun buyTankLevel(quote:TankLevelQuote):Boolean {
        if(tankLevelQuote(quote.frame)!=quote || !canSpendAccount(DepotCurrency.GEMS, quote.gems))return false
        if(!campaign.finishLevel(quote.frame))return false
        return spendAccount(gems = quote.gems)
    }

    fun canTrainTankAbility(frame:TankEvolution,id:String)=freeTankUpgrades(frame)>0 && Techniques.rankOf(frame,id)>1 && canBuyTankResearch(frame,id,Int.MAX_VALUE)

    /** Spend one previously earned level on one rank. A missing first rank gate is included. */
    fun trainTankRank(frame:TankEvolution,id:String):Boolean {
        if(!ownsTank(frame) || freeTankUpgrades(frame)<=0)return false
        val mastery=TankMastery.purchase(id)
        val applied=when {
            mastery!=null && !mastery.gate->buyMasteryWithGate(frame,id,free=true)
            TankFitting.number(id,frame)!=null || Techniques.rankOf(frame,id)>1->buyTankResearch(frame,id,free=true)
            else->false
        }
        if(applied)usedTankUpgrades[frame.ordinal]++
        return applied
    }
    fun ownsTank(frame: TankEvolution) = OrganicResearch.root(frame) in expansions
    fun revealsTank(frame: TankEvolution) = ownsTank(frame) || tankCore && researchVisible(frame) &&
        OrganicResearch.parent(frame)?.let(::ownsTank) != false
    fun buyTankCore(): Boolean {
        if (tankCore || !spendAccount(gems = B.Organic.coreGems)) return false
        tankCore = true
        return true
    }
    internal fun ownsBridge(b: OrganicResearch.Bridge) = bridgeMask and (1L shl b.index) != 0L
    internal fun canBuyBridge(b: OrganicResearch.Bridge) = !ownsBridge(b) && ownsTank(b.a) && ownsTank(b.b) &&
        canSpendAccount(DepotCurrency.GEMS, b.gems)
    fun buyBridge(id: String): Boolean {
        val b = OrganicResearch.bridges.firstOrNull { it.id == id } ?: return false
        if (!canBuyBridge(b) || !spendAccount(gems = b.gems)) return false
        bridgeMask = bridgeMask or (1L shl b.index)
        return true
    }
    fun masteryRank(f: TankEvolution, e: ExpansionEffect): Int {
        var lo = 0
        var hi = TankMastery.MAX_RANK
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (TankMastery.id(f,e,mid) in expansions) lo = mid else hi = mid - 1
        }
        return lo
    }
    fun prestigeLimit(f:TankEvolution?) = if(f==null) B.Organic.generalPrestigeCap else B.Organic.prestigeCap
    fun prestigeEligible(f: TankEvolution?): Boolean {
        if (level(f) >= prestigeLimit(f)) return false
        if (f == null) return arsenalInventory==null && coreRemaining==0 && ranksRemaining==0 && gatesRemaining==0
        return ownsTank(f) && CampaignBook.level(campaign.experience(f))==10
    }
    /** Called only by the account's confirmed Home action. The expected level rejects replay. */
    fun prestige(f: TankEvolution?, expected: Int): Boolean {
        if (level(f) != expected || !prestigeEligible(f)) return false
        if (f == null) {
            for (t in GeneralTrack.entries) {
                val excess = (rank(t) - B.Organic.generalCycleLayers * GeneralProgress.PER_LAYER).coerceAtLeast(0)
                carryRanks[t.ordinal] = maxOf(carried(t), excess)
                carryGates[t.ordinal] = maxOf(carriedGates(t),gates(t)-B.Organic.generalCycleLayers)
            }
            repeatRanks.fill(0)
            repeatGates.fill(0)
            generalPrestige++
        } else {
            campaign.resetXp(f)
            framePrestige[f.ordinal]++
        }
        return true
    }
    private fun effectiveRank(t: GeneralTrack) = (rank(t) + carried(t)).coerceAtMost(GeneralProgress.MAX_RANK)
    private fun importVeteran() {
        tankCore = TankEvolution.entries.any(::ownsTank)
        for (id in expansions) {
            val m = TankMastery.purchase(id) ?: continue
            val values = if (m.gate) veteranGates else veteran
            val index = lane(m.frame,m.effect)
            values[index] = maxOf(values[index],m.number)
        }
    }
    val runGates get() = dev.david.tessel.core.content.RunLayers.pack { track ->
        if (generalPrestige > 0) B.Organic.generalCycleLayers else gates(track)
    }
    fun rank(track:GeneralTrack)=repeatRanks[track.ordinal]
    fun gates(track:GeneralTrack)=repeatGates[track.ordinal]
    private fun abilityLevel(f:TankEvolution)=if(level(f)>0)10 else CampaignBook.level(campaign.experience(f))
    private fun legacyAbilityUnlocked(f: TankEvolution, choice: Int): Boolean {
        val mission = Techniques.abilityMissions.getOrNull(choice) ?: return false
        if (!ownsTank(f)) return false
        if (choice == 0 || campaign.ownsAbility(f, choice)) return true
        val clears = campaign.stagesWith(f)
        if (mission.completed(clears)) return true
        // Honor old level and flight-stage unlocks without changing existing save data.
        val tankLevel = abilityLevel(f)
        val flightGoal = clears >= Techniques.taskStages[choice]
        val freeLevel = tankLevel >= Techniques.unlockLevels[choice]
        return if (choice == 3) freeLevel && flightGoal
            else freeLevel || tankLevel >= Techniques.earlyLevels[choice] && flightGoal
    }
    private fun migrateAbilityUnlocks() {
        for (frame in TankEvolution.entries) {
            if (!ownsTank(frame)) continue
            for (ability in TankAbilityRoster.forClass(frame)) {
                if (legacyAbilityUnlocked(frame, ability.choice)) campaign.unlockAbility(frame, ability.choice)
            }
        }
    }

    fun abilityUnlocked(f: TankEvolution, choice: Int): Boolean =
        TankAbilityRoster.get(f, choice) != null && ownsTank(f) && campaign.ownsAbility(f, choice)

    fun canBuyAbility(f: TankEvolution, choice: Int): Boolean {
        val ability = TankAbilityRoster.get(f, choice) ?: return false
        return ownsTank(f) && !campaign.ownsAbility(f, choice) && !infiniteGems &&
            canSpendAccount(DepotCurrency.GEMS, ability.gems)
    }

    fun buyAbility(f: TankEvolution, choice: Int): Boolean {
        val ability = TankAbilityRoster.get(f, choice) ?: return false
        if (!canBuyAbility(f, choice) || !spendAccount(gems = ability.gems)) return false
        campaign.unlockAbility(f, choice)
        return true
    }

    /** Difference after applying the same scoped cap and diminishing returns as combat. */
    fun classLevelMovementBonus(f: TankEvolution): Float {
        if (mobilityFromPlay(f) == 0 || !ownsTank(f)) return 0f
        val effect = ExpansionEffect.MOBILITY
        return equippedProfile(emptyMap(), includeGeneralResearch = false).factor(f, effect) -
            equippedProfile(emptyMap(), includeGeneralResearch = false, includeClassExperience = false).factor(f, effect)
    }
    val expansionProfile get() = equippedProfile(emptyMap())
    fun equippedProfile(
        loadouts: Map<TankEvolution, TankLoadout>, includeGeneralResearch: Boolean = true,
        includeClassExperience: Boolean = true,
    ): ExpansionProfile {
        val owned = if (includeGeneralResearch) expansions else expansions.filterNotTo(mutableSetOf()) {
            PassiveExpansion.node(it)?.sector == PassiveExpansion.UNIVERSAL
        }
        return ExpansionProfile.fromOwned(owned,GeneralTrack.entries.map {
        if (includeGeneralResearch) effectiveRank(it) + OrganicResearch.prestigeCounts(generalPrestige) else 0
    },critTraining=if (!includeGeneralResearch) 0 else (generalPrestige*B.Organic.critPointsPerPrestige + GeneralTrack.entries.sumOf { if(it.effect==null) 0 else effectiveRank(it).coerceAtMost(cycleRanks) } * B.Organic.critPointsPerCycle / (cycleRanks*GeneralProgress.LEGACY_TRACKS)).coerceAtMost(95),abilityEnabled={ f ->
            val kit = loadouts[f] ?: TankLoadout.DEFAULT
            kit.equipped(TankLoadout.ABILITY) && abilityUnlocked(f, kit.ability)
        },
        prestigePower={f->OrganicResearch.prestigeCounts(level(f))}, alternate={f->loadouts[f]?.modeIndex(f)==1},
        loadFlags={f->
            val kit=loadouts[f] ?: TankLoadout.DEFAULT
            (if(kit.ability!=0 && abilityUnlocked(f,kit.ability))kit.ability else 0) or
                (if(kit.modeIndex(f)==2)8 else 0) or
                (if(f.drones) kit.droneMode.coerceIn(0,2) shl 4 else 0)
        }) { frame, effect ->
        val bridge = OrganicResearch.bridges.sumOf { if (it.effect == effect && it.applies(frame) && ownsBridge(it)) it.counts else 0 }
        val old = if (effect in TankMastery.effects) (veteranRank(frame,effect) - masteryRank(frame,effect)).coerceAtLeast(0) else 0
        old + bridge.coerceAtMost(B.Organic.bridgeStackCap) + when(effect){
            ExpansionEffect.MOBILITY -> if (includeClassExperience) mobilityFromPlay(frame) else 0
            else -> 0
        }
    }
    }
    private fun recordedTank(f:TankEvolution)=discoveredTanks and (1L shl f.ordinal)!=0L || ownsTank(f)
    fun knowsTank(f:TankEvolution):Boolean = recordedTank(f) || TankEvolution.entries.any { child ->
        if(!recordedTank(child))false else {
            var parent=child.parent
            while(parent>=0 && parent!=f.ordinal)parent=TankEvolution.entries[parent].parent
            parent==f.ordinal
        }
    }
    fun researchVisible(frame:TankEvolution) = frame == TankEvolution.BASIC || frame.tier == 1 || frame.secret || knowsTank(frame) ||
        (!frame.secret && TankEvolution.entries.getOrNull(frame.parent)?.let(::ownsTank)==true)
    fun knowsCard(id:Int)=id in 0 until Upgrades.count&&discoveredCards and (1L shl id)!=0L
    fun knowsPerk(id:Int)=id in 0 until dev.david.tessel.core.content.Perks.count&&discoveredPerks and (1 shl id)!=0
    private fun scaled(price:Int,percent:Int)=((price.toLong()*percent+99)/100).toInt()
    fun layerPrice(layer:Int)=scaled(GeneralProgress.gemPrice(layer,effectiveRank(GeneralTrack.REFRESH)),B.Organic.generalGemPercent)
    fun repeatPrice(rank:Int)=scaled(GeneralProgress.goldPrice(rank,effectiveRank(GeneralTrack.TRADE)),B.Organic.generalGoldPercent)
    fun canBuyLayer(t:GeneralTrack)=arsenalInventory==null&&gates(t)<B.Organic.generalCycleLayers&&GeneralProgress.canGate(researchSkills,t,rank(t),gates(t),Int.MAX_VALUE,effectiveRank(GeneralTrack.REFRESH))&&canSpendAccount(DepotCurrency.GEMS, layerPrice(gates(t)))
    fun canBuyRepeat(t:GeneralTrack)=arsenalInventory==null&&rank(t)<B.Organic.generalCycleLayers*GeneralProgress.PER_LAYER&&GeneralProgress.canRank(rank(t),gates(t),Int.MAX_VALUE,effectiveRank(GeneralTrack.TRADE))&&canSpendAccount(DepotCurrency.GOLD, repeatPrice(rank(t)))
    fun buyLayer(t:GeneralTrack):Boolean{
        if(!canBuyLayer(t) || !spendAccount(gems = layerPrice(gates(t))))return false
        repeatGates[t.ordinal]++;return true
    }
    fun buyRepeat(t:GeneralTrack):Boolean{
        if(!canBuyRepeat(t) || !spendAccount(gold = repeatPrice(rank(t))))return false
        repeatRanks[t.ordinal]++;return true
    }
    fun tankResearchPrice(id:String):Int?=TankFitting.frame(id)?.let{TankFitting.price(it,TankFitting.number(id,it)!!)}?:Techniques.purchase(id)?.price?:TankMastery.purchase(id)?.let{if(it.gate&&it.number==1)B.Organic.firstMasteryGateGems else it.price}?:PassiveExpansion.node(id)?.price?.let{it*B.Permanent.Research.gatewayMultiplier}
    /** One explicit transaction for the frame gateway and any missing family
     * prerequisite. Existing family/root purchases are never charged twice.
     * Research unlocks do not change the campaign's evolution rules. */
    fun tankRootPrice(frame:TankEvolution):Int{
        val root=PassiveExpansion.root(PassiveExpansion.frameId(frame))
        if(root in expansions || trainedUnlock(frame))return 0
        return B.Organic.rootGems
    }
    private fun trainedUnlock(frame:TankEvolution)=CampaignBook.level(campaign.experience(frame))>=2
    fun tankCheckoutPrice(frame:TankEvolution)=tankRootPrice(frame)+if(tankCore || trainedUnlock(frame))0 else B.Organic.coreGems
    fun canCheckoutTank(frame:TankEvolution):Boolean{
        val family=PassiveExpansion.root(PassiveExpansion.familyId(frame))
        val parent=OrganicResearch.parent(frame)
        val missing=if(family in expansions)1 else 2
        return researchVisible(frame) && !ownsTank(frame) && (parent==null || ownsTank(parent)) &&
            expansions.size<=PassiveExpansion.MAX_OWNED-missing && canSpendAccount(DepotCurrency.GEMS, tankCheckoutPrice(frame))
    }
    fun checkoutTank(frame:TankEvolution):Boolean{
        if(!canCheckoutTank(frame) || !spendAccount(gems = tankCheckoutPrice(frame)))return false
        tankCore=true
        addTankOwnership(frame)
        return true
    }
    fun canUnlockTank(frame:TankEvolution):Boolean{
        val root=PassiveExpansion.root(PassiveExpansion.frameId(frame))
        val family=PassiveExpansion.root(PassiveExpansion.familyId(frame))
        val missing=if(family in expansions)1 else 2
        return tankCore&&revealsTank(frame)&&root !in expansions&&expansions.size<=PassiveExpansion.MAX_OWNED-missing&&canSpendAccount(DepotCurrency.GEMS, tankRootPrice(frame))
    }
    fun unlockTank(frame:TankEvolution):Boolean{
        if(!canUnlockTank(frame) || !spendAccount(gems = tankRootPrice(frame)))return false
        addTankOwnership(frame)
        return true
    }
    private fun addTankOwnership(frame: TankEvolution) {
        val root=PassiveExpansion.root(PassiveExpansion.frameId(frame))
        val family=PassiveExpansion.root(PassiveExpansion.familyId(frame))
        expansions=expansions+family+root
    }
    fun canBuyTankResearch(frame:TankEvolution,id:String)=canBuyTankResearch(frame,id,gems)
    private fun canBuyTankResearch(frame:TankEvolution,id:String,budget:Int):Boolean{
        if(!ownsTank(frame)||id in expansions||expansions.size>=PassiveExpansion.MAX_OWNED)return false
        val fitting=TankFitting.number(id,frame)
        if(fitting!=null)return fitting<=TankMastery.lastRank(tankRings(frame)) && TankFitting.parent(frame,fitting) in expansions && budget>=TankFitting.price(frame,fitting)
        val mastery=TankMastery.purchase(id)
        if(mastery!=null && (if(mastery.gate)(mastery.layer-1)*TankMastery.PER_LAYER+1 else mastery.number)>TankMastery.lastRank(tankRings(frame)))return false
        val node=PassiveExpansion.node(id);val tech=Techniques.purchase(id)
        val sector=node?.sector?:tech?.sector?:return false
        if(sector!=PassiveExpansion.familyId(frame)&&sector!=PassiveExpansion.frameId(frame))return false
        val parent=if(node!=null)PassiveExpansion.parent(node) else tech?.parent
        if(node != null && TankMastery.purchase(id) == null && (node.path.isEmpty() || node.depth > B.Organic.legacyPurchaseDepth)) return false
        if(tech!=null && id==Techniques.rankId(frame,1))return false
        val connected=parent==null||parent==PassiveExpansion.root(0)||parent in expansions||tech?.let{Techniques.hasParent(it,expansions)}==true
        return connected&&budget>=(tankResearchPrice(id)?:Int.MAX_VALUE)
    }
    fun masteryPrice(frame:TankEvolution,id:String):Int? {
        val rank=TankMastery.purchase(id) ?: return null
        if(rank.frame!=frame || rank.gate || id in expansions)return null
        val gate=TankMastery.purchase(rank.parent)
        val missing=gate?.takeIf{it.gate && it.id !in expansions}
        return (tankResearchPrice(id) ?: return null) + (missing?.let{tankResearchPrice(it.id)} ?: 0)
    }
    /** Apply affordable ranks to the lowest lanes first. Every step uses normal purchase rules. */
    internal fun upgradeTankStats(frame:TankEvolution):TankBulkResult {
        val startingGems=gems
        val startingFree=freeTankUpgrades(frame)
        val cap=TankMastery.lastRank(tankRings(frame))
        var purchased=0
        if(ownsTank(frame))while(true){
            val ranks=TankMastery.effects.map{masteryRank(frame,it)}+TankFitting.rank(frame,expansions)
            val changed=ranks.indices.sortedBy{ranks[it]}.any{lane->
                if(ranks[lane]>=cap)return@any false
                val effect=TankMastery.effects.getOrNull(lane)
                val id=if(effect==null)TankFitting.id(frame,ranks[lane]+1) else TankMastery.id(frame,effect,ranks[lane]+1)
                when {
                    freeTankUpgrades(frame)>0 && trainTankRank(frame,id)->true
                    effect==null->buyTankResearch(frame,id)
                    else->buyMasteryWithGate(frame,id)
                }
            }
            if(!changed)break
            purchased++
        }
        return TankBulkResult(frame,purchased,startingFree-freeTankUpgrades(frame),startingGems-gems)
    }
    fun buyMasteryWithGate(frame:TankEvolution,id:String)=buyMasteryWithGate(frame,id,free=false)
    private fun buyMasteryWithGate(frame:TankEvolution,id:String,free:Boolean):Boolean {
        val cost=masteryPrice(frame,id) ?: return false
        val budget=if(free)Int.MAX_VALUE else gems
        if(budget<cost)return false
        if(canBuyTankResearch(frame,id,budget))return buyTankResearch(frame,id,free)
        val gate=TankMastery.purchase(TankMastery.purchase(id)!!.parent) ?: return false
        if(!gate.gate || !canBuyTankResearch(frame,gate.id,budget) || expansions.size+2>PassiveExpansion.MAX_OWNED)return false
        // Both belong to the same ring and the gate is this rank's direct parent.
        if(!free && !spendAccount(gems = cost))return false
        expansions=expansions+gate.id+id
        return true
    }
    fun buyTankResearch(frame:TankEvolution,id:String)=buyTankResearch(frame,id,free=false)
    private fun buyTankResearch(frame:TankEvolution,id:String,free:Boolean):Boolean{
        if(!canBuyTankResearch(frame,id,if(free)Int.MAX_VALUE else gems))return false
        if(!free && !spendAccount(gems = tankResearchPrice(id) ?: return false))return false
        expansions=expansions+id
        return true
    }
    /** Explicit local debug test entitlement; caller also checks developer mode. */
    fun grantTestCurrency(gold:Int,gem:Int){
        researchCores=(researchCores.toLong()+gold.coerceIn(0,1_000_000)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        gemBalance=(gemBalance.toLong()+gem.coerceIn(0,100_000)).coerceAtMost(PassiveExpansion.MAX_GEMS.toLong()).toInt()
    }

    /** Merge legacy available garage credits into gold once. Ownership is now ledger-authoritative. */
    fun migrateGarage(oldMask:Int):Boolean {
        if(garageMigrated)return false
        val valid=GarageCatalog.items.fold(GarageCatalog.defaultMask){m,item->if(GarageCatalog.owned(oldMask,item.id))m or (1 shl item.id) else m}
        cosmeticOwned=valid
        researchCores=(researchCores.toLong()+GarageCatalog.balance(totals,valid)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        garageMigrated=true
        return true
    }
    fun ownsCosmetic(id:Int)=GarageCatalog.owned(cosmeticOwned,id)
    fun checkout(q:WorkshopQuote,actualWindow:Long):Boolean{
        if(arsenalInventory!=null || Workshop.owned(this,q.id))return false
        val expected = if(q.window==null) Workshop.quote(q.id) else {
            if(actualWindow!=campaign.window || q.window!=actualWindow)return false
            Workshop.offers(this,actualWindow).firstOrNull { it.id==q.id }
        }
        if(q!=expected || q.id<Workshop.FIRST && !garageMigrated)return false
        if (!spendAccount(q.currency, q.price)) return false
        if(q.id<Workshop.FIRST)cosmeticOwned=cosmeticOwned or (1 shl q.id)
        else campaign.ownEffect(q.id-Workshop.FIRST)
        return true
    }
    fun buyCosmetic(id:Int):Boolean {
        if(id>=Workshop.FIRST)return false
        val quote=Workshop.quote(id)?:return false
        return checkout(quote,0)
    }
    fun canClaimDaily(day:Long)=canEarnAccountRewards&&day>=0&&day>lastDailyDay
    /** Local test entitlement, not an authenticated time source. Release callers must be gated. */
    fun claimDaily(day:Long):Boolean {
        if(!canClaimDaily(day))return false
        val reward=DepotCatalog.daily[dailyIndex]
        if(reward.gems>PassiveExpansion.MAX_GEMS-gemBalance||reward.gold>Int.MAX_VALUE-researchCores)return false
        researchCores+=reward.gold;gemBalance+=reward.gems
        lastDailyDay=day;dailyIndex=(dailyIndex+1)%DepotCatalog.daily.size
        return true
    }
    /** Erasing run history must not silently erase previously purchased cosmetics or reopen a daily claim. */
    fun clearedHistory()=copy(includeHistory=false).also { it.accountXpAtReset = -accountXp }
    fun canBuyExpansion(id:String):Boolean{
        val old = PassiveExpansion.node(id)
        if (old != null && (old.depth > B.Organic.legacyPurchaseDepth || old.sector >= PassiveExpansion.FRAME_BASE)) return false
        if (Techniques.purchase(id) != null) return false
        if(id==PassiveExpansion.root(0)&&id !in expansions&&!dev.david.tessel.core.content.ResearchProgress.edgeReached(researchSkills))return false
        return if(Techniques.purchase(id)!=null)Techniques.canBuy(id,expansions,gems,researchSkills!=0L)
        else PassiveExpansion.canBuy(id,expansions,gems,researchSkills!=0L)
    }
    fun buyExpansion(id:String):Boolean{
        if(!canBuyExpansion(id))return false
        val price=if(Techniques.purchase(id)!=null){
            if(!Techniques.canBuy(id,expansions,gems,researchSkills!=0L))return false
            Techniques.purchase(id)!!.price
        }else{
            if(!PassiveExpansion.canBuy(id,expansions,gems,researchSkills!=0L))return false
            PassiveExpansion.node(id)?.price?:return false
        }
        if(!spendAccount(gems = price))return false
        expansions=expansions+id
        return true
    }
    private val starterMask get()=SkillSector.entries.fold(0L){mask,s->mask or SkillGraph.bit(s.ordinal*9)}
    val passiveCoreOwned get()=researchSkills and starterMask==starterMask
    val passiveCorePrice get()=(B.Organic.coreGems*java.lang.Long.bitCount(starterMask and researchSkills.inv())+SkillSector.entries.size-1)/SkillSector.entries.size
    val passiveStage get()=if(passiveCoreOwned)50 else researchStage
    fun unlockPassiveCore():Boolean {
        val price=passiveCorePrice
        if(arsenalInventory!=null || passiveCoreOwned || !spendAccount(gems = price))return false
        researchSkills=researchSkills or starterMask
        return true
    }
    fun buyResearch(id:Int):Boolean {
        val rp=dev.david.tessel.core.content.ResearchProgress
        if(arsenalInventory!=null || !rp.canBuy(researchSkills,id,passiveStage,gold))return false
        if(!spendAccount(gold = rp.price(researchSkills,id)))return false
        researchSkills=researchSkills or dev.david.tessel.core.content.SkillGraph.bit(id)
        return true
    }
    // A verified, bounded session lease. Re-opening the app requires a fresh Play check.
    internal var premiumDeadline:Long?=null
    fun premiumActive()=premiumDeadline?.let{it-System.nanoTime()>0L}==true
    internal fun applyPremium(wallet:java.util.UUID,seconds:Int):Boolean{
        if(wallet!=purchaseWallet || seconds !in 0..3600)return false
        premiumDeadline=if(seconds>0)System.nanoTime()+seconds*1_000_000_000L else null
        if(seconds>0){
            // Two permanent welcome liveries: Dusk Scout Darts and Dusk Nova Spokes.
            campaign.ownEffect(420);campaign.ownEffect(439)
        }
        return true
    }
    fun campaignGold(e:RunEntry):Int {
        val base=dev.david.tessel.core.content.ResearchProgress.reward(e.stage,e.bosses,e.won,e.left)
        val factor=B.Economy.DifficultyRewards[e.difficulty.ordinal].accountMultiplier /
            B.Economy.DifficultyRewards[Difficulty.NORMAL.ordinal].accountMultiplier
        val amount=kotlin.math.round(base*factor*e.teamRewardPercent/100.0).toInt()
        val gold=GeneralProgress.reward(amount,effectiveRank(GeneralTrack.FORTUNE))
        return if(premiumActive())(gold.toLong()*2).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() else gold
    }

    fun campaignGems(e:RunEntry):Int {
        if (e.left) return 0
        val perGem = if (e.players > 1) B.Economy.BossGems.coopBossesPerGem else B.Economy.BossGems.soloBossesPerGem
        val bosses = e.bosses.coerceIn(0,B.Economy.AccountGold.bossLimit)
        return bosses/perGem + PassiveExpansion.reward(e.difficulty,e.stage,e.won,false)
    }

    private fun awardResearch(e:RunEntry){
        if(e.left)return
        val rp=dev.david.tessel.core.content.ResearchProgress
        researchCores=(researchCores.toLong()+campaignGold(e)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        researchStage=maxOf(researchStage,rp.cleared(e.stage,e.won))
    }
    val best = arrayOfNulls<Best>(Difficulty.entries.size)

    // The logbook, indexed by enemy type.
    val seen = BooleanArray(Bestiary.size)
    val firstStage = IntArray(Bestiary.size)
    val defeated = IntArray(Bestiary.size)
    val killedYou = IntArray(Bestiary.size)

    fun bestOn(difficulty: Difficulty) = best[difficulty.ordinal]

    /** The best solo score on any difficulty, or null before the first run. */
    fun bestOverall(): Best? {
        var top: Best? = null
        for (b in best) if (b != null && (top == null || b.score > top.score)) top = b
        return top
    }

    /** Counts a finished PvP match. It is not a run: no score, no logbook entry. */
    fun recordDuel(won: Boolean) {
        totals.pvpPlayed++
        if (won) totals.pvpWins++
    }

    /** Adds a finished run. True when it is the best solo score on its difficulty so far. */
    fun record(e: RunEntry): Boolean {
        runs.add(0, e)
        while (runs.size > MAX_RUNS) runs.removeAt(runs.size - 1)
        totals.add(e)
        awardResearch(e)
        gemBalance=(gemBalance+campaignGems(e)).coerceAtMost(PassiveExpansion.MAX_GEMS)
        if (e.players > 1 || e.left) return false
        val old = best[e.difficulty.ordinal]
        if (old != null && old.score >= e.score) return false
        best[e.difficulty.ordinal] = Best(e.score, e.stage, e.seconds)
        return true
    }

    /** Folds what a run met and beat into the logbook. */
    fun merge(t: Tally) {
        for(frame in TankEvolution.entries){
            if(t.playedTankMask and (1L shl frame.ordinal)==0L || ownsTank(frame))continue
            val family=PassiveExpansion.root(PassiveExpansion.familyId(frame))
            val root=PassiveExpansion.root(PassiveExpansion.frameId(frame))
            val required=if(family in expansions)1 else 2
            if(expansions.size<=PassiveExpansion.MAX_OWNED-required){
                tankCore=true
                expansions=expansions+family+root
            }
        }
        discoveredTanks=discoveredTanks or t.tankMask;discoveredCards=discoveredCards or t.cardMask;discoveredPerks=discoveredPerks or t.perkMask
        for (type in 0 until Bestiary.size) {
            if (t.seen[type]) {
                if (!seen[type] || firstStage[type]==0 || t.firstStage[type] < firstStage[type]) firstStage[type] = t.firstStage[type]
                seen[type] = true
            }
            defeated[type] += t.defeated[type]
            killedYou[type] += t.killedYou[type]
        }
    }

    fun copy(includeHistory:Boolean=true): Ledger {
        val c = Ledger()
        c.premiumDeadline=premiumDeadline
        c.campaign=campaign.copy()
        c.purchaseWallet=purchaseWallet;c.creditedCoins=creditedCoins;c.creditedGems=creditedGems
        usedTankUpgrades.copyInto(c.usedTankUpgrades)
        if(includeHistory)c.runs.addAll(runs)
        c.arsenalInventory=arsenalInventory
        c.researchCores=researchCores;c.researchSkills=researchSkills;c.researchStage=researchStage
        c.tankCore=tankCore;c.generalPrestige=generalPrestige;c.bridgeMask=bridgeMask
        carryGates.copyInto(c.carryGates);carryRanks.copyInto(c.carryRanks);framePrestige.copyInto(c.framePrestige)
        veteran.copyInto(c.veteran);veteranGates.copyInto(c.veteranGates)
        c.gemBalance=gemBalance;c.expansions=expansions.toSet();c.setTestWallet(infiniteGold,infiniteGems)
        c.discoveredTanks=discoveredTanks;c.discoveredCards=discoveredCards;c.discoveredPerks=discoveredPerks
        repeatRanks.copyInto(c.repeatRanks);repeatGates.copyInto(c.repeatGates)
        c.cosmeticOwned=cosmeticOwned;c.garageMigrated=garageMigrated;c.lastDailyDay=lastDailyDay;c.dailyIndex=dailyIndex
        if(!includeHistory)return c
        c.accountXpAtReset = accountXpAtReset
        c.totals.also { t ->
            val o = totals
            t.runs = o.runs; t.seconds = o.seconds; t.kills = o.kills; t.damage = o.damage; t.shots = o.shots
            t.coins = o.coins; t.hitsTaken = o.hitsTaken; t.downed = o.downed; t.revives = o.revives
            t.upgrades = o.upgrades; t.bosses = o.bosses; t.deepest = o.deepest
            t.pvpPlayed = o.pvpPlayed; t.pvpWins = o.pvpWins; t.completed = o.completed
        }
        best.copyInto(c.best)
        seen.copyInto(c.seen)
        firstStage.copyInto(c.firstStage)
        defeated.copyInto(c.defeated)
        killedYou.copyInto(c.killedYou)
        return c
    }

    fun write(): ByteArray {
        val legacy = writeLegacy()
        if (legacy.size > MAX_LEGACY_BYTES) throw java.io.IOException("Account data exceeds $MAX_LEGACY_BYTES bytes")
        val inventory = arsenalInventory ?: return legacy
        val equipment = dev.david.tessel.core.equipment.ArsenalFile.encode(inventory)
        return ByteBuffer.allocate(8+legacy.size+equipment.size)
            .putInt(ARSENAL_ENVELOPE).putInt(legacy.size).put(legacy).put(equipment).array()
    }

    private fun writeLegacy(): ByteArray {
        val hasBaseline = accountXpAtReset != 0L || campaign.hasEditions
        val hasAbility=hasBaseline || campaign.hasAbilityProgress || TankEvolution.entries.any(::ownsTank)
        val hasCollection=campaign.hasCollection || hasAbility
        val hasTraining=hasCollection || purchaseWallet!=null || usedTankUpgrades.any{it>0}
        val buf = ByteBuffer.allocate(8 + CampaignBook.EDITION_BYTES + CampaignBook.FRAMES*2 + 65 + STORED_FRAMES + CampaignBook.BYTES + V7_EXTRA + 352 + (GeneralTrack.entries.size-GeneralProgress.LEGACY_TRACKS)*8 + Bestiary.size * 16 + runs.size * RUN_BYTES + expansions.sumOf{1+it.length}).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('T'.code.toByte())
        buf.put('L'.code.toByte())
        buf.put((if(campaign.hasEditions) FORMAT else if(accountXpAtReset < 0L) 15 else if(hasBaseline) 14 else if(hasAbility)13 else if(hasCollection)12 else if(purchaseWallet!=null)11 else if(hasTraining)10 else 9).toByte())
        val t = totals
        for (v in intArrayOf(t.runs, t.seconds, t.kills, t.damage, t.shots, t.coins, t.hitsTaken, t.downed, t.revives, t.upgrades, t.bosses, t.deepest)) {
            buf.putInt(v)
        }
        buf.put(Difficulty.entries.size.toByte())
        for (b in best) {
            buf.put((if (b == null) 0 else 1).toByte())
            buf.putInt(b?.score ?: 0)
            buf.putShort((b?.stage ?: 0).toShort())
            buf.putInt(b?.seconds ?: 0)
        }
        buf.put(Bestiary.size.toByte())
        for (i in 0 until Bestiary.size) {
            buf.put((if (seen[i]) 1 else 0).toByte())
            buf.putShort(firstStage[i].toShort())
            buf.putInt(defeated[i])
            buf.putInt(killedYou[i])
        }
        buf.putShort(runs.size.toShort())
        for (e in runs) {
            buf.putLong(e.endedAt)
            buf.put(e.difficulty.ordinal.toByte())
            buf.putShort(e.stage.toShort())
            buf.putInt(e.seconds)
            buf.putInt(e.score)
            buf.putInt(e.kills)
            buf.putInt(e.coins)
            buf.putShort(e.bosses.toShort())
            buf.put(e.players.toByte())
            buf.put(e.killedBy.toByte())
            buf.put((if (e.left) 1 else 0).toByte())
            buf.putInt(e.damage)
            buf.putInt(e.shots)
            buf.putInt(e.hitsTaken)
            buf.putShort(e.downed.toShort())
            buf.putShort(e.revives.toShort())
            buf.putShort(e.upgrades.toShort())
        }
        // Added after the first release: older files simply end before this.
        buf.putInt(t.pvpPlayed)
        buf.putInt(t.pvpWins)
        buf.putInt(t.completed)
        for (e in runs) buf.put((if (e.won) 1 else 0).toByte())
        buf.putInt(researchCores);buf.putLong(researchSkills);buf.putInt(researchStage)
        buf.putInt(gemBalance);buf.putShort(expansions.size.toShort())
        for(id in expansions){val bytes=id.encodeToByteArray();buf.put(bytes.size.toByte());buf.put(bytes)}
        buf.putInt(cosmeticOwned);buf.put(if(garageMigrated)1.toByte() else 0.toByte());buf.putLong(lastDailyDay);buf.putInt(dailyIndex)
        buf.putLong(discoveredTanks);buf.putLong(discoveredCards);buf.putInt(discoveredPerks)
        for(i in repeatRanks.indices){buf.putInt(repeatRanks[i]);buf.putInt(repeatGates[i])}
        buf.put(if (tankCore) 1.toByte() else 0.toByte()).put(generalPrestige.toByte()).putLong(bridgeMask)
        carryRanks.forEach(buf::putInt)
        carryGates.forEach(buf::putInt)
        framePrestige.forEach { buf.put(it.toByte()) }
        veteran.forEach { buf.put(it.toByte()) }
        veteranGates.forEach { buf.put(it.toByte()) }
        campaign.write(buf)
        if(hasTraining)usedTankUpgrades.forEach{buf.put(it.toByte())}
        (purchaseWallet ?: if(hasCollection)java.util.UUID(0,0) else null)?.let{buf.putLong(it.mostSignificantBits).putLong(it.leastSignificantBits).putLong(creditedCoins).putLong(creditedGems)}
        if(hasCollection)campaign.writeCollection(buf)
        if(hasAbility)campaign.writeAbilityProgress(buf)
        if(hasBaseline)buf.putLong(accountXpAtReset)
        if(campaign.hasEditions)campaign.writeEditions(buf)
        val out = ByteArray(buf.position())
        buf.flip()
        buf.get(out)
        return out
    }

    companion object {
        const val FORMAT = 16
        private const val ARSENAL_ENVELOPE = 0x544C4131 // TLA1
        private const val STORED_FRAMES=64
        val V7_EXTRA get() = 10 + GeneralTrack.entries.size * 8 + STORED_FRAMES * (1 + 2 * TankMastery.effects.size)
        const val V5_TAIL = 20 + 4*8
        val V6_TAIL get()=20+GeneralTrack.entries.size*8
        private fun tail(format:Int)=when{format>=10->V6_TAIL+V7_EXTRA+CampaignBook.BYTES+STORED_FRAMES+(if(format>=11)32 else 0)+(if(format>=12)33 else 0)+(if(format>=13)CampaignBook.FRAMES*2 else 0)+(if(format>=14)8 else 0)+(if(format>=16)CampaignBook.EDITION_BYTES else 0);format==9->V6_TAIL+V7_EXTRA+CampaignBook.BYTES;format==8->V6_TAIL+V7_EXTRA+CampaignBook.V8_BYTES;format>=7->V6_TAIL+V7_EXTRA;format>=6->V6_TAIL;format>=5->V5_TAIL;else->0}
        const val MAX_RUNS = 200
        // Room for MAX_OWNED deep research IDs, bounded run history and the Arsenal envelope.
        private const val MAX_LEGACY_BYTES = 4 * 1024 * 1024
        const val MAX_FILE_BYTES = 8 + MAX_LEGACY_BYTES + dev.david.tessel.core.equipment.ArsenalFile.MAX_FILE_BYTES

        /** Room for one entry in [write]. */
        private const val RUN_BYTES = 56

        /** Null when [bytes] are not a ledger this version can read. */
        fun read(bytes: ByteArray): Ledger? {
            if (bytes.size > MAX_FILE_BYTES) return null
            val envelope = ByteBuffer.wrap(bytes)
            if (bytes.size >= 11 && envelope.int == ARSENAL_ENVELOPE) {
                val legacySize = envelope.int
                if (legacySize > MAX_LEGACY_BYTES || legacySize !in 3 until envelope.remaining() || bytes[10].toInt() !in 1..FORMAT) return null
                val legacy = ByteArray(legacySize).also { envelope.get(it) }
                if (envelope.remaining() > dev.david.tessel.core.equipment.ArsenalFile.MAX_FILE_BYTES) return null
                val equipment = ByteArray(envelope.remaining()).also { envelope.get(it) }
                val inventory = dev.david.tessel.core.equipment.ArsenalFile.decode(equipment) ?: return null
                return read(legacy)?.also { it.arsenalInventory = inventory }
            }
            if (bytes.size > MAX_LEGACY_BYTES) return null
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return try {
                if (buf.get() != 'T'.code.toByte() || buf.get() != 'L'.code.toByte()) return null
                val format=buf.get().toInt();if(format !in 1..FORMAT)return null
                val l = Ledger()
                val t = l.totals
                t.runs = buf.int; t.seconds = buf.int; t.kills = buf.int; t.damage = buf.int; t.shots = buf.int
                t.coins = buf.int; t.hitsTaken = buf.int; t.downed = buf.int; t.revives = buf.int
                t.upgrades = buf.int; t.bosses = buf.int; t.deepest = buf.int
                val difficulties = buf.get().toInt()
                for (d in 0 until difficulties) {
                    val has = buf.get().toInt() != 0
                    val score = buf.int
                    val stage = buf.short.toInt()
                    val seconds = buf.int
                    if (has && d < l.best.size) l.best[d] = Best(score, stage, seconds)
                }
                val kinds = buf.get().toInt() and 0xFF
                for (i in 0 until kinds) {
                    val s = buf.get().toInt() != 0
                    val first = buf.short.toInt()
                    val d = buf.int
                    val k = buf.int
                    // A version with more or fewer kinds of enemy keeps the ones both know.
                    if (i < Bestiary.size) {
                        l.seen[i] = s
                        l.firstStage[i] = first
                        l.defeated[i] = d
                        l.killedYou[i] = k
                    }
                }
                val n = buf.short.toInt()
                require(n in 0..MAX_RUNS)
                for (i in 0 until n) {
                    val endedAt = buf.long
                    val difficulty = Difficulty.entries.getOrNull(buf.get().toInt()) ?: return null
                    val stage = buf.short.toInt()
                    val seconds = buf.int
                    val score = buf.int
                    val kills = buf.int
                    val coins = buf.int
                    val bosses = buf.short.toInt()
                    val players = buf.get().toInt()
                    val killedBy = buf.get().toInt()
                    val left = buf.get().toInt() != 0
                    val damage = buf.int
                    val shots = buf.int
                    val hits = buf.int
                    val downed = buf.short.toInt()
                    val revives = buf.short.toInt()
                    val upgrades = buf.short.toInt()
                    l.runs.add(RunEntry(endedAt, difficulty, stage, seconds, score, kills, coins, bosses, players, killedBy, left, damage, shots, hits, downed, revives, upgrades))
                }
                if (buf.remaining() >= 8) {
                    t.pvpPlayed = buf.int
                    t.pvpWins = buf.int
                }
                // Added with the final boss: how many runs were won, and which.
                if (buf.remaining() >= 4 + l.runs.size) {
                    t.completed = buf.int
                    for (k in l.runs.indices) {
                        if (buf.get().toInt() == 0) continue
                        val r = l.runs[k]
                        l.runs[k] = RunEntry(
                            r.endedAt, r.difficulty, r.stage, r.seconds, r.score, r.kills, r.coins, r.bosses, r.players, r.killedBy,
                            r.left, r.damage, r.shots, r.hitsTaken, r.downed, r.revives, r.upgrades, won = true,
                        )
                    }
                }
                if(format>=2){
                    if(format==2&&buf.remaining()!=16)return null
                    if(format>=3&&buf.remaining()<22+(if(format>=4)17 else 0))return null
                    l.researchCores=buf.int.coerceAtLeast(0)
                    l.researchSkills=dev.david.tessel.core.content.ResearchProgress.connectedMask(buf.long)
                    l.researchStage=buf.int.coerceIn(0,50)
                }else{for(e in l.runs)l.awardResearch(e)}
                if(format>=3){
                    l.gemBalance=buf.int;require(l.gems in 0..PassiveExpansion.MAX_GEMS)
                    val count=buf.short.toInt() and 65535;require(count<=PassiveExpansion.MAX_OWNED)
                    val owned=linkedSetOf<String>()
                    repeat(count){
                        val size=buf.get().toInt() and 255
                        require(size in 2..(PassiveExpansion.MAX_DEPTH+4))
                        val id=ByteArray(size).also{buf.get(it)}.decodeToString()
                        require(owned.add(id))
                    }
                    require(buf.remaining()==(if(format>=4)17 else 0)+tail(format)&&PassiveExpansion.validOwnership(owned,l.researchSkills!=0L))
                    l.expansions=owned.toSet()
                }else{
                    // One-time conservative migration credit for historical victories.
                    l.gemBalance=t.completed.coerceIn(0,PassiveExpansion.MAX_GEMS)
                }
                if(format>=4){
                    val mask=buf.int;val flag=buf.get().toInt();require(flag in 0..1)
                    val validMask=GarageCatalog.items.fold(0){m,item->m or (1 shl item.id)}
                    require(mask and validMask==mask && mask and GarageCatalog.defaultMask==GarageCatalog.defaultMask)
                    l.cosmeticOwned=mask;l.garageMigrated=flag==1;l.lastDailyDay=buf.long;l.dailyIndex=buf.int
                    require(l.lastDailyDay>=-1L&&l.dailyIndex in DepotCatalog.daily.indices&&buf.remaining()==tail(format))
                }
                var legacyAbilityBook = true
                if(format>=5){
                    val tanks=(1L shl TankEvolution.entries.size)-1
                    val cards=(1L shl Upgrades.count)-1
                    l.discoveredTanks=buf.long and tanks or 1L;l.discoveredCards=buf.long and cards;l.discoveredPerks=buf.int and ((1 shl dev.david.tessel.core.content.Perks.count)-1)
                    for(i in 0 until (if(format>=6)GeneralTrack.entries.size else GeneralProgress.LEGACY_TRACKS)){
                        val rank=buf.int;val gate=buf.int;require(GeneralProgress.valid(rank,gate))
                        require(rank==0&&gate==0||dev.david.tessel.core.content.SkillGraph.owns(l.researchSkills,GeneralTrack.entries[i].coreId))
                        l.repeatRanks[i]=rank;l.repeatGates[i]=gate
                    }
                    if (format >= 7) {
                        fun bounded(max: Int) = (buf.get().toInt() and 255).also { require(it <= max) }
                        l.tankCore = bounded(1) == 1
                        l.generalPrestige = bounded(10)
                        require(l.generalPrestige == 0 || GeneralTrack.entries.all { dev.david.tessel.core.content.SkillGraph.owns(l.researchSkills,it.coreId) })
                        l.bridgeMask = buf.long
                        require(l.bridgeMask ushr OrganicResearch.bridges.size == 0L)
                        for (i in l.carryRanks.indices) l.carryRanks[i] = buf.int.also { require(it in 0..GeneralProgress.MAX_RANK && (it == 0 || l.generalPrestige > 0)) }
                        for (i in l.carryGates.indices) l.carryGates[i] = buf.int.also { require(it in 0..GeneralProgress.MAX_RANK/GeneralProgress.PER_LAYER+1 && (it == 0 || l.generalPrestige > 0)) }
                        for (i in l.framePrestige.indices) l.framePrestige[i] = bounded(10).also { require(it == 0 || TankEvolution.entries.getOrNull(i)?.let(l::ownsTank)==true) }
                        for (i in l.veteran.indices) l.veteran[i] = bounded(TankMastery.MAX_RANK)
                        for (i in l.veteran.indices) {
                            val gates = bounded(TankMastery.MAX_LAYER)
                            val ranks = l.veteran[i]
                            require(gates == (ranks + 7)/8 || ranks % 8 == 0 && gates == ranks/8 + 1)
                            require(gates == 0 || TankEvolution.entries.getOrNull(i/TankMastery.effects.size)?.let(l::ownsTank)==true)
                            l.veteranGates[i] = gates
                        }
                        require(l.tankCore || TankEvolution.entries.none(l::ownsTank))
                        require(OrganicResearch.bridges.all { !l.ownsBridge(it) || l.ownsTank(it.a) && l.ownsTank(it.b) })
                    }
                    if(format>=8)l.campaign.read(buf,format)
                    if(format>=10)for(i in l.usedTankUpgrades.indices){
                        val used=buf.get().toInt() and 255
                        val f=TankEvolution.entries.getOrNull(i)
                        require(used==0 || f!=null && l.ownsTank(f) && used<=l.lifetimeTankLevels(f))
                        l.usedTankUpgrades[i]=used
                    }
                    if(format>=11){
                        l.purchaseWallet=java.util.UUID(buf.long,buf.long).takeUnless{format>=12 && it==java.util.UUID(0,0)}
                        l.creditedCoins=buf.long.also{require(it>=0)}
                        l.creditedGems=buf.long.also{require(it>=0)}
                    }
                    if(format>=12)l.campaign.readCollection(buf)
                    if(format>=13)legacyAbilityBook=l.campaign.readAbilityProgress(buf)
                    if(format>=14)l.accountXpAtReset=buf.long.also{require(it in (if(format >= 15) -1_000_000_000_000L else 0L)..1_000_000_000_000L)}
                    if(format>=16)l.campaign.readEditions(buf)
                    require(buf.remaining()==0)
                }
                if (format < 7) l.importVeteran()
                if (legacyAbilityBook) l.migrateAbilityUnlocks()
                l
            } catch (_: BufferUnderflowException) {
                null
            } catch (_: IllegalArgumentException){
                null
            }
        }
    }
}

internal data class TankBulkResult(val frame:TankEvolution,val ranks:Int,val free:Int,val gems:Int)
