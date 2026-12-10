package dev.david.tessel.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*
import kotlin.math.*

private fun effectLabel(n:ExpansionNode):String {
    val sector=PassiveExpansion.sectors[n.sector]
    val family=sector.frame?.let(PassiveExpansion::family)?:SpecializationFamily.entries.getOrNull(sector.id-1)
    return when(n.effect){
        ExpansionEffect.POWER->when(family){
            SpecializationFamily.DRONE->"Drone impact";SpecializationFamily.MELEE->"Ram impact"
            SpecializationFamily.CANNON->"Shell damage";else->"Weapon power"
        }
        ExpansionEffect.TEMPO->when(family){
            SpecializationFamily.MELEE->"Shield recharge";SpecializationFamily.DRONE->"Drone replacement"
            null->"Weapon / shield efficiency";else->"Firing rate"
        }
        ExpansionEffect.MOBILITY->"Movement speed"
        ExpansionEffect.REPAIR->"Regeneration rate"
        ExpansionEffect.SIGNATURE->PassiveExpansion.signatureForSector(n.sector)?.label?:"Signature tuning"
    }
}
private fun expansionTint(n:ExpansionNode,dark:Boolean):Color{
    val sector=PassiveExpansion.sectors[n.sector]
    val family=sector.frame?.let(PassiveExpansion::family)?:SpecializationFamily.entries.getOrNull(sector.id-1)
    val colors=if(dark)listOf(0xFF8DBEBE,0xFF84C5F4,0xFFEAC46C,0xFFC9AEFA,0xFFFFA783,0xFF79D4AB,0xFFF19B9B)
        else listOf(0xFF367D80,0xFF2868A4,0xFF93630B,0xFF7750A5,0xFFAE541D,0xFF267C50,0xFFAE4B58)
    return if(family==null)Color(if(dark)0xFFE8CF8B else 0xFF8C6514) else Color(colors[family.ordinal])
}
private fun percent(v:Float)=java.lang.String.format(java.util.Locale.US,"%.2f%%",v*100f)
private fun scope(n:ExpansionNode)=when{
    n.sector==0->"Every tank"
    n.sector<PassiveExpansion.FRAME_BASE->PassiveExpansion.sectors[n.sector].title+" family"
    else->PassiveExpansion.sectors[n.sector].title+" only"
}

