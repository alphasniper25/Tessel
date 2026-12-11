package dev.david.tessel.platform.store

import android.content.Context

/** Gameplay files in this epoch never read restored pre-beta paths. */
internal class LocalProfile(context: Context, playtest: Boolean) {
    private val mode = if (playtest) "playtest" else "live"
    private val root = java.io.File(context.filesDir, PreBetaEpoch.DIRECTORY)
    val directory = (if (playtest) java.io.File(root, mode) else root).apply { mkdirs() }
    val settings = SettingsStore(context, "${PreBetaEpoch.DIRECTORY}-$mode")
}
