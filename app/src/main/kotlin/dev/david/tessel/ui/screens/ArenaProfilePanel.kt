package dev.david.tessel.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.david.tessel.platform.account.ArenaClient
import dev.david.tessel.platform.account.ArenaException
import dev.david.tessel.platform.account.ArenaProfile
import dev.david.tessel.platform.account.arenaName
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun ArenaProfilePanel(client: ArenaClient?, sessionRevision: Int) = key(sessionRevision) {
    val c = Theme.colors
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    var reload by remember { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var created by remember { mutableStateOf<ArenaProfile?>(null) }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val state = arenaRead(client, reload) { profile() }
    val profile = created ?: if (state is ArenaRead.Ready) state.value else null

    Column(Modifier.fillMaxWidth().r4Panel().padding(8.dp).testTag("arena-profile-panel"),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FitText("Arena profile", 16f, c.ink, Modifier.fillMaxWidth(), true)
        when {
            profile != null -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.weight(1f)) {
                        FitText(profile.displayName, 15f, c.ink, Modifier.fillMaxWidth().testTag("arena-display-name"), true)
                        FitText(profile.playerId, 13f, c.accent, Modifier.fillMaxWidth().testTag("arena-player-id"))
                    }
                    DepotAction(if (copied) "Copied" else "Copy ID", {
                        clipboard?.setPrimaryClip(ClipData.newPlainText("TESSEL Player ID", profile.playerId))
                        copied = clipboard != null
                    }, Modifier.width(83.dp).height(32.dp).testTag("arena-copy-id"), enabled = clipboard != null)
                }
                FitText("Public player ID", 11f, c.ink2, Modifier.fillMaxWidth())
            }
            state is ArenaRead.Failure && state.status == 400 && client != null -> {
                FitText("Choose a permanent public display name.", 13f, c.ink2, Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BasicTextField(name, { name = it.uppercase(Locale.ROOT).take(20); error = "" },
                        Modifier.weight(1f).r4Panel(fill = c.raised).padding(6.dp).testTag("arena-profile-name")
                            .semantics { contentDescription = "Arena display name" },
                        enabled = !saving, singleLine = true, textStyle = Type.body.copy(color = c.ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                        cursorBrush = SolidColor(c.accent))
                    DepotAction("Create", {
                        if (!saving && arenaName.matches(name)) {
                            saving = true
                            error = ""
                            scope.launch {
                                try {
                                    created = client.profile(name)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: ArenaException) {
                                    if (e.status == 401) reload++ else error = when (e.status) {
                                        400 -> "Use 3\u201320 letters, numbers, underscores or hyphens."
                                        409 -> "That display name is taken."
                                        429 -> "Too many requests. Try again shortly."
                                        else -> "Arena profile is unavailable. Try again."
                                    }
                                } catch (_: Exception) {
                                    error = "Arena profile is unavailable. Try again."
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    }, Modifier.width(79.dp).height(32.dp).testTag("arena-profile-create"),
                        enabled = !saving && arenaName.matches(name), primary = true)
                }
                FitText(if (error.isBlank()) "3\u201320 letters, numbers, underscores or hyphens."
                    else error, 12f, if (error.isBlank()) c.ink2 else c.danger,
                    Modifier.fillMaxWidth().testTag("arena-profile-message"), maxLines = 2)
            }
            else -> {
                val note = when (state) {
                    ArenaRead.Offline -> "Arena profile is unavailable."
                    ArenaRead.SignIn -> "Sign in with Google using Account friends below."
                    ArenaRead.Loading -> "Loading Arena profile\u2026"
                    is ArenaRead.Failure -> if (state.status == 429) "Too many requests. Try again shortly."
                        else "Arena profile is unavailable. Try again."
                    is ArenaRead.Ready -> ""
                }
                FitText(note, 13f, c.ink2, Modifier.fillMaxWidth().testTag("arena-profile-message"), maxLines = 2)
                if (state is ArenaRead.Failure && state.status != 429) {
                    DepotAction("Retry", { reload++ }, Modifier.width(80.dp).height(30.dp).testTag("arena-profile-retry"))
                }
            }
        }
    }
}
