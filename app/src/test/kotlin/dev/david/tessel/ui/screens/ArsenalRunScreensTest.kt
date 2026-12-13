package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.balance.GameBalance.Arsenal.CombatTree.SoloRepeatableStrength
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.sim.XpRankPreview
import dev.david.tessel.inspectUpgrade
import dev.david.tessel.platform.game.ShopOffer
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.SkillRankView
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ArsenalRunScreensTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun xpSkillButtonBuysImmediatelyAndShowsTheNewStat() {
        var spent by mutableStateOf(false)
        ui.setContent { TesselTheme {
            val damage = SkillRankView(
                Upgrades.DAMAGE, "Damage", "", if (spent) 1 else 0, 10, 9, 1, !spent, false,
                if (spent) XpRankPreview(3f, 4f, Float.NaN) else XpRankPreview(2f, 3f, Float.NaN),
            )
            val shop = ShopView(1, 0, 10, 10, emptyList(), 0, 0, false, 0, false,
                runLevel = 2, skillPoints = if (spent) 0 else 1, skillRanks = listOf(damage))
            RunSkillTable(shop, spend = { id, promote ->
                assertEquals(Upgrades.DAMAGE, id)
                assertFalse(promote)
                assertFalse(spent)
                spent = true
            }, heal = {}, reward = {}, advance = {}, save = {})
        } }
        ui.onNodeWithText("2 dmg → 3 dmg", substring = true).assertIsEnabled().performClick()
        ui.onNodeWithText("3 dmg → 4 dmg", substring = true).assertIsNotEnabled()
        ui.onNodeWithText("LV 2 · 0 SP").assertIsDisplayed()
    }

    @Test fun compactStageShopOpensTheTreeAndBuysARarityOfferWithLiveStats() {
        val world = World(seed = 7)
        val pilot = world.players
        val upgrade = Upgrades.FIRE_RATE
        val barrel = (1L..500).asSequence().map {
            ArsenalItem(it, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.RARE, 6)
        }.first { it.skillAffinity == upgrade }
        pilot.applySoloArsenal(ArsenalLoadout(listOf(barrel)), newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        val shop = world.shop
        pilot.coins[0] = 100_000
        shop.devStock(world, listOf(CardCode.pack(upgrade, CardRarity.EPIC)))
        val price = shop.price(world, 0, 0)
        val capacity = shop.rankCapacity(world, 0, upgrade)
        val extra = capacity - Upgrades.runCap(upgrade, world.expandedSoloSkills)

        fun view(): ShopView {
            val offer = if (shop.item(0, 0) != upgrade) emptyList() else listOf(
                ShopOffer(0, Upgrades.of(upgrade).name, "", 0, capacity,
                    price, false, true, levels = shop.levelsBought(world, 0, 0),
                    rarity = shop.rarity(0, 0), upgradeId = upgrade),
            )
            return ShopView(world.stage, pilot.coins[0], pilot.hp[0], pilot.maxHp[0], offer,
                0, 0, false, shop.rerollPrice(world, 0), shop.canReroll(world, 0),
                ability = shop.abilityData(world, 0), arsenal = shop.arsenalRunSummary(world, 0),
                classPreviewEquipment = pilot.arsenalLoadouts[0])
        }
        var state by mutableStateOf(view())
        ui.setContent { TesselTheme {
            UpgradeWorkspace(state, false, onBuy = { slot ->
                assertTrue(shop.buy(world, 0, slot))
                state = view()
            }, onHeal = {}, onReroll = {}, onNext = {}, onPerk = {}, onLock = { _, _ -> }, onSave = {})
        } }
        val map = ui.onNodeWithTag("upgrade-map").assertIsDisplayed()
        for (control in listOf("+", "−", "Fit", "Offers")) ui.onNodeWithText(control).assertDoesNotExist()
        val actions = map.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        val zoomIn = actions.single { it.label == "Zoom in" }
        val reset = actions.single { it.label == "Reset map view" }
        ui.runOnIdle { check(zoomIn.action()) }
        ui.onNodeWithTag("upgrade-map-scale").assertTextContains("133%", substring = true)
        ui.runOnIdle { check(reset.action()) }
        ui.onNodeWithTag("upgrade-map-scale").assertTextContains("100%", substring = true)
        ui.onNodeWithText("Passives").assertDoesNotExist()
        ui.onNodeWithText("Equipment skills").assertDoesNotExist()
        ui.onNodeWithText("Reroll ·", substring = true).assertIsDisplayed()
        ui.onNodeWithText("1 Affordable · 1/3").assertIsDisplayed()
        ui.onNodeWithText("Shots per second").assertDoesNotExist()
        ui.inspectUpgrade(state.frame, upgrade)
        ui.onNodeWithText("Node 1 of $capacity (+$extra gear)").assertIsDisplayed()
        ui.onNodeWithText("Epic · ${SoloRepeatableStrength.epic}% strength", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Rank 0 → 1", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Buy $price").assertIsEnabled().performClick()
        assertEquals(100_000 - price, pilot.coins[0])

        ui.onNodeWithText("Stats").performClick()
        ui.onNodeWithText("Damage per bullet").assertIsDisplayed()
        ui.onNodeWithText("Bullet speed").assertIsDisplayed()
        ui.onAllNodesWithTag("tank-stat-tile").assertCountEquals(tankLiveTiles(state).size)
        ui.onNodeWithText("Shots per second").assertIsDisplayed()
        ui.onNodeWithText("Movement speed").assertIsDisplayed()
        ui.onNodeWithText("Prism Railgun bonus inactive", substring = true).assertIsDisplayed()
        ui.onNodeWithTag("tank-stats-dashboard").assertIsDisplayed()
        ui.onNodeWithText("Upgrade Tree").performClick()
        ui.onNodeWithTag("upgrade-map").assertIsDisplayed()
    }
}
