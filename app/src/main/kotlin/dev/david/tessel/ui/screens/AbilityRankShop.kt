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
private fun glyph(id:Int):String=when(id){
    Upgrades.DAMAGE,Upgrades.RESERVE_POWER,Upgrades.CORE_BREAKER,Upgrades.DRONE_POWER,Upgrades.DRONE_RELAY->"ϟ"
    Upgrades.FIRE_RATE,Upgrades.CANNON_CYCLE,Upgrades.PHASE_CAPACITOR->"»"
    Upgrades.PIERCE->"↦"
    Upgrades.CALIBER,Upgrades.CANNON_PAYLOAD->"◎"
    Upgrades.RANGE->"⊕"
    Upgrades.SPEED,Upgrades.AFTERBURNER,Upgrades.RESERVE_DRIVE->"⇈"
    Upgrades.MAX_HEALTH,Upgrades.RESERVE_HULL,Upgrades.GUARDIAN_KIT,Upgrades.TITAN_PLATING->"◇"
    Upgrades.REGEN,Upgrades.HEAL_POWER,Upgrades.FIELD_MEDIC->"+"
    Upgrades.WEALTH->"●"
    Upgrades.MAGNET,Upgrades.SCAVENGER->"∪"
    Upgrades.RAM_DAMAGE->"➤"
    Upgrades.SHIELD_RECHARGE->"⬡"
    Upgrades.CRITICAL_CHANCE,Upgrades.CRITICAL_DAMAGE->"✦"
    else->"·"
}
private fun fmt(k:TankMetric,v:Float):String{
    if(!v.isFinite())return "—"
    val n=String.format(Locale.US,"%.2f",v).trimEnd('0').trimEnd('.')
    return if(k.unit.isEmpty())n else "$n ${k.unit}"
}
private fun label(k:TankMetric,f:TankEvolution)=if(k==TankMetric.DAMAGE)when{f.drones->"Drone impact";f.melee->"Ram impact";else->"Shot damage"}else k.label
private fun better(k:TankMetric,a:Float,b:Float)=if(k in listOf(TankMetric.RELOAD,TankMetric.DRONE_REPLACE,TankMetric.SHIELD,TankMetric.REGEN))b<a else b>a

/** Reusable responsive, bounded-height text and grid sizing. No scrolling
 * is used by upgrade maps, their inspector, or the stats dashboard. */
