package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.sim.World
import dev.david.tessel.platform.game.ShopView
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

    @Test fun stageShopTabsExposeActualPurchasesAndActiveEquipment() {
        val world = World(seed = 7)
        val pilot = world.players
        val barrel = ArsenalItem(1, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.COMMON, 4)
        pilot.applySoloArsenal(ArsenalLoadout(listOf(barrel)), newRun = true, progress = ArsenalRunProgress.EMPTY)
        world.devOpenShop()
        pilot.coins[0] = 100_000
        fun view() = ShopView(world.stage, pilot.coins[0], pilot.hp[0], pilot.maxHp[0], emptyList(),
            0, 0, false, 0, false, ability = world.shop.abilityData(world, 0),
            arsenal = world.shop.arsenalRunShop(world, 0))
        var shop by mutableStateOf(view())
        val training = shop.arsenal!!.equipment.single()
        val passive = shop.arsenal!!.passives.first()
        ui.setContent { TesselTheme {
            UpgradeWorkspace(shop, false, {}, {}, {}, {}, {}, { _, _ -> },
                onSkill = { action ->
                    assertTrue(world.shop.buySkill(world, 0, action))
                    shop = view()
                }, onSave = {})
        } }

        ui.onNodeWithTag("arsenal-buy-${training.action}").assertIsEnabled().performClick()
        ui.onNodeWithTag("arsenal-buy-${training.action}").assertIsNotEnabled()
        ui.onNodeWithText("Passives").performClick()
        ui.onNodeWithTag("arsenal-passive-0").assertIsDisplayed().performClick()
        ui.onNodeWithTag("arsenal-buy-${passive.action}").assertIsEnabled().performClick()
        ui.onNodeWithTag("arsenal-buy-${passive.action}").assertIsNotEnabled()
        assertEquals(100_000 - training.price - passive.price, pilot.coins[0])

        ui.onNodeWithText("Stats").performClick()
        ui.onNodeWithText("Prism Railgun bonus inactive", substring = true).assertIsDisplayed()
        ui.onNodeWithTag("tank-stats-dashboard").assertIsDisplayed()
        ui.onNodeWithText("Skills").performClick()
        ui.onNodeWithText("Offers").performClick()
        ui.onNodeWithText("Equipment skills").assertDoesNotExist()
    }
}
