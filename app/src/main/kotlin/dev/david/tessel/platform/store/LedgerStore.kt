package dev.david.tessel.platform.store

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.teamRewardPercent
import dev.david.tessel.core.stats.RunEntry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.stats.TankXpAward
import dev.david.tessel.core.stats.Tally
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Finished runs, totals and the logbook, in one file. Read when the app
 * starts (it is small); changes show at once and reach the disk on a thread
 * of their own, written beside the old file first so a phone that dies
 * mid-write keeps what it had.
 */
class LedgerStore(private val file: File, private val isolatedPlaytest: Boolean = false) {
    private val disk = Executors.newSingleThreadExecutor { r -> Thread(r, "ledger").apply { isDaemon = true } }
    private val lock = Any()
    private var preserveOriginal = false
    private var ledger = load()
    private val flow = MutableStateFlow(ledger.copy())
    val state: StateFlow<Ledger> = flow

    private fun load(): Ledger {
        if (!file.exists()) return Ledger()
        val decoded = try {
            if (file.length() <= Ledger.MAX_FILE_BYTES) Ledger.read(file.readBytes()) else null
        } catch (_: IOException) {
            null
        }
        preserveOriginal = decoded == null
        return decoded ?: Ledger()
    }

    /** Adds a finished run. True when it is the best solo score on its difficulty so far. */
    fun record(entry: RunEntry): Boolean = synchronized(lock) {
        val best = ledger.record(entry)
        publish()
        best
    }

    fun purchaseWallet():java.util.UUID?=synchronized(lock){
        ledger.purchaseWallet ?: if(confirmed{it.openPurchaseWallet()})ledger.purchaseWallet else null
    }
    fun applyPremium(wallet:java.util.UUID,seconds:Int)=confirmed{it.applyPremium(wallet,seconds)}
    fun applyPurchaseTotals(wallet:java.util.UUID,coins:Long,gems:Long)=confirmed{it.applyPurchaseTotals(wallet,coins,gems)}

    fun migrateGarage(mask:Int)=synchronized(lock){if(ledger.migrateGarage(mask))publish()}

    fun buyCosmetic(id:Int):Boolean=synchronized(lock){
        if(!ledger.buyCosmetic(id))return@synchronized false
        publish();true
    }

    fun claimDaily(day:Long)=confirmed{it.claimDaily(day)}

    fun unlockPassiveCore()=confirmed{it.unlockPassiveCore()}
    fun buyResearch(id:Int):Boolean=synchronized(lock){
        if(!ledger.buyResearch(id))return@synchronized false
        publish();true
    }

    fun buyExpansion(id:String):Boolean=synchronized(lock){
        if(!ledger.buyExpansion(id))return@synchronized false
        publish();true
    }

    fun buyLayer(track:dev.david.tessel.core.content.GeneralTrack)=synchronized(lock){if(!ledger.buyLayer(track))false else{publish();true}}
    fun buyRepeat(track:dev.david.tessel.core.content.GeneralTrack)=synchronized(lock){if(!ledger.buyRepeat(track))false else{publish();true}}
    internal fun adoptArsenal(inventory: dev.david.tessel.core.equipment.ArsenalInventory): Boolean = synchronized(lock) {
        if (ledger.arsenalInventory != null) return@synchronized true
        if (preserveOriginal) return@synchronized false
        val backedUp = disk.submit<Boolean> { backupForArsenal() }.get()
        backedUp && confirmed {
            it.creditRetiredResearch()
            it.arsenalInventory = inventory
            true
        }
    }

    private fun backupForArsenal(): Boolean {
        if (!file.exists()) return true
        return try {
            if (!file.isFile || file.length() !in 1..Ledger.MAX_FILE_BYTES.toLong()) return false
            val original = file.readBytes()
            val folder = file.absoluteFile.parentFile.toPath()
            val preferred = folder.resolve(file.name + ".before-arsenal")
            val existing = preferred.toFile()
            if (existing.isFile && existing.length() == original.size.toLong() &&
                existing.readBytes().contentEquals(original)) return true
            val target = if (existing.exists()) preferred.resolveSibling("${preferred.fileName}-${UUID.randomUUID()}") else preferred
            val pending = Files.createTempFile(folder, "ledger-backup-", ".new")
            try {
                FileOutputStream(pending.toFile()).use { it.write(original); it.fd.sync() }
                Files.move(pending,target,StandardCopyOption.ATOMIC_MOVE)
            } finally {
                runCatching { Files.deleteIfExists(pending) }
            }
            true
        } catch (_: IOException) { false }
    }