@Composable
private fun FitText(value:String,ideal:Float,color:Color,modifier:Modifier=Modifier,bold:Boolean=false,maxLines:Int=1){
    BoxWithConstraints(modifier){
        val fs=LocalDensity.current.fontScale
        val limit=(maxWidth.value/(max(1,value.length).toFloat()*.53f/maxLines)/fs).coerceAtLeast(8f)
        val height=(maxHeight.value/maxLines/1.22f/fs).coerceAtLeast(8f)
        val n=min(ideal,min(limit,height))
        Text(value,(if(bold)Type.headline else Type.caption).copy(fontSize=n.sp,lineHeight=(n*1.17f).sp),color,maxLines=maxLines)
    }
}
@Composable
private fun SmallButton(text:String,action:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,active:Boolean=false){
    val c=Theme.colors
    Box(modifier.height(40.dp).clip(RoundedCornerShape(8.dp))
        .background(if(active)c.accent.copy(alpha=.20f) else c.track)
        .border(1.dp,if(active)c.accent else c.line,RoundedCornerShape(8.dp))
        .clickable(enabled=enabled,onClick=action).padding(horizontal=6.dp),contentAlignment=Alignment.Center){
        FitText(text,14f,if(!enabled)c.ink3 else if(active)c.accent else c.ink,bold=true,maxLines=2)
    }
}
@Composable
private fun StatCell(title:String,value:String,modifier:Modifier=Modifier,tint:Color=Theme.colors.ink){
    val c=Theme.colors
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(c.raised).padding(horizontal=6.dp,vertical=3.dp),verticalArrangement=Arrangement.Center){
        FitText(title,12f,c.ink2,Modifier.weight(.46f).fillMaxWidth())
        FitText(value,18f,tint,Modifier.weight(.54f).fillMaxWidth(),bold=true)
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
            StatCell("Upgrades",(data?.ranks?.sum()?:0).toString(),Modifier.weight(1f).fillMaxHeight())
        }
        Spacer(Modifier.height(3.dp))
        FitText("${SkillGraph.count(shop.skillNodes)}/60 passives",12f,c.ink2,Modifier.fillMaxWidth())
    }
}
@Composable
fun TankShopStats(shop:ShopView,modifier:Modifier=Modifier){
    val c=Theme.colors
    if(shop.ability==null){Text("Live stats unavailable",Type.subhead,c.ink2);return}
    BoxWithConstraints(modifier.fillMaxSize().testTag("tank-stats-dashboard")){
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
@Composable
private fun OfferChip(offer:ShopOffer,selected:Boolean,onClick:()->Unit,modifier:Modifier=Modifier){
    val c=Theme.colors;val tint=rarityColor(offer.rarity,c.dark)
    Column(modifier.height(47.dp).clip(RoundedCornerShape(8.dp)).background(c.raised)
        .border(if(selected)2.dp else 1.dp,if(offer.empty)c.line else tint,RoundedCornerShape(8.dp))
        .clickable(enabled=!offer.empty,onClick=onClick).padding(horizontal=7.dp,vertical=4.dp)){
        FitText(if(offer.empty)"Sold / empty" else offer.name,14f,c.ink,Modifier.weight(1f).fillMaxWidth(),true)
        FitText(if(offer.empty)"—" else "${offer.rarity.label} +${offer.levels} · ${offer.price} coins${if(offer.locked)" · Locked" else ""}",
            12f,if(offer.empty)c.ink3 else if(offer.affordable)tint else c.ink2,Modifier.weight(1f).fillMaxWidth())
    }
}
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
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(c.surface)){
        Row(Modifier.fillMaxWidth().padding(4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            fun zoom(f:Float){val w=viewport.width.toFloat();val h=viewport.height.toFloat();moveCamera(liveCam.gesture(w,h,liveMap,w/2,h/2,0f,0f,f))}
            SmallButton("−",{zoom(.75f)},Modifier.width(42.dp))
            SmallButton("+",{zoom(1.33f)},Modifier.width(42.dp))
            SmallButton("Fit",{moveCamera(UpgradeMapCamera())},Modifier.width(48.dp))
            FitText("${(camera.zoom*100).roundToInt()}% · ${shop.frame.label}",12f,c.ink2,Modifier.weight(1f))
            FitText("${offers.size}/3 offers",12f,c.accent,Modifier.width(78.dp))
        }
        Canvas(Modifier.weight(1f).fillMaxWidth().onSizeChanged{viewport=it}.testTag("upgrade-map")
            .semantics{contentDescription="Upgrade map for ${shop.frame.label}. ${map.nodes.size} ranks. Drag and pinch to zoom."
                customActions=map.lanes.map{lane->CustomAccessibilityAction("Inspect "+Upgrades.cardName(lane.id,shop.frame)){liveInspect(lane.id);true}}}
            .pointerInput(Unit){detectTransformGestures{centroid,pan,z,_->moveCamera(liveCam.gesture(size.width.toFloat(),size.height.toFloat(),liveMap,centroid.x,centroid.y,pan.x,pan.y,z))}}
            .pointerInput(Unit){detectTapGestures{at->liveInspect(liveCam.hit(liveMap,size.width.toFloat(),size.height.toFloat(),at.x,at.y,10.dp.toPx())?:-1)}}){
            val w=size.width;val h=size.height;val scale=camera.scale(w,h,map)
            fun pos(x:Float,y:Float)=Offset(camera.sx(x,w,h,map),camera.sy(y,w,h,map))
            fun text(v:String,at:Offset,sz:Float,tint:Color){
                if(at.x< -100f||at.x>w+100f||at.y< -20f||at.y>h+20f)return
                paint.color=tint.toArgb();paint.textSize=sz;drawContext.canvas.nativeCanvas.drawText(v,at.x,at.y+sz*.34f,paint)
            }
            val r=UpgradeNetwork.NODE_RADIUS*scale
            val hub=pos(0f,0f)
            // Category bands and orthogonal spines, behind all independent chains.
            for(b in map.branches){
                val tint=familyColor(b.family,c.dark)
                val outer=map.width*.5f-12f
                val x0=if(b.side<0)-outer else 87f
                val x1=if(b.side<0)-87f else outer
                val tl=pos(x0,b.top);val br=pos(x1,b.bottom)
                drawRoundRect(tint.copy(alpha=.045f),tl,Size(br.x-tl.x,br.y-tl.y),androidx.compose.ui.geometry.CornerRadius(10f*scale))
                drawRoundRect(tint.copy(alpha=.16f),tl,Size(br.x-tl.x,br.y-tl.y),androidx.compose.ui.geometry.CornerRadius(10f*scale),style=Stroke(.8.dp.toPx()))
                val bus=pos(b.side*UpgradeNetwork.BUS_X,b.hubY)
                val joint=pos(b.side*65f,b.hubY)
                drawLine(tint.copy(alpha=.32f),hub,pos(b.side*65f,0f),1.dp.toPx())
                drawLine(tint.copy(alpha=.32f),pos(b.side*65f,0f),joint,1.dp.toPx())
                drawLine(tint.copy(alpha=.45f),joint,bus,1.dp.toPx())
                drawLine(tint.copy(alpha=.40f),pos(b.side*UpgradeNetwork.BUS_X,min(b.hubY,b.lanes.first().labelY)),pos(b.side*UpgradeNetwork.BUS_X,max(b.hubY,b.lanes.last().labelY)),1.dp.toPx())
                drawCircle(tint,3.8f*scale,bus)
                text(category(b.family,shop.frame).uppercase(),pos(b.side*(UpgradeNetwork.FIRST_X+220f),b.top+25f),28f*scale,tint)
                for(lane in b.lanes){
                    val id=lane.id;val owned=data.ranks[id];val cap=data.caps[id];val offer=offers[id]
                    val ready=offer?.affordable==true&&!shop.selfReady&&shop.perkOffers.isEmpty()
                    val offeredTint=offer?.let{rarityColor(it.rarity,c.dark)}?:tint
                    val first=lane.nodes.first()
                    val from=pos(b.side*UpgradeNetwork.BUS_X,lane.labelY)
                    val to=pos(first.x,first.y)
                    drawLine(tint.copy(alpha=if(owned>0||ready).74f else .25f),from,to,if(owned>0||ready)1.6.dp.toPx() else .8.dp.toPx())
                    // The lane label is opaque, so its connecting line never crosses text.
                    val label=Upgrades.cardName(id,shop.frame)
                    val labelPos=pos(lane.labelX,lane.labelY)
                    val labelSize=min(19f,160f/(label.length.coerceAtLeast(1)*.54f))*scale
                    val labelW=174f*scale;val labelH=38f*scale
                    drawRoundRect(c.surface, labelPos-Offset(labelW/2f,labelH/2f),Size(labelW,labelH),androidx.compose.ui.geometry.CornerRadius(5f*scale))
                    text(label,labelPos,labelSize,if(ready)offeredTint else if(id==selected)c.ink else tint.copy(alpha=.93f))
                    for((a,z) in lane.nodes.zipWithNext()){
                        val active=z.rank<=owned || (offer!=null&&z.rank in (owned+1)..(owned+offer.levels))
                        drawLine((if(z.rank>owned&&active)offeredTint else tint).copy(alpha=if(active).75f else .24f),pos(a.x,a.y),pos(z.x,z.y),if(active)1.6.dp.toPx() else .8.dp.toPx())
                    }
                    for(n in lane.nodes){
                        val at=pos(n.x,n.y)
                        if(at.x+r<0||at.x-r>w||at.y+r<0||at.y-r>h)continue
                        val own=n.rank<=owned
                        val offered=offer!=null&&n.rank>owned&&n.rank<=owned+offer.levels
                        val col=if(offered)offeredTint else tint
                        if(offered&&ready){drawCircle(col.copy(alpha=.13f),r*1.48f,at);drawCircle(col.copy(alpha=.24f),r*1.22f,at)}
                        drawCircle(if(own)tint.copy(alpha=.88f) else if(offered)col.copy(alpha=if(ready).28f else .10f) else c.ground,r,at)
                        drawCircle(col.copy(alpha=when{own||offered&&ready->1f;offered->.75f;n.rank>cap->.16f;else->.43f}),r,at,style=Stroke(if(id==selected||offered)1.6.dp.toPx() else .8.dp.toPx()))
                        if(r>=3.dp.toPx())text(glyph(id),at,r*1.12f,if(own)c.ground else col.copy(alpha=if(offered).98f else if(n.rank>cap).22f else .62f))
                        if(offered&&offer?.locked==true)drawCircle(c.coin,max(1.5.dp.toPx(),r*.19f),at+Offset(r*.75f,-r*.75f))
                    }
                }
            }
            val hr=max(12.dp.toPx(),47f*scale)
            drawCircle(c.ground,hr,hub);drawCircle(c.accent,hr,hub,style=Stroke(1.6.dp.toPx()))
            art.draw(drawContext.canvas.nativeCanvas,hub.x,hub.y,hr*.42f,.8f,-.6f,shop.character,shop.look,c.ink.toArgb(),c.accentFacet.toArgb(),c.ground.toArgb(),evolution=shop.frame)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=7.dp,vertical=3.dp),horizontalArrangement=Arrangement.SpaceBetween){
            FitText("${data.ranks.sum()} ranks owned · ${map.nodes.size} shown",11f,c.ink2)
            FitText("Drag · Pinch · Tap a rank",11f,c.ink3)
        }
    }
}

