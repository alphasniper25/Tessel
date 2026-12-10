package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalCrateOffer
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalMarketOffer
import dev.david.tessel.core.equipment.ArsenalRefreshQuote
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.delay
import java.util.Locale

internal enum class R4ShopTab(val label: String) {
    Featured("Featured"), Gear("Gear offers"), Crates("Crates"), Gold("Gold"), Gems("Gems"),
}

private sealed interface ShopDialog {
    data class Gear(val offer: ArsenalMarketOffer) : ShopDialog
    data class Crates(val offer: ArsenalCrateOffer) : ShopDialog
    data class Refresh(val quote: ArsenalRefreshQuote) : ShopDialog
    data class Receipt(val items: List<ArsenalItem>) : ShopDialog
    data object Odds : ShopDialog
}

@Composable
internal fun R4ShopScreen(
    store: ArsenalStore, ledger: Ledger, day: Long, onBack: () -> Unit,
    initialTab: R4ShopTab = R4ShopTab.Featured, canEarnRewards: Boolean = true,
    clock: () -> Long = System::currentTimeMillis,
    purchasesEnabled: Boolean = true,
    frame: TankEvolution = TankEvolution.BASIC,
) {
    val c = Theme.colors
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var dialog by remember { mutableStateOf<ShopDialog?>(null) }
    var purchased by remember { mutableStateOf<String?>(null) }
    val timed = tab == R4ShopTab.Featured || tab == R4ShopTab.Gear || dialog is ShopDialog.Refresh || dialog is ShopDialog.Gear
    val now by produceState(clock(), timed) {
        value = clock()
        while (timed) {
            delay(1_000)
            value = clock()
        }
    }
    val market = remember(inventory, now, tab) { store.marketView(now) }
    val canClaimDaily = canEarnRewards && ledger.canEarnAccountRewards
    val close = { if (!txn.busy) { dialog = null; txn.message = "" } }
    fun received(items: List<ArsenalItem>?) {
        if (items.isNullOrEmpty()) txn.message = "Purchase could not be completed. Review the current offer and balance."
        else dialog = ShopDialog.Receipt(items)
    }

    LaunchedEffect(purchased) {
        if (purchased != null) {
            delay(3_000)
            purchased = null
        }
    }

    R4Account("Shop", ledger, onBack, "r4-shop", txn.busy) {
        Segmented(R4ShopTab.entries.map { it.label }, tab.ordinal, {
            if (!txn.busy) {
                txn.message = ""
                tab = R4ShopTab.entries[it]
            }
        })
        when (tab) {
            R4ShopTab.Featured -> {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(
                        Modifier.weight(1.42f).fillMaxHeight().r4Panel().padding(7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FitText("DAILY CRATE", 16f, c.ink, bold = true)
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            R4CrateIcon(c.accent, Modifier.size(72.dp))
                        }
                        FitText("Free equipment", 13f, c.ink2)
                        val label = when {
                            day <= inventory.lastDailyCrate -> "Claimed today"
                            !inventory.canAddItem -> "Inventory full"
                            !canClaimDaily -> "Claim unavailable"
                            else -> "Claim free"
                        }
                        DepotAction(label, {
                            txn.run({ store.claimDailyCrate(day) }) { item -> received(item?.let { listOf(it) }) }
                        }, Modifier.fillMaxWidth().height(40.dp).testTag("r4-daily-crate"),
                            primary = true, enabled = !txn.busy && canClaimDaily && inventory.canClaimDailyCrate(day))
                    }
                    for (offer in market.featured) {
                        ShopGearCard(offer, txn.busy, vertical = true, modifier = Modifier.weight(1f).fillMaxHeight()) {
                            dialog = ShopDialog.Gear(offer)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FitText("Featured gear shares a matching palette", 13f, c.ink2, Modifier.weight(1f))
                    DepotAction("Browse crates", { tab = R4ShopTab.Crates }, Modifier.width(145.dp).height(38.dp))
                }
            }
            R4ShopTab.Gear -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FitText("ROTATING EQUIPMENT", 15f, c.ink, Modifier.weight(1f), true)
                    FitText("${market.offers.size} offers", 12f, c.ink2)
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().testTag("r4-gear-shelf"),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (row in market.offers.chunked(4)) {
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (offer in row) {
                                ShopGearCard(offer, txn.busy, vertical = false, modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    dialog = ShopDialog.Gear(offer)
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().height(44.dp).r4Panel().padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FitText("Refresh both gear shelves", 13f, c.ink2, Modifier.weight(1f), maxLines = 2)
                    Column {
                        FitText("NEXT ROTATION", 10f, c.ink2, bold = true)
                        val seconds = ((market.refresh.expiresAtMillis - now + 999) / 1000).coerceAtLeast(0)
                        FitText(String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60),
                            16f, c.ink, bold = true)
                    }
                    DepotAction("Refresh · ${market.refresh.gems} Gems", { dialog = ShopDialog.Refresh(market.refresh) },
                        Modifier.width(135.dp).height(36.dp).testTag("r4-refresh"), !txn.busy && purchasesEnabled,
                        currency = DepotCurrency.GEMS)
                }
            }
            R4ShopTab.Crates -> {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Column(
                        Modifier.weight(.42f).fillMaxHeight().r4Panel().padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        FitText("STANDARD CRATE", 17f, c.ink, Modifier.fillMaxWidth(), true)
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            R4CrateIcon(c.accent, Modifier.size(56.dp))
                            Column(Modifier.weight(1f)) {
                                FitText("Equipment rewards", 15f, c.ink, Modifier.fillMaxWidth(), true)
                                FitText("One shared reward pool", 13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                                FitText("Random type and rarity", 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                            }
                        }
                        FitText("Contents & drop rates", 14f, c.ink, Modifier.fillMaxWidth(), true)
                        DepotAction("View contents & odds", { dialog = ShopDialog.Odds },
                            Modifier.fillMaxWidth().height(38.dp), enabled = !txn.busy)
                    }
                    Column(Modifier.weight(.58f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (row in market.crates.chunked(2)) {
                            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (offer in row) ShopCrateCard(offer, Modifier.weight(1f).fillMaxHeight(), !txn.busy) {
                                    dialog = ShopDialog.Crates(offer)
                                }
                            }
                        }
                    }
                }
            }
            R4ShopTab.Gold, R4ShopTab.Gems ->
                CurrencyShelf(if (tab == R4ShopTab.Gold) DepotCurrency.GOLD else DepotCurrency.GEMS, Modifier.weight(1f))
        }
        purchased?.let {
            FitText(it, 13f, c.accent, Modifier.fillMaxWidth().testTag("r4-gear-purchased"))
        }
        R4Message(txn.message)
    }

    fun cannotBuy(amount: Int, currency: DepotCurrency): String? {
        val balance = if (currency == DepotCurrency.GOLD) ledger.gold else ledger.gems
        return when {
            !purchasesEnabled -> "Purchases are unavailable in this preview."
            !ledger.canSpendAccount(currency, amount) -> "Need ${amount - balance} more ${currency.label}."
            else -> null
        }
    }
    when (val selected = dialog) {
        is ShopDialog.Gear -> R4Modal("Confirm equipment purchase", close, wide = true) {
            val offer = selected.offer
            val item = offer.preview
            if (item != null) {
                val preset = inventory.presets[inventory.activePreset]
                val equipped = preset[item.slot]?.let(inventory.items::get)
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PurchaseGearInspector("OFFER", item, Modifier.weight(1f), offer.gold)
                    if (equipped != null) {
                        PurchaseGearInspector("EQUIPPED · ${preset.name}", equipped, Modifier.weight(1f))
                    } else {
                        val note = if (item.slot in inventory.availableSlots()) "This slot is empty in ${preset.name}."
                            else "Equip a higher-rarity body to use this slot."
                        FitText(note, 13f, c.ink2, Modifier.weight(1f).r4Panel().padding(8.dp), maxLines = 3)
                    }
                }
            }
            val issue = when {
                offer.sold || (offer !in market.offers && offer !in market.featured) -> "This offer is no longer available."
                !offer.canFit -> "Inventory has too little space."
                else -> cannotBuy(offer.gold, DepotCurrency.GOLD)
            }
            R4Message(issue.orEmpty())
            R4Message(txn.message)
            DepotAction("Buy · ${offer.gold} Gold", {
                txn.run({ store.checkoutGear(offer, clock()) }) { bought ->
                    if (bought == null) {
                        txn.message = "Purchase could not be completed. Review the current offer and balance."
                    } else {
                        dialog = null
                        purchased = "Purchased ${bought.title}"
                    }
                }
            }, Modifier.fillMaxWidth().height(40.dp).testTag("r4-buy-gear"),
                !txn.busy && issue == null, true, DepotCurrency.GOLD)
        }
        is ShopDialog.Crates -> R4Modal("Confirm crate purchase", close) {
            val offer = selected.offer
            FitText(if (offer.quantity == 1) "1 standard crate" else "${offer.quantity} standard crates", 15f, c.ink, bold = true)
            if (offer.discountPercent > 0) FitText("Save ${offer.discountPercent}% · ${offer.singlePrice * offer.quantity} ${offer.currency.label} separately",
                13f, c.accent, Modifier.fillMaxWidth(), maxLines = 2)
            ArsenalOdds(offer.odds)
            val issue = if (!offer.canFit) "Inventory has too little space." else cannotBuy(offer.price, offer.currency)
            R4Message(issue.orEmpty())
            R4Message(txn.message)
            DepotAction("Buy · ${offer.price} ${offer.currency.label}", {
                txn.run({ store.buyCrates(offer) }, ::received)
            }, Modifier.fillMaxWidth().height(40.dp).testTag("r4-buy-crates"), !txn.busy && issue == null, true, offer.currency)
        }
        is ShopDialog.Refresh -> R4Modal("Refresh both gear shelves", close) {
            FitText("Featured and regular gear will rotate together.", 14f, c.ink2, Modifier.fillMaxWidth())
            val issue = if (market.refresh.generation != selected.quote.generation || market.refresh.gems != selected.quote.gems)
                "This rotation changed. Review the new offers."
                else cannotBuy(selected.quote.gems, DepotCurrency.GEMS)
            R4Message(issue.orEmpty())
            R4Message(txn.message)
            DepotAction("Refresh · ${selected.quote.gems} Gems", {
                txn.run({ store.refreshMarket(selected.quote, clock()) }) { refreshed ->
                    if (refreshed) dialog = null else txn.message = "Could not refresh the rotation."
                }
            }, Modifier.fillMaxWidth().height(40.dp).testTag("r4-confirm-refresh"), !txn.busy && issue == null, true, DepotCurrency.GEMS)
        }
        is ShopDialog.Receipt -> R4Modal("Added to Inventory", close) {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (item in selected.items) FitText("${item.rarity.title} ${item.title}", 15f, arsenalRarityTint(item.rarity),
                    Modifier.fillMaxWidth(), maxLines = 2)
            }
            FitText("${selected.items.size} equipment received", 13f, c.ink2)
        }
        ShopDialog.Odds -> R4Modal("Standard crate odds", close) {
            market.crates.firstOrNull()?.let { ArsenalOdds(it.odds) }
        }
        null -> Unit
    }
}

