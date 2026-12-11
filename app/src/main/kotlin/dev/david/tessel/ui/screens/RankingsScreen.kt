package dev.david.tessel.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.platform.account.ArenaClient
import dev.david.tessel.platform.account.ArenaCompetitions
import dev.david.tessel.platform.account.ArenaEntry
import dev.david.tessel.platform.account.ArenaException
import dev.david.tessel.platform.account.ArenaPeriod
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.time.Instant
import java.util.Locale

private enum class RankingTab(val label: String) {
    CURRENT("Standings"), PREVIOUS("Previous"), REWARDS("Rewards")
}

private enum class ArenaWindow(val key: String, val label: String) {
    WEEKLY("weekly", "Weekly"), MONTHLY("monthly", "Monthly")
}

private data class ArenaHistoryIndex(val periods: ArenaCompetitions, val playerId: String?)

private enum class ArenaMode(val key: String, val label: String) {
    SOLO("solo", "Solo"), MULTIPLAYER("multiplayer", "Multiplayer")
}

internal sealed interface ArenaRead<out T> {
    data object Loading : ArenaRead<Nothing>
    data object Offline : ArenaRead<Nothing>
    data object SignIn : ArenaRead<Nothing>
    data class Failure(val status: Int?) : ArenaRead<Nothing>
    data class Ready<T>(val value: T) : ArenaRead<T>
}

@Composable
internal fun <T> arenaRead(
    client: ArenaClient?, requestKey: Any, read: suspend ArenaClient.() -> T,
): ArenaRead<T> {
    var state by remember(client, requestKey) { mutableStateOf<ArenaRead<T>>(ArenaRead.Loading) }
    if (client == null || !client.configured) return ArenaRead.Offline
    LaunchedEffect(client, requestKey) {
        try {
            state = if (client.signedIn()) ArenaRead.Ready(client.read()) else ArenaRead.SignIn
        } catch (e: CancellationException) {
            throw e
        } catch (e: ArenaException) {
            state = if (e.status == 401) ArenaRead.SignIn else ArenaRead.Failure(e.status)
        } catch (_: Exception) {
            state = ArenaRead.Failure(null)
        }
    }
    return state
}

