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
    var quantity by rememberSaveable { mutableStateOf("10") }
    var selectedSlot by rememberSaveable { mutableIntStateOf(0) }
    var selectedGrade by rememberSaveable { mutableIntStateOf(1) }
    var running by remember { mutableStateOf(false) }
    var summary by rememberSaveable { mutableStateOf("") }
    val inventory by store.state.collectAsState()
    val capacity = dev.david.tessel.core.equipment.ArsenalInventory.MAX_ITEMS - inventory.items.size
    val requested = quantity.toIntOrNull()?.takeIf { it in 1..max }
    fun open(count: Int) {
        if (running) return
        val currency = DepotCurrency.entries[selectedGrade]
        val category = slots[selectedSlot]
        running = true
        summary = "Opening $count test crates…"
        scope.launch {
            try {
                val items = withContext(Dispatchers.IO) { store.openDeveloperCrates(count, currency, category) }
                summary = if (items == null) "Opened 0 of $count. Check available capacity or try again."
                else {
                    val grades = items.groupingBy { it.rarity }.eachCount()
                    "Opened ${items.size} of $count test crates\n" + ArsenalRarity.entries.mapNotNull { tier ->
                        grades[tier]?.let { "${tier.title} $it" }
                    }.joinToString(" · ")
                }
            } finally {
                running = false
            }
        }
    }

    Group("Equipment Crates") {
        Column(Modifier.fillMaxWidth().padding(6.dp).testTag("dev-equipment-crates"),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Segmented(listOf("Standard · Gold", "Legendary · Gems"), selectedGrade, { if (!running) selectedGrade = it })
            Segmented(slots.map { it?.title ?: "General" }, selectedSlot, { if (!running) selectedSlot = it })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for ((count, label) in listOf(10 to "OPEN 10", 100 to "OPEN 100", 1000 to "OPEN 1,000")) {
                    DepotAction(label, { open(count) },
                        Modifier.weight(1f).height(36.dp).testTag("dev-crates-open-$count"),
                        enabled = !running && count <= max && inventory.canAddItems(count))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                FitText("Quantity 1–$max", 14f, colors.ink, Modifier.weight(1f))
                BasicTextField(quantity, { quantity = it.filter(Char::isDigit).take(4) },
                    Modifier.weight(1f).testTag("dev-crates-quantity"),
                    textStyle = androidx.compose.ui.text.TextStyle(color = colors.ink),
                    enabled = !running, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                DepotAction("OPEN", { requested?.let(::open) },
                    Modifier.weight(1f).height(36.dp).testTag("dev-crates-open-custom"),
                    enabled = !running && requested?.let(inventory::canAddItems) == true)
            }
            if (requested == null) FitText("Enter a quantity from 1 to $max.", 13f, colors.ink2)
            FitText("Inventory space: $capacity", 13f, colors.ink2)
            if (summary.isNotEmpty()) FitText(summary, 13f, colors.ink, Modifier.fillMaxWidth(), maxLines = 6)
        }
    }
}