@Composable
private fun PurchaseGearInspector(
    heading: String, item: ArsenalItem, modifier: Modifier, gold: Int? = null,
) {
    val c = Theme.colors
    Column(
        modifier.fillMaxHeight().r4Panel().verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FitText(heading, 12f, c.ink2, Modifier.fillMaxWidth(), bold = true, maxLines = 2)
        R4ItemDetails(item, iconSize = 52.dp, showPassiveHeading = true)
        if (item.archetype.gameplay) {
            FitText("Upgrade tree · ${ArsenalUpgradeOpportunities.laneLabel(item.slot)}", 13f, c.ink,
                Modifier.fillMaxWidth(), bold = true, maxLines = 2)
            FitText("Improves rarity potential in matching lanes. Rare equipment can open more ranks.",
                13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 3)
        } else {
            FitText("Cosmetic appearance", 13f, c.ink2,
                Modifier.fillMaxWidth(), maxLines = 2)
        }
        if (gold != null) R4Price(gold, DepotCurrency.GOLD)
    }
}

@Composable
private fun ShopGearCard(offer: ArsenalMarketOffer, busy: Boolean, vertical: Boolean, modifier: Modifier, inspect: () -> Unit) {
    val c = Theme.colors
    val item = offer.preview
    val tint = item?.let { arsenalRarityTint(it.rarity) } ?: c.ink2
    val details: @Composable ColumnScope.() -> Unit = {
        FitText(offer.title, 15f, c.ink, bold = true, maxLines = 2)
        item?.let { FitText("${it.rarity.title} · ${it.slot.title}", 11f, tint, maxLines = 2) }
    }
    Column(
        modifier.r4Panel(tint).padding(5.dp),
        horizontalAlignment = if (vertical) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (vertical) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                item?.let { R4GearIcon(it, Modifier.size(60.dp)) }
            }
            details()
        } else {
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                item?.let { R4GearIcon(it, Modifier.size(27.dp)) }
                Column(Modifier.weight(1f), content = details)
            }
            item?.let {
                val detail = if (it.archetype.gameplay) "+${it.percent}% ${it.archetype.stat.title}" else "Visual equipment"
                FitText(detail, 11f, c.ink2, Modifier.fillMaxWidth())
            }
        }
        DepotAction(if (offer.sold) "Purchased" else "${offer.gold} Gold", inspect,
            Modifier.fillMaxWidth().height(36.dp).testTag("r4-offer-${offer.productId}"),
            enabled = !busy && !offer.sold, currency = DepotCurrency.GOLD.takeUnless { offer.sold })
    }
}

