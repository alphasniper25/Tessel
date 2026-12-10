package dev.david.tessel.ui.screens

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalCondition
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun R4EquipmentScreen(
    store: ArsenalStore, ledger: Ledger, frame: TankEvolution, onForge: () -> Unit, onBack: () -> Unit,
    settings: Settings = Settings(),
) {
    val c = Theme.colors
    val inventory by store.state.collectAsState()
    val txn = rememberR4Transactions()
    var filter by rememberSaveable { mutableIntStateOf(1) }
    var selected by rememberSaveable { mutableLongStateOf(0L) }
    var compare by rememberSaveable { mutableStateOf(false) }
    val sort = rememberGearSort()
    val gridState = rememberLazyGridState()
    val visible = remember(inventory, filter, sort.rarity, sort.groupEffects, sort.shuffleSeed) {
        val category = ArsenalSlot.base.getOrNull(filter - 2)
        val items = inventory.filtered(favoriteOnly = filter == 0)
            .filter { category == null || it.slot.parentCategory == category }
        sortGear(items, sort.rarity, sort.groupEffects, sort.shuffleSeed)
    }
    val item = visible.firstOrNull { it.id == selected } ?: visible.firstOrNull()
    val preset = inventory.presets[inventory.activePreset]

    R4Account("Equipment", ledger, onBack, "r4-equipment", txn.busy) {
        Segmented(listOf("Favorites", "All") + ArsenalSlot.base.map { it.title }, filter, {
            filter = it
            compare = false
        })
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            BoxWithConstraints(Modifier.weight(.68f).fillMaxHeight()) {
                if (visible.isEmpty()) {
                    FitText(if (filter == 0) "No favorites in this preset collection." else "No equipment in this category.",
                        15f, c.ink2, Modifier.padding(7.dp), maxLines = 2)
                } else {
                    val cell = ((maxHeight - 5.dp) / 2f).coerceAtLeast(63.dp)
                    LazyVerticalGrid(
                        GridCells.Fixed(4), Modifier.fillMaxSize().testTag("r4-equipment-items"),
                        state = gridState,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        items(visible, key = { it.id }) { shown ->
                            val status = when {
                                shown.condition != ArsenalCondition.HEALTHY -> "${shown.condition.label} · ${shown.rarity.title}"
                                preset[shown.slot] == shown.id -> "Equipped · ${shown.rarity.title}"
                                else -> "${shown.rarity.title} · ${shown.slot.title}"
                            }
                            R4GearCard(shown, { selected = shown.id; compare = false },
                                Modifier.fillMaxWidth().height(cell).testTag("r4-owned-${shown.id}"),
                                selected = shown.id == item?.id, favorite = shown.id in inventory.favorites,
                                enabled = !txn.busy, status = status)
                        }
                    }
                }
            }
            Column(
                Modifier.weight(.32f).fillMaxHeight().r4Panel().padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (item != null) {
                    val equipped = preset[item.slot] == item.id
                    val favorite = item.id in inventory.favorites
                    val slotAvailable = !item.broken && inventory.draftLoadout(inventory.activePreset, item.slot, item.id) != null
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        R4ItemDetails(item)
                        when (item.condition) {
                            ArsenalCondition.BROKEN -> FitText("Broken · Repair in the Forge", 13f, c.danger)
                            ArsenalCondition.CRACKED -> FitText("Cracked · Usable", 13f, c.danger)
                            ArsenalCondition.HEALTHY -> Unit
                        }
                        if (item.condition != ArsenalCondition.BROKEN) {
                            if (equipped) FitText("Equipped in ${preset.name}", 13f, c.accent)
                            else if (!slotAvailable) FitText("Unlock this slot with a higher-rarity body.", 13f, c.ink2,
                                Modifier.fillMaxWidth(), maxLines = 2)
                            else if (compare) R4Compare(inventory, item, frame, ledger, settings)
                        }
                    }
                    DepotAction(if (equipped) "Unequip from ${preset.name}" else "Equip to ${preset.name}", {
                        txn.save({ store.equip(inventory.activePreset, item.slot, if (equipped) null else item.id) })
                    }, Modifier.fillMaxWidth().height(40.dp).testTag("r4-equip"),
                        enabled = !txn.busy && (equipped || slotAvailable), primary = !equipped)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        DepotAction(if (compare) "Hide comparison" else "Compare", { compare = !compare },
                            Modifier.weight(1f).height(38.dp), enabled = !equipped && slotAvailable)
                        DepotAction(if (favorite) "★ Favorite" else "Favorite", {
                            txn.save({ store.setFavorite(item.id, !favorite) })
                        }, Modifier.weight(1f).height(38.dp).testTag("r4-favorite"), enabled = !txn.busy)
                    }
                } else FitText("Select equipment to inspect or equip.", 14f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                R4Message(txn.message)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            FitText("Owned: ${inventory.items.size} equipment", 13f, c.ink2, Modifier.weight(1f))
            GearSortButtons(sort, "r4-equipment", Modifier.width(113.dp).height(38.dp),
                Modifier.width(113.dp).height(38.dp), !txn.busy) {
                gridState.requestScrollToItem(0)
            }
            DepotAction("Forge", onForge, Modifier.width(159.dp).height(38.dp).testTag("equipment-forge"),
                enabled = !txn.busy, primary = true)
        }
    }
}
