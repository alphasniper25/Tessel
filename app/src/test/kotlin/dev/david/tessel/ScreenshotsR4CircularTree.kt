package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.sim.AbilityShopData
import dev.david.tessel.core.sim.CurrentOfferQuote
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.core.sim.TankMetric
import dev.david.tessel.platform.game.ShopOffer
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.ui.screens.UpgradeWorkspace
import dev.david.tessel.ui.theme.TesselTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

abstract class CircularTreeScreens {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    protected abstract val viewport: String

    @Test fun liveOfferCardsAndExactPromotionRank() {
        var shop by mutableStateOf(sample())
        var purchased: Int? = null
        var rerolls = 0
        ui.setContent { TesselTheme {
            UpgradeWorkspace(shop, false, onBuy = { purchased = it; shop = sample(promoted = true) },
                onHeal = {}, onReroll = { rerolls++; shop = sample(stock = 1, free = 0) },
                onNext = {}, onPerk = {}, onLock = { _, _ -> error("Offer locking is unavailable") }, onSave = {})
        } }
        ui.onNodeWithTag("upgrade-map").assertIsDisplayed()
        ui.onNodeWithText("2 Affordable · 3/3").assertIsDisplayed()
        ui.onNodeWithText("Lock").assertDoesNotExist()
        ui.onNodeWithText("Reroll · FREE (1)").assertIsDisplayed()
        repeat(SHOP_SLOTS) { ui.onNodeWithTag("upgrade-offer-$it").assertIsDisplayed() }
        capture("circle-and-offers")
        ui.onNodeWithTag("upgrade-offer-1").performClick()
        ui.onNodeWithText("Upgrade Luck").assertIsDisplayed()
        ui.onNodeWithText("Luck 0 · Common", substring = true).assertIsDisplayed()
        capture("economy-upgrade")
        ui.onNodeWithTag("close-upgrade-inspector").performClick()
        ui.onNodeWithTag("upgrade-offer-0").performClick()
        ui.onNodeWithText("Node 2 of", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Rare · owned").assertIsDisplayed()
        ui.onNodeWithText("Promote to Epic · 40 coins").assertIsDisplayed()
        ui.onNodeWithText("Promote 40").assertIsEnabled()
        capture("rank-promotion")
        ui.onNodeWithText("Promote 40").performClick()
        ui.runOnIdle {
            assertEquals(0, purchased)
            assertEquals(3, shop.ability!!.ranks[Upgrades.DAMAGE])
        }
        ui.onNodeWithText("Epic · owned").assertIsDisplayed()
        ui.onNodeWithTag("close-upgrade-inspector").performClick()
        ui.onNodeWithTag("upgrade-offer-2").performClick()
        val strength = Upgrades.offerStrengthPercent(Upgrades.MAX_HEALTH, CardRarity.LEGENDARY, expandedSolo = true)
        ui.onNodeWithText("Legendary · $strength% strength · 160 coins").assertIsDisplayed()
        ui.onNodeWithText("Buy 160").assertIsNotEnabled()
        capture("unaffordable-rank")
        ui.onNodeWithText("Reroll · FREE (1)").performClick()
        ui.runOnIdle { assertEquals(1, rerolls) }
        ui.onNodeWithText("Reroll · 12").assertIsDisplayed()
        ui.onNodeWithTag("close-upgrade-inspector").performClick()
        ui.runOnIdle { shop = sample(stock = 0, flexible = true) }
        ui.onNodeWithText("No current offers").assertIsDisplayed()
        ui.onNodeWithText("No offers this stage").assertIsNotEnabled()
        ui.onNodeWithText("All ranks complete").assertDoesNotExist()
        ui.runOnIdle { shop = sample(stock = 0, flexible = false) }
        ui.onNodeWithText("Progression complete").assertIsDisplayed()
        ui.onNodeWithText("All ranks complete").assertIsNotEnabled()
    }

    @Test fun directPromotionRemainsAvailableWithNoNewNodeStock() {
        var shop by mutableStateOf(sample(stock = 0, direct = true))
        var purchased = false
        ui.setContent { TesselTheme {
            UpgradeWorkspace(shop, false, onBuy = { error("No random offer") }, onHeal = {},
                onReroll = { error("Reroll is unavailable") }, onNext = {}, onPerk = {},
                onLock = { _, _ -> error("Offer locking is unavailable") }, onSave = {},
                onPromote = { id, rank, from ->
                    assertEquals(Upgrades.DAMAGE, id)
                    assertEquals(2, rank)
                    assertEquals(CardRarity.RARE, from)
                    purchased = true
                    shop = sample(stock = 0, direct = true, promoted = true)
                })
        } }
        ui.onAllNodesWithText("No eligible new nodes").onFirst().assertIsDisplayed()
        ui.onNodeWithText("Select an owned node to upgrade its rarity.").assertIsDisplayed()
        ui.onAllNodesWithText("No eligible new nodes").assertCountEquals(2)
        ui.inspectUpgrade(shop.frame, Upgrades.DAMAGE)
        ui.onNodeWithText("Maximum rarity reached").assertIsDisplayed()
        val inspector = ui.onNodeWithTag("upgrade-inspector")
        val previous = inspector.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
            .single { it.label == "Previous node" }
        ui.runOnIdle { check(previous.action()) }
        ui.onNodeWithText("Rare · owned").assertIsDisplayed()
        ui.onNodeWithText("Epic · 40 coins").assertIsDisplayed()
        capture("direct-rank-promotion")
        ui.onNodeWithTag("upgrade-promote").assertIsEnabled().performClick()
        ui.onNodeWithText("Epic · owned").assertIsDisplayed()
        ui.runOnIdle { assertTrue(purchased); assertEquals(3, shop.ability!!.ranks[Upgrades.DAMAGE]) }
    }

    @Test fun quickPurchaseDoesNotReplaceSingleTapInspection() {
        var shop by mutableStateOf(sample(quick = true))
        val purchases = mutableListOf<CurrentOfferQuote>()
        ui.setContent { TesselTheme {
            UpgradeWorkspace(shop, false, {}, {}, {}, {}, {}, { _, _ -> }, {},
                onQuickBuy = { quote -> purchases += quote; shop = sample(stock = 1, quick = true) })
        } }
        ui.onNodeWithTag("upgrade-offer-1").performTouchInput { click() }
        ui.mainClock.advanceTimeBy(400)
        ui.onNodeWithTag("upgrade-inspector").assertIsDisplayed()
        ui.runOnIdle { assertTrue(purchases.isEmpty()) }
        ui.onNodeWithTag("close-upgrade-inspector").performClick()
        ui.onNodeWithTag("upgrade-offer-1").performTouchInput { doubleClick() }
        ui.runOnIdle {
            assertEquals(1, purchases.size)
            assertEquals(Upgrades.UPGRADE_LUCK, purchases.single().upgrade)
            assertEquals(60, purchases.single().price)
        }
        ui.onNodeWithTag("upgrade-offer-1").assertDoesNotExist()
        ui.onNodeWithTag("upgrade-inspector").assertDoesNotExist()
    }

    @Test fun circularFitWithEmptyMixedAndThirteenSlotLoadouts() {
        val mixed = ArsenalLoadout(ArsenalSlot.available(ArsenalRarity.EPIC).mapIndexed { i, slot ->
            val tier = if (slot == ArsenalSlot.BODY) ArsenalRarity.EPIC else ArsenalRarity.entries[i % 4]
            ArsenalCatalog.generate(i + 1L, i * 19L + 1, slot, tier)
        })
        val mythicSlots = ArsenalSlot.available(ArsenalRarity.MYTHIC)
        val balanced = ArsenalLoadout(mythicSlots.mapIndexed { i, slot ->
            ArsenalCatalog.generate(i + 1L, i * 29L + 1, slot, ArsenalRarity.MYTHIC)
        })
        val concentrated = ArsenalLoadout(mythicSlots.mapIndexed { i, slot ->
            val sample = ArsenalCatalog.generate(i + 1L, i * 31L + 1, slot, ArsenalRarity.MYTHIC)
            (1L..500L).asSequence().map { serial ->
                sample.copy(id = i * 1000L + serial, visualId = null, shiny = null, themedSkillAffinity = false)
            }.first { it.skillAffinity == Upgrades.REGEN }
        })
        assertEquals(13, concentrated.items.size)
        var shop by mutableStateOf(sample(stock = 0, direct = true, eligibleOverride = 12, equipment = ArsenalLoadout.EMPTY))
        ui.setContent { TesselTheme {
            UpgradeWorkspace(shop, false, {}, {}, {}, {}, {}, { _, _ -> }, {})
        } }
        for ((name, frame, loadout) in listOf(
            Triple("empty-projectile", TankEvolution.BASIC, ArsenalLoadout.EMPTY),
            Triple("mixed-drone", TankEvolution.MOTHERSHIP, mixed),
            Triple("plus48-projectile", TankEvolution.BASIC, ArsenalLoadout(
                balanced.items.sortedBy { if (it.slot == ArsenalSlot.BODY) -1 else it.slot.id }.take(8)
            )),
            Triple("balanced-mythic", TankEvolution.PRISM, balanced),
            Triple("concentrated-mythic-ram", TankEvolution.RAMMER, concentrated),
        )) {
            ui.runOnIdle { shop = sample(stock = 0, direct = true, eligibleOverride = 12, frame = frame, equipment = loadout) }
            ui.onNodeWithTag("upgrade-map").assertIsDisplayed()
            capture(name)
        }
    }

    private fun capture(name: String) {
        val image = ui.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(System.getProperty("shots.dir") ?: "docs", "circular-tree/$viewport").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private val kit = ArsenalLoadout(listOf((1L..500).asSequence().map { id ->
        ArsenalCatalog.generate(id, id * 17, ArsenalSlot.ENGINE, ArsenalRarity.MYTHIC)
    }.first { it.skillAffinity == Upgrades.SPEED }))

    private fun sample(stock: Int = 3, promoted: Boolean = false, free: Int = 1, flexible: Boolean = true, direct: Boolean = false,
        frame: TankEvolution = TankEvolution.BASIC, equipment: ArsenalLoadout = kit, eligibleOverride: Int? = null, quick: Boolean = false): ShopView {
        val cards = listOf(
            ShopOffer(0, "Damage", "", 3, 8, 40, false, true,
                levels = 0, rarity = CardRarity.EPIC, upgradeId = Upgrades.DAMAGE,
                promotionFrom = CardRarity.RARE, targetRank = 2),
            ShopOffer(1, "Upgrade Luck", Upgrades.utilityBlurb(Upgrades.UPGRADE_LUCK), 0, 2, 60,
                false, true, rarity = CardRarity.UNCOMMON, upgradeId = Upgrades.UPGRADE_LUCK, targetRank = 1,
                quickQuote = if (quick) CurrentOfferQuote(1, Upgrades.UPGRADE_LUCK, CardRarity.UNCOMMON, 1, 60, 1) else null),
            ShopOffer(2, "Hull", "", 0, 8, 160, false, false,
                rarity = CardRarity.LEGENDARY, upgradeId = Upgrades.MAX_HEALTH, targetRank = 1),
        ).take(stock).filterNot { promoted && it.slot == 0 }
        val ranks = IntArray(Upgrades.count).apply { this[Upgrades.DAMAGE] = 3 }
        val caps = IntArray(Upgrades.count) { Upgrades.runCap(it, true) }
        val metrics = FloatArray(TankMetric.entries.size) { Float.NaN }.apply { this[TankMetric.DAMAGE.ordinal] = 16f }
        val forecasts = Array(SHOP_SLOTS) { metrics.copyOf() }.apply { this[0][TankMetric.DAMAGE.ordinal] = 19f }
        val grades = MutableList(Upgrades.count) { 0 }.apply {
            this[Upgrades.RESERVE_POWER] = 6
            this[Upgrades.RESERVE_HULL] = 6
            this[Upgrades.RESERVE_DRIVE] = if (flexible) 1 else 0
        }
        val owned = List(Upgrades.count) { id ->
            if (id == Upgrades.DAMAGE) listOf(CardRarity.COMMON,
                if (promoted) CardRarity.EPIC else CardRarity.RARE, CardRarity.LEGENDARY) else emptyList()
        }
        val data = AbilityShopData(ranks, caps, metrics, forecasts, grades, expandedSolo = true,
            ownedRarities = owned, luckPoints = 0, rarityWeights = CardRarity.weights(0, mythic = direct), eligibleOfferCount = eligibleOverride ?: cards.size,
            directPromotions = direct,
            promotionPrices = if (direct) List(Upgrades.count) { id ->
                if (id == Upgrades.DAMAGE) listOf(null, if (promoted) 80 else 40, null) else emptyList()
            } else emptyList())
        return ShopView(18, 110, 12, 14, cards, 2, 0, false, 12, cards.isNotEmpty() || (eligibleOverride ?: 0) > 0,
            freeRefreshesLeft = free, frame = frame, ability = data, classPreviewEquipment = equipment)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ScreenshotsR4CircularTreeCompact : CircularTreeScreens() {
    override val viewport = "compact"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1024dp-h473dp-land-night-240dpi")
class ScreenshotsR4CircularTreeWide : CircularTreeScreens() {
    override val viewport = "wide"
}
