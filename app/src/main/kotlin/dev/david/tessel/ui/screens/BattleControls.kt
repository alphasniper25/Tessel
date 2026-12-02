package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.platform.game.GameSurfaceView
import dev.david.tessel.platform.store.*
import dev.david.tessel.ui.components.PauseButton
import dev.david.tessel.ui.theme.*

private val commands=listOf("Assault","Focus","Guard")

/** Positions occupy a fraction of the available travel, keeping the whole button on screen at every size. */
@Composable
private fun BoxWithConstraintsScope.PlacedButton(
    button:BattleButton, layout:Map<BattleButton,ButtonPlacement>,
    drag:((Float,Float)->Unit)?=null, content:@Composable ()->Unit
){
    val p=layout[button] ?: button.default
    val diameter=minOf(maxWidth,maxHeight,(52f*p.scale).dp)
    val travelX=maxWidth-diameter
    val travelY=maxHeight-diameter
    val density=LocalDensity.current
    val currentDrag by rememberUpdatedState(drag)
    val input=if(drag==null)Modifier else Modifier.pointerInput(button,travelX,travelY,density){
        detectDragGestures { event, delta ->
            event.consume()
            currentDrag?.invoke(delta.x/travelX.toPx().coerceAtLeast(1f),delta.y/travelY.toPx().coerceAtLeast(1f))
        }
    }
    Box(Modifier.offset(x=travelX*p.x,y=travelY*p.y).size(diameter).then(input),contentAlignment=Alignment.Center){content()}
}

@Composable
private fun RoundAction(label:String, action:()->Unit,selected:Boolean=false){
    val c=Theme.colors
    Box(Modifier.fillMaxSize().clip(CircleShape).background(c.ground.copy(alpha=.78f))
        .border(if(selected)2.dp else 1.dp,if(selected)c.coin else c.accent,CircleShape).clickable(onClick=action).padding(3.dp),
        contentAlignment=Alignment.Center){FitText(label,13f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)}
}

@Composable
internal fun BattleControls(layout:Map<BattleButton,ButtonPlacement>,frame:TankEvolution,tech:GameSurfaceView.TechniqueView,
    showActions:Boolean,pause:()->Unit,ability:()->Unit,tank:()->Unit,drone:(Int)->Unit){
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(4.dp)){
        PlacedButton(BattleButton.PAUSE,layout){PauseButton(pause,Modifier.fillMaxSize())}
        if(showActions && tech.rank>0)PlacedButton(BattleButton.ABILITY,layout){
            TechniqueControl(frame,tech.active,tech.cooldown,tech.choice,Modifier.fillMaxSize(),ability)
        }
        if(showActions && tech.hasMode)PlacedButton(BattleButton.TANK,layout){
            RoundAction(if(tech.alternate)Techniques.of(frame).mode.title else "Standard",tank,tech.alternate)
        }
        if(showActions && frame.drones && tech.droneModes!=Techniques.ASSAULT)PlacedButton(BattleButton.DRONES,layout){
            RoundAction(commands[tech.droneMode],{
                val next=(1..3).map{(tech.droneMode+it)%3}.first{Techniques.allowedMode(tech.droneModes,it)==it}
                drone(next)
            })
        }
    }
}

@Composable
internal fun BattleLayoutEditor(initial:Map<BattleButton,ButtonPlacement>,save:(Map<BattleButton,ButtonPlacement>)->Unit,close:()->Unit){
    val c=Theme.colors
    var layout by remember { mutableStateOf(initial) }
    var selected by remember { mutableStateOf(BattleButton.ABILITY) }
    val p=layout[selected] ?: selected.default
    BackHandler(onBack=close)
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp),
        verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SmallButton("Cancel",close)
            FitText("Battle layout",18f,c.ink,Modifier.weight(1f),true)
            SmallButton("Reset",{layout=emptyMap()})
            SmallButton("Save",{save(layout)},active=true)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).depotPanel().padding(4.dp)){
            for(button in BattleButton.entries)PlacedButton(button,layout,{dx,dy->
                selected=button
                val current=layout[button] ?: button.default
                layout=layout+(button to current.copy(x=(current.x+dx).coerceIn(0f,1f),y=(current.y+dy).coerceIn(0f,1f)))
            }){RoundAction(button.title,{selected=button},selected==button)}
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            FitText("Drag to move · ${selected.title} ${(p.scale*100).toInt()}%",14f,c.ink,Modifier.weight(1f),true)
            SmallButton("Smaller",{layout=layout+(selected to p.copy(scale=(p.scale-.1f).coerceAtLeast(ButtonPlacement.MIN_SCALE)))},enabled=p.scale>ButtonPlacement.MIN_SCALE)
            SmallButton("Larger",{layout=layout+(selected to p.copy(scale=(p.scale+.1f).coerceAtMost(ButtonPlacement.MAX_SCALE)))},enabled=p.scale<ButtonPlacement.MAX_SCALE)
        }
    }
}
