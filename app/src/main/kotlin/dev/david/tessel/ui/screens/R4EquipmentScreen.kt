package dev.david.tessel.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalCondition
import dev.david.tessel.core.equipment.ArsenalForgeAction
import dev.david.tessel.core.equipment.ArsenalForgeQuote
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.equipment.combinedModifiers
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.ArsenalBodyVisual
import dev.david.tessel.platform.game.ArsenalForgeMotion
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.theme.Theme
import kotlin.math.PI
import kotlin.math.sin

internal enum class R4EquipmentTab { Equipment, Forge }

private enum class GearFilterPage { Type, Effects, Color, Shape }
private enum class GearEffect { All, Abilities, Passives, Visual }
private data class GearTransition(val previous: ArsenalItem, val updated: ArsenalItem, val motion: ArsenalForgeMotion)

@Composable
internal fun R4EquipmentScreen(
    store: ArsenalStore, ledger: Ledger, frame: TankEvolution, onBack: () -> Unit,
    settings: Settings = Settings(), initialTab: R4EquipmentTab = R4EquipmentTab.Equipment, developer: Boolean = false,
) {
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    val sort = rememberGearSort()
    val grid = rememberLazyGridState()
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var selected by rememberSaveable { mutableLongStateOf(0L) }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var grouped by rememberSaveable { mutableStateOf(false) }
    var effect by rememberSaveable { mutableStateOf(GearEffect.All) }
    var palette by rememberSaveable { mutableIntStateOf(-1) }
    var shape by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<GearFilterPage?>(null) }
    var compare by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    var testTools by rememberSaveable { mutableStateOf(false) }
    var dismantle by remember { mutableStateOf<ArsenalForgeQuote?>(null) }
    var pending by remember { mutableStateOf<ArsenalForgeQuote?>(null) }
    var transition by remember { mutableStateOf<GearTransition?>(null) }
    val lab = BuildConfig.DEBUG && developer

    val listed = remember(inventory, favorites, category, grouped, effect, palette, shape, sort.rarity, sort.shuffleSeed) {
        val slot = ArsenalSlot.fromId(category - 1)
        val matching = inventory.filtered(favoriteOnly = favorites).filter { gear ->
            (slot == null || gear.slot.parentCategory == slot) &&
                (palette < 0 || ArsenalPalette.forItem(gear).id == palette) &&
                (shape.isEmpty() || gear.shapeFilterKey() == shape) &&
                when (effect) {
                    GearEffect.All -> true
                    GearEffect.Abilities -> gear.archetype.hasTraining
                    GearEffect.Passives -> gear.modifiers.isNotEmpty() || gear.archetype.innatePassives.isNotEmpty()
                    GearEffect.Visual -> !gear.archetype.gameplay
                }
        }
        val ordered = sortGear(matching, sort.rarity, groupEffects = false, shuffleSeed = sort.shuffleSeed)
        if (grouped) ordered.sortedBy { it.slot.parentCategory.id } else ordered
    }
    val item = listed.firstOrNull { it.id == selected } ?: listed.firstOrNull()
    val animation = transition?.takeIf { it.previous.id == item?.id }
    val progress = remember(animation) { Animatable(if (animation == null) 1f else 0f) }
    val reveal by remember(progress) { derivedStateOf { progress.value >= .82f } }
    LaunchedEffect(animation) {
        if (animation != null) {
            progress.animateTo(1f, tween(animation.motion.durationMillis))
            transition = null
        }
    }
    val artItem = animation?.updated ?: pending?.item ?: item
    val detailsItem = pending?.item ?: if (animation != null) {
        if (reveal) animation.updated else animation.previous
    } else item
    val busy = txn.busy || pending != null || animation != null
    val quotes = remember(inventory, item, ledger) {
        if (item == null) emptyMap() else ArsenalForgeAction.entries.mapNotNull { action ->
            store.forgeQuote(item.id, action)?.let { action to it }
        }.toMap()
    }

    fun resetFilters() {
        favorites = false
        category = 0
        grouped = false
        effect = GearEffect.All
        palette = -1
        shape = ""
        grid.requestScrollToItem(0)
    }
    fun execute(quote: ArsenalForgeQuote) {
        if (busy || pending != null || transition != null || forgeIssue(quote, ledger) != null) return
        pending = quote
        txn.run({ store.forge(quote) }) { result ->
            pending = null
            if (result == null) {
                txn.message = "Forge action could not be saved."
            } else {
                dismantle = null
                val motion = when (quote.action) {
                    ArsenalForgeAction.REROLL -> if (result.broken) ArsenalForgeMotion.BREAK else ArsenalForgeMotion.FORGE
                    ArsenalForgeAction.REPAIR -> ArsenalForgeMotion.REPAIR
                    ArsenalForgeAction.DISMANTLE -> null
                }
                val updated = result.item
                if (motion != null && updated != null) transition = GearTransition(quote.item, updated, motion)
                txn.message = when (quote.action) {
                    ArsenalForgeAction.REROLL -> when {
                        result.broken -> "Broken \u00b7 Repair required"
                        result.changedModifiers == 0 -> "No modifiers changed."
                        result.changedModifiers == 1 -> "1 modifier changed."
                        else -> "${result.changedModifiers} modifiers changed."
                    }
                    ArsenalForgeAction.REPAIR -> "Equipment repaired."
                    ArsenalForgeAction.DISMANTLE -> "Equipment dismantled."
                }
            }
        }
    }
    fun goBack() {
        if (tab == R4EquipmentTab.Forge) tab = R4EquipmentTab.Equipment
        else onBack()
    }

    R4Account("Equipment", ledger, ::goBack, "r4-equipment", busy, header = {
        EquipmentHeader(
            tab, ledger, busy, ::goBack, { tab = it }, if (lab) ({ testTools = true }) else null,
        )
    }) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(
                Modifier.weight(.25f).fillMaxHeight().r4Panel().padding(5.dp).testTag("equipment-inventory-panel"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val c = Theme.colors
                FitText("Equipment \u00b7 ${listed.size}", 14f, c.ink, Modifier.fillMaxWidth(), true)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    SmallButton("Favorites", { favorites = !favorites; grid.requestScrollToItem(0) },
                        Modifier.weight(1f).height(30.dp).testTag("forge-favorites").semantics { this.selected = favorites },
                        active = favorites, enabled = !busy)
                    SmallButton("All", ::resetFilters,
                        Modifier.weight(.61f).height(30.dp).testTag("forge-all"), enabled = !busy)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    SmallButton(sort.rarity.label, { sort.cycleRarity(); grid.requestScrollToItem(0) },
                        Modifier.weight(1f).height(30.dp).testTag("r4-equipment-rarity"), enabled = !busy)
                    SmallButton(ArsenalSlot.fromId(category - 1)?.title ?: "Type", { filter = GearFilterPage.Type },
                        Modifier.weight(.67f).height(30.dp).testTag("forge-sort-type"), enabled = !busy,
                        active = category != 0 || grouped)
                }
                SmallButton("Filters", { filter = GearFilterPage.Effects },
                    Modifier.fillMaxWidth().height(28.dp).testTag("equipment-filters"), enabled = !busy,
                    active = effect != GearEffect.All || palette >= 0 || shape.isNotEmpty())
                if (listed.isEmpty()) {
                    FitText(if (favorites) "No favorites match." else "No matching equipment.",
                        13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val cell = ((maxHeight - 8.dp) / 3f).coerceIn(59.dp, 100.dp)
                    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().testTag("r4-equipment-items"), state = grid,
                        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(listed, key = { it.id }) { shown ->
                            val assigned = inventory.presets.any { shown.id in it.slots.values }
                            val status = when {
                                shown.condition != ArsenalCondition.HEALTHY -> "${shown.condition.label} \u00b7 ${shown.rarity.title}"
                                assigned -> "Preset \u00b7 ${shown.rarity.title}"
                                else -> shown.rarity.title
                            }
                            R4GearCard(shown, { selected = shown.id; txn.message = "" },
                                Modifier.fillMaxWidth().height(cell).testTag("r4-owned-${shown.id}"),
                                selected = item?.id == shown.id, favorite = shown.id in inventory.favorites,
                                enabled = !busy, status = status, iconSize = 25.dp)
                        }
                    }
                }
            }
            EquipmentShowcase(
                artItem, detailsItem, animation, { progress.value }, reveal,
                Modifier.weight(.44f).fillMaxHeight(), busy, { details = true },
            )
            if (tab == R4EquipmentTab.Forge) {
                ForgeControls(
                    detailsItem, quotes, ledger, busy, Modifier.weight(.31f).fillMaxHeight(),
                    reveal = Modifier.forgeReveal(animation, { progress.value }, reveal),
                    onAction = { if (it.action == ArsenalForgeAction.DISMANTLE) dismantle = it else execute(it) },
                    lock = { index, locked -> item?.let { txn.save({ store.setModifierLocked(it.id, index, locked) }) } },
                    unlockAll = { item?.let { txn.save({ store.unlockAllModifiers(it.id) }) } },
                )
            } else EquipmentControls(
                item, inventory, busy, Modifier.weight(.31f).fillMaxHeight(),
                equip = { id, slot -> txn.save({ store.equip(inventory.activePreset, slot, id) }) },
                favorite = { gear -> txn.save({ store.setFavorite(gear.id, gear.id !in inventory.favorites) }) },
                compare = { compare = true },
                openForge = { tab = R4EquipmentTab.Forge },
            )
        }
        Box(Modifier.fillMaxWidth().height(17.dp), contentAlignment = Alignment.CenterStart) {
            R4Message(if (animation != null && !reveal) when (animation.motion) {
                ArsenalForgeMotion.FORGE -> "Rerolling\u2026"
                ArsenalForgeMotion.BREAK -> "Rerolling\u2026"
                ArsenalForgeMotion.REPAIR -> "Repairing\u2026"
            } else txn.message)
        }
    }

    filter?.let { page ->
        EquipmentFilters(page, { filter = it }, inventory, category, grouped, effect, palette, shape,
            selectType = { category = it; grid.requestScrollToItem(0); filter = null },
            groupTypes = { grouped = !grouped; grid.requestScrollToItem(0); filter = null },
            selectEffect = { effect = it; grid.requestScrollToItem(0); filter = null },
            selectColor = { palette = it; grid.requestScrollToItem(0); filter = null },
            selectShape = { shape = it; grid.requestScrollToItem(0); filter = null },
        )
    }
    if (compare && item != null) R4Modal("Compare equipment", { compare = false }, wide = true, widthFraction = .59f) {
        R4Compare(inventory, item, frame, ledger, settings)
    }
    if (details && detailsItem != null) R4Modal("Equipment bonuses", { details = false }, wide = true, widthFraction = .74f) {
        EquipmentBonuses(detailsItem)
    }
    dismantle?.let { quote ->
        val issue = if (quotes[ArsenalForgeAction.DISMANTLE] != quote) "Equipment changed. Review the current quote."
        else forgeIssue(quote, ledger)
        ForgeDismantleReview(quote, issue, txn, close = { if (!busy) dismantle = null }) { execute(quote) }
    }
    if (lab && testTools) ForgeTestTools(
        item, store, txn, close = { if (!busy) testTools = false },
        selected = { resetFilters(); selected = it; testTools = false },
    )
}