@Composable
private fun ShopCrateCard(offer: ArsenalCrateOffer, modifier: Modifier, enabled: Boolean, inspect: () -> Unit) {
    val c = Theme.colors
    val tint = depotTint(offer.currency)
    Column(modifier.r4Panel(tint).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            R4CrateIcon(tint, Modifier.size(32.dp))
            Column(Modifier.weight(1f)) {
                FitText(if (offer.quantity == 1) "×1 crate" else "×${offer.quantity} crates", 16f, c.ink,
                    Modifier.fillMaxWidth(), true)
                FitText("${if (offer.quantity == 1) "Single" else "Bundle"} · ${offer.currency.label}", 12f, c.ink2)
            }
        }
        FitText(if (offer.discountPercent > 0) "Save ${offer.discountPercent}%" else "Single purchase",
            12f, if (offer.discountPercent > 0) c.accent else c.ink2)
        DepotAction("${offer.price} ${offer.currency.label}", inspect,
            Modifier.fillMaxWidth().height(36.dp).testTag("r4-crate-${offer.productId}"), enabled, currency = offer.currency)
    }
}

@Composable
private fun CurrencyShelf(currency: DepotCurrency, modifier: Modifier) {
    val c = Theme.colors
    val tint = depotTint(currency)
    val entries = listOf("Free reward", "Starter", "Small", "Medium", "Large", "Max")
    val targets = listOf("Ads unavailable", "€0.99 target", "€4.99 target", "€9.99 target", "€14.99 target", "€19.99 target")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in entries.indices.chunked(3)) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (index in row) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().r4Panel(if (index == 0) c.accent else c.line).padding(7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Glyph(if (currency == DepotCurrency.GOLD) DepotGlyph.GOLD else DepotGlyph.GEM, tint, Modifier.size(33.dp))
                            Column(Modifier.weight(1f)) {
                                FitText(entries[index], 14f, c.ink, Modifier.fillMaxWidth(), true)
                                FitText(if (index == 0) "Rewarded ad" else "${currency.label} amount pending",
                                    12f, tint, Modifier.fillMaxWidth(), maxLines = 2)
                            }
                        }
                        DepotAction(targets[index], {}, Modifier.fillMaxWidth().height(37.dp)
                            .testTag("r4-${currency.name.lowercase()}-$index"), enabled = false)
                    }
                }
            }
        }
        FitText("Ads and billing pending integration.", 13f, c.ink2, Modifier.fillMaxWidth())
    }
}

@Composable
private fun R4CrateIcon(tint: Color, modifier: Modifier) {
    Canvas(modifier) {
        val left = Offset(size.width * .08f, size.height * .28f)
        val top = Offset(size.width * .5f, size.height * .08f)
        val right = Offset(size.width * .92f, size.height * .28f)
        val middle = Offset(size.width * .5f, size.height * .48f)
        val bottom = Offset(size.width * .5f, size.height * .92f)
        val silhouette = Path().apply {
            moveTo(left.x, left.y); lineTo(top.x, top.y); lineTo(right.x, right.y)
            lineTo(right.x, size.height * .72f); lineTo(bottom.x, bottom.y); lineTo(left.x, size.height * .72f); close()
        }
        drawPath(silhouette, tint.copy(alpha = .14f))
        drawPath(silhouette, tint, style = Stroke(1.6.dp.toPx()))
        drawLine(tint, left, middle, 1.6.dp.toPx())
        drawLine(tint, right, middle, 1.6.dp.toPx())
        drawLine(tint, middle, bottom, 1.6.dp.toPx())
    }
}
