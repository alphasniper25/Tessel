package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
import dev.david.tessel.core.equipment.ArsenalFusionQuote
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalMarketOffer
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class ArsenalTab(val label: String) {
    Inventory("Inventory"), Fusion("Fusion"), Marketplace("Market"), Challenges("Challenges"),
}

@Composable
internal fun ArsenalScreen(
    store: ArsenalStore,
    day: Long,
    onBack: () -> Unit,
    canEarnRewards: Boolean = true,
    challengeProgress: ArsenalChallengeProgress = ArsenalChallengeProgress.EMPTY,
    market: List<ArsenalMarketOffer> = emptyList(),
    gold: Int = 0,
    onPurchase: ((ArsenalMarketOffer) -> ArsenalItem?)? = null,
    initialTab: ArsenalTab = ArsenalTab.Inventory,
) {
    val inventory by store.state.collectAsState()
    val colors = Theme.colors
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val fusion = tab == ArsenalTab.Fusion
    var category by rememberSaveable { mutableStateOf<ArsenalSlot?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var inspectedId by rememberSaveable { mutableLongStateOf(0L) }
    var materials by rememberSaveable { mutableStateOf(longArrayOf()) }
    var crateOpen by rememberSaveable { mutableStateOf(false) }
    var receivedId by rememberSaveable { mutableLongStateOf(0L) }
    var renameOpen by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var confirmation by remember { mutableStateOf<ArsenalFusionQuote?>(null) }
    var marketConfirmation by remember { mutableStateOf<ArsenalMarketOffer?>(null) }
    var purchaseReceipt by remember { mutableStateOf<ArsenalItem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun <T> transact(change: () -> T, done: (T) -> Unit) {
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

    fun save(change: () -> Boolean) = transact(change) { saved ->
        if (!saved) message = "Could not save your equipment changes. Try again."
    }

    val presetIndex = inventory.activePreset
    val preset = inventory.presets[presetIndex]
    val inspected = inventory.items[inspectedId]
    val selectedMaterials = materials.asList().mapNotNull(inventory.items::get)
    val quote = remember(inventory, materials) { inventory.fusionQuote(materials.toList()) }
    val shown = remember(inventory, category, favoritesOnly, fusion) {
        inventory.filtered(category, favoriteOnly = favoritesOnly && !fusion)
            .filter { !fusion || !inventory.isProtected(it.id) }
    }
    val dailyStatus = when {
        !canEarnRewards -> "Unavailable with a test wallet"
        day <= inventory.lastDailyCrate -> "Next crate tomorrow"
        !inventory.canClaimDailyCrate(day) -> "Inventory full"
        else -> "Claim free crate"
    }

    fun purchaseIssue(offer: ArsenalMarketOffer): String? = when {
        offer !in market -> "This offer changed. Review the current price."
        !canEarnRewards -> "Purchases are unavailable with a test wallet."
        !inventory.canAddItem -> "Inventory full."
        onPurchase == null -> "Purchases are unavailable."
        gold < offer.gold -> "Need ${offer.gold - gold} more Gold."
        else -> null
    }

    fun closeIfIdle() {
        if (!busy) onBack()
    }

    BackHandler(onBack = ::closeIfIdle)
    AdaptiveMenu {
        Column(
            Modifier.fillMaxSize().background(colors.ground).menuBackGesture(::closeIfIdle)
                .padding(8.dp).testTag("arsenal"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DepotAction("Home", ::closeIfIdle, Modifier.width(64.dp).fillMaxHeight(), enabled = !busy)
                FitText("Arsenal", 22f, colors.ink, Modifier.weight(.24f), true)
                Segmented(ArsenalTab.entries.map { it.label }, tab.ordinal, {
                    if (!busy) {
                        tab = ArsenalTab.entries[it]
                        category = null
                        message = ""
                    }
                }, Modifier.weight(.76f))
                if (tab == ArsenalTab.Marketplace) DepotWallet(DepotCurrency.GOLD, gold, Modifier.width(99.dp))
                else DepotAction("Daily crate", { crateOpen = true }, Modifier.width(99.dp).fillMaxHeight(), enabled = store.available && !busy)
            }
            if (!store.available) {
                FitText("Equipment storage could not be read. Your file was preserved.", 15f, colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
                return@AdaptiveMenu
            }
            if (tab == ArsenalTab.Marketplace) {
                ArsenalMarketplace(
                    market,
                    dailyStatus,
                    purchaseReceipt,
                    busy,
                    onDaily = { crateOpen = true; message = "" },
                    onReview = { marketConfirmation = it; message = "" },
                    clearReceipt = { purchaseReceipt = null },
                    onInventory = { tab = ArsenalTab.Inventory; purchaseReceipt = null },
                    purchaseIssue = ::purchaseIssue,
                )
                return@AdaptiveMenu
            }
            if (tab == ArsenalTab.Challenges) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (!canEarnRewards) {
                        FitText("Challenge rewards are unavailable with a test wallet.", 14f, colors.ink2, Modifier.fillMaxWidth())
                    }
                    for (challenge in ArsenalChallenge.entries) {
                        val reached = challengeProgress[challenge].coerceAtMost(challenge.target)
                        val claimed = challenge in inventory.claimedChallenges
                        Row(
                            Modifier.fillMaxWidth().depotPanel().padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Glyph(DepotGlyph.MEDAL, colors.accent, Modifier.size(24.dp))
                            Column(Modifier.weight(1f)) {
                                FitText(challenge.title, 16f, colors.ink, Modifier.fillMaxWidth(), true)
                                FitText("$reached / ${challenge.target} · ${challenge.reward.title} equipment",
                                    13f, colors.ink2, Modifier.fillMaxWidth())
                            }
                            DepotAction(if (claimed) "Claimed" else "Claim", {
                                transact({ store.claimChallenge(challenge, challengeProgress) }) { item ->
                                    message = if (item == null) "Could not save your reward. Try again."
                                    else "Received ${item.rarity.title} ${item.title}."
                                }
                            }, Modifier.width(80.dp).height(40.dp).testTag("arsenal-challenge-${challenge.id}"),
                                enabled = !busy && canEarnRewards && inventory.canClaimChallenge(challenge, challengeProgress),
                                primary = !claimed)
                        }
                    }
                    if (message.isNotEmpty()) FitText(message, 13f, colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
                }
                return@AdaptiveMenu
            }
            if (!fusion) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Segmented(inventory.presets.map { it.name }, presetIndex, { index ->
                        if (index != presetIndex) save { store.selectPreset(index) }
                    }, Modifier.weight(1f))
                    DepotAction("Rename preset", {
                        name = preset.name
                        renameOpen = true
                    }, Modifier.width(112.dp).height(40.dp), enabled = !busy)
                }
                FitText("The selected preset applies to new solo campaigns.", 13f, colors.ink2, Modifier.fillMaxWidth())
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!fusion) {
                    Column(
                        Modifier.weight(.25f).fillMaxHeight().depotPanel()
                            .verticalScroll(rememberScrollState()).padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        FitText("Equipped · ${preset.slots.size} / ${ArsenalSlot.entries.size}", 14f, colors.ink, Modifier.fillMaxWidth(), true)
                        for (slot in ArsenalSlot.entries) {
                            val item = preset[slot]?.let(inventory.items::get)
                            val label = item?.let { "${slot.title} · ${it.title}" } ?: "${slot.title} · Empty"
                            DepotAction(label, {
                                category = slot
                                favoritesOnly = false
                                inspectedId = item?.id ?: 0L
                            }, Modifier.fillMaxWidth().height(35.dp).testTag("arsenal-slot-${slot.name}"),
                                primary = category == slot)
                        }
                    }
                }
                Column(Modifier.weight(if (fusion) .65f else .44f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!fusion) SmallButton("Favorites", { favoritesOnly = !favoritesOnly },
                            Modifier.width(76.dp).semantics { stateDescription = if (favoritesOnly) "On" else "Off" }, active = favoritesOnly)
                        for (slot in listOf(null) + ArsenalSlot.entries) {
                            SmallButton(slot?.title ?: "All", { category = slot },
                                Modifier.width(56.dp).semantics { selected = category == slot }, active = category == slot)
                        }
                    }
                    if (shown.isEmpty()) {
                        val empty = when {
                            fusion -> "No eligible materials. Items marked as favorites or placed in any preset are protected."
                            inventory.items.isEmpty() -> "Your daily crate contains your first item."
                            favoritesOnly -> "No favorites match this filter."
                            else -> "No items in this slot."
                        }
                        FitText(empty, 15f, colors.ink2, Modifier.fillMaxWidth().padding(7.dp), maxLines = 3)
                    } else {
                        LazyVerticalGrid(
                            GridCells.Adaptive(97.dp),
                            Modifier.fillMaxWidth().weight(1f).testTag("arsenal-items"),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            items(shown, key = { it.id }) { item ->
                                val active = if (fusion) item.id in materials else item.id == inspectedId
                                ArsenalTile(item, item.id in inventory.favorites, active, !busy) {
                                    if (!fusion) inspectedId = item.id
                                    else if (active) materials = materials.filter { it != item.id }.toLongArray()
                                    else if (materials.size < 2) materials += item.id
                                }
                            }
                        }
                    }
                }
                Column(
                    Modifier.weight(if (fusion) .35f else .31f).fillMaxHeight().depotPanel()
                        .verticalScroll(rememberScrollState()).padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (fusion) {
                        FitText("Materials · ${selectedMaterials.size} / 2", 16f, colors.ink, Modifier.fillMaxWidth(), true)
                        for (item in selectedMaterials) {
                            DepotAction("Remove ${item.title}", { materials = materials.filter { it != item.id }.toLongArray() },
                                Modifier.fillMaxWidth().height(36.dp), enabled = !busy)
                        }
                        if (quote != null) {
                            FitText("Result · ${quote.output.rarity.title} ${quote.output.title}", 15f, colors.accent, Modifier.fillMaxWidth(), true, maxLines = 2)
                            R4Price(quote.gold, DepotCurrency.GOLD)
                            DepotAction("Review fusion", { confirmation = quote }, Modifier.fillMaxWidth().height(40.dp),
                                enabled = !busy && canEarnRewards && gold >= quote.gold, primary = true)
                        } else {
                            FitText("Choose two eligible items to preview the result.", 13f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                        }
                    } else if (inspected != null) {
                        val equippedId = preset[inspected.slot]
                        val isEquipped = inspected.id == equippedId
                        ArsenalItemDetails(inspected)
                        val other = if (isEquipped) null else equippedId?.let(inventory.items::get)
                        if (other != null) {
                            FitText("Equipped · ${other.title} · +${other.percent}% ${other.archetype.stat.title}",
                                13f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                        }
                        DepotAction(if (isEquipped) "Unequip" else "Equip", {
                            save { store.equip(presetIndex, inspected.slot, if (isEquipped) null else inspected.id) }
                        }, Modifier.fillMaxWidth().height(40.dp), enabled = !busy, primary = !isEquipped)
                        val favorite = inspected.id in inventory.favorites
                        DepotAction(if (favorite) "Remove favorite" else "Add favorite", {
                            save { store.setFavorite(inspected.id, !favorite) }
                        }, Modifier.fillMaxWidth().height(40.dp), enabled = !busy)
                    } else {
                        FitText("Select an item to inspect or equip it.", 15f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                    }
                }
            }
            if (message.isNotEmpty()) FitText(message, 13f, colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
        }
    }

    if (renameOpen) ArsenalModal("Rename preset", { if (!busy) renameOpen = false }) {
        CrewField("Name", name) { name = it }
        DepotAction("Save name", { transact({ store.renamePreset(presetIndex, name) }) { saved ->
            if (!saved) message = "Could not rename this preset. Try again."
            renameOpen = false
        } }, Modifier.fillMaxWidth().height(40.dp), enabled = !busy && name.isNotBlank(), primary = true)
    }
    if (crateOpen) ArsenalModal("Daily equipment crate", { if (!busy) crateOpen = false }) {
        val received = inventory.items[receivedId]
        if (received != null && day == inventory.lastDailyCrate) {
            ArsenalItemDetails(received)
            DepotAction("View in Inventory", {
                tab = ArsenalTab.Inventory
                crateOpen = false
            }, Modifier.fillMaxWidth().height(40.dp), enabled = !busy)
        } else {
            ArsenalOdds(arsenalDailyOdds)
        }
        if (message.isNotEmpty()) FitText(message, 13f, colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
        DepotAction(dailyStatus, { transact({ store.claimDailyCrate(day) }) { item ->
            if (item == null) message = "Could not claim the crate. Try again."
            else {
                inspectedId = item.id
                receivedId = item.id
                category = null
                favoritesOnly = false
            }
        } }, Modifier.fillMaxWidth().height(40.dp), enabled = !busy && canEarnRewards && inventory.canClaimDailyCrate(day), primary = true)
    }
    marketConfirmation?.let { offer ->
        ArsenalModal("Confirm purchase", { if (!busy) marketConfirmation = null }) {
            ArsenalMarketDetails(offer)
            val issue = purchaseIssue(offer)
            if (issue != null || message.isNotEmpty()) {
                FitText(issue ?: message, 13f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            }
            DepotAction(
                if (busy) "Purchasing…" else "Buy · ${offer.gold} Gold",
                {
                    if (onPurchase != null && purchaseIssue(offer) == null) {
                        transact({ onPurchase(offer) }) { item ->
                            if (item == null) {
                                message = "Could not complete the purchase. Review the offer and try again."
                            } else {
                                inspectedId = item.id
                                category = null
                                favoritesOnly = false
                                purchaseReceipt = item
                                marketConfirmation = null
                            }
                        }
                    }
                },
                Modifier.fillMaxWidth().height(42.dp).testTag("arsenal-confirm-purchase"),
                enabled = !busy && issue == null,
                primary = true,
                currency = DepotCurrency.GOLD.takeUnless { busy },
            )
        }
    }
    confirmation?.let { confirmed ->
        ArsenalModal("Confirm fusion", { if (!busy) confirmation = null }) {
            ArsenalItemDetails(confirmed.output)
            FitText("Consumes the two selected items and ${confirmed.gold} Gold.", 14f, colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
            if (confirmed.consumesHigherRarity) {
                FitText("A selected item is rarer than the result.", 13f, colors.coin, Modifier.fillMaxWidth(), maxLines = 2)
            }
            DepotAction("Fuse items", { transact({ store.fuse(confirmed) }) { item ->
                if (item == null) message = "The fusion could not be saved. Check your materials and try again."
                else {
                    materials = longArrayOf()
                    inspectedId = item.id
                    category = null
                    favoritesOnly = false
                    tab = ArsenalTab.Inventory
                }
                confirmation = null
            } }, Modifier.fillMaxWidth().height(40.dp), enabled = !busy && quote == confirmed && gold >= confirmed.gold,
                primary = true, currency = DepotCurrency.GOLD)
        }
    }
}

@Composable
private fun ArsenalTile(item: ArsenalItem, favorite: Boolean, active: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val colors = Theme.colors
    Row(
        Modifier.fillMaxWidth().height(64.dp).depotPanel(if (active) colors.pill else colors.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onSelect)
            .semantics { selected = active }.testTag("arsenal-item-${item.id}").padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(DepotGlyph.ARSENAL, arsenalRarityTint(item.rarity), Modifier.size(19.dp))
        Column(Modifier.weight(1f)) {
            FitText(item.title, 14f, colors.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
            val badge = if (favorite) "${item.rarity.title} · Favorite" else item.rarity.title
            FitText(badge, 12f, arsenalRarityTint(item.rarity), Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun ArsenalItemDetails(item: ArsenalItem) {
    val colors = Theme.colors
    FitText(item.title, 18f, colors.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
    FitText("${item.rarity.title} · ${item.slot.title}", 13f, arsenalRarityTint(item.rarity), Modifier.fillMaxWidth())
    if (item.modifiers.isEmpty()) FitText(item.modifierSummary(), 14f, colors.ink, Modifier.fillMaxWidth())
    item.modifiers.forEach { modifier ->
        FitText(modifier.stat.formatValue(modifier.value), 14f, colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
        modifier.legacyAffinity?.let { affinity ->
            FitText("${affinity.stat.formatValue(modifier.value)} � ${affinity.title} only",
                13f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        }
    }
}

@Composable
internal fun arsenalRarityTint(rarity: ArsenalRarity): Color {
    val c = Theme.colors
    return when (rarity) {
        ArsenalRarity.COMMON -> c.ink2
        ArsenalRarity.UNCOMMON -> c.accent
        ArsenalRarity.RARE -> depotTint(DepotCurrency.GEMS)
        ArsenalRarity.EPIC -> c.rare
        ArsenalRarity.LEGENDARY -> c.coin
        ArsenalRarity.MYTHIC -> c.danger
    }
}

@Composable
private fun ArsenalModal(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = Theme.colors
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 300.dp).depotPanel()
                .verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FitText(title, 18f, colors.ink, Modifier.weight(1f), true, maxLines = 2)
                DepotAction("Close", onClose, Modifier.width(60.dp).height(36.dp))
            }
            content()
        }
    }
}