@Composable
private fun EquipmentHeader(
    tab: R4EquipmentTab, ledger: Ledger, busy: Boolean, back: () -> Unit,
    changeTab: (R4EquipmentTab) -> Unit, testTools: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        DepotAction(if (tab == R4EquipmentTab.Forge) "\u2039 Equipment" else "\u2039 Home", back,
            Modifier.width(88.dp).fillMaxHeight().testTag("equipment-back"), enabled = !busy)
        for (page in R4EquipmentTab.entries) {
            DepotAction(page.name, { changeTab(page) },
                Modifier.widthIn(min = 70.dp).fillMaxHeight().testTag("equipment-tab-${page.name.lowercase()}")
                    .semantics { selected = tab == page }, enabled = !busy, primary = tab == page)
        }
        Spacer(Modifier.weight(1f))
        DepotWallet(DepotCurrency.GOLD, ledger)
        DepotWallet(DepotCurrency.GEMS, ledger)
        if (testTools != null) DepotAction("DEV ON", testTools, Modifier.width(65.dp).fillMaxHeight().testTag("forge-test-tools"),
            enabled = !busy, primary = true)
    }
}

@Composable
private fun EquipmentShowcase(
    artItem: ArsenalItem?, info: ArsenalItem?, animation: GearTransition?, progress: () -> Float, reveal: Boolean,
    modifier: Modifier, busy: Boolean, inspect: () -> Unit,
) {
    val c = Theme.colors
    val art = remember { ArsenalGearArt() }
    Column(modifier.r4Panel().padding(6.dp).testTag("equipment-showcase"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().r4Panel(fill = c.ground), contentAlignment = Alignment.Center) {
            if (artItem == null) FitText("Select equipment", 16f, c.ink2)
            else Canvas(Modifier.fillMaxSize().testTag("forge-showcase-art")) {
                val r = size.minDimension * .34f
                val phase = progress()
                val pulse = if (animation == null) 0f else sin(phase * PI.toFloat())
                val ring = when (animation?.motion) {
                    ArsenalForgeMotion.BREAK -> c.danger
                    ArsenalForgeMotion.FORGE -> c.coin
                    ArsenalForgeMotion.REPAIR -> c.accent
                    null -> c.line
                }
                drawCircle(c.raised, r * 1.24f, center)
                drawCircle(ring, r * (1.24f + pulse * .13f), center, style = Stroke(1.3.dp.toPx()))
                drawCircle(c.line, r * 1.08f, center, style = Stroke(1.dp.toPx()))
                art.drawIcon(drawContext.canvas.nativeCanvas, artItem, center.x, center.y, r, animation?.motion,
                    animation?.previous?.condition ?: artItem.condition, phase)
            }
        }
        if (info != null) {
            val tint = arsenalRarityTint(info.rarity)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FitText(info.title, 19f, tint, Modifier.weight(1f), true, maxLines = 2)
                FitText(info.rarity.title, 12f, tint, bold = true)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val condition = when (info.condition) {
                    ArsenalCondition.HEALTHY -> "Healthy"
                    ArsenalCondition.CRACKED -> "Cracked \u00b7 Usable"
                    ArsenalCondition.BROKEN -> "Broken \u00b7 Repair required"
                }
                FitText(condition, 11f, if (info.broken || info.durability == 0) c.danger else c.ink2, Modifier.weight(1f))
                if (info.archetype.gameplay) FitText("Durability ${info.durability}/${info.rarity.forgeDurability}",
                    11f, c.ink2, Modifier.testTag("forge-durability"), true)
            }
            if (info.archetype.gameplay) {
                ForgeDurability(info)
                Column(Modifier.fillMaxWidth().forgeReveal(animation, progress, reveal)) {
                    EquipmentBonuses(info, compact = true)
                }
                Row(Modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FitText(ArsenalUpgradeOpportunities.laneLabel(info.slot), 11f, c.ink2, Modifier.weight(1f))
                    SmallButton("Details", inspect, Modifier.width(62.dp).fillMaxHeight().testTag("equipment-bonuses-details"), enabled = !busy)
                }
            } else FitText("Visual equipment", 12f, c.ink2)
        }
    }
}

