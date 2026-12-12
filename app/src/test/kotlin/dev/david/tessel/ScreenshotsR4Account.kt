package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.ui.screens.CrateDesign
import dev.david.tessel.ui.screens.R4AccountFixture
import dev.david.tessel.ui.screens.R4CrateReveal
import dev.david.tessel.ui.screens.R4ChallengesScreen
import dev.david.tessel.ui.screens.R4EquipmentScreen
import dev.david.tessel.ui.screens.R4GarageScreen
import dev.david.tessel.ui.screens.R4ShopScreen
import dev.david.tessel.ui.screens.R4ShopTab
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.rules.TemporaryFolder
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

abstract class R4AccountScreenshotCases {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    protected abstract val viewport: String

    private fun rootBitmap(): Bitmap {
        ui.mainClock.advanceTimeBy(600)
        ui.waitForIdle()
        return ui.onRoot().captureToImage().asAndroidBitmap()
    }

    private fun save(name: String, bitmap: Bitmap) {
        val directory = File(System.getProperty("shots.dir") ?: "docs", "r4-account/$viewport").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun capture(name: String) = save(name, rootBitmap())

    @Test fun garageAndPicker() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4GarageScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) } }
        ui.onNodeWithTag("r4-garage-stats").assertIsDisplayed()
        val garage = rootBitmap()
        save("garage", garage)
        ui.onNodeWithTag("r4-slot-ENGINE").performClick()
        ui.onNodeWithTag("r4-picker-item-${f.items[6].id}").performClick()
        ui.onNodeWithText("SELECT ENGINE").assertIsDisplayed()
        ui.onNodeWithTag("r4-draft-tank").assertIsDisplayed()
        ui.onNodeWithText("Tap to preview · Double tap to equip").assertIsDisplayed()
        save("garage-picker", dialogBitmap(garage))
    }

    // Dialogs have separate Android windows. Draw the dialog decor over the native activity capture.
    private fun dialogBitmap(background: Bitmap): Bitmap = ui.runOnIdle {
        val window = checkNotNull(ShadowDialog.getLatestDialog()?.window)
        val decor = window.decorView
        checkNotNull(background.copy(Bitmap.Config.ARGB_8888, true)).apply {
            val target = Canvas(this)
            target.drawARGB((window.attributes.dimAmount * 255).toInt(), 0, 0, 0)
            target.translate((width - decor.width) / 2f, (height - decor.height) / 2f)
            decor.draw(target)
        }
    }

    @Test fun equipmentWorkshopShowsThreeColumnsAndEngineSubtypes() {
        val f = R4AccountFixture(folder.root, garageMaster = true)
        ui.setContent { TesselTheme { R4EquipmentScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) } }
        ui.onNodeWithTag("r4-equipment-items").assertIsDisplayed()
        ui.onNodeWithTag("r4-equip").assertIsDisplayed()
        for (slot in ArsenalSlot.base) ui.onNodeWithTag("workshop-type-${slot.name}").assertIsDisplayed()
        capture("workshop")
        ui.onNodeWithTag("workshop-type-ENGINE").performClick()
        ui.onNodeWithTag("workshop-heading-ENGINE").assertIsDisplayed()
        ui.onNodeWithTag("workshop-heading-REAR_VENTS").assertIsDisplayed()
        capture("workshop-engine")
        ui.onNodeWithTag("r4-equipment-items").performScrollToKey("workshop-group-${ArsenalSlot.EXHAUST_EFFECT.id}")
        ui.onNodeWithTag("workshop-heading-EXHAUST_EFFECT").assertIsDisplayed()
        capture("workshop-exhaust")
        ui.onNodeWithTag("workshop-type-ENGINE").performClick()
        ui.onNodeWithTag("workshop-equipped").performClick().assertIsSelected()
        val equipped = rootBitmap()
        save("workshop-equipped", equipped)
        ui.onNodeWithTag("forge-dismantle-unprotected").assertIsEnabled().performClick()
        ui.onNodeWithTag("forge-confirm-bulk").assertIsDisplayed()
        save("workshop-dismantle-review", dialogBitmap(equipped))
    }

    @Test fun shopShelves() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4ShopScreen(f.store, f.wallet.state.value, f.day, {}, clock = { f.now }) } }
        ui.onNodeWithTag("r4-daily-crate").assertIsDisplayed()
        capture("shop-featured")
        ui.onNodeWithText("Gear offers").performClick()
        f.store.marketView(f.now).offers.forEach { ui.onNodeWithTag("r4-offer-${it.productId}").assertIsDisplayed() }
        capture("shop-gear")
        ui.onNodeWithText("Crates").performClick()
        ui.onNodeWithTag("r4-crate-family-general").assertIsDisplayed()
        capture("shop-crates")
        val families = ui.onNodeWithTag("r4-crate-families")
        for (category in ArsenalSlot.base) {
            families.performScrollToKey(category.id)
            val offers = f.store.marketView(f.now).crates.filter { it.category == category }
            offers.forEach { ui.onNodeWithTag("r4-crate-${it.productId}").assertIsDisplayed() }
        }
        capture("shop-crates-module")
        ui.onNodeWithText("Gold").performClick()
        capture("shop-gold")
        ui.onNodeWithText("Gems").performClick()
        capture("shop-gems")
    }

    @Test fun crateOpeningAndRewardCollection() {
        val f = R4AccountFixture(folder.root)
        val rewards = (1L..10L).map { id ->
            val rarity = when (id) {
                1L -> ArsenalRarity.MYTHIC
                in 2L..4L -> ArsenalRarity.LEGENDARY
                else -> ArsenalRarity.RARE
            }
            ArsenalCatalog.generate(id + 100, id * 31, rarity = rarity)
        }
        var rewardCount by mutableStateOf(10)
        ui.mainClock.autoAdvance = false
        ui.setContent { TesselTheme { Box(Modifier.fillMaxSize()) {
            R4ShopScreen(f.store, f.wallet.state.value, f.day, {}, initialTab = R4ShopTab.Crates, clock = { f.now })
            if (rewardCount > 0) R4CrateReveal(
                if (rewardCount == 1) CrateDesign.STANDARD else CrateDesign.LEGENDARY,
                if (rewardCount == 1) rewards.takeLast(1) else rewards,
                false, "", separateWindow = false,
            ) { rewardCount = 0 }
        } } }
        try {
            ui.mainClock.advanceTimeBy(260)
            save("crate-opening", ui.onRoot().captureToImage().asAndroidBitmap())
            ui.onNodeWithTag("r4-crate-animation").assertIsDisplayed()
            ui.onNodeWithTag("r4-crate-speed-up").performClick()
            ui.mainClock.advanceTimeBy(150)
            ui.onNodeWithText("Opening 2 of 10").assertIsDisplayed()
            ui.onNodeWithTag("r4-crate-skip").performClick()
            ui.mainClock.advanceTimeByFrame()
            ui.onNodeWithTag("r4-crate-collection").assertIsDisplayed()
            for (reward in rewards) ui.onNodeWithTag("r4-crate-reward-${reward.id}").assertIsDisplayed()
            save("crate-collection", ui.onRoot().captureToImage().asAndroidBitmap())
            ui.runOnIdle {
                rewardCount = 1
                Snapshot.sendApplyNotifications()
            }
            ui.mainClock.advanceTimeBy(900)
            ui.onNodeWithTag("r4-crate-reward-${rewards.last().id}").assertIsDisplayed()
            save("crate-single", ui.onRoot().captureToImage().asAndroidBitmap())
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    @Test fun shopGearConfirmation() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme {
            R4ShopScreen(f.store, f.wallet.state.value, f.day, {}, initialTab = R4ShopTab.Gear, clock = { f.now })
        } }
        val shelf = rootBitmap()
        val offer = f.store.marketView(f.now).offers.first()
        ui.onNodeWithTag("r4-offer-${offer.productId}").performClick()
        ui.onNodeWithTag("r4-buy-gear").assertIsDisplayed()
        ui.onAllNodesWithText("Innate passive bonuses").assertCountEquals(2)
        val confirmation = ui.runOnIdle {
            val window = checkNotNull(ShadowDialog.getLatestDialog()?.window)
            val decor = window.decorView
            checkNotNull(shelf.copy(Bitmap.Config.ARGB_8888, true)).apply {
                val target = Canvas(this)
                target.drawARGB((window.attributes.dimAmount * 255).toInt(), 0, 0, 0)
                target.translate((width - decor.width) / 2f, (height - decor.height) / 2f)
                decor.draw(target)
            }
        }
        save("shop-gear-confirmation", confirmation)
    }

    @Test fun shopShowsIndependentInfiniteWallets() {
        val now = 16L * 86_400_000
        val wallet = LedgerStore(File(folder.root, "ledger.dat"))
        val store = ArsenalStore(File(folder.root, "arsenal.dat"), wallet, { now }, { 0L })
        wallet.setTestWallet(gold = true, gems = false)
        ui.setContent {
            val ledger by wallet.state.collectAsState()
            TesselTheme {
                R4ShopScreen(store, ledger, 16, {}, initialTab = R4ShopTab.Gear,
                    canEarnRewards = false, clock = { now })
            }
        }
        ui.onNodeWithContentDescription("Gold balance, unlimited").assertIsDisplayed()
        ui.onNodeWithContentDescription("Gems balance, 0").assertIsDisplayed()
        capture("shop-infinite-gold")
        ui.runOnIdle { wallet.setTestWallet(gold = false, gems = true) }
        ui.onNodeWithContentDescription("Gold balance, 0").assertIsDisplayed()
        ui.onNodeWithContentDescription("Gems balance, unlimited").assertIsDisplayed()
        capture("shop-infinite-gems")
    }

    @Test fun workshopShowsAllSixSlotsAndPlaysRerollImmediately() {
        val target = ArsenalCatalog.generate(1, 142, ArsenalSlot.BARREL, ArsenalRarity.MYTHIC, modifierCount = 6)
        val gear = listOf(target, ArsenalCatalog.generate(2, 143, ArsenalSlot.ENGINE, ArsenalRarity.RARE),
            ArsenalCatalog.generate(3, 144, ArsenalSlot.BODY, ArsenalRarity.EPIC))
        val store = ArsenalStore(ArsenalInventory(items = gear.associateBy { it.id }, nextId = 4))
        val ledger = Ledger().apply { setTestWallet(gold = true, gems = true) }
        check(store.setModifierLocked(target.id, 0, true))
        ui.setContent {
            TesselTheme { R4EquipmentScreen(store, ledger, TankEvolution.BASIC, {}, developer = true) }
        }
        ui.onNodeWithTag("r4-equipment-items").assertIsDisplayed()
        repeat(6) { ui.onNodeWithTag("forge-lock-$it").assertIsDisplayed() }
        ui.onNodeWithTag("forge-action-reroll").assertIsEnabled()
        capture("workshop-mythic-healthy")
        ui.mainClock.autoAdvance = false
        try {
            ui.onNodeWithTag("forge-action-reroll").performClick()
            ui.waitUntil(5_000) { store.state.value.items.getValue(target.id).durability == target.durability - 1 }
            ui.mainClock.advanceTimeBy(210)
            ui.onNodeWithTag("forge-action-reroll").assertIsNotEnabled()
            ui.onNodeWithTag("forge-confirm").assertDoesNotExist()
            save("workshop-reroll-animation", ui.onRoot().captureToImage().asAndroidBitmap())
            ui.mainClock.advanceTimeBy(1_000)
        } finally {
            ui.mainClock.autoAdvance = true
        }
        ui.runOnIdle { check(store.configureForgeTestItem(target.id, 0, true)) }
        ui.onNodeWithTag("forge-action-reroll").assertIsNotEnabled()
        capture("workshop-mythic-broken")
        ui.runOnIdle { check(store.configureForgeTestItem(target.id, 0, false)) }
        ui.onNodeWithTag("forge-action-reroll").assertIsEnabled()
        ui.onNodeWithTag("forge-risk").assertIsDisplayed()
        capture("workshop-mythic-cracked")
    }

    @Test fun challenges() {
        val f = R4AccountFixture(folder.root)
        ui.setContent { TesselTheme { R4ChallengesScreen(f.store, f.wallet.state.value, f.day, {}) } }
        ui.onNodeWithTag("r4-challenge-list").assertIsDisplayed()
        capture("challenges")
        ui.onNodeWithText("Daily").performClick()
        capture("challenges-daily")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4AccountWide : R4AccountScreenshotCases() {
    override val viewport = "wide"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land-night-240dpi")
class ScreenshotsR4AccountCompact : R4AccountScreenshotCases() {
    override val viewport = "compact"
}
