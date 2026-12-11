package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalMarket
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme

/** Every operation uses disposable local values, with no ledger or inventory access. */
@Composable
internal fun ArsenalLab(showStats: Boolean, onShowStats: (Boolean) -> Unit, onBack: (() -> Unit)? = null) {
    val c = Theme.colors
    var toolTab by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableStateOf(ArsenalSlot.ENGINE) }
    var rarity by rememberSaveable { mutableStateOf(ArsenalRarity.COMMON) }
    var modifierMode by rememberSaveable { mutableIntStateOf(0) }
    var challenge by rememberSaveable { mutableIntStateOf(0) }
    var seed by rememberSaveable { mutableLongStateOf(System.nanoTime() and 0x7FFF_FFFF_FFFF_FFFFL) }
    var preview by remember { mutableStateOf<List<ArsenalItem>>(emptyList()) }
    var title by remember { mutableStateOf("") }
    var crateOdds by remember { mutableStateOf<Map<ArsenalRarity, Int>>(emptyMap()) }
    var crateReveal by remember { mutableStateOf<Pair<CrateDesign, List<ArsenalItem>>?>(null) }
    val normalCrate = remember { ArsenalMarket.crateOffers(ArsenalInventory()).first() }

    fun roll(id: Long, category: ArsenalSlot? = null, grade: ArsenalRarity? = null) =
        ArsenalCatalog.generate(
            id, ++seed, category, grade,
            modifierCount = when (modifierMode) { 1 -> 0; 2 -> 6; else -> null },
            maxValues = modifierMode == 2,
        )

    fun show(
        label: String,
        items: List<ArsenalItem>,
        odds: Map<ArsenalRarity, Int> = emptyMap(),
    ) {
        title = label
        preview = items
        crateOdds = odds
    }

    if (onBack != null) BackHandler(onBack = onBack)
    AdaptiveMenu {
        Column(Modifier.fillMaxSize().background(c.ground).then(if (onBack != null) Modifier.menuBackGesture(onBack) else Modifier)
            .padding(8.dp).testTag("arsenal-lab"),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    DepotAction("Back", onBack, Modifier.width(72.dp).fillMaxHeight())
                    FitText("Arsenal Lab", 20f, c.ink, Modifier.weight(.42f), true)
                }
                Segmented(listOf("Generate", "Simulate"), toolTab, { toolTab = it }, Modifier.weight(.58f))
                SmallButton("Frame-time overlay", { onShowStats(!showStats) },
                    Modifier.width(128.dp).semantics { stateDescription = if (showStats) "On" else "Off" }, active = showStats)
            }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().depotPanel().padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (toolTab == 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            DepotAction("Generate item", { show("Generated item", listOf(roll(1, slot, rarity))) },
                                Modifier.weight(1f).height(40.dp), primary = true)
                            DepotAction("Roll six-slot crate", {
                                show("Six-slot crate", ArsenalSlot.base.map { roll(it.ordinal + 1L, it) },
                                    odds=normalCrate.odds)
                            }, Modifier.weight(1f).height(40.dp).testTag("lab-base-crate"))
                            DepotAction("Randomize loadout", {
                                val body = roll(1, ArsenalSlot.BODY)
                                show("Randomized loadout", ArsenalSlot.available(body.rarity).map {
                                    if (it == ArsenalSlot.BODY) body else roll(it.ordinal + 2L, it)
                                })
                            }, Modifier.weight(1f).height(40.dp))
                        }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Segmented(listOf("Random rolls", "Empty slots", "Maximum rolls"), modifierMode,
                                { modifierMode = it }, Modifier.fillMaxWidth())
                            DepotAction("One per category", {
                                show("Equipment categories", ArsenalSlot.entries.filter { it.parentCategory == it }.map {
                                    roll(it.ordinal + 1L, it, rarity)
                                })
                            }, Modifier.fillMaxWidth().height(36.dp))
                            FitText("Rarity", 14f, c.ink2, Modifier.fillMaxWidth(), true)
                            ArsenalLabChoices(ArsenalRarity.entries.map { it.title }, rarity.ordinal) { rarity = ArsenalRarity.entries[it] }
                            FitText("Equipment slot", 14f, c.ink2, Modifier.fillMaxWidth(), true)
                            ArsenalLabChoices(ArsenalSlot.entries.map { it.title }, slot.ordinal) { slot = ArsenalSlot.entries[it] }
                        }
                    } else {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        DepotAction("Preview daily crate", {
                            show("Daily crate preview", listOf(roll(1)), odds = arsenalDailyOdds)
                        }, Modifier.fillMaxWidth().height(40.dp))
                        DepotAction("Preview normal crate", {
                            show("Normal crate preview", listOf(ArsenalMarket.crateItem(++seed)), odds = normalCrate.odds)
                        }, Modifier.fillMaxWidth().height(40.dp))
                        DepotAction("Play Standard Crate reveal", {
                            crateReveal = CrateDesign.STANDARD to listOf(ArsenalMarket.crateItem(++seed, DepotCurrency.GOLD))
                        }, Modifier.fillMaxWidth().height(40.dp))
                        DepotAction("Play Legendary Crate ×10 reveal", {
                            crateReveal = CrateDesign.LEGENDARY to List(10) { index ->
                                roll(index + 1L, grade = if (index == 9) ArsenalRarity.MYTHIC else ArsenalRarity.RARE)
                            }
                        }, Modifier.fillMaxWidth().height(40.dp))
                        FitText("Challenge reward", 14f, c.ink2, Modifier.fillMaxWidth(), true)
                        for (entry in ArsenalChallenge.entries) {
                            DepotAction(entry.title, {
                                challenge = entry.ordinal
                                show(entry.title, listOf(roll(1, grade = entry.reward)))
                            }, Modifier.fillMaxWidth().height(40.dp), primary = challenge == entry.ordinal && title == entry.title)
                        }
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FitText("Previews use temporary equipment.", 13f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                    if (title.isNotEmpty()) FitText(title, 18f, c.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
                    if (preview.isNotEmpty() && toolTab==0) {
                        val kit=remember(preview) {
                            val body=preview.firstOrNull { it.slot==ArsenalSlot.BODY }
                            val variant=ArsenalRarity.entries.firstOrNull { grade ->
                                preview.all { it.slot in ArsenalSlot.available(grade) }
                            }
                            val testBody=if(body==null && preview.any { it.slot !in ArsenalSlot.base } && variant!=null) {
                                ArsenalCatalog.generate(Long.MAX_VALUE-1,11,ArsenalSlot.BODY,variant)
                            } else null
                            ArsenalLoadout(if(testBody==null) preview else preview+testBody)
                        }
                        R4TankPreview(TankEvolution.BASIC,kit,Modifier.fillMaxWidth().height(114.dp))
                    }
                    for (item in preview) {
                        Row(
                            Modifier.fillMaxWidth().depotPanel(c.raised).padding(6.dp)
                                .testTag("lab-item-${item.slot.name}"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            R4GearIcon(item,Modifier.size(24.dp))
                            Column(Modifier.weight(1f)) {
                                ArsenalItemDetails(item)
                            }
                        }
                    }
                    if (crateOdds.isNotEmpty()) ArsenalOdds(crateOdds)
                }
            }
        }
    }
    crateReveal?.let { (design, rewards) ->
        R4CrateReveal(design, rewards, busy = false, message = "", onClose = { crateReveal = null })
    }
}

@Composable
private fun ArsenalLabChoices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    for ((row, items) in labels.chunked(3).withIndex()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for ((column, title) in items.withIndex()) {
                val index = row * 3 + column
                SmallButton(title, { onSelect(index) }, Modifier.weight(1f).height(37.dp)
                    .semantics { this.selected = index == selected }, active = index == selected)
            }
        }
    }
}
