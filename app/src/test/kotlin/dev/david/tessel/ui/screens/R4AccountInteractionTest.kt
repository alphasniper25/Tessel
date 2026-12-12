package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalForgeAction
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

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

    @Config(qualifiers = "w740dp-h320dp-land-night-240dpi")
    @Test fun workshopShowsImmediateActionsAndKeepsAllSixTypeFiltersVisible() {
        val fixture = R4AccountFixture(folder.root, garageMaster = true)
        val engine = fixture.items.first { it.slot == ArsenalSlot.ENGINE }
        var returnedHome = false
        ui.setContent {
            val ledger by fixture.wallet.state.collectAsState()
            TesselTheme { R4EquipmentScreen(fixture.store, ledger, TankEvolution.BASIC, { returnedHome = true }) }
        }
        for (slot in ArsenalSlot.base) ui.onNodeWithTag("workshop-type-${slot.name}").assertIsDisplayed()
        val type = ui.onNodeWithTag("workshop-type-ENGINE")
        type.performClick().assertIsSelected()
        ui.onNodeWithTag("workshop-heading-ENGINE").assertIsDisplayed()
        ui.onNodeWithTag("r4-owned-${engine.id}").assertIsSelected()
        ui.onNodeWithTag("r4-equip").assertIsDisplayed()
        ui.onNodeWithTag("r4-favorite").assertIsDisplayed()
        ui.onNodeWithTag("forge-action-reroll").assertIsDisplayed()
        ui.onNodeWithTag("forge-action-repair").assertIsDisplayed()
        ui.onNodeWithTag("forge-action-dismantle").assertIsDisplayed()
        ui.onNodeWithTag("r4-equipment-items").performScrollToKey("workshop-group-${ArsenalSlot.EXHAUST_EFFECT.id}")
        ui.onNodeWithTag("workshop-heading-EXHAUST_EFFECT").assertIsDisplayed()
        type.performClick().assertIsNotSelected()

        val rarity = ui.onNodeWithTag("r4-equipment-rarity")
        for (order in listOf("Highest first", "Lowest first", "Off")) {
            rarity.performClick().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, order))
        }
        ui.onNodeWithTag("forge-favorites").performClick().assertIsSelected()
        ui.onNodeWithTag("equipment-ability").performClick().assertIsSelected()
        ui.onNodeWithTag("equipment-back").performClick()
        ui.runOnIdle { assertEquals(true, returnedHome) }
    }

    @Test fun equippedFilterIncludesInactivePresetAndBulkUsesEntireInventory() {
        val fixture = R4AccountFixture(folder.root)
        val inactive = fixture.items[6]
        assertEquals(true, fixture.store.equip(2, inactive.slot, inactive.id))
        val protected = fixture.store.state.value.presets.flatMap { it.slots.values }.toSet()
        val quote = fixture.store.bulkDismantleQuote()
        val funds = fixture.wallet.state.value.gold
        ui.setContent {
            val ledger by fixture.wallet.state.collectAsState()
            TesselTheme { R4EquipmentScreen(fixture.store, ledger, TankEvolution.BASIC, {}) }
        }
        ui.onNodeWithTag("workshop-equipped").performClick().assertIsSelected()
        ui.onNodeWithTag("r4-equipment-items").performScrollToKey(inactive.id)
        ui.onNodeWithTag("r4-owned-${inactive.id}").assertExists()
        val bulk = ui.onNodeWithTag("forge-dismantle-unprotected")
        bulk.assertIsDisplayed().assertIsEnabled().performClick()
        ui.onNodeWithText("${quote.count} items · ${quote.gold} Gold · ${quote.gems} Gems").assertExists()
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(funds, fixture.wallet.state.value.gold)
        bulk.performClick()
        ui.onNodeWithTag("forge-confirm-bulk").performClick()
        ui.waitUntil(5_000) { fixture.store.bulkDismantleQuote().count == 0 }
        assertEquals(true, fixture.store.state.value.items.keys.containsAll(protected))
        assertEquals(funds + quote.gold, fixture.wallet.state.value.gold)
        bulk.assertIsNotEnabled()
    }

    @Test fun forgeRetainsSelectionAndProtectsFavoritesAndAssignmentsFromDismantling() {
        val fixture = R4AccountFixture(folder.root)
        val protected = fixture.items[0].id
        val target = fixture.items[6].id
        val quote = checkNotNull(fixture.store.forgeQuote(target, ArsenalForgeAction.DISMANTLE))
        val funds = fixture.wallet.state.value.gold
        ui.setContent {
            val ledger by fixture.wallet.state.collectAsState()
            TesselTheme { R4EquipmentScreen(fixture.store, ledger, TankEvolution.BASIC, {}) }
        }
        ui.onNodeWithTag("r4-owned-$protected").performClick()
        ui.onNodeWithTag("forge-action-dismantle").assertIsNotEnabled()
        ui.onNodeWithTag("r4-equipment-items").performScrollToKey(target)
        ui.onNodeWithTag("r4-owned-$target").performClick()
        ui.onNodeWithTag("r4-equipment-rarity").performClick()
        ui.onNodeWithTag("r4-equipment-items").performScrollToKey(target)
        ui.onNodeWithTag("r4-owned-$target").assertIsSelected()
        ui.onNodeWithTag("forge-action-dismantle").assertIsEnabled().performClick()
        ui.onNodeWithTag("forge-confirm").assertIsEnabled()
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(funds, fixture.wallet.state.value.gold)
        ui.onNodeWithTag("forge-action-dismantle").performClick()
        ui.onNodeWithTag("forge-confirm").performClick()
        ui.waitUntil(5_000) { target !in fixture.store.state.value.items }
        assertEquals(funds + quote.goldReward, fixture.wallet.state.value.gold)
        assertEquals(protected, fixture.store.state.value.presets[0][fixture.items[0].slot])
    }

    @Test fun gearReturnsDirectlyToShopAndRemainsPurchasedAcrossTabs() {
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
        assertEquals(8, quotes.offers.size)
        val cards = quotes.offers.map { listed ->
            ui.onNodeWithTag("r4-offer-${listed.productId}").assertIsDisplayed()
            ui.onNodeWithTag("r4-offer-card-${listed.productId}").getUnclippedBoundsInRoot()
        }
        assertEquals(2, cards.map { it.top }.distinct().size)
        assertEquals(4, cards.map { it.left }.distinct().size)
        for (index in 0..1) ui.onNodeWithTag("r4-stock-row-$index").assertIsDisplayed()
        ui.onNodeWithTag("r4-offer-${offer.productId}").performClick()
        ui.onNodeWithText("CONFIRM EQUIPMENT PURCHASE").assertIsDisplayed()
        ui.onAllNodesWithText("Innate passive bonuses").assertCountEquals(2)
        ui.onNodeWithText("EQUIPPED", substring = true).assertExists()
        ui.onNodeWithTag("r4-buy-gear").performClick()
        ui.waitUntil(5_000) { fixture.store.marketView(fixture.now).offers.first().sold }
        assertEquals(funds - offer.gold, fixture.wallet.state.value.gold)
        ui.onNodeWithText("Added to Inventory", ignoreCase = true).assertDoesNotExist()
        ui.onNodeWithTag("r4-buy-gear").assertDoesNotExist()
        ui.onNodeWithTag("r4-offer-${offer.productId}").assertIsNotEnabled()
        ui.onNodeWithText("Featured").performClick()
        ui.onNodeWithTag("r4-offer-${quotes.featured.first().productId}").assertIsEnabled()
        ui.onNodeWithText("Gear offers").performClick()
        ui.onNodeWithTag("r4-offer-${offer.productId}").assertIsNotEnabled()
        ui.onNodeWithText("Crates").performClick()
        ui.onNodeWithTag("r4-crate-family-general").assertIsDisplayed()
        ui.onAllNodesWithText("Common–Mythic").onFirst().assertIsDisplayed()
        ui.onNodeWithTag("r4-crate-103").performClick()
        ui.onNodeWithText("Drop odds · ✦ shiny chance within rarity").assertIsDisplayed()
        ui.onNodeWithText("55%").assertIsDisplayed()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Gold").performClick()
        for (index in 0..5) ui.onNodeWithTag("r4-gold-$index").assertIsNotEnabled()
        ui.onNodeWithText("Gems").performClick()
        for (index in 0..5) ui.onNodeWithTag("r4-gems-$index").assertIsNotEnabled()
    }

    @Test fun oneStandardCrateAutomaticallyRevealsAndOnlyDebitsGold() {
        val f = R4AccountFixture(folder.root)
        val offer = f.store.marketView(f.now).crates.single { it.category == null && it.currency == DepotCurrency.GOLD && it.quantity == 1 }
        val startingGold = f.wallet.state.value.gold
        val startingGems = f.wallet.state.value.gems
        ui.setContent { TesselTheme {
            val ledger by f.wallet.state.collectAsState()
            R4ShopScreen(f.store, ledger, f.day, {}, initialTab = R4ShopTab.Crates, clock = { f.now })
        } }
        ui.onNodeWithTag("r4-crate-${offer.productId}").assertIsDisplayed().performClick()
        val confirmPurchase = ui.onNodeWithTag("r4-buy-crates").assertIsEnabled()
        ui.mainClock.autoAdvance = false
        try {
            confirmPurchase.performClick()
            ui.waitUntil(5_000) { f.store.pendingCrateReveal() != null }
            val item = requireNotNull(f.store.pendingCrateReveal()).second.single()
            ui.mainClock.advanceTimeBy(200)
            ui.onNodeWithTag("r4-crate-animation").assertIsDisplayed()
            ui.mainClock.advanceTimeBy(900)
            ui.onNodeWithTag("r4-crate-reward-${item.id}").assertIsDisplayed()
            ui.onNodeWithTag("r4-crate-inspector-${item.id}").assertIsDisplayed()
            assertEquals(startingGold - offer.price, f.wallet.state.value.gold)
            assertEquals(startingGems, f.wallet.state.value.gems)
            ui.onNodeWithTag("r4-crate-close").performClick()
            ui.waitUntil(5_000) { f.store.pendingCrateReveal() == null }
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    @Test fun tenCrateRewardsSurviveReopeningAndSkipPreservesEveryPurchase() {
        val f = R4AccountFixture(folder.root)
        var wallet by mutableStateOf(f.wallet)
        var store by mutableStateOf(f.store)
        var visible by mutableStateOf(true)
        val offer = f.store.marketView(f.now).crates.single { it.category == ArsenalSlot.BODY && it.currency == DepotCurrency.GEMS && it.quantity == 10 }
        val gems = f.wallet.state.value.gems
        ui.setContent { TesselTheme {
            if (visible) {
                val ledger by wallet.state.collectAsState()
                R4ShopScreen(store, ledger, f.day, {}, initialTab = R4ShopTab.Crates, clock = { f.now })
            }
        } }
        ui.onNodeWithTag("r4-crate-families").performScrollToKey(ArsenalSlot.BODY.id)
        ui.onNodeWithTag("r4-crate-${offer.productId}").assertIsDisplayed().performClick()
        ui.onNodeWithText("Body · 10 × Legendary Crate").assertIsDisplayed()
        ui.onNodeWithTag("r4-buy-crates").assertIsEnabled().performClick()
        ui.waitUntil(5_000) { store.pendingCrateReveal() != null }
        val rewards = requireNotNull(store.pendingCrateReveal()).second
        assertEquals(10, rewards.size)
        assertEquals(setOf(ArsenalSlot.BODY), rewards.map { it.slot }.toSet())
        assertEquals(gems - offer.price, wallet.state.value.gems)
        assertEquals(f.items.size + 10, store.state.value.items.size)
        ui.onNodeWithTag("r4-crate-reveal").assertIsDisplayed()

        // Leave the Shop before acknowledgement and bind a new repository from the saved account.
        ui.runOnIdle { visible = false }
        ui.waitForIdle()
        ui.runOnIdle {
            wallet = LedgerStore(f.ledgerFile)
            store = ArsenalStore(f.arsenalFile, wallet, { f.now }, { 0L })
            visible = true
        }
        assertEquals(rewards, store.pendingCrateReveal()?.second)
        assertEquals(gems - offer.price, wallet.state.value.gems)
        skipCrateAnimation()
        assertNotNull(store.pendingCrateReveal())
        for (reward in rewards) ui.onNodeWithTag("r4-crate-reward-${reward.id}").assertIsDisplayed()
        val last = rewards.last()
        ui.onNodeWithTag("r4-crate-reward-${last.id}").performClick()
        ui.onNodeWithTag("r4-crate-inspector-${last.id}").assertIsDisplayed()
        ui.onNodeWithTag("r4-crate-close").performClick()
        ui.waitUntil(5_000) { store.pendingCrateReveal() == null }
        val reopenedWallet = LedgerStore(f.ledgerFile)
        val reopened = ArsenalStore(f.arsenalFile, reopenedWallet, { f.now }, { 0L })
        assertNull(reopened.pendingCrateReveal())
        assertEquals(gems - offer.price, reopenedWallet.state.value.gems)
        assertEquals(rewards, rewards.map { reopened.state.value.items.getValue(it.id) })
    }

    private fun skipCrateAnimation() {
        if (ui.onAllNodesWithTag("r4-crate-skip").fetchSemanticsNodes().isNotEmpty()) {
            ui.onNodeWithTag("r4-crate-skip").performClick()
        }
        ui.onNodeWithTag("r4-crate-collection").assertIsDisplayed()
    }

    private fun finishCrateReceipt() {
        skipCrateAnimation()
        ui.onNodeWithTag("r4-crate-close").performClick()
    }

    @Test fun shopAllowsOnlyTheMatchingInfiniteCurrencyAndRestoresNormalPrices() {
        val ledgerFile = File(folder.root, "ledger.dat")
        val wallet = LedgerStore(ledgerFile)
        val now = 16L * 86_400_000
        val store = ArsenalStore(File(folder.root, "arsenal.dat"), wallet, { now }, { 0L })
        wallet.setTestWallet(gold = true, gems = false)
        ui.setContent {
            val ledger by wallet.state.collectAsState()
            TesselTheme {
                R4ShopScreen(store, ledger, 16, {}, canEarnRewards = false,
                    clock = { now })
            }
        }

        ui.onNodeWithContentDescription("Gold balance, unlimited").assertIsDisplayed()
        ui.onNodeWithContentDescription("Gems balance, 0").assertIsDisplayed()
        ui.onNodeWithTag("r4-daily-crate").assertIsNotEnabled()
        val featured = store.marketView(now).featured.first()
        ui.onNodeWithTag("r4-offer-${featured.productId}").performClick()
        ui.onNodeWithTag("r4-buy-gear").assertIsEnabled().performClick()
        ui.waitUntil(5_000) { store.state.value.items.size == 1 }
        ui.onNodeWithTag("r4-offer-${featured.productId}").assertIsNotEnabled()
        ui.onNodeWithText("Crates").performClick()
        ui.onAllNodesWithText("Common–Mythic").onFirst().assertIsDisplayed()
        ui.onNodeWithTag("r4-crate-103").performClick()
        ui.onNodeWithTag("r4-buy-crates").assertIsNotEnabled()

        ui.runOnIdle { wallet.setTestWallet(gold = false, gems = true) }
        ui.onNodeWithTag("r4-buy-crates").assertIsEnabled().performClick()
        ui.waitUntil(5_000) { store.state.value.items.size == 11 }
        finishCrateReceipt()
        ui.waitUntil(5_000) { store.pendingCrateReveal() == null }
        ui.onNodeWithContentDescription("Gems balance, unlimited").assertIsDisplayed()
        ui.onNodeWithContentDescription("Gold balance, 0").assertIsDisplayed()
        ui.onNodeWithTag("r4-crate-101").performClick()
        ui.onNodeWithTag("r4-buy-crates").assertIsNotEnabled()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Gear offers").performClick()
        ui.onNodeWithTag("r4-refresh").performClick()
        ui.onNodeWithTag("r4-confirm-refresh").assertIsEnabled()

        ui.runOnIdle { wallet.setTestWallet(gold = false, gems = false) }
        ui.onNodeWithTag("r4-confirm-refresh").assertIsNotEnabled()
        assertEquals(0, wallet.state.value.gold)
        assertEquals(0, wallet.state.value.gems)
        val reloaded = LedgerStore(ledgerFile).state.value
        assertEquals(0, reloaded.gold)
        assertEquals(0, reloaded.gems)
        assertEquals(11, reloaded.arsenalInventory?.items?.size)
    }

    @Test fun forgeShowsBothCurrenciesAndKeepsLockedModifiersWithAnUnlimitedWallet() {
        val ledgerFile = File(folder.root, "ledger.dat")
        val wallet = LedgerStore(ledgerFile)
        val item = ArsenalCatalog.generate(1, 21, ArsenalSlot.ENGINE, ArsenalRarity.RARE, modifierCount = 2)
        check(wallet.adoptArsenal(ArsenalInventory(items = mapOf(item.id to item), nextId = 2)))
        val store = ArsenalStore(File(folder.root, "arsenal.dat"), wallet)
        check(store.setModifierLocked(item.id, 0, true))
        val locked = store.state.value.items.getValue(item.id).modifiers.first()
        val quote = checkNotNull(store.forgeQuote(item.id, ArsenalForgeAction.REROLL))
        ui.setContent {
            val ledger by wallet.state.collectAsState()
            TesselTheme { R4EquipmentScreen(store, ledger, TankEvolution.BASIC, {}) }
        }
        ui.onNodeWithTag("forge-action-reroll").assertIsNotEnabled()
        ui.runOnIdle { wallet.setTestWallet(gold = true, gems = false) }
        ui.onNodeWithTag("forge-action-reroll").assertIsNotEnabled()
        ui.runOnIdle { wallet.setTestWallet(gold = true, gems = true) }
        ui.onNodeWithText("${quote.gold} Gold", substring = true, useUnmergedTree = true).assertExists()
        ui.onNodeWithText("${quote.gems} Gem", substring = true, useUnmergedTree = true).assertExists()
        ui.onNodeWithTag("forge-action-reroll").assertIsEnabled().performClick()
        ui.onNodeWithTag("forge-confirm").assertDoesNotExist()
        ui.waitUntil(5_000) { store.state.value.items.getValue(item.id).durability == item.durability - 1 }
        val reloaded = LedgerStore(ledgerFile).state.value
        assertEquals(0, reloaded.gold)
        assertEquals(0, reloaded.gems)
        val forged = checkNotNull(reloaded.arsenalInventory?.items?.get(item.id))
        assertEquals(item.rarity, forged.rarity)
        assertEquals(locked, forged.modifiers.first())
    }
}
