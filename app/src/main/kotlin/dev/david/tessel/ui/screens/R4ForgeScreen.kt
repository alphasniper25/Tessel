package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.DepotCurrency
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
internal fun R4ForgeScreen(
    store: ArsenalStore,
    ledger: Ledger,
    onBack: () -> Unit,
    onHome: () -> Unit = onBack,
    developer: Boolean = false,
) {
    val c = Theme.colors
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    val sort = rememberGearSort()
    val grid = rememberLazyGridState()
    var favorites by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var grouped by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableLongStateOf(0L) }
    var confirmation by remember { mutableStateOf<ArsenalForgeQuote?>(null) }
    var testTools by rememberSaveable { mutableStateOf(false) }
    val lab = BuildConfig.DEBUG && developer

    val listed = remember(inventory, favorites, category, grouped, sort.rarity, sort.shuffleSeed) {
        val slot = ArsenalSlot.base.getOrNull(category - 1)
        val matching = inventory.filtered(favoriteOnly = favorites).filter { slot == null || it.slot.parentCategory == slot }
        val ordered = sortGear(matching, sort.rarity, groupEffects = false, shuffleSeed = sort.shuffleSeed)
        if (grouped) ordered.sortedBy { it.slot.parentCategory.id } else ordered
    }
    val item = listed.firstOrNull { it.id == selected } ?: listed.firstOrNull()
    val quotes = remember(inventory, item, ledger) {
        if (item == null) emptyMap() else ArsenalForgeAction.entries.mapNotNull { action ->
            store.forgeQuote(item.id, action)?.let { action to it }
        }.toMap()
    }

    R4Account("Forge", ledger, onBack, "r4-forge", txn.busy, onHome) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(
                Modifier.weight(.48f).fillMaxHeight().r4Panel().padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallButton("Favorites", {
                        favorites = true
                        grid.requestScrollToItem(0)
                    }, Modifier.weight(.87f).height(36.dp).testTag("forge-favorites")
                        .semantics { this.selected = favorites }, active = favorites, enabled = !txn.busy)
                    SmallButton("All", {
                        favorites = false
                        grid.requestScrollToItem(0)
                    }, Modifier.weight(.59f).height(36.dp).testTag("forge-all")
                        .semantics { this.selected = !favorites }, active = !favorites, enabled = !txn.busy)
                    SmallButton(sort.rarity.label, {
                        sort.cycleRarity()
                        grid.requestScrollToItem(0)
                    }, Modifier.weight(1.15f).height(36.dp).testTag("forge-sort-rarity"), enabled = !txn.busy)
                    SmallButton(if (grouped) "Type: Grouped" else "Type: Off", {
                        grouped = !grouped
                        grid.requestScrollToItem(0)
                    }, Modifier.weight(1f).height(36.dp).testTag("forge-sort-type"), active = grouped, enabled = !txn.busy)
                }
                Segmented(listOf("All slots") + ArsenalSlot.base.map { it.title }, category, {
                    if (!txn.busy) {
                        category = it
                        grid.requestScrollToItem(0)
                    }
                }, Modifier.testTag("forge-categories"))
                if (listed.isEmpty()) {
                    FitText(if (favorites) "No favorites match this filter." else "No equipment in this category.",
                        14f, c.ink2, Modifier.weight(1f), maxLines = 2)
                } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val cell = ((maxHeight - 4.dp) / 2f).coerceIn(62.dp, 104.dp)
                    LazyVerticalGrid(
                        GridCells.Fixed(3), Modifier.fillMaxSize().testTag("forge-items"), state = grid,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(listed, key = { it.id }) { shown ->
                            val assigned = inventory.presets.any { shown.id in it.slots.values }
                            val status = when {
                                shown.cracked -> "Cracked · ${shown.rarity.title}"
                                assigned -> "Preset · ${shown.rarity.title}"
                                else -> "${shown.rarity.title} · ${shown.slot.title}"
                            }
                            R4GearCard(shown, { selected = shown.id; txn.message = "" },
                                Modifier.fillMaxWidth().height(cell).testTag("forge-item-${shown.id}"),
                                selected = item?.id == shown.id, favorite = shown.id in inventory.favorites,
                                enabled = !txn.busy, status = status)
                        }
                    }
                }
                if (lab) DepotAction("Forge test tools", { testTools = true },
                    Modifier.fillMaxWidth().height(38.dp).testTag("forge-test-tools"), enabled = !txn.busy)
            }
            Column(
                Modifier.weight(.52f).fillMaxHeight().r4Panel().padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (item == null) {
                    FitText("Select equipment to inspect its modifiers.", 16f, c.ink2, Modifier.weight(1f), maxLines = 2)
                } else {
                    val favorite = item.id in inventory.favorites
                    val assignments = inventory.presets.filter { item.id in it.slots.values }.map { it.name }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FitText(if (item.cracked) "Cracked · Repair required" else
                            "Durability ${item.durability} / ${item.rarity.forgeDurability}",
                            14f, if (item.cracked) c.danger else c.ink, Modifier.weight(1f).testTag("forge-durability"), true)
                        DepotAction(if (favorite) "★ Favorite" else "Favorite", {
                            txn.save({ store.setFavorite(item.id, !favorite) })
                        }, Modifier.width(90.dp).height(36.dp).testTag("forge-favorite"), enabled = !txn.busy)
                    }
                    key(item.id) {
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("forge-inspector"),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            R4ItemDetails(item, iconSize = 34.dp, showPassiveHeading = true, showModifiers = false)
                            if (item.testOnly) FitText("Test equipment", 12f, c.accent, Modifier.fillMaxWidth(), true)
                            if (assignments.isNotEmpty()) {
                                FitText("${if (item.cracked) "Inactive in" else "Assigned to"} ${assignments.joinToString()}",
                                    12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                            }
                            if (item.archetype.gameplay) {
                                ForgeModifiers(item, txn.busy) { index, locked ->
                                    txn.save({ store.setModifierLocked(item.id, index, locked) })
                                }
                            }
                        }
                    }
                    val reroll = quotes[ArsenalForgeAction.REROLL]
                    val explanation = reroll?.blocked ?: when {
                        item.cracked -> "Repair the item before forging."
                        reroll == null -> "No modifier actions available."
                        reroll.crackChanceBp > 0 -> "${forgePercent(reroll.crackChanceBp)} chance to crack on reroll."
                        else -> "${forgePercent(reroll.replacementChanceBp)} replacement chance per unlocked modifier."
                    }
                    FitText(explanation, 12f, if (reroll != null && reroll.crackChanceBp > 0) c.danger else c.ink2,
                        Modifier.fillMaxWidth().testTag("forge-outlook"), maxLines = 2)
                    for (actions in ArsenalForgeAction.entries.chunked(2)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (action in actions) {
                                val quote = quotes[action]
                                val issue = quote?.let { forgeIssue(it, ledger) }
                                val details = if (quote == null) null else quote.blocked ?: forgeAmounts(quote)
                                DepotAction(
                                    if (details == null) action.label else "${action.label} · $details",
                                    { confirmation = quote },
                                    Modifier.weight(1f).height(40.dp).testTag("forge-action-${action.name.lowercase()}")
                                        .semantics { if (issue != null) stateDescription = issue },
                                    enabled = quote != null && issue == null && !txn.busy,
                                    primary = action == ArsenalForgeAction.REROLL || item.cracked && action == ArsenalForgeAction.REPAIR,
                                )
                            }
                        }
                    }
                }
                R4Message(txn.message)
            }
        }
    }

    confirmation?.let { accepted ->
        val current = if (item?.id == accepted.item.id) quotes[accepted.action] else null
        val issue = if (current != accepted) "Equipment changed. Review the current quote." else forgeIssue(accepted, ledger)
        ForgeReview(accepted, issue, txn, close = { if (!txn.busy) confirmation = null }) {
            txn.run({ store.forge(accepted) }) { result ->
                if (result == null) {
                    txn.message = "Forge action could not be saved. Check your equipment and balance."
                } else {
                    confirmation = null
                    txn.message = when (accepted.action) {
                        ArsenalForgeAction.REROLL -> when {
                            result.cracked -> "Equipment cracked. Repair it to use or forge it again."
                            result.changedModifiers == 0 -> "No modifiers changed."
                            result.changedModifiers == 1 -> "1 modifier changed."
                            else -> "${result.changedModifiers} modifiers changed."
                        }
                        ArsenalForgeAction.REPAIR -> "Equipment repaired."
                        ArsenalForgeAction.FILL -> "Modifier added."
                        ArsenalForgeAction.DISMANTLE -> "Equipment dismantled."
                    }
                }
            }
        }
    }
    if (lab && testTools) ForgeTestTools(
        item, store, txn, close = { if (!txn.busy) testTools = false },
        selected = {
            selected = it
            favorites = false
            category = 0
            testTools = false
        },
    )
}

