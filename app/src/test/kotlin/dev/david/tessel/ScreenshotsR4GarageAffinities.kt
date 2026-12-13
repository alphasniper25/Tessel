package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.screens.R4GarageScreen
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w640dp-h320dp-land-night-240dpi")
class ScreenshotsR4GarageAffinities {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val frame = TankEvolution.BASIC

    @Test fun activeAffinityTotalsFitAndPickerShowsEachActualAffinity() {
        val mythic = ArsenalRarity.MYTHIC
        val engine = matching(1, ArsenalSlot.ENGINE, mythic, Upgrades.MAGNET)
        val tracks = matching(2, ArsenalSlot.TRACKS, mythic, Upgrades.MAGNET)
        val spare = matching(30, ArsenalSlot.ENGINE, ArsenalRarity.COMMON, Upgrades.WEALTH)
        val secondMagnet = matching(31, ArsenalSlot.ENGINE, ArsenalRarity.COMMON, Upgrades.MAGNET)
        val retired = (1L..200L).asSequence().map {
            ArsenalCatalog.generate(32, it, ArsenalSlot.BODY, mythic).copy(themedSkillAffinity = false)
        }.first { ArsenalUpgradeOpportunities.affinityFor(it, frame) == Upgrades.DAMAGE_RESISTANCE }
        val used = mutableSetOf(Upgrades.MAGNET, Upgrades.WEALTH)
        val slots = ArsenalSlot.available(mythic).filter { it !in setOf(ArsenalSlot.ENGINE, ArsenalSlot.TRACKS) }
        val equipped = listOf(engine, tracks) + slots.mapIndexed { index, slot ->
            val id = index + 3L
            val candidates = (1L..128L).asSequence().map { ArsenalCatalog.generate(id, it, slot, mythic) }
            val item = candidates.firstOrNull { ArsenalUpgradeOpportunities.affinityFor(it, frame) !in used }
                ?: candidates.first { ArsenalUpgradeOpportunities.affinityFor(it, frame) !in setOf(Upgrades.MAGNET, Upgrades.WEALTH) }
            used += ArsenalUpgradeOpportunities.affinityFor(item, frame)
            item
        }
        val seed = ArsenalInventory()
        val store = ArsenalStore(seed.copy(
            items = (equipped + spare + secondMagnet + retired).associateBy { it.id },
            presets = listOf(seed.presets[0].copy(slots = equipped.associate { it.slot to it.id })) + seed.presets.drop(1),
            nextId = 33L,
        ))
        ui.setContent { TesselTheme { R4GarageScreen(store, Ledger(), frame, {}) } }
        ui.onNodeWithTag("r4-garage-stats").assertIsDisplayed()
        ui.onNodeWithText("Tank Affinities").performClick().assertIsSelected()
        val panel = ui.onNodeWithTag("r4-garage-affinities").assertIsDisplayed().getUnclippedBoundsInRoot()
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).assertCountEquals(0)
        val expected = equipped.filter {
            Upgrades.offeredForXp(ArsenalUpgradeOpportunities.affinityFor(it, frame))
        }.groupBy { Upgrades.xpName(ArsenalUpgradeOpportunities.affinityFor(it, frame), frame) }
        assertTrue(expected.size >= 8)
        for ((name, items) in expected) {
            val label = ui.onNodeWithText("$name +${items.sumOf { it.rarity.id + 1 }}").assertIsDisplayed()
            val bounds = label.getUnclippedBoundsInRoot()
            assertTrue("$name fits the affinity panel", bounds.top >= panel.top && bounds.bottom <= panel.bottom)
        }
        ui.onNodeWithText("Magnet +12").assertIsDisplayed()
        ui.onNodeWithText("Growth +1").assertDoesNotExist()
        save("totals-full-loadout", nativeRoot())

        ui.runOnIdle {
            assertTrue(store.configureForgeTestItem(tracks.id, 0, broken = true))
            assertTrue(store.equip(0, ArsenalSlot.BODY, retired.id))
        }
        ui.onNodeWithText("Magnet +6").assertIsDisplayed()
        ui.onNodeWithText("Magnet +12").assertDoesNotExist()
        ui.onNodeWithText("Damage Resistance +6").assertDoesNotExist()
        ui.onNodeWithText("Tank Stats").performClick().assertIsSelected()
        ui.onNodeWithTag("r4-garage-stats").assertIsDisplayed()
        val background = nativeRoot()
        ui.onNodeWithTag("r4-slot-ENGINE").performClick()
        ui.onNodeWithTag("r4-picker-affinity").performClick().assertTextEquals("Affinity: Grouped")
        ui.onNodeWithTag("r4-picker-item-${engine.id}").assertTextContains("Skill Affinity: Magnet +6")
        ui.onNodeWithTag("r4-picker-item-${secondMagnet.id}").assertTextContains("Skill Affinity: Magnet +1")
        ui.onNodeWithTag("r4-picker-item-${spare.id}").assertTextContains("Skill Affinity: Growth +1")
        val dialog = ui.runOnIdle {
            val window = checkNotNull(ShadowDialog.getLatestDialog()?.window)
            val decor = window.decorView
            checkNotNull(background.copy(Bitmap.Config.ARGB_8888, true)).apply {
                val target = Canvas(this)
                target.drawARGB((window.attributes.dimAmount * 255).toInt(), 0, 0, 0)
                target.translate((width - decor.width) / 2f, (height - decor.height) / 2f)
                decor.draw(target)
            }
        }
        save("picker-grouped-affinities", dialog)
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnIdle { assertTrue(store.selectPreset(1)) }
        ui.onNodeWithText("Tank Affinities").performClick().assertIsSelected()
        ui.onNodeWithText("Equip gear to add skill ranks.").assertIsDisplayed()
        save("totals-empty-loadout", nativeRoot())
    }

    private fun matching(id: Long, slot: ArsenalSlot, rarity: ArsenalRarity, affinity: Int) =
        (1L..200L).asSequence().map { ArsenalCatalog.generate(id, it, slot, rarity) }
            .first { ArsenalUpgradeOpportunities.affinityFor(it, frame) == affinity }

    private fun nativeRoot(): Bitmap {
        ui.mainClock.advanceTimeBy(600)
        return ui.onRoot().captureToImage().asAndroidBitmap()
    }

    private fun save(name: String, bitmap: Bitmap) {
        val directory = File(System.getProperty("shots.dir") ?: "docs", "garage-affinities/compact").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