    internal fun replaceArsenal(
        expected: dev.david.tessel.core.equipment.ArsenalInventory,
        next: dev.david.tessel.core.equipment.ArsenalInventory,
        gold: Int,
        gems: Int = 0,
        reward: Boolean = false,
        goldReward: Int = 0,
        gemReward: Int = 0,
        requiresHome: Boolean = false,
        testMutationId: Long? = null,
        developerCrateCurrency: dev.david.tessel.core.content.DepotCurrency? = null,
    ) = confirmed { candidate ->
        if (developerCrateCurrency != null) {
            val infinite = when (developerCrateCurrency) {
                dev.david.tessel.core.content.DepotCurrency.GOLD -> candidate.infiniteGold
                dev.david.tessel.core.content.DepotCurrency.GEMS -> candidate.infiniteGems
            }
            if (!dev.david.tessel.BuildConfig.DEBUG || !developerUnlocked || !accountAtHome || (!isolatedPlaytest && !infinite)) {
                return@confirmed false
            }
        }
        val paid = gold != 0 || gems != 0
        val earns = goldReward != 0 || gemReward != 0
        if (candidate.arsenalInventory != expected ||
            ((paid || earns || requiresHome) && !accountAtHome) ||
            (reward && !candidate.canEarnAccountRewards)
        ) return@confirmed false
        val testPurchase = (gold > 0 && candidate.infiniteGold) || (gems > 0 && candidate.infiniteGems)
        if (paid && !candidate.spendAccount(gold, gems)) return@confirmed false
        if (earns && !candidate.creditAccount(goldReward, gemReward)) return@confirmed false
        candidate.arsenalInventory = if (testPurchase && (next.nextId != expected.nextId || testMutationId != null)) {
            next.copy(items = next.items.mapValues { (id, item) ->
                if (id >= expected.nextId || id == testMutationId) item.copy(testOnly = true) else item
            })
        } else next
        true
    }

