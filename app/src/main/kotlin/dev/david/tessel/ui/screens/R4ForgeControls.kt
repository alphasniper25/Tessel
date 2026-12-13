package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalCondition
import dev.david.tessel.core.equipment.ArsenalForgeAction
import dev.david.tessel.core.equipment.ArsenalForgeQuote
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun ForgeControls(
    item: ArsenalItem?, quotes: Map<ArsenalForgeAction, ArsenalForgeQuote>, ledger: Ledger, busy: Boolean,
    modifier: Modifier, reveal: Modifier, sandbox: Boolean, onAction: (ArsenalForgeQuote) -> Unit,
    lock: (Int, Boolean) -> Unit, unlockAll: () -> Unit, management: @Composable () -> Unit,
) {
    val c = Theme.colors
    Column(modifier.r4Panel().padding(5.dp).testTag("r4-forge"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FitText("Modifiers", 14f, c.ink, Modifier.fillMaxWidth(), true)
        if (item == null) {
            FitText("Select equipment to forge.", 13f, c.ink2)
            return
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rowHeight = (maxHeight / ArsenalRarity.MYTHIC.modifierCapacity).coerceAtMost(34.dp)
            Column(Modifier.fillMaxWidth().r4Panel(fill = c.raised).padding(horizontal = 4.dp)
                .then(reveal).testTag("forge-inspector")) {
                repeat(item.modifierCapacity) { index ->
                    ForgeModifierRow(item, index, !busy && !item.broken, Modifier.height(rowHeight), lock)
                }
            }
        }
        val reroll = quotes[ArsenalForgeAction.REROLL]
        val issue = reroll?.let { forgeIssue(it, ledger, sandbox) }
        val risk = reroll?.breakChanceBp ?: 0
        when {
            risk > 0 -> FitText("${forgePercent(risk)} permanent loss risk", 12f, c.danger,
                Modifier.fillMaxWidth().testTag("forge-risk"), true)
            issue != null -> FitText(issue, 11f, if (item.broken) c.danger else c.ink2, Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ForgeActionButton(reroll, ArsenalForgeAction.REROLL, ledger, busy, Modifier.weight(1f), sandbox, onAction)
            ForgeActionButton(quotes[ArsenalForgeAction.REPAIR], ArsenalForgeAction.REPAIR, ledger, busy,
                Modifier.weight(1f), sandbox, onAction)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ForgeActionButton(quotes[ArsenalForgeAction.DISMANTLE], ArsenalForgeAction.DISMANTLE, ledger, busy,
                Modifier.weight(1f), sandbox, onAction)
            DepotAction("Unlock all", unlockAll, Modifier.weight(1f).height(30.dp).testTag("forge-unlock-all"),
                enabled = !busy && !item.broken && item.modifiers.any { it.locked })
        }
        management()
    }
}

@Composable
private fun ForgeModifierRow(item: ArsenalItem, index: Int, enabled: Boolean, modifier: Modifier, lock: (Int, Boolean) -> Unit) {
    val c = Theme.colors
    val current = item.modifiers.getOrNull(index)
    Column(modifier.fillMaxWidth().testTag("forge-modifier-$index")) {
        if (index > 0) Canvas(Modifier.fillMaxWidth().height(1.dp)) { drawRect(c.line) }
        if (current == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                FitText("Empty slot", 11f, c.ink2, Modifier.testTag("forge-empty-$index"))
            }
        } else {
            Row(Modifier.weight(1f).fillMaxWidth().testTag("forge-lock-$index")
                .toggleable(current.locked, enabled = enabled, role = Role.Checkbox) { lock(index, it) }
                .semantics {
                    contentDescription = if (current.locked) "Unlock ${current.stat.title}" else "Lock ${current.stat.title}"
                    stateDescription = if (current.locked) "Locked" else "Unlocked"
                },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                FitText(current.stat.title, 12f, c.ink, Modifier.weight(1f))
                FitText(current.stat.formatValue(current.value).removeSuffix(" ${current.stat.title}"), 12f,
                    arsenalRarityTint(item.rarity), bold = true)
                ForgeLockIcon(current.locked, enabled)
            }
        }
    }
}

@Composable
private fun ForgeLockIcon(locked: Boolean, enabled: Boolean) {
    val c = Theme.colors
    Canvas(Modifier.size(16.dp)) {
        val ink = if (!enabled) c.ink3 else if (locked) c.accent else c.ink2
        val stroke = Stroke(width = size.width * .095f)
        if (locked) {
            drawArc(ink, 180f, 180f, false, Offset(size.width * .28f, size.height * .12f),
                Size(size.width * .44f, size.height * .46f), style = stroke)
            drawLine(ink, Offset(size.width * .28f, size.height * .35f), Offset(size.width * .28f, size.height * .49f), stroke.width)
            drawLine(ink, Offset(size.width * .72f, size.height * .35f), Offset(size.width * .72f, size.height * .49f), stroke.width)
        } else {
            drawArc(ink, 180f, 180f, false, Offset(size.width * .40f, size.height * .06f),
                Size(size.width * .44f, size.height * .46f), style = stroke)
            drawLine(ink, Offset(size.width * .40f, size.height * .29f), Offset(size.width * .40f, size.height * .49f), stroke.width)
        }
        drawRoundRect(ink, Offset(size.width * .19f, size.height * .50f), Size(size.width * .62f, size.height * .40f))
        drawCircle(c.raised, size.width * .07f, Offset(size.width * .50f, size.height * .68f))
    }
}

@Composable
internal fun ForgeDurability(item: ArsenalItem) {
    val c = Theme.colors
    val maximum = item.rarity.forgeDurability.coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(4.dp).testTag("forge-durability-pips")) {
        val pitch = size.width / maximum
        val width = (pitch - 1.dp.toPx()).coerceAtLeast(.4f)
        for (index in 0 until maximum) {
            val tint = when {
                index < item.durability -> c.accent
                item.condition == ArsenalCondition.BROKEN -> c.danger.copy(alpha = .35f)
                else -> c.line
            }
            drawRect(tint, Offset(index * pitch, 0f), Size(width, size.height))
        }
    }
}