@Composable
internal fun RankingsScreen(
    client: ArenaClient? = null, onProfile: (() -> Unit)? = null,
    clockSeconds: () -> Long = { System.currentTimeMillis() / 1_000 },
    onBack: () -> Unit,
) {
    val c = Theme.colors
    var tab by rememberSaveable { mutableStateOf(RankingTab.CURRENT) }
    var window by rememberSaveable { mutableStateOf(ArenaWindow.WEEKLY) }
    var mode by rememberSaveable { mutableStateOf(ArenaMode.SOLO) }
    var difficulty by rememberSaveable { mutableStateOf(Difficulty.NORMAL) }
    var reload by remember { mutableIntStateOf(0) }
    val difficultyKey = difficulty.name.lowercase(Locale.ROOT)
    BackHandler(onBack = onBack)

    AdaptiveMenu {
        Column(
            Modifier.fillMaxSize().background(c.ground).menuBackGesture(onBack)
                .padding(8.dp).testTag("rankings-screen"),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(Modifier.fillMaxWidth().height(38.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DepotAction("Home", onBack, Modifier.width(70.dp).fillMaxHeight().testTag("arena-home"))
                FitText("Global Rankings", 21f, c.ink, Modifier.weight(1f), bold = true)
                FitText("Test rankings", 13f, c.accent, Modifier.padding(end = 4.dp).testTag("arena-test-label"))
            }
            Segmented(RankingTab.entries.map { it.label }, tab.ordinal, { tab = RankingTab.entries[it] })
            if (tab != RankingTab.REWARDS) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Segmented(ArenaWindow.entries.map { it.label }, window.ordinal, { window = ArenaWindow.entries[it] },
                        Modifier.weight(.85f))
                    Segmented(Difficulty.entries.map { it.name.lowercase(Locale.ROOT).replaceFirstChar(Char::uppercaseChar) },
                        difficulty.ordinal, { difficulty = Difficulty.entries[it] }, Modifier.weight(1.50f))
                    Segmented(ArenaMode.entries.map { it.label }, mode.ordinal, { mode = ArenaMode.entries[it] }, Modifier.weight(1f))
                }
            }

            val retry: () -> Unit = { reload++ }
            Column(Modifier.weight(1f).fillMaxWidth().r4Panel().padding(6.dp).testTag("arena-panel"),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (tab) {
                    RankingTab.CURRENT -> {
                        val state = arenaRead(client, listOf(window, difficulty, mode, reload)) {
                            delay(150)
                            leaderboard(window.key, difficultyKey, mode.key)
                        }
                        if (state is ArenaRead.Ready) {
                            val board = state.value
                            BoardTable(board.period, board.entries, board.self, board.totalPlayers, clockSeconds, board.generatedAt)
                        } else ArenaLoading(state, onProfile, retry)
                    }
                    RankingTab.PREVIOUS -> PastArenaBoards(client, window, "$difficultyKey/${mode.key}", reload,
                        clockSeconds, onProfile, retry)
                    RankingTab.REWARDS -> {
                        val state = arenaRead(client, reload) { rewards() }
                        if (state is ArenaRead.Ready) {
                            FitText("Competitive rewards are disabled", 19f, c.ink,
                                Modifier.fillMaxWidth().testTag("arena-rewards-disabled"), true)
                            FitText("Test scores use client-reported runs. Rewards require verified results.", 14f, c.ink2,
                                Modifier.fillMaxWidth(), maxLines = 2)
                        } else ArenaLoading(state, onProfile, retry)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.PastArenaBoards(
    client: ArenaClient?, window: ArenaWindow, boardKey: String, reload: Int,
    clockSeconds: () -> Long, onProfile: (() -> Unit)?, retry: () -> Unit,
) {
    val c = Theme.colors
    val history = arenaRead(client, reload) {
        val periods = competitions()
        val playerId = if (periods.recentFinalized.isEmpty()) null else {
            try {
                profile().playerId
            } catch (e: ArenaException) {
                if (e.status == 400) null else throw e
            }
        }
        ArenaHistoryIndex(periods, playerId)
    }
    if (history !is ArenaRead.Ready) {
        ArenaLoading(history, onProfile, retry)
        return
    }
    val periods = history.value.periods.recentFinalized.filter { it.kind == window.key }
    if (periods.isEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            FitText("No finalized ${window.label.lowercase(Locale.ROOT)} results yet.", 16f, c.ink2,
                Modifier.testTag("arena-history-empty"))
        }
        return
    }
    var chosen by rememberSaveable(window) { mutableStateOf<String?>(null) }
    val key = periods.firstOrNull { it.key == chosen }?.key ?: periods.first().key
    LazyRow(Modifier.fillMaxWidth().testTag("arena-history-periods"), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items(periods, key = { it.key }) { period ->
            SmallButton(period.key, { chosen = period.key }, Modifier.width(103.dp).height(28.dp)
                .testTag("arena-period-${period.key}"), active = key == period.key)
        }
    }

    val state = arenaRead(client, listOf(key, reload)) { results(key) }
    if (state is ArenaRead.Ready) {
        val board = state.value.boards[boardKey]
        val entries = board?.entries.orEmpty()
        val player = history.value.playerId
        BoardTable(state.value.period, entries, entries.firstOrNull { it.playerId == player },
            board?.totalPlayers ?: 0, clockSeconds)
    } else ArenaLoading(state, onProfile, retry, forHistory = true)
}

@Composable
private fun ColumnScope.BoardTable(
    period: ArenaPeriod, entries: List<ArenaEntry>, self: ArenaEntry?, totalPlayers: Int,
    clockSeconds: () -> Long, generatedAt: Instant? = null,
) {
    val c = Theme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FitText(period.key, 14f, c.accent, Modifier.weight(1f), true)
        val deadline = if (period.status == "finalized") "Finalized" else {
            val receivedAt = remember(period.key, generatedAt) { SystemClock.elapsedRealtime() }
            val seconds by produceState(generatedAt?.epochSecond ?: clockSeconds(), period.endsAt, generatedAt) {
                while (true) {
                    value = generatedAt?.let { it.epochSecond + (SystemClock.elapsedRealtime() - receivedAt) / 1_000 }
                        ?: clockSeconds()
                    delay(1_000)
                }
            }
            countdown(period.endsAt, seconds)
        }
        FitText(deadline, 12f, c.ink2, Modifier.testTag("arena-countdown"))
    }
    StandingRow("Rank", "Player", "Score", "Stage", header = true)
    if (entries.isEmpty()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            FitText("No ranked runs for this board yet.", 16f, c.ink2, Modifier.testTag("arena-board-empty"))
        }
    } else {
        key(period.key, entries) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("arena-standings"), rememberLazyListState(),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(entries, key = { it.rank }) { entry ->
                    StandingRow("#${entry.rank}", entry.displayName, formatArenaScore(entry.score), entry.stage.toString(),
                        first = entry.rank == 1, modifier = Modifier.testTag("arena-rank-${entry.rank}"))
                }
            }
        }
    }

    if (self != null) {
        StandingRow("#${self.rank}", "You \u00b7 ${self.displayName}", formatArenaScore(self.score), self.stage.toString(),
            modifier = Modifier.r4Panel(c.accent, c.raised).testTag("arena-own-rank"))
    } else if (period.status != "finalized") {
        FitText("Your rank \u00b7 No eligible run", 12f, c.ink2, Modifier.fillMaxWidth().testTag("arena-no-own-rank"))
    }
    if (totalPlayers > entries.size) {
        FitText("Top ${entries.size} of $totalPlayers players", 11f, c.ink2, Modifier.fillMaxWidth())
    }
}

