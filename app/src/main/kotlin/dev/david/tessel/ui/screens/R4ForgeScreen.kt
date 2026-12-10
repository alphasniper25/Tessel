package dev.david.tessel.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalCondition
import dev.david.tessel.core.equipment.ArsenalForgeAction
import dev.david.tessel.core.equipment.ArsenalForgeQuote
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.ArsenalForgeMotion
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme

private data class ForgeShowcaseAnimation(
    val id: Long, val motion: ArsenalForgeMotion, val previous: ArsenalCondition,
)

@Composable
internal fun R4ForgeScreen(
    store: ArsenalStore, ledger: Ledger, onBack: () -> Unit, onHome: () -> Unit = onBack,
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
    var picker by rememberSaveable { mutableStateOf(false) }
    var animation by remember { mutableStateOf<ForgeShowcaseAnimation?>(null) }
    val lab = BuildConfig.DEBUG && developer

    val listed = remember(inventory, favorites, category, grouped, sort.rarity, sort.shuffleSeed) {
        val slot = ArsenalSlot.base.getOrNull(category - 1)
        val matching = inventory.filtered(favoriteOnly = favorites).filter { slot == null || it.slot.parentCategory == slot }
        val ordered = sortGear(matching, sort.rarity, groupEffects = false, shuffleSeed = sort.shuffleSeed)
        if (grouped) ordered.sortedBy { it.slot.parentCategory.id } else ordered
    }
    val item = listed.firstOrNull { it.id == selected } ?: listed.firstOrNull()
    val activeAnimation = animation?.takeIf { it.id == item?.id }
    val progress = remember(activeAnimation) { Animatable(if (activeAnimation == null) 1f else 0f) }
    LaunchedEffect(activeAnimation) {
        if (activeAnimation != null) {
            progress.animateTo(1f, tween(activeAnimation.motion.durationMillis))
            animation = null
        }
    }
    val busy = txn.busy || activeAnimation != null
    val quotes = remember(inventory, item, ledger) {
        if (item == null) emptyMap() else ArsenalForgeAction.entries.mapNotNull { action ->
            store.forgeQuote(item.id, action)?.let { action to it }
        }.toMap()
    }

    R4Account("Forge", ledger, onBack, "r4-forge", busy, onHome, header = {
        ForgeHeader(ledger, busy, onBack, if (lab) ({ testTools = true }) else null)
    }) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(
                Modifier.weight(.25f).fillMaxHeight().r4Panel().padding(5.dp).testTag("forge-inventory-panel"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FitText("Equipment · ${listed.size}", 14f, c.ink, Modifier.fillMaxWidth(), true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    SmallButton("Favorites", { favorites = true; grid.requestScrollToItem(0) },
                        Modifier.weight(1f).height(32.dp).testTag("forge-favorites").semantics { this.selected = favorites },
                        active = favorites, enabled = !busy)
                    SmallButton("All", { favorites = false; category = 0; grouped = false; grid.requestScrollToItem(0) },
                        Modifier.weight(.63f).height(32.dp).testTag("forge-all").semantics { this.selected = !favorites },
                        active = !favorites, enabled = !busy)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    SmallButton(sort.rarity.label, { sort.cycleRarity(); grid.requestScrollToItem(0) },
                        Modifier.weight(1f).height(32.dp).testTag("forge-sort-rarity"), enabled = !busy)
                    SmallButton(ArsenalSlot.base.getOrNull(category - 1)?.title ?: "Type", { picker = true },
                        Modifier.weight(.65f).height(32.dp).testTag("forge-sort-type"),
                        active = category != 0 || grouped, enabled = !busy)
                }
                if (listed.isEmpty()) {
                    FitText(if (favorites) "No favorites match." else "No matching equipment.",
                        13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val cell = ((maxHeight - 8.dp) / 3f).coerceIn(61.dp, 100.dp)
                    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().testTag("forge-items"), state = grid,
                        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(listed, key = { it.id }) { shown ->
                            val assigned = inventory.presets.any { shown.id in it.slots.values }
                            val status = when {
                                shown.condition != ArsenalCondition.HEALTHY -> "${shown.condition.label} · ${shown.rarity.title}"
                                assigned -> "Preset · ${shown.rarity.title}"
                                else -> shown.rarity.title
                            }
                            R4GearCard(shown, { selected = shown.id; txn.message = "" },
                                Modifier.fillMaxWidth().height(cell).testTag("forge-item-${shown.id}"),
                                selected = item?.id == shown.id, favorite = shown.id in inventory.favorites,
                                enabled = !busy, status = status, iconSize = 25.dp)
                        }
                    }
                }
            }

            ForgeShowcase(
                item, item != null && item.id in inventory.favorites,
                item?.let { chosen -> inventory.presets.filter { chosen.id in it.slots.values }.map { it.name } }.orEmpty(),
                activeAnimation, { progress.value }, busy, Modifier.weight(.44f).fillMaxHeight(),
            ) {
                if (item != null) txn.save({ store.setFavorite(item.id, item.id !in inventory.favorites) })
            }

            Column(
                Modifier.weight(.31f).fillMaxHeight().r4Panel().padding(5.dp).testTag("forge-controls-panel"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (item == null) {
                    FitText("Select equipment to inspect its modifiers.", 14f, c.ink2, maxLines = 2)
                } else {
                    val fill = quotes[ArsenalForgeAction.FILL]
                    val reroll = quotes[ArsenalForgeAction.REROLL]
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FitText("Modifiers", 14f, c.ink, Modifier.weight(1f), true)
                        FitText("Durability ${item.durability} / ${item.rarity.forgeDurability}", 11f,
                            if (item.condition != ArsenalCondition.HEALTHY) c.danger else c.ink2,
                            Modifier.testTag("forge-durability"), true)
                    }
                    ForgeDurability(item)
                    key(item.id) {
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("forge-inspector"),
                            verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (item.archetype.gameplay) {
                                ForgeModifiers(item, busy, fill, fill?.let { forgeIssue(it, ledger) }, { confirmation = fill }) { index, locked ->
                                    txn.save({ store.setModifierLocked(item.id, index, locked) })
                                }
                            } else FitText("Visual equipment", 13f, c.ink2)
                        }
                    }
                    if (item.modifiers.isNotEmpty()) FitText("Locks are free. Gems apply when rerolling locked equipment.",
                        10f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                    val outlook = reroll?.blocked ?: when {
                        reroll == null -> "No modifier actions available."
                        reroll.breakChanceBp > 0 -> "Cracked · ${forgePercent(reroll.breakChanceBp)} chance to break."
                        else -> "${forgePercent(reroll.replacementChanceBp)} replacement chance per unlocked modifier."
                    }
                    FitText(outlook, 11f, if (item.condition != ArsenalCondition.HEALTHY) c.danger else c.ink2,
                        Modifier.fillMaxWidth().testTag("forge-outlook"), maxLines = 2)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        ForgeActionButton(reroll, ArsenalForgeAction.REROLL, ledger, busy, Modifier.weight(1f)) { confirmation = it }
                        ForgeActionButton(quotes[ArsenalForgeAction.REPAIR], ArsenalForgeAction.REPAIR, ledger, busy,
                            Modifier.weight(1f), primary = item.broken) { confirmation = it }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        ForgeActionButton(quotes[ArsenalForgeAction.DISMANTLE], ArsenalForgeAction.DISMANTLE, ledger, busy,
                            Modifier.weight(1f)) { confirmation = it }
                        DepotAction("Unlock all", { txn.save({ store.unlockAllModifiers(item.id) }) },
                            Modifier.weight(1f).height(35.dp).testTag("forge-unlock-all"),
                            enabled = !busy && !item.broken && item.modifiers.any { it.locked })
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 19.dp), contentAlignment = Alignment.CenterStart) {
            R4Message(txn.message)
        }
    }

    if (picker) R4Modal("Equipment type", { picker = false }, wide = true, widthFraction = .46f) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("forge-categories"),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            (listOf("Any type") + ArsenalSlot.base.map { it.title }).chunked(2).forEachIndexed { row, values ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((column, title) in values.withIndex()) {
                        val choice = row * 2 + column
                        SmallButton(title, { category = choice; grid.requestScrollToItem(0); picker = false },
                            Modifier.weight(1f).height(36.dp), active = choice == category)
                    }
                }
            }
            SmallButton(if (grouped) "Type: Grouped" else "Group by type", {
                grouped = !grouped
                grid.requestScrollToItem(0)
                picker = false
            }, Modifier.fillMaxWidth().height(36.dp), active = grouped)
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
                    val motion = when (accepted.action) {
                        ArsenalForgeAction.REPAIR -> ArsenalForgeMotion.REPAIR
                        ArsenalForgeAction.REROLL -> if (result.broken) ArsenalForgeMotion.BREAK else ArsenalForgeMotion.FORGE
                        ArsenalForgeAction.FILL -> ArsenalForgeMotion.FORGE
                        ArsenalForgeAction.DISMANTLE -> null
                    }
                    animation = motion?.let { ForgeShowcaseAnimation(accepted.item.id, it, accepted.item.condition) }
                    txn.message = when (accepted.action) {
                        ArsenalForgeAction.REROLL -> when {
                            result.broken -> "Equipment broke. Repair it to equip or forge it."
                            result.item?.condition == ArsenalCondition.CRACKED -> "Cracked equipment remains usable. The next reroll can break it."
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
        selected = { selected = it; favorites = false; category = 0; testTools = false },
    )
}