@Composable
private fun ForgeActionButton(
    quote: ArsenalForgeQuote?, action: ArsenalForgeAction, ledger: Ledger, busy: Boolean,
    modifier: Modifier, sandbox: Boolean, perform: (ArsenalForgeQuote) -> Unit,
) {
    val issue = quote?.let { forgeIssue(it, ledger, sandbox) }
    val label = when (action) {
        ArsenalForgeAction.REROLL -> "REROLL"
        ArsenalForgeAction.REPAIR -> "Repair"
        ArsenalForgeAction.DISMANTLE -> "Dismantle"
    }
    val caption = if (quote != null && (quote.blocked == null || action != ArsenalForgeAction.DISMANTLE)) {
        "$label \u00b7 ${forgeAmounts(quote)}"
    } else label
    DepotAction(caption, { if (quote != null) perform(quote) }, modifier.height(30.dp)
        .testTag("forge-action-${action.name.lowercase()}").semantics { if (issue != null) stateDescription = issue },
        enabled = quote != null && issue == null && !busy,
        primary = action == ArsenalForgeAction.REROLL || action == ArsenalForgeAction.REPAIR && quote?.item?.broken == true)
}

@Composable
internal fun ForgeDismantleReview(
    quote: ArsenalForgeQuote, issue: String?, txn: R4Transactions, close: () -> Unit, confirm: () -> Unit,
) {
    val c = Theme.colors
    R4Modal("Confirm dismantle", close, wide = true, widthFraction = .58f, heightFraction = .62f) {
        FitText(quote.item.title, 19f, arsenalRarityTint(quote.item.rarity), Modifier.fillMaxWidth(), true)
        FitText(forgeAmounts(quote), 16f, c.ink, Modifier.fillMaxWidth(), true)
        FitText("Dismantling permanently removes this item.", 14f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        R4Message(issue.orEmpty())
        R4Message(txn.message)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DepotAction("Cancel", close, Modifier.weight(1f).height(38.dp), enabled = !txn.busy)
            DepotAction("Dismantle", confirm, Modifier.weight(1f).height(38.dp).testTag("forge-confirm"),
                enabled = issue == null && !txn.busy, primary = true)
        }
    }
}

