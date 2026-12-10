package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalFusionQuote
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.theme.Theme

private enum class RaritySort(val label: String, val state: String) {
    Off("Rarity", "Off"), Highest("Rarity ↓", "Highest first"), Lowest("Rarity ↑", "Lowest first"),
}

@Composable
internal fun R4FusionScreen(store: ArsenalStore, ledger: Ledger, onBack: () -> Unit, onHome: () -> Unit = onBack) {
    val c = Theme.colors
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    var favorites by rememberSaveable { mutableStateOf(false) }
    var rarity by rememberSaveable { mutableStateOf(RaritySort.Off) }
    var groupType by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(longArrayOf()) }
    var confirmation by remember { mutableStateOf<ArsenalFusionQuote?>(null) }
    var receipt by remember { mutableStateOf<ArsenalItem?>(null) }
    val quote = remember(inventory, selected) { inventory.fusionQuote(selected.toList()) }
    val listed = remember(inventory, favorites, rarity, groupType) {
        val entries = inventory.filtered(favoriteOnly = favorites)
        if (!groupType && rarity == RaritySort.Off) entries else entries.sortedWith(
            compareBy<ArsenalItem> { if (groupType) it.slot.parentCategory.id else 0 }.thenBy {
                when (rarity) {
                    RaritySort.Off -> 0
                    RaritySort.Highest -> -it.rarity.id
                    RaritySort.Lowest -> it.rarity.id
                }
            },
        )
    }

    fun pick(id: Long) {
        if (id in selected) selected = selected.filterNot { it == id }.toLongArray()
        else if (selected.size < 2) selected += id
        receipt = null
    }

    fun unavailable(ready: ArsenalFusionQuote?): String? = when {
        ready == null && selected.size < 2 -> "Select two eligible items."
        ready == null -> "One of these materials is unavailable."
        ledger.infiniteGold || ledger.infiniteGems -> "Fusion is unavailable with a test wallet."
        ledger.gold < ready.gold -> "Need ${ready.gold - ledger.gold} more Gold."
        else -> null
    }

    R4Account("Fusion Station", ledger, onBack, "r4-fusion", txn.busy, onHome) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(
                Modifier.weight(.45f).fillMaxHeight().r4Panel().padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                FitText("AVAILABLE EQUIPMENT", 15f, c.ink, Modifier.fillMaxWidth(), true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    SmallButton("All", { favorites = false }, Modifier.weight(.75f), active = !favorites)
                    SmallButton("Favorites", { favorites = true }, Modifier.weight(1.12f), active = favorites)
                    SmallButton(rarity.label, {
                        rarity = RaritySort.entries[(rarity.ordinal + 1) % RaritySort.entries.size]
                    }, Modifier.weight(1f).semantics { stateDescription = rarity.state }.testTag("r4-sort-rarity"),
                        active = rarity != RaritySort.Off)
                    SmallButton("Type", { groupType = !groupType },
                        Modifier.weight(.75f).semantics { stateDescription = if (groupType) "Grouped" else "Off" }.testTag("r4-sort-type"),
                        active = groupType)
                }
                if (listed.isEmpty()) {
                    FitText(if (favorites) "No favorites." else "No equipment owned.", 14f, c.ink2, Modifier.weight(1f))
                } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val cell = ((maxHeight - 8.dp) / 3f).coerceAtLeast(59.dp)
                    LazyVerticalGrid(
                        GridCells.Fixed(3), Modifier.fillMaxSize().testTag("r4-fusion-items"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(listed, key = { it.id }) { item ->
                            val protected = inventory.isProtected(item.id)
                            R4GearCard(item, { pick(item.id) }, Modifier.fillMaxWidth().height(cell)
                                .testTag("r4-material-${item.id}"), selected = item.id in selected,
                                favorite = item.id in inventory.favorites, enabled = !txn.busy && !protected,
                                status = if (protected) "Protected" else item.rarity.title)
                        }
                    }
                }
                FitText("Favorites and all saved presets protected", 11f, c.ink2, Modifier.fillMaxWidth())
            }
            FusionInputs(Modifier.weight(.28f), selected, inventory, quote, txn.busy, ::pick) {
                selected = longArrayOf()
                receipt = null
            }
            Column(
                Modifier.weight(.27f).fillMaxHeight().r4Panel().padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                FitText(if (receipt != null) "FUSION RESULT" else "POSSIBLE RESULTS", 15f, c.ink, Modifier.fillMaxWidth(), true)
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val result = receipt
                    if (result != null) {
                        R4ItemDetails(result)
                        FitText("Added to Inventory", 13f, c.accent)
                    } else {
                        FitText("${selected.size} / 2 selected", 14f, c.ink2)
                        if (quote == null) {
                            FitText("Pick two eligible items. Mix types and rarities. See the result here before confirming.",
                                14f, c.ink2, Modifier.fillMaxWidth(), maxLines = 4)
                        } else {
                            FitText("Result rarity", 12f, c.ink2)
                            FitText(quote.output.rarity.title, 20f, arsenalRarityTint(quote.output.rarity), bold = true)
                            R4ItemDetails(quote.output)
                            if (quote.consumesHigherRarity) FitText("An input is rarer than the result.", 12f, c.coin, maxLines = 2)
                        }
                        FitText("One item guaranteed.", 13f, c.accent, Modifier.fillMaxWidth())
                    }
                }
                DepotAction("Fuse", { confirmation = quote }, Modifier.fillMaxWidth().height(42.dp).testTag("r4-fuse"),
                    enabled = !txn.busy && unavailable(quote) == null, primary = true)
                if (receipt == null) R4Message(unavailable(quote).orEmpty())
                R4Message(txn.message)
            }
        }
    }
    confirmation?.let { accepted ->
        R4Modal("Confirm fusion", { if (!txn.busy) confirmation = null }) {
            R4ItemDetails(accepted.output)
            if (accepted.consumesHigherRarity) FitText("An input is rarer than the result.", 13f, c.coin, maxLines = 2)
            FitText("Consumes the two selected items.", 13f, c.ink2)
            val issue = if (quote != accepted) "Materials changed. Review the current result." else unavailable(accepted)
            R4Message(issue.orEmpty())
            R4Message(txn.message)
            DepotAction("Fuse · ${accepted.gold} Gold", {
                txn.run({ store.fuse(accepted) }) { item ->
                    if (item == null) txn.message = "Fusion could not be saved. Check your materials and Gold."
                    else {
                        selected = longArrayOf()
                        receipt = item
                        confirmation = null
                    }
                }
            }, Modifier.fillMaxWidth().height(40.dp).testTag("r4-confirm-fuse"), enabled = !txn.busy && issue == null,
                primary = true, currency = DepotCurrency.GOLD)
        }
    }
}

