package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land-night-240dpi")
class R4AccountInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    @Test fun garagePickerEquipsAndPersistsTheSelectedInstance() {
        val fixture = R4AccountFixture(folder.root)
        val replacement = fixture.items[6]
        var clock = 100L
        ui.setContent {
            TesselTheme { R4GarageScreen(fixture.store, fixture.wallet.state.value, TankEvolution.BASIC, {}, tapClock = { clock }) }
        }
        ui.onNodeWithTag("r4-slot-ENGINE").performClick()
        val candidate = ui.onNodeWithTag("r4-picker-item-${replacement.id}")
        candidate.performClick()
        ui.onNodeWithTag("r4-draft-tank").assertIsDisplayed()
        assertEquals(fixture.items[0].id, fixture.store.state.value.presets[0][replacement.slot])
        ui.onNodeWithText("Equip ${replacement.title}").assertDoesNotExist()
        ui.runOnIdle { clock += 140 }
        candidate.performClick()
        ui.waitUntil(5_000) { fixture.store.state.value.presets[0][replacement.slot] == replacement.id }
        val reloaded = LedgerStore(fixture.ledgerFile).state.value.arsenalInventory
        assertEquals(replacement.id, reloaded?.presets?.first()?.get(replacement.slot))
        ui.onNodeWithTag("r4-garage-stats").assertExists()
    }

    @Test fun fusionRetainsTwoSelectionsThroughIndependentSortingAndCommitsOnce() {
        val fixture = R4AccountFixture(folder.root)
        val protected = fixture.items[0].id
        val first = fixture.items[6].id
        val second = fixture.items[7].id
        val quote = fixture.store.fusionQuote(listOf(first, second))!!
        val funds = fixture.wallet.state.value.gold
        ui.setContent {
            val ledger by fixture.wallet.state.collectAsState()
            TesselTheme { R4FusionScreen(fixture.store, ledger, {}) }
        }
        ui.onNodeWithTag("r4-material-$protected").assertIsNotEnabled()
        ui.onNodeWithText("0 / 2 selected").assertExists()
        ui.onNodeWithTag("r4-fuse").assertIsNotEnabled()
        ui.onNodeWithTag("r4-fusion-items").performScrollToKey(first)
        ui.onNodeWithTag("r4-material-$first").performClick()
        ui.onNodeWithText("1 / 2 selected").assertExists()
        val sort = ui.onNodeWithTag("r4-sort-rarity")
        val type = ui.onNodeWithTag("r4-sort-type")
        sort.performClick().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Highest first"))
        type.performClick().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Grouped"))
        sort.performClick().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Lowest first"))
        sort.performClick().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Off"))
        type.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Grouped"))
        ui.onNodeWithTag("r4-fusion-items").performScrollToKey(first)
        ui.onNodeWithTag("r4-material-$first").assertIsSelected()
        ui.onNodeWithTag("r4-fusion-items").performScrollToKey(second)
        ui.onNodeWithTag("r4-material-$second").performClick()
        ui.onNodeWithTag("r4-fuse").assertIsEnabled().performClick()
        ui.onNodeWithTag("r4-confirm-fuse").performClick()
        ui.waitUntil(5_000) { quote.output.id in fixture.store.state.value.items }
        assertEquals(funds - quote.gold, fixture.wallet.state.value.gold)
        assertFalse(first in fixture.store.state.value.items)
        assertFalse(second in fixture.store.state.value.items)
        assertEquals(quote.output, fixture.store.state.value.items[quote.output.id])
    }

    @Test fun gearRemainsSoldAcrossShopTabsAndCurrencyShelvesStayDisabled() {
        val fixture = R4AccountFixture(folder.root)
        val quotes = fixture.store.marketView(fixture.now)
        val offer = quotes.offers.first()
        val funds = fixture.wallet.state.value.gold
        ui.setContent {
            val ledger by fixture.wallet.state.collectAsState()
            TesselTheme {
                R4ShopScreen(fixture.store, ledger, fixture.day, {}, initialTab = R4ShopTab.Gear, clock = { fixture.now })
            }
        }
        for (listed in quotes.offers) ui.onNodeWithTag("r4-offer-${listed.productId}").assertIsDisplayed()
        ui.onNodeWithTag("r4-offer-${offer.productId}").performClick()
        ui.onNodeWithTag("r4-buy-gear").performClick()
        ui.waitUntil(5_000) { fixture.store.marketView(fixture.now).offers.first().sold }
        assertEquals(funds - offer.gold, fixture.wallet.state.value.gold)
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Featured").performClick()
        ui.onNodeWithTag("r4-offer-${offer.productId}").assertIsNotEnabled()
        ui.onNodeWithText("Crates").performClick()
        ui.onNodeWithText("View contents & odds").performClick()
        ui.onNodeWithText("Drop odds").assertExists()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Gold").performClick()
        for (index in 0..5) ui.onNodeWithTag("r4-gold-$index").assertIsNotEnabled()
        ui.onNodeWithText("Gems").performClick()
        for (index in 0..5) ui.onNodeWithTag("r4-gems-$index").assertIsNotEnabled()
    }
}
