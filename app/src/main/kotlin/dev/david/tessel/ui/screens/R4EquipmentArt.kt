package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.EvolutionPreviewGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.game.ArsenalGearMounts
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun R4TankPreview(
    frame: TankEvolution,
    loadout: ArsenalLoadout,
    modifier: Modifier = Modifier,
    character: CharacterDef = CharacterDef.BALANCED,
    look: TankLook = TankLook(),
) {
    val art = remember { TankArt() }
    val gear = remember(loadout) { ArsenalGearAppearance.of(loadout) }
    val aim = ArsenalGearMounts.PREVIEW_AIM
    val bounds = remember(frame) {
        EvolutionPreviewGeometry.bounds(frame,
            aimX = aim, aimY = -aim, minimumHullExtent = ArsenalGearMounts.MAX_HULL_EXTENT)
    }
    val palette = Theme.colors
    val ink = palette.ink.toArgb()
    val ground = palette.ground.toArgb()
    val body = if (palette.dark) mix(ink, ground, .16f) else ink
    val facet = if (palette.dark) ink else mix(ink, ground, .32f)
    Canvas(modifier.clipToBounds().semantics { contentDescription = frame.label }) {
        val pose = bounds.fit(size.width, size.height)
        if (pose.radius > 0f) {
            art.draw(drawContext.canvas.nativeCanvas, pose.x, pose.y, pose.radius, aim, -aim,
                character, look, body, facet, ground, evolution = frame, hullHeading = -45f, gear = gear)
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
