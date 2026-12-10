package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun R4Account(
    title: String, ledger: Ledger, onBack: () -> Unit, tag: String,
    busy: Boolean = false, onHome: () -> Unit = onBack, header: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Theme.colors
    val close = { if (!busy) onBack() }
    BackHandler(onBack = close)
    AdaptiveMenu {
        Column(
            Modifier.fillMaxSize().background(c.ground).menuBackGesture(close)
                .padding(horizontal = 12.dp, vertical = 7.dp).testTag(tag),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (header != null) header() else AccountHeader(title, ledger) { if (!busy) onHome() }
            content()
        }
    }
}

@Composable
internal fun Modifier.r4Panel(outline: Color = Theme.colors.line, fill: Color = Theme.colors.surface): Modifier {
    val shape = RoundedCornerShape(9.dp)
    return clip(shape).background(fill).border(1.dp, outline, shape)
}

@Composable
internal fun R4GearCard(
    item: ArsenalItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    favorite: Boolean = false,
    enabled: Boolean = true,
    status: String = "${item.rarity.title} · ${item.slot.title}",
    iconSize: Dp = 34.dp,
) {
    val c = Theme.colors
    val tint = arsenalRarityTint(item.rarity)
    Box(
        modifier.r4Panel(outline = if (selected) c.accent else tint)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(4.dp),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                R4GearIcon(item, Modifier.size(iconSize))
            }
            FitText(item.title, 13f, c.ink, bold = true, maxLines = 2)
            FitText(status, 11f, if (enabled) tint else c.ink2, maxLines = 2)
        }
        if (favorite) FitText("★", 15f, c.coin, Modifier.align(Alignment.TopEnd))
    }
}

internal fun ArsenalItem.modifierSummary(): String {
    if (!archetype.gameplay) return "Visual equipment"
    val first = modifiers.firstOrNull() ?: return "No modifiers"
    val more = if (modifiers.size > 1) " · +${modifiers.size - 1} more" else ""
    return first.stat.formatValue(first.value) + more
}

@Composable
internal fun R4ItemDetails(
    item: ArsenalItem, iconSize: Dp = 39.dp, showPassiveHeading: Boolean = false, showModifiers: Boolean = true,
) {
    val c = Theme.colors
    val tint = arsenalRarityTint(item.rarity)
    FitText(item.slot.title.uppercase(), 12f, c.ink2, Modifier.fillMaxWidth(), true)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        R4GearIcon(item, Modifier.size(iconSize))
        Column(Modifier.weight(1f)) {
            FitText(item.title, 20f, tint, Modifier.fillMaxWidth(), true, maxLines = 2)
            FitText("${item.rarity.title} equipment", 13f, c.ink2, Modifier.fillMaxWidth())
        }
    }
    if (item.testOnly) FitText("Test equipment", 12f, c.ink2, Modifier.fillMaxWidth())
    if (!showModifiers) return
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    if (!item.archetype.gameplay) {
        FitText("Visual equipment", 16f, c.accent, Modifier.fillMaxWidth())
        return
    }
    if (showPassiveHeading) FitText("Innate passive bonuses", 13f, c.ink, Modifier.fillMaxWidth(), bold = true)
    for (passive in item.archetype.innatePassives) {
        FitText(passive.label(), 14f, c.accent, Modifier.fillMaxWidth(), maxLines = 2)
    }
    if (item.modifiers.isEmpty()) FitText("No modifiers", 13f, c.ink2, Modifier.fillMaxWidth())
    for (modifier in item.modifiers) {
        FitText(modifier.stat.formatValue(modifier.value), 14f, c.accent, Modifier.fillMaxWidth(), maxLines = 2)
        modifier.legacyAffinity?.let { affinity ->
            FitText("${affinity.stat.formatValue(modifier.value)} for ${affinity.title}",
                12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        }
    }
}

@Composable
internal fun R4Price(amount: Int, currency: DepotCurrency, modifier: Modifier = Modifier) {
    val tint = depotTint(currency)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(if (currency == DepotCurrency.GOLD) DepotGlyph.GOLD else DepotGlyph.GEM, tint, Modifier.size(18.dp))
        val label = if (amount == 1 && currency == DepotCurrency.GEMS) "Gem" else currency.label
        FitText("$amount $label", 15f, tint, Modifier.weight(1f, fill = false), true)
    }
}

@Composable
internal fun R4Modal(
    title: String,
    onClose: () -> Unit,
    wide: Boolean = false,
    widthFraction: Float = if (wide) .82f else .54f,
    heightFraction: Float = .82f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Theme.colors
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth(widthFraction).then(
                if (wide) Modifier.fillMaxHeight(heightFraction) else Modifier.heightIn(max = 320.dp),
            ).r4Panel().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FitText(title.uppercase(), 19f, c.ink, Modifier.weight(1f), true, maxLines = 2)
                DepotAction("Close", onClose, Modifier.width(64.dp).height(36.dp))
            }
            content()
        }
    }
}

@Stable
internal class R4Transactions(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")

    fun <T> run(change: () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch {
            try {
                done(withContext(Dispatchers.IO) { change() })
            } finally {
                busy = false
            }
        }
    }

    fun save(change: () -> Boolean, done: () -> Unit = {}) = run(change) { saved ->
        if (saved) done() else message = "Could not save your equipment. Try again."
    }
}

@Composable
internal fun rememberR4Transactions(): R4Transactions {
    val scope = rememberCoroutineScope()
    return remember(scope) { R4Transactions(scope) }
}

@Composable
internal fun R4Message(message: String) {
    if (message.isNotBlank()) FitText(message, 13f, Theme.colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
}