@Composable
private fun ForgeModifiers(item: ArsenalItem, busy: Boolean, setLocked: (Int, Boolean) -> Unit) {
    val c = Theme.colors
    FitText("Modifiers · ${item.modifiers.size} / ${item.modifierCapacity}", 14f, c.ink,
        Modifier.fillMaxWidth(), true)
    repeat(item.modifierCapacity) { index ->
        val modifier = item.modifiers.getOrNull(index)
        if (modifier == null) {
            FitText("Empty slot", 13f, c.ink2, Modifier.fillMaxWidth().padding(5.dp).testTag("forge-empty-$index"))
        } else Row(
            Modifier.fillMaxWidth().r4Panel(fill = c.raised).padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(Modifier.weight(1f)) {
                FitText(modifier.stat.formatValue(modifier.value), 13f, c.ink, Modifier.fillMaxWidth(), maxLines = 2)
                modifier.legacyAffinity?.let { affinity ->
                    FitText("${affinity.stat.formatValue(modifier.value)} for ${affinity.title}", 12f, c.ink2,
                        Modifier.fillMaxWidth(), maxLines = 2)
                }
            }
            DepotAction(if (modifier.locked) "Unlock" else "Lock", { setLocked(index, !modifier.locked) },
                Modifier.width(62.dp).height(42.dp).testTag("forge-lock-$index")
                    .semantics { stateDescription = if (modifier.locked) "Locked" else "Unlocked" },
                enabled = !busy && !item.cracked, primary = modifier.locked)
        }
    }
}