private fun Modifier.forgeReveal(animation: GearTransition?, progress: () -> Float, revealed: Boolean): Modifier =
    graphicsLayer {
        alpha = if (animation == null || !revealed) 1f else .55f + .45f * ((progress() - .82f) / .18f).coerceIn(0f, 1f)
    }

@Composable
private fun EquipmentBonuses(item: ArsenalItem, compact: Boolean = false) {
    val c = Theme.colors
    val bonuses = remember(item) { item.combinedModifiers() }
    if (item.broken) FitText("Bonuses inactive until repaired", 11f, c.danger)
    if (bonuses.isEmpty()) FitText("No stat bonuses", 12f, c.ink2)
    val columns = if (compact) 2 else 3
    val visible = if (compact) bonuses.take(6) else bonuses
    for (row in visible.chunked(columns)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (bonus in row) {
                FitText(bonus.label(), if (compact) 12f else 14f, c.accent, Modifier.weight(1f), maxLines = if (compact) 1 else 2)
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (!compact && item.archetype.hasTraining) {
        FitText("Campaign skill tree \u00b7 ${ArsenalUpgradeOpportunities.laneLabel(item.slot)}", 14f, c.ink2,
            Modifier.fillMaxWidth(), maxLines = 2)
    }
}

@Composable
private fun EquipmentControls(
    item: ArsenalItem?, inventory: ArsenalInventory, busy: Boolean, modifier: Modifier,
    equip: (Long?, ArsenalSlot) -> Unit, favorite: (ArsenalItem) -> Unit, compare: () -> Unit, openForge: () -> Unit,
) {
    val c = Theme.colors
    Column(modifier.r4Panel().padding(5.dp).testTag("equipment-controls-panel"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FitText("Manage equipment", 14f, c.ink, Modifier.fillMaxWidth(), true)
        if (item == null) {
            FitText("Select equipment to inspect.", 13f, c.ink2)
            return
        }
        val preset = inventory.presets[inventory.activePreset]
        val equipped = preset[item.slot] == item.id
        val slotAvailable = !item.broken && inventory.draftLoadout(inventory.activePreset, item.slot, item.id) != null
        val assignments = inventory.presets.filter { item.id in it.slots.values }.map { it.name }
        FitText(item.slot.title, 13f, c.ink2, Modifier.fillMaxWidth())
        when {
            assignments.isNotEmpty() -> FitText("${if (item.broken) "Inactive in" else "Assigned to"} ${assignments.joinToString()}",
                13f, c.accent, Modifier.fillMaxWidth(), maxLines = 2)
            item.broken -> FitText("Repair in the Forge to equip", 13f, c.danger, Modifier.fillMaxWidth(), maxLines = 2)
            !slotAvailable -> FitText("Unlock this slot with a higher-rarity body.", 13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        }
        Spacer(Modifier.weight(1f))
        DepotAction(if (equipped) "Unequip from ${preset.name}" else "Equip to ${preset.name}",
            { equip(if (equipped) null else item.id, item.slot) }, Modifier.fillMaxWidth().height(35.dp).testTag("r4-equip"),
            enabled = !busy && (equipped || slotAvailable), primary = !equipped && slotAvailable)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DepotAction(if (item.id in inventory.favorites) "\u2605 Favorite" else "Favorite", { favorite(item) },
                Modifier.weight(1f).height(34.dp).testTag("r4-favorite"), enabled = !busy)
            DepotAction("Compare", compare, Modifier.weight(1f).height(34.dp).testTag("equipment-compare"),
                enabled = !busy && !equipped && slotAvailable)
        }
        DepotAction("Forge", openForge, Modifier.fillMaxWidth().height(35.dp).testTag("equipment-forge"),
            enabled = !busy, primary = true)
    }
}

private fun ArsenalItem.shapeFilterKey(): String =
    if (slot == ArsenalSlot.BODY) "BODY_${ArsenalBodyVisual.of(this).shape.name}" else archetype.geometry.shape.name

@Composable
private fun EquipmentFilters(
    page: GearFilterPage, setPage: (GearFilterPage?) -> Unit, inventory: ArsenalInventory,
    type: Int, grouped: Boolean, effect: GearEffect, color: Int, shape: String,
    selectType: (Int) -> Unit, groupTypes: () -> Unit, selectEffect: (GearEffect) -> Unit,
    selectColor: (Int) -> Unit, selectShape: (String) -> Unit,
) {
    R4Modal("Inventory filters", { setPage(null) }, wide = true, widthFraction = .73f) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (section in GearFilterPage.entries) {
                SmallButton(section.name, { setPage(section) }, Modifier.weight(1f).height(31.dp), active = section == page)
            }
        }
        when (page) {
            GearFilterPage.Type -> {
                val values = listOf(0 to "Any type") + ArsenalSlot.base.map { it.id + 1 to it.title }
                FilterChoices(values, type, selectType)
                SmallButton("Group by type", groupTypes, Modifier.fillMaxWidth().height(32.dp), active = grouped)
            }
            GearFilterPage.Effects -> FilterChoices(
                listOf(GearEffect.All to "Any effect", GearEffect.Abilities to "Abilities",
                    GearEffect.Passives to "Passives", GearEffect.Visual to "Visual equipment"),
                effect, selectEffect,
            )
            GearFilterPage.Color -> {
                val choices = listOf(-1 to "Any color") + ArsenalPalette.entries.map { it.id to it.name.filterTitle() }
                FilterChoices(choices, color, selectColor)
            }
            GearFilterPage.Shape -> {
                val shapes = remember(inventory) { inventory.items.values.map { it.shapeFilterKey() }.distinct().sorted() }
                FilterChoices(listOf("" to "Any shape") + shapes.map { it to it.filterTitle() }, shape, selectShape)
            }
        }
    }
}

@Composable
private fun <T> FilterChoices(choices: List<Pair<T, String>>, selected: T, pick: (T) -> Unit) {
    for (row in choices.chunked(4)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((value, label) in row) SmallButton(label, { pick(value) }, Modifier.weight(1f).height(30.dp), active = value == selected)
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun String.filterTitle(): String = lowercase().split('_').joinToString(" ") { it.replaceFirstChar(Char::uppercaseChar) }
