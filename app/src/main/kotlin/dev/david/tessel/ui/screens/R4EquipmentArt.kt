package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.EvolutionPreviewGeometry
import dev.david.tessel.core.content.FinishSlot
import dev.david.tessel.core.content.GarageCatalog
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.sim.PlayerState
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.design.mix
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.ArsenalGearArt
import dev.david.tessel.platform.game.ArsenalGearMounts
import dev.david.tessel.platform.game.ArsenalPreviewCycle
import dev.david.tessel.platform.game.FinishArt
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.platform.game.TankCombatPreview
import dev.david.tessel.platform.game.ShinyBudget
import dev.david.tessel.platform.store.EffectsQuality
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

internal class ShinyPreview(val quality:EffectsQuality,val clock:androidx.compose.runtime.LongState) {
    private val budget = ShinyBudget()
    private var frame = Long.MIN_VALUE
    fun frameBudget(): ShinyBudget {
        val now = clock.longValue
        if (now != frame) {
            frame = now
            budget.reset(quality,true)
        }
        return budget
    }
}
internal val LocalShinyPreview = androidx.compose.runtime.staticCompositionLocalOf<ShinyPreview?> { null }

@Composable
internal fun ShinyPreviewEnvironment(enabled:Boolean,quality:EffectsQuality,content:@Composable ()->Unit){
    val clock=remember{mutableLongStateOf(0L)}
    val active=enabled && quality!=EffectsQuality.LOW
    if(active)LaunchedEffect(clock){
        val start=withFrameMillis{it}
        while(true){
            withFrameMillis{clock.longValue=(it-start)*60L/1000L}
            delay(ArsenalPreviewCycle.FRAME_INTERVAL_MILLIS)
        }
    }
    val preview=remember(active,quality,clock){if(active)ShinyPreview(quality,clock) else null}
    androidx.compose.runtime.CompositionLocalProvider(LocalShinyPreview provides preview,content=content)
}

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
    combatPreview: Boolean = false,
    thumbnail: Boolean = false,
    runFinishes: List<Int> = emptyList(),
    accessibilityLabel: String = frame.label,
) {
    val art = remember { TankArt() }
    val effects = remember { ArsenalGearArt() }
    val finishArt = remember { FinishArt() }
    val gear = remember(loadout) { ArsenalGearAppearance.of(loadout) }
    val shinyPreview=LocalShinyPreview.current
    val finishes = remember(ledger, runFinishes) {
        runFinishes.takeIf { it.isNotEmpty() }?.toIntArray()
            ?: ledger?.campaign?.let { book -> IntArray(FinishSlot.entries.size) { book.selected(it) } }
    }
    val hasCharm = (finishes?.get(FinishSlot.CHARM.ordinal) ?: -1) >= 0
    val aim = ArsenalGearMounts.PREVIEW_AIM
    val combat = remember(frame, loadout, combatPreview) {
        if (combatPreview || frame.melee) {
            val pilot = PlayerState()
            pilot.reset(1, 0)
            pilot.evolution[0] = frame
            pilot.applySoloArsenal(loadout, newRun = false)
            TankCombatPreview(frame, pilot.bulletRadius(0), pilot.droneRadius(0), pilot.fireRate(0))
        } else null
    }
    val bounds = remember(frame, hasCharm, gear, combat, thumbnail) {
        if (thumbnail) EvolutionPreviewGeometry.bounds(frame, aimX = aim, aimY = -aim,
            minimumHullExtent = ArsenalGearMounts.MAX_HULL_EXTENT)
        else combat?.bounds(gear, hasCharm) ?: gear.previewBounds(frame, hasCharm)
    }
    val mounts = remember(frame, look, character, gear) {
        ArsenalGearMounts.hull(frame, GarageCatalog.hull(look, character), gear.body?.shape)
    }
    val canAnimate = !thumbnail && animated && effectsQuality != EffectsQuality.LOW && (combat != null || gear.hasPreviewMotion(frame))
    val motion = remember(frame, gear, canAnimate) { mutableLongStateOf(-1L) }
    if (canAnimate) {
        LaunchedEffect(motion) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { motion.longValue = it - start }
                delay(ArsenalPreviewCycle.FRAME_INTERVAL_MILLIS)
            }
        }
    }
    val palette = Theme.colors
    val ink = palette.ink.toArgb()
    val ground = palette.ground.toArgb()
    val body = if (palette.dark) mix(ink, ground, .16f) else ink
    val facet = if (palette.dark) ink else mix(ink, ground, .32f)
    Canvas(modifier.clipToBounds().then(if (thumbnail) Modifier else Modifier.semantics { contentDescription = accessibilityLabel })) {
        val pose = bounds.fit(size.width, size.height)
        if (pose.radius > 0f) {
            val canvas = drawContext.canvas.nativeCanvas
            val elapsed = motion.longValue.takeIf { it >= 0L }
            val phase = elapsed?.let(ArsenalPreviewCycle::phase)
            val offset = (combat?.hullOffset(elapsed) ?: 0f) * pose.radius * aim
            val x = pose.x + offset
            val y = pose.y - offset
            val turn = combat?.weaponTurn(elapsed) ?: 0f
            val aimX = aim * (cos(turn) + sin(turn))
            val aimY = aim * (sin(turn) - cos(turn))
            if (!thumbnail) effects.previewWake(canvas, gear, x, y, pose.radius, -45f, mounts, phase)
            art.draw(canvas, x, y, pose.radius, aimX, aimY,
                character, look, body, facet, ground, evolution = frame, hullHeading = -45f, gear = gear,
                projectileRadius = combat?.projectileRadius ?: TankWeaponGeometry.baseRadius(frame),
                paintOverride=finishes?.let { Workshop.paint(it[FinishSlot.PAINT.ordinal]) },
                overlaySkin=(finishes?.get(FinishSlot.SKIN.ordinal) ?: -1)>=0,
                ramHeadRadius = if (frame.melee) combat?.projectileRadius ?: gear.ramRadius(frame) else 0f)
            if (finishes != null) finishArt.body(canvas, finishes, x, y, pose.radius, -45f)
            if (combat != null) combat.draw(canvas, gear, x, y, pose.radius, aimX, aimY, body, facet, elapsed)
            else if (!thumbnail) effects.previewShot(canvas, gear, frame, x, y, pose.radius, aim, -aim, phase)
            if(!thumbnail && animated && effectsQuality!=EffectsQuality.LOW && shinyPreview!=null && gear.shinyItems.isNotEmpty()){
                effects.drawShiny(canvas,gear,x,y,pose.radius,-45f,shinyPreview.clock.longValue,shinyPreview.frameBudget())
            }
        }
    }
}

@Composable
internal fun R4GearIcon(item: ArsenalItem, modifier: Modifier = Modifier) {
    val art = remember { ArsenalGearArt() }
    val shiny = item.shiny
    val preview = LocalShinyPreview.current
    Canvas(modifier.then(if(shiny==null)Modifier else Modifier.semantics {
        stateDescription = "Shiny · ${shiny.title}"
    })) {
        val effects=preview.takeIf{shiny!=null}
        art.drawIcon(drawContext.canvas.nativeCanvas,item,center.x,center.y,size.minDimension*.46f,
            shinyTime=effects?.clock?.longValue ?: 0L,shinyBudget=effects?.frameBudget())
    }
}
