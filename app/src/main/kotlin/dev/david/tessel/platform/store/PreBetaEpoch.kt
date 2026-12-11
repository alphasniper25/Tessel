package dev.david.tessel.platform.store

import android.content.Context
import dev.david.tessel.core.stats.Ledger
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.io.IOException

/** This epoch is a one-off migration. Future versions continue using the same profile paths. */
internal class PreBetaEpoch(private val context: Context) {
    private val directory = File(context.filesDir, DIRECTORY)
    private val marker = File(directory, "epoch")
    private val legacyProfile = File(context.applicationInfo.dataDir, "app_playtest-profile")
    private val legacySettings = context.getSharedPreferences("tessel", Context.MODE_PRIVATE)

    enum class Status { READY, CONSENT, RESUME }

    fun status(): Status = synchronized(epochLock) {
        statusLocked()
    }

    private fun statusLocked(): Status = when (readMarker()) {
        COMPLETE -> Status.READY
        ACCEPTED -> Status.RESUME
        null -> if (legacyFiles().isNotEmpty() || prefsNeedCleanup()) Status.CONSENT else {
            // A new installation initializes the namespace without showing a destructive notice.
            write(marker, COMPLETE)
            Status.READY
        }
        else -> throw IOException("Unrecognized TESSEL save epoch")
    }

    /** Writing ACCEPTED commits consent and the preserved billing ledger before deleting any old data. */
    fun accept() = synchronized(epochLock) {
        when (statusLocked()) {
            Status.READY -> return@synchronized
            Status.CONSENT -> {
                val legacy = File(context.filesDir, "ledger.dat")
                if (legacy.exists()) {
                    if (!legacy.isFile || legacy.length() !in 1..Ledger.MAX_FILE_BYTES.toLong()) {
                        throw IOException("Previous purchase records could not be read")
                    }
                    val prior = Ledger.read(legacy.readBytes())
                        ?: throw IOException("Previous purchase records could not be read")
                    if (prior.purchaseWallet != null) {
                        write(File(directory, "ledger.dat"), prior.preBetaPurchaseLedger().write())
                    }
                }
                write(marker, ACCEPTED)
            }
            Status.RESUME -> Unit
        }
        for (file in legacyFiles()) {
            if (!file.deleteRecursively()) throw IOException("Old TESSEL data could not be removed")
        }
        // The existing multiplayer transport still owns this installation ID.
        val id = legacySettings.all["player_id"] as? Long
        if (!legacySettings.edit().clear().apply { if (id != null) putLong("player_id", id) }.commit()) {
            throw IOException("Old settings could not be removed")
        }
        for (name in listOf("playtest-settings", "developer-profiles", "recent-crews")) {
            if (!context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()) {
                throw IOException("Old test settings could not be removed")
            }
        }
        write(marker, COMPLETE)
    }

    private fun prefsNeedCleanup() = legacySettings.all.keys.any { it != "player_id" } ||
        listOf("playtest-settings", "developer-profiles", "recent-crews").any {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).all.isNotEmpty()
        }

    private fun legacyFiles(): List<File> = buildList {
        val known = Regex("(ledger\\.dat([.-].*)?|ledger-(unreadable|backup)-.*|arsenal\\.dat([.-].*)?|solo-[1-5]\\.save([.-].*)?|coop\\.save([.-].*)?|hosted-runs)")
        addAll(context.filesDir.listFiles { file -> known.matches(file.name) }.orEmpty())
        if (legacyProfile.isDirectory && legacyProfile.list()?.isNotEmpty() == true) add(legacyProfile)
    }

    private fun readMarker(): String? = if (marker.exists()) marker.readText() else null

    private fun write(file: File, value: String) = write(file, value.encodeToByteArray())

    private fun write(file: File, bytes: ByteArray) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("TESSEL profile could not be initialized")
        val pending = Files.createTempFile(directory.toPath(), "epoch-", ".pending")
        try {
            FileOutputStream(pending.toFile()).use { stream ->
                stream.write(bytes)
                stream.fd.sync()
            }
            Files.move(pending, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(pending)
        }
    }

    companion object {
        private val epochLock = Any()
        const val DIRECTORY = "prebeta-1"
        const val DEVELOPER_PREFS = "prebeta-1-developer"
        private const val ACCEPTED = "prebeta-1:accepted"
        private const val COMPLETE = "prebeta-1:complete"
    }
}