@Composable
private fun StandingRow(
    rank: String, alias: String, score: String, stage: String, modifier: Modifier = Modifier,
    header: Boolean = false, first: Boolean = false,
) {
    val c = Theme.colors
    val color = if (header) c.ink2 else c.ink
    Row(modifier.fillMaxWidth().height(if (header) 23.dp else 29.dp)
        .then(if (header) Modifier else Modifier.background(c.raised.copy(alpha = .46f)))
        .padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        FitText(rank, 13f, if (first) c.coin else color, Modifier.weight(.16f), bold = header || first)
        FitText(alias, 14f, color, Modifier.weight(.44f), bold = header)
        FitText(score, 14f, color, Modifier.weight(.24f), bold = header)
        FitText(stage, 14f, color, Modifier.weight(.16f), bold = header)
    }
}

@Composable
private fun ColumnScope.ArenaLoading(
    state: ArenaRead<*>, onProfile: (() -> Unit)?, retry: () -> Unit, forHistory: Boolean = false,
) {
    val c = Theme.colors
    val message = when (state) {
        ArenaRead.Loading -> "Loading Arena\u2026"
        ArenaRead.Offline -> "Online rankings are unavailable. Offline campaigns are available."
        ArenaRead.SignIn -> "Sign in through Profile to open Arena rankings."
        is ArenaRead.Failure -> when (state.status) {
            429 -> "Too many requests. Try again shortly."
            404, 409 -> if (forHistory) "These results are not available yet." else "Arena is unavailable. Try again."
            else -> "Arena is unavailable. Try again."
        }
        is ArenaRead.Ready -> return
    }
    Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        FitText(message, 16f, c.ink2, Modifier.testTag("arena-state"), maxLines = 2)
        if (state == ArenaRead.SignIn && onProfile != null) {
            DepotAction("Open Profile", onProfile, Modifier.width(129.dp).height(34.dp).testTag("arena-sign-in"))
        } else if (state is ArenaRead.Failure && state.status != 429) {
            DepotAction("Retry", retry, Modifier.width(99.dp).height(34.dp).testTag("arena-retry"))
        }
    }
}

private fun formatArenaScore(score: Long): String = String.format(Locale.US, "%,d", score)

internal fun countdown(endsAt: Instant, nowSeconds: Long): String {
    val remaining = (endsAt.epochSecond - nowSeconds).coerceAtLeast(0)
    if (remaining == 0L) return "Period ended"
    val days = remaining / 86_400
    val clock = String.format(Locale.ROOT, "%02d:%02d:%02d", remaining / 3_600 % 24, remaining / 60 % 60, remaining % 60)
    return if (days > 0) "Ends in ${days}d $clock" else "Ends in $clock"
}
