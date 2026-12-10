package dev.david.tessel.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.*
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.game.ShopOffer
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*
import java.util.Locale
import kotlin.math.*

private fun rarityColor(r:CardRarity,dark:Boolean)=Color(
    if(dark)listOf(0xFF75D8C8,0xFF76CF8A,0xFF8EB5FF,0xFFCBA1FA,0xFFF2C14E)[r.ordinal]
    else listOf(0xFF087E70,0xFF24764A,0xFF3B5EB2,0xFF764AA2,0xFF93630B)[r.ordinal])
private fun familyColor(f:CardFamily,dark:Boolean)=Color(
    if(dark)listOf(0xFFFFAA79,0xFFF19B9B,0xFFC7A6F3,0xFF88C8FF,0xFFEAC46C)[f.ordinal]
    else listOf(0xFFAE541D,0xFFAE4B58,0xFF7750A5,0xFF2868A4,0xFF93630B)[f.ordinal])
private fun category(f:CardFamily,frame:TankEvolution)=when(f){
    CardFamily.GUN->if(frame.drones)"Drone systems" else if(frame.melee)"Impact power" else "Firepower"
    CardFamily.HEALTH->"Hull & repair";CardFamily.RAM->"Impact & defense";CardFamily.MOBILITY->"Mobility";CardFamily.ECONOMY->"Economy"
}
private fun fmt(k:TankMetric,v:Float):String{
    if(!v.isFinite())return "—"
    val n=String.format(Locale.US,"%.2f",v).trimEnd('0').trimEnd('.')
    return if(k.unit.isEmpty())n else "$n ${k.unit}"
}
private fun label(k:TankMetric,f:TankEvolution)=if(k==TankMetric.DAMAGE)when{f.drones->"Drone impact";f.melee->"Ram impact";else->"Bullet damage"}else k.label
private fun better(k:TankMetric,a:Float,b:Float)=if(k in listOf(TankMetric.RELOAD,TankMetric.DRONE_REPLACE,TankMetric.SHIELD,TankMetric.REGEN))b<a else b>a

/** Reusable responsive, bounded-height text and grid sizing. No scrolling
 * is used by upgrade maps, their inspector, or the stats dashboard. */
