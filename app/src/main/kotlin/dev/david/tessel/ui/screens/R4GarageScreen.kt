package dev.david.tessel.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.ArsenalStat
import dev.david.tessel.core.sim.PlayerState
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme
import java.util.Locale

@Composable
internal fun R4GarageScreen(
    store: ArsenalStore,
    ledger: Ledger,
    frame: TankEvolution,
    onBack: () -> Unit,
    settings: Settings = Settings(),
    tapClock: () -> Long = SystemClock::uptimeMillis,
) {
    val c = Theme.colors
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    val preset = inventory.presets[inventory.activePreset]
    val loadout = remember(inventory) { inventory.snapshot() }
    val available = remember(inventory) { inventory.availableSlots() }
    val physicalDensity = LocalDensity.current.density
    val stats = remember(loadout, ledger, frame, settings) { r4TankStats(frame, loadout, ledger, settings) }
    var picker by rememberSaveable { mutableStateOf<ArsenalSlot?>(null) }
    var rename by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    R4Account("Tank Garage", ledger, onBack, "r4-garage", txn.busy) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(
                Modifier.weight(.74f).fillMaxHeight().r4Panel().padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    FitText("LOADOUT", 12f, c.ink2, bold = true)
                    Segmented(inventory.presets.map { it.name }, inventory.activePreset, { index ->
                        if (index != inventory.activePreset) txn.save({ store.selectPreset(index) })
                    }, Modifier.weight(1f, fill = false).widthIn(max = 300.dp))
                    DepotAction("Rename", { name = preset.name; rename = true }, Modifier.width(67.dp).height(36.dp),
                        enabled = !txn.busy)
                    Spacer(Modifier.weight(.22f))
                    val equipped = available.count { preset[it] != null }
                    FitText("$equipped / ${available.size} equipped", 12f, c.ink2,
                        Modifier.width(91.dp).testTag("r4-slot-count"))
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Canvas(Modifier.matchParentSize()) {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                        for (side in listOf(.24f, .76f)) {
                            for (row in 0..2) drawLine(c.line,
                                Offset(size.width * side, size.height * (.17f + .3f * row)),
                                Offset(size.width * .5f, size.height * .45f), 1.5.dp.toPx(), pathEffect = dash)
                        }
                    }
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val minTouch = 44.dp * (physicalDensity / LocalDensity.current.density)
                        val dense = available.size > ArsenalSlot.base.size
                        GearSlots(available.filter { it.isLeft }, preset.slots, inventory, dense, minTouch,
                            { picker = it }, Modifier.weight(.24f))
                        Column(Modifier.weight(.52f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            R4TankPreview(frame, loadout, Modifier.weight(1f).fillMaxWidth(), settings.tankClass, settings.tankLook, ledger)
                            FitText(frame.label.uppercase(), 19f, c.ink, bold = true)
                            FitText("Tap a slot to equip or remove gear", 12f, c.ink2)
                        }
                        GearSlots(available.filterNot { it.isLeft }, preset.slots, inventory, dense, minTouch,
                            { picker = it }, Modifier.weight(.24f))
                    }
                }
            }
            Column(
                Modifier.weight(.26f).fillMaxHeight().r4Panel().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FitText("TANK STATS", 16f, c.ink, Modifier.fillMaxWidth(), true)
                FitText("Starting loadout", 12f, c.ink2, Modifier.fillMaxWidth())
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("r4-garage-stats")) {
                    for (stat in stats) {
                        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            FitText(stat.label, 12f, c.ink2)
                            FitText(stat.value, 18f, c.ink, bold = true)
                        }
                    }
                }
            }
        }
        R4Message(txn.message)
    }

    if (rename) R4Modal("Rename preset", { if (!txn.busy) rename = false }) {
        CrewField("Name", name) { name = it }
        DepotAction("Save name", { txn.save({ store.renamePreset(inventory.activePreset, name) }) { rename = false } },
            Modifier.fillMaxWidth().height(40.dp), enabled = !txn.busy && name.isNotBlank(), primary = true)
        R4Message(txn.message)
    }
    picker?.takeIf { it in available }?.let { slot ->
        key(inventory.activePreset, slot) {
            GearPicker(slot, inventory, frame, ledger, settings, txn, store, tapClock, onClose = { picker = null })
        }
    }
}

