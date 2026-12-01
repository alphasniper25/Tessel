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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.ui.theme.Theme
import kotlin.math.*
import java.util.Locale

@Composable
internal fun HistoricalTankScreen(ledger:Ledger,onUnlock:(TankEvolution)->Boolean,
    onBuy:(TankEvolution,String)->Boolean,onBack:()->Unit,onCore:()->Boolean={false},
    onBridge:(String)->Boolean={false},onPrestige:((TankEvolution,Int)->Boolean)?=null,bulk:((TankEvolution)->Int)?=null) {
    AdaptiveMenu { TankNetworkContent(ledger,onUnlock,onBuy,onBack,onCore,onBridge,onPrestige,bulk) }
}

@Composable
private fun TankNetworkContent(ledger:Ledger,onUnlock:(TankEvolution)->Boolean,onBuy:(TankEvolution,String)->Boolean,
    onBack:()->Unit,onCore:()->Boolean,onBridge:(String)->Boolean,onPrestige:((TankEvolution,Int)->Boolean)?,bulk:((TankEvolution)->Int)?) {
    val c=Theme.colors
    val gem=depotTint(DepotCurrency.GEMS)
    val map=remember(ledger.expansions,ledger.tankCore,ledger.discoveredTanks){TankSpecializationMap.network(ledger)}
    val bridgeById=remember{OrganicResearch.bridges.associateBy{it.id}}
    val profile=remember(ledger){ledger.expansionProfile}
    val art=remember{TankArt()}
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=Typeface.DEFAULT_BOLD}}
    var selected by rememberSaveable{mutableStateOf<String?>(null)}
    var focus by rememberSaveable{mutableIntStateOf(-1)}
    var cx by rememberSaveable{mutableFloatStateOf(0f)}
    var cy by rememberSaveable{mutableFloatStateOf(0f)}
    var zoom by rememberSaveable{mutableFloatStateOf(0f)}
    var vp by remember{mutableStateOf(IntSize.Zero)}
    var legacy by rememberSaveable{mutableStateOf<String?>(null)}
    var prestige by rememberSaveable{mutableStateOf(false)}
    var previousMap by remember { mutableStateOf(map) }
    SideEffect {
        if(previousMap!==map){
            val key=TankEvolution.entries.getOrNull(focus)?.let{TankSpecializationMap.root(it).key}
            val old=previousMap.byKey[key];val next=map.byKey[key]
            if(old!=null&&next!=null){cx+=next.x-old.x;cy+=next.y-old.y}
            previousMap=map
        }
    }
    val node=map.byKey[selected]
    val frame=TankEvolution.entries.getOrNull(focus)
    val roots=remember(map){map.points.filter{it.root&&it.id!=OrganicResearch.CORE}}
    fun isCore(p:TankSpecializationPoint)=p.id==OrganicResearch.CORE
    fun major(p:TankSpecializationPoint)=p.root||p.id in bridgeById
    fun title(p:TankSpecializationPoint)=when{
        isCore(p)->"Tank Research Core"
        p.root->p.frame.label
        else->bridgeById[p.id]?.title?:TankMastery.purchase(p.id)?.name?:Techniques.purchase(p.id)?.title?:"Research"
    }
    fun owned(p:TankSpecializationPoint)=when{
        isCore(p)->ledger.tankCore
        p.id in bridgeById->ledger.ownsBridge(bridgeById.getValue(p.id))
        else->p.id in ledger.expansions
    }
    fun quote(p:TankSpecializationPoint)=when {
        isCore(p)->dev.david.tessel.core.balance.GameBalance.Organic.coreGems
        p.root->ledger.tankRootPrice(p.frame)
        else->bridgeById[p.id]?.gems?:ledger.tankResearchPrice(p.id)?:0
    }
    fun available(p:TankSpecializationPoint)=when{
        isCore(p)->!ledger.tankCore&&ledger.gems>=quote(p)
        p.root->ledger.canUnlockTank(p.frame)
        p.id in bridgeById->ledger.canBuyBridge(bridgeById.getValue(p.id))
        else->ledger.canBuyTankResearch(p.frame,p.id)
    }
    val names=remember(map){map.points.associate{it.key to title(it)}}
    val density=LocalDensity.current.density
    val widths=remember(names,density){map.points.associate{p->
        paint.textSize=(if(p.root)11f else 9f)*density
        p.key to paint.measureText(names.getValue(p.key))
    }}
    val labelBoxes=remember{FloatArray(4*256)}
    val states=remember(ledger,map){map.points.associate{it.key to (owned(it) to available(it))}}
    fun unit(w:Float,h:Float)=min(w/1900f,h/1300f).coerceAtLeast(.0001f)
    fun fit(){cx=(map.minX+map.maxX)/2;cy=(map.minY+map.maxY)/2
        if(vp.width>0)zoom=(min(vp.width/(map.maxX-map.minX+500f),vp.height/(map.maxY-map.minY+500f))/unit(vp.width.toFloat(),vp.height.toFloat())*.83f).coerceIn(.001f,1.5f)
    }
    LaunchedEffect(vp){if(zoom==0f&&vp.width>0)fit()}
    fun inspect(p:TankSpecializationPoint){
        selected=p.key;legacy=null
        if(p.root&&!isCore(p)){focus=p.frame.ordinal;cx=p.x;cy=p.y;zoom=.82f}
    }
    fun navigate(delta:Int){
        if(roots.isEmpty())return
        val cur=roots.indexOfFirst{it.frame.ordinal==focus}
        inspect(roots[Math.floorMod(cur+delta,roots.size)])
    }
    fun latest(){
        val p=map.points.firstOrNull{states[it.key]?.second==true&&(frame==null||it.frame==frame)}?:return
        inspect(p);cx=p.x;cy=p.y;zoom=.85f
    }
    fun resetView(){focus=-1;selected=null;legacy=null;fit()}
    fun leave(){if(prestige)prestige=false else if(legacy!=null)legacy=null else if(selected!=null)resetView() else onBack()}
    BackHandler{leave()}
    Column(Modifier.fillMaxSize().background(c.ground).padding(7.dp).testTag("tank-specialization-tree"),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Row(Modifier.fillMaxWidth().height(40.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SmallButton("‹ Passives",onBack,Modifier.width(85.dp))
            FitText(frame?.label?.uppercase()?:"TANK RESEARCH",21f,c.ink,Modifier.weight(1f),true)
            FitText("${TankEvolution.entries.count(ledger::ownsTank)} / ${TankEvolution.entries.size} types",13f,c.ink2,Modifier.width(100.dp))
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.width(90.dp))
        }
        Row(Modifier.fillMaxWidth().height(36.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically){
            SmallButton("−",{zoom=(zoom*.72f).coerceAtLeast(.001f)},Modifier.width(36.dp))
            SmallButton("+",{zoom=(zoom*1.4f).coerceAtMost(5f)},Modifier.width(36.dp))
            SmallButton("Fit all",{resetView()},Modifier.width(57.dp))
            SmallButton("Core",{val p=map.points.first();inspect(p);focus=-1;cx=0f;cy=0f;zoom=.7f},Modifier.width(51.dp))
            SmallButton("‹ Tank",{navigate(-1)},Modifier.width(61.dp),enabled=roots.isNotEmpty())
            SmallButton("Tank ›",{navigate(1)},Modifier.width(61.dp),enabled=roots.isNotEmpty())
            SmallButton("Next",{latest()},Modifier.width(52.dp))
            Spacer(Modifier.weight(1f))
            if(frame!=null&&bulk!=null)BulkButton({bulk(frame)},ledger.infiniteGold&&ledger.infiniteGems)
            if(frame!=null&&ledger.ownsTank(frame)&&onPrestige!=null)SmallButton("Prestige",{prestige=true},Modifier.width(70.dp))
        }
        Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            val activeMap by rememberUpdatedState(map)
            val onInspect by rememberUpdatedState<(TankSpecializationPoint)->Unit>({inspect(it)})
            Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.surface).clipToBounds()
                .onSizeChanged{vp=it}.testTag("tank-specialization-map").semantics{
                    contentDescription="Tank research network"
                    customActions=map.points.filter{major(it)||it.frame==frame&&(states[it.key]?.second==true||selected==it.key)}.map{p->
                        CustomAccessibilityAction("Inspect "+names[p.key]){inspect(p);true}}
                }.pointerInput(Unit){detectTransformGestures{centroid,pan,factor,_->
                    val base=unit(size.width.toFloat(),size.height.toFloat());val old=base*zoom.coerceAtLeast(.001f)
                    val wx=cx+(centroid.x-size.width/2)/old;val wy=cy+(centroid.y-size.height/2)/old
                    zoom=(zoom*factor).coerceIn(.001f,5f)
                    cx=(wx-(centroid.x-size.width/2+pan.x)/(base*zoom)).coerceIn(activeMap.minX-1500,activeMap.maxX+1500)
                    cy=(wy-(centroid.y-size.height/2+pan.y)/(base*zoom)).coerceIn(activeMap.minY-1500,activeMap.maxY+1500)
                }}.pointerInput(Unit){detectTapGestures{at->
                    val s=unit(size.width.toFloat(),size.height.toFloat())*zoom.coerceAtLeast(.001f)
                    val x=cx+(at.x-size.width/2)/s;val y=cy+(at.y-size.height/2)/s
                    val m=activeMap
                    val p=if(zoom<.10f)m.points.asSequence().filter{major(it)}.minByOrNull{hypot(it.x-x,it.y-y)}?.takeIf{hypot(it.x-x,it.y-y)*s<=25.dp.toPx()}
                        else m.index.nearest(x,y,min(175f,max(19.dp.toPx()/s,95f)))
                    if(p!=null)onInspect(p) else selected=null
                }}){
                val s=unit(size.width,size.height)*zoom.coerceAtLeast(.001f)
                fun at(p:TankSpecializationPoint)=Offset(size.width/2+(p.x-cx)*s,size.height/2+(p.y-cy)*s)
                fun radius(p:TankSpecializationPoint)=if(p.root)(110f*s).coerceIn(7.dp.toPx(),32.dp.toPx())
                    else if(p.id in bridgeById)(58f*s).coerceIn(5.dp.toPx(),18.dp.toPx()) else (49f*s).coerceIn(1.6.dp.toPx(),17.dp.toPx())
                val showLocal=zoom>=.10f
                val colors=listOf(Color(0xFFF0AA74),Color(0xFF69CBB8),Color(0xFFB59AE6),Color(0xFF78ADF0))
                val l=cx-(size.width/2+140.dp.toPx())/s;val t=cy-(size.height/2+45.dp.toPx())/s
                val right=2*cx-l;val bottom=2*cy-t
                map.visibleEdges(showLocal,l,t,right,bottom){e->
                    val a=map.byKey.getValue(e.a);val b=map.byKey.getValue(e.b)
                    if(!showLocal&&(!major(a)||!major(b)))return@visibleEdges
                    val u=at(a);val v=at(b)
                    if(max(u.x,v.x)<0||min(u.x,v.x)>size.width||max(u.y,v.y)<0||min(u.y,v.y)>size.height)return@visibleEdges
                    val d=v-u;val len=d.getDistance()
                    if(len<=radius(a)+radius(b))return@visibleEdges
                    val shared=a.id in bridgeById||b.id in bridgeById
                    val tint=if(shared)gem else if(b.root)c.accent else colors.getOrElse(b.lane){c.ink2}
                    drawLine(tint.copy(alpha=if(e.backbone)1f else if(e.adjacency).22f else .74f),u+d*(radius(a)/len),v-d*(radius(b)/len),(if(e.backbone)2.4f else if(e.adjacency).65f else 1.35f).dp.toPx())
                }
                var labels=0
                map.visiblePoints(showLocal,l,t,right,bottom){p->
                    if(!showLocal&&!major(p))return@visiblePoints
                    val o=at(p);val r=radius(p)
                    if(o.x < -r*3||o.x>size.width+r*3||o.y < -r*3||o.y>size.height+r*3)return@visiblePoints
                    val (have,can)=states.getValue(p.key)
                    val tint=if(isCore(p)||p.id in bridgeById)gem else if(p.root)c.accent else colors.getOrElse(p.lane){c.ink2}
                    drawCircle(c.ground,r,o);drawCircle(tint.copy(alpha=if(have).4f else .09f),r,o)
                    drawCircle(tint.copy(alpha=if(have||can).98f else .5f),r,o,style=Stroke(if(p.key==selected)3.dp.toPx() else 1.3.dp.toPx()))
                    if(p.root&&!isCore(p))art.draw(drawContext.canvas.nativeCanvas,o.x,o.y,r*.62f,0f,-1f,CharacterDef.BALANCED,TankLook(),c.ink.toArgb(),tint.toArgb(),c.ground.toArgb(),evolution=p.frame)
                    else if(isCore(p)||p.id in bridgeById) {
                        val path=Path().apply{moveTo(o.x,o.y-r*.58f);lineTo(o.x+r*.58f,o.y);lineTo(o.x,o.y+r*.58f);lineTo(o.x-r*.58f,o.y);close()}
                        drawPath(path,tint,style=Stroke(1.6.dp.toPx()))
                    }else if(r>5.dp.toPx())skillGlyph(if(p.lane==0)SkillBonus.DAMAGE else if(p.lane==1)SkillBonus.FIRE_RATE else SkillBonus.RANGE,o,r*.52f,tint)
                    if(p.root||p.key==selected||p.id in bridgeById&&zoom>.04f||showLocal&&s>.35f){
                        val label=if(!major(p)&&p.key!=selected)names.getValue(p.key).substringAfter(" · ") else names.getValue(p.key)
                        paint.textSize=(if(p.root)11f else 9f).dp.toPx()
                        val half=(widths[p.key]?:0f)*.5f+2.dp.toPx();val top=o.y+r
                        val x1=o.x-half;val x2=o.x+half;val y2=top+paint.textSize+4.dp.toPx()
                        if(labels+4>labelBoxes.size)return@visiblePoints
                        for(i in 0 until labels step 4)if(x1<labelBoxes[i+2]&&x2>labelBoxes[i]&&top<labelBoxes[i+3]&&y2>labelBoxes[i+1])return@visiblePoints
                        labelBoxes[labels++]=x1;labelBoxes[labels++]=top;labelBoxes[labels++]=x2;labelBoxes[labels++]=y2
                        paint.style=Paint.Style.STROKE;paint.strokeWidth=3.dp.toPx();paint.color=c.surface.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(label,o.x,o.y+r+paint.textSize+2f,paint)
                        paint.style=Paint.Style.FILL;paint.color=c.ink.toArgb();drawContext.canvas.nativeCanvas.drawText(label,o.x,o.y+r+paint.textSize+2f,paint)
                    }
                }
            }
            if(node!=null){
                val b=bridgeById[node.id];val have=owned(node);val cost=quote(node)
                Column(Modifier.weight(.36f).fillMaxHeight().depotPanel().padding(8.dp).testTag("tank-specialization-inspector"),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){FitText(title(node),17f,c.ink,Modifier.weight(1f),true,maxLines=2);SmallButton("×",{selected=null;legacy=null},Modifier.width(36.dp))}
                    val mastery=TankMastery.purchase(node.id)
                    val text=when{
                        isCore(node)->"Opens five individual tank research roots. Campaign starting tanks and evolution stay the same."
                        b!=null->"${b.a.label} + ${b.b.label} · ${b.effect.title}. Both exact types gain ${b.counts} research count. Shared grants per effect cap at ${dev.david.tessel.core.balance.GameBalance.Organic.bridgeStackCap}."
                        node.root->"Parent: ${OrganicResearch.parent(node.frame)?.label?:"Tank Research Core"}. Explore damage, efficiency, signature and ability research. Ability ${profile.techniqueRank(node.frame)} / ${Techniques.MAX_RANK}."
                        mastery?.gate==true->"Opens eight ${mastery.label.lowercase()} ranks in this tank’s mastery cycle."
                        mastery!=null->"${mastery.label} · exact tank only. Rank ${mastery.number} of ${TankMastery.MAX_RANK}. Veteran floor ${ledger.veteranRank(node.frame,mastery.effect)}."
                        else->Techniques.of(node.frame).description(Techniques.rankOf(node.frame,node.id))
                    }
                    if(node.root&&!isCore(node))TankRootDetails(ledger,node.frame,Modifier.weight(1f))
                    else FitText(text,13f,c.ink2,Modifier.weight(1f),maxLines=8)
                    DepotAction(if(have)"Owned" else if(isCore(node))"Unlock core · $cost" else if(node.root)"Unlock tank · $cost" else "Unlock · $cost",{
                        when{isCore(node)->onCore();b!=null->onBridge(b.id);node.root->onUnlock(node.frame);else->onBuy(node.frame,node.id)}
                    },Modifier.fillMaxWidth().height(36.dp),enabled=available(node),primary=available(node),currency=if(have)null else DepotCurrency.GEMS)
                    if(node.root&&!isCore(node)&&have)SmallButton("Legacy & licenses",{legacy=node.id},Modifier.fillMaxWidth())
                }
            }
        }
        FitText("Solid lines show progression · Faint links join neighboring research · Violet links share a purchase",11f,c.ink2,Modifier.fillMaxWidth())
    }
    if(prestige&&frame!=null&&onPrestige!=null)PrestigeDialog(ledger,frame,{onPrestige(frame,it)}){prestige=false}
    if(legacy!=null&&frame!=null)LegacyResearchDialog(ledger,frame,onBuy){legacy=null}
}

