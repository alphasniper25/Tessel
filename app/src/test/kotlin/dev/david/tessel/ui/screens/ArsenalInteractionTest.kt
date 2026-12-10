package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ArsenalInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    @Test fun fusionKeepsAnItemEquippedInAnotherPreset() {
        val file = File(folder.root, "arsenal.bin")
        val ledgerFile = File(folder.root, "ledger.dat")
        val wallet = LedgerStore(ledgerFile)
        val items=ArsenalSlot.base.take(3).mapIndexed { index,slot ->
            ArsenalCatalog.generate(index+1L,index+14L,slot)
        }
        assertTrue(wallet.adoptArsenal(ArsenalInventory(items=items.associateBy { it.id },nextId=4)))
        val store = ArsenalStore(file, wallet)
        val equipped = items.first()
        val materials = items.drop(1)
        val quote = store.fusionQuote(materials.map { it.id })!!
        val result = quote.output
        wallet.grantTestCurrency(quote.gold, 0)
        ui.setContent { TesselTheme { ArsenalScreen(store, 16, {}, gold = wallet.state.value.gold) } }

        ui.onNodeWithText("Preset 2").performClick()
        ui.waitUntil(5_000) { store.state.value.activePreset == 1 }
        ui.onNodeWithTag("arsenal-item-${equipped.id}").performClick()
        ui.onNodeWithText("Equip").performScrollTo().performClick()
        ui.waitUntil(5_000) { store.state.value.presets[1][equipped.slot] == equipped.id }
        ui.onNodeWithText("Preset 1").performClick()
        ui.waitUntil(5_000) { store.state.value.activePreset == 0 }

        ui.onNodeWithText("Fusion").performClick()
        ui.onNodeWithTag("arsenal-item-${equipped.id}").assertDoesNotExist()
        for (item in materials) {
            ui.onNodeWithTag("arsenal-items").performScrollToKey(item.id)
            ui.onNodeWithTag("arsenal-item-${item.id}").performClick()
        }
        ui.onNodeWithText("Review fusion").performScrollTo().performClick()
        ui.onNodeWithText("Fuse items").performScrollTo().performClick()
        ui.waitUntil(5_000) { result.id in store.state.value.items }
        val updated = ArsenalStore(file, LedgerStore(ledgerFile)).state.value
        assertEquals(setOf(equipped.id, result.id), updated.items.keys)
        assertEquals(equipped.id, updated.presets[1][equipped.slot])
    }

    @Test fun marketplaceShowsOddsRequiresGoldAndConfirmsAnExactOffer() {
        val ledgerFile = File(folder.root, "ledger.dat")
        val ledgerStore = LedgerStore(ledgerFile)
        val store = ArsenalStore(File(folder.root, "arsenal.bin"), ledgerStore)
        val day = 16L
        val crate = store.market(day).first { it.preview == null }
        val equipment = store.market(day).first { it.preview != null }
        val startingGold = ledgerStore.state.value.gold
        ui.setContent {
            val inventory by store.state.collectAsState()
            val ledger by ledgerStore.state.collectAsState()
            val offers = remember(inventory) { store.market(day) }
            TesselTheme {
                ArsenalScreen(store, day, {}, market = offers, gold = ledger.gold,
                    onPurchase = { store.checkout(it, day) }, initialTab = ArsenalTab.Marketplace)
            }
        }

        ui.onNodeWithTag("arsenal-market-free").assertIsDisplayed()
        ui.onNodeWithTag("arsenal-offers").performScrollToKey(crate.productId)
        ui.onNodeWithTag("arsenal-market-offer-${crate.productId}").performClick()
        ui.onNodeWithText("Drop odds").assertIsDisplayed()
        for ((rarity, chance) in crate.odds) {
            val inspector = hasAnyAncestor(hasTestTag("arsenal-offer-inspector"))
            ui.onNode(hasText(rarity.title) and inspector).assertIsDisplayed()
            ui.onAllNodes(hasText("$chance%") and inspector).onFirst().assertIsDisplayed()
        }
        ui.onNodeWithTag("arsenal-market-gold-${crate.productId}", useUnmergedTree = true).assertExists()

        ui.onNodeWithTag("arsenal-offers").performScrollToKey(equipment.productId)
        ui.onNodeWithTag("arsenal-market-offer-${equipment.productId}").performClick()
        ui.onNodeWithTag("arsenal-review-purchase").performScrollTo().assertIsNotEnabled()
        ui.onNodeWithText("Need ${equipment.gold - startingGold} more Gold.").assertExists()
        ui.runOnIdle { ledgerStore.grantTestCurrency(equipment.gold, 0) }
        ui.onNodeWithTag("arsenal-review-purchase").performScrollTo().assertIsEnabled().performClick()
        ui.onNodeWithText("Confirm purchase").assertIsDisplayed()
        ui.onNodeWithTag("arsenal-confirm-purchase").performScrollTo().assertHasClickAction()
        assertTrue(store.state.value.items.isEmpty())
        assertEquals(startingGold + equipment.gold, ledgerStore.state.value.gold)
        ui.onNodeWithTag("arsenal-confirm-purchase").performClick()

        ui.waitUntil(5_000) { store.state.value.items.isNotEmpty() }
        ui.onNodeWithText("Added to Inventory").assertIsDisplayed()
        assertEquals(startingGold, LedgerStore(ledgerFile).state.value.gold)
        assertEquals(equipment.preview!!.archetype, store.state.value.items.values.single().archetype)
        ui.onNodeWithText("View in Inventory").performScrollTo().performClick()
        ui.onNodeWithTag("arsenal-item-${store.state.value.items.keys.single()}").assertExists()
    }

    @Test fun laboratoryKeepsGenerationAndFusionInDisposablePreviews() {
        var stats = false
        ui.setContent { TesselTheme { ArsenalLab(false, { stats = it }, {}) } }
        ui.onNodeWithText("Barrel").performScrollTo().performClick()
        ui.onNodeWithText("Epic").performScrollTo().performClick()
        ui.onNodeWithText("Generate item").assertIsDisplayed().performClick()
        ui.onNodeWithText("Generated item").assertIsDisplayed()
        ui.onNodeWithText("Epic · Barrel").assertIsDisplayed()
        ui.onNodeWithTag("lab-base-crate").assertIsDisplayed().performClick()
        for(slot in ArsenalSlot.base) ui.onNodeWithTag("lab-item-${slot.name}").assertExists()
        ui.onNodeWithText("Frame-time overlay").performClick()
        assertTrue(stats)
        ui.onNodeWithText("Simulate").performClick()
        ui.onNodeWithText("Test mixed fusion").performScrollTo().performClick()
        ui.onNodeWithText("Result").assertIsDisplayed()
        ui.onNodeWithText("Material 1").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Preview daily crate").performScrollTo().performClick()
        ui.onNodeWithText("Daily crate preview").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Preview normal crate").performScrollTo().performClick()
        ui.onNodeWithText("Normal crate preview").performScrollTo().assertIsDisplayed()
    }
}
