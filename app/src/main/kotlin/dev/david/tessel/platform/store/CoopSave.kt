package dev.david.tessel.platform.store

import android.content.Context
import dev.david.tessel.core.balance.GameBalance.Playtest.Rooms
import dev.david.tessel.core.sim.Checkpoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.*
import java.util.UUID

internal fun displayName(value: String, fallback: String = "Amber Comet"): String =
    value.codePoints().filter { !Character.isISOControl(it) && Character.getType(it) != Character.FORMAT.toInt() }
        .limit(28).toArray().let { String(it, 0, it.size) }.trim().ifBlank { fallback }

/** Each file is both the checkpoint and its index row. A failed replacement leaves the last complete record intact. */
class CoopSave(private val directory: File, private val now: () -> Long = System::currentTimeMillis) {
    constructor(context: Context) : this(File(context.filesDir, "hosted-runs"))

    data class Run(val id: UUID, val name: String, val created: Long, val played: Long, val transport: String, val checkpoint: Checkpoint)
    private val rows = mutableMapOf<UUID, Run>()
    private var selected: UUID? = null
    private var active: UUID? = null
    private var pendingName = ""
    private var pendingTransport = ""
    private val list = MutableStateFlow<List<Run>>(emptyList())
    val runs: StateFlow<List<Run>> = list
    private val flow = MutableStateFlow<Checkpoint?>(null)
    val saved: StateFlow<Checkpoint?> = flow
    private fun file(id: UUID) = File(directory, "$id.run")
    private fun publish() {
        list.value = rows.values.sortedByDescending { it.played }
        if (selected !in rows) selected = list.value.firstOrNull()?.id
        flow.value = rows[selected]?.checkpoint
    }
    init {
        directory.mkdirs()
        directory.listFiles { f -> f.name.endsWith(".run") }?.forEach { f ->
            val row = runCatching {
                require(f.length() in 32..35000)
                DataInputStream(f.inputStream().buffered()).use { input ->
                    require(input.readInt() == 0x54535231)
                    val id = UUID(input.readLong(), input.readLong())
                    require(f.name == "$id.run")
                    val name = displayName(input.readUTF())
                    val created = input.readLong()
                    val played = input.readLong()
                    val transport = input.readUTF()
                    val n = input.readInt()
                    require(n in 1..32768)
                    val bytes = ByteArray(n).also(input::readFully)
                    require(input.read() == -1)
                    Run(id, name, created, played, transport, requireNotNull(Checkpoint.read(bytes)))
                }
            }.getOrNull()
            if (row != null) rows[row.id] = row else f.renameTo(File(directory, f.name + ".damaged-" + now()))
        }
        val old = File(directory.parentFile, "coop.save")
        if(old.isFile && old.length() !in 1..32768)old.renameTo(File(directory.parentFile,"coop.save.damaged-"+now()))
        if (old.isFile && old.length() in 1..32768) {
            val bytes = runCatching { old.readBytes() }.getOrNull()
            val cp = bytes?.let(Checkpoint::read)
            if (cp != null) {
                val id = UUID.nameUUIDFromBytes(bytes)
                if (id in rows || rows.size < Rooms.slots && persist(Run(id, "Returning Crew", old.lastModified(), old.lastModified(), "Local", cp)))
                    old.renameTo(File(directory.parentFile, "coop.save.migrated"))
            } else old.renameTo(File(directory.parentFile, "coop.save.damaged"))
        }
        publish()
    }
    private fun persist(row: Run): Boolean {
        val dest = file(row.id)
        val tmp = File(directory, dest.name + ".new")
        val ok = runCatching {
            FileOutputStream(tmp).use { stream ->
                val out = DataOutputStream(stream)
                val bytes = row.checkpoint.write()
                require(bytes.size <= 32768)
                out.writeInt(0x54535231)
                out.writeLong(row.id.mostSignificantBits); out.writeLong(row.id.leastSignificantBits)
                out.writeUTF(row.name); out.writeLong(row.created); out.writeLong(row.played)
                out.writeUTF(row.transport); out.writeInt(bytes.size); out.write(bytes)
                out.flush(); stream.fd.sync()
            }
            java.nio.file.Files.move(tmp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }.isSuccess
        if (ok) rows[row.id] = row else tmp.delete()
        return ok
    }
    fun suggestedName(): String {
        val n = UUID.randomUUID().hashCode()
        return listOf("Amber","Copper","Silver","Cobalt","Emerald")[Math.floorMod(n,5)] + " " +
            listOf("Comet","Heron","Otter","Orchid","Sparrow","Kestrel","Finch")[Math.floorMod(n/5,7)]
    }
    @Synchronized fun begin(name: String, transport: String): Boolean {
        if (rows.size >= Rooms.slots) return false
        active = UUID.randomUUID(); pendingName = displayName(name); pendingTransport = transport
        return true
    }
    @Synchronized fun activate(cp: Checkpoint): Boolean {
        val id = rows.values.find { it.checkpoint === cp }?.id ?: return false
        active = id; selected = id; publish(); return true
    }
    @Synchronized fun write(cp: Checkpoint): Boolean {
        val id = active ?: return false
        val prev = rows[id]
        val time = now()
        val row = prev?.copy(played = maxOf(prev.played,time), checkpoint = cp)
            ?: Run(id, pendingName, time, time, pendingTransport, cp)
        if (!persist(row)) return false
        selected = id; publish(); return true
    }
    @Synchronized fun rename(id: UUID, name: String): Boolean {
        val row = rows[id] ?: return false
        if (!persist(row.copy(name = displayName(name,row.name)))) return false
        publish(); return true
    }
    @Synchronized fun remove(id: UUID): Boolean {
        if (id !in rows || !file(id).delete()) return false
        rows.remove(id); if (active == id) active = null
        publish(); return true
    }
    @Synchronized fun clear() { active?.let(::remove); active = null }
    @Synchronized fun discardSelected() { selected?.let(::remove) }
}
