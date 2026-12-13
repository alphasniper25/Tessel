package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.equipment.combinedModifiers
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land-night-240dpi")
class GarageMasterInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    @Test fun changingRowsWaitingOrChangingSortClearsTheDoubleTap() {
        val f = R4AccountFixture(folder.root)
        val original = f.items[0].id
        val replacement = f.items[6].id
        var clock = 0L
        ui.setContent { TesselTheme { R4GarageScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}, tapClock = { clock }) } }
        ui.onNodeWithTag("r4-slot-ENGINE").performClick()
        val candidate = ui.onNodeWithTag("r4-picker-item-$replacement")
        val current = ui.onNodeWithTag("r4-picker-item-$original")
        candidate.performClick()
        ui.runOnIdle { clock += 50 }
        current.performClick()
        ui.runOnIdle { clock += 50 }
        candidate.performClick()
        ui.runOnIdle { clock += 500 }
        candidate.performClick()
        ui.onNodeWithTag("r4-picker-favorites").performClick()
        ui.onNodeWithTag("r4-picker-all").performClick()
        ui.runOnIdle { clock += 50 }
        candidate.performClick()
        ui.onNodeWithTag("r4-picker-rarity").performClick()
        ui.runOnIdle { clock += 50 }
        candidate.performClick()
        assertEquals(original, f.store.state.value.presets[0][ArsenalSlot.ENGINE])
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithTag("r4-slot-ENGINE").assertExists()
        assertEquals(original, f.store.state.value.presets[0][ArsenalSlot.ENGINE])
    }

    @Test fun directPickerCombinesFiltersAndSupportsAnAccessibilityEquipAction() {
        val f = R4AccountFixture(folder.root, garageMaster = true)
        val mythic = f.items.first { it.slot == ArsenalSlot.BODY && it.rarity == ArsenalRarity.MYTHIC }
        val effect = f.items.first { it.slot == ArsenalSlot.MUZZLE_EFFECT && it.rarity == ArsenalRarity.RARE }
        assertTrue(f.store.equip(0, ArsenalSlot.BODY, mythic.id))
        ui.setContent { TesselTheme { R4GarageScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) } }
        ui.onNodeWithTag("r4-slot-MUZZLE_EFFECT").performClick()
        ui.onNodeWithText("SELECT MUZZLE EFFECT").assertIsDisplayed()
        ui.onNodeWithTag("r4-picker-favorites").performClick()
        val rarity = ui.onNodeWithTag("r4-picker-rarity")
        rarity.assertTextEquals("Rarity").performClick().assertTextEquals("Rarity: Highest")
        rarity.performClick().assertTextEquals("Rarity: Lowest")
        rarity.performClick().assertTextEquals("Rarity: Shuffle")
        val grouping = ui.onNodeWithTag("r4-picker-affinity")
        grouping.performClick().assertTextEquals("Affinity: Grouped")
        rarity.assertTextEquals("Rarity: Shuffle")
        val candidate = ui.onNodeWithTag("r4-picker-item-${effect.id}")
        candidate.assertIsDisplayed()
        val action = candidate.fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        assertEquals("Equip ${effect.title}", action.label)
        ui.runOnIdle { assertTrue(action.action()) }
        ui.waitUntil(5_000) { f.store.state.value.presets[0][ArsenalSlot.MUZZLE_EFFECT] == effect.id }
        assertEquals(mythic.id, f.store.state.value.presets[0][ArsenalSlot.BODY])
        assertEquals(f.items[0].id, f.store.state.value.presets[0][ArsenalSlot.ENGINE])
    }

    @Test fun keyboardEquipAndEmptyBodyUseTheSameTransactionalCapacityRules() {
        val f = R4AccountFixture(folder.root, garageMaster = true)
        val mythic = f.items.first { it.slot == ArsenalSlot.BODY && it.rarity == ArsenalRarity.MYTHIC }
        val effect = f.items.first { it.slot == ArsenalSlot.MUZZLE_EFFECT }
        assertTrue(f.store.equip(0, ArsenalSlot.BODY, mythic.id))
        assertTrue(f.store.equip(0, ArsenalSlot.MUZZLE_EFFECT, effect.id))
        ui.setContent { TesselTheme { R4GarageScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) } }
        ui.onNodeWithTag("r4-slot-BODY").performClick()
        val ordinary = f.items.first { it.slot == ArsenalSlot.BODY && it.rarity == ArsenalRarity.COMMON }
        ui.onNodeWithTag("r4-picker-items").performScrollToKey(ordinary.id)
        val candidate = ui.onNodeWithTag("r4-picker-item-${ordinary.id}")
        candidate.performSemanticsAction(SemanticsActions.RequestFocus)
        candidate.performKeyInput {
            keyDown(Key.ShiftLeft)
            pressKey(Key.Enter)
            keyUp(Key.ShiftLeft)
        }
        ui.waitUntil(5_000) { f.store.state.value.presets[0][ArsenalSlot.BODY] == ordinary.id }
        assertNull(f.store.state.value.presets[0][ArsenalSlot.MUZZLE_EFFECT])
        assertTrue(effect.id in f.store.state.value.items)
        ui.onNodeWithTag("r4-slot-BODY").performClick()
        ui.onNodeWithText("Leave slot empty").performClick()
        ui.waitUntil(5_000) { f.store.state.value.presets[0][ArsenalSlot.BODY] == null }
        ui.onNodeWithText("/ 6 equipped", substring = true).assertIsDisplayed()
    }

    @Test fun largeFontAlternativeOpensBodyFirstAndNavigatesToTheNextSlot() {
        val f = R4AccountFixture(folder.root, garageMaster = true)
        ui.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.8f)) {
                TesselTheme { R4GarageScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) }
            }
        }
        ui.onNodeWithTag("r4-accessible-slots").assertIsDisplayed().performClick()
        ui.onNodeWithText("Previous").assertIsNotEnabled()
        ui.onNodeWithText("Next").performClick()
        ui.onNodeWithText("Previous").performClick()
        ui.onNodeWithText("Open slot").performClick()
        ui.onNodeWithText("SELECT BODY").assertIsDisplayed()
    }

    @Test fun equipmentCategoryShowsChildrenButCannotEquipLockedSubtypes() {
        val f = R4AccountFixture(folder.root, garageMaster = true)
        val muzzle = f.items.first { it.slot == ArsenalSlot.MUZZLE_EFFECT }
        ui.setContent {
            TesselTheme { R4EquipmentScreen(f.store, f.wallet.state.value, TankEvolution.BASIC, {}) }
        }
        ui.onNodeWithTag("workshop-type-BARREL").performClick().assertIsSelected()
        ui.onNodeWithTag("r4-equipment-rarity").performClick()
        ui.onNodeWithTag("r4-equipment-items").performScrollToKey(muzzle.id)
        ui.onNodeWithTag("r4-owned-${muzzle.id}").performClick()
        ui.onNodeWithText(muzzle.combinedModifiers().first().label()).assertExists()
        ui.onNodeWithTag("r4-equip").assertIsNotEnabled()
        ui.onNodeWithText("Unlock this slot with a higher-rarity body.").assertExists()
    }
}