@Composable
private fun LegacyResearchDialog(ledger:Ledger,frame:TankEvolution,onBuy:(TankEvolution,String)->Boolean,dismiss:()->Unit){
    val c=Theme.colors
    val items=remember(ledger.expansions,frame){ledger.expansions.filter{TankSpecializationMap.belongs(frame,it)&&TankMastery.purchase(it)==null&&Techniques.purchase(it)==null}.sorted()}
    androidx.compose.ui.window.Dialog(onDismissRequest=dismiss){
        Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).depotPanel().padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            FitText("${frame.label} · licenses",19f,c.ink,Modifier.fillMaxWidth(),true)
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)){
                if(frame.drones)items(2){i->val id=Techniques.modeId(i+1);val t=Techniques.purchase(id)!!
                    SmallButton(t.title+if(id in ledger.expansions)" · owned" else " · ${t.price} Gems",{onBuy(frame,id)},Modifier.fillMaxWidth(),enabled=ledger.canBuyTankResearch(frame,id))}
                items(TankMastery.effects.size){i->val e=TankMastery.effects[i];FitText("${e.title} · veteran ranks ${ledger.veteranRank(frame,e)}, gates ${ledger.veteranGate(frame,e)}",12f,c.ink2,Modifier.fillMaxWidth())}
                items(items.size,key={items[it]}){i->val id=items[i];FitText("${PassiveExpansion.node(id)?.name?:id} · $id",13f,c.ink,Modifier.fillMaxWidth())}
            }
            SmallButton("Close",dismiss,Modifier.fillMaxWidth())
        }
    }
}