@Composable
private fun ForgeHeader(ledger: Ledger, busy: Boolean, back: () -> Unit, testTools: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DepotAction("‹ Equipment", back, Modifier.width(102.dp).fillMaxHeight(), enabled = !busy)
        FitText("FORGE", 22f, Theme.colors.ink, Modifier.weight(1f), true)
        DepotWallet(DepotCurrency.GOLD, ledger)
        DepotWallet(DepotCurrency.GEMS, ledger)
        if (testTools != null) DepotAction("DEV ON", testTools, Modifier.width(72.dp).fillMaxHeight().testTag("forge-test-tools"),
            enabled = !busy, primary = true)
    }
}

@Composable
private fun ForgeShowcase(
    item: ArsenalItem?, favorite: Boolean, assignments: List<String>, animation: ForgeShowcaseAnimation?,
    progress: () -> Float, busy: Boolean, modifier: Modifier, toggleFavorite: () -> Unit,
) {
    val c = Theme.colors
    val art = remember { ArsenalGearArt() }
    Column(modifier.r4Panel().padding(6.dp).testTag("forge-showcase"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().r4Panel(fill = c.ground), contentAlignment = Alignment.Center) {
            if (item == null) FitText("Select equipment", 16f, c.ink2)
            else Canvas(Modifier.fillMaxSize().testTag("forge-showcase-art")) {
                val r = size.minDimension * .34f
                val phase = progress()
                val pulse = if (animation == null) 0f else kotlin.math.sin(phase * kotlin.math.PI.toFloat())
                val ring = when (animation?.motion) {
                    ArsenalForgeMotion.BREAK -> c.danger
                    ArsenalForgeMotion.FORGE -> c.coin
                    ArsenalForgeMotion.REPAIR -> c.accent
                    null -> c.line
                }
                drawCircle(c.raised, r * 1.24f, center)
                drawCircle(ring, r * (1.24f + pulse * .13f), center, style = Stroke(1.3.dp.toPx()))
                drawCircle(c.line, r * 1.08f, center, style = Stroke(1.dp.toPx()))
                art.drawIcon(drawContext.canvas.nativeCanvas, item, center.x, center.y, r, animation?.motion,
                    animation?.previous ?: item.condition, phase)
            }
        }
        if (item != null) {
            FitText(item.title, 19f, arsenalRarityTint(item.rarity), Modifier.fillMaxWidth(), true, maxLines = 2)
            FitText("${item.rarity.title} · ${item.slot.title} · ${item.modifierCapacity} slots",
                12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DepotAction(if (favorite) "★ Favorite" else "☆ Favorite", toggleFavorite,
                    Modifier.width(86.dp).height(33.dp).testTag("forge-favorite"), enabled = !busy)
                if (assignments.isNotEmpty()) FitText("${if (item.broken) "Inactive in" else "Assigned to"} ${assignments.joinToString()}",
                    11f, c.ink2, Modifier.weight(1f), maxLines = 2)
            }
            val condition = when (item.condition) {
                ArsenalCondition.HEALTHY -> "Healthy"
                ArsenalCondition.CRACKED -> "Cracked · Usable"
                ArsenalCondition.BROKEN -> "Broken · Repair required"
            }
            FitText(if (item.testOnly) "$condition · Test equipment" else condition, 12f,
                if (item.condition == ArsenalCondition.HEALTHY) c.ink2 else c.danger, Modifier.fillMaxWidth(), maxLines = 2)
        }
    }
}

