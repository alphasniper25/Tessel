package dev.david.tessel.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.sim.CodexDemo
import dev.david.tessel.core.sim.Events
import dev.david.tessel.design.Palette
import dev.david.tessel.platform.game.Renderer
import dev.david.tessel.platform.game.Shards
import dev.david.tessel.platform.game.Viewport
import dev.david.tessel.platform.input.StickView
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.theme.*
import kotlinx.coroutines.delay

/** Only the currently opened tank runs a simulation, at 30 rendered frames per second.
 * The native game renderer draws into a reusable bitmap; there are no video assets. */
@Composable
fun CodexCombatPreview(frame:TankEvolution,modifier:Modifier=Modifier,enemyType:Int?=null,upgrade:Int?=null) {
    val c=Theme.colors
    val sim=remember(frame,enemyType,upgrade){CodexDemo(frame,enemyType,upgrade)}
    val renderer=remember(c.dark){Renderer(1f,if(c.dark)Palette.Dark else Palette.Light)}
    val viewport=remember { Viewport() }
    val shards=remember(sim){Shards(96)}
    val stick=remember{StickView()}
    val bitmap=remember { Bitmap.createBitmap(640,320,Bitmap.Config.ARGB_8888) }
    val native=remember(bitmap){android.graphics.Canvas(bitmap)}
    val img=remember(bitmap){bitmap.asImageBitmap()}
    var refresh by remember(frame){mutableIntStateOf(0)}
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var visible by remember{mutableStateOf(false)}
    var active by remember(lifecycle){mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,_->active=lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(sim,active,visible) {
        while(active&&visible) {
            delay(33L)
            if(sim.advance(2))shards.clear()
            val ev=sim.world.events
            for(i in 0 until ev.count) if(ev.kind[i]==Events.ENEMY_KILLED && ev.who[i] in 0 until Bestiary.size) {
                val type=ev.who[i];val def=Bestiary.of(type)
                shards.burst(def.shape,ev.x[i],ev.y[i],def.radius,ev.angle[i],ev.dx[i],ev.dy[i],renderer.bodyOf(type),renderer.facetOf(type))
            }
            shards.update(1f/30f)
            refresh++
        }
    }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(2f).clip(RoundedCornerShape(8.dp)).background(c.surface).onGloballyPositioned{val bounds=it.boundsInWindow();visible=bounds.width>1f&&bounds.height>1f}.testTag("combat-preview")) {
            // Observe the state inside the draw phase; the rest of the codex need not recompose.
            val tick=refresh
            if(tick>=0){
                val w=sim.world
                val p=w.players
                val e=w.enemies
                val ex=if(enemyType!=null && e.count>0)e.x[0] else p.x[0]+130f
                val ey=if(enemyType!=null && e.count>0)e.y[0] else p.y[0]
                viewport.preview(bitmap.width,bitmap.height,(p.x[0]+ex)/2,(p.y[0]+ey)/2,
                    maxOf(540f,kotlin.math.abs(ex-p.x[0])+160f,(kotlin.math.abs(ey-p.y[0])+130f)*2f))
                renderer.draw(native,w,1f,viewport,shards,stick,stick,0,preview=true)
                drawImage(img,dstSize=IntSize(size.width.toInt().coerceAtLeast(1),size.height.toInt().coerceAtLeast(1)))
            }
        }
        val caption by remember(sim){derivedStateOf{
            refresh
            val p=sim.world.players
            when{
                enemyType!=null->"Player HP ${p.hp[0]} / ${p.maxHp[0]}"+if(sim.lastDamage>0)"  ·  ${if(sim.projectileHit)"Shot" else "Hit"} −${sim.lastDamage} HP" else ""
                upgrade!=null->(if(sim.ranked)"Level 1" else "Base tank")+"  ·  HP ${p.hp[0]} / ${p.maxHp[0]}  ·  ${p.coins[0]} coins"
                else->"Combat preview · 8 s loop"
            }
        }}
        Text(caption,Type.caption,c.ink2,Modifier.padding(top=5.dp))
    }
}
