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
    val c=Theme.colors
    val gem=depotTint(DepotCurrency.GEMS)
    val laneColors=listOf(Color(0xFFE7AD76),Color(0xFF72CFC1),Color(0xFFBEA4ED),Color(0xFF81C7F4))
    val owned=ledger.expansions
    var index by rememberSaveable{mutableIntStateOf(TankEvolution.BASIC.ordinal)}
    var overview by rememberSaveable{mutableStateOf(true)}
    var legacyAnchor by rememberSaveable{mutableStateOf<String?>(null)}
    var selection by rememberSaveable{mutableStateOf<String?>(null)}
    val frame=TankEvolution.fromId(index)
    val map=remember(owned,index,overview,legacyAnchor){
        if(overview)TankSpecializationMap.overview()
        else legacyAnchor?.takeIf{it in owned&&TankSpecializationMap.belongs(frame,it)}?.let{TankSpecializationMap.legacy(frame,owned,it)}
            ?:TankSpecializationMap.research(frame,owned)
    }
    val profile=remember(owned){ledger.expansionProfile}
    var cx by rememberSaveable{mutableFloatStateOf(0f)}
    var cy by rememberSaveable{mutableFloatStateOf(0f)}
    var zoom by rememberSaveable{mutableFloatStateOf(1f)}
    var viewport by remember{mutableStateOf(IntSize.Zero)}
    var requestFit by remember{mutableStateOf(true)}
    val art=remember{TankArt()}
    val bounds=remember{TankEvolution.entries.map{EvolutionPreviewGeometry.bounds(it)}}
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=Typeface.DEFAULT_BOLD}}
    fun base(w:Float,h:Float)=min(w/1750f,h/1100f).coerceAtLeast(.0001f)
    fun scale(w:Float,h:Float)=base(w,h)*zoom
    fun clamp(w:Float,h:Float){
        if(w<=0f||h<=0f)return
        val s=scale(w,h)
        cx=cx.coerceIn(map.minX-w/s*.16f,map.maxX+w/s*.16f)
        cy=cy.coerceIn(map.minY-h/s*.16f,map.maxY+h/s*.16f)
    }
    fun changeZoom(f:Float){zoom=(zoom*f).coerceIn(.025f,8f);clamp(viewport.width.toFloat(),viewport.height.toFloat())}
    fun fitAll(){
        val w=viewport.width.toFloat();val h=viewport.height.toFloat()
        if(w<=0f||h<=0f)return
        cx=(map.minX+map.maxX)/2;cy=(map.minY+map.maxY)/2
        zoom=(min(w/(map.maxX-map.minX),h/(map.maxY-map.minY))/base(w,h)*.98f).coerceIn(.025f,8f)
    }
    // Fit only for explicit navigation, not after purchases or rerenders.
    LaunchedEffect(viewport,requestFit,map.overview){
        if(requestFit&&viewport.width>0&&viewport.height>0){fitAll();requestFit=false}
    }
    fun visibleType(f:TankEvolution)=!f.secret||ledger.knowsTank(f)
    fun frameLabel(f:TankEvolution)=if(visibleType(f))f.label else "???"
    fun title(p:TankSpecializationPoint)=if(p.root)frameLabel(p.frame)
        else PassiveExpansion.node(p.id)?.name?:Techniques.purchase(p.id)?.title?:"Research"
    fun openType(i:Int){
        index=(i+TankEvolution.entries.size)%TankEvolution.entries.size
        overview=false;legacyAnchor=null;requestFit=false
        val f=TankEvolution.fromId(index)
        selection=TankSpecializationMap.detailRoot(f).key
        cx=if(TankSpecializationMap.rootId(f) in owned)330f else 0f
        cy=0f;zoom=1f
    }
    fun allTanks(){
        overview=true;legacyAnchor=null;selection=null;requestFit=true
    }
    fun inspect(p:TankSpecializationPoint){
        if(overview){openType(p.frame.ordinal);return}
        selection=p.key
    }
    fun openLegacy(id:String){
        if(id !in owned||!TankSpecializationMap.belongs(frame,id))return
        legacyAnchor=id;overview=false;selection=TankSpecializationPoint.key(frame,id)
        cx=280f;cy=0f;zoom=1f;requestFit=false
    }
    fun parentBranch(){
        val id=legacyAnchor
        if(id==null){allTanks();return}
        if(id==TankSpecializationMap.rootId(frame)||id==TankSpecializationMap.familyRoot(frame)){openType(index);return}
        val parent=TankSpecializationMap.parent(id)?.takeIf{it in owned&&TankSpecializationMap.belongs(frame,it)}
        if(parent!=null)openLegacy(parent) else openType(index)
    }
    fun latest(){
        val lane=selection?.let{map.byKey[it]?.lane}?:-1
        val candidate=map.points.filter{!it.root&&it.id !in owned&&(lane<0||it.lane==lane)}
            .maxByOrNull{it.x}?:map.points.maxByOrNull{it.x}?:return
        selection=candidate.key;cx=candidate.x-200f;cy=candidate.y;zoom=1.2f
    }
    val liveMap by rememberUpdatedState(map)
    val liveInspect by rememberUpdatedState<(TankSpecializationPoint)->Unit>({inspect(it)})
    val liveClamp by rememberUpdatedState<(Float,Float)->Unit>({w,h->clamp(w,h)})
    val node=selection?.let{map.byKey[it]}
    BackHandler{if(overview)onBack() else parentBranch()}
    Column(Modifier.fillMaxSize().background(c.ground).padding(7.dp).testTag("tank-specialization-tree"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth().height(43.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            SmallButton("‹ Passives",onBack,Modifier.width(90.dp))
            FitText(if(overview)"TANK TECH TREE" else if(legacyAnchor!=null)"LEGACY RESEARCH" else "TANK RESEARCH",20f,c.ink,Modifier.weight(1f),true)
            FitText("${TankEvolution.entries.count{TankSpecializationMap.rootId(it) in owned}} / ${TankEvolution.entries.size} research unlocked",12f,c.ink2,Modifier.weight(1f))
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.width(95.dp))
        }
        Row(Modifier.fillMaxWidth().height(38.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
            SmallButton("−",{changeZoom(.75f)},Modifier.width(38.dp))
            SmallButton("+",{changeZoom(1.33f)},Modifier.width(38.dp))
            SmallButton("Fit all",{fitAll()},Modifier.width(60.dp))
            SmallButton("All tanks",{allTanks()},Modifier.width(74.dp),active=overview)
            SmallButton("‹ Tank",{openType(index-1)},Modifier.width(65.dp))
            FitText((if(overview)"EVOLUTION OVERVIEW" else frameLabel(frame).uppercase())+" · "+(zoom*100).roundToInt()+"%",13f,c.accent,Modifier.weight(1f),true,maxLines=2)
            SmallButton("Tank ›",{openType(index+1)},Modifier.width(65.dp))
            if(!overview){
                if(legacyAnchor!=null)SmallButton("Parent",{parentBranch()},Modifier.width(63.dp))
                else SmallButton("Latest",{latest()},Modifier.width(63.dp),enabled=TankSpecializationMap.rootId(frame) in owned)
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.surface).clipToBounds()
                .onSizeChanged{viewport=it}.testTag("tank-specialization-map")
                .semantics{
                    contentDescription=if(overview)"Tank evolution tree. Select an individual tank to open its own Gem research." else "Research for "+frameLabel(frame)+". Separate upgrade paths, drag and pinch."
                    customActions=map.points.filter{it.root||it.id !in owned||it.key==selection}.take(180).map{p->
                        CustomAccessibilityAction("Inspect "+title(p)){inspect(p);true}}
                }
                .pointerInput(Unit){detectTransformGestures{centroid,pan,factor,_->
                    val w=size.width.toFloat();val h=size.height.toFloat();val old=scale(w,h)
                    val x=cx+(centroid.x-w/2)/old;val y=cy+(centroid.y-h/2)/old
                    zoom=(zoom*factor).coerceIn(.025f,8f);val s=scale(w,h)
                    cx=x-(centroid.x-w/2+pan.x)/s;cy=y-(centroid.y-h/2+pan.y)/s
                    liveClamp(w,h)
                }}
                .pointerInput(Unit){detectTapGestures{at->
                    val w=size.width.toFloat();val h=size.height.toFloat();val s=scale(w,h)
                    val x=cx+(at.x-w/2)/s;val y=cy+(at.y-h/2)/s
                    val p=liveMap.points.filter{
                        abs(it.x-x)<=(if(it.root)TankSpecializationMap.ROOT_W else TankSpecializationMap.NODE_W)*.5f+12f&&
                        abs(it.y-y)<=(if(it.root)TankSpecializationMap.ROOT_H else TankSpecializationMap.NODE_H)*.5f+12f
                    }.minByOrNull{hypot(it.x-x,it.y-y)}
                    if(p!=null)liveInspect(p)else selection=null
                }}){
                val w=size.width;val h=size.height;val sc=scale(w,h)
                fun pos(p:TankSpecializationPoint)=Offset(w/2+(p.x-cx)*sc,h/2+(p.y-cy)*sc)
                fun label(value:String,x:Float,y:Float,ideal:Float,maxWidth:Float,tint:Color,bold:Boolean=true){
                    paint.style=Paint.Style.FILL;paint.color=tint.toArgb()
                    paint.typeface=if(bold)Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    paint.textSize=ideal*sc
                    val measured=paint.measureText(value)
                    if(measured>maxWidth&&measured>0f)paint.textSize*=maxWidth/measured
                    if(paint.textSize>=4f)drawContext.canvas.nativeCanvas.drawText(value,x,y,paint)
                }
                fun tint(p:TankSpecializationPoint)=if(p.root)gem else laneColors.getOrElse(p.lane){gem}
                // The overview follows the actual evolution parent links, with
                // orthogonal buses. These are navigation links, never purchase gates.
                for(edge in map.edges){
                    val a=map.byKey[edge.a]?:continue;val b=map.byKey[edge.b]?:continue
                    val u=pos(a);val v=pos(b)
                    val color=if(overview)c.ink2.copy(alpha=.45f) else tint(b).copy(alpha=if(b.id in owned).9f else .52f)
                    val width=(if(b.id in owned)4f else 2.6f)*sc
                    val lineWidth=max(.65.dp.toPx(),width)
                    if(overview){
                        val top=u.y+TankSpecializationMap.ROOT_H*.5f*sc
                        val bottom=v.y-TankSpecializationMap.ROOT_H*.5f*sc
                        val mid=(top+bottom)*.5f
                        drawLine(color,Offset(u.x,top),Offset(u.x,mid),lineWidth)
                        drawLine(color,Offset(u.x,mid),Offset(v.x,mid),lineWidth)
                        drawLine(color,Offset(v.x,mid),Offset(v.x,bottom),lineWidth)
                    }else{
                        // Stop at the visible card edges, not at their centers.
                        // Translucent owned cards must never show lines over art or labels.
                        fun boundary(p:TankSpecializationPoint,center:Offset,toward:Offset):Offset{
                            val dx=toward.x-center.x;val dy=toward.y-center.y
                            val hw=(if(p.root)TankSpecializationMap.ROOT_W else TankSpecializationMap.NODE_W)*sc*.5f
                            val hh=(if(p.root)TankSpecializationMap.ROOT_H else TankSpecializationMap.NODE_H)*sc*.5f
                            val t=min(if(abs(dx)>1e-5f)hw/abs(dx) else Float.POSITIVE_INFINITY,
                                if(abs(dy)>1e-5f)hh/abs(dy) else Float.POSITIVE_INFINITY).coerceIn(0f,1f)
                            return Offset(center.x+dx*t,center.y+dy*t)
                        }
                        drawLine(color,boundary(a,u,v),boundary(b,v,u),lineWidth)
                    }
                }
                for(p in map.points){
                    val at=pos(p)
                    val cw=(if(p.root)TankSpecializationMap.ROOT_W else TankSpecializationMap.NODE_W)*sc
                    val ch=(if(p.root)TankSpecializationMap.ROOT_H else TankSpecializationMap.NODE_H)*sc
                    if(at.x+cw/2<0||at.x-cw/2>w||at.y+ch/2<0||at.y-ch/2>h)continue
                    val have=p.id in owned
                    val known=visibleType(p.frame)
                    val available=if(p.root)ledger.canUnlockTank(p.frame) else ledger.canBuyTankResearch(p.frame,p.id)
                    val color=if(known)tint(p) else c.ink3
                    val corner=CornerRadius(15f*sc)
                    val top=Offset(at.x-cw/2,at.y-ch/2)
                    drawRoundRect(if(have)color.copy(alpha=.16f) else c.ground,top,Size(cw,ch),corner)
                    drawRoundRect(color.copy(alpha=if(have||available||p.key==selection).94f else .40f),top,Size(cw,ch),corner,
                        style=Stroke(max(.7.dp.toPx(),(if(p.key==selection)5f else 2.5f)*sc)))
                    if(p.root){
                        if(known){
                            val pose=bounds[p.frame.ordinal].fit(116f*sc,79f*sc)
                            if(pose.radius>0f)art.draw(drawContext.canvas.nativeCanvas,at.x-58f*sc+pose.x,at.y-75f*sc+pose.y,pose.radius,
                                pose.aimX,pose.aimY,CharacterDef.BALANCED,TankLook(),c.ink.toArgb(),c.accent.toArgb(),c.ground.toArgb(),evolution=p.frame)
                        }else label("?",at.x,at.y-20f*sc,59f,cw*.85f,c.ink3)
                        label(frameLabel(p.frame),at.x,at.y+34f*sc,40f,cw*.91f,c.ink)
                        val state=if(!known)"SECRET" else if(have)"RESEARCH OPEN" else "${ledger.tankRootPrice(p.frame)} GEMS"
                        label(state,at.x,at.y+62f*sc,25f,cw*.91f,color,false)
                    }else{
                        val mastery=TankMastery.purchase(p.id)
                        val gate=mastery?.gate==true
                        val name=title(p).substringBefore(" · ")
                        val glyph=when(PassiveExpansion.node(p.id)?.effect){
                            ExpansionEffect.POWER->SkillBonus.DAMAGE
                            ExpansionEffect.TEMPO->SkillBonus.FIRE_RATE
                            ExpansionEffect.MOBILITY->SkillBonus.SPEED
                            ExpansionEffect.REPAIR->SkillBonus.HEAL_POWER
                            else->SkillBonus.RANGE
                        }
                        val icon=Offset(at.x-cw*.35f,at.y)
                        val r=19f*sc
                        if(gate){
                            val diamond=Path().apply{moveTo(icon.x,icon.y-r);lineTo(icon.x+r,icon.y);lineTo(icon.x,icon.y+r);lineTo(icon.x-r,icon.y);close()}
                            drawPath(diamond,color.copy(alpha=if(have).8f else .25f))
                            drawPath(diamond,color,style=Stroke(max(.7.dp.toPx(),2f*sc)))
                        }else if(r>=3f)skillGlyph(glyph,icon,r,color)
                        val tx=at.x+cw*.09f
                        label(name,tx,at.y-9f*sc,28f,cw*.69f,c.ink)
                        val rank=mastery?.let{if(it.gate)"L${it.number}" else "R${it.number}"}?:Techniques.rankOf(p.frame,p.id).takeIf{it>0}?.let{"R$it"}?:""
                        label((if(rank.isEmpty())"" else "$rank · ")+(if(have)"OWNED" else "${ledger.tankResearchPrice(p.id)?:0} GEMS"),
                            tx,at.y+25f*sc,25f,cw*.70f,color,false)
                    }
                }
            }
            if(node!=null&&!overview){
                val known=visibleType(node.frame);val have=node.id in owned
                val available=if(node.root)ledger.canUnlockTank(node.frame) else ledger.canBuyTankResearch(node.frame,node.id)
                val price=if(node.root)ledger.tankRootPrice(node.frame) else ledger.tankResearchPrice(node.id)?:0
                Column(Modifier.weight(.39f).fillMaxHeight().depotPanel().padding(8.dp).testTag("tank-specialization-inspector"),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        FitText(title(node),18f,c.ink,Modifier.weight(1f),true,maxLines=2)
                        SmallButton("×",{selection=null},Modifier.width(36.dp))
                    }
                    if(known&&node.root)EvolutionTankPreview(CharacterDef.BALANCED,TankLook(),node.frame,Modifier.fillMaxWidth().weight(.58f))
                    FitText(if(!known)"UNDISCOVERED" else if(have)"PERMANENTLY OWNED" else "$price Gems",15f,if(have)c.accent else gem,Modifier.fillMaxWidth(),true)
                    val detail=when{
                        !known->"Discover this secret tank during a real campaign first."
                        node.root->if(have){
                            val rank=profile.techniqueRank(node.frame)
                            "Independent ${node.frame.label} research. Three mastery tracks, eight ranks per layer. Ability $rank / ${Techniques.MAX_RANK}. Upgrades apply to this type."
                        }else "Unlock ${node.frame.label} research with Gems. Includes any missing legacy gateway. Does not unlock a starting tank or alter campaign evolution."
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
                    FitText(detail,13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=6)
                    if(known){
                        val explore=legacyAnchor!=null&&have&&node.id!=legacyAnchor&&TankSpecializationMap.allChildren(node.frame,node.id).isNotEmpty()
                        DepotAction(if(explore)"Explore branch" else if(have)"Owned" else if(node.root)"Unlock tank · $price" else "Unlock · $price",
                            {if(explore)openLegacy(node.id) else if(node.root){
                                if(onUnlock(node.frame)){cx=330f;cy=0f;zoom=1f}
                            }else onBuy(node.frame,node.id)},
                            Modifier.fillMaxWidth().height(38.dp),enabled=available||explore,primary=available||explore,currency=if(explore||have)null else DepotCurrency.GEMS)
                        if(node.root&&have&&legacyAnchor==null){
                            val familyRoot=TankSpecializationMap.familyRoot(frame)
                            val oldFrame=owned.any{id->id.startsWith(node.id)&&id!=node.id&&id.substringAfter(':').all{it in '0'..'3'}}
                            val oldFamily=familyRoot in owned&&(frame.drones||owned.any{id->id.startsWith(familyRoot)&&id!=familyRoot})
                            if(oldFrame||oldFamily)Row(Modifier.fillMaxWidth().height(31.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                if(oldFrame)SmallButton("Legacy",{openLegacy(node.id)},Modifier.weight(1f))
                                if(oldFamily)SmallButton(if(frame.drones)"Drone modes" else "Shared legacy",
                                    {openLegacy(familyRoot)},Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        FitText(if(overview)"Select any tank type · Evolution links are navigation, not research prerequisites · Drag / pinch"
            else if(legacyAnchor!=null)"Existing research and command purchases · Parent returns to your individual tank"
            else "Damage · Reload / replacement · Ability · Signature · Gems only · Drag / pinch · Latest jumps to the next rank",
            11f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
    }
}