@Composable
private fun ForgeReview(
    quote: ArsenalForgeQuote, issue: String?, txn: R4Transactions, close: () -> Unit, confirm: () -> Unit,
) {
    val c = Theme.colors
    val risk = quote.action == ArsenalForgeAction.REROLL && quote.crackChanceBp > 0
    R4Modal(if (risk) "Confirm risky reroll" else "Confirm ${quote.action.label.lowercase()}", close,
        wide = true, widthFraction = .64f, heightFraction = .82f) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FitText(quote.item.title, 19f, arsenalRarityTint(quote.item.rarity), Modifier.fillMaxWidth(), true)
            FitText(forgeAmounts(quote), 16f, c.ink, Modifier.fillMaxWidth().testTag("forge-review-price"), true)
            val details = when (quote.action) {
                ArsenalForgeAction.REROLL -> {
                    val unlocked = quote.item.modifiers.count { !it.locked }
                    "Each unlocked modifier has a ${forgePercent(quote.replacementChanceBp)} chance to be replaced. " +
                        "Zero to $unlocked may change. Locks protect selected modifiers and add to the Gem cost."
                }
                ArsenalForgeAction.REPAIR -> "Restores usability and full forging durability."
                ArsenalForgeAction.FILL -> "Adds one modifier from this equipment slot and rarity."
                ArsenalForgeAction.DISMANTLE -> "Removes the selected item. Favorites and equipment assigned to any preset are protected."
            }
            FitText(details, 14f, c.ink2, Modifier.fillMaxWidth(), maxLines = 4)
            if (risk) {
                FitText("${forgePercent(quote.crackChanceBp)} chance to crack the item. Repairing requires Gems.",
                    14f, c.danger, Modifier.fillMaxWidth().testTag("forge-risk"), true, maxLines = 3)
            }
            R4Message(issue.orEmpty())
            R4Message(txn.message)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DepotAction("Cancel", close, Modifier.weight(.43f).height(42.dp), enabled = !txn.busy)
            DepotAction(if (risk) "Reroll with risk" else quote.action.label, confirm,
                Modifier.weight(.57f).height(42.dp).testTag("forge-confirm"),
                enabled = issue == null && !txn.busy, primary = true)
        }
    }
}

@Composable
private fun ForgeTestTools(
    item: ArsenalItem?, store: ArsenalStore, txn: R4Transactions, close: () -> Unit, selected: (Long) -> Unit,
) {
    val c = Theme.colors
    var grade by rememberSaveable { mutableStateOf(item?.rarity ?: ArsenalRarity.COMMON) }
    fun generate(rarity: ArsenalRarity?, count: Int? = null, max: Boolean = false) {
        val slot = if (rarity == null) null else item?.takeIf { it.archetype.gameplay }?.slot ?: ArsenalSlot.ENGINE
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
                fun change(durability: Int, cracked: Boolean) {
                    txn.save({ store.configureForgeTestItem(item.id, durability, cracked) })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DepotAction("−1 durability", { change(item.durability - 1, item.cracked) }, Modifier.weight(1f).height(40.dp),
                        enabled = !txn.busy && item.durability > 0)
                    DepotAction("+1 durability", { change(item.durability + 1, item.cracked) }, Modifier.weight(1f).height(40.dp),
                        enabled = !txn.busy && item.durability < item.rarity.forgeDurability)
                    DepotAction("Set to zero", { change(0, false) }, Modifier.weight(1f).height(40.dp).testTag("forge-dev-zero"), enabled = !txn.busy)
                    DepotAction("Force crack", { change(0, true) }, Modifier.weight(1f).height(40.dp).testTag("forge-dev-crack"), enabled = !txn.busy)
                }
            }
            R4Message(txn.message)
        }
    }
}

private val ArsenalForgeAction.label: String
    get() = when (this) {
        ArsenalForgeAction.REROLL -> "Reroll"
        ArsenalForgeAction.REPAIR -> "Repair"
        ArsenalForgeAction.FILL -> "Fill slot"
        ArsenalForgeAction.DISMANTLE -> "Dismantle"
    }

private fun forgeIssue(quote: ArsenalForgeQuote, ledger: Ledger): String? =
    quote.blocked ?: when {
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
    } else {
        if (reward) "Receive $amount" else amount
    }
}

private fun forgePercent(basisPoints: Int): String {
    val whole = basisPoints / 100
    val fraction = (basisPoints % 100).toString().padStart(2, '0').trimEnd('0')
    return if (fraction.isEmpty()) "$whole%" else "$whole.$fraction%"
}
