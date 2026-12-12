package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.components.Group
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DeveloperBulkCrates(store: ArsenalStore) {
    val scope = rememberCoroutineScope()
    val colors = Theme.colors
    val slots = remember { listOf(null) + ArsenalSlot.base }
    val max = GameBalance.Arsenal.developerMaxQuantity
    var quantity by remember { mutableStateOf("10") }
    var selectedSlot by remember { mutableIntStateOf(0) }
    var selectedGrade by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var cancelRequested by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf("") }
    val requested = quantity.toIntOrNull()?.takeIf { it in 1..max }
    Group("Bulk test crates") {
        Column(Modifier.fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!running) {
                Segmented(slots.map { it?.title ?: "General" }, selectedSlot, { selectedSlot = it })
                Segmented(listOf("Standard", "Legendary"), selectedGrade, { selectedGrade = it })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    FitText("Quantity 1–$max", 14f, colors.ink, Modifier.weight(1f))
                    BasicTextField(quantity, { quantity = it.filter(Char::isDigit).take(4) },
                        Modifier.weight(1f).testTag("dev-crates-quantity"),
                        textStyle = androidx.compose.ui.text.TextStyle(color = colors.ink),
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    for (preset in listOf(10, 100, max).distinct().filter { it <= max }) {
                        SmallButton(preset.toString(), { quantity = preset.toString() }, Modifier.weight(1f))
                    }
                }
                DepotAction("Open test crates", {
                    val count = requested ?: return@DepotAction
                    val currency = DepotCurrency.entries[selectedGrade]
                    val category = slots[selectedSlot]
                    running = true
                    cancelRequested = false
                    summary = ""
                    scope.launch {
                        var opened = 0
                        var reason = ""
                        val rarities = IntArray(ArsenalRarity.entries.size)
                        val types = IntArray(ArsenalSlot.entries.size)
                        try {
                            while (opened < count && !cancelRequested) {
                                val batch = withContext(Dispatchers.IO) {
                                    store.openDeveloperCrateBatch(minOf(count - opened, ArsenalStore.DEVELOPER_BATCH), currency, category)
                                }
                                if (batch == null) {
                                    reason = "Requires an active developer playtest profile and a successful save"
                                    break
                                }
                                if (batch.isEmpty()) {
                                    reason = "Inventory at capacity"
                                    break
                                }
                                for (item in batch) {
                                    rarities[item.rarity.ordinal]++
                                    types[item.slot.ordinal]++
                                }
                                opened += batch.size
                                summary = "Opened $opened of $count"
                            }
                            if (cancelRequested && opened < count) reason = "Cancelled between batches"
                            val grades = ArsenalRarity.entries.mapNotNull { tier ->
                                rarities[tier.ordinal].takeIf { it > 0 }?.let { "${tier.name.lowercase()} $it" }
                            }.joinToString(" · ")
                            val equipment = ArsenalSlot.entries.mapNotNull { slot ->
                                types[slot.ordinal].takeIf { it > 0 }?.let { "${slot.title} $it" }
                            }.joinToString(" · ")
                            summary = listOf("Opened $opened of $count", reason, grades, equipment)
                                .filter(String::isNotBlank).joinToString("\n")
                        } finally {
                            running = false
                        }
                    }
                }, Modifier.fillMaxWidth().height(40.dp), enabled = requested != null)
            } else {
                DepotAction("Stop after this batch", { cancelRequested = true },
                    Modifier.fillMaxWidth().height(40.dp), enabled = !cancelRequested)
            }
            if (summary.isNotEmpty()) FitText(summary, 13f, colors.ink, Modifier.fillMaxWidth(), maxLines = 6)
        }
    }
}
