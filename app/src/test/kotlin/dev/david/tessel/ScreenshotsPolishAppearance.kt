package dev.david.tessel

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.HullVisual
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalPalette
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.design.MenuTheme
import dev.david.tessel.design.Palette
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.game.ArsenalGearMounts
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.store.SettingsStore
import dev.david.tessel.platform.update.Updater
import dev.david.tessel.ui.screens.SettingsScreen
import dev.david.tessel.ui.theme.TesselTheme
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w740dp-h320dp-land-night-240dpi")
class ScreenshotsPolishAppearance {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val output = File(System.getProperty("shots.dir") ?: "docs", "polish-appearance")
    private val art = TankArt()
    private val backing = Palette.Dark.ground

    @Test fun compactSettingsSelectEveryTheme() {
        val store = showSettings("compact-theme-test")
        for (theme in MenuTheme.entries) {
            ui.onNodeWithTag(tag(theme)).performScrollTo().assertIsDisplayed().performClick()
            ui.onNodeWithTag(tag(theme)).assertIsSelected()
            assertEquals(theme, SettingsStore(ui.activity, "compact-theme-test").settings.value.menuTheme)
            save(ui.onRoot().captureToImage().asAndroidBitmap(), "compact-${theme.name.lowercase()}")
        }
        assertEquals(MenuTheme.NEON_CYAN, store.settings.value.menuTheme)
    }

    @Test
    @Config(qualifiers = "w1000dp-h500dp-land-night-240dpi")
    fun wideSettings() {
        showSettings("wide-theme-test")
        ui.onNodeWithTag(tag(MenuTheme.SPECTRUM)).performClick()
        ui.onNodeWithTag(tag(MenuTheme.SPECTRUM)).assertIsSelected()
        save(ui.onRoot().captureToImage().asAndroidBitmap(), "wide-spectrum")
    }

    @Test fun rearVentsStayInsideEveryHullAndRotateInPairs() {
        val side = 163
        val bare = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val fitted = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val barePixels = IntArray(side * side)
        val fittedPixels = IntArray(side * side)
        val pivot = 81.5f
        val radius = 30f
        val vents = ArsenalItem(70L, ArsenalArchetype.SPOKED_VENTS, ArsenalRarity.COMMON, 3,
            paletteId = ArsenalPalette.CYAN.id)
        for (id in 1L..6L) {
            val body = ArsenalItem(id, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC,
                ArsenalRarity.MYTHIC.rollRange.first, paletteId = ArsenalPalette.RED.id)
            val unadorned = ArsenalGearAppearance.of(ArsenalLoadout(listOf(body)))
            val adorned = ArsenalGearAppearance.of(ArsenalLoadout(listOf(body, vents)))
            for (frame in TankEvolution.entries) {
                val mounts = ArsenalGearMounts.hull(frame, HullVisual.CIRCLE, adorned.body?.shape)
                for (heading in listOf(0f, -45f, 129f)) {
                    fun render(target: Bitmap, gear: ArsenalGearAppearance) {
                        target.eraseColor(Color.TRANSPARENT)
                        drawTank(Canvas(target), frame, gear, pivot, pivot, radius, heading)
                    }
                    render(bare, unadorned)
                    render(fitted, adorned)
                    bare.getPixels(barePixels, 0, side, 0, 0, side, side)
                    fitted.getPixels(fittedPixels, 0, side, 0, 0, side, side)
                    val key = "${frame.label}, ${adorned.body?.shape}, $heading degrees"
                    assertTrue(key, fittedPixels.indices.all { i ->
                        barePixels[i] == fittedPixels[i] || barePixels[i] ushr 24 >= 240
                    })
                    val a = Math.toRadians(heading.toDouble())
                    val vx = mounts.engineX + .11f
                    for (vent in listOf(-1f, 1f)) {
                        val vy = vent * .272f * mounts.engineScale
                        val dx = (pivot + radius * (cos(a) * vx - sin(a) * vy)).toInt()
                        val dy = (pivot + radius * (sin(a) * vx + cos(a) * vy)).toInt()
                        assertTrue(key, (-2..2).any { row -> (-2..2).any { col ->
                            val index = (dy + row) * side + dx + col
                            barePixels[index] != fittedPixels[index]
                        } })
                    }
                }
            }
        }
        bare.recycle()
        fitted.recycle()

        val gallery = Bitmap.createBitmap(900, 301, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(gallery).apply { drawColor(backing) }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.Dark.ink; textSize = 14f }
        val icon = ArsenalGearArt()
        for (index in 0..5) {
            val body = ArsenalItem(index + 1L, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.MYTHIC,
                ArsenalRarity.MYTHIC.rollRange.first)
            val gear = ArsenalGearAppearance.of(ArsenalLoadout(listOf(body, vents)))
            val x = 75f + index * 150f
            drawTank(canvas, TankEvolution.BASIC, gear, x, 96f, 42f, -45f)
            canvas.drawText(checkNotNull(gear.body).shape.name.lowercase().replaceFirstChar(Char::uppercase),
                x - 34f, 162f, label)
        }
        for (palette in ArsenalPalette.entries) {
            val x = 40f + palette.id * 74f
            val item = ArsenalItem(100L + palette.id, ArsenalArchetype.RALLY_TRACKS, ArsenalRarity.COMMON, 3,
                paletteId = palette.id)
            icon.drawIcon(canvas, item, x, 228f, 24f)
            canvas.drawText(palette.name.lowercase(), x - 19f, 277f, label)
        }
        save(gallery, "rear-vents-and-equipment-swatches")
        gallery.recycle()
    }

    private fun drawTank(
        canvas: Canvas, frame: TankEvolution, gear: ArsenalGearAppearance, x: Float,
        y: Float, radius: Float, heading: Float,
    ) {
        val angle = Math.toRadians(heading.toDouble())
        art.draw(canvas, x, y, radius, cos(angle).toFloat(), sin(angle).toFloat(), CharacterDef.BALANCED,
            TankLook(), mix(Palette.Dark.ink, backing, .16f), Palette.Dark.ink, backing,
            evolution = frame, hullHeading = heading, gear = gear)
    }

    private fun showSettings(name: String): SettingsStore {
        val store = SettingsStore(ui.activity, name)
        val updater = Updater(ui.activity.application)
        ui.setContent {
            val settings by store.settings.collectAsState()
            TesselTheme(settings.menuTheme) {
                SettingsScreen(settings, updater, false, store::update, {}, fromProfile = true, updateWhenIdle = false)
            }
        }
        return store
    }

    private fun tag(theme: MenuTheme) = "menu-theme-${theme.name.lowercase()}"

    private fun save(bitmap: Bitmap, name: String) {
        output.mkdirs()
        File(output, "$name.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
