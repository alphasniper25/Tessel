package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    var summary by rememberSaveable { mutableStateOf("") }
    val inventory by store.state.collectAsState()
    val capacity = dev.david.tessel.core.equipment.ArsenalInventory.MAX_ITEMS - inventory.items.size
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
                    summary = "Opening $count test crates…"
                    scope.launch {
                        try {
                            val items = withContext(Dispatchers.IO) { store.openDeveloperCrates(count, currency, category) }
                            summary = if (items == null) "No crates granted. Check available capacity or try again."
                            else {
                                val grades = items.groupingBy { it.rarity }.eachCount()
                                "Opened ${items.size} test crates\n" + ArsenalRarity.entries.mapNotNull { tier ->
                                    grades[tier]?.let { "${tier.title} $it" }
                                }.joinToString(" · ")
                            }
                        } finally {
                            running = false
                        }
                    }
                }, Modifier.fillMaxWidth().height(40.dp), enabled = requested?.let { it <= capacity } == true)
                if (requested != null && requested > capacity) {
                    FitText("Inventory has room for $capacity more items.", 13f, colors.ink2, Modifier.fillMaxWidth())
                }
            }
            if (summary.isNotEmpty()) FitText(summary, 13f, colors.ink, Modifier.fillMaxWidth(), maxLines = 6)
        }
    }
}
