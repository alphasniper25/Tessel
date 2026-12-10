package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.ui.theme.Theme

/** Every operation uses disposable local values, with no ledger or inventory access. */
@Composable
internal fun ArsenalLab(showStats: Boolean, onShowStats: (Boolean) -> Unit, onBack: () -> Unit) {
    val c = Theme.colors
    var slot by remember { mutableStateOf(ArsenalSlot.ENGINE) }
    var rarity by remember { mutableStateOf(ArsenalRarity.COMMON) }
    var challenge by remember { mutableIntStateOf(0) }
    var seed by remember { mutableLongStateOf(0L) }
    var preview by remember { mutableStateOf<List<ArsenalItem>>(emptyList()) }
    var title by remember { mutableStateOf("Preview") }
    BackHandler(onBack = onBack)
    AdaptiveMenu {
        Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DepotAction("Back", onBack, Modifier.width(72.dp).fillMaxHeight())
                FitText("Equipment testing", 20f, c.ink, Modifier.weight(1f), true)
                SmallButton("Frame-time overlay", { onShowStats(!showStats) }, Modifier.width(148.dp), active = showStats)
            }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    fun roll(id: Long, category: ArsenalSlot? = null, grade: ArsenalRarity? = null) =
                        ArsenalCatalog.generate(id, ++seed, category, grade)
                    DepotAction("Category · ${slot.title}", {
                        slot = ArsenalSlot.entries[(slot.ordinal + 1) % ArsenalSlot.entries.size]
                    }, Modifier.fillMaxWidth().height(36.dp))
                    DepotAction("Rarity · ${rarity.title}", {
                        rarity = ArsenalRarity.entries[(rarity.ordinal + 1) % ArsenalRarity.entries.size]
                    }, Modifier.fillMaxWidth().height(36.dp))
                    DepotAction("Generate item", {
                        title = "Generated item"
                        preview = listOf(roll(1, slot, rarity))
                    }, Modifier.fillMaxWidth().height(36.dp))
                    DepotAction("Random loadout", {
                        title = "Random loadout"
                        preview = ArsenalSlot.entries.map { roll(it.ordinal + 1L, it) }
                    }, Modifier.fillMaxWidth().height(36.dp))
                    DepotAction("Test mixed fusion", {
                        val materials = listOf(roll(1, slot, rarity), roll(2), roll(3))
                        val scratch = ArsenalInventory(items = materials.associateBy { it.id }, nextId = 4)
                        val result = checkNotNull(scratch.fusionQuote(materials.map { it.id }))
                        title = if (result.consumesHigherRarity) "Fusion preview · consumes higher rarity" else "Fusion preview"
                        preview = materials + result.output
                    }, Modifier.fillMaxWidth().height(36.dp))
                    DepotAction("Preview daily crate", {
                        title = "Daily crate preview"
                        preview = listOf(roll(1))
                    }, Modifier.fillMaxWidth().height(36.dp))
                    DepotAction("Preview challenge reward", {
                        val selected = ArsenalChallenge.entries[challenge]
                        title = selected.title
                        preview = listOf(roll(1, grade = selected.reward))
                        challenge = (challenge + 1) % ArsenalChallenge.entries.size
                    }, Modifier.fillMaxWidth().height(36.dp))
                }
                Column(Modifier.weight(1f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FitText(title, 18f, c.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
                    FitText("Preview items are temporary.", 13f, c.ink2, Modifier.fillMaxWidth())
                    for (item in preview) {
                        FitText("${item.title} · ${item.rarity.title}", 15f, c.ink, Modifier.fillMaxWidth(), true)
                        FitText("+${item.percent}% ${item.archetype.stat.title}", 13f, c.accent, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