    private val retryWrites by lazy {
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor{r->Thread(r,"tessel-account-retry").also{it.isDaemon=true}}
    }
    private fun retryAfter(attempt:Int,work:()->Unit){
        if(attempt<3)retryWrites.schedule(work,1L shl attempt,java.util.concurrent.TimeUnit.SECONDS)
    }
    private fun confirmed(onDiskFailure:(()->Unit)?=null,change:(Ledger)->Boolean):Boolean=synchronized(lock){
        val candidate=ledger.copy()
        if(!change(candidate))return@synchronized false
        val bytes=candidate.write()
        // Queue behind every older snapshot. Commit the rename before acknowledging a reset.
        val saved=disk.submit<Boolean>{try{writeAtomic(bytes);true}catch(_:IOException){false}}.get()
        if(saved){ledger=candidate;flow.value=candidate.copy()} else onDiskFailure?.invoke()
        saved
    }
    @Volatile var developerUnlocked = false
    @Volatile var accountAtHome=true
    @Volatile var savedCampaigns:()->Set<java.util.UUID> = {emptySet()}
    fun beginCampaign(id:java.util.UUID)=confirmed{!it.infiniteGold&&!it.infiniteGems&&it.campaign.begin(id,savedCampaigns())}
    fun grantEncounters(r:dev.david.tessel.core.net.EncounterReport,attempt:Int=0):Boolean=confirmed({retryAfter(attempt){grantEncounters(r,attempt+1)}}){!it.infiniteGold&&!it.infiniteGems&&it.campaign.encounters(r,it)}
    fun grantStage(receipt:dev.david.tessel.core.stats.StageReceipt,day:Long,attempt:Int=0,contractGold:Int=0):Boolean=
        confirmed({retryAfter(attempt){grantStage(receipt,day,attempt+1,contractGold)}}) { candidate ->
            if (!candidate.canEarnAccountRewards || !candidate.campaign.award(receipt, day)) return@confirmed false
            if (receipt.cleared && contractGold > 0) candidate.creditAccount(contractGold.coerceAtMost(Int.MAX_VALUE - candidate.gold),0)
            true
        }
    fun freezeCampaign(id:java.util.UUID,stage:Int)=confirmed{it.campaign.freeze(id,stage)}
    fun consumeTeamContinue(id:java.util.UUID,seats:Int,unranked:Boolean)=confirmed{
        it.campaign.consumeTeam(id,seats,unranked)
    }
    fun markUnranked(id:java.util.UUID)=confirmed{it.campaign.markUnranked(id)}
    fun finishCampaign(id:java.util.UUID,entry:RunEntry,tally:Tally?=null,cause:Int=-1,receipt:dev.david.tessel.core.stats.StageReceipt?=null,log:dev.david.tessel.core.net.EncounterReport?=null,
        finalFrame:TankEvolution?=null,attempt:Int=0,equipmentXpPercent:Int=0,onSaved:((Boolean,TankXpAward?)->Unit)?=null):Boolean{
        var best=false
        var xp:TankXpAward?=null
        val saved=confirmed({
            val stable=tally?.snapshot()
            retryAfter(attempt){finishCampaign(id,entry,stable,cause,receipt,log,finalFrame,attempt+1,equipmentXpPercent,onSaved)}
        }){next->
            if(!next.infiniteGold&&!next.infiniteGems&&!next.campaign.unranked(id)){
                receipt?.takeIf{it.run==id}?.let{next.campaign.award(it,System.currentTimeMillis()/86400000L)}
                log?.takeIf{it.run==id}?.let{next.campaign.encounters(it,next)}
            }
            if(!next.campaign.open(id))return@confirmed false
            val tank=finalFrame?.takeUnless{entry.left || next.infiniteGold || next.infiniteGems}
            xp=next.campaign.finish(id,tank,entry.won,entry.teamRewardPercent,equipmentXpPercent)
            if(!next.campaign.unranked(id)){
                best=next.record(entry)
                if(tally!=null)next.merge(tally)
                if(cause>=0)next.merge(Tally().apply{slain(cause,entry.stage)})
            }
            true
        }
        if(saved)onSaved?.invoke(best,xp)
        return saved&&best
    }
    fun claimTask(m:dev.david.tessel.core.stats.TaskMetric,milestone:Boolean,day:Long,expected:Long)=confirmed{it.claimTask(m,milestone,day,expected)}
    fun completeCycle(f:dev.david.tessel.core.content.TankEvolution?):Int{
        var count=0
        val saved=confirmed{
            if(!accountAtHome||!dev.david.tessel.BuildConfig.DEBUG||!developerUnlocked)return@confirmed false
            count=it.completeCycle(f);count>0
        }
        return if(saved)count else 0
    }
    fun developerCatalog(buy:Boolean):Int = modifyDeveloperCatalog { if(buy)it.buyEverything() else it.discoverEverything() }
    fun resetCombatProgress():Boolean = confirmed { candidate ->
        if (!accountAtHome || !dev.david.tessel.BuildConfig.DEBUG || !developerUnlocked) return@confirmed false
        candidate.resetCombatProgress()
        true
    }
    fun maxTankTree():Int = modifyDeveloperCatalog { it.maxTankTree() }
    private fun modifyDeveloperCatalog(change:(Ledger)->Int):Int {
        // A negative result distinguishes a refused/failed write from an already complete catalogue.
        var count=-1
        val saved=confirmed {
            if(!accountAtHome || !dev.david.tessel.BuildConfig.DEBUG || !developerUnlocked)return@confirmed false
            count=change(it)
            count>0
        }
        return if(saved || count==0)count else -1
    }
    fun reserveShopAd(day:Long,token:Long,gems:Boolean=false)=confirmed{
        dev.david.tessel.BuildConfig.DEBUG && !it.infiniteGold && !it.infiniteGems &&
            it.campaign.reserveAd(day,token,dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics.shopAdDailyLimit,gems)
    }
    fun redeemShopAd(day:Long,token:Long,gems:Boolean=false)=confirmed{
        with(dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics){
            dev.david.tessel.BuildConfig.DEBUG && it.redeemShopAd(day,token,dev.david.tessel.core.content.DepotCatalog.shopAdReward(gems,it.campaign.adCount),shopAdDailyLimit,gems)
        }
    }
    fun tickShop(millis:Long)=confirmed{it.campaign.acceptWindow(dev.david.tessel.core.content.Workshop.window(millis),dev.david.tessel.core.content.Workshop.snapshot(it))}
    fun checkout(q:dev.david.tessel.core.content.WorkshopQuote,millis:Long)=confirmed{account->
        val workshop=dev.david.tessel.core.content.Workshop
        val window=maxOf(workshop.window(millis),account.campaign.window)
        q.window==window && account.checkout(q,window)
    }
    fun equipFinish(id:Int)=confirmed{l->
        val f=dev.david.tessel.core.content.Workshop.item(id)?:return@confirmed false
        val index=id-dev.david.tessel.core.content.Workshop.FIRST
        l.campaign.equip(f.slot.ordinal,if(l.campaign.selected(f.slot.ordinal)==index)-1 else index)
    }
    fun resetFinishes()=confirmed{l->
        var changed=false
        for(i in dev.david.tessel.core.content.FinishSlot.entries.indices)changed=l.campaign.equip(i,-1)||changed
        changed
    }
    fun buyTankCore()=confirmed{it.buyTankCore()}
    fun buyBridge(id:String)=confirmed{it.buyBridge(id)}
    fun prestige(frame:dev.david.tessel.core.content.TankEvolution?,expected:Int)=confirmed{accountAtHome&&it.prestige(frame,expected)}
    fun buyAbility(frame:dev.david.tessel.core.content.TankEvolution,choice:Int)=confirmed{accountAtHome && it.buyAbility(frame,choice)}
    fun buyTankLevel(quote:dev.david.tessel.core.stats.TankLevelQuote)=confirmed{it.buyTankLevel(quote)}
    internal fun upgradeTankStats(quote:dev.david.tessel.core.stats.TankBulkResult):Boolean=confirmed {
        quote.ranks>0 && it.upgradeTankStats(quote.frame)==quote
    }
    fun trainTankRank(frame:TankEvolution,id:String)=confirmed{it.trainTankRank(frame,id)}
    fun checkoutTank(frame:TankEvolution)=confirmed{it.checkoutTank(frame)}
    fun unlockTank(frame:dev.david.tessel.core.content.TankEvolution)=synchronized(lock){if(!ledger.unlockTank(frame))false else{publish();true}}
    fun buyMasteryWithGate(frame:dev.david.tessel.core.content.TankEvolution,id:String)=confirmed{it.buyMasteryWithGate(frame,id)}
    fun buyTankResearch(frame:dev.david.tessel.core.content.TankEvolution,id:String)=synchronized(lock){if(!ledger.buyTankResearch(frame,id))false else{publish();true}}
    fun setTestWallet(gold:Boolean,gems:Boolean)=synchronized(lock){
        val enabled=dev.david.tessel.BuildConfig.DEBUG
        if(ledger.infiniteGold!=(enabled&&gold)||ledger.infiniteGems!=(enabled&&gems)){
            ledger.setTestWallet(enabled&&gold,enabled&&gems);flow.value=ledger.copy()
        }
    }
    fun grantTestCurrency(gold:Int,gems:Int)=synchronized(lock){if(dev.david.tessel.BuildConfig.DEBUG){ledger.grantTestCurrency(gold,gems);publish()}}

