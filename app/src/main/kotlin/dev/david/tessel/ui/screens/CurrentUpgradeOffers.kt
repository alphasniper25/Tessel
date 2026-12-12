package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.sim.AbilityShopData
import dev.david.tessel.core.sim.CurrentOfferQuote
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.platform.game.ShopOffer
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.ui.theme.Theme
import kotlin.math.roundToInt

internal fun currentUpgradeOffers(shop: ShopView): List<ShopOffer> =
    shop.offers.filter { !it.empty && !it.maxed && it.upgradeId >= 0 }

internal fun upgradeProgressionComplete(shop: ShopView): Boolean =
    shop.ability?.let { it.revisedProgression && !it.futureProgression } == true

internal fun ShopOffer.upgradeRank(owned: Int): Int = when {
    targetRank > 0 -> targetRank
    promotionFrom != null -> owned.coerceAtLeast(1)
    else -> owned + 1
}

internal fun ShopOffer.matchesUpgradeRank(rank: Int, owned: Int): Boolean {
    val first = upgradeRank(owned)
    return if (promotionFrom != null) rank == first else rank in first until first + levels.coerceAtLeast(1)
}

/** Share the active theme's equipment rarity tokens with the campaign tree. */
@Composable
internal fun upgradeRarityPalette(): List<Color> {
    val uncommon = if (Theme.colors.dark) Color(0xFF75D59B) else Color(0xFF227446)
    return CardRarity.entries.map { tier ->
        if (tier == CardRarity.UNCOMMON) uncommon else arsenalRarityTint(ArsenalRarity.entries[tier.ordinal])
    }
}

internal fun List<Color>.forRank(data: AbilityShopData, id: Int, rank: Int, unknown: Color): Color =
    data.ownedRarities.getOrNull(id)?.getOrNull(rank - 1)?.let { this[it.ordinal] } ?: unknown

internal fun offerOdds(weights: List<Int>): String {
    val total = weights.sum()
    if (total <= 0) return ""
    return weights.take(CardRarity.entries.size).mapIndexedNotNull { index, weight ->
        if (weight <= 0) null else "${CardRarity.entries[index].label} ${(weight * 100f / total).roundToInt()}%"
    }.joinToString(separator = " · ", prefix = " · ")
}

@Composable
internal fun CurrentUpgradeOffers(shop: ShopView, onInspect: (Int, Int) -> Unit, modifier: Modifier = Modifier,
    onQuickBuy: (CurrentOfferQuote) -> Unit = {},
) {
    val c = Theme.colors
    val data = shop.ability ?: return
    val palette = upgradeRarityPalette()
    val offers = currentUpgradeOffers(shop)
    val bySlot = offers.associateBy { it.slot }
    Column(modifier.r4Panel().padding(7.dp).testTag("upgrade-offer-panel"),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FitText("Current offers · ${offers.size}/$SHOP_SLOTS", 16f, c.ink, Modifier.fillMaxWidth(), true)
        if (offers.isEmpty()) {
            val complete = upgradeProgressionComplete(shop)
            FitText(if (complete) "Progression complete" else if (data.directPromotions && data.eligibleOfferCount == 0) "No eligible new nodes" else "No current offers", 13f,
                if (complete) c.accent else c.ink2, Modifier.fillMaxWidth().testTag("upgrade-offer-status"), true)
            val note = when {
                complete -> "All ranks and rarity promotions are complete."
                data.promotionPrices.any { lane -> lane.any { it != null } } -> "Select an owned node to upgrade its rarity."
                data.eligibleOfferCount == 0 && !data.directPromotions -> "More ranks can become eligible at a later stage."
                shop.canReroll -> "Reroll to see new offers."
                else -> "Check available upgrades at the next shop."
            }
            FitText(note, 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 3)
        } else {
            if (offers.none { it.affordable })
                FitText("No affordable offers", 13f, c.ink2, Modifier.fillMaxWidth().testTag("upgrade-offer-status"), true)
            for (slot in 0 until SHOP_SLOTS) {
                val offer = bySlot[slot]
                if (offer == null) {
                    Box(Modifier.weight(1f).fillMaxWidth().r4Panel().padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                        FitText("Empty slot", 12f, c.ink3)
                    }
                } else {
                    val tier = palette[offer.rarity.ordinal]
                    val old = offer.promotionFrom
                    val title = if (old != null) "Promote ${offer.name}" else offer.name
                    val owned = data.ranks.getOrElse(offer.upgradeId) { 0 }
                    val rank = offer.upgradeRank(owned)
                    val quote = offer.quickQuote
                    key(offer.slot, quote) {
                        Row(Modifier.weight(1f).fillMaxWidth().r4Panel(tier.copy(alpha = if (offer.affordable) 1f else .58f), c.raised)
                            .combinedClickable(role = Role.Button, onClickLabel = "Inspect $title",
                                onDoubleClick = quote?.takeIf { offer.affordable && !shop.selfReady && shop.perkOffers.isEmpty() }
                                    ?.let { current -> { onQuickBuy(current) } },
                                onClick = { onInspect(offer.upgradeId, rank) })
                            .testTag("upgrade-offer-${offer.slot}").padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Canvas(Modifier.size(17.dp)) {
                                val scale = size.minDimension * .43f
                                if (old != null) drawCircle(palette[old.ordinal], scale * .76f)
                                drawCircle(tier, scale, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                                upgradeGlyph(offer.upgradeId, center, scale * .56f, if (old != null) c.ground else tier,
                                    utility = data.utilityEnabled)
                            }
                            Column(Modifier.weight(1f)) {
                                FitText(title, 14f, c.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
                                val rarity = if (old != null) "${old.label} → ${offer.rarity.label}" else offer.rarity.label
                                FitText(rarity, 11f, tier, Modifier.fillMaxWidth(), true)
                            }
                            FitText("${offer.price} coins", 12f, if (offer.affordable) c.coin else c.ink2,
                                Modifier.widthIn(max = 70.dp), true)
                        }
                    }
                }
            }
        }
    }
}