@Composable
private fun PassiveForest(ledger:Ledger,map:ExpansionMap,selected:String?,onSelect:(String)->Unit,modifier:Modifier=Modifier){
    val c=Theme.colors;val owned=ledger.expansions
    val current by rememberUpdatedState(map)
    val callback by rememberUpdatedState(onSelect)
    val paint=remember{Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER;typeface=Typeface.DEFAULT_BOLD}}
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).background(c.surface).testTag("expansion-map")
        .semantics{contentDescription="Permanent gem specialization network"
            customActions=map.points.mapNotNull{p->PassiveExpansion.node(p.id)?.let{n->CustomAccessibilityAction("Inspect "+n.name){callback(p.id);true}}}}
        .pointerInput(Unit){detectTapGestures{at->
            val m=current;val sc=min(size.width/m.width,size.height/m.height)
            val nearest=m.points.minByOrNull{p->hypot(at.x-size.width/2f-p.x*sc,at.y-size.height/2f-p.y*sc)}
            if(nearest!=null&&hypot(at.x-size.width/2f-nearest.x*sc,at.y-size.height/2f-nearest.y*sc)<=max(16.dp.toPx(),22f*sc))callback(nearest.id)
        }}){
        val sc=min(size.width/map.width,size.height/map.height)
        fun pos(p:ExpansionPoint)=center+Offset(p.x*sc,p.y*sc)
        val byId=map.points.associateBy{it.id}
        for(e in map.edges){
            val a=byId[e.a]?:continue;val b=byId[e.b]?:continue
            val n=PassiveExpansion.node(e.b)?:continue
            val tint=expansionTint(n,c.dark)
            val strong=e.a in owned&&e.b in owned
            val visible=e.a in owned||strong
            drawLine(tint.copy(alpha=if(strong).90f else if(visible).58f else .24f),pos(a),pos(b),if(strong)1.9.dp.toPx() else 1.dp.toPx())
        }
        for(p in map.points){
            val n=PassiveExpansion.node(p.id)?:continue;val at=pos(p)
            val own=n.id in owned
            val available=PassiveExpansion.canBuy(n.id,owned,ledger.gems,ledger.researchSkills!=0L)
            val revealed=PassiveExpansion.parent(n)?.let{it in owned}?:true
            val tint=expansionTint(n,c.dark)
            val root=n.path.isEmpty()
            val rr=max(6.dp.toPx(),(if(root)24f else 19f)*sc)
            if(available||selected==n.id)drawCircle(tint.copy(alpha=.20f),rr+4.dp.toPx(),at)
            drawCircle(if(own)tint.copy(alpha=.85f) else c.ground,rr,at)
            drawCircle(tint.copy(alpha=if(own||available||selected==n.id)1f else if(revealed).60f else .31f),rr,at,style=Stroke(if(selected==n.id)2.dp.toPx() else 1.15.dp.toPx()))
            if(root){
                val diamond=Path().apply{moveTo(at.x,at.y-rr*.56f);lineTo(at.x+rr*.48f,at.y);lineTo(at.x,at.y+rr*.56f);lineTo(at.x-rr*.48f,at.y);close()}
                drawPath(diamond,if(own)c.ground else tint.copy(alpha=if(revealed).9f else .5f),style=Stroke(1.3.dp.toPx()))
            }else{
                val bonus=when(n.effect){ExpansionEffect.POWER->SkillBonus.DAMAGE;ExpansionEffect.TEMPO->SkillBonus.FIRE_RATE;ExpansionEffect.MOBILITY->SkillBonus.SPEED;ExpansionEffect.REPAIR->SkillBonus.HEAL_POWER;ExpansionEffect.SIGNATURE->SkillBonus.LUCK}
                skillGlyph(bonus,at,rr*.55f,if(own)c.ground else tint)
            }
            // Keep the overview readable: the seven family labels and the
            // selected sector are visible, with exact tank names in the inspector.
            if(!root||n.sector<PassiveExpansion.FRAME_BASE||selected==n.id){
                val name=if(root)PassiveExpansion.sectors[n.sector].title else n.name
                val labelSize=max(8.dp.toPx(),min(13.dp.toPx(),16f*sc))
                paint.textSize=labelSize
                val half=paint.measureText(name)*.5f+2f
                val tx=at.x.coerceIn(half,max(half,size.width-half))
                val ty=(at.y+rr+labelSize+3f).coerceIn(labelSize,size.height-2f)
                paint.color=c.surface.toArgb();paint.style=Paint.Style.STROKE;paint.strokeWidth=2.dp.toPx()
                drawContext.canvas.nativeCanvas.drawText(name,tx,ty,paint)
                paint.style=Paint.Style.FILL;paint.color=tint.copy(alpha=if(revealed||own).95f else .56f).toArgb()
                drawContext.canvas.nativeCanvas.drawText(name,tx,ty,paint)
            }
        }
    }
}