    /** Counts a finished duel. */
    fun recordDuel(won: Boolean) = synchronized(lock) {
        ledger.recordDuel(won)
        publish()
    }

    /** Folds a run's logbook tally in and empties the tally. */
    fun merge(tally: Tally) {
        if (tally.isEmpty) return
        synchronized(lock) {
            ledger.merge(tally)
            publish()
        }
        tally.clear()
    }

    /** Wipes everything: history, totals and logbook. */
    fun erase() = synchronized(lock) {
        ledger = ledger.clearedHistory().also{it.setTestWallet(ledger.infiniteGold,ledger.infiniteGems)}
        publish()
    }

    /** Waits for every write so far to reach the disk. For tests. */
    internal fun settle() {
        disk.submit {}.get()
    }

    private fun writeAtomic(bytes:ByteArray) {
        val next=File(file.parentFile,file.name+".new")
        java.io.FileOutputStream(next).use{it.write(bytes);it.fd.sync()}
        if (preserveOriginal) {
            // Preserve an unreadable or newer-format original before the first replacement.
            val backup = java.nio.file.Files.createTempFile(requireNotNull(file.absoluteFile.parentFile).toPath(), "ledger-unreadable-", ".bak")
            try {
                java.nio.file.Files.copy(file.toPath(), backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } catch (failure: IOException) {
                java.nio.file.Files.deleteIfExists(backup)
                throw failure
            }
            preserveOriginal = false
        }
        java.nio.file.Files.move(next.toPath(),file.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    private fun publish() {
        flow.value = ledger.copy()
        val bytes = ledger.write()
        disk.execute {
            try {
                writeAtomic(bytes)
            } catch (_: IOException) {
            }
        }
    }
}
