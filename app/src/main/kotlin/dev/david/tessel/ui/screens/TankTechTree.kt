package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.ui.theme.Theme

private val starterHulls=TankEvolution.entries.filter { it.tier==1 }
private val trainingGlyphs=listOf(SkillBonus.DAMAGE,SkillBonus.FIRE_RATE,SkillBonus.RANGE,SkillBonus.PICKUP)
private data class HullPosition(val hull:TankEvolution,val column:Float,val row:Int)

/** Keep the four first choices in view, then draw the selected lineage and its immediate forks. */
private fun hullLayout(frame:TankEvolution, relatives:List<TankEvolution>):List<HullPosition> {
    val result=mutableListOf(HullPosition(TankEvolution.BASIC,.5f,0))
    fun row(hulls:List<TankEvolution>){
        if(hulls.isEmpty())return
        val y=result.last().row+1
        hulls.forEachIndexed { index,hull -> result+=HullPosition(hull,(index+.5f)/hulls.size,y) }
    }
    row(starterHulls)
    if(frame==TankEvolution.BASIC){
        row(relatives.filter { it.secret })
    }else{
        val lineage=generateSequence(frame){TankEvolution.entries.getOrNull(it.parent)}.toList().asReversed()
        for(hull in lineage)if(hull!=TankEvolution.BASIC && hull !in starterHulls)row(listOf(hull))
        row(relatives.filter { it.parent==frame.ordinal })
    }
    return result
}

@Composable
internal fun TankTechTree(frame:TankEvolution, relatives:List<TankEvolution>, route:TankEvolution?,
    opened:Int, selectedRing:Int, selectedStat:Int, modifier:Modifier,
    go:(TankEvolution)->Unit, onCore:()->Unit, inspect:(Int,Int)->Unit) {
    val c=Theme.colors
    val nodes=remember(frame,relatives){hullLayout(frame,relatives)}
    val rows=nodes.last().row+1
    val parent=TankEvolution.entries.getOrNull(frame.parent)
    val scroll=key(frame){rememberScrollState()}
    BoxWithConstraints(modifier.clip(RoundedCornerShape(8.dp)).background(c.surface)) {
        val width=maxWidth
        val rowHeight=((maxHeight-if(opened>0)105.dp else 0.dp)/rows).coerceIn(48.dp,80.dp)
        val hullSize=minOf(37.dp,rowHeight-16.dp)
        val hullHeight=rowHeight*rows
        val masteryHeight=if(opened>0)108.dp else 0.dp
        val treeHeight=maxOf(hullHeight+masteryHeight,maxHeight)
        val xLane:(Int)->Float={ (it+.5f)/4 }
        val core=nodes.first{it.hull==frame}
        Box(Modifier.fillMaxSize().verticalScroll(scroll)){
            Box(Modifier.fillMaxWidth().height(treeHeight).pointerInput(frame,relatives){
                var distance=0f
                detectHorizontalDragGestures(onDragStart={distance=0f},onDragEnd={
                    if(distance>48.dp.toPx())parent?.let(go)
                    if(distance< -48.dp.toPx())(route?.takeIf{it.parent==frame.ordinal}?:relatives.firstOrNull{it.parent==frame.ordinal})?.let(go)
                }){change,dx->distance+=dx;change.consume()}
            }){
                Canvas(Modifier.fillMaxSize()){
                    val step=rowHeight.toPx()
                    fun pos(n:HullPosition)=Offset(size.width*n.column,step*(n.row+.39f))
                    for(n in nodes){
                        val source=nodes.firstOrNull{it.hull.ordinal==n.hull.parent}?:continue
                        val a=pos(source);val b=pos(n);val joint=b.y-step*.48f
                        val color=if(n.hull==frame||n.hull==route)c.accent else c.line
                        drawLine(color,a,Offset(a.x,joint),1.5.dp.toPx())
                        drawLine(color,Offset(a.x,joint),Offset(b.x,joint),1.5.dp.toPx())
                        drawLine(color,Offset(b.x,joint),b,1.5.dp.toPx())
                    }
                    if(opened>0){
                        val top=hullHeight.toPx();val joint=top+5.dp.toPx()
                        // Label the shared stem with the hull these four training paths apply to.
                        val axle=size.width*.5f
                        drawLine(c.accent,Offset(axle,top),Offset(axle,joint),1.5.dp.toPx())
                        drawLine(c.line,Offset(size.width*xLane(0),joint),Offset(size.width*xLane(3),joint),1.5.dp.toPx())
                        for(i in 0..3){
                            val x=size.width*xLane(i)
                            drawLine(c.line,Offset(x,joint),Offset(x,top+90.dp.toPx()),1.5.dp.toPx())
                        }
                    }
                }
                for(n in nodes){
                    val selected=n==core
                    val tint=when { selected||n.hull==route -> c.accent; else -> c.ink2 }
                    val x=width*n.column
                    val y=rowHeight*(n.row+.39f)
                    Box(Modifier.offset(x-hullSize/2,y-hullSize/2).size(hullSize).clip(CircleShape)
                        .background(c.ground).border(if(selected)2.dp else 1.dp,tint,CircleShape)
                        .clickable{if(selected)onCore() else go(n.hull)}
                        .semantics{contentDescription="Inspect ${n.hull.label}";stateDescription=if(selected)"Selected" else "Tank"},
                        contentAlignment=Alignment.Center){
                        TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.fillMaxSize(.88f),n.hull)
                    }
                    val labelWidth=width/4
                    Box(Modifier.offset(x-labelWidth/2,y+hullSize/2).width(labelWidth).height(15.dp).clearAndSetSemantics{},
                        contentAlignment=Alignment.Center){
                        FitText(n.hull.label,12f,tint,Modifier.background(c.surface),bold=selected)
                    }
                }
                if(opened>0){
                    Box(Modifier.offset(0.dp,hullHeight-9.dp).fillMaxWidth().height(13.dp).clearAndSetSemantics{},contentAlignment=Alignment.Center){
                        FitText("${frame.label} upgrades",11f,c.accent,Modifier.background(c.surface),true)
                    }
                    for(stat in 0..3){
                        val label=TankMastery.effects.getOrNull(stat)?.let{MasteryPurchase(frame,it,1,false).label}?:TankFitting.label(frame)
                        val x=width*xLane(stat);val w=width/4
                        Box(Modifier.offset(x-w/2,hullHeight+8.dp).size(w,17.dp).clearAndSetSemantics{},contentAlignment=Alignment.Center){
                            FitText(label,11f,c.ink,Modifier.background(c.surface),true)
                        }
                        for(tier in 1..TankMastery.RINGS){
                            val chosen=tier==selectedRing&&stat==selectedStat
                            val tint=when{chosen->c.accent;tier<=opened->c.ink;else->c.ink3}
                            Box(Modifier.offset(x-10.dp,hullHeight+27.dp+26.dp*(tier-1)).size(20.dp).clip(CircleShape)
                                .background(c.ground).border(if(chosen)2.dp else 1.dp,tint,CircleShape)
                                .clickable{inspect(tier,stat)}.semantics{
                                    contentDescription="Ring $tier · $label"
                                    stateDescription=if(tier<=opened)"Open" else "Locked · Prestige ${tier-1}"
                                },contentAlignment=Alignment.Center){
                                if(tier<=opened)Canvas(Modifier.fillMaxSize(.66f)){skillGlyph(trainingGlyphs[stat],center,size.minDimension*.45f,tint)}
                                else FitText(tier.toString(),11f,tint,bold=true)
                            }
                        }
                    }
                }
            }
        }
    }
}
