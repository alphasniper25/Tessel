package dev.david.tessel.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.combinedModifiers
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun ArsenalItemDetails(item: ArsenalItem) {
    val colors = Theme.colors
    FitText(item.title, 18f, colors.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
    FitText("${item.rarity.title} · ${item.slot.title}", 13f, arsenalRarityTint(item.rarity), Modifier.fillMaxWidth())
    val bonuses = item.combinedModifiers()
    if (bonuses.isEmpty()) FitText(item.modifierSummary(), 14f, colors.ink, Modifier.fillMaxWidth())
    for (bonus in bonuses) {
        FitText(bonus.label(), 14f, colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
    }
}

@Composable
internal fun arsenalRarityTint(rarity: ArsenalRarity): Color {
    val c = Theme.colors
    return when (rarity) {
        ArsenalRarity.COMMON -> c.ink2
        ArsenalRarity.UNCOMMON -> c.accent
        ArsenalRarity.RARE -> depotTint(DepotCurrency.GEMS)
        ArsenalRarity.EPIC -> c.rare
        ArsenalRarity.LEGENDARY -> c.coin
        ArsenalRarity.MYTHIC -> c.danger
    }
}