@Composable
private fun GearSlots(
    slots: List<ArsenalSlot>, equipped: Map<ArsenalSlot, Long>, inventory: ArsenalInventory, dense: Boolean,
    minTouch: androidx.compose.ui.unit.Dp, pick: (ArsenalSlot) -> Unit, modifier: Modifier,
) {
    val c = Theme.colors
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val gap = if (dense) 4.dp else 6.dp
        val height = ((maxHeight - gap * (slots.size - 1)) / slots.size).coerceAtLeast(minTouch)
        LazyColumn(Modifier.fillMaxSize().testTag("r4-slots-${if (slots.first().isLeft) "left" else "right"}"),
            verticalArrangement = Arrangement.spacedBy(gap)) {
            items(slots, key = { it.id }) { slot ->
                val item = equipped[slot]?.let(inventory.items::get)
                val tint = item?.let { arsenalRarityTint(it.rarity) } ?: c.ink2
                Column(
                    Modifier.height(height).fillMaxWidth().r4Panel(tint)
                        .clickable(role = Role.Button) { pick(slot) }
                        .semantics { contentDescription = "${slot.title}, ${item?.title ?: "Empty"}" }
                        .testTag("r4-slot-${slot.name}").padding(horizontal = 6.dp, vertical = if (dense) 4.dp else 6.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!dense) {
                            if (item != null) R4GearIcon(item, Modifier.size(19.dp))
                            else Glyph(DepotGlyph.ARSENAL, c.ink2, Modifier.size(19.dp))
                        }
                        FitText(slot.title, if (dense) 13f else 15f, c.ink, Modifier.weight(1f), true)
                        FitText("›", 14f, c.ink2)
                    }
                    FitText(item?.title ?: "Empty", if (dense) 11f else 12f, tint, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun GearPicker(
    slot: ArsenalSlot, inventory: ArsenalInventory, frame: TankEvolution, ledger: Ledger, settings: Settings,
    txn: R4Transactions, store: ArsenalStore, tapClock: () -> Long, onClose: () -> Unit,
) {
    val c = Theme.colors
    val preset = inventory.activePreset
    val equipped = inventory.presets[preset][slot]
    var selection by rememberSaveable(slot) { mutableLongStateOf(equipped ?: 0L) }
    var favorites by rememberSaveable(slot) { mutableStateOf(false) }
    var rarity by rememberSaveable(slot) { mutableStateOf<ArsenalRarity?>(null) }
    var effect by rememberSaveable(slot) { mutableStateOf(PickerEffect.Any) }
    val taps = remember(tapClock, slot) { GearPickerTaps(tapClock) }
    val candidates = remember(inventory, slot, favorites, rarity, effect) {
        inventory.filtered(slot, favorites).filter { (rarity == null || it.rarity == rarity) && effect.matches(it) }
    }
    val item = candidates.firstOrNull { it.id == selection }
        ?: candidates.firstOrNull { it.id == equipped } ?: candidates.firstOrNull()
    val draft = remember(inventory, slot, item, preset) {
        item?.let { inventory.draftLoadout(preset, slot, it.id) }
    }
    val close = { if (!txn.busy) onClose() }
    fun equip(next: Long?): Boolean {
        if (txn.busy || inventory.draftLoadout(preset, slot, next) == null) return false
        taps.reset()
        txn.save({ store.equip(preset, slot, next) }, onClose)
        return true
    }
    R4Modal("Select ${slot.title}", close, wide = true, widthFraction = .9f, heightFraction = .9f) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(.59f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SmallButton("Favorites", { taps.reset(); favorites = true }, Modifier.weight(1.05f)
                        .height(38.dp).testTag("r4-picker-favorites"), active = favorites, enabled = !txn.busy)
                    SmallButton("All", { taps.reset(); favorites = false }, Modifier.weight(.56f)
                        .height(38.dp).testTag("r4-picker-all"), active = !favorites, enabled = !txn.busy)
                    PickerFilter(rarity?.title ?: "All rarities", listOf("All rarities") + ArsenalRarity.entries.map { it.title },
                        Modifier.weight(1.16f), "rarity", !txn.busy, taps::reset) {
                        rarity = ArsenalRarity.entries.getOrNull(it - 1)
                    }
                    PickerFilter(effect.label, PickerEffect.entries.map { it.label }, Modifier.weight(1.33f),
                        "ability", !txn.busy, taps::reset) { effect = PickerEffect.entries[it] }
                }
                if (candidates.isEmpty()) FitText("No matching equipment", 13f, c.ink2, Modifier.fillMaxWidth())
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("r4-picker-items"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(candidates, key = { it.id }) { candidate ->
                        val canActivate = !txn.busy
                        Row(Modifier.fillMaxWidth().heightIn(min = 45.dp)
                            .r4Panel(if (candidate.id == item?.id) c.accent else c.line)
                            .onPreviewKeyEvent { event ->
                                if (canActivate && event.key == Key.Enter) {
                                    if (event.type == KeyEventType.KeyUp) {
                                        taps.reset()
                                        if (event.isShiftPressed) equip(candidate.id) else selection = candidate.id
                                    }
                                    true
                                } else false
                            }
                            .clickable(enabled = canActivate, role = Role.Button) {
                                selection = candidate.id
                                if (taps.record(candidate.id)) equip(candidate.id)
                            }
                            .semantics {
                                selected = candidate.id == item?.id
                                if (canActivate) customActions = listOf(CustomAccessibilityAction("Equip ${candidate.title}") {
                                    equip(candidate.id)
                                })
                            }
                            .testTag("r4-picker-item-${candidate.id}").padding(5.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            R4GearIcon(candidate, Modifier.size(28.dp))
                            Column(Modifier.weight(1f)) {
                                FitText(candidate.title + if (candidate.id in inventory.favorites) " ★" else "",
                                    15f, arsenalRarityTint(candidate.rarity), bold = true)
                                val detail = if (candidate.archetype.gameplay) "+${candidate.percent}% ${candidate.archetype.stat.title}"
                                    else "Visual equipment"
                                FitText("${candidate.rarity.title} · $detail", 12f, c.ink2, maxLines = 2)
                            }
                            if (candidate.id == equipped) FitText("Equipped", 12f, c.accent, bold = true)
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(.41f).fillMaxHeight().r4Panel().padding(8.dp)) {
                val detailsHeight = maxHeight * if (maxHeight < 220.dp) .22f else .3f
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val tank = draft ?: inventory.snapshot()
                    FitText(item?.title ?: "Current loadout", 17f, item?.let { arsenalRarityTint(it.rarity) } ?: c.ink,
                        Modifier.fillMaxWidth(), true, maxLines = 2)
                    R4TankPreview(frame, tank, Modifier.weight(1f).fillMaxWidth().testTag("r4-draft-tank"),
                        settings.tankClass, settings.tankLook, ledger)
                    FitText("Tap to preview · Double tap to equip", 12f, c.accent, Modifier.fillMaxWidth(), maxLines = 2)
                    Column(
                        Modifier.heightIn(max = detailsHeight).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (item != null && draft != null) {
                            if (slot == ArsenalSlot.BODY) FitText("${draft.availableSlots().size} slots available", 13f, c.ink2,
                                Modifier.testTag("r4-draft-slot-count"))
                            if (item.archetype.gameplay) R4Compare(inventory, item, frame, ledger, settings)
                            else FitText("Visual equipment · No stat change", 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                            FitText("Keyboard: Shift+Enter equips", 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                        }
                        R4Message(txn.message)
                    }
                    if (item != null) {
                        val starred = item.id in inventory.favorites
                        DepotAction(if (starred) "Remove favorite" else "Favorite", {
                            taps.reset()
                            txn.save({ store.setFavorite(item.id, !starred) })
                        }, Modifier.fillMaxWidth().height(38.dp), enabled = !txn.busy)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            DepotAction("Leave slot empty", { equip(null) }, Modifier.weight(.59f).height(40.dp), enabled = !txn.busy && equipped != null)
            DepotAction("Cancel", close, Modifier.weight(.41f).height(40.dp), enabled = !txn.busy)
        }
    }
}

private enum class PickerEffect(val label: String) {
    Any("Any effect"), Ability("With ability/passive"), Stats("Stats only");

    fun matches(item: ArsenalItem) = when (this) {
        Any -> true
        Ability -> item.archetype.hasTraining || item.archetype.hasPassive
        Stats -> item.archetype.gameplay && !item.archetype.hasTraining && !item.archetype.hasPassive
    }
}

@Composable
private fun PickerFilter(
    label: String, choices: List<String>, modifier: Modifier, tag: String, enabled: Boolean,
    reset: () -> Unit, selected: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val below = with(LocalDensity.current) { 40.dp.roundToPx() }
    Box(modifier) {
        DepotAction("$label ▾", { reset(); expanded = true },
            Modifier.fillMaxWidth().height(38.dp).testTag("r4-picker-$tag"), enabled = enabled)
        if (expanded) Popup(Alignment.TopStart, IntOffset(0, below), { expanded = false }, PopupProperties(focusable = true)) {
            Column(
                Modifier.width(166.dp).heightIn(max = 230.dp).r4Panel().verticalScroll(rememberScrollState()).padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                choices.forEachIndexed { index, choice ->
                    DepotAction(choice, {
                        reset()
                        selected(index)
                        expanded = false
                    }, Modifier.fillMaxWidth().height(38.dp))
                }
            }
        }
    }
}

private class GearPickerTaps(private val clock: () -> Long) {
    private var item = 0L
    private var time = 0L

    fun record(id: Long): Boolean {
        val now = clock()
        if (item == id && now - time in 0L until 500L) {
            reset()
            return true
        }
        item = id
        time = now
        return false
    }

    fun reset() { item = 0L }
}

@Composable
internal fun R4Compare(inventory: ArsenalInventory, item: ArsenalItem, frame: TankEvolution, ledger: Ledger, settings: Settings) {
    val c = Theme.colors
    val draft = remember(inventory, item) { inventory.draftLoadout(inventory.activePreset, item.slot, item.id) }
    if (draft == null) {
        FitText("Unlock this slot with a higher-rarity body.", 13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
        return
    }
    val changes = remember(inventory, draft, frame, ledger, settings) {
        val original = inventory.snapshot()
        r4TankStats(frame, original, ledger, settings).zip(r4TankStats(frame, draft, ledger, settings))
            .filter { (before, after) -> before.value != after.value }
    }
    if (changes.isEmpty()) FitText("Starting stats unchanged", 13f, c.ink2, Modifier.fillMaxWidth())
    for ((before, after) in changes) {
        FitText("${before.label} ${before.value} → ${after.value}", 13f, c.accent, Modifier.fillMaxWidth(), maxLines = 2)
    }
}

private fun r4TankStats(frame: TankEvolution, loadout: ArsenalLoadout, ledger: Ledger, settings: Settings): List<ArsenalStat> {
    val p = PlayerState().apply {
        reset(1, settings.difficulty.bonusHp)
        chooseCharacter(0, settings.tankClass, settings.difficulty.bonusHp)
        evolution[0] = frame
        maxHp[0] += frame.hullBonus
        hp[0] = maxHp[0]
        expansionProfiles[0] = ledger.equippedProfile(settings.tankLoadouts, includeGeneralResearch = false)
        applySoloArsenal(loadout, newRun = true)
    }
    fun pretty(value: Float) = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
    return buildList {
        when {
            frame.drones -> {
                add(ArsenalStat("Drone impact", pretty(p.droneImpact(0))))
                add(ArsenalStat("Replacement", "${pretty(p.droneReplacementTicks(0) / TICK_HZ.toFloat())} s"))
            }
            frame.melee -> {
                add(ArsenalStat("Ram impact", pretty(p.ramDamage(0))))
                add(ArsenalStat("Shield recharge", "${pretty(p.shieldTicks(0) / TICK_HZ.toFloat())} s"))
            }
            else -> {
                add(ArsenalStat("Damage", pretty(p.damage(0))))
                add(ArsenalStat("Fire rate", "${pretty(p.fireRate(0))}/s"))
            }
        }
        add(ArsenalStat("Maximum HP", "${p.maxHp[0]} HP"))
        add(ArsenalStat("Movement", "${pretty(p.moveSpeed(0))} u/s"))
        if (!frame.melee && !frame.drones) {
            add(ArsenalStat("Critical chance", "${pretty(p.criticalChance(0) * 100)}%"))
            add(ArsenalStat("Critical damage", "${pretty(p.criticalMultiplier(0) * 100)}%"))
        }
    }
}
