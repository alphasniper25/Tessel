package dev.david.tessel.ui.screens

import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.WorkshopPortrait
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*

@Composable
fun TankPreview(character: CharacterDef, look: TankLook, modifier: Modifier = Modifier, evolution: TankEvolution = TankEvolution.BASIC, projectileRadius:Float=TankWeaponGeometry.baseRadius(evolution),paintOverride:Int?=null,overlaySkin:Boolean=false, finishes:IntArray?=null) {
    val colors = Theme.colors
    val art = remember { TankArt() }
    val finishArt = remember { dev.david.tessel.platform.game.FinishArt() }
    val bounds = remember(evolution,projectileRadius) { EvolutionPreviewGeometry.bounds(evolution,projectileRadius) }
    Canvas(modifier.clipToBounds()) {
        val pose = bounds.fit(size.width,size.height)
        if (pose.radius <= 0f) return@Canvas
        val radius = if ((finishes?.get(FinishSlot.CHARM.ordinal) ?: -1)>=0) pose.radius*.80f else pose.radius
        art.draw(drawContext.canvas.nativeCanvas, pose.x, pose.y, radius, pose.aimX, pose.aimY, character, look,
            if (colors.dark) dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .16f) else colors.ink.toArgb(),
            if (colors.dark) colors.ink.toArgb() else dev.david.tessel.design.mix(colors.ink.toArgb(), colors.ground.toArgb(), .32f), colors.ground.toArgb(), evolution=evolution,projectileRadius=projectileRadius,paintOverride=paintOverride,overlaySkin=overlaySkin)
        if (finishes!=null) finishArt.body(drawContext.canvas.nativeCanvas,finishes,pose.x,pose.y,radius,-90f)
    }
}

@Composable
internal fun WorkshopPreview(settings:Settings,ledger:Ledger,id:Int?,modifier:Modifier,animated:Boolean=true){
    val legacy=id?.let{GarageCatalog.items.getOrNull(it)}
    val look=if(legacy!=null)settings.tankLook.equip(legacy.id,ledger.cosmeticOwned or (1 shl legacy.id)) else settings.tankLook
    val portrait = remember { WorkshopPortrait() }
    val colors = Theme.colors
    val body = if (colors.dark) dev.david.tessel.design.mix(colors.ink.toArgb(),colors.ground.toArgb(),.16f) else colors.ink.toArgb()
    val facet = if (colors.dark) colors.ink.toArgb() else dev.david.tessel.design.mix(colors.ink.toArgb(),colors.ground.toArgb(),.32f)
    val ground = colors.ground.toArgb()
    val finishes = remember(id,ledger) {
        IntArray(FinishSlot.entries.size) { slot ->
            if (id == null) ledger.campaign.selected(slot)
            else Workshop.item(id)?.takeIf { it.slot.ordinal == slot }?.let { it.id-Workshop.FIRST } ?: -1
        }
    }
    val canAnimate = animated && settings.effectsQuality != dev.david.tessel.platform.store.EffectsQuality.LOW &&
        (FinishSlot.TRAIL.ordinal..FinishSlot.DRONE.ordinal).any { finishes[it] >= 0 }
    val phase = remember(finishes,canAnimate) { mutableFloatStateOf(WorkshopPortrait.samplePhase(finishes)) }
    LaunchedEffect(finishes,canAnimate) {
        if (canAnimate) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { phase.floatValue = ((it-start) % 1600L) / 1600f }
                kotlinx.coroutines.delay(32)
            }
        }
    }
    Canvas(modifier.clipToBounds()) {
        portrait.draw(drawContext.canvas.nativeCanvas,size.width,size.height,settings.tankClass,look,
            finishes,body,facet,ground,phase.floatValue)
    }
}
