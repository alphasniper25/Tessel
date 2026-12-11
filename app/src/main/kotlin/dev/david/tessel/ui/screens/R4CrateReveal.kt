package dev.david.tessel.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.delay

/** Renders a purchase receipt. Moving between phases never changes the receipt or the rewards. */
@Composable
internal fun R4CrateReveal(
    design: CrateDesign,
    rewards: List<ArsenalItem>,
    busy: Boolean,
    message: String,
    separateWindow: Boolean = true,
    onClose: () -> Unit,
) {
    val receiptId = rewards.firstOrNull()?.id ?: return
    var index by rememberSaveable(receiptId) { mutableIntStateOf(0) }
    var selected by rememberSaveable(receiptId) { mutableIntStateOf(0) }
    var fast by remember(receiptId, index) { mutableStateOf(false) }
    val complete = index >= rewards.size
    val current = rewards.getOrNull(index)
    val motion = remember(receiptId, index) { Animatable(0f) }
    LaunchedEffect(receiptId, index, fast) {
        if (current != null) {
            val duration = when {
                fast -> 85
                rewards.size == 1 -> 740
                else -> 390
            }
            motion.animateTo(1f, tween(durationMillis = duration, easing = FastOutSlowInEasing))
            if (!fast && rewards.size > 1) delay(170)
            index++
        }
    }

    val c = Theme.colors
    val panel: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth(.90f).fillMaxHeight(.90f).r4Panel().padding(10.dp)
                .testTag("r4-crate-reveal"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    FitText(if (complete) "CRATE REWARDS" else design.title.uppercase(), 19f, c.ink,
                        Modifier.fillMaxWidth(), bold = true)
                    FitText(if (complete) "${rewards.size} equipment received" else "Opening ${index + 1} of ${rewards.size}",
                        13f, c.ink2, Modifier.fillMaxWidth())
                }
                DepotAction(if (complete) "Close" else if (rewards.size == 1) "Skip" else "Skip All", {
                    if (complete) onClose() else index = rewards.size
                }, Modifier.width(91.dp).height(38.dp).testTag(if (complete) "r4-crate-close" else "r4-crate-skip"),
                    enabled = !busy)
            }
            if (complete) {
                R4CrateCollection(rewards, selected.coerceIn(rewards.indices), { selected = it },
                    Modifier.weight(1f).fillMaxWidth())
            } else if (current != null) {
                val rewardAlpha = ((motion.value - .42f) / .48f).coerceIn(0f, 1f)
                val tint = arsenalRarityTint(current.rarity)
                Row(
                    Modifier.weight(1f).fillMaxWidth().r4Panel()
                        .clickable(onClickLabel = "Speed up reveal", role = Role.Button) { fast = true }
                        .testTag("r4-crate-animation").padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        R4CrateArt(design, Modifier.size(minOf(maxWidth, maxHeight, 180.dp)), opening = motion.value)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            if (rewardAlpha > 0f) {
                                R4GearIcon(current, Modifier.size(minOf(maxWidth, maxHeight, 124.dp))
                                    .graphicsLayer {
                                        alpha = rewardAlpha
                                        scaleX = .65f + .35f * rewardAlpha
                                        scaleY = scaleX
                                    })
                            }
                        }
                        if (rewardAlpha > 0f) {
                            FitText(current.title, 19f, c.ink, bold = true, maxLines = 2)
                            FitText(current.rarity.title, 14f, tint, bold = true)
                        }
                    }
                }
                DepotAction("Speed up", { fast = true }, Modifier.fillMaxWidth().height(38.dp).testTag("r4-crate-speed-up"))
            }
            if (complete) R4Message(message)
        }
    }
    if (separateWindow) {
        Dialog(onDismissRequest = {
            if (!complete) index = rewards.size
        }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false), content = panel)
    } else {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)), contentAlignment = Alignment.Center) {
            panel()
        }
    }
}

@Composable
private fun R4CrateCollection(
    rewards: List<ArsenalItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier,
) {
    val c = Theme.colors
    val item = rewards[selected]
    Row(modifier.testTag("r4-crate-collection"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (rewards.size == 1) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().r4Panel(arsenalRarityTint(item.rarity)),
                contentAlignment = Alignment.Center) {
                R4GearIcon(item, Modifier.size(minOf(maxWidth, maxHeight, 180.dp)).testTag("r4-crate-reward-${item.id}"))
            }
        } else {
            Column(Modifier.weight(1.7f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (row in rewards.indices.chunked(5)) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (position in row) {
                            val reward = rewards[position]
                            val tint = arsenalRarityTint(reward.rarity)
                            Column(
                                Modifier.weight(1f).fillMaxHeight().r4Panel(if (selected == position) c.accent else tint)
                                    .clickable(role = Role.Button) { onSelect(position) }
                                    .testTag("r4-crate-reward-${reward.id}").padding(4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    R4GearIcon(reward, Modifier.size(minOf(maxWidth, maxHeight, 52.dp)))
                                }
                                FitText(reward.rarity.title, 10f, tint, maxLines = 1)
                                FitText(reward.title, 11f, c.ink, bold = true, maxLines = 2)
                            }
                        }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxHeight().r4Panel().verticalScroll(rememberScrollState()).padding(7.dp)
                .testTag("r4-crate-inspector-${item.id}"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            R4ItemDetails(item, showPassiveHeading = true)
        }
    }
}
