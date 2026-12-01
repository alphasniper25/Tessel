package dev.david.tessel.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.theme.Theme
import kotlin.math.*

@Composable
fun GeneralPassiveTreeScreen(ledger:Ledger,onGold:(Int)->Unit,onLayer:(GeneralTrack)->Unit,onRank:(GeneralTrack)->Unit,onBack:()->Unit,onTanks:()->Unit={},onPrestige:((Int)->Boolean)?=null,bulk:(()->Int)?=null,onCore:(()->Boolean)?=null){
    AdaptiveMenu{GeneralPassiveContent(ledger,onGold,onLayer,onRank,onBack,onTanks,onPrestige,bulk,onCore)}
}
@Composable
private fun GeneralPassiveContent(ledger:Ledger,onGold:(Int)->Unit,onLayer:(GeneralTrack)->Unit,onRank:(GeneralTrack)->Unit,onBack:()->Unit,onTanks:()->Unit,onPrestige:((Int)->Boolean)?,bulk:(()->Int)?,onCore:(()->Boolean)?){
    val c=Theme.colors;val goldTint=depotTint(DepotCurrency.GOLD);val gemTint=depotTint(DepotCurrency.GEMS)
    var prestige by rememberSaveable{mutableStateOf(false)}
    var showMissing by rememberSaveable{mutableStateOf(false)}
    if(prestige&&onPrestige!=null)PrestigeDialog(ledger,null,onPrestige,missing={showMissing=true;prestige=false}){prestige=false}
    val mask=ledger.researchSkills
    val ranks=GeneralTrack.entries.map{ledger.rank(it)}
    val gates=GeneralTrack.entries.map{ledger.gates(it)}
    var section by rememberSaveable{mutableIntStateOf(-1)}
    var page by rememberSaveable{mutableIntStateOf(-1)}
    var selected by rememberSaveable{mutableStateOf<String?>(null)}
    val focusTrack=GeneralTrack.entries.getOrNull(section)
    val map=remember(ranks,gates,focusTrack,page){GeneralMap.create(ranks,gates,if(page>=0)focusTrack else null,page.coerceAtLeast(0))}
    var zoom by rememberSaveable{mutableFloatStateOf(1f)}
    var cx by rememberSaveable{mutableFloatStateOf(0f)}
    var cy by rememberSaveable{mutableFloatStateOf(0f)}
    var viewport by remember{mutableStateOf(IntSize.Zero)}
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=Typeface.DEFAULT_BOLD}}
    val colors=listOf(Color(0xFF61CDBC),Color(0xFFBEA4ED),Color(0xFFEAC46C),Color(0xFFE59B9B),Color(0xFF80BFFF),Color(0xFFFFAD78))
    fun base(w:Float,h:Float)=min(w/2300f,h/1380f).coerceAtLeast(.0001f)
    fun scale(w:Float,h:Float)=base(w,h)*zoom
    fun clamp(w:Float,h:Float){if(w<=0||h<=0)return;cx=cx.coerceIn(map.minX-w/scale(w,h)*.15f,map.maxX+w/scale(w,h)*.15f);cy=cy.coerceIn(map.minY-h/scale(w,h)*.15f,map.maxY+h/scale(w,h)*.15f)}
    fun fitAll(){val w=viewport.width.toFloat();val h=viewport.height.toFloat();if(w<=0||h<=0)return
        cx=(map.minX+map.maxX)/2;cy=(map.minY+map.maxY)/2;zoom=(min(w/(map.maxX-map.minX),h/(map.maxY-map.minY))/base(w,h)).coerceIn(.00005f,8f)}
    var centered by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(viewport){
        if(!centered && viewport.width>0 && viewport.height>0){
            val core=map.points.filter{it.core!=null || (it.gate && it.layer==0)}
            val w=viewport.width.toFloat();val h=viewport.height.toFloat()
            val extentX=core.maxOf{abs(it.x)}+65f;val extentY=core.maxOf{abs(it.y)}+65f
            zoom=min(w/(2*extentX),h/(2*extentY))/base(w,h)
            centered=true
        }
    }
    fun jump(s:Int,layer:Int=-1){
        section=s;page=layer
        val t=GeneralTrack.entries.getOrNull(s)
        if(t==null){cx=0f;cy=0f;zoom=1f;selected=null;return}
        val rank=ledger.rank(t);val gateCount=ledger.gates(t)
        val last=minOf(dev.david.tessel.core.balance.GameBalance.Organic.generalCycleLayers-1,GeneralProgress.layer(rank))
        val layerNo=if(layer>=0)layer.coerceIn(0,last)else last
        val step=if(rank>=GeneralProgress.MAX_RANK)GeneralProgress.PER_LAYER-1 else if(layerNo==GeneralProgress.layer(rank)&&gateCount>layerNo)rank%GeneralProgress.PER_LAYER else -1
        val p=GeneralMap.point(t,layerNo,step)
        cx=p.x;cy=p.y;zoom=1.6f;selected=p.id
    }
    fun own(p:GeneralPoint)=p.core?.let{SkillGraph.owns(mask,it.id)}?:p.track!!.let{if(p.gate)p.layer<ledger.gates(it)else p.rankIndex<ledger.rank(it)}
    fun reveal(p:GeneralPoint)=p.core?.let{SkillGraph.visibility(mask,it.id)!=SkillVisibility.HIDDEN}?:true
    fun buy(p:GeneralPoint)=p.core?.let{ResearchProgress.canBuy(mask,it.id,ledger.passiveStage,ledger.gold)}?:p.track!!.let{
        if(p.gate)p.layer==ledger.gates(it)&&ledger.canBuyLayer(it) else p.rankIndex==ledger.rank(it)&&ledger.canBuyRepeat(it)
    }
    fun color(p:GeneralPoint):Color=p.core?.let{colors[it.sector.ordinal]}?:if(p.gate)gemTint else colors[p.track!!.sector.ordinal]
    fun title(p:GeneralPoint)=p.core?.name?:if(p.gate)"${p.track!!.title} · Layer ${p.layer+1}" else "${p.track!!.title} · Rank ${p.rankIndex+1}"
    fun inspect(p:GeneralPoint){if(reveal(p)){selected=p.id;section=p.track?.ordinal?:-1}}
    val liveMap by rememberUpdatedState(map)
    val liveInspect by rememberUpdatedState<(GeneralPoint)->Unit>({inspect(it)})
    val liveClamp by rememberUpdatedState<(Float,Float)->Unit>({w,h->clamp(w,h)})
    val coreSelected=selected=="hub"
    fun inspectCore(){jump(-1);selected="hub"}
    val node=selected?.let{map.byId[it]}
    var opening by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(opening,gates){
        val gate=opening?.let(map.byId::get) ?: return@LaunchedEffect
        val track=gate.track ?: return@LaunchedEffect
        if(ledger.gates(track)>gate.layer){
            if(selected==gate.id)jump(track.ordinal,gate.layer)
            opening=null
        }
    }
    BackHandler{if(selected!=null)selected=null else onBack()}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(7.dp).testTag("unified-passive-tree"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth().height(43.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SmallButton("Home",onBack,Modifier.width(64.dp))
            FitText("PASSIVE TREE",20f,c.ink,Modifier.weight(1f),true)
            FitText("${SkillGraph.count(mask)} / 60 core · ${ranks.sum()} repeat ranks",12f,c.ink2,Modifier.weight(1f))
            DepotWallet(DepotCurrency.GOLD,ledger.gold,Modifier.width(100.dp))
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.width(75.dp))
        }
        Row(Modifier.fillMaxWidth().height(38.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            SmallButton("−",{zoom=(zoom*.75f).coerceAtLeast(.00005f);clamp(viewport.width.toFloat(),viewport.height.toFloat())},Modifier.width(39.dp))
            SmallButton("+",{zoom=(zoom*1.33f).coerceAtMost(8f)},Modifier.width(39.dp))
            SmallButton("Fit all",{fitAll()},Modifier.width(63.dp))
            SmallButton("Core",{inspectCore()},Modifier.width(53.dp))
            FitText((focusTrack?.title?.uppercase()?:"CORE NETWORK")+" · "+(zoom*100).roundToInt()+"%",13f,c.accent,Modifier.weight(1f),true,maxLines=2)
            SmallButton("Gem expansion",{
                val track=focusTrack ?: GeneralTrack.entries.firstOrNull(ledger::canBuyLayer)
                    ?: GeneralTrack.entries.firstOrNull{SkillGraph.owns(mask,it.coreId)} ?: GeneralTrack.DAMAGE
                jump(track.ordinal)
            },Modifier.width(100.dp))
            if(showMissing)SmallButton("Clear marks",{showMissing=false},Modifier.width(72.dp))
            if(bulk!=null)BulkButton(bulk,ledger.infiniteGold&&ledger.infiniteGems)
            if(onPrestige!=null)SmallButton("Prestige",{prestige=true},Modifier.width(67.dp))
            SmallButton("Tanks",onTanks,Modifier.width(72.dp),active=true)
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.surface).clipToBounds()
                .onSizeChanged{viewport=it}.testTag("unified-passive-map")
                .semantics{contentDescription="General passive map. Gold ranks and Gem expansion layers. Drag and pinch."
                    customActions=listOf(CustomAccessibilityAction("Inspect passive core"){inspectCore();true})+map.points.filter{reveal(it)}.take(180).map{p->CustomAccessibilityAction("Inspect "+title(p)){inspect(p);true}}}
                .pointerInput(Unit){detectTransformGestures{centroid,pan,factor,_->
                    val w=size.width.toFloat();val h=size.height.toFloat();val old=scale(w,h)
                    val x=cx+(centroid.x-w/2)/old;val y=cy+(centroid.y-h/2)/old
                    zoom=(zoom*factor).coerceIn(.00005f,8f);val sc=scale(w,h)
                    cx=x-(centroid.x-w/2+pan.x)/sc;cy=y-(centroid.y-h/2+pan.y)/sc;liveClamp(w,h)
                }}
                .pointerInput(Unit){detectTapGestures{at->
                    val w=size.width.toFloat();val h=size.height.toFloat();val sc=scale(w,h)
                    val x=cx+(at.x-w/2)/sc;val y=cy+(at.y-h/2)/sc
                    if(hypot(x,y)*sc<=max(14.dp.toPx(),28f*sc)){inspectCore();return@detectTapGestures}
                    val p=liveMap.index.nearest(x,y,min(72f,max(12.dp.toPx()/sc,32f)))
                    if(p!=null&&hypot(p.x-x,p.y-y)*sc<=max(12.dp.toPx(),32f*sc))liveInspect(p)else selected=null
                }}){
                val w=size.width;val h=size.height;val sc=scale(w,h)
                fun pos(x:Float,y:Float)=Offset(w/2+(x-cx)*sc,h/2+(y-cy)*sc)
                fun pos(p:GeneralPoint)=pos(p.x,p.y)
                fun edge(a:Offset,b:Offset,tint:Color,width:Float){
                    if(!((a.x<0&&b.x<0)||(a.x>w&&b.x>w)||(a.y<0&&b.y<0)||(a.y>h&&b.y>h)))drawLine(tint,a,b,width)
                }
                for(s in SkillSector.entries){
                    val p=map.byId[GeneralMap.coreId(s.ordinal*9)]!!
                    edge(pos(0f,0f),pos(p),colors[s.ordinal].copy(alpha=.6f),1.2.dp.toPx())
                }
                for(link in map.edges){
                    val a=map.byId[link.a]?:continue;val b=map.byId[link.b]?:continue
                    val u=pos(a);val v=pos(b);val delta=v-u;val len=delta.getDistance()
                    val ra=((if(a.gate)32f else 25f)*sc).coerceIn(2.5.dp.toPx(),36.dp.toPx())
                    val rb=((if(b.gate)32f else 25f)*sc).coerceIn(2.5.dp.toPx(),36.dp.toPx())
                    if(len>ra+rb)edge(u+delta*(ra/len),v-delta*(rb/len),color(b).copy(alpha=if(link.adjacency).65f else if(own(a)&&own(b)).9f else if(own(a)||buy(b)).66f else .38f),(if(link.adjacency).85f else 1.45f).dp.toPx())
                }
                val hub=pos(0f,0f)
                val radius=max(9.dp.toPx(),28f*sc)
                drawCircle(c.ground,radius,hub);drawCircle(c.accent,radius,hub,style=Stroke(1.8.dp.toPx()))
                skillGlyph(SkillBonus.LUCK,hub,radius*.62f,c.accent)
                for(p in map.points){
                    val at=pos(p);val r=((if(p.gate)32f else 25f)*sc).coerceIn(2.5.dp.toPx(),36.dp.toPx())
                    if(at.x+r*1.5f<0||at.x-r*1.5f>w||at.y+r*1.5f<0||at.y-r*1.5f>h)continue
                    val have=own(p);val available=buy(p);val tint=color(p);val show=reveal(p)
                    if(showMissing&&!have&&(p.core!=null||p.layer<dev.david.tessel.core.balance.GameBalance.Organic.generalCycleLayers))drawCircle(c.coin,r*1.55f,at,style=Stroke(1.8.dp.toPx()))
                    if(available||p.id==selected)drawCircle(tint.copy(alpha=.21f),r*1.42f,at)
                    if(p.gate){
                        val diamond=Path().apply{moveTo(at.x,at.y-r);lineTo(at.x+r,at.y);lineTo(at.x,at.y+r);lineTo(at.x-r,at.y);close()}
                        drawPath(diamond,if(have)tint else c.ground);drawPath(diamond,tint.copy(alpha=if(available||have)1f else .5f),style=Stroke(1.4.dp.toPx()))
                    }else{
                        drawCircle(if(have)tint.copy(alpha=.9f)else c.ground,r,at)
                        drawCircle(tint.copy(alpha=if(have||available||p.id==selected)1f else if(show).65f else .40f),r,at,style=Stroke(1.dp.toPx()))
                        if(show&&r>=4.dp.toPx()){
                            val bonus=p.core?.bonus?:p.track!!.glyph
                            skillGlyph(bonus,at,r*.58f,if(have)c.ground else tint)
                        }
                    }
                    val label=when{
                        p.gate->"${p.track!!.title} L${p.layer+1}"
                        p.core?.id?.rem(9)==8->p.core.sector.label
                        p.id==selected->title(p)
                        else->null
                    }
                    if(label!=null&&(sc>.6f||p.id==selected||(p.gate&&p.layer==0&&section<0))){
                        paint.textSize=(36f*sc).coerceIn(8.dp.toPx(),13.dp.toPx())
                        paint.style=Paint.Style.STROKE;paint.strokeWidth=2.dp.toPx();paint.color=c.surface.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(label,at.x,at.y-r-4.dp.toPx(),paint)
                        paint.style=Paint.Style.FILL;paint.color=tint.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(label,at.x,at.y-r-4.dp.toPx(),paint)
                    }
                }
            }
            if(coreSelected){
                Column(Modifier.weight(.36f).fillMaxHeight().depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    FitText("Passive core",20f,c.ink,Modifier.fillMaxWidth(),true)
                    FitText(if(ledger.passiveCoreOwned)"Six branches open" else "Open all six starting branches.",16f,c.accent,Modifier.fillMaxWidth(),true)
                    FitText("Spend Gold on connected passives. Gems expand a branch once you reach its outer node.",13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=5)
                    if(!ledger.passiveCoreOwned){
                        val price=ledger.passiveCorePrice
                        DepotAction("Unlock core · $price Gems",{onCore?.invoke()},Modifier.fillMaxWidth().height(40.dp).testTag("unlock-passive-core"),
                            enabled=onCore!=null&&ledger.gems>=price,primary=true,currency=DepotCurrency.GEMS)
                        if(ledger.gems<price)FitText("Earn Gems by playing or claiming Rewards.",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                    }else SmallButton("Choose a branch",{selected=null},Modifier.fillMaxWidth())
                }
            }else if(node!=null){
                Column(Modifier.weight(.36f).fillMaxHeight().depotPanel().padding(8.dp).testTag("unified-passive-inspector"),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){FitText(title(node),18f,c.ink,Modifier.weight(1f),true,maxLines=2);SmallButton("×",{selected=null},Modifier.width(36.dp))}
                    val have=own(node);val can=buy(node);val track=node.track
                    val price=node.core?.let{ResearchProgress.price(mask,it.id)}?:if(node.gate)ledger.layerPrice(node.layer)else ledger.repeatPrice(node.rankIndex)
                    val currency=if(node.gate)DepotCurrency.GEMS else DepotCurrency.GOLD
                    FitText(if(have)"OWNED" else "$price "+if(node.gate)"Gems"else "Gold",16f,if(have)c.accent else if(node.gate)gemTint else goldTint,Modifier.fillMaxWidth(),true)
                    val description=when{
                        node.core!=null->{val b=node.core.bonus;val before=ResearchProgress.bonuses(mask)[b.ordinal];val after=ResearchProgress.bonuses(mask or SkillGraph.bit(node.core.id))[b.ordinal]
                            if(have)b.description(before)+" total permanent bonus" else if(after==before)"Connects the next nodes." else b.description(after-before)+" permanent gain"}
                        node.gate->"Open eight new Gold ranks in this branch. No other tokens required."
                        else->{
                            val t=track!!
                            val effect=t.effect
                            if(effect==null){
                                val n=ledger.rank(t)
                                val before=GeneralProgress.accountBonusBp(t,n)
                                val after=GeneralProgress.accountBonusBp(t,n+if(have)0 else 1)
                                val benefit=when(t){
                                    GeneralTrack.REFRESH->"Gem layer price reduction"
                                    GeneralTrack.FORTUNE->"Account Gold earned from completed runs"
                                    GeneralTrack.TRADE->"Gold repeat-rank price reduction"
                                    else->t.title
                                }
                                if(n>=GeneralProgress.MAX_EFFECTIVE)"Account bonus cap reached. Additional ranks are progression only."
                                else String.format(java.util.Locale.US,"%s: %.2f%% → %.2f%%",benefit,before/100f,after/100f)
                            }else{
                                val n=ledger.expansionProfile.count(0,effect)
                                val before=PassiveExpansion.percent(n,0,effect);val after=PassiveExpansion.percent(n+(if(have)0 else 1),0,effect)
                                if(n>=GeneralProgress.MAX_EFFECTIVE)"Combat bonus cap reached. Additional ranks are progression only." else String.format(java.util.Locale.US,"Permanent %s: %.3f%% → %.3f%%",t.title,before*100,after*100)
                            }
                        }
                    }
                    FitText(description,13f,c.ink,Modifier.weight(1f).fillMaxWidth(),maxLines=5)
                    val reason=when{
                        have->"Owned permanently."
                        node.core!=null&&!SkillGraph.eligible(mask,node.core.id,ledger.passiveStage)->"Connect to this node and clear stage ${node.core.minStage}."
                        node.gate&&track!=null&&node.layer==0&&!SkillGraph.owns(mask,track.coreId)->"Reach the matching outer Gold node first."
                        node.gate&&track!=null&&ledger.rank(track)<node.layer*GeneralProgress.PER_LAYER->"Complete the current layer before opening the next."
                        track!=null&&node.rankIndex!=ledger.rank(track)->"Unlock the preceding rank first."
                        !can->"Not enough currency."
                        else->"Available now"
                    }
                    FitText(if(can)"Available now" else reason,11f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                    DepotAction(if(have)"Owned" else if(node.gate)"Expand · $price Gems" else "Unlock · $price Gold",{when{node.core!=null->onGold(node.core.id);node.gate->{opening=node.id;onLayer(track!!)};else->onRank(track!!)}},Modifier.fillMaxWidth().height(40.dp),enabled=can,primary=can,currency=currency)

                }
            }
        }
        Row(Modifier.fillMaxWidth().height(26.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            for(t in GeneralTrack.entries){
                val label=when(t){GeneralTrack.RATE->"Firing";GeneralTrack.REFRESH->"Refresh";else->t.title}
                SmallButton(label,{jump(t.ordinal)},Modifier.weight(1f),active=focusTrack==t)
            }
        }
    }
}
