package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.EvolutionPreviewGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.ui.theme.Theme

/** A centered, upright evolution portrait using the same physical mounts
 * and TankArt as live combat. Do not rotate or stretch individual barrels. */
@Composable
internal fun EvolutionTankPreview(character:CharacterDef,look:TankLook,frame:TankEvolution,modifier:Modifier=Modifier){
    val colors=Theme.colors
    val art=remember{TankArt()}
    val bounds=remember(frame){EvolutionPreviewGeometry.bounds(frame)}
    val body=if(colors.dark)mix(colors.ink.toArgb(),colors.ground.toArgb(),.16f) else colors.ink.toArgb()
    val facet=if(colors.dark)colors.ink.toArgb() else mix(colors.ink.toArgb(),colors.ground.toArgb(),.32f)
    val ground=colors.ground.toArgb()
    Canvas(modifier.clipToBounds().testTag("evolution-preview-${frame.ordinal}")
        .semantics{contentDescription="${frame.label}, ${TankWeaponGeometry.pattern(frame)}"}){
        val pose=bounds.fit(size.width,size.height)
        if(pose.radius>0f)art.draw(drawContext.canvas.nativeCanvas,pose.x,pose.y,pose.radius,
            pose.aimX,pose.aimY,character,look,body,facet,ground,evolution=frame)
    }
}