@Composable
private fun ForgeDurability(item: ArsenalItem) {
    val c = Theme.colors
    val maximum = item.rarity.forgeDurability
    Canvas(Modifier.fillMaxWidth().height(5.dp).testTag("forge-durability-pips")) {
        val pitch = size.width / maximum
        val width = (pitch - 1.dp.toPx()).coerceAtLeast(.4f)
        for (index in 0 until maximum) {
            drawRect(if (index < item.durability) c.accent else if (item.broken) c.danger.copy(alpha = .35f) else c.line,
                Offset(index * pitch, 0f), androidx.compose.ui.geometry.Size(width, size.height))
        }
    }
}

@Composable
private fun ForgeActionButton(
    quote: ArsenalForgeQuote?, action: ArsenalForgeAction, ledger: Ledger, busy: Boolean, modifier: Modifier,
    primary: Boolean = action == ArsenalForgeAction.REROLL, review: (ArsenalForgeQuote) -> Unit,
) {
    val issue = quote?.let { forgeIssue(it, ledger) }
    val label = if (action == ArsenalForgeAction.REROLL) "Forge" else action.label
    val caption = if (quote != null && quote.blocked == null) "$label · ${forgeAmounts(quote)}" else label
    DepotAction(caption, { if (quote != null) review(quote) }, modifier.height(36.dp)
        .testTag("forge-action-${action.name.lowercase()}").semantics { if (issue != null) stateDescription = issue },
        enabled = quote != null && issue == null && !busy, primary = primary)
}

