package dev.david.tessel.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.*

private fun sectorTint(sector:SkillSector,dark:Boolean):Color {
    val colors=if(dark)listOf(0xFF5FD5BE,0xFFC7A6F3,0xFFEAC46C,0xFFF19B9B,0xFF88C8FF,0xFFFFAE78)
    else listOf(0xFF087E70,0xFF7750A5,0xFF93630B,0xFFAE4B58,0xFF2868A4,0xFFAE541D)
    return Color(colors[sector.ordinal])
}

private data class RunEndpoint(val track: GeneralTrack, val side: Int = -1) {
    val id = SkillGraph.COUNT + if (side < 0) track.ordinal else GeneralTrack.entries.size + side
    private val angle = track.angle + when {
        side >= 0 -> .165f
        track in RunLayers.sideParents -> -.165f
        else -> 0f
    }
    val x = 1090f * cos(angle)
    val y = 640f * sin(angle)
    val title = if (side >= 0) RunLayers.sideNames[side] else when(track) {
        GeneralTrack.RATE -> "Firing"
        GeneralTrack.REFRESH -> "Reroll discount"
        GeneralTrack.TRADE -> "Card discount"
        GeneralTrack.FORTUNE -> "Coin value"
        GeneralTrack.REPAIR -> "Regeneration"
        else -> track.title
    }
}

/** Full-window discovery map. Hidden silhouettes show scope without leaking
 * names or effects. Ownership is the only source of discovery. */
