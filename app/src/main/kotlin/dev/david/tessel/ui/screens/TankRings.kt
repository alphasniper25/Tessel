package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.ui.theme.Theme
import kotlin.math.*

private val ringRadii = listOf(.165f,.255f,.335f)
private val statGlyphs = listOf(SkillBonus.DAMAGE,SkillBonus.FIRE_RATE,SkillBonus.RANGE,SkillBonus.PICKUP)

@Composable
internal fun TankRings(frame:TankEvolution, relatives:List<TankEvolution>, route:TankEvolution?,
    opened:Int, selectedRing:Int, selectedStat:Int, modifier:Modifier,
    go:(TankEvolution)->Unit, onCore:()->Unit, inspect:(Int,Int)->Unit) {
    val c=Theme.colors
    val navigate by rememberUpdatedState(go)
    BoxWithConstraints(modifier.clip(RoundedCornerShape(8.dp)).background(c.surface)) {
        val side=minOf(maxWidth,maxHeight)
        val directions=remember(relatives){
            relatives.indices.map{i->val a=PI+i*2*PI/relatives.size;Offset(cos(a).toFloat(),sin(a).toFloat())}
        }
        fun disc(x:Float,y:Float,d:Float):Modifier{
            val diameter=side*d
            return Modifier.offset(maxWidth/2+side*x-diameter/2,maxHeight/2+side*y-diameter/2)
                .size(diameter).clip(CircleShape)
        }
        Box(Modifier.fillMaxSize().pointerInput(relatives){
            var drag=Offset.Zero
            detectDragGestures(onDragStart={drag=Offset.Zero},onDragEnd={
                if(drag.getDistance()>26.dp.toPx()){
                    val dir=-drag/drag.getDistance()
                    fun projection(i:Int)=directions[i].x*dir.x+directions[i].y*dir.y
                    val i=relatives.indices.maxByOrNull(::projection)
                    if(i!=null && projection(i)>.60f)navigate(relatives[i])
                }
            }){p,delta->drag+=delta;p.consume()}
        }){
            Canvas(Modifier.fillMaxSize()){
                val length=size.minDimension
                for((i,dir) in directions.withIndex())
                    drawLine(if(relatives[i]==route)c.accent else c.line,center,center+dir*(length*.445f),1.dp.toPx())
                if(opened>0)for((i,r) in ringRadii.withIndex()){
                    val color=if(i+1==selectedRing)c.accent else c.ink2
                    drawCircle(color.copy(alpha=if(i<opened).56f else .24f),length*r,center,style=Stroke(1.dp.toPx()))
                }
            }
            if(opened>0)for((index,radius) in ringRadii.withIndex())for(stat in statGlyphs.indices){
                val ring=index+1
                val angle=(-90+stat*90+if(index==1)45 else 0)*PI/180
                val chosen=ring==selectedRing&&stat==selectedStat
                val tint=when{chosen->c.accent;ring<=opened->c.ink;else->c.ink2.copy(alpha=.65f)}
                val label=TankMastery.effects.getOrNull(stat)?.let{MasteryPurchase(frame,it,1,false).label} ?: TankFitting.label(frame)
                Box(disc(cos(angle).toFloat()*radius,sin(angle).toFloat()*radius,.088f)
                    .background(c.ground).border(if(chosen)2.dp else 1.dp,tint,CircleShape)
                    .clickable{inspect(ring,stat)}.semantics{
                        contentDescription="Ring $ring · $label"
                        stateDescription=if(ring<=opened)"Open" else "Locked · Prestige ${ring-1}"
                    },contentAlignment=Alignment.Center){
                    Canvas(Modifier.fillMaxSize(.64f)){
                        val r=size.minDimension*.46f
                        if(ring<=opened)skillGlyph(statGlyphs[stat],center,r,tint)
                        else{
                            val stroke=Stroke((r*.16f).coerceAtLeast(1f))
                            drawArc(tint,180f,180f,false,center+Offset(-r*.53f,-r*.87f),Size(r*1.06f,r*1.4f),style=stroke)
                            drawRect(tint,center+Offset(-r*.70f,-r*.16f),Size(r*1.4f,r*.92f),style=stroke)
                        }
                    }
                }
            }
            for((i,hull) in relatives.withIndex()){
                val d=directions[i]
                Box(disc(d.x*.445f,d.y*.445f,.096f).background(c.ground)
                    .border(if(hull==route)2.dp else 1.dp,if(hull==route)c.accent else c.ink2,CircleShape)
                    .clickable{navigate(hull)}.semantics{contentDescription="Inspect ${hull.label}"}){
                    TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.fillMaxSize(),hull)
                }
            }
            Box(disc(0f,0f,.174f).background(c.ground).border(if(selectedRing==0) 3.dp else 1.dp,c.accent,CircleShape)
                .clickable(onClickLabel="Choose ability",onClick=onCore).semantics{contentDescription="Inspect ${frame.label}"},contentAlignment=Alignment.Center){
                TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.fillMaxSize(.92f),frame)
            }
        }
    }
}