@Composable
fun PassiveExpansionScreen(ledger:Ledger,onBuy:(String)->Unit,onBack:()->Unit){
    val c=Theme.colors
    val owned=ledger.expansions
    var focus by rememberSaveable{mutableStateOf<String?>(null)}
    var selected by rememberSaveable{mutableStateOf(PassiveExpansion.root(0))}
    var showTechniques by rememberSaveable{mutableStateOf(false)}
    var previousOwned by remember{mutableStateOf(owned)}
    LaunchedEffect(owned){if(focus==null&&selected in owned&&selected !in previousOwned)focus=selected;previousOwned=owned}
    val map=remember(focus,owned){focus?.let{ExpansionMap.branch(it,owned)}?:ExpansionMap.overview()}
    val n=PassiveExpansion.node(selected)?:PassiveExpansion.node(PassiveExpansion.root(0))!!
    val profile=remember(owned){ExpansionProfile.fromOwned(owned)}
    val have=selected in owned
    val canBuy=ledger.canBuyExpansion(selected)
    val parent=PassiveExpansion.parent(n)
    fun up(){
        val f=focus
        if(f==null){onBack();return}
        val node=PassiveExpansion.node(f)
        focus=if(node!=null&&node.path.isNotEmpty())node.id.dropLast(1)else null
        selected=focus?:PassiveExpansion.root(node?.sector?:0)
    }
    BackHandler{if(showTechniques)showTechniques=false else up()}
    if(showTechniques){TechniquePanel(ledger,n.sector,onBuy,{showTechniques=false});return}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(7.dp).testTag("permanent-expansion"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            SmallButton(if(focus==null)"Core tree" else "Back",{up()},Modifier.width(83.dp))
            Column(Modifier.weight(1f)){
                FitText(if(focus==null)"PERMANENT PASSIVES · SPECIALIZATIONS" else PassiveExpansion.sectors[n.sector].title.uppercase()+" · BRANCH",18f,c.ink,Modifier.fillMaxWidth(),true)
                FitText("${owned.size} expansions owned · earned through campaign victories",12f,c.ink2,Modifier.fillMaxWidth())
            }
            FitText("◇ ${ledger.walletBalanceLabel(DepotCurrency.GEMS)} gems",18f,c.coin,bold=true)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
            val inspector:@Composable (Modifier)->Unit={mod->
                Column(mod.clip(RoundedCornerShape(12.dp)).background(c.surface).border(1.dp,c.line,RoundedCornerShape(12.dp)).padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    FitText(n.name,19f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                    FitText(scope(n)+" · Depth ${n.depth}",12f,expansionTint(n,c.dark),Modifier.fillMaxWidth())
                    FitText(effectLabel(n),14f,c.ink2,Modifier.fillMaxWidth(),true)
                    val count=profile.count(n.sector,n.effect)
                    val before=PassiveExpansion.percent(count,n.sector,n.effect)
                    val after=PassiveExpansion.percent(if(have)count else count+1,n.sector,n.effect)
                    FitText(if(have)"+${percent(before)} sector bonus" else "${percent(before)} → ${percent(after)} sector bonus",20f,c.accent,Modifier.fillMaxWidth(),true)
                    FitText(when{
                        have->"Owned permanently. Applies in future campaigns for the matching tank."
                        !ResearchProgress.edgeReached(ledger.researchSkills)&&selected==PassiveExpansion.root(0)->"Reach an outer Gold node first."
                        ledger.researchSkills==0L->"Unlock a core passive with Gold first."
                        parent!=null&&parent !in owned->"Unlock the connected gateway first."
                        ledger.gems<n.price->"Needs ${n.price} gems. Win the campaign to earn more."
                        else->"Purchase to reveal ${PassiveExpansion.children(n.id).size} additional connected upgrades."
                    },13f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=4)
                    if(have){
                        SmallButton("Explore branch",{focus=n.id;selected=n.id},Modifier.fillMaxWidth(),enabled=PassiveExpansion.children(n.id).isNotEmpty(),active=true)
                    }else SmallButton("Unlock · ${n.price} gems",{onBuy(n.id)},Modifier.fillMaxWidth(),enabled=canBuy,active=canBuy)
                    if(n.sector>=PassiveExpansion.FRAME_BASE||n.sector==Techniques.droneSector)
                        SmallButton(if(n.sector==Techniques.droneSector)"Drone modes" else "Active skill",{showTechniques=true},Modifier.fillMaxWidth())
                }
            }
            if(maxWidth>=maxHeight*1.35f){
                Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    PassiveForest(ledger,map,selected,{selected=it},Modifier.weight(.67f).fillMaxHeight())
                    inspector(Modifier.weight(.33f).fillMaxHeight())
                }
            }else Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
                PassiveForest(ledger,map,selected,{selected=it},Modifier.weight(.58f).fillMaxWidth())
                inspector(Modifier.weight(.42f).fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            SmallButton("All sectors",{focus=null;selected=PassiveExpansion.root(n.sector)},Modifier.weight(1f))
            SmallButton("Next frontier",{
                val next=PassiveExpansion.frontier(owned,n.sector).firstOrNull()
                if(next!=null){focus=if(next.path.isNotEmpty())next.id.dropLast(1)else null;selected=next.id}
            },Modifier.weight(1f))
            SmallButton("Parent",{up()},Modifier.weight(1f),enabled=focus!=null)
        }
    }
}
