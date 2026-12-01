package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.ui.theme.Theme
import kotlin.math.*

internal data class BranchNode(val label:String, val mark:String=label, val tank:TankEvolution?=null, val selected:Boolean=false)

/** Two concentric sets of neighbours. Keep every disc and connector inside the viewport.
 * The outer ring starts at the left, so the parent always occupies the same place. */
@Composable
internal fun BranchStar(hub:BranchNode, inner:List<BranchNode>, outer:List<BranchNode>,
    modifier:Modifier=Modifier, choose:(BranchNode)->Unit) {
    val c=Theme.colors
    val currentChoose by rememberUpdatedState(choose)
    BoxWithConstraints(modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(c.surface)){
        val side=min(maxWidth.value,maxHeight.value)
        val center=Offset(maxWidth.value/2,maxHeight.value/2)
        fun ring(nodes:List<BranchNode>,fraction:Float,start:Double):List<Pair<BranchNode,Offset>> =
            nodes.mapIndexed{i,node->
                val angle=start+2*PI*i/nodes.size
                node to Offset(cos(angle).toFloat(),sin(angle).toFloat())*(side*fraction)
            }
        val points=ring(inner,if(outer.isEmpty()).34f else .225f,-PI/2)+ring(outer,.425f,PI)
        val diameter=side*(if(outer.isEmpty()||inner.isEmpty()).19f else .145f)
        fun sizeFor(node:BranchNode):Float{
            val list=if(node in outer)outer else inner
            val radius=if(node in outer).425f else if(outer.isEmpty()).34f else .225f
            val gap=if(list.size<2)diameter else (2*side*radius*sin(PI/list.size)).toFloat()*.85f
            return minOf(diameter,gap,if(node in outer)side*.14f else diameter,70f)
        }
        Box(Modifier.fillMaxSize().pointerInput(points){
            var drag=Offset.Zero
            detectDragGestures(onDragStart={drag=Offset.Zero},onDragEnd={
                if(drag.getDistance()>26.dp.toPx()){
                    // Sliding the net brings the neighbour opposite the drag toward the hub.
                    val dir=-drag/drag.getDistance()
                    val candidates=if(outer.isNotEmpty())points.takeLast(outer.size) else points
                    candidates.maxByOrNull{(_,p)->(p.x*dir.x+p.y*dir.y)/p.getDistance()}?.let{(n,p)->
                        if((p.x*dir.x+p.y*dir.y)/p.getDistance()>.60f)currentChoose(n)
                    }
                }
            }){change,delta->change.consume();drag+=delta}
        }){
        Canvas(Modifier.fillMaxSize()){
            for((node,p) in points)drawLine(if(node.selected)c.accent else c.line,this.center,
                this.center+p*density,1.5.dp.toPx())
        }
        for((node,p) in points+listOf(hub to Offset.Zero)){
            val d=if(node===hub)minOf(side*.21f,80f) else sizeFor(node)
            Box(Modifier.offset((center.x+p.x-d/2).dp,(center.y+p.y-d/2).dp).size(d.dp)
                .clip(CircleShape).background(if(node.selected)c.pill else c.ground)
                .border(if(node.selected)2.dp else 1.dp,if(node.selected)c.accent else c.ink2,CircleShape)
                .clickable(onClickLabel="Inspect"){choose(node)}.semantics{contentDescription="Inspect "+node.label},
                contentAlignment=Alignment.Center){
                if(node.tank!=null)TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.fillMaxSize(.88f),node.tank)
                else FitText(node.mark,12f,c.ink,Modifier.fillMaxWidth(.85f),true,maxLines=2)
            }
        }
        }
    }
}