@Composable
private fun FusionInputs(
    modifier: Modifier, selected: LongArray, inventory: ArsenalInventory, quote: ArsenalFusionQuote?,
    busy: Boolean, remove: (Long) -> Unit, clear: () -> Unit,
) {
    val c = Theme.colors
    Column(modifier.fillMaxHeight().r4Panel().padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FitText("TWO INPUTS", 15f, c.ink, Modifier.fillMaxWidth(), true)
        Row(Modifier.fillMaxWidth().weight(.45f), horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            for (index in 0..1) {
                val item = selected.getOrNull(index)?.let(inventory.items::get)
                if (index == 1) FitText("+", 16f, c.ink2, bold = true)
                if (item != null) R4GearCard(item, { remove(item.id) }, Modifier.weight(1f).fillMaxHeight(),
                    enabled = !busy, status = item.rarity.title)
                else Box(Modifier.weight(1f).fillMaxHeight().r4Panel(fill = c.ground), contentAlignment = Alignment.Center) {
                    FitText("+", 25f, c.ink2, bold = true)
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(.55f)) {
            Canvas(Modifier.matchParentSize()) {
                for (x in listOf(.24f, .76f)) drawLine(c.line, Offset(size.width * x, 0f),
                    Offset(size.width * .5f, size.height * .64f), 1.5.dp.toPx())
            }
            Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(46.dp).clip(CircleShape).background(c.raised), contentAlignment = Alignment.Center) {
                    FitText("?", 25f, if (quote == null) c.ink2 else c.perk, bold = true)
                }
                FitText("Fusion output", 12f, c.ink2)
            }
        }
        FitText("Gold cost", 12f, c.ink2)
        if (quote != null) R4Price(quote.gold, DepotCurrency.GOLD)
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Glyph(DepotGlyph.GOLD, depotTint(DepotCurrency.GOLD), Modifier.size(18.dp))
            FitText("—", 15f, c.coin)
        }
        DepotAction("Clear selection", clear, Modifier.fillMaxWidth().height(36.dp), enabled = !busy && selected.isNotEmpty())
    }
}