@Composable
internal fun ForgeTestTools(
    item: ArsenalItem?, store: ArsenalStore, txn: R4Transactions, close: () -> Unit, selected: (Long) -> Unit,
) {
    val c = Theme.colors
    var grade by rememberSaveable { mutableStateOf(item?.rarity ?: ArsenalRarity.COMMON) }
    fun generate(rarity: ArsenalRarity?, count: Int? = null, max: Boolean = false) {
        val slot = if (rarity == null) null else item?.slot ?: ArsenalSlot.ENGINE
        txn.run({ store.generateForgeTestItem(slot, rarity, count, max) }) { generated ->
            if (generated != null) selected(generated.id) else txn.message = "Could not generate test equipment."
        }
    }
    R4Modal("Forge test tools", close, wide = true, widthFraction = .78f) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FitText("Disposable inventory · Unlimited Gold and Gems", 14f, c.accent, Modifier.fillMaxWidth(), true)
            Segmented(ArsenalRarity.entries.map { it.title }, grade.ordinal, { grade = ArsenalRarity.entries[it] })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DepotAction("Random item", { generate(null) }, Modifier.weight(1f).height(42.dp).testTag("forge-dev-random"), enabled = !txn.busy)
                DepotAction("Selected rarity", { generate(grade) }, Modifier.weight(1f).height(42.dp).testTag("forge-dev-rarity"), enabled = !txn.busy)
                DepotAction("Empty modifiers", { generate(grade, count = 0) }, Modifier.weight(1f).height(42.dp).testTag("forge-dev-empty"), enabled = !txn.busy)
                DepotAction("Maximum rolls", { generate(grade, grade.modifierCapacity, max = true) },
                    Modifier.weight(1f).height(42.dp).testTag("forge-dev-max"), enabled = !txn.busy)
            }
            if (item != null) {
                FitText("${item.title} · Durability ${item.durability} / ${item.rarity.forgeDurability}",
                    14f, c.ink, Modifier.fillMaxWidth(), true)
                fun change(durability: Int, broken: Boolean) {
                    txn.save({ store.configureForgeTestItem(item.id, durability, broken) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DepotAction("−1 durability", { change(item.durability - 1, item.broken) }, Modifier.weight(1f).height(40.dp),
                        enabled = !txn.busy && item.durability > 0)
                    DepotAction("+1 durability", { change(item.durability + 1, item.broken) }, Modifier.weight(1f).height(40.dp),
                        enabled = !txn.busy && item.durability < item.rarity.forgeDurability)
                    DepotAction("Last safe", { change(1, false) }, Modifier.weight(1f).height(40.dp).testTag("forge-dev-last-safe"),
                        enabled = !txn.busy && item.rarity.forgeDurability >= 1)
                    DepotAction("Set to zero", { change(0, false) }, Modifier.weight(1f).height(40.dp).testTag("forge-dev-zero"), enabled = !txn.busy)
                    DepotAction("Force break", { change(0, true) }, Modifier.weight(1f).height(40.dp).testTag("forge-dev-break"), enabled = !txn.busy)
                }
            }
            R4Message(txn.message)
        }
    }
}

internal fun forgeIssue(quote: ArsenalForgeQuote, ledger: Ledger, sandbox: Boolean = false): String? =
    quote.blocked ?: when {
        !sandbox && ((quote.gold > 0 && ledger.infiniteGold) || (quote.gems > 0 && ledger.infiniteGems)) ->
            "Turn off the test wallet to pay for Forge changes."
        !ledger.canSpendAccount(DepotCurrency.GOLD, quote.gold) -> "Need ${quote.gold - ledger.gold} more Gold."
        !ledger.canSpendAccount(DepotCurrency.GEMS, quote.gems) -> "Need ${quote.gems - ledger.gems} more Gems."
        else -> null
    }

private fun forgeAmounts(quote: ArsenalForgeQuote): String {
    val reward = quote.action == ArsenalForgeAction.DISMANTLE
    val gold = if (reward) quote.goldReward else quote.gold
    val gems = if (reward) quote.gemReward else quote.gems
    val amount = listOfNotNull(
        gold.takeIf { it > 0 }?.let { "$it Gold" },
        gems.takeIf { it > 0 }?.let { if (it == 1) "1 Gem" else "$it Gems" },
    ).joinToString(" + ")
    return if (amount.isBlank()) {
        if (reward) "No payout" else "Free"
    } else amount
}

private fun forgePercent(basisPoints: Int): String {
    val whole = basisPoints / 100
    val fraction = (basisPoints % 100).toString().padStart(2, '0').trimEnd('0')
    return if (fraction.isEmpty()) "$whole%" else "$whole.$fraction%"
}
