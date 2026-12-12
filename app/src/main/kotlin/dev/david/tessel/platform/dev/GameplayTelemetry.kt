package dev.david.tessel.platform.dev

import android.content.Context
import dev.david.tessel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal data class TelemetryStatus(
    val enabled: Boolean,
    val samplesPerSecond: Int,
    val active: Boolean = false,
    val retainedRuns: List<RetainedTelemetryRun> = emptyList(),
    val issue: Boolean = false,
)

internal data class RetainedTelemetryRun(val id: String, val updatedAt: Long)

/** Process-local writer. The game thread makes bounded offers and never opens a journal file. */
internal class GameplayTelemetry internal constructor(private val context: Context) {
    private val preferences = context.getSharedPreferences("local-telemetry", Context.MODE_PRIVATE)
    private val directory get() = File(context.filesDir, "telemetry")
    private val queue = ArrayBlockingQueue<Command>(4096)
    private val scheduled = AtomicBoolean()
    private val writer = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "tessel-telemetry").also { it.isDaemon = true }
    }
    private val view = MutableStateFlow(TelemetryStatus(
        enabled = BuildConfig.DEBUG && preferences.getBoolean("enabled", false),
        samplesPerSecond = preferences.getInt("sample-hz", 5).takeIf { it == 5 || it == 10 } ?: 5,
    ))
    val state = view.asStateFlow()
    private val sessionLock = Any()
    @Volatile private var capture: Capture? = null
    // These are accessed only by the journal thread.
    private var open: Journal? = null
    private var recovered = false
    private val salt by lazy {
        preferences.getString("local-salt", null) ?: UUID.randomUUID().toString().also {
            preferences.edit().putString("local-salt", it).apply()
        }
    }

    private class Capture(val run: UUID, val segment: UUID = UUID.randomUUID()) {
        val dropped = AtomicInteger()
        var stage = 1
        var tick = 0
    }

    private data class Journal(val capture: Capture, val file: File, val stream: FileOutputStream, val buffer: BufferedWriter,
        var lines: Int = 0, var bytes: Long = 0, var syncedLines: Int = 0, var lastSync: Long = System.nanoTime())

    private sealed interface Command {
        val capture: Capture
        data class Begin(override val capture: Capture, val data: Map<String, Any?>, val resumed: Boolean, val stage: Int, val tick: Int): Command
        data class Event(override val capture: Capture, val type: String, val stage: Int, val tick: Int,
            val data: Map<String, Any?>, val atMs: Long): Command
        data class End(override val capture: Capture, val outcome: String, val stage: Int, val tick: Int): Command
    }

    init {
        if (view.value.enabled || directory.isDirectory) writer.execute {
            recover()
            publishRetained()
        }
    }

    val enabled get() = view.value.enabled
    val recording get() = capture != null
    val samplesPerSecond get() = view.value.samplesPerSecond

    fun enable(value: Boolean) = synchronized(sessionLock) {
        val allowed = BuildConfig.DEBUG && value
        if (!allowed) finish("stopped")
        preferences.edit().putBoolean("enabled", allowed).apply()
        view.update { it.copy(enabled = allowed) }
    }

    fun setRate(hz: Int) {
        require(hz == 5 || hz == 10)
        preferences.edit().putInt("sample-hz", hz).apply()
        view.update { it.copy(samplesPerSecond = hz) }
    }

    /** The installation salt never leaves the preferences. A real campaign key yields a repeatable anonymous ID. */
    fun begin(campaign: UUID?, resumed: Boolean, stage: Int, tick: Int, data: Map<String, Any?>) = synchronized(sessionLock) {
        if (!enabled) return@synchronized
        finish("interrupted")
        val anonymous = if (campaign == null) UUID.randomUUID()
            else UUID.nameUUIDFromBytes("$salt:$campaign".toByteArray(Charsets.UTF_8))
        val next = Capture(anonymous).apply { this.stage = stage; this.tick = tick }
        if (enqueue(Command.Begin(next, data, resumed, stage, tick))) {
            capture = next
            view.update { it.copy(active = true, issue = false) }
        } else view.update { it.copy(issue = true) }
    }

    fun event(type: String, stage: Int, tick: Int, data: Map<String, Any?> = emptyMap()) = synchronized(sessionLock) {
        val run = capture ?: return@synchronized
        run.stage = stage
        run.tick = maxOf(run.tick, tick)
        // Reserve room for run boundaries even if an exceptionally busy fight queues many events.
        if (queue.remainingCapacity() <= 16 || !enqueue(Command.Event(run, type, stage, run.tick, data, System.currentTimeMillis())))
            run.dropped.incrementAndGet()
    }

    fun finish(outcome: String) = synchronized(sessionLock) {
        val run = capture ?: return@synchronized
        capture = null
        val saved = enqueue(Command.End(run, outcome, run.stage, run.tick))
        view.update { it.copy(active = false, issue = it.issue || !saved) }
    }

    private fun enqueue(command: Command): Boolean {
        if (!queue.offer(command)) return false
        if (scheduled.compareAndSet(false, true)) writer.execute(::drain)
        return true
    }

    private fun drain() {
        recover()
        try {
            while (true) {
                when (val item = queue.poll() ?: break) {
                    is Command.Begin -> {
                        closeOpen("interrupted")
                        directory.mkdirs()
                        val file = File(directory, "${item.capture.run}_${item.capture.segment}.jsonl")
                        val stream = FileOutputStream(file)
                        open = Journal(item.capture, file, stream, stream.bufferedWriter(Charsets.UTF_8))
                        append(requireNotNull(open), if (item.resumed) "resume" else "start", item.stage, item.tick,
                            item.data, System.currentTimeMillis())
                        sync(requireNotNull(open))
                        publishRetained()
                        val journal = requireNotNull(open)
                        writer.schedule({ periodicSync(journal) }, 2, TimeUnit.SECONDS)
                    }
                    is Command.Event -> open?.takeIf { it.capture === item.capture }?.let {
                        if (it.bytes >= MAX_SEGMENT_BYTES) {
                            closeOpen("size_limit", item.stage, item.tick)
                            synchronized(sessionLock) {
                                if (capture === item.capture) {
                                    capture = null
                                    view.update { status -> status.copy(active = false, issue = true) }
                                }
                            }
                        } else {
                            append(it, item.type, item.stage, item.tick, item.data, item.atMs)
                            if (item.type == "checkpoint" || System.nanoTime() - it.lastSync >= SYNC_NS) sync(it)
                        }
                    }
                    is Command.End -> if (open?.capture === item.capture) closeOpen(item.outcome, item.stage, item.tick)
                }
            }
        } catch (_: Exception) {
            runCatching { open?.buffer?.close() }
            open = null
            synchronized(sessionLock) {
                capture = null
                view.update { it.copy(active = false, issue = true) }
            }
        } finally {
            scheduled.set(false)
            if (queue.isNotEmpty() && scheduled.compareAndSet(false, true)) writer.execute(::drain)
        }
    }

    private fun periodicSync(journal: Journal) {
        if (open !== journal) return
        if (journal.syncedLines != journal.lines)
            runCatching { sync(journal) }.onFailure { view.update { it.copy(issue = true) } }
        writer.schedule({ periodicSync(journal) }, 2, TimeUnit.SECONDS)
    }

    private fun append(journal: Journal, type: String, stage: Int, tick: Int, data: Map<String, Any?>, at: Long) {
        val line = row(journal.capture.run.toString(), journal.capture.segment.toString(), ++journal.lines,
            type, stage, tick, at, data)
        journal.bytes += line.toByteArray(Charsets.UTF_8).size + 1
        journal.buffer.append(line).append('\n')
    }

    private fun sync(journal: Journal) {
        journal.buffer.flush()
        journal.stream.fd.sync()
        journal.syncedLines = journal.lines
        journal.lastSync = System.nanoTime()
    }

    private fun closeOpen(outcome: String, stage: Int? = null, tick: Int? = null) {
        val current = open ?: return
        open = null
        try {
            val run = current.capture
            append(current, "end", stage ?: run.stage, tick ?: run.tick,
                mapOf("outcome" to outcome, "dropped_events" to run.dropped.get()), System.currentTimeMillis())
            sync(current)
        } finally {
            current.buffer.close()
        }
        trim()
        publishRetained()
    }

    private fun segments() = directory.listFiles { file -> file.isFile && SEGMENT.matches(file.name) }
        ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name }).orEmpty()

    private fun trim() {
        val settled = segments().filter { it != open?.file }
        var total = 0L
        for ((index, file) in settled.withIndex()) {
            total += file.length()
            if (index >= MAX_SEGMENTS || total > MAX_RETAINED_BYTES) file.delete()
        }
    }

    private fun publishRetained() {
        val runs = segments().distinctBy { it.name.substringBefore('_') }.map {
            RetainedTelemetryRun(it.name.substringBefore('_'), it.lastModified())
        }
        view.update { it.copy(retainedRuns = runs) }
    }

    private fun recover() {
        if (recovered) return
        recovered = true
        for (file in segments()) runCatching {
            RandomAccessFile(file, "rw").use { input ->
                val size = input.length()
                var good = 0L
                var last: JSONObject? = null
                while (input.filePointer < size) {
                    val text = input.readLine() ?: break
                    if (text.length > MAX_LINE || text.isEmpty()) break
                    val end = input.filePointer
                    input.seek(end - 1)
                    if (input.readByte().toInt() != '\n'.code) break
                    val parsed = runCatching { JSONObject(text) }.getOrNull() ?: break
                    val expected = "${parsed.optString("run")}_${parsed.optString("segment")}.jsonl"
                    if (expected != file.name || parsed.optInt("schema") != 1 ||
                        parsed.optInt("seq") != (last?.optInt("seq") ?: 0) + 1 ||
                        parsed.optInt("tick", -1) < (last?.optInt("tick") ?: 0) ||
                        parsed.optInt("stage") < 1 || parsed.optString("event").isBlank() ||
                        last?.optString("event") == "end") break
                    last = parsed
                    good = end
                }
                if (good < size) input.setLength(good)
                last?.takeIf { it.getString("event") != "end" }?.let {
                    input.seek(good)
                    val line = row(it.getString("run"), it.getString("segment"), it.getInt("seq") + 1,
                        "end", it.getInt("stage"), it.getInt("tick"), System.currentTimeMillis(),
                        mapOf("outcome" to "incomplete", "dropped_events" to null))
                    input.write((line + "\n").toByteArray(Charsets.UTF_8))
                    input.fd.sync()
                }
            }
            if (file.length() == 0L) file.delete()
        }.onFailure { view.update { it.copy(issue = true) } }
        trim()
    }

    suspend fun export(runId: String? = null): File? = withContext(Dispatchers.IO) {
        writer.submit<File?> {
            recover()
            open?.let(::sync)
            val files = segments()
            val run = runId ?: files.firstOrNull()?.name?.substringBefore('_') ?: return@submit null
            val selected = files.filter { it.name.startsWith("${run}_") }
            if (selected.isEmpty()) return@submit null
            val folder = File(context.cacheDir, "telemetry-export").apply { mkdirs() }
            val archive = File(folder, "tessel-telemetry-$run-${UUID.randomUUID()}.zip")
            ZipOutputStream(FileOutputStream(archive)).use { output ->
                for (file in selected) {
                    output.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { it.copyTo(output) }
                    output.closeEntry()
                }
            }
            folder.listFiles()?.filter { it.isFile && it.name.startsWith("tessel-telemetry-") && it.extension == "zip" && it != archive }
                ?.sortedByDescending(File::lastModified)?.drop(2)?.forEach(File::delete)
            archive
        }.get()
    }

    suspend fun deleteRetained(): Boolean = withContext(Dispatchers.IO) {
        enable(false)
        writer.submit<Boolean> {
            recover()
            closeOpen("stopped")
            val files = segments() + File(context.cacheDir, "telemetry-export").listFiles().orEmpty()
                .filter { it.isFile && it.name.startsWith("tessel-telemetry-") && it.extension == "zip" }
            val deleted = files.map(File::delete).all { it }
            publishRetained()
            deleted
        }.get()
    }

    companion object {
        private const val MAX_LINE = 65_536
        private const val MAX_SEGMENTS = 24
        private const val MAX_SEGMENT_BYTES = 8L * 1024 * 1024
        private const val MAX_RETAINED_BYTES = 32L * 1024 * 1024
        private const val SYNC_NS = 2_000_000_000L
        private val SEGMENT = Regex("[a-f0-9-]{36}_[a-f0-9-]{36}\\.jsonl")
        @Volatile private var instance: GameplayTelemetry? = null

        fun get(context: Context): GameplayTelemetry = instance ?: synchronized(this) {
            instance ?: GameplayTelemetry(context.applicationContext).also { instance = it }
        }

        private fun row(run: String, segment: String, seq: Int, type: String, stage: Int, tick: Int, time: Long,
            data: Map<String, Any?>) = JSONObject().put("schema", 1).put("run", run).put("segment", segment)
            .put("seq", seq).put("event", type).put("stage", stage).put("tick", tick).put("at_ms", time)
            .put("data", JSONObject(data)).toString()
    }
}
