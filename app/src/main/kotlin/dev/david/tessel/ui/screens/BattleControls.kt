package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import dev.david.tessel.ui.theme.*

private class BentButton(val angle:Int):Shape {
    override fun createOutline(size:Size,layoutDirection:LayoutDirection,density:Density):Outline{
        val s=minOf(size.width,size.height)
        val curve=android.graphics.Path().apply{
            moveTo(.19f*s,.38f*s)
            quadTo(.50f*s,.87f*s,.81f*s,.38f*s)
        }
        val outline=android.graphics.Path()
        android.graphics.Paint().apply{
            style=android.graphics.Paint.Style.STROKE
            strokeWidth=.36f*s
            strokeCap=android.graphics.Paint.Cap.ROUND
        }.getFillPath(curve,outline)
        outline.transform(android.graphics.Matrix().apply{setRotate(angle*45f,s/2,s/2)})
        return Outline.Generic(outline.asComposePath())
    }
}
@Composable private fun ButtonPlacement.outline():Shape=remember(form,angle){
    when(form){
        ButtonForm.CIRCLE -> CircleShape
        ButtonForm.RECTANGLE -> RoundedCornerShape(8)
        ButtonForm.PILL -> RoundedCornerShape(50)
        ButtonForm.BENT -> BentButton(angle)
    }
}
/** Keep the caption upright inside the actual stroke at every rotation. */
@Composable
internal fun BattleActionLabel(text: String, compact: String, shape: Shape, color: Color,
    glyph: (@Composable (Modifier) -> Unit)? = null,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val bend = shape as? BentButton
        val radius = minOf(maxWidth, maxHeight)
        val radians = (bend?.angle ?: 0) * (Math.PI / 4)
        val anchor = if (bend == null) Modifier else Modifier.absoluteOffset(
            x = radius * (-.125f * sin(radians).toFloat()),
            y = radius * (.125f * cos(radians).toFloat())
        )
        val width = if (bend != null) radius * .28f else maxWidth * .84f
        val height = if (bend != null) radius * .24f else maxHeight * .74f
        Box(anchor.size(width, height), contentAlignment = Alignment.Center) {
            if (glyph != null) glyph(Modifier.size(minOf(width, height) * .85f)) else BasicText(
                text = if (bend == null) text else compact,
                modifier = Modifier.fillMaxWidth(),
                style = Type.headline.copy(color = color, textAlign = TextAlign.Center,
                    lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
                autoSize = TextAutoSize.StepBased(minFontSize = 5.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
                maxLines = if (bend == null && text.contains(' ')) 2 else 1
            )
        }
    }
}


/** Positions occupy a fraction of the available travel, keeping the whole button on screen at every size. */
@Composable
private fun BoxWithConstraintsScope.PlacedButton(
    button:BattleButton, layout:Map<BattleButton,ButtonPlacement>,
    factor:Float=1f, drag:((Float,Float)->Unit)?=null, content:@Composable (Shape)->Unit
){
    val p=layout[button] ?: button.default
    val unit=(52f*p.scale*factor).dp
    val wide=p.form==ButtonForm.RECTANGLE || p.form==ButtonForm.PILL
    val width=minOf(maxWidth,if(wide)unit*1.65f else if(p.form==ButtonForm.BENT)unit*1.4f else unit)
    val height=minOf(maxHeight,if(p.form==ButtonForm.BENT)width else if(wide)unit*.86f else unit)
    val shape=p.outline()
    val travelX=maxWidth-width
    val travelY=maxHeight-height
    val density=LocalDensity.current
    val currentDrag by rememberUpdatedState(drag)
    val input=if(drag==null)Modifier else Modifier.pointerInput(button,travelX,travelY,density){
        detectDragGestures { event, delta ->
            event.consume()
            currentDrag?.invoke(delta.x/travelX.toPx().coerceAtLeast(1f),delta.y/travelY.toPx().coerceAtLeast(1f))
        }
    }
    Box(Modifier.offset(x=travelX*p.x,y=travelY*p.y).size(width,height).clip(shape).then(input),contentAlignment=Alignment.Center){content(shape)}
}

/** Paint the pause bars in the same proportions in the live HUD and the layout preview. */
@Composable
private fun PauseGlyph(shape:Shape,color:Color) {
    Canvas(Modifier.fillMaxSize()) {
        val span=size.minDimension
        val bend=shape as? BentButton
        val angle=(bend?.angle ?: 0)*Math.PI/4
        val offset=if(bend==null) 0f else span*.125f
        val cx=center.x-offset*sin(angle).toFloat()
        val cy=center.y+offset*cos(angle).toFloat()
        val height=span*if(bend==null) .42f else .22f
        val bar=height*.24f
        val gap=height*.21f
        val radius=CornerRadius(bar*.22f)
        for(left in 0..1) {
            val x=if(left==0) cx-gap/2-bar else cx+gap/2
            drawRoundRect(color,Offset(x,cy-height/2),Size(bar,height),radius)
        }
    }
}

@Composable
private fun RoundAction(label:String, action:()->Unit,selected:Boolean=false,shape:Shape=CircleShape,doubleTap:(()->Unit)?=null,description:String?=null,compact:String=label.take(1),pauseIcon:Boolean=false,hint:String?=null,
    glyph: (@Composable (Modifier) -> Unit)? = null,
){
    val c=Theme.colors
    val tap by rememberUpdatedState(action)
    val twice by rememberUpdatedState(doubleTap)
    val input=if(doubleTap==null)Modifier.clickable(onClick=action) else Modifier.pointerInput(Unit){
        detectTapGestures(onTap={tap()},onDoubleTap={twice?.invoke()})
    }.semantics { onClick { tap();true } }
    Box(Modifier.fillMaxSize().clip(shape).background(c.ground.copy(alpha=.78f))
        .border(if(selected)2.dp else 1.dp,if(selected)c.coin else c.accent,shape).then(input)
        .semantics{contentDescription=description ?: label; if(hint!=null)stateDescription=hint}, contentAlignment=Alignment.Center){
        if(pauseIcon) PauseGlyph(shape,c.ink) else BattleActionLabel(label,compact,shape,c.ink,glyph)
    }
}

private val droneButtons=listOf(BattleButton.ATTACK,BattleButton.FOCUS,BattleButton.GUARD)

@Composable
internal fun BattleControls(layout:Map<BattleButton,ButtonPlacement>,frame:TankEvolution,tech:GameSurfaceView.TechniqueView,
    showActions:Boolean,pause:()->Unit,ability:()->Unit,command:(Int)->Unit={}){
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(4.dp)){
        PlacedButton(BattleButton.PAUSE,layout){shape->RoundAction("Pause",pause,shape=shape,pauseIcon=true)}
        if(showActions && frame.drones)for((index,button) in droneButtons.withIndex()){
            val manual = index == 2 && tech.droneCommand == dev.david.tessel.core.content.Techniques.MANUAL_COMMAND
            val label = if (manual) "Lead" else button.title
            PlacedButton(button,layout){shape->RoundAction(label,{command(index)},tech.droneCommand==index || manual,shape,
                hint=if(manual)"Aim to steer. Tap to guard." else if(index==2)"Tap again to steer drones." else null)}
        }
        val ram = RamGeometry.weapon(frame)
        if (showActions && ram?.hasControl == true) {
            val saw = ram == RamWeapon.SAW
            val alternate = tech.droneCommand == 1
            val label = when {
                saw && alternate -> "Blade Off"
                saw -> "Blade On"
                alternate -> "Auto Rotate"
                else -> "Manual"
            }
            PlacedButton(BattleButton.ATTACK,layout){shape->
                RoundAction(label,{command(if (alternate) 0 else 1)},alternate,shape,
                    description=if (saw) "Saw blade" else "Ram rotation",hint=label)
            }
        }
        if(showActions && tech.rank>0)PlacedButton(BattleButton.ABILITY,layout){shape->
            TechniqueControl(frame,tech.active,tech.cooldown,tech.choice,Modifier.fillMaxSize(),shape,tech.blocked,ability)
        }
    }
}