@Composable
fun SkillTreeScreen(clearedStage:Int,mask:Long,coins:Int,canSpend:Boolean,
    onSpend:(Int)->Unit,onBack:()->Unit,backLabel:String="Home",permanent:Boolean=false,embedded:Boolean=false,
    expansionGems:Int=0,onExpansion:(()->Unit)?=null,runLayers:RunLayers=RunLayers.EMPTY) {
    val c=Theme.colors
    fun cost(id:Int)=if(permanent)ResearchProgress.price(mask,id) else SkillGraph.price(mask,id)
    fun affordable(id:Int)=if(permanent)ResearchProgress.canBuy(mask,id,clearedStage,coins) else SkillGraph.canBuy(mask,id,clearedStage,coins)
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var px by rememberSaveable { mutableFloatStateOf(0f) }
    var py by rememberSaveable { mutableFloatStateOf(0f) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var pending by remember { mutableStateOf<Long?>(null) }
    val tracks = remember(runLayers.gates,mask,permanent) {
        if (permanent) emptyList() else GeneralTrack.entries
            .filter { runLayers.layers(it)>0 || SkillGraph.owns(mask,it.coreId) }
            .flatMap { track -> listOf(RunEndpoint(track)) + RunLayers.sideParents.indices
                .filter { RunLayers.sideParents[it] == track }.map { RunEndpoint(track,it) } }
    }
    val currentTracks by rememberUpdatedState(tracks)
    fun selectTrack(t:RunEndpoint){selected=t.id}
    val currentMask by rememberUpdatedState(mask)
    val camera=SkillMapCamera(zoom,px,py)
    val states=remember(mask){Array(SkillGraph.COUNT){SkillGraph.visibility(mask,it)}}
    val count=SkillGraph.count(mask)
    val discovered=states.count{it!=SkillVisibility.HIDDEN}
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=Typeface.DEFAULT_BOLD}}
    fun update(next:SkillMapCamera){zoom=next.zoom;px=next.x;py=next.y}
    fun resize(factor:Float){
        val w=viewport.width.toFloat();val h=viewport.height.toFloat()
        if(w>0f&&h>0f)update(SkillMapCamera(zoom,px,py).gesture(w,h,w/2,h/2,0f,0f,factor))
    }
    fun inspect(id:Int){if(SkillGraph.visibility(currentMask,id)!=SkillVisibility.HIDDEN)selected=id}
    LaunchedEffect(mask,pending){
        if(pending!=null){if(pending==mask)delay(1600L);pending=null}
    }
    LaunchedEffect(mask){if(selected in 0 until SkillGraph.COUNT&&SkillGraph.visibility(mask,selected)==SkillVisibility.HIDDEN)selected=-1}
    BackHandler{if(selected>=0)selected=-1 else onBack()}
    Column(if(embedded)Modifier.fillMaxSize().background(c.ground) else Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal=Space.x2)){
        if(!embedded)Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically){
            BackButton(backLabel,onBack)
            Spacer(Modifier.weight(1f))
            Text("$count / ${SkillGraph.COUNT} unlocked",Type.subhead,c.ink)
            Spacer(Modifier.width(10.dp))
            if(permanent)Text("$coins Gold",Type.subhead,c.accent) else if(backLabel=="Home")Text("Preview",Type.footnote,c.ink2) else CoinAmount(coins,style=Type.headline)
            if(permanent&&onExpansion!=null){Spacer(Modifier.width(8.dp));SecondaryButton("Gem sectors · $expansionGems",onExpansion)}
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom=4.dp).clip(RoundedCornerShape(10.dp)).background(c.surface)) {
            val wide=maxWidth>=580.dp
            Canvas(Modifier.fillMaxSize().onSizeChanged{viewport=it}.testTag("skill-map")
                .semantics{
                    contentDescription="Skill map. $discovered discovered out of ${SkillGraph.COUNT}. Pinch to zoom. Drag to pan."
                    customActions=SkillGraph.nodes.filter{states[it.id]!=SkillVisibility.HIDDEN}.map{n->
                        CustomAccessibilityAction("Inspect ${n.name}"){inspect(n.id);true}
                    }+tracks.map{t->CustomAccessibilityAction("Inspect expanded "+t.title){selectTrack(t);true}}
                }
                .pointerInput(Unit){
                    detectTransformGestures { centroid,pan,change,_ ->
                        update(SkillMapCamera(zoom,px,py).gesture(size.width.toFloat(),size.height.toFloat(),centroid.x,centroid.y,pan.x,pan.y,change))
                    }
                }
                .pointerInput(Unit){
                    detectTapGestures { at ->
                        val live=SkillMapCamera(zoom,px,py)
                        val w=size.width.toFloat();val h=size.height.toFloat()
                        val track=currentTracks.minByOrNull{t->hypot(live.sx(t.x,w,h)-at.x,live.sy(t.y,w,h)-at.y)}
                        if(track!=null && hypot(live.sx(track.x,w,h)-at.x,live.sy(track.y,w,h)-at.y)<=max(13.dp.toPx(),32f*live.scale(w,h))){
                            selectTrack(track);return@detectTapGestures
                        }
                        val id=SkillMapCamera(zoom,px,py).hitDiscovered(size.width.toFloat(),size.height.toFloat(),at.x,at.y,12.dp.toPx(),currentMask)
                        if(id!=null)inspect(id) else selected=-1
                    }
                }) {
                val w=size.width;val h=size.height;val scale=camera.scale(w,h)
                fun point(x:Float,y:Float)=Offset(camera.sx(x,w,h),camera.sy(y,w,h))
                fun point(id:Int):Offset=SkillGraph.nodes[id].let{point(it.x,it.y)}
                val hub=point(0f,0f)
                val step=(80f*scale).coerceAtLeast(12f)
                var gx=((hub.x%step)+step)%step
                while(gx<w){drawLine(c.ink.copy(alpha=.035f),Offset(gx,0f),Offset(gx,h));gx+=step}
                var gy=((hub.y%step)+step)%step
                while(gy<h){drawLine(c.ink.copy(alpha=.035f),Offset(0f,gy),Offset(w,gy));gy+=step}
                for(r in listOf(180f,310f,450f,610f,780f))
                    drawOval(c.ink.copy(alpha=.06f),topLeft=point(-r*1.25f,-r*.67f),size=Size(r*2.5f*scale,r*1.34f*scale),style=Stroke(1.dp.toPx()))
                for(sector in SkillSector.entries){
                    val root=sector.ordinal*9;val tint=sectorTint(sector,c.dark)
                    val owned=states[root]==SkillVisibility.OWNED
                    drawLine(tint.copy(alpha=if(owned).9f else .43f),hub,point(root),strokeWidth=if(owned)2.dp.toPx() else 1.dp.toPx())
                }
                for(edge in SkillGraph.edges){
                    val a=states[edge.a];val b=states[edge.b]
                    val both=a==SkillVisibility.OWNED&&b==SkillVisibility.OWNED
                    val frontier=(a==SkillVisibility.OWNED||b==SkillVisibility.OWNED)&&a!=SkillVisibility.HIDDEN&&b!=SkillVisibility.HIDDEN
                    // Faint anonymous scaffolding outlines the full map without exposing hidden skills.
                    val n=SkillGraph.nodes[edge.a]
                    val tint=if(both||frontier)if(n.bridge||SkillGraph.nodes[edge.b].bridge)c.coin else sectorTint(n.sector,c.dark) else c.ink
                    drawLine(tint.copy(alpha=if(both).9f else if(frontier).58f else .085f),point(edge.a),point(edge.b),strokeWidth=if(both)2.2.dp.toPx() else 1.dp.toPx())
                }
                val hr=(29f*scale).coerceAtLeast(6.dp.toPx())
                drawCircle(c.ground,hr+2.dp.toPx(),hub)
                drawCircle(c.accent,hr,hub,style=Stroke(1.5.dp.toPx()))
                drawCircle(c.accent,hr*.25f,hub)
                for(n in SkillGraph.nodes){
                    val at=point(n.id)
                    val radius=((if(n.root||n.id%9==8)29f else 24f)*scale).coerceIn(5.dp.toPx(),35.dp.toPx())
                    if(at.x+radius<0||at.x-radius>w||at.y+radius<0||at.y-radius>h)continue
                    val state=states[n.id]
                    if(state==SkillVisibility.HIDDEN){
                        drawCircle(c.ink.copy(alpha=.085f),radius*.62f,at,style=Stroke(1.dp.toPx()))
                        drawCircle(c.ink.copy(alpha=.12f),radius*.12f,at)
                        continue
                    }
                    val own=state==SkillVisibility.OWNED
                    val buy=canSpend&&affordable(n.id)
                    val tint=if(n.bridge)c.coin else sectorTint(n.sector,c.dark)
                    if(n.id==selected)drawCircle(tint.copy(alpha=.24f),radius+4.dp.toPx(),at)
                    drawCircle(if(own)tint else if(buy)tint.copy(alpha=.17f) else c.ground,radius,at)
                    drawCircle(tint.copy(alpha=if(own||buy||n.id==selected)1f else .62f),radius,at,style=Stroke(if(n.id==selected)2.dp.toPx() else 1.25.dp.toPx()))
                    skillGlyph(n.bonus,at,radius*.57f,if(own)c.ground else tint.copy(alpha=if(buy)1f else .82f))
                    if(own)drawCircle(tint,radius*.15f,at+Offset(radius*.78f,-radius*.78f))
                }
                for(t in tracks){
                    val at=point(t.x,t.y)
                    val root=point(t.track.coreId)
                    val tint=sectorTint(t.track.sector,c.dark)
                    val r=(30f*scale).coerceIn(6.dp.toPx(),36.dp.toPx())
                    drawLine(tint.copy(alpha=.65f),root,at,1.3.dp.toPx())
                    drawCircle(c.ground,r,at)
                    drawCircle(tint.copy(alpha=.22f),r,at)
                    drawCircle(tint,r,at,style=Stroke(if(selected==t.id)2.5.dp.toPx() else 1.5.dp.toPx()))
                    skillGlyph(t.track.glyph,at,r*.58f,tint)
                    if (zoom>=.7f) {
                        paint.textSize=10.dp.toPx()
                        paint.color=tint.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(t.title,at.x,at.y + r + paint.textSize,paint)
                    }
                }
                // Root sector names remain public, but deeper identities are not disclosed.
                for(sector in SkillSector.entries){
                    val outer=SkillGraph.nodes[sector.ordinal*9+8]
                    val at=point(outer.x*1.055f,outer.y*1.055f)
                    paint.color=sectorTint(sector,c.dark).copy(alpha=.85f).toArgb()
                    paint.textSize=9.dp.toPx()
                    val label=sector.label.uppercase()
                    val half=paint.measureText(label)*.5f
                    val x=at.x.coerceIn(half+3f,maxOf(half+3f,w-half-3f))
                    val dy=if(outer.y<0)-9.dp.toPx() else 12.dp.toPx()
                    val y=(at.y+dy).coerceIn(paint.textSize+2f,maxOf(paint.textSize+2f,h-3f))
                    if(at.x in 0f..w&&at.y in 0f..h)drawContext.canvas.nativeCanvas.drawText(label,x,y,paint)
                }
            }
            Row(Modifier.align(Alignment.TopStart).padding(5.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
                MapButton("−",{resize(.75f)})
                MapButton("+",{resize(1.33f)})
                MapButton("Fit",{update(SkillMapCamera(if(tracks.isEmpty())1f else .75f))})
                if(tracks.isNotEmpty())MapButton("Expanded ranks",{
                    val index=tracks.indexOfFirst{selected==it.id}
                    selectTrack(tracks[(index+1)%tracks.size])
                })
                Text("${(zoom*100).roundToInt()}%",Type.caption,c.ink2,Modifier.padding(horizontal=4.dp))
            }
            Column(Modifier.align(Alignment.BottomStart).padding(7.dp)){
                Text("$discovered / ${SkillGraph.COUNT} discovered",Type.footnote,c.ink2)
                Text(if(clearedStage<SkillGraph.FIRST_STAGE)"Purchases start after stage 3" else "Drag · Pinch · Tap a revealed node",Type.caption,c.ink3)
            }
            val endpoint=tracks.firstOrNull{selected==it.id}
            if(endpoint!=null){
                val track=endpoint.track
                val side=endpoint.side
                val rank=if(side<0) runLayers.rank(track) else runLayers.sideRank(side)
                val cap=runLayers.limit(track)
                val price=RunLayers.rankPrice(rank,clearedStage)
                val canBuy=canSpend && clearedStage>=SkillGraph.FIRST_STAGE && rank<cap && coins>=price
                val combat=dev.david.tessel.core.balance.GameBalance.Shop.PassivePrices.runBonusPercent
                val discount=dev.david.tessel.core.balance.GameBalance.Shop.PassivePrices.runDiscountBp / 100f
                val detail=if(side>=0) RunLayers.sideDetails[side] else when(track){
                    GeneralTrack.DAMAGE->"+$combat% weapon power"
                    GeneralTrack.RATE->"+$combat% firing, drone replacement or shield recovery rate"
                    GeneralTrack.REPAIR->"+$combat% regeneration rate"
                    GeneralTrack.MOVEMENT->"+$combat% movement speed"
                    GeneralTrack.FORTUNE->"+$combat% coin pickup value"
                    GeneralTrack.REFRESH->"$discount% off paid rerolls"
                    GeneralTrack.TRADE->"$discount% off newly priced upgrades"
                }
                val panel=if(wide)Modifier.align(Alignment.CenterEnd).width(260.dp) else Modifier.align(Alignment.BottomCenter).fillMaxWidth(.88f)
                Column(panel.padding(6.dp).depotPanel().padding(10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){FitText(endpoint.title,18f,c.ink,Modifier.weight(1f),true);MapButton("×",{selected=-1})}
                    Text("Run rank $rank / $cap · ${runLayers.layers(track)} Gem layers",Type.footnote,c.accent)
                    Text(detail,Type.footnote,c.ink)
                    val action=when{cap==0->"Open this Gem layer in Progression";rank>=cap->"Layer complete";!canSpend->"Purchases paused";coins<price && clearedStage>=SkillGraph.FIRST_STAGE->"Need ${price-coins} more coins";clearedStage<SkillGraph.FIRST_STAGE->"Opens after stage 3";else->"Buy rank ${rank+1} · $price coins"}
                    SmallButton(action,{onSpend(if(side<0) RunLayers.action(track,rank) else RunLayers.sideAction(side,rank))},
                        Modifier.fillMaxWidth().testTag("buy-passive-rank"),enabled=canBuy,active=canBuy,hold=true)
                    if(canBuy) Text("Hold to buy successive ranks",Type.caption,c.ink2)
                }
            }
            val n=SkillGraph.nodes.getOrNull(selected)?.takeIf{states[it.id]!=SkillVisibility.HIDDEN}
            if(n!=null){
                val own=states[n.id]==SkillVisibility.OWNED
                val price=cost(n.id)
                val ready=canSpend&&affordable(n.id)&&pending==null
                val shape=RoundedCornerShape(12.dp)
                val panel=if(wide)Modifier.align(Alignment.CenterEnd).padding(6.dp).width(286.dp).fillMaxHeight(.96f)
                    else Modifier.align(Alignment.BottomCenter).padding(6.dp).fillMaxWidth().fillMaxHeight(.70f)
                Column(panel.clip(shape).background(c.ground).border(1.dp,c.line,shape).pointerInput(Unit){detectTapGestures{}}.padding(9.dp)){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                        val tint=sectorTint(n.sector,c.dark)
                        Canvas(Modifier.size(38.dp)){
                            val r=size.minDimension*.46f
                            drawCircle(tint.copy(alpha=.15f),r)
                            drawCircle(tint,r,style=Stroke(1.5.dp.toPx()))
                            skillGlyph(n.bonus,center,r*.55f,tint)
                        }
                        Column(Modifier.weight(1f)){
                            Text(n.name,Type.headline,c.ink,maxLines=2)
                            Text(if(n.bridge)"Cross-route" else n.sector.label,Type.caption,tint)
                        }
                        MapButton("×",{selected=-1})
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical=6.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                        Text(n.description,Type.subhead,c.ink)
                        Text(when{own->"UNLOCKED";clearedStage<n.minStage->"LOCKED · STAGE ${n.minStage}";!canSpend->"PURCHASE IN SHOP";coins<price->if(permanent)"NOT ENOUGH CORES" else "NOT ENOUGH COINS";else->"AVAILABLE"},Type.caption,if(own||ready)c.accent else c.ink2)
                        if(!own){
                            Row(verticalAlignment=Alignment.CenterVertically){Text("Cost",Type.footnote,c.ink2,Modifier.weight(1f));if(permanent)Text("$price cores",Type.headline,c.accent) else CoinAmount(price,style=Type.headline)}
                            Text("Unlocking reveals connected nodes.",Type.footnote,c.ink2)
                        }
                        if(permanent)Text("Permanent unlock · begins every new campaign already owned. Earn cores by finishing real runs.",Type.footnote,c.ink2)
                        else Text("Run coins buy additional skills. Temporary skills reset on a new run.",Type.caption,c.ink3)
                    }
                    SmallButton(if(own)"Unlocked" else "Unlock · $price",{if(ready){pending=mask;onSpend(n.id)}},
                        Modifier.fillMaxWidth(),enabled=ready,active=ready,hold=!permanent)
                }
            }
        }
    }
}

@Composable
private fun MapButton(label:String,action:()->Unit){
    val c=Theme.colors
    Box(Modifier.heightIn(min=44.dp).widthIn(min=44.dp).clip(RoundedCornerShape(8.dp)).background(c.track).clickable(onClick=action).padding(horizontal=9.dp),contentAlignment=Alignment.Center){
        Text(label,Type.subhead,c.ink)
    }
}
