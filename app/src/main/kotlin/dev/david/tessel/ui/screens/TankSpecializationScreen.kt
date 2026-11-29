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
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.ui.theme.Theme
import kotlin.math.*
import java.util.Locale

@Composable
internal fun TankSpecializationScreen(ledger:Ledger,onUnlock:(TankEvolution)->Boolean,
    onBuy:(TankEvolution,String)->Boolean,onBack:()->Unit){
    AdaptiveMenu{TankSpecializationContent(ledger,onUnlock,onBuy,onBack)}
}

@Composable
private fun TankSpecializationContent(ledger:Ledger,onUnlock:(TankEvolution)->Boolean,
    onBuy:(TankEvolution,String)->Boolean,onBack:()->Unit){
    val c=Theme.colors;val gem=depotTint(DepotCurrency.GEMS);val owned=ledger.expansions
    var index by rememberSaveable{mutableIntStateOf(TankEvolution.BASIC.ordinal)}
    var focus by rememberSaveable{mutableStateOf<String?>(null)}
    var selection by rememberSaveable{mutableStateOf<String?>(TankSpecializationMap.root(TankEvolution.BASIC).key)}
    val frame=TankEvolution.fromId(index)
    val map=remember(owned,index,focus){TankSpecializationMap.create(owned,frame,focus)}
    val profile=remember(owned){ledger.expansionProfile}
    var cx by rememberSaveable{mutableFloatStateOf(TankSpecializationMap.root(TankEvolution.BASIC).x)}
    var cy by rememberSaveable{mutableFloatStateOf(TankSpecializationMap.root(TankEvolution.BASIC).y)}
    var zoom by rememberSaveable{mutableFloatStateOf(1f)}
    var viewport by remember{mutableStateOf(IntSize.Zero)}
    val art=remember{TankArt()}
    val bounds=remember{TankEvolution.entries.map{EvolutionPreviewGeometry.bounds(it)}}
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=Typeface.DEFAULT_BOLD}}
    fun base(w:Float,h:Float)=min(w/2000f,h/1200f).coerceAtLeast(.0001f)
    fun scale(w:Float,h:Float)=base(w,h)*zoom
    fun clamp(w:Float,h:Float){
        if(w<=0f||h<=0f)return
        val s=scale(w,h)
        cx=cx.coerceIn(map.minX-w/s*.16f,map.maxX+w/s*.16f)
        cy=cy.coerceIn(map.minY-h/s*.16f,map.maxY+h/s*.16f)
    }
    fun changeZoom(f:Float){zoom=(zoom*f).coerceIn(.08f,8f);clamp(viewport.width.toFloat(),viewport.height.toFloat())}
    fun fitAll(){
        val w=viewport.width.toFloat();val h=viewport.height.toFloat()
        if(w<=0f||h<=0f)return
        selection=null;cx=(map.minX+map.maxX)/2;cy=(map.minY+map.maxY)/2
        zoom=(min(w/(map.maxX-map.minX),h/(map.maxY-map.minY))/base(w,h)).coerceIn(.08f,8f)
    }
    fun frameLabel(f:TankEvolution)=if(ledger.knowsTank(f))f.label else "???"
    fun title(p:TankSpecializationPoint)=if(p.root)frameLabel(p.frame)
        else PassiveExpansion.node(p.id)?.name?:Techniques.purchase(p.id)?.title?:"Research"
    fun jump(i:Int){
        index=(i+TankEvolution.entries.size)%TankEvolution.entries.size
        focus=null
        val p=TankSpecializationMap.root(TankEvolution.fromId(index))
        selection=p.key;cx=p.x;cy=p.y;zoom=1.5f
    }
    fun inspect(p:TankSpecializationPoint){
        if(index!=p.frame.ordinal||p.root){index=p.frame.ordinal;focus=null}
        selection=p.key
    }
    fun openBranch(p:TankSpecializationPoint){
        if(p.id !in owned)return
        index=p.frame.ordinal
        focus=p.id.takeUnless{p.root}
        selection=p.key
        val r=TankSpecializationMap.root(p.frame)
        cx=r.x;cy=r.y-if(p.root)0f else 160f
    }
    fun parentBranch(){
        val id=focus?:return
        val root=TankSpecializationMap.root(frame)
        val parent=TankSpecializationMap.parent(id)?.takeIf{TankSpecializationMap.belongs(frame,it)&&it in owned&&it!=root.id}
        focus=parent
        selection=TankSpecializationPoint.key(frame,parent?:root.id)
        cx=root.x;cy=root.y-if(parent==null)0f else 160f
    }
    fun familyBranch(){
        val id=TankSpecializationMap.familyRoot(frame)
        if(id !in owned||TankSpecializationMap.rootId(frame) !in owned)return
        val root=TankSpecializationMap.root(frame)
        focus=id;selection=TankSpecializationPoint.key(frame,id);cx=root.x;cy=root.y-160f
    }
    val liveMap by rememberUpdatedState(map)
    val liveInspect by rememberUpdatedState<(TankSpecializationPoint)->Unit>({inspect(it)})
    val liveClamp by rememberUpdatedState<(Float,Float)->Unit>({w,h->clamp(w,h)})
    val node=selection?.let{map.byKey[it]}
    BackHandler{if(focus!=null)parentBranch() else onBack()}
    Column(Modifier.fillMaxSize().background(c.ground).padding(7.dp).testTag("tank-specialization-tree"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth().height(43.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SmallButton("‹ Passives",onBack,Modifier.width(90.dp))
            FitText("TANK RESEARCH",20f,c.ink,Modifier.weight(1f),true)
            FitText("${TankEvolution.entries.count{TankSpecializationMap.rootId(it) in owned}} / ${TankEvolution.entries.size} unlocked",12f,c.ink2,Modifier.weight(1f))
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.width(95.dp))
        }
        Row(Modifier.fillMaxWidth().height(38.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            SmallButton("−",{changeZoom(.75f)},Modifier.width(39.dp))
            SmallButton("+",{changeZoom(1.33f)},Modifier.width(39.dp))
            SmallButton("Fit all",{fitAll()},Modifier.width(65.dp))
            SmallButton("‹ Tank",{jump(index-1)},Modifier.width(68.dp))
            FitText(frameLabel(frame).uppercase()+" · "+(zoom*100).roundToInt()+"%",14f,c.accent,Modifier.weight(1f),true)
            SmallButton("Tank ›",{jump(index+1)},Modifier.width(68.dp))
            if(focus!=null)SmallButton("Parent",{parentBranch()},Modifier.width(68.dp))
            else SmallButton("Family",{familyBranch()},Modifier.width(68.dp),enabled=TankSpecializationMap.rootId(frame) in owned&&TankSpecializationMap.familyRoot(frame) in owned)
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.surface).clipToBounds()
                .onSizeChanged{viewport=it}.testTag("tank-specialization-map")
                .semantics{
                    contentDescription="Tank specialization map. Thirty-three tanks, manual pan and zoom. Gems only."
                    customActions=map.points.filter{it.root||it.frame==frame}.take(180).map{p->
                        CustomAccessibilityAction("Inspect "+title(p)){inspect(p);true}}
                }
                .pointerInput(Unit){detectTransformGestures{centroid,pan,factor,_->
                    val w=size.width.toFloat();val h=size.height.toFloat();val old=scale(w,h)
                    val x=cx+(centroid.x-w/2)/old;val y=cy+(centroid.y-h/2)/old
                    zoom=(zoom*factor).coerceIn(.08f,8f);val s=scale(w,h)
                    cx=x-(centroid.x-w/2+pan.x)/s;cy=y-(centroid.y-h/2+pan.y)/s
                    liveClamp(w,h)
                }}
                .pointerInput(Unit){detectTapGestures{at->
                    val w=size.width.toFloat();val h=size.height.toFloat();val s=scale(w,h)
                    val x=cx+(at.x-w/2)/s;val y=cy+(at.y-h/2)/s
                    val p=liveMap.points.minByOrNull{hypot(it.x-x,it.y-y)}
                    if(p!=null&&hypot(p.x-x,p.y-y)*s<=max(14.dp.toPx(),(if(p.root)48f else 29f)*s))liveInspect(p)
                    else selection=null
                }}){
                val w=size.width;val h=size.height;val sc=scale(w,h)
                fun pos(p:TankSpecializationPoint)=Offset(w/2+(p.x-cx)*sc,h/2+(p.y-cy)*sc)
                fun onScreen(p:Offset,r:Float)=p.x+r>=0&&p.x-r<=w&&p.y+r>=0&&p.y-r<=h
                for(edge in map.edges){
                    val a=map.byKey[edge.a]?:continue;val b=map.byKey[edge.b]?:continue
                    val u=pos(a);val v=pos(b)
                    if((u.x<0&&v.x<0)||(u.x>w&&v.x>w)||(u.y<0&&v.y<0)||(u.y>h&&v.y>h))continue
                    drawLine(gem.copy(alpha=if(b.id in owned).9f else .45f),u,v,(if(b.id in owned)1.9f else 1f).dp.toPx())
                }
                for(p in map.points){
                    val at=pos(p)
                    val r=((if(p.root)48f else 25f)*sc).coerceIn(if(p.root)9.dp.toPx() else 3.dp.toPx(),if(p.root)48.dp.toPx() else 26.dp.toPx())
                    if(!onScreen(at,r*2))continue
                    val have=p.id in owned
                    val known=ledger.knowsTank(p.frame)
                    val available=if(p.root)ledger.canUnlockTank(p.frame) else ledger.canBuyTankResearch(p.frame,p.id)
                    val tint=if(known)gem else c.ink3
                    if(p.key==selection||available)drawCircle(tint.copy(alpha=.18f),r*1.35f,at)
                    if(p.root)drawCircle(tint.copy(alpha=.11f),r*1.7f,at,style=Stroke(.8.dp.toPx()))
                    if(TankMastery.purchase(p.id)?.gate==true){
                        val diamond=Path().apply{moveTo(at.x,at.y-r);lineTo(at.x+r,at.y);lineTo(at.x,at.y+r);lineTo(at.x-r,at.y);close()}
                        drawPath(diamond,if(have)tint.copy(alpha=.30f) else c.ground)
                        drawPath(diamond,tint.copy(alpha=if(have||available||p.key==selection)1f else .38f),style=Stroke((if(p.key==selection)2f else 1.2f).dp.toPx()))
                    }else{
                        drawCircle(if(have)tint.copy(alpha=.30f) else c.ground,r,at)
                        drawCircle(tint.copy(alpha=if(have||available||p.key==selection)1f else .38f),r,at,style=Stroke((if(p.key==selection)2f else 1.2f).dp.toPx()))
                    }
                    if(p.root&&known&&r>=8.dp.toPx()){
                        val pose=bounds[p.frame.ordinal].fit(r*1.65f,r*1.65f)
                        art.draw(drawContext.canvas.nativeCanvas,at.x-r*.825f+pose.x,at.y-r*.825f+pose.y,pose.radius,
                            pose.aimX,pose.aimY,CharacterDef.BALANCED,TankLook(),c.ink.toArgb(),c.accent.toArgb(),c.ground.toArgb(),evolution=p.frame)
                    }else if(p.root){
                        paint.textSize=(r*1.3f).coerceAtLeast(9.dp.toPx());paint.color=tint.toArgb();paint.style=Paint.Style.FILL
                        drawContext.canvas.nativeCanvas.drawText("?",at.x,at.y+paint.textSize*.35f,paint)
                    }else if(r>=4.dp.toPx()){
                        val glyph=when(PassiveExpansion.node(p.id)?.effect){
                            ExpansionEffect.POWER->SkillBonus.DAMAGE
                            ExpansionEffect.TEMPO->SkillBonus.FIRE_RATE
                            ExpansionEffect.MOBILITY->SkillBonus.SPEED
                            ExpansionEffect.REPAIR->SkillBonus.HEAL_POWER
                            else->SkillBonus.RANGE
                        }
                        skillGlyph(glyph,at,r*.58f,tint)
                    }
                    val label=if(p.root)frameLabel(p.frame) else if(sc>.23f||p.key==selection)title(p) else null
                    if(label!=null&&sc>.025f){
                        paint.textSize=(34f*sc).coerceIn(8.dp.toPx(),13.dp.toPx())
                        paint.style=Paint.Style.STROKE;paint.strokeWidth=2.dp.toPx();paint.color=c.surface.toArgb()
                        val y=at.y+r+paint.textSize+2.dp.toPx()
                        drawContext.canvas.nativeCanvas.drawText(label,at.x,y,paint)
                        paint.style=Paint.Style.FILL;paint.color=tint.toArgb()
                        drawContext.canvas.nativeCanvas.drawText(label,at.x,y,paint)
                    }
                }
            }
            if(node!=null){
                val known=ledger.knowsTank(node.frame);val have=node.id in owned
                val available=if(node.root)ledger.canUnlockTank(node.frame) else ledger.canBuyTankResearch(node.frame,node.id)
                val price=if(node.root)ledger.tankRootPrice(node.frame) else ledger.tankResearchPrice(node.id)?:0
                Column(Modifier.weight(.39f).fillMaxHeight().depotPanel().padding(8.dp).testTag("tank-specialization-inspector"),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        FitText(title(node),18f,c.ink,Modifier.weight(1f),true,maxLines=2)
                        SmallButton("×",{selection=null},Modifier.width(36.dp))
                    }
                    if(known&&node.root)EvolutionTankPreview(CharacterDef.BALANCED,TankLook(),node.frame,Modifier.fillMaxWidth().weight(.7f))
                    FitText(if(!known)"UNDISCOVERED" else if(have)"PERMANENTLY OWNED" else "$price Gems",15f,if(have)c.accent else gem,Modifier.fillMaxWidth(),true)
                    val detail=when{
                        !known->"Discover this tank during a real campaign first."
                        node.root->if(have){
                            val rank=profile.techniqueRank(node.frame)
                            "Three Gem mastery tracks · 8 ranks per layer. Ability $rank / ${Techniques.MAX_RANK}. "+if(node.frame.drones)"Assault is free; Focus/Guard in Family." else "Research affects this tank only."
                        }else "Unlock research for this tank. Includes any missing shared family gateway; it does not change campaign evolution or starting tanks."
                        else->{
                            val n=PassiveExpansion.node(node.id)
                            val tech=Techniques.purchase(node.id)
                            val mastery=TankMastery.purchase(node.id)
                            when{
                                mastery?.gate==true->"Open the next eight Gem-funded ${mastery.label.lowercase()} ranks. Finish them before unlocking another layer. The gate itself grants no stat bonus."
                                mastery!=null->{
                                    val count=profile.count(mastery.sector,mastery.effect)
                                    val before=PassiveExpansion.percent(count,mastery.sector,mastery.effect)
                                    val after=PassiveExpansion.percent(count+if(have)0 else 1,mastery.sector,mastery.effect)
                                    if(!have&&count>=PassiveExpansion.MAX_COUNT)"Effective stat cap reached. This rank is progression only."
                                    else String.format(Locale.US,"%s: %.2f%% → %.2f%% · Rank %d / %d",mastery.label,before*100,after*100,mastery.number,TankMastery.MAX_RANK)
                                }
                                n!=null->{
                                    val count=profile.count(n.sector,n.effect)
                                    val before=PassiveExpansion.percent(count,n.sector,n.effect)
                                    val after=PassiveExpansion.percent(count+if(have)0 else 1,n.sector,n.effect)
                                    String.format(Locale.US,"%s: %.3f%% → %.3f%%",n.effect.title,before*100,after*100)
                                }
                                tech!=null&&node.id.contains(":tech")->Techniques.of(node.frame).description(Techniques.rankOf(node.frame,node.id))
                                node.id==Techniques.modeId(1)->"Focus: attack in the aiming direction. If no target is in the cone, follow the command point."
                                else->"Guard: one drone prioritizes intercepting incoming shots, while the rest attack nearby enemies."
                            }
                        }
                    }
                    FitText(detail,13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=5)
                    if(known){
                        val explore=have&&!node.root&&TankSpecializationMap.allChildren(node.frame,node.id).isNotEmpty()
                        DepotAction(if(explore)"Explore branch" else if(have)"Owned" else if(node.root)"Unlock tank · $price" else "Unlock · $price",
                            {
                                if(explore)openBranch(node)
                                else if(node.root)onUnlock(node.frame)
                                else if(onBuy(node.frame,node.id)&&node.depth>=2){
                                    // The new children are beyond this bounded window.
                                    // Open their purchased parent; all root coordinates stay fixed.
                                    focus=node.id;index=node.frame.ordinal
                                    selection=node.key
                                    val r=TankSpecializationMap.root(node.frame);cx=r.x;cy=r.y-160f
                                }
                            },Modifier.fillMaxWidth().height(40.dp),enabled=available||explore,primary=available||explore,currency=if(explore||have)null else DepotCurrency.GEMS)
                    }
                }
            }
        }
        FitText("Gem mastery · Ability ranks · Drag / pinch · Family: shared research and drone modes",11f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
    }
}