@Composable
internal fun BattleLayoutEditor(initial:Map<BattleButton,ButtonPlacement>,save:(Map<BattleButton,ButtonPlacement>)->Unit,close:()->Unit,stickRadiusDp:Float=56f){
    val c=Theme.colors
    var layout by remember { mutableStateOf(initial) }
    var selected by remember { mutableStateOf(BattleButton.ABILITY) }
    val p=layout[selected] ?: selected.default
    val config=LocalConfiguration.current
    val aspect=config.screenWidthDp.toFloat()/config.screenHeightDp.coerceAtLeast(1)
    fun setPlacement(button:BattleButton,change:(ButtonPlacement)->ButtonPlacement){
        layout=layout+(button to change(layout[button] ?: button.default))
    }
    BackHandler(onBack=close)
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp),
        verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SmallButton("Cancel",close)
            FitText("Battle layout",18f,c.ink,Modifier.weight(1f),true)
            SmallButton("Reset",{layout=emptyMap()})
            SmallButton("Save",{save(layout)},active=true)
        }
        Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center){
            BoxWithConstraints(Modifier.aspectRatio(aspect).depotPanel().padding(4.dp)){
                val factor=(maxHeight.value/config.screenHeightDp.coerceAtLeast(1)).coerceAtMost(1f)
                Canvas(Modifier.fillMaxSize()){
                    val radius=minOf((stickRadiusDp*factor).dp.toPx(),size.width*.17f,size.height*.29f)
                    val y=(size.height-radius-(40f*factor).dp.toPx()).coerceIn(radius,size.height-radius)
                    for(x in listOf(size.width*.15f,size.width*.85f)){
                        drawCircle(c.line,radius,Offset(x,y),style=Stroke(1.dp.toPx()))
                        drawCircle(c.line,radius*.27f,Offset(x,y),style=Stroke(1.dp.toPx()))
                    }
                }
                for(button in BattleButton.entries)PlacedButton(button,layout,factor,{dx,dy->
                    selected=button
                    setPlacement(button){it.copy(x=(it.x+dx).coerceIn(0f,1f),y=(it.y+dy).coerceIn(0f,1f))}
                }){shape->RoundAction(button.title,{selected=button},selected==button,shape,{
                    selected=button
                    setPlacement(button){it.doubleTap()}
                }, compact=button.title.take(1),pauseIcon=button==BattleButton.PAUSE,
                    glyph=if(button==BattleButton.ABILITY) ({ glyphSize ->
                        AbilityIcon(Techniques.of(TankEvolution.BASIC), c.ink, glyphSize)
                    }) else null)}
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            FitText("${selected.title} · Drag to move · Double-tap to reshape",13f,c.ink2,Modifier.weight(1f),maxLines=2)
            SmallButton(p.form.title,{setPlacement(selected){it.nextForm()}})
            if(p.form==ButtonForm.BENT)SmallButton("${p.angle*45}° ↻",{setPlacement(selected){it.rotate()}})
            SmallButton("−",{layout=layout+(selected to p.copy(scale=(p.scale-.1f).coerceAtLeast(ButtonPlacement.MIN_SCALE)))},enabled=p.scale>ButtonPlacement.MIN_SCALE)
            FitText("${(p.scale*100).roundToInt()}%",14f,c.ink,bold=true)
            SmallButton("+",{layout=layout+(selected to p.copy(scale=(p.scale+.1f).coerceAtMost(ButtonPlacement.MAX_SCALE)))},enabled=p.scale<ButtonPlacement.MAX_SCALE)
        }
    }
}