@Composable
internal fun FitText(value:String,ideal:Float,color:Color,modifier:Modifier=Modifier,bold:Boolean=false,maxLines:Int=1){
    BoxWithConstraints(modifier){
        val fs=LocalDensity.current.fontScale
        val limit=(maxWidth.value/(max(1,value.length).toFloat()*.53f/maxLines)/fs).coerceAtLeast(8f)
        val height=(maxHeight.value/maxLines/1.22f/fs).coerceAtLeast(8f)
        val n=min(ideal,min(limit,height))
        Text(value,(if(bold)Type.headline else Type.caption).copy(fontSize=n.sp,lineHeight=(n*1.17f).sp),color,maxLines=maxLines)
    }
}
@Composable
internal fun SmallButton(text:String,action:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,active:Boolean=false,hold:Boolean=false){
    val c=Theme.colors
    Box(modifier.height(40.dp).clip(RoundedCornerShape(8.dp))
        .background(if(active)c.accent.copy(alpha=.20f) else c.track)
        .border(1.dp,if(active)c.accent else c.line,RoundedCornerShape(8.dp))
        .then(if(hold)Modifier.repeatPurchase(enabled,action) else Modifier.clickable(enabled=enabled,onClick=action)).padding(horizontal=6.dp),contentAlignment=Alignment.Center){
        FitText(text,14f,if(!enabled)c.ink3 else if(active)c.accent else c.ink,bold=true,maxLines=2)
    }
}
@Composable
private fun StatCell(title:String,value:String,modifier:Modifier=Modifier,tint:Color=Theme.colors.ink,prominent:Boolean=false){
    val c=Theme.colors
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(c.raised)
        .padding(horizontal=if(prominent) 14.dp else 6.dp,vertical=if(prominent) 8.dp else 3.dp),
        verticalArrangement=Arrangement.Center){
        FitText(title,if(prominent) 16f else 12f,c.ink2,Modifier.weight(if(prominent) .36f else .46f).fillMaxWidth())
        FitText(value,if(prominent) 32f else 18f,tint,Modifier.weight(if(prominent) .64f else .54f).fillMaxWidth(),bold=true)
    }
}
@Composable
private fun StatGrid(shop:ShopView,modifier:Modifier=Modifier){
    val data=shop.ability?:return
    val metrics=TankMetric.entries.filter{it!=TankMetric.HP&&it!=TankMetric.MAX_HP&&data.metrics[it.ordinal].isFinite()}
    BoxWithConstraints(modifier.fillMaxSize()){
        // Select the number of columns that maximizes the smaller dimension
        // of a metric cell. All supported metrics fit the same viewport.
        val n=metrics.size.coerceAtLeast(1)
        val cols=(2..min(6,n).coerceAtLeast(2)).maxByOrNull{k->
            val rows=(n+k-1)/k
            min(maxWidth.value/k/2.5f,maxHeight.value/rows)
        }?:2
        val rows=metrics.chunked(cols)
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(4.dp)){
            for(row in rows){
                Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(k in row)StatCell(label(k,shop.frame),fmt(k,data.metrics[k.ordinal]),Modifier.weight(1f).fillMaxHeight())
                    repeat(cols-row.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}
@Composable
private fun TankHero(shop:ShopView,modifier:Modifier=Modifier){
    val c=Theme.colors;val data=shop.ability
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(c.surface).padding(10.dp),horizontalAlignment=Alignment.CenterHorizontally){
        FitText(shop.frame.label,22f,c.ink,Modifier.fillMaxWidth(),true)
        FitText(shop.character.label+" · Stage "+shop.stage,12f,c.ink2,Modifier.fillMaxWidth())
        TankPreview(shop.character,shop.look,Modifier.weight(1f).fillMaxWidth(),shop.frame,
            projectileRadius=data?.metrics?.get(TankMetric.SIZE.ordinal)?.takeIf{it.isFinite()}?.div(2f)?:TankWeaponGeometry.baseRadius(shop.frame))
        Row(Modifier.fillMaxWidth().height(38.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            StatCell("Health","${shop.hp}/${shop.maxHp}",Modifier.weight(1f).fillMaxHeight(),c.accent)
            val bought=(data?.ranks?.sum()?:0)+(shop.arsenal?.purchaseCount?:0)
            StatCell("Upgrades",bought.toString(),Modifier.weight(1f).fillMaxHeight())
        }
        Spacer(Modifier.height(3.dp))
        val passives=shop.arsenal?.passives
        val owned=passives?.count{it.acquired}?:SkillGraph.count(shop.skillNodes)
        FitText("$owned/${passives?.size?:SkillGraph.COUNT} passives",12f,c.ink2,Modifier.fillMaxWidth())
    }
}
@Composable
fun TankShopStats(shop:ShopView,modifier:Modifier=Modifier){
    val c=Theme.colors
    val data=shop.ability
    if(data==null){Text("Live stats unavailable",Type.subhead,c.ink2);return}
    if(shop.arsenal!=null){
        var detailed by rememberSaveable { mutableStateOf(false) }
        Column(modifier.fillMaxSize().testTag("tank-stats-dashboard"),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if(detailed) StatGrid(shop)
                else {
                    fun metric(key:TankMetric) = fmt(key,data.metrics[key.ordinal])
                    val reload=data.metrics[TankMetric.RELOAD.ordinal]
                    val throughput=when {
                        shop.frame.melee -> "Shield recharge" to metric(TankMetric.SHIELD)
                        shop.frame.drones -> "Drone replacement" to metric(TankMetric.DRONE_REPLACE)
                        else -> "Shots / second" to if(reload.isFinite() && reload>0f) {
                            String.format(Locale.US,"%.2f",1f/reload).trimEnd('0').trimEnd('.')+" shots/s"
                        } else "—"
                    }
                    val critical=if(shop.frame.melee) {
                        listOf("Regeneration per HP" to metric(TankMetric.REGEN),"Pickup radius" to metric(TankMetric.MAGNET))
                    } else listOf(
                        "Critical chance" to metric(TankMetric.CRIT_CHANCE),
                        "Critical damage" to metric(TankMetric.CRIT_POWER),
                    )
                    val stats=listOf(label(TankMetric.DAMAGE,shop.frame) to metric(TankMetric.DAMAGE),throughput)+
                        critical+listOf("Maximum HP" to shop.maxHp.toString(),"Movement speed" to metric(TankMetric.SPEED))
                    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        for(row in stats.chunked(3)) {
                            Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                for((name,value) in row) {
                                    StatCell(name,value,Modifier.weight(1f).fillMaxHeight(),c.accent,prominent=true)
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically) {
                val effects=shop.arsenal.activeEquipment
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for(effect in effects) FitText(effect,12f,c.ink,Modifier.width(214.dp).depotPanel().padding(4.dp),maxLines=2)
                    if(effects.isEmpty()) FitText("Live build stats",12f,c.ink2,Modifier.width(100.dp))
                }
                SmallButton(if(detailed) "Summary" else "All stats",{detailed=!detailed},Modifier.width(81.dp))
            }
        }
        return
    }
    Column(modifier.fillMaxSize()){
    Text("Build stats · temporary combat buffs excluded",Type.caption,c.ink2)
    BoxWithConstraints(Modifier.fillMaxSize().testTag("tank-stats-dashboard")){
        if(maxWidth>=maxHeight*1.35f){
            Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                TankHero(shop,Modifier.weight(.26f).fillMaxHeight())
                StatGrid(shop,Modifier.weight(.74f).fillMaxHeight())
            }
        }else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(7.dp)){
            TankHero(shop,Modifier.weight(.30f).fillMaxWidth())
            StatGrid(shop,Modifier.weight(.70f).fillMaxWidth())
        }
    }
}
}
/** One camera per active run, retained across tabs, stages and overlays. */
class UpgradeMapSession{
    var frame by mutableIntStateOf(-1);private set
    var camera by mutableStateOf(UpgradeMapCamera())
    var selected by mutableIntStateOf(-1)
    fun useFrame(f:TankEvolution){if(frame!=f.ordinal){frame=f.ordinal;camera=UpgradeMapCamera();selected=-1}}
    fun clear(){frame=-1;camera=UpgradeMapCamera();selected=-1}
    companion object{
        val StateSaver=listSaver<UpgradeMapSession,Number>(
            save={listOf(it.frame,it.camera.zoom,it.camera.x,it.camera.y,it.selected)},
            restore={v->UpgradeMapSession().apply{
                when(v.size){
                    5->{
                        frame=v[0].toInt()
                        camera=UpgradeMapCamera(v[1].toFloat(),v[2].toFloat(),v[3].toFloat())
                        selected=v[4].toInt()
                    }
                    // Builds 59–60 saved a frame, a family and the selected upgrade.
                    3->{frame=v[0].toInt();selected=v[2].toInt()}
                }
            }})
    }
}
@Composable
fun rememberUpgradeMapSession()=rememberSaveable(saver=UpgradeMapSession.StateSaver){UpgradeMapSession()}

@Composable
private fun UpgradeCanvas(shop:ShopView,map:UpgradeNetwork,camera:UpgradeMapCamera,selected:Int,onCamera:(UpgradeMapCamera)->Unit,onInspect:(Int)->Unit,modifier:Modifier=Modifier){
    val c=Theme.colors;val data=shop.ability?:return
    val art=remember{TankArt()}
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=Typeface.DEFAULT_BOLD;textAlign=Paint.Align.CENTER}}
    val liveCam by rememberUpdatedState(camera)
    val liveMap by rememberUpdatedState(map)
    val liveInspect by rememberUpdatedState(onInspect)
    val moveCamera by rememberUpdatedState(onCamera)
    var viewport by remember{mutableStateOf(IntSize.Zero)}
    val offers=shop.offers.filter{!it.empty&&!it.maxed}.associateBy{it.upgradeId}
    val pulse=remember{Animatable(0f)}
    var previous by remember(shop.frame){mutableStateOf(data.ranks.copyOf())}
    var acquired by remember(shop.frame){mutableStateOf(emptySet<Pair<Int,Int>>())}
    LaunchedEffect(data.ranks.toList()){
        acquired=buildSet{for(id in data.ranks.indices)for(rank in (previous[id]+1)..data.ranks[id])add(id to rank)}
        previous=data.ranks.copyOf()
        if(acquired.isNotEmpty()){pulse.snapTo(1f);pulse.animateTo(0f,tween(650))}
    }
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(c.surface)){
        Row(Modifier.fillMaxWidth().padding(4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            fun zoom(f:Float){val w=viewport.width.toFloat();val h=viewport.height.toFloat();moveCamera(liveCam.gesture(w,h,liveMap,w/2,h/2,0f,0f,f))}
            SmallButton("−",{zoom(.75f)},Modifier.width(42.dp))
            SmallButton("+",{zoom(1.33f)},Modifier.width(42.dp))
            SmallButton("Fit",{moveCamera(UpgradeMapCamera())},Modifier.width(48.dp))
            if(offers.isNotEmpty())SmallButton("Offers",{
                val available=offers.values.sortedBy{it.slot}
                val next=available[(available.indexOfFirst{it.upgradeId==selected}+1)%available.size]
                val node=map.lanes.firstOrNull{it.id==next.upgradeId}?.nodes?.getOrNull(data.ranks[next.upgradeId].coerceAtMost(Upgrades.runCap(next.upgradeId)-1))
                if(node!=null){liveInspect(next.upgradeId)}
            },Modifier.width(60.dp))
            FitText("${(camera.zoom*100).roundToInt()}% · ${shop.frame.label}",12f,c.ink2,Modifier.weight(1f))
            val availability=when {
                offers.isNotEmpty() -> "${offers.values.count{it.affordable}} affordable · ${offers.size}/3 offers"
                data.ranks.indices.none{data.caps[it]>data.ranks[it]} -> "All upgrade ranks owned"
                else -> "Sold out · Reroll for offers"
            }
            FitText(availability,12f,c.accent,Modifier.width(146.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()){
        Canvas(Modifier.fillMaxSize().clipToBounds().onSizeChanged{next->
            if(viewport!=next&&next.width>0&&next.height>0)moveCamera(liveCam.bounded(next.width.toFloat(),next.height.toFloat(),liveMap))
            viewport=next
        }.testTag("upgrade-map")
            .semantics{contentDescription="Upgrade map for ${shop.frame.label}. ${map.nodes.size} ranks. Drag and pinch to zoom."
                customActions=map.lanes.map{lane->CustomAccessibilityAction("Inspect "+Upgrades.cardName(lane.id,shop.frame)){liveInspect(lane.id);true}}}
            .pointerInput(Unit){detectTransformGestures{centroid,pan,z,_->moveCamera(liveCam.gesture(size.width.toFloat(),size.height.toFloat(),liveMap,centroid.x,centroid.y,pan.x,pan.y,z))}}
            .pointerInput(Unit){detectTapGestures{at->liveInspect(liveCam.hit(liveMap,size.width.toFloat(),size.height.toFloat(),at.x,at.y,10.dp.toPx())?:-1)}}){
            val w=size.width;val h=size.height;val scale=camera.scale(w,h,map)
            fun pos(x:Float,y:Float)=Offset(camera.sx(x,w,h,map),camera.sy(y,w,h,map))
            fun text(v:String,at:Offset,sz:Float,tint:Color){
                paint.color=tint.toArgb();paint.textSize=sz;drawContext.canvas.nativeCanvas.drawText(v,at.x,at.y+sz*.34f,paint)
            }
            val r=UpgradeNetwork.NODE_RADIUS*scale
            val hub=pos(0f,0f)
            // Render the exact tested geometry. Shared family arcs are drawn
            // once; separate radial lane entrances never cut across rank chains.
            fun edge(e:UpgradeMapEdge,tint:Color,width:Float)=
                drawLine(tint,pos(e.a.x,e.a.y),pos(e.b.x,e.b.y),width)
            for(b in map.branches){
                val tint=familyColor(b.family,c.dark)
                val joint=pos(b.x,b.y)
                for(segment in b.trunk)edge(segment,tint.copy(alpha=.70f),1.5.dp.toPx())
                drawCircle(tint,3.8f*scale,joint)
                for(lane in b.lanes){
                    val id=lane.id;val owned=data.ranks[id];val cap=data.caps[id];val offer=offers[id]
                    val ready=offer?.affordable==true&&!shop.selfReady&&shop.perkOffers.isEmpty()
                    val offeredTint=offer?.let{rarityColor(it.rarity,c.dark)}?:tint
                    val active=owned>0||offer!=null||id==selected
                    edge(lane.entrance,(if(offer!=null)offeredTint else tint).copy(alpha=if(active).80f else .30f),if(active)1.5.dp.toPx() else .8.dp.toPx())
                    for((index,segment) in lane.rankEdges.withIndex()){
                        val z=lane.nodes[index+1]
                        val rankActive=z.rank<=owned || (offer!=null&&z.rank in (owned+1)..(owned+offer.levels))
                        edge(segment,(if(z.rank>owned&&rankActive)offeredTint else tint).copy(alpha=if(rankActive).85f else .34f),if(rankActive)1.6.dp.toPx() else .8.dp.toPx())
                    }
                    for(n in lane.nodes){
                        val at=pos(n.x,n.y)
                        val own=n.rank<=owned
                        val offered=offer!=null&&n.rank>owned&&n.rank<=owned+offer.levels
                        val col=if(offered)offeredTint else tint
                        if(offered&&ready){drawCircle(col.copy(alpha=.13f),r*1.48f,at);drawCircle(col.copy(alpha=.24f),r*1.22f,at)}
                        drawCircle(if(own)tint.copy(alpha=.88f) else if(offered)col.copy(alpha=if(ready).28f else .10f) else c.ground,r,at)
                        drawCircle(col.copy(alpha=when{own||offered&&ready->1f;offered->.75f;n.rank>cap->.26f;else->.58f}),r,at,style=Stroke(if(id==selected||offered)1.6.dp.toPx() else .8.dp.toPx()))
                        if(r>=2.6.dp.toPx())upgradeGlyph(id,at,r*.62f,if(own)c.ground else col.copy(alpha=if(offered).98f else if(cap<0||n.rank>cap).35f else .84f))
                        if(own&&(id to n.rank) in acquired&&pulse.value>0f)drawCircle(tint.copy(alpha=pulse.value*.75f),r*(1.15f+(1f-pulse.value)*.85f),at,style=Stroke(2.dp.toPx()))
                        if(offered&&offer?.locked==true)drawCircle(c.coin,max(1.5.dp.toPx(),r*.19f),at+Offset(r*.75f,-r*.75f))
                    }
                }
            }
            // Keep the five category labels legible without boxing the map.
            // Resolve close labels in screen coordinates; their branch nodes
            // and camera hit-test positions remain untouched.
            val occupied=mutableListOf<androidx.compose.ui.geometry.Rect>()
            for(b in map.branches){
                val base=pos(b.labelX,b.labelY)
                val title=category(b.family,shop.frame).uppercase()
                val sz=max(8.dp.toPx(),12f*scale)
                paint.textSize=sz
                val half=paint.measureText(title)*.5f+3.dp.toPx()
                val halfH=sz*.72f
                val x=base.x
                val direction=if(base.y>=hub.y)1f else -1f
                var y=base.y
                var box=androidx.compose.ui.geometry.Rect(x-half,y-halfH,x+half,y+halfH)
                repeat(6){
                    if(occupied.any{it.overlaps(box)}){
                        y+=direction*(halfH*2f+2.dp.toPx())
                        box=androidx.compose.ui.geometry.Rect(x-half,y-halfH,x+half,y+halfH)
                    }
                }
                if(occupied.any{it.overlaps(box)})continue
                occupied+=box
                paint.color=c.surface.toArgb()
                paint.style=Paint.Style.STROKE;paint.strokeWidth=2.8.dp.toPx()
                drawContext.canvas.nativeCanvas.drawText(title,x,y+sz*.34f,paint)
                paint.style=Paint.Style.FILL
                text(title,Offset(x,y),sz,familyColor(b.family,c.dark))
            }
            val hr=max(11.dp.toPx(),28f*scale)
            drawCircle(c.ground,hr,hub);drawCircle(c.accent,hr,hub,style=Stroke(1.6.dp.toPx()))
            art.draw(drawContext.canvas.nativeCanvas,hub.x,hub.y,hr*.42f,.8f,-.6f,shop.character,shop.look,c.ink.toArgb(),c.accentFacet.toArgb(),c.ground.toArgb(),evolution=shop.frame,projectileRadius=data.metrics[TankMetric.SIZE.ordinal].takeIf{it.isFinite()}?.div(2f)?:TankWeaponGeometry.baseRadius(shop.frame))
        }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=7.dp,vertical=3.dp),horizontalArrangement=Arrangement.SpaceBetween){
            FitText("${map.ids.sumOf{data.ranks[it]}} owned · ${map.nodes.size} ranks",11f,c.ink2)
            FitText("Drag · Pinch · Filled: owned · Glow: offer",11f,c.ink3)
        }
    }
}

@Composable
private fun UpgradeInspector(shop:ShopView,id:Int,onClose:()->Unit,onBuy:(Int)->Unit,onLock:(Int,Boolean)->Unit,modifier:Modifier=Modifier){
    val c=Theme.colors;val data=shop.ability?:return
    if(id !in 0 until Upgrades.count)return
    val offer=shop.offers.firstOrNull{!it.empty&&it.upgradeId==id}
    val owned=data.ranks[id];val cap=Upgrades.runCap(id)
    val tint=offer?.let{rarityColor(it.rarity,c.dark)}?:familyColor(Upgrades.family(id,shop.frame),c.dark)
    val canBuy=offer!=null&&offer.affordable&&!offer.maxed&&!shop.selfReady&&shop.perkOffers.isEmpty()
    val changed=if(offer!=null)data.forecasts[offer.slot].let{after->TankMetric.entries.filter{
        val a=data.metrics[it.ordinal];val b=after[it.ordinal];b.isFinite()&&(!a.isFinite()||abs(a-b)>.0001f)
    }}else emptyList()
    BoxWithConstraints(modifier.clip(RoundedCornerShape(10.dp)).background(c.surface).border(1.dp,c.line,RoundedCornerShape(10.dp)).padding(8.dp).testTag("upgrade-inspector")){
        val compact=maxHeight<220.dp
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(if(compact)3.dp else 5.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    FitText(Upgrades.cardName(id,shop.frame),18f,c.ink,Modifier.fillMaxWidth(),true)
                    FitText(if(offer==null)"Not offered" else if(UpgradeOffers.hasQuality(id))"${offer.rarity.label} · ${offer.rarity.strengthPercent}% strength"
                        else "${offer.rarity.label} · ${offer.rarity.strengthPercent}% · +${offer.levels} ${if(offer.levels==1)"rank" else "ranks"}",13f,tint,Modifier.fillMaxWidth())
                }
                SmallButton("×",onClose,Modifier.width(40.dp))
            }
            FitText("Rank $owned → ${owned+(offer?.levels?:0)} / $cap",15f,c.ink,Modifier.fillMaxWidth(),true)
            Canvas(Modifier.fillMaxWidth().height(12.dp)){
                val n=cap.coerceAtLeast(1);val gap=2.dp.toPx();val step=min((size.width-gap)/n,13.dp.toPx())
                val rr=min(step*.35f,size.height*.37f)
                for(i in 0 until n){val at=Offset(step*(i+.5f),center.y);val own=i<owned;val active=i in owned until owned+(offer?.levels?:0)
                    drawCircle(if(own)tint else if(active)tint.copy(alpha=.22f) else c.track,rr,at)
                    drawCircle(if(active)tint else c.ink3.copy(alpha=.50f),rr,at,style=Stroke(.8.dp.toPx()))
                }
            }
            val description=if(offer!=null)Upgrades.offerBlurb(id,offer.levels,shop.frame,offer.rarity)
                else if(UpgradeOffers.hasQuality(id))"One rank · effect depends on rarity"
                else Upgrades.cardBlurb(id,1,shop.frame)
            FitText(description,12f,c.ink2,Modifier.fillMaxWidth().height(if(compact)29.dp else 38.dp),maxLines=3)
            if(offer!=null){
                FitText(if(canBuy)"Ready to buy · ${offer.price} coins" else if(offer.maxed)"Rank capped" else if(shop.selfReady)"Waiting for team" else "Requires ${offer.price} coins",12f,if(canBuy)c.accent else c.ink2,Modifier.fillMaxWidth())
                // Forecast grid scales with the available area; action row is always visible.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
                    val cols=if(changed.size>2)2 else 1
                    val rows=changed.chunked(cols)
                    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        if(rows.isEmpty())FitText("No additional stat changes",12f,c.ink2)
                        for(row in rows)Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            for(k in row){
                                val a=data.metrics[k.ordinal];val b=data.forecasts[offer.slot][k.ordinal]
                                StatCell(label(k,shop.frame),"${fmt(k,a)} → ${fmt(k,b)}",Modifier.weight(1f).fillMaxHeight(),if(!a.isFinite()||better(k,a,b))c.accent else c.ink)
                            }
                            repeat(cols-row.size){Spacer(Modifier.weight(1f))}
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    SmallButton(if(offer.locked)"Unlock" else "Lock",{onLock(offer.slot,!offer.locked)},Modifier.weight(.40f),enabled=!shop.selfReady&&!offer.maxed,active=offer.locked)
                    SmallButton("Buy ${offer.price}",{onBuy(offer.slot)},Modifier.weight(.60f),enabled=canBuy,active=canBuy)
                }
            }else{
                FitText(when{
                    data.caps[id]<0 && shop.stage<Upgrades.firstStage(id)->"Unlocks at stage ${Upgrades.firstStage(id)}"
                    data.caps[id]<0->"Locked · complete its Arsenal mission"
                    owned>=data.caps[id]->"Maximum effective rank"
                    else->"Refresh to roll this upgrade."
                },13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=2)
                FitText("Only the three current offers can be purchased.",11f,c.ink3,Modifier.fillMaxWidth(),maxLines=2)
            }
        }
    }
}