@Composable
private fun UpgradeInspector(shop:ShopView,id:Int,onClose:()->Unit,onBuy:(Int)->Unit,onLock:(Int,Boolean)->Unit,modifier:Modifier=Modifier){
    val c=Theme.colors;val data=shop.ability?:return
    if(id !in 0 until Upgrades.count)return
    val offer=shop.offers.firstOrNull{!it.empty&&it.upgradeId==id}
    val owned=data.ranks[id];val cap=Upgrades.runCap(id)
    val tint=offer?.let{rarityColor(it.rarity,c.dark)}?:familyColor(Upgrades.of(id).family,c.dark)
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
                    FitText(if(offer==null)"Not offered" else "${offer.rarity.label} · +${offer.levels} ranks",13f,tint,Modifier.fillMaxWidth())
                }
                SmallButton("×",onClose,Modifier.width(40.dp))
            }
            FitText("Rank $owned → ${owned+(offer?.levels?:0)} / $cap",15f,c.ink,Modifier.fillMaxWidth(),true)
            FitText(Upgrades.cardBlurb(id,offer?.levels?.coerceAtLeast(1)?:1,shop.frame),12f,c.ink2,Modifier.fillMaxWidth().height(if(compact)29.dp else 38.dp),maxLines=3)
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
                FitText(if(owned>=data.caps[id])"Maximum effective rank" else "Refresh to roll this upgrade.",13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=2)
                FitText("Only the three current offers can be purchased.",11f,c.ink3,Modifier.fillMaxWidth(),maxLines=2)
            }
        }
    }
}

