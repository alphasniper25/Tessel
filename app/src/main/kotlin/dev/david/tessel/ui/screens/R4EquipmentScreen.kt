package dev.david.tessel.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalBulkDismantleQuote
import dev.david.tessel.core.equipment.ArsenalCondition
import dev.david.tessel.core.equipment.ArsenalForgeAction
import dev.david.tessel.core.equipment.ArsenalForgeQuote
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.equipment.combinedModifiers
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.ArsenalForgeMotion
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.theme.Theme
import kotlin.math.PI
import kotlin.math.sin

private enum class WorkshopRarityOrder(val glyph: String, val state: String, val order: GearRarityOrder) {
    Off("\u25c6", "Off", GearRarityOrder.Unranked),
    Descending("\u25c6\u2193", "Highest first", GearRarityOrder.Highest),
    Ascending("\u25c6\u2191", "Lowest first", GearRarityOrder.Lowest);

    fun next(): WorkshopRarityOrder = entries[(ordinal + 1) % entries.size]
}

private data class GearTransition(val previous: ArsenalItem, val updated: ArsenalItem?, val motion: ArsenalForgeMotion)

@Composable
internal fun R4EquipmentScreen(
    store: ArsenalStore, ledger: Ledger, frame: TankEvolution, onBack: () -> Unit,
    settings: Settings = Settings(), developer: Boolean = false,
) {
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    val grid = rememberLazyGridState()
    var selected by rememberSaveable { mutableLongStateOf(0L) }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var equipped by rememberSaveable { mutableStateOf(false) }
    var categoryId by rememberSaveable { mutableIntStateOf(-1) }
    var abilities by rememberSaveable { mutableStateOf(false) }
    var rarity by rememberSaveable { mutableStateOf(WorkshopRarityOrder.Off) }
    val category = ArsenalSlot.fromId(categoryId)
    var compare by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    var testTools by rememberSaveable { mutableStateOf(false) }
    var dismantle by remember { mutableStateOf<ArsenalForgeQuote?>(null) }
    var bulkReview by remember { mutableStateOf<ArsenalBulkDismantleQuote?>(null) }
    var pending by remember { mutableStateOf<ArsenalForgeQuote?>(null) }
    var transition by remember { mutableStateOf<GearTransition?>(null) }
    val lab = BuildConfig.DEBUG && developer

    val presetUses = remember(inventory.presets) {
        buildMap<Long, Set<Int>> {
            for ((index, preset) in inventory.presets.withIndex()) {
                for (id in preset.slots.values) put(id, get(id).orEmpty() + index)
            }
        }
    }
    val bulkQuote = remember(inventory, ledger.canEarnAccountRewards, ledger.gold, ledger.gems) { store.bulkDismantleQuote() }
    val listed = remember(inventory, favorites, equipped, category, abilities, rarity) {
        val matching = inventory.filtered(favoriteOnly = favorites).filter { gear ->
            (category == null || gear.slot.parentCategory == category) &&
                (!abilities || gear.archetype.hasTraining) && (!equipped || gear.id in presetUses)
        }
        sortGear(matching, rarity.order, groupAffinities = false, shuffleSeed = 0L)
    }
    val item = listed.firstOrNull { it.id == selected } ?: listed.firstOrNull()
    val animation = transition
    val progress = remember(animation) { Animatable(if (animation == null) 1f else 0f) }
    val reveal by remember(progress) { derivedStateOf { progress.value >= .82f } }
    LaunchedEffect(animation) {
        if (animation != null) {
            progress.animateTo(1f, tween(animation.motion.durationMillis))
            transition = null
        }
    }
    val artItem = animation?.let { it.updated ?: it.previous } ?: pending?.item ?: item
    val detailsItem = pending?.item ?: if (animation != null) {
        if (reveal) animation.updated else animation.previous
    } else item
    val busy = txn.busy || pending != null || animation != null
    val quotes = remember(inventory, item, ledger) {
        if (item == null) emptyMap() else ArsenalForgeAction.entries.mapNotNull { action ->
            store.forgeQuote(item.id, action)?.let { action to it }
        }.toMap()
    }

    fun execute(quote: ArsenalForgeQuote) {
        if (busy || pending != null || transition != null || forgeIssue(quote, ledger, store.sandbox) != null) return
        pending = quote
        txn.run({ store.forge(quote) }) { result ->
            pending = null
            if (result == null) {
                txn.message = "Forge action could not be saved."
            } else {
                dismantle = null
                val motion = when (quote.action) {
                    ArsenalForgeAction.REROLL -> if (result.destroyed) ArsenalForgeMotion.BREAK else ArsenalForgeMotion.FORGE
                    ArsenalForgeAction.REPAIR -> ArsenalForgeMotion.REPAIR
                    ArsenalForgeAction.DISMANTLE -> null
                }
                val updated = result.item
                if (motion != null) transition = GearTransition(quote.item, updated, motion)
                if (updated == null && selected == quote.item.id) selected = 0L
                txn.message = when (quote.action) {
                    ArsenalForgeAction.REROLL -> when {
                        result.destroyed -> "Equipment permanently destroyed."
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
    R4Account("Equipment Workshop", ledger, onBack, "r4-equipment", busy, header = {
        EquipmentHeader(ledger, busy, onBack, if (lab) ({ testTools = true }) else null)
    }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val compact = maxWidth < 760.dp
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WorkshopInventory(
                    listed, inventory, presetUses, item?.id, category, favorites, equipped, abilities, rarity, busy, grid,
                    Modifier.weight(if (compact) .42f else .43f).fillMaxHeight(),
                    chooseItem = { selected = it; txn.message = "" },
                    chooseCategory = {
                        categoryId = if (categoryId == it.id) -1 else it.id
                        grid.requestScrollToItem(0)
                    },
                    toggleFavorites = { favorites = !favorites; grid.requestScrollToItem(0) },
                    toggleEquipped = { equipped = !equipped; grid.requestScrollToItem(0) },
                    bulkEnabled = bulkQuote.count > 0,
                    openBulk = { bulkReview = bulkQuote },
                    toggleAbilities = { abilities = !abilities; grid.requestScrollToItem(0) },
                    cycleRarity = { rarity = rarity.next(); grid.requestScrollToItem(0) },
                )
                EquipmentShowcase(
                    artItem, detailsItem, animation, { progress.value }, reveal,
                    Modifier.weight(if (compact) .23f else .22f).fillMaxHeight(), busy, { details = true },
                )
                ForgeControls(
                    detailsItem, quotes, ledger, busy, Modifier.weight(.35f).fillMaxHeight(),
                    reveal = Modifier.forgeReveal(animation, { progress.value }, reveal),
                    sandbox = store.sandbox,
                    onAction = { if (it.action == ArsenalForgeAction.DISMANTLE) dismantle = it else execute(it) },
                    lock = { index, locked -> item?.let { txn.save({ store.setModifierLocked(it.id, index, locked) }) } },
                    unlockAll = { item?.let { txn.save({ store.unlockAllModifiers(it.id) }) } },
                    management = {
                        if (item != null) EquipmentActions(
                            item, inventory, busy,
                            equip = { id, slot -> txn.save({ store.equip(inventory.activePreset, slot, id) }) },
                            favorite = { gear -> txn.save({ store.setFavorite(gear.id, gear.id !in inventory.favorites) }) },
                            compare = { compare = true },
                        )
                    },
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(15.dp), contentAlignment = Alignment.CenterStart) {
            R4Message(if (animation != null && !reveal) when (animation.motion) {
                ArsenalForgeMotion.FORGE, ArsenalForgeMotion.BREAK -> "Rerolling\u2026"
                ArsenalForgeMotion.REPAIR -> "Repairing\u2026"
            } else txn.message)
        }
    }

    if (compare && item != null) R4Modal("Compare equipment", { compare = false }, wide = true, widthFraction = .59f) {
        R4Compare(inventory, item, frame, ledger, settings)
    }
    if (details && detailsItem != null) R4Modal("Equipment bonuses", { details = false }, wide = true, widthFraction = .74f) {
        EquipmentBonuses(detailsItem)
    }
    dismantle?.let { quote ->
        val issue = if (quotes[ArsenalForgeAction.DISMANTLE] != quote) "Equipment changed. Review the current quote."
        else forgeIssue(quote, ledger, store.sandbox)
        ForgeDismantleReview(quote, issue, txn, close = { if (!busy) dismantle = null }) { execute(quote) }
    }
    bulkReview?.let { review ->
        val valid = review == bulkQuote && review.count > 0
        R4Modal("Dismantle unprotected equipment", { if (!busy) bulkReview = null }) {
            FitText("${review.count} items · ${review.gold} Gold · ${review.gems} Gems", 16f,
                Theme.colors.ink, Modifier.fillMaxWidth(), true)
            val warning = when {
                !valid -> "Inventory changed. Close and review the new totals."
                !ledger.canEarnAccountRewards -> "Permanently dismantles unprotected gear without rewards while the test wallet is on."
                review.rewardsLimited -> "Permanently dismantles unprotected gear. Rewards shown are limited by wallet space."
                else -> "Permanently dismantles unprotected gear, including items hidden by filters."
            }
            FitText(warning, 12f, Theme.colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DepotAction("Cancel", { if (!busy) bulkReview = null }, Modifier.weight(1f).height(32.dp), enabled = !busy)
                DepotAction("Confirm", {
                    txn.run({ store.dismantleUnprotected(review) }) { saved ->
                        bulkReview = null
                        if (saved && selected !in store.state.value.items) selected = 0L
                        txn.message = if (saved) "Dismantled ${review.count} items." else "Equipment changed or could not be saved."
                    }
                }, Modifier.weight(1f).height(32.dp).testTag("forge-confirm-bulk"), enabled = valid && !busy, primary = true)
            }
        }
    }
    if (lab && testTools) ForgeTestTools(
        item, store, txn, close = { if (!busy) testTools = false },
        selected = {
            favorites = false
            equipped = false
            abilities = false
            categoryId = -1
            rarity = WorkshopRarityOrder.Off
            grid.requestScrollToItem(0)
            selected = it
            testTools = false
        },
    )
}

@Composable
private fun EquipmentHeader(ledger: Ledger, busy: Boolean, back: () -> Unit, testTools: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        DepotAction("\u2039 Home", back, Modifier.width(70.dp).fillMaxHeight().testTag("equipment-back"), enabled = !busy)
        FitText("Equipment Workshop", 21f, Theme.colors.ink, Modifier.weight(1f), true)
        DepotWallet(DepotCurrency.GOLD, ledger)
        DepotWallet(DepotCurrency.GEMS, ledger)
        if (testTools != null) DepotAction("DEV ON", testTools, Modifier.width(65.dp).fillMaxHeight().testTag("forge-test-tools"),
            enabled = !busy, primary = true)
    }
}

@Composable
private fun WorkshopInventory(
    listed: List<ArsenalItem>, inventory: ArsenalInventory, presetUses: Map<Long, Set<Int>>, selected: Long?, category: ArsenalSlot?,
    favorites: Boolean, equipped: Boolean, abilities: Boolean, rarity: WorkshopRarityOrder, busy: Boolean, grid: LazyGridState,
    modifier: Modifier, chooseItem: (Long) -> Unit, chooseCategory: (ArsenalSlot) -> Unit,
    toggleFavorites: () -> Unit, toggleEquipped: () -> Unit, bulkEnabled: Boolean, openBulk: () -> Unit,
    toggleAbilities: () -> Unit, cycleRarity: () -> Unit,
) {
    val c = Theme.colors
    val sections = remember(listed, category) {
        if (category == null) emptyMap() else listed.groupBy { it.slot }
    }
    Column(modifier.r4Panel().padding(5.dp).testTag("equipment-inventory-panel"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FitText("Inventory \u00b7 ${listed.size}", 14f, c.ink, Modifier.weight(1f), true)
            SmallButton(if (favorites) "\u2605" else "\u2606", toggleFavorites,
                Modifier.width(33.dp).fillMaxHeight().testTag("forge-favorites").semantics {
                    contentDescription = "Favorites"
                    this.selected = favorites
                }, active = favorites, enabled = !busy)
            SmallButton("⛨", toggleEquipped, Modifier.width(32.dp).fillMaxHeight().testTag("workshop-equipped").semantics {
                contentDescription = "Equipped in any preset"
                this.selected = equipped
            }, active = equipped, enabled = !busy)
            SmallButton(rarity.glyph, cycleRarity, Modifier.width(35.dp).fillMaxHeight().testTag("r4-equipment-rarity").semantics {
                contentDescription = "Rarity sort"
                stateDescription = rarity.state
            }, active = rarity != WorkshopRarityOrder.Off, enabled = !busy)
            SmallButton("Ability", toggleAbilities, Modifier.width(52.dp).fillMaxHeight().testTag("equipment-ability").semantics {
                contentDescription = "Equipment with ability support"
                this.selected = abilities
            }, active = abilities, enabled = !busy)
        }
        Row(Modifier.fillMaxWidth().height(29.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (slot in ArsenalSlot.base) {
                val active = category == slot
                Box(
                    Modifier.weight(1f).fillMaxHeight().r4Panel(fill = if (active) c.pill else c.track)
                        .clickable(enabled = !busy, role = Role.Button) { chooseCategory(slot) }
                        .testTag("workshop-type-${slot.name}").semantics { this.selected = active }.padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FitText(slot.title, 11f, if (active) c.accent else c.ink, bold = true)
                }
            }
        }
        if (listed.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth()) {
            FitText(if (equipped) "No equipped items match." else if (favorites) "No favorites match." else "No matching equipment.",
                13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        }
        else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val cell = ((maxHeight - 8.dp) / 3f).coerceIn(61.dp, 96.dp)
            val gearCard: @Composable (ArsenalItem) -> Unit = { shown ->
                val uses = presetUses[shown.id].orEmpty()
                val assignment = when {
                    uses.size > 1 -> "${uses.size} presets"
                    inventory.activePreset in uses -> "Active preset"
                    uses.isNotEmpty() -> "Preset ${uses.first() + 1}"
                    else -> null
                }
                val wear = shown.condition.label.takeIf { shown.condition != ArsenalCondition.HEALTHY }
                val status = listOfNotNull(assignment, wear, shown.rarity.title).joinToString(" · ")
                R4GearCard(shown, { chooseItem(shown.id) }, Modifier.fillMaxWidth().height(cell).testTag("r4-owned-${shown.id}"),
                    selected = selected == shown.id, favorite = shown.id in inventory.favorites, enabled = !busy, status = status,
                    iconSize = 29.dp)
            }
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().testTag("r4-equipment-items"), state = grid,
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (category == null) {
                    items(listed, key = { it.id }, contentType = { "equipment" }) { gearCard(it) }
                } else for (subtype in ArsenalSlot.available(ArsenalRarity.MYTHIC)) {
                    val group = sections[subtype] ?: continue
                    item(key = "workshop-group-${subtype.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "heading") {
                        FitText(subtype.workshopHeading(), 12f, c.ink2,
                            Modifier.fillMaxWidth().testTag("workshop-heading-${subtype.name}"), true)
                    }
                    items(group, key = { it.id }, contentType = { "equipment" }) { gearCard(it) }
                }
            }
        }
        DepotAction("DISMANTLE UNPROTECTED", openBulk,
            Modifier.fillMaxWidth().height(27.dp).testTag("forge-dismantle-unprotected"), enabled = bulkEnabled && !busy)
    }
}

private fun ArsenalSlot.workshopHeading(): String = when (this) {
    ArsenalSlot.EXHAUST_EFFECT -> "Exhaust"
    ArsenalSlot.MUZZLE_EFFECT -> "Muzzle"
    ArsenalSlot.AMMO -> "Bullet"
    ArsenalSlot.IMPACT_EFFECT -> "On-hit effect"
    else -> title
}

@Composable
private fun EquipmentShowcase(
    artItem: ArsenalItem?, info: ArsenalItem?, animation: GearTransition?, progress: () -> Float, reveal: Boolean,
    modifier: Modifier, busy: Boolean, inspect: () -> Unit,
) {
    val c = Theme.colors
    val art = remember { ArsenalGearArt() }
    val shinyPreview=LocalShinyPreview.current
    Column(modifier.r4Panel().padding(5.dp).testTag("equipment-showcase"), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.weight(1f, fill = false).heightIn(max = 108.dp).fillMaxWidth().r4Panel(fill = c.ground),
            contentAlignment = Alignment.Center) {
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
                val effects=shinyPreview.takeIf{artItem.shiny!=null}
                art.drawIcon(drawContext.canvas.nativeCanvas,artItem,center.x,center.y,r,animation?.motion,
                    animation?.previous?.condition ?: artItem.condition,phase,effects?.clock?.longValue?:0L,
                    effects?.frameBudget())
            }
        }
        if (info != null) {
            val tint = arsenalRarityTint(info.rarity)
            FitText(info.title, 17f, tint, Modifier.fillMaxWidth(), true, maxLines = 2)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                FitText(info.rarity.title, 11f, tint, Modifier.weight(1f), true)
                FitText("Durability ${info.durability}/${info.rarity.forgeDurability}",
                    10f, c.ink2, Modifier.testTag("forge-durability"), true)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val condition = when (info.condition) {
                    ArsenalCondition.HEALTHY -> "Healthy"
                    ArsenalCondition.CRACKED -> "Cracked \u00b7 Usable"
                    ArsenalCondition.BROKEN -> "Broken \u00b7 Repair required"
                }
                FitText(condition, 11f, if (info.broken || info.durability == 0) c.danger else c.ink2, Modifier.weight(1f))
            }
            ForgeDurability(info)
            Column(Modifier.fillMaxWidth().forgeReveal(animation, progress, reveal)) {
                EquipmentBonuses(info, compact = true)
            }
            run {
                FitText(ArsenalUpgradeOpportunities.label(info),
                    11f, c.ink2, Modifier.fillMaxWidth())
            }
            SmallButton("Details", inspect, Modifier.fillMaxWidth().height(25.dp).testTag("equipment-bonuses-details"),
                enabled = !busy)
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
    val columns = if (compact) 1 else 3
    val visible = if (compact) bonuses.take(6) else bonuses
    for (row in visible.chunked(columns)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (bonus in row) {
                FitText(bonus.label(), if (compact) 11f else 14f, c.accent, Modifier.weight(1f), maxLines = if (compact) 1 else 2)
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (!compact) {
        FitText(ArsenalUpgradeOpportunities.label(item), 14f, c.ink2,
            Modifier.fillMaxWidth(), maxLines = 2)
    }
}

@Composable
private fun EquipmentActions(
    item: ArsenalItem, inventory: ArsenalInventory, busy: Boolean,
    equip: (Long?, ArsenalSlot) -> Unit, favorite: (ArsenalItem) -> Unit, compare: () -> Unit,
) {
    val c = Theme.colors
    val preset = inventory.presets[inventory.activePreset]
    val equipped = preset[item.slot] == item.id
    val slotAvailable = !item.broken && inventory.draftLoadout(inventory.activePreset, item.slot, item.id) != null
    val favored = item.id in inventory.favorites
    val equipIssue = when {
        equipped -> null
        item.broken -> "Repair equipment to equip"
        !slotAvailable -> "Unlock this slot with a higher-rarity body."
        else -> null
    }
    if (equipIssue != null && !item.broken) FitText(equipIssue, 11f, c.ink2, Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DepotAction(if (equipped) "Unequip" else "Equip", { equip(if (equipped) null else item.id, item.slot) },
            Modifier.weight(1f).height(29.dp).testTag("r4-equip").semantics {
                stateDescription = equipIssue ?: if (equipped) "In ${preset.name}" else preset.name
            }, enabled = !busy && (equipped || slotAvailable), primary = !equipped && slotAvailable)
        DepotAction(if (favored) "\u2605" else "\u2606", { favorite(item) },
            Modifier.width(34.dp).height(29.dp).testTag("r4-favorite").semantics {
                contentDescription = if (favored) "Remove favorite" else "Add favorite"
                this.selected = favored
            }, enabled = !busy, primary = favored)
        DepotAction("Compare", compare, Modifier.weight(1f).height(29.dp).testTag("equipment-compare"),
            enabled = !busy && !equipped && slotAvailable)
    }
}
