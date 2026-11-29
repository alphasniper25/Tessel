package dev.david.tessel.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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

private fun coreColor(sector:SkillSector,dark:Boolean)=Color((if(dark)listOf(0xFF5FD5BE,0xFFC7A6F3,0xFFEAC46C,0xFFF19B9B,0xFF88C8FF,0xFFFFAE78) else listOf(0xFF087E70,0xFF7750A5,0xFF93630B,0xFFAE4B58,0xFF2868A4,0xFFAE541D))[sector.ordinal])

@Composable
fun UnifiedPassiveTreeScreen(ledger:Ledger,onGold:(Int)->Unit,onGem:(String)->Unit,onBack:()->Unit){
    AdaptiveMenu{UnifiedPassiveContent(ledger,onGold,onGem,onBack)}
}

@Composable
private fun UnifiedPassiveContent(ledger:Ledger,onGold:(Int)->Unit,onGem:(String)->Unit,onBack:()->Unit){
    val c=Theme.colors
    val gemTint=depotTint(DepotCurrency.GEMS)
    val map=remember(ledger.expansions){PermanentMap.create(ledger.expansions)}
    val profile=remember(ledger.expansions){ledger.expansionProfile}
    var selected by rememberSaveable{mutableStateOf<String?>(null)}
    var section by rememberSaveable{mutableIntStateOf(-1)}
    var zoom by rememberSaveable{mutableFloatStateOf(1f)}
    var cx by rememberSaveable{mutableFloatStateOf(0f)}
    var cy by rememberSaveable{mutableFloatStateOf(0f)}
    var viewport by remember{mutableStateOf(IntSize.Zero)}
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=Typeface.DEFAULT_BOLD}}
    val mask=ledger.researchSkills;val owned=ledger.expansions
    fun base(w:Float,h:Float)=min(w/2300f,h/1380f).coerceAtLeast(.0001f)
    fun scale(w:Float,h:Float)=base(w,h)*zoom
    fun clamp(w:Float,h:Float){
        if(w<=0f||h<=0f)return
        val s=scale(w,h)
        val dx=w/(2*s);val dy=h/(2*s)
        cx=cx.coerceIn(map.minX-dx*.3f,map.maxX+dx*.3f)
        cy=cy.coerceIn(map.minY-dy*.3f,map.maxY+dy*.3f)
    }
    fun fitAll(){
        val w=viewport.width.toFloat();val h=viewport.height.toFloat()
        if(w<=0f||h<=0f)return
        cx=(map.minX+map.maxX)/2;cy=(map.minY+map.maxY)/2
        zoom=(min(w/(map.maxX-map.minX),h/(map.maxY-map.minY))/base(w,h)).coerceIn(.005f,8f)
    }
    fun changeZoom(f:Float){zoom=(zoom*f).coerceIn(.005f,8f);clamp(viewport.width.toFloat(),viewport.height.toFloat())}
    fun jump(id:Int){
        section=id;zoom=1.35f
        if(id==-1){cx=0f;cy=0f;selected=null;zoom=1f}
        else map.byId[PassiveExpansion.root(id)]?.let{cx=it.x;cy=it.y;selected=it.id}
    }
    fun isOwned(p:PermanentPoint)=p.core?.let{SkillGraph.owns(mask,it.id)}?: (p.id in owned)
    fun revealed(p:PermanentPoint)=p.core?.let{SkillGraph.visibility(mask,it.id)!=SkillVisibility.HIDDEN}
        ?: (p.id in owned||p.expansion?.let{PassiveExpansion.parent(it)?.let{parent->parent in owned}?:true}==true||p.technique?.parent in owned)
    fun canBuy(p:PermanentPoint)=p.core?.let{ResearchProgress.canBuy(mask,it.id,ledger.researchStage,ledger.gold)}?:ledger.canBuyExpansion(p.id)
    fun tint(p:PermanentPoint)=p.core?.let{coreColor(it.sector,c.dark)}?:gemTint
    fun open(p:PermanentPoint){if(revealed(p)||p.expansion?.path?.isEmpty()==true){selected=p.id;section=p.sector}}
    fun frontier(){
        val candidates=map.points.filter{!isOwned(it)&&revealed(it)}
        val next=candidates.firstOrNull{canBuy(it)&&it.sector==section}?:candidates.firstOrNull{canBuy(it)}?:candidates.firstOrNull{it.sector==section}
        if(next!=null){selected=next.id;section=next.sector;cx=next.x;cy=next.y;zoom=max(zoom,1.8f)}
    }
    val liveMap by rememberUpdatedState(map)
    val liveOpen by rememberUpdatedState<(PermanentPoint)->Unit>({open(it)})
    val liveClamp by rememberUpdatedState<(Float,Float)->Unit>({w,h->clamp(w,h)})
    val node=selected?.let{map.byId[it]}
    BackHandler{if(selected!=null)selected=null else onBack()}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(7.dp).testTag("unified-passive-tree"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth().height(43.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SmallButton("Home",onBack,Modifier.width(63.dp))
            FitText("PASSIVE TREE",20f,c.ink,Modifier.weight(1f),true)
            FitText("${SkillGraph.count(mask)} / 60 core · ${owned.size} gem nodes",12f,c.ink2,Modifier.weight(1f))
            DepotWallet(DepotCurrency.GOLD,ledger.gold,Modifier.width(100.dp))
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.width(78.dp))
        }
        Row(Modifier.fillMaxWidth().height(38.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            SmallButton("−",{changeZoom(.75f)},Modifier.width(39.dp))
            SmallButton("+",{changeZoom(1.33f)},Modifier.width(39.dp))
            SmallButton("Fit all",{fitAll()},Modifier.width(65.dp))
            SmallButton("Core",{jump(-1)},Modifier.width(60.dp))
            SmallButton("‹",{jump(if(section==-1)PassiveExpansion.sectorCount-1 else section-1)},Modifier.width(40.dp))
            FitText((if(section<0)"CORE NETWORK" else PassiveExpansion.sectors[section.coerceIn(0,PassiveExpansion.sectorCount-1)].title)+" · "+(zoom*100).roundToInt()+"%",14f,c.accent,Modifier.weight(1f),true)
            SmallButton("›",{jump(if(section==PassiveExpansion.sectorCount-1)-1 else section+1)},Modifier.width(40.dp))
            SmallButton("Frontier",{frontier()},Modifier.width(80.dp))
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.surface).clipToBounds()
                .onSizeChanged{viewport=it}.testTag("unified-passive-map")
                .semantics{contentDescription="Continuous Gold and Gem passive map. Drag and pinch, or use section arrows."
                    customActions=map.points.filter{revealed(it)||it.expansion?.path?.isEmpty()==true}.take(200).map{p->CustomAccessibilityAction("Inspect "+p.title){open(p);true}}}
                .pointerInput(Unit){detectTransformGestures{centroid,pan,factor,_->
                    val w=size.width.toFloat();val h=size.height.toFloat()
                    val old=scale(w,h);val worldX=cx+(centroid.x-w/2f)/old;val worldY=cy+(centroid.y-h/2f)/old
                    zoom=(zoom*factor).coerceIn(.005f,8f);val s=scale(w,h)
                    cx=worldX-(centroid.x-w/2f+pan.x)/s;cy=worldY-(centroid.y-h/2f+pan.y)/s
                    liveClamp(w,h)
                }}
                .pointerInput(Unit){detectTapGestures{at->
                    val w=size.width.toFloat();val h=size.height.toFloat();val sc=scale(w,h)
                    val x=cx+(at.x-w/2)/sc;val y=cy+(at.y-h/2)/sc
                    val p=liveMap.points.minByOrNull{hypot(it.x-x,it.y-y)}
                    if(p!=null&&hypot(p.x-x,p.y-y)*sc<=max(12.dp.toPx(),32f*sc))liveOpen(p) else selected=null
                }}){
                val w=size.width;val h=size.height;val sc=scale(w,h)
                fun pos(x:Float,y:Float)=Offset(w/2+(x-cx)*sc,h/2+(y-cy)*sc)
                fun p(n:PermanentPoint)=pos(n.x,n.y)
                fun intersects(a:Offset,b:Offset)=!((a.x<0&&b.x<0)||(a.x>w&&b.x>w)||(a.y<0&&b.y<0)||(a.y>h&&b.y>h))
                fun edge(a:Offset,b:Offset,col:Color,width:Float){if(intersects(a,b))drawLine(col,a,b,width)}
                val ring=if(ResearchProgress.edgeReached(mask)||PassiveExpansion.root(0) in owned)gemTint.copy(alpha=.65f) else c.ink2.copy(alpha=.20f)
                drawOval(ring,topLeft=pos(-1100f,-620f),size=Size(2200f*sc,1240f*sc),style=Stroke(1.dp.toPx()))
                for(s in SkillSector.entries){val n=SkillGraph.nodes[s.ordinal*9+8];edge(pos(n.x,n.y),pos(n.x*1.13f,n.y*1.18f),ring,1.5.dp.toPx())}
                edge(pos(1100f,0f),pos(PermanentMap.GEM_X,0f),ring,1.5.dp.toPx())
                for(s in SkillSector.entries){val n=map.byId[PermanentMap.gold(s.ordinal*9)]!!;edge(pos(0f,0f),p(n),tint(n).copy(alpha=.7f),1.2.dp.toPx())}
                for(link in map.links){
                    if(link.a.startsWith("gold:")&&link.b==PassiveExpansion.root(0))continue
                    val a=map.byId[link.a]?:continue;val b=map.byId[link.b]?:continue
                    val both=isOwned(a)&&isOwned(b)
                    val reachable=isOwned(a)||isOwned(b)
                    edge(p(a),p(b),tint(b).copy(alpha=if(both).9f else if(reachable).55f else .17f),(if(both)2f else 1f).dp.toPx())
                }
                val hub=pos(0f,0f)
                drawCircle(c.ground,max(7.dp.toPx(),28f*sc),hub);drawCircle(c.accent,max(7.dp.toPx(),28f*sc),hub,style=Stroke(1.4.dp.toPx()))
                for(n in map.points){
                    val at=p(n);val radius=(if(n.expansion?.path?.isEmpty()==true)32f else 24f)*sc
                    val r=radius.coerceIn(2.2.dp.toPx(),36.dp.toPx())
                    if(at.x+r+4.dp.toPx()<0||at.x-r-4.dp.toPx()>w||at.y+r+4.dp.toPx()<0||at.y-r-4.dp.toPx()>h)continue
                    val have=isOwned(n);val show=revealed(n);val buy=canBuy(n);val color=tint(n)
                    if(n.id==selected||buy)drawCircle(color.copy(alpha=.18f),r*1.4f,at)
                    drawCircle(if(have)color.copy(alpha=.85f) else c.ground,r,at)
                    drawCircle(color.copy(alpha=if(have||buy||n.id==selected)1f else if(show).65f else .23f),r,at,style=Stroke((if(n.id==selected)1.9f else .9f).dp.toPx()))
                    if(show&&r>=4.dp.toPx()){
                        if(n.core!=null)skillGlyph(n.core.bonus,at,r*.58f,if(have)c.ground else color)
                        else if(n.technique!=null)skillGlyph(SkillBonus.LUCK,at,r*.56f,if(have)c.ground else color)
                        else {drawLine(if(have)c.ground else color,at+Offset(0f,-r*.55f),at+Offset(r*.48f,0f),1.dp.toPx());drawLine(if(have)c.ground else color,at+Offset(r*.48f,0f),at+Offset(0f,r*.55f),1.dp.toPx());drawLine(if(have)c.ground else color,at+Offset(0f,r*.55f),at+Offset(-r*.48f,0f),1.dp.toPx());drawLine(if(have)c.ground else color,at+Offset(-r*.48f,0f),at+Offset(0f,-r*.55f),1.dp.toPx())}
                    }
                    val label=when{
                        n.expansion?.path?.isEmpty()==true&&(n.sector<PassiveExpansion.FRAME_BASE||sc>.25f)->PassiveExpansion.sectors[n.sector].title
                        n.core?.id?.rem(9)==8->n.core.sector.label
                        n.id==selected->n.title
                        else->null
                    }
                    if(label!=null&&sc>.09f){
                        paint.textSize=(36f*sc).coerceIn(8.dp.toPx(),13.dp.toPx())
                        paint.style=Paint.Style.STROKE;paint.strokeWidth=2.dp.toPx();paint.color=c.surface.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(label,at.x,at.y-r-3.dp.toPx(),paint)
                        paint.style=Paint.Style.FILL;paint.color=color.copy(alpha=if(show).95f else .55f).toArgb()
                        drawContext.canvas.nativeCanvas.drawText(label,at.x,at.y-r-3.dp.toPx(),paint)
                    }
                }
            }
            if(node!=null){
                Column(Modifier.weight(.35f).fillMaxHeight().depotPanel().padding(8.dp).testTag("unified-passive-inspector"),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        FitText(node.title,18f,c.ink,Modifier.weight(1f),true,maxLines=2)
                        SmallButton("×",{selected=null},Modifier.width(36.dp))
                    }
                    val have=isOwned(node);val can=canBuy(node)
                    val cost=node.core?.let{ResearchProgress.price(mask,it.id)}?:node.expansion?.price?:node.technique?.price?:0
                    val currency=if(node.core!=null)DepotCurrency.GOLD else DepotCurrency.GEMS
                    FitText(if(have)"PERMANENTLY OWNED" else "${cost} ${currency.label.uppercase()}",15f,if(have)c.accent else depotTint(currency),Modifier.fillMaxWidth(),true)
                    val detail=when{
                        node.core!=null->{
                            val b=node.core.bonus;val before=ResearchProgress.bonuses(mask)[b.ordinal]
                            val after=ResearchProgress.bonuses(mask or SkillGraph.bit(node.core.id))[b.ordinal]
                            if(have)b.description(before)+" total permanent bonus" else if(after==before)"Connects the next nodes. Bonus cap or next whole point reached." else b.description(after-before)+" permanent gain"
                        }
                        node.expansion!=null->{
                            val e=node.expansion;val n=profile.count(e.sector,e.effect)
                            val before=PassiveExpansion.percent(n,e.sector,e.effect)
                            val after=PassiveExpansion.percent(n+(if(have)0 else 1),e.sector,e.effect)
                            "${e.effect.title}: "+java.lang.String.format(java.util.Locale.US,"%.2f%% → %.2f%%",before*100,after*100)
                        }
                        else->node.technique?.let{t->PassiveExpansion.sectors[t.sector].frame?.let{f->Techniques.of(f).description(t.id.takeLast(1).toIntOrNull()?:1)}?: "Permanent drone command mode."}?:""
                    }
                    FitText(detail,14f,c.ink,Modifier.weight(1f).fillMaxWidth(),maxLines=5)
                    val reason=when{
                        have->"Owned. Connected descendants remain on this map."
                        node.id==PassiveExpansion.root(0)&&!ResearchProgress.edgeReached(mask)->"Reach any outer Gold node first."
                        node.core!=null&&!SkillGraph.eligible(mask,node.core.id,ledger.researchStage)->"Connect to this node and clear stage ${node.core.minStage}."
                        !revealed(node)->"Unlock the connected gateway first."
                        !can->"Not enough currency or expansion limit reached."
                        else->if(node.expansion!=null)"Unlocks up to four connected new nodes." else "Permanent progression"
                    }
                    FitText(reason,12f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                    DepotAction(if(have)"Owned" else "Unlock · $cost",{node.core?.let{onGold(it.id)}?:onGem(node.id)},Modifier.fillMaxWidth().height(41.dp),enabled=can,primary=can,currency=currency)
                }
            }
        }
        FitText("Gold core · Gem expansion at the outer edge · Drag / pinch · Arrows jump between connected sectors",11f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
    }
}
