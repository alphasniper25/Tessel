package dev.david.tessel.ui.screens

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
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
) {
    val c = Theme.colors
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    val preset = inventory.presets[inventory.activePreset]
    val loadout = remember(inventory) { inventory.snapshot() }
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
                    FitText("${preset.slots.size} / 6 equipped", 12f, c.ink2, Modifier.width(78.dp))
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
                        GearSlots(ArsenalSlot.entries.take(3), inventory, { picker = it }, Modifier.weight(.24f))
                        Column(Modifier.weight(.52f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                            R4TankPreview(frame, loadout, Modifier.weight(1f).fillMaxWidth(), settings.tankClass, settings.tankLook, ledger)
                            FitText(frame.label.uppercase(), 19f, c.ink, bold = true)
                            FitText("Tap a slot to equip or remove gear", 12f, c.ink2)
                        }
                        GearSlots(ArsenalSlot.entries.drop(3), inventory, { picker = it }, Modifier.weight(.24f))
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
    picker?.let { slot ->
        key(slot) {
            GearPicker(slot, inventory, frame, ledger, settings, txn, store, onClose = { picker = null })
        }
    }
}

@Composable
private fun GearSlots(
    slots: List<ArsenalSlot>, inventory: ArsenalInventory, pick: (ArsenalSlot) -> Unit, modifier: Modifier,
) {
    val c = Theme.colors
    val preset = inventory.presets[inventory.activePreset]
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (slot in slots) {
            val item = preset[slot]?.let(inventory.items::get)
            val tint = item?.let { arsenalRarityTint(it.rarity) } ?: c.ink2
            Column(
                Modifier.weight(1f).fillMaxWidth().r4Panel(tint)
                    .clickable(role = Role.Button) { pick(slot) }
                    .testTag("r4-slot-${slot.name}").padding(6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (item != null) R4GearIcon(item, Modifier.size(19.dp))
                    else Glyph(DepotGlyph.ARSENAL, c.ink2, Modifier.size(19.dp))
                    FitText(slot.title, 15f, c.ink, Modifier.weight(1f), true)
                    FitText("›", 14f, c.ink2)
                }
                FitText(item?.title ?: "Empty", 12f, tint, Modifier.fillMaxWidth(), maxLines = 2)
            }
        }
    }
}

@Composable
private fun GearPicker(
    slot: ArsenalSlot, inventory: ArsenalInventory, frame: TankEvolution, ledger: Ledger, settings: Settings,
    txn: R4Transactions, store: ArsenalStore, onClose: () -> Unit,
) {
    val c = Theme.colors
    val equipped = inventory.presets[inventory.activePreset][slot]
    var selection by rememberSaveable(slot) { mutableLongStateOf(equipped ?: 0L) }
    var favorites by rememberSaveable(slot) { mutableStateOf(false) }
    val candidates = inventory.filtered(slot, favorites)
    val item = candidates.firstOrNull { it.id == selection } ?: candidates.firstOrNull()
    val close = { if (!txn.busy) onClose() }
    fun equip(next: Long?) = txn.save({ store.equip(inventory.activePreset, slot, next) }, onClose)
    R4Modal("Select ${slot.title}", close, wide = true) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Column(Modifier.weight(.59f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Segmented(listOf("Favorites", "All"), if (favorites) 0 else 1, { favorites = it == 0 })
                FitText("${candidates.size} compatible ${slot.title.lowercase()} items", 12f, c.ink2)
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("r4-picker-items"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(candidates, key = { it.id }) { candidate ->
                        Row(Modifier.fillMaxWidth().r4Panel(if (candidate.id == item?.id) c.accent else c.line).padding(5.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            R4GearIcon(candidate, Modifier.size(28.dp))
                            Column(Modifier.weight(1f)) {
                                FitText(candidate.title, 15f, arsenalRarityTint(candidate.rarity), bold = true)
                                FitText("+${candidate.percent}% ${candidate.archetype.stat.title}", 12f, c.ink2, maxLines = 2)
                            }
                            DepotAction(if (candidate.id == equipped) "Equipped" else "Select", { selection = candidate.id },
                                Modifier.width(68.dp).height(38.dp).testTag("r4-picker-item-${candidate.id}"), enabled = !txn.busy)
                        }
                    }
                }
            }
            Column(Modifier.weight(.41f).fillMaxHeight().r4Panel().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (item != null) {
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        R4ItemDetails(item)
                        R4Compare(inventory, item, frame, ledger, settings)
                        R4Message(txn.message)
                    }
                    val starred = item.id in inventory.favorites
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        DepotAction(if (starred) "Remove favorite" else "Favorite",
                            { txn.save({ store.setFavorite(item.id, !starred) }) }, Modifier.weight(.39f).height(40.dp),
                            enabled = !txn.busy)
                        DepotAction(if (item.id == equipped) "Equipped" else "Equip ${item.title}", { equip(item.id) },
                            Modifier.weight(.61f).height(40.dp), enabled = !txn.busy && item.id != equipped, primary = true)
                    }
                } else FitText("No owned equipment for this slot.", 14f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            DepotAction("Leave slot empty", { equip(null) }, Modifier.weight(.59f).height(40.dp), enabled = !txn.busy && equipped != null)
            DepotAction("Cancel", close, Modifier.weight(.41f).height(40.dp), enabled = !txn.busy)
        }
    }
}

@Composable
internal fun R4Compare(inventory: ArsenalInventory, item: ArsenalItem, frame: TankEvolution, ledger: Ledger, settings: Settings) {
    val c = Theme.colors
    val changes = remember(inventory, item, frame, ledger, settings) {
        val original = inventory.snapshot()
        val swapped = ArsenalLoadout(original.items.filter { it.slot != item.slot } + item)
        r4TankStats(frame, original, ledger, settings).zip(r4TankStats(frame, swapped, ledger, settings))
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