@Composable
fun AbilityRankShop(shop:ShopView,onBuy:(Int)->Unit,onLock:(Int,Boolean)->Unit){
    val data=shop.ability?:return
    val ids=(0 until Upgrades.count).filter{data.caps[it]>=0}
    val offerIds=shop.offers.filter{!it.empty&&it.upgradeId>=0}.map{it.upgradeId}.toSet()
    val map=remember(shop.frame,ids,offerIds){UpgradeNetwork.create(shop.frame,data.caps,offerIds)}
    var selected by rememberSaveable(shop.frame){mutableIntStateOf(-1)}
    var camera by remember(shop.frame,ids){mutableStateOf(UpgradeMapCamera())}
    LaunchedEffect(map.ids){if(selected !in map.ids)selected=-1}
    fun choose(id:Int,focus:Boolean=false){
        selected=id
        if(focus){
            val lane=map.lanes.firstOrNull{it.id==id}?:return
            val n=lane.nodes.getOrNull(data.ranks[id].coerceAtMost(lane.nodes.lastIndex))?:return
            camera=UpgradeMapCamera(2.6f,n.x,n.y)
        }
    }
    BackHandler(enabled=selected>=0){selected=-1}
    Column(Modifier.fillMaxSize().testTag("upgrade-network"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            for(offer in shop.offers)OfferChip(offer,selected==offer.upgradeId,{choose(offer.upgradeId,true)},Modifier.weight(1f))
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
            val inspect=selected in map.ids
            if(inspect&&maxWidth>=maxHeight*1.35f){
                Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    UpgradeCanvas(shop,map,camera,selected,{camera=it},{choose(it)},Modifier.weight(.63f).fillMaxHeight())
                    UpgradeInspector(shop,selected,{selected=-1},onBuy,onLock,Modifier.weight(.37f).fillMaxHeight())
                }
            }else if(inspect){
                Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    UpgradeCanvas(shop,map,camera,selected,{camera=it},{choose(it)},Modifier.weight(.54f).fillMaxWidth())
                    UpgradeInspector(shop,selected,{selected=-1},onBuy,onLock,Modifier.weight(.46f).fillMaxWidth())
                }
            }else UpgradeCanvas(shop,map,camera,selected,{camera=it},{choose(it)},Modifier.fillMaxSize())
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
                    if(offer.evolution!=null)TankPreview(shop.character,shop.look,Modifier.weight(.46f).fillMaxWidth(),offer.evolution)
                    FitText(offer.blurb,13f,c.ink2,Modifier.weight(if(offer.evolution==null)1f else .54f).fillMaxWidth(),maxLines=5)
                    SmallButton(if(offer.evolution!=null)"Evolve" else "Take",{onPerk(offer.slot)},Modifier.fillMaxWidth(),enabled=!shop.selfReady,active=true)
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
    onPerk:(Int)->Unit,onLock:(Int,Boolean)->Unit,onSkill:(Int)->Unit,onSave:()->Unit,onCards:()->Unit,onDev:(()->Unit)?=null){
    val c=Theme.colors;val view=LocalView.current
    fun feedback(){if(vibrate)view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)}
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var exit by rememberSaveable{mutableStateOf(false)}
    val pending=shop.perkOffers.isNotEmpty()
    BackHandler{if(exit)exit=false else if(tab!=0)tab=0 else exit=true}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal=8.dp,vertical=5.dp).testTag("upgrade-workspace"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            val wide=maxWidth>=610.dp
            val summary:@Composable RowScope.()->Unit={
                SmallButton("Exit",{exit=true},Modifier.width(51.dp))
                Column(Modifier.weight(1f)){
                    FitText(if(shop.devPreview)"TEST · Stage ${shop.stage}" else "Stage ${shop.stage} cleared",16f,c.ink,Modifier.fillMaxWidth(),true)
                    FitText("${shop.hp}/${shop.maxHp} HP"+if(shop.coop)" · ${shop.readyCount}/${shop.teamSize} ready" else "",12f,c.ink2,Modifier.fillMaxWidth())
                }
                CoinAmount(shop.coins,style=Type.headline)
                if(onDev!=null)SmallButton("Dev",onDev,Modifier.width(42.dp))
                SmallButton("Cards",onCards,Modifier.width(55.dp))
            }
            if(wide)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp),content=summary)
                Segmented(listOf("Upgrades","Passives","Stats"),tab,{tab=it;feedback()},Modifier.weight(1.2f))
            }else Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp),content=summary)
                Segmented(listOf("Upgrades","Passives","Stats"),tab,{tab=it;feedback()})
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()){
            when{
                exit->Column(Modifier.fillMaxSize().background(c.surface,RoundedCornerShape(10.dp)).padding(12.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                    Text(if(shop.devPreview)"Leave this test run?" else if(shop.coop)"Save and stop for everyone?" else "Save this shop and return home?",Type.headline,c.ink)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        SecondaryButton("Cancel",{exit=false})
                        PrimaryButton(if(shop.devPreview)"Exit trial" else "Save & Exit",onSave)
                    }
                }
                pending->RewardChoices(shop){feedback();onPerk(it)}
                tab==1->SkillTreeScreen(shop.stage,shop.skillNodes,shop.coins,!shop.selfReady,{feedback();onSkill(it)},{tab=0},"Shop",embedded=true)
                tab==2->TankShopStats(shop)
                else->AbilityRankShop(shop,{feedback();onBuy(it)},{slot,v->feedback();onLock(slot,v)})
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
            if(pending){
                val skip=shop.perkOffers.firstOrNull{it.id==TankEvolution.STAY_BASIC||it.name=="Stay Basic"}
                if(skip!=null)SmallButton("Stay Basic",{feedback();onPerk(skip.slot)},Modifier.weight(1f),enabled=!shop.selfReady)
                else FitText("Choose one reward",15f,c.perk,Modifier.weight(1f))
            }else{
                SmallButton("Heal +${shop.healAmount} · ${shop.healPrice} · ${shop.healsLeft} left",{feedback();onHeal()},Modifier.weight(1.25f),shop.canHeal&&!shop.selfReady&&!exit)
                SmallButton(if(shop.rerollPrice==0)"Reroll · FREE (${shop.freeRefreshesLeft})" else "Reroll · ${shop.rerollPrice}",{feedback();onReroll()},Modifier.weight(1f),shop.canReroll&&!shop.selfReady&&!exit)
            }
            SmallButton(if(shop.selfReady)"Waiting" else if(shop.coop)"Ready" else "Next Stage",{feedback();onNext()},Modifier.weight(.95f),!pending&&!shop.selfReady&&!exit,active=true)
        }
    }
}
