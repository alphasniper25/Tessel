package dev.david.tessel.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalMarketOffer
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalVisuals
import dev.david.tessel.ui.theme.Theme

internal val arsenalDailyOdds = ArsenalRarity.entries.associateWith { it.dailyOdds }

@Composable
internal fun ArsenalMarketplace(
    offers: List<ArsenalMarketOffer>,
    dailyStatus: String,
    receipt: ArsenalItem?,
    busy: Boolean,
    onDaily: () -> Unit,
    onReview: (ArsenalMarketOffer) -> Unit,
    clearReceipt: () -> Unit,
    onInventory: () -> Unit,
    purchaseIssue: (ArsenalMarketOffer) -> String?,
) {
    val c = Theme.colors
    var product by rememberSaveable { mutableStateOf<Int?>(null) }
    val offer = offers.firstOrNull { it.productId == product }
    Row(Modifier.fillMaxSize().testTag("arsenal-market"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LazyVerticalGrid(
            GridCells.Adaptive(131.dp),
            Modifier.weight(.64f).fillMaxHeight().testTag("arsenal-offers"),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            item(key = "free-crate") {
                MarketTile(
                    "Daily crate", DepotGlyph.GIFT, offer == null && receipt == null, !busy,
                    Modifier.testTag("arsenal-market-free"),
                    onSelect = { product = null; clearReceipt() },
                ) {
                    FitText("Free", 13f, c.accent, Modifier.fillMaxWidth(), true)
                }
            }
            items(offers, key = { it.productId }) { listed ->
                MarketTile(
                    listed.title, if (listed.preview == null) DepotGlyph.GIFT else DepotGlyph.ARSENAL,
                    offer == listed && receipt == null, !busy,
                    Modifier.testTag("arsenal-market-offer-${listed.productId}"),
                    onSelect = { product = listed.productId; clearReceipt() },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Glyph(DepotGlyph.GOLD, depotTint(DepotCurrency.GOLD),
                            Modifier.size(15.dp).testTag("arsenal-market-gold-${listed.productId}"))
                        FitText("${listed.gold} Gold", 13f, depotTint(DepotCurrency.GOLD), Modifier.weight(1f), true)
                        listed.preview?.let { FitText(it.rarity.title, 11f, arsenalRarityTint(it.rarity), Modifier.weight(1f, fill = false)) }
                    }
                }
            }
        }
        Column(
            Modifier.weight(.36f).fillMaxHeight().depotPanel()
                .verticalScroll(rememberScrollState()).padding(8.dp).testTag("arsenal-offer-inspector"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when {
                receipt != null -> {
                    FitText("Added to Inventory", 14f, c.accent, Modifier.fillMaxWidth(), true)
                    ArsenalItemDetails(receipt)
                    DepotAction("View in Inventory", onInventory, Modifier.fillMaxWidth().height(40.dp), primary = true)
                }
                offer == null -> {
                    FitText("Daily equipment crate", 18f, c.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
                    ArsenalOdds(arsenalDailyOdds)
                    FitText(dailyStatus, 13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                    DepotAction("Inspect free crate", onDaily, Modifier.fillMaxWidth().height(40.dp), enabled = !busy)
                }
                else -> {
                    ArsenalMarketDetails(offer)
                    val issue = purchaseIssue(offer)
                    if (issue != null) FitText(issue, 13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                    DepotAction(
                        "Review · ${offer.gold} Gold", { onReview(offer) },
                        Modifier.fillMaxWidth().height(42.dp).testTag("arsenal-review-purchase"),
                        enabled = !busy && issue == null,
                        primary = true,
                        currency = DepotCurrency.GOLD,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketTile(
    title: String,
    glyph: DepotGlyph,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onSelect: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Theme.colors
    Column(
        modifier.fillMaxWidth().height(79.dp).depotPanel(if (active) c.pill else c.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onSelect)
            .semantics { selected = active }.padding(6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Glyph(glyph, c.accent, Modifier.size(21.dp))
            FitText(title, 14f, c.ink, Modifier.weight(1f), true, maxLines = 2)
        }
        content()
    }
}

@Composable
internal fun ArsenalMarketDetails(offer: ArsenalMarketOffer) {
    val item = offer.preview
    if (item != null) {
        ArsenalItemDetails(item)
    } else {
        val c = Theme.colors
        FitText(offer.title, 18f, c.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
        ArsenalOdds(offer.odds)
    }
}

@Composable
internal fun ArsenalOdds(odds: Map<ArsenalRarity, Int>) {
    val c = Theme.colors
    val showsShiny = ArsenalRarity.entries.any { (odds[it] ?: 0) > 0 && ArsenalVisuals.shinyChance(it) > 0 }
    FitText(if (showsShiny) "Drop odds · ✦ shiny chance within rarity" else "Drop odds",
        13f, c.ink2, Modifier.fillMaxWidth(), true)
    for (row in ArsenalRarity.entries.chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (rarity in row) {
                Column(Modifier.weight(1f).depotPanel(c.raised).padding(horizontal = 4.dp, vertical = 3.dp)) {
                    FitText(rarity.title, 11f, arsenalRarityTint(rarity), Modifier.fillMaxWidth())
                    val chance = odds[rarity] ?: 0
                    val shiny = ArsenalVisuals.shinyChance(rarity)
                    val caption = if (chance > 0 && shiny > 0) "$chance% · ✦ $shiny%" else "$chance%"
                    FitText(caption, 13f, c.ink, Modifier.fillMaxWidth(), true)
                }
            }
        }
    }
}