@Composable
fun AbilityRankShop(shop:ShopView,onBuy:(Int)->Unit,onLock:(Int,Boolean)->Unit,session:UpgradeMapSession=rememberUpgradeMapSession()){
    if(shop.ability==null)return
    val map=remember(shop.frame){UpgradeNetwork.create(shop.frame)}
    LaunchedEffect(shop.frame){session.useFrame(shop.frame)}
    val camera=if(session.frame==shop.frame.ordinal)session.camera else UpgradeMapCamera()
    val selected=if(session.frame==shop.frame.ordinal)session.selected else -1
    fun choose(id:Int){session.useFrame(shop.frame);session.selected=id}
    fun move(cam:UpgradeMapCamera){session.useFrame(shop.frame);session.camera=cam}
    BackHandler(enabled=selected>=0){session.selected=-1}
    BoxWithConstraints(Modifier.fillMaxSize().testTag("upgrade-network")){
        val inspect=selected in map.ids
        if(maxWidth>=maxHeight*1.35f){
            Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                UpgradeCanvas(shop,map,camera,selected,{move(it)},{choose(it)},Modifier.weight(if(inspect).63f else 1f).fillMaxHeight())
                if(inspect)UpgradeInspector(shop,selected,{session.selected=-1},onBuy,onLock,Modifier.weight(.37f).fillMaxHeight())
            }
        }else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
            UpgradeCanvas(shop,map,camera,selected,{move(it)},{choose(it)},Modifier.weight(if(inspect).54f else 1f).fillMaxWidth())
            if(inspect)UpgradeInspector(shop,selected,{session.selected=-1},onBuy,onLock,Modifier.weight(.46f).fillMaxWidth())
        }
    }
}

