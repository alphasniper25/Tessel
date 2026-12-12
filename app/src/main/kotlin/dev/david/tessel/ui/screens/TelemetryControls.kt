package dev.david.tessel.ui.screens

import android.content.Intent
import java.text.DateFormat
import java.util.Date
import dev.david.tessel.ui.theme.Theme
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import dev.david.tessel.platform.dev.GameplayTelemetry
import kotlinx.coroutines.launch

@Composable
internal fun TelemetryControls() {
    val context = LocalContext.current
    val writer = remember(context) { GameplayTelemetry.get(context) }
    val state by writer.state.collectAsState()
    val scope = rememberCoroutineScope()
    var choose by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }

    val color = Theme.colors.ink
    FitText("Playtest telemetry", 13f, color)
    FitText("Optional local recording of gameplay inputs and results. Sharing opens a chooser.", 10f, color, maxLines = 3)
    DepotAction(if (state.enabled) "Stop recording" else "Record new runs", {
        writer.enable(!state.enabled)
    }, enabled = !busy)
    val rate = state.samplesPerSecond
    DepotAction("Samples: $rate Hz", { writer.setRate(if (rate == 5) 10 else 5) }, enabled = !state.active && !busy)
    FitText("${state.retainedRuns.size} retained runs" + if (state.active) " · Recording" else "", 10f, color)
    if (state.issue) FitText("The recorder encountered a storage error.", 10f, color)
    fun share(runId: String) {
        busy = true
        scope.launch {
            result = runCatching {
                val archive = writer.export(runId) ?: return@runCatching "No runs recorded"
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", archive)
                val share = Intent(Intent.ACTION_SEND).setType("application/zip")
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(share, "Share playtest telemetry"))
                ""
            }.getOrDefault("Could not share telemetry")
            busy = false
        }
    }
    DepotAction("Share a recording", { choose = true }, enabled = !busy && state.retainedRuns.isNotEmpty())
    if (choose) R4Modal("Choose a recording", { choose = false }, wide = true) {
        androidx.compose.foundation.lazy.LazyColumn {
            items(state.retainedRuns.size) { index ->
                val run = state.retainedRuns[index]
                val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(run.updatedAt))
                DepotAction("$date · ${run.id.take(8)}", {
                    choose = false
                    share(run.id)
                })
            }
        }
    }
    DepotAction("Delete recordings", { confirm = true }, enabled = !busy && (state.retainedRuns.isNotEmpty() || state.active))
    if (result.isNotEmpty()) FitText(result, 10f, color)
    if (confirm) R4Modal("Delete recordings?", { confirm = false }) {
        FitText("Removes retained telemetry from this device and stops recording.", 13f, color, maxLines = 3)
        DepotAction("Delete", {
            confirm = false
            busy = true
            scope.launch {
                result = if (runCatching { writer.deleteRetained() }.getOrDefault(false))
                    "Recordings deleted" else "Some recordings could not be deleted"
                busy = false
            }
        })
    }
}
