package dev.david.tessel

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.platform.game.PerkOffer
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.ui.screens.RunSkillTable
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

abstract class RunRewardsScreens {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    protected abstract val viewport: String

    @Test fun fourNativeEvolutionsCompareAndStayBasicIsSeparate() {
        val frames = listOf(TankEvolution.TWIN, TankEvolution.MACHINE, TankEvolution.SNIPER, TankEvolution.RAMMER)
        var choices by mutableStateOf(frames.mapIndexed { slot, evolution ->
            val id = TankEvolution.REWARD_BASE + evolution.ordinal
            PerkOffer(slot, evolution.label, evolution.detail, evolution, id = id)
        } + PerkOffer(4, "Stay Basic", TankEvolution.rewardDetail(TankEvolution.STAY_BASIC), id = TankEvolution.STAY_BASIC))
        var healsLeft by mutableStateOf(1)
        val picks = mutableListOf<Int>()
        ui.setContent { TesselTheme {
            RunSkillTable(shop(5, choices, healsLeft = healsLeft), { _, _ -> error("Unexpected skill") },
                heal = { healsLeft-- }, reward = { id -> picks += id; choices = emptyList() }, advance = {}, save = {})
        } }
        ui.onNodeWithText("Choose your class").assertIsDisplayed()
        ui.onNodeWithText("Base frame stats").assertIsDisplayed()
        for (frame in frames) ui.onNodeWithTag("evolution-preview-${frame.ordinal}").assertIsDisplayed()
        ui.onNodeWithText("Multibarrel · Parallel").assertIsDisplayed()
        ui.onNodeWithText("Long-range piercing shots; slow reload").assertIsDisplayed()
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).assertCountEquals(0)
        ui.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).assertCountEquals(0)
        ui.onNodeWithTag("stay-basic").assertIsEnabled()
        ui.onNodeWithText("Next stage").assertIsNotEnabled()
        capture("evolution-comparison")

        ui.onNodeWithTag("stay-basic").performClick()
        ui.runOnIdle { assertEquals(listOf(TankEvolution.STAY_BASIC), picks) }
        ui.onNodeWithText("Next stage").assertIsEnabled()
        ui.onNodeWithText("Heal +2 · Free").assertIsEnabled().performClick()
        ui.onNodeWithText("Heal used").assertIsNotEnabled()
        ui.onNodeWithText("LV 17 · 8 SP").assertIsDisplayed()
    }

    @Test fun perksExplainExactEffectsAndOnlyPendingChoiceCanRetry() {
        var choices by mutableStateOf(perks(Perks.THICK_SKIN, Perks.SIPHON, Perks.SECOND_LOOK))
        val requests = mutableListOf<Int>()
        ui.setContent { TesselTheme {
            RunSkillTable(shop(10, choices, coop = true, frame = TankEvolution.RAMMER), { _, _ -> },
                heal = {}, reward = { id -> requests += id }, advance = {}, save = {})
        } }
        ui.onNodeWithText("+2 max HP, immediately filled.").assertIsDisplayed()
        ui.onNodeWithText("+15 percentage points to Growth.").assertIsDisplayed()
        ui.onNodeWithText("Applies to coin shops only. SP costs stay the same.").assertIsDisplayed()
        capture("perk-effects")

        ui.onNodeWithTag("run-reward-${Perks.SIPHON}").performClick()
        ui.onNodeWithText("Waiting for confirmation").assertIsDisplayed()
        ui.onNodeWithText("Choice pending").assertIsNotEnabled()
        ui.onNodeWithTag("run-reward-${Perks.THICK_SKIN}").assertIsNotEnabled()
        ui.runOnIdle { assertEquals(listOf(Perks.SIPHON), requests) }
        capture("perk-pending")
        ui.mainClock.advanceTimeBy(1900)
        ui.onNodeWithText("Choice unconfirmed").assertIsDisplayed()
        ui.onNodeWithTag("run-reward-${Perks.SECOND_LOOK}").assertIsNotEnabled()
        ui.onNodeWithText("Retry choice").assertIsEnabled().performClick()
        ui.runOnIdle {
            assertEquals(listOf(Perks.SIPHON, Perks.SIPHON), requests)
            choices = emptyList()
        }
        ui.onNodeWithTag("run-reward-choices").assertDoesNotExist()
        ui.onNodeWithText("Ready").assertIsEnabled()
    }

    @Test fun finalFormShowsOnlyTheOfferedSpecialization() {
        val frame = TankEvolution.RANGER
        val choices = listOf(PerkOffer(0, frame.finalFormName, frame.finalFormDescription, id = Perks.FINAL_FORM))
        ui.setContent { TesselTheme {
            RunSkillTable(shop(45, choices, frame = frame), { _, _ -> },
                heal = {}, reward = {}, advance = {}, save = {})
        } }
        ui.onNodeWithText("Final form").assertIsDisplayed()
        ui.onNodeWithText(frame.finalFormName).assertIsDisplayed()
        ui.onNodeWithText("+22% damage · +12% projectile speed").assertIsDisplayed()
        ui.onNodeWithText("Unlock final form").assertIsEnabled()
        ui.onNodeWithTag("stay-basic").assertDoesNotExist()
        ui.onAllNodesWithText("Take perk").assertCountEquals(0)
        capture("single-final-form")
    }

    private fun perks(vararg ids: Int) = ids.mapIndexed { slot, id ->
        PerkOffer(slot, Perks.of(id).name, Perks.of(id).blurb, id = id)
    }

    private fun shop(
        stage: Int, choices: List<PerkOffer>, coop: Boolean = false, frame: TankEvolution = TankEvolution.BASIC,
        healsLeft: Int = 0,
    ) = ShopView(stage, 0, 7, 12, emptyList(), 0, healsLeft, healsLeft > 0, 0, false,
        coop = coop, perkOffers = choices, frame = frame, runLevel = 17, skillPoints = 8)

    private fun capture(name: String) {
        val dir = File(System.getProperty("shots.dir") ?: "docs", "run-rewards/$viewport")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use {
            check(ui.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w640dp-h360dp-land-night-240dpi")
class ScreenshotsR4RunRewardsCompact : RunRewardsScreens() {
    override val viewport = "compact"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w780dp-h360dp-land-night-240dpi")
class ScreenshotsR4RunRewardsWide : RunRewardsScreens() {
    override val viewport = "wide"
}