/** All reward cards remain mandatory and use the original reward transaction. */
@Composable
private fun RewardChoices(shop:ShopView,onPerk:(Int)->Unit){
    val c=Theme.colors;val choices=shop.perkOffers.filter{it.id!=TankEvolution.STAY_BASIC&&it.name!="Stay Basic"}
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(c.surface).padding(8.dp)){
        val landscape=maxWidth>=maxHeight*1.4f
        val columns=if(landscape)choices.size.coerceAtLeast(1) else min(2,choices.size.coerceAtLeast(1))
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
            FitText(if(choices.any{it.evolution!=null})"Choose your tank evolution" else "Choose your boss reward",18f,c.ink,Modifier.fillMaxWidth(),true)
            for(row in choices.chunked(columns))Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(offer in row)Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.raised).border(1.dp,c.perk,RoundedCornerShape(10.dp)).padding(7.dp)){
                    FitText(offer.name,16f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                    if(offer.evolution!=null)EvolutionTankPreview(shop.character,shop.look,offer.evolution,Modifier.weight(.64f).fillMaxWidth().padding(vertical=3.dp))
                    FitText(offer.blurb,13f,c.ink2,Modifier.weight(if(offer.evolution==null)1f else .36f).fillMaxWidth(),maxLines=5)
                    SmallButton(if(offer.evolution!=null)"Evolve" else "Take",{onPerk(offer.id)},Modifier.fillMaxWidth(),enabled=!shop.selfReady,active=true)
                }
                repeat(columns-row.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}

/** Full-window alternative to the original card shop. The existing passive
 * screen is embedded unchanged; only its redundant navigation header is hidden. */
@Composable
fun UpgradeWorkspace(shop:ShopView,vibrate:Boolean,onBuy:(Int)->Unit,onHeal:()->Unit,onReroll:()->Unit,onNext:()->Unit,
    onPerk:(Int)->Unit,onLock:(Int,Boolean)->Unit,onSkill:(Int)->Unit,onSave:()->Unit,onDev:(()->Unit)?=null,session:UpgradeMapSession=rememberUpgradeMapSession(),xpNotice:String=""){
    val c=Theme.colors;val view=LocalView.current
    fun feedback(){if(vibrate)view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)}
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var offers by rememberSaveable{mutableStateOf(false)}
    var exit by rememberSaveable{mutableStateOf(false)}
    val pending=shop.perkOffers.isNotEmpty()
    val arsenal=shop.arsenal!=null
    val tabs=listOf(if(pending && !arsenal)"Boss reward" else "Skills","Passives","Stats")
    BackHandler{if(exit)exit=false else if(tab!=0)tab=0 else if(session.selected>=0)session.selected=-1 else if(offers)offers=false else exit=true}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal=8.dp,vertical=5.dp).testTag("upgrade-workspace"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            val wide=!arsenal && maxWidth>=610.dp
            val summary:@Composable RowScope.()->Unit={
                if (shop.coop && !shop.devPreview) SmallButton("Save co-op run",{exit=true},Modifier.width(100.dp))
                else SmallButton(if(arsenal) "Pause" else "Exit",{exit=true},Modifier.width(if(arsenal) 62.dp else 51.dp))
                Column(Modifier.weight(1f)){
                    FitText(if(shop.rehearsalBossStage>0)"Prep ${shop.stage} · Boss ${shop.rehearsalBossStage}" else if(shop.devPreview)"TEST · Stage ${shop.stage}" else "Stage ${shop.stage} cleared",16f,c.ink,Modifier.fillMaxWidth(),true)
                    if(xpNotice.isNotEmpty())FitText(xpNotice,11f,c.accent,Modifier.fillMaxWidth())
                    FitText("${shop.hp}/${shop.maxHp} HP"+if(shop.coop)" · ${shop.readyCount}/${shop.teamSize} ready" else "",12f,c.ink2,Modifier.fillMaxWidth())
                }
                CoinAmount(shop.coins,style=Type.headline)
                if(onDev!=null)SmallButton("Dev",onDev,Modifier.width(42.dp))
            }
            if(wide)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp),content=summary)
                Segmented(tabs,tab,{tab=it;feedback()},Modifier.weight(1.2f))
            }else Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp),content=summary)
                Segmented(tabs,tab,{tab=it;feedback()})
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()){
            when{
                exit->Column(Modifier.fillMaxSize().background(c.surface,RoundedCornerShape(10.dp)).padding(12.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                    Text(if(shop.devPreview)"Leave this test run?" else if(shop.coop)"Save and stop for everyone?" else "Save this shop and return home?",Type.headline,c.ink)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        SecondaryButton("Cancel",{exit=false})
                        PrimaryButton(if(shop.devPreview)"Exit trial" else if(shop.coop)"Save co-op run" else "Save & Exit",onSave)
                    }
                }
                pending && tab==0->RewardChoices(shop){feedback();onPerk(it)}
                tab==1->if(shop.arsenal!=null)ArsenalPassives(shop.arsenal,!shop.selfReady){feedback();onSkill(it)}
                    else SkillTreeScreen(shop.stage,shop.skillNodes,shop.coins,!shop.selfReady,{feedback();onSkill(it)},{tab=0},"Shop",embedded=true,runLayers=shop.runLayers)
                tab==2->TankShopStats(shop)
                shop.arsenal!=null && !offers -> ArsenalTraining(shop.arsenal,!shop.selfReady){feedback();onSkill(it)}
                else->AbilityRankShop(shop,{feedback();onBuy(it)},{slot,v->feedback();onLock(slot,v)},session)
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
            if(pending){
                val skip=shop.perkOffers.firstOrNull{it.id==TankEvolution.STAY_BASIC||it.name=="Stay Basic"}
                if(skip!=null)SmallButton("Stay Basic",{feedback();onPerk(skip.id)},Modifier.weight(1f),enabled=!shop.selfReady)
                else FitText("Choose one reward",15f,c.perk,Modifier.weight(1f))
            }else{
                if(arsenal && tab==0) SmallButton(if(offers) "Training" else "Offers",
                    {offers=!offers;feedback()},Modifier.weight(.85f),enabled=!exit,active=offers)
                SmallButton("Heal +${shop.healAmount} · ${shop.healPrice} · ${shop.healsLeft} left",{feedback();onHeal()},Modifier.weight(1.25f),shop.canHeal&&!shop.selfReady&&!exit)
                val allLocked=shop.offers.size==SHOP_SLOTS && shop.offers.all{it.locked && !it.maxed}
                val finished=shop.ability?.let{data->data.ranks.indices.none{data.caps[it]>data.ranks[it]}}==true
                if(!arsenal || (offers && tab==0)) SmallButton(if(allLocked)"Unlock an offer" else if(finished)"All ranks complete" else if(shop.rerollPrice==0)"Reroll · FREE (${shop.freeRefreshesLeft})" else "Reroll · ${shop.rerollPrice}",{feedback();onReroll()},Modifier.weight(1f),shop.canReroll&&!shop.selfReady&&!exit)
            }
            SmallButton(if(shop.selfReady)"Not Ready" else if(shop.coop)"Ready" else if(shop.rehearsalBossStage==shop.stage+1)"Fight boss" else if(shop.rehearsalBossStage>0)"Next shop" else if(arsenal)"Continue · Stage ${shop.stage+1}" else "Next Stage",{feedback();onNext()},Modifier.weight(.95f),(!pending||shop.selfReady)&&!exit,active=true)
        }
    }
}
