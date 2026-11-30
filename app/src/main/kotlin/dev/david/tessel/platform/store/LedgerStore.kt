package dev.david.tessel.platform.store

import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.RunEntry
import dev.david.tessel.core.stats.Tally
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Finished runs, totals and the logbook, in one file. Read when the app
 * starts (it is small); changes show at once and reach the disk on a thread
 * of their own, written beside the old file first so a phone that dies
 * mid-write keeps what it had.
 */
class LedgerStore(private val file: File) {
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

    fun migrateGarage(mask:Int)=synchronized(lock){if(ledger.migrateGarage(mask))publish()}

    fun buyCosmetic(id:Int):Boolean=synchronized(lock){
        if(!ledger.buyCosmetic(id))return@synchronized false
        publish();true
    }

    fun claimDaily(day:Long):Boolean=synchronized(lock){
        if(!dev.david.tessel.BuildConfig.DEBUG||!ledger.claimDaily(day))return@synchronized false
        publish();true
    }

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
    private fun confirmed(change:(Ledger)->Boolean):Boolean=synchronized(lock){
        val candidate=ledger.copy()
        if(!change(candidate))return@synchronized false
        val bytes=candidate.write()
        // Queue behind every older snapshot. Commit the rename before acknowledging a reset.
        val saved=disk.submit<Boolean>{try{writeAtomic(bytes);true}catch(_:IOException){false}}.get()
        if(saved){ledger=candidate;flow.value=candidate.copy()}
        saved
    }
    fun buyTankCore()=confirmed{it.buyTankCore()}
    fun buyBridge(id:String)=confirmed{it.buyBridge(id)}
    fun prestige(frame:dev.david.tessel.core.content.TankEvolution?,expected:Int)=confirmed{it.prestige(frame,expected)}
    fun unlockTank(frame:dev.david.tessel.core.content.TankEvolution)=synchronized(lock){if(!ledger.unlockTank(frame))false else{publish();true}}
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
            val backup = java.nio.file.Files.createTempFile(file.absoluteFile.parentFile.toPath(), "ledger-unreadable-", ".bak")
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
