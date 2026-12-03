package dev.david.tessel.platform.store

import android.content.Context

/** Existing installs stay in filesDir. A developer playtest has independent settings, saves and ledger. */
internal class LocalProfile(context:Context, playtest:Boolean) {
    val directory=if(playtest) context.getDir("playtest-profile",Context.MODE_PRIVATE) else context.filesDir
    val settings=SettingsStore(context,if(playtest)"playtest-settings" else "tessel")
}
