package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.david.tessel.platform.update.UpdateState
import dev.david.tessel.platform.update.Updater
import dev.david.tessel.ui.components.PrimaryButton
import dev.david.tessel.ui.components.SecondaryButton
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.theme.Space
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type
import java.util.Locale

@Composable
internal fun UpdateDialog(updater: Updater, state: UpdateState, onPermission: () -> Unit) {
    val c = Theme.colors
    when (state) {
        UpdateState.Idle -> return
        is UpdateState.Checking -> if (!state.manual) return
        else -> Unit
    }

    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.NeedsPermission -> state.release
        is UpdateState.Ready -> state.release
        is UpdateState.Installing -> state.release
        is UpdateState.Confirm -> state.release
        is UpdateState.Failed -> state.release
        else -> null
    }
    val status = when (state) {
        UpdateState.Idle -> return
        is UpdateState.Checking -> "Checking GitHub Releases…"
        UpdateState.UpToDate -> "This build is up to date."
        is UpdateState.Available -> null
        is UpdateState.Downloading -> "Downloading · ${(state.progress * 100).toInt()}%"
        is UpdateState.NeedsPermission -> "Allow Tessel Test to install apps in Android settings, then return here."
        is UpdateState.Ready -> "Download verified."
        is UpdateState.Installing, is UpdateState.Confirm -> "Follow Android's installation confirmation."
        is UpdateState.Failed -> state.message
    }
    val busy = state is UpdateState.Downloading || state is UpdateState.Checking || state is UpdateState.Ready ||
        state is UpdateState.Installing || state is UpdateState.Confirm
    Dialog(onDismissRequest = updater::dismiss) {
        Column(
            Modifier.fillMaxWidth().depotPanel().padding(Space.x4),
            verticalArrangement = Arrangement.spacedBy(Space.x2),
        ) {
            Text("TESSEL Update", Type.title3, c.ink)
            val buildNumbers = if (release == null) "Current build ${updater.installedCode}"
                else "Build ${updater.installedCode} → ${release.code} · %.1f MiB".format(Locale.ROOT, release.bytes / 1_048_576f)
            Text(buildNumbers, Type.subhead, c.accent)
            if (state is UpdateState.Available && state.release.notes.isNotBlank()) {
                Text(
                    state.release.notes, Type.footnote, c.ink2,
                    Modifier.fillMaxWidth().heightIn(max = 100.dp).verticalScroll(rememberScrollState()),
                )
            }
            status?.let { Text(it, Type.footnote, if (state is UpdateState.Failed) c.danger else c.ink2) }
            if (state is UpdateState.Downloading) {
                Box(Modifier.fillMaxWidth().height(4.dp).background(c.track)) {
                    Box(Modifier.fillMaxWidth(state.progress).height(4.dp).background(c.accent))
                }
            }
            if (!busy) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.x2)) {
                SecondaryButton(if (state == UpdateState.UpToDate) "Close" else "Later", updater::dismiss, Modifier.weight(1f))
                when (state) {
                    is UpdateState.Available -> PrimaryButton("Update", { updater.install(state.release) }, Modifier.weight(1f))
                    is UpdateState.NeedsPermission -> PrimaryButton("Android Settings", onPermission, Modifier.weight(1f))
                    is UpdateState.Failed -> PrimaryButton("Retry", {
                        if (state.release != null) updater.install(state.release) else updater.check()
                    }, Modifier.weight(1f))
                    else -> Unit
                }
            }
        }
    }
}