@Composable
private fun ForgeModifiers(
    item: ArsenalItem, busy: Boolean, fill: ArsenalForgeQuote?, fillIssue: String?, onFill: () -> Unit,
    setLocked: (Int, Boolean) -> Unit,
) {
    val c = Theme.colors
    for (passive in item.archetype.innatePassives) {
        FitText(passive.label(), 12f, c.accent, Modifier.fillMaxWidth(), maxLines = 2)
    }
    repeat(item.modifierCapacity) { index ->
        val modifier = item.modifiers.getOrNull(index)
        Row(Modifier.fillMaxWidth().r4Panel(fill = c.raised).padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (modifier == null) {
                FitText("Empty slot", 12f, c.ink2, Modifier.weight(1f).testTag("forge-empty-$index"))
                if (index == item.modifiers.size && fill != null) DepotAction("Fill · ${forgeAmounts(fill)}", onFill,
                    Modifier.width(71.dp).height(34.dp).testTag("forge-action-fill")
                        .semantics { if (fillIssue != null) stateDescription = fillIssue }, enabled = !busy && fillIssue == null)
            } else {
                Column(Modifier.weight(1f)) {
                    FitText(modifier.stat.formatValue(modifier.value), 12f, c.ink, Modifier.fillMaxWidth(), maxLines = 2)
                    modifier.legacyAffinity?.let { affinity ->
                        FitText("${affinity.stat.formatValue(modifier.value)} for ${affinity.title}", 11f, c.ink2,
                            Modifier.fillMaxWidth(), maxLines = 2)
                    }
                }
                DepotAction(if (modifier.locked) "Unlock" else "Lock", { setLocked(index, !modifier.locked) },
                    Modifier.width(54.dp).height(34.dp).testTag("forge-lock-$index")
                        .semantics { stateDescription = if (modifier.locked) "Locked" else "Unlocked" },
                    enabled = !busy && !item.broken, primary = modifier.locked)
            }
        }
    }
}


@Composable
private fun ForgeReview(
    quote: ArsenalForgeQuote, issue: String?, txn: R4Transactions, close: () -> Unit, confirm: () -> Unit,
) {
    val c = Theme.colors
    val risk = quote.action == ArsenalForgeAction.REROLL && quote.breakChanceBp > 0
    R4Modal(if (risk) "Confirm risky reroll" else "Confirm ${quote.action.label.lowercase()}", close,
        wide = true, widthFraction = .64f, heightFraction = .82f) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FitText(quote.item.title, 19f, arsenalRarityTint(quote.item.rarity), Modifier.fillMaxWidth(), true)
            FitText(forgeAmounts(quote), 16f, c.ink,
                Modifier.fillMaxWidth().testTag("forge-review-price").semantics(mergeDescendants = true) {}, true)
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
                FitText("${forgePercent(quote.breakChanceBp)} chance to break the item. Repairing requires Gems.",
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
