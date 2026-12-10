package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.GarageCatalog
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.game.ArsenalGearMounts
import dev.david.tessel.platform.game.ArsenalPreviewCycle
import dev.david.tessel.platform.game.FinishArt
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.store.EffectsQuality
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.delay

@Composable
internal fun R4TankPreview(
    frame: TankEvolution,
    loadout: ArsenalLoadout,
    modifier: Modifier = Modifier,
    character: CharacterDef = CharacterDef.BALANCED,
    look: TankLook = TankLook(),
    ledger: Ledger? = null,
    animated: Boolean = true,
    effectsQuality: EffectsQuality = EffectsQuality.MEDIUM,
) {
    val art = remember { TankArt() }
    val effects = remember { ArsenalGearArt() }
    val finishArt = remember { FinishArt() }
    val gear = remember(loadout) { ArsenalGearAppearance.of(loadout) }
    val finishes = remember(ledger) {
        ledger?.campaign?.let { book -> IntArray(FinishSlot.entries.size) { book.selected(it) } }
    }
    val hasCharm = (finishes?.get(FinishSlot.CHARM.ordinal) ?: -1) >= 0
    val aim = ArsenalGearMounts.PREVIEW_AIM
    val bounds = remember(frame, hasCharm, gear) { gear.previewBounds(frame, hasCharm) }
    val mounts = remember(frame, look, character, gear) {
        ArsenalGearMounts.hull(frame, GarageCatalog.hull(look, character), gear.body?.shape)
    }
    val canAnimate = animated && effectsQuality != EffectsQuality.LOW && gear.hasPreviewMotion(frame)
    val motion = remember(frame, gear, canAnimate) { mutableFloatStateOf(-1f) }
    if (canAnimate) {
        LaunchedEffect(motion) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { motion.floatValue = ArsenalPreviewCycle.phase(it - start) }
                delay(ArsenalPreviewCycle.FRAME_INTERVAL_MILLIS)
            }
        }
    }
    val palette = Theme.colors
    val ink = palette.ink.toArgb()
    val ground = palette.ground.toArgb()
    val body = if (palette.dark) mix(ink, ground, .16f) else ink
    val facet = if (palette.dark) ink else mix(ink, ground, .32f)
    Canvas(modifier.clipToBounds().semantics { contentDescription = frame.label }) {
        val pose = bounds.fit(size.width, size.height)
        if (pose.radius > 0f) {
            val canvas = drawContext.canvas.nativeCanvas
            val phase = motion.floatValue.takeIf { it >= 0f }
            effects.previewWake(canvas, gear, pose.x, pose.y, pose.radius, -45f, mounts, phase)
            art.draw(canvas, pose.x, pose.y, pose.radius, aim, -aim,
                character, look, body, facet, ground, evolution = frame, hullHeading = -45f, gear = gear,
                paintOverride=finishes?.let { Workshop.paint(it[FinishSlot.PAINT.ordinal]) },
                overlaySkin=(finishes?.get(FinishSlot.SKIN.ordinal) ?: -1)>=0)
            if (finishes != null) finishArt.body(canvas, finishes, pose.x, pose.y, pose.radius, -45f)
            effects.previewShot(canvas, gear, frame, pose.x, pose.y, pose.radius, aim, -aim, phase)
        }
    }
}

@Composable
internal fun R4GearIcon(item: ArsenalItem, modifier: Modifier = Modifier) {
    val art = remember { ArsenalGearArt() }
    Canvas(modifier) {
        art.drawIcon(drawContext.canvas.nativeCanvas, item, center.x, center.y, size.minDimension * .46f)
    }
}
