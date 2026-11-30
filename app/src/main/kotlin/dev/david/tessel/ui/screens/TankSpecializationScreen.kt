package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.ArsenalFrameStats
import dev.david.tessel.core.stats.*
import dev.david.tessel.ui.theme.Theme
import kotlin.math.*

internal fun nextMastery(l:Ledger,f:TankEvolution,e:ExpansionEffect):String? {
    val rank=l.masteryRank(f,e)+1
    if(rank>TankMastery.MAX_RANK)return null
    val gate=TankMastery.id(f,e,(rank-1)/TankMastery.PER_LAYER+1,true)
    return if(gate in l.expansions) TankMastery.id(f,e,rank) else gate
}

private fun improvement(l:Ledger,f:TankEvolution,id:String):String {
    val p=TankMastery.purchase(id) ?: return ""
    if(p.gate)return "Opens ranks ${(p.number-1)*TankMastery.PER_LAYER+1}–${p.number*TankMastery.PER_LAYER} · ${p.label}"
    val preview=l.copy().apply{setTestWallet(false,true)}
    if(!preview.buyTankResearch(f,id))return "Requires the previous rank"
    fun stats(account:Ledger)=ArsenalFrameStats.forFrame(f,account.expansionProfile,account.researchSkills).run{primary+secondary}
    return stats(l).zip(stats(preview)).firstOrNull{it.first.value!=it.second.value}?.let{(a,b)->"${a.label}  ${a.value} → ${b.value}"}
        ?: "${p.label} mastery  ${p.number-1} → ${p.number}"
}

@Composable
internal fun TankSpecializationScreen(ledger:Ledger,onUnlock:(TankEvolution)->Boolean,
    onBuy:(TankEvolution,String)->Boolean,onBack:()->Unit,onCore:()->Boolean={false},
    onBridge:(String)->Boolean={false},onPrestige:((TankEvolution,Int)->Boolean)?=null,
    listFirst:Boolean=false,backLabel:String="‹ Home",onPassives:(()->Unit)?=null) {
    var focus by rememberSaveable{mutableIntStateOf(-1)}
    var directory by rememberSaveable{mutableStateOf(listFirst)}
    var lane by rememberSaveable(focus){mutableIntStateOf(0)}
    var licenses by rememberSaveable{mutableStateOf(false)}
    var prestige by rememberSaveable{mutableStateOf(false)}
    val f=TankEvolution.entries.getOrNull(focus)
    val known=TankEvolution.entries.filter{ledger.revealsTank(it)||it in OrganicResearch.starters}
    fun back(){if(directory)directory=false else if(f!=null)focus=-1 else onBack()}
    BackHandler(onBack=::back)
    val c=Theme.colors
    AdaptiveMenu { Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)){
        Row(Modifier.fillMaxWidth().height(37.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            DepotAction(if(f!=null||directory)"‹ Overview" else backLabel,::back,Modifier.width(103.dp).fillMaxHeight())
            FitText(f?.label?:"Tank research",22f,c.ink,Modifier.weight(1f),true)
            DepotWallet(DepotCurrency.GEMS,ledger.gems)
            if(f==null&&!directory&&onPassives!=null)DepotAction("Passives",onPassives,Modifier.width(77.dp).fillMaxHeight())
            DepotAction("Find tank",{directory=!directory},Modifier.width(88.dp).fillMaxHeight())
        }
        Row(Modifier.fillMaxSize().padding(top=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            val neighborhood=if(f==null)known else known.filter{it==f||it==OrganicResearch.parent(f)||OrganicResearch.parent(it)==f||OrganicResearch.bridges.any{b->b.applies(f)&&b.applies(it)}}
            if(directory) Column(Modifier.weight(.48f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(5.dp)){
                for(t in known)DepotAction(t.label,{focus=t.ordinal;directory=false},Modifier.fillMaxWidth().height(41.dp))
            } else Lineage(neighborhood,f,ledger,{focus=it.ordinal},Modifier.weight(.48f).fillMaxHeight())
            Column(Modifier.weight(.52f).fillMaxHeight().depotPanel().padding(8.dp),verticalArrangement=Arrangement.SpaceBetween){
                if(f==null){
                    FitText(if(ledger.tankCore)"Choose a tank" else "Tank research core",23f,c.ink,Modifier.fillMaxWidth(),true)
                    TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.fillMaxWidth().weight(1f),TankEvolution.BASIC)
                    FitText(if(ledger.tankCore)"Select a hull to view its upgrades and connected tanks." else "Unlock the core to begin research on the five starting hulls.",15f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                    if(!ledger.tankCore)DepotAction("Unlock core · ${GameBalance.Organic.coreGems} Gems",{onCore()},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.gems>=GameBalance.Organic.coreGems,primary=true)
                }else{
                    val owned=ledger.ownsTank(f)
                    val xp=ledger.campaign.experience(f)
                    val level=CampaignBook.level(xp)
                    FitText(f.detail,16f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                    FitText("Level $level · $xp XP · Prestige ${ledger.level(f)}",12f,c.accent,Modifier.fillMaxWidth())
                    Box(Modifier.fillMaxWidth().height(4.dp).background(c.track)){Box(Modifier.fillMaxWidth((xp.toFloat()/CampaignBook.levels[minOf(level,9)]).coerceIn(0f,1f)).fillMaxHeight().background(c.accent))}
                    if(!owned){
                        val parent=OrganicResearch.parent(f)
                        FitText(if(!ledger.tankCore)"Requires the research core" else parent?.let{"Evolution from ${it.label}"}?:"Starting lineage",15f,c.ink2,Modifier.fillMaxWidth())
                        val ability=Techniques.of(f)
                        FitText("${ability.name} · ${ability.description(1)}",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                        if(!ledger.tankCore)DepotAction("Unlock core · ${GameBalance.Organic.coreGems} Gems",{onCore()},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.gems>=GameBalance.Organic.coreGems,primary=true)
                        else DepotAction("Unlock ${f.label} · ${ledger.tankRootPrice(f)} Gems",{onUnlock(f)},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.canUnlockTank(f),primary=true)
                    }else{
                        val bridges=OrganicResearch.bridges.filter{it.applies(f)&&it.a in known&&it.b in known}
                        val labels=TankMastery.effects.map{TankMastery.purchase(TankMastery.id(f,it,1))!!.label}+listOf("Ability")+bridges.map{"Shared · ${it.title}"}
                        var options by rememberSaveable(focus){mutableStateOf(false)}
                        val index=lane.coerceIn(labels.indices)
                        DepotAction("${labels[index]}  ▾",{options=!options},Modifier.fillMaxWidth().height(37.dp))
                        if(options)Column(Modifier.weight(1f).verticalScroll(rememberScrollState())){
                            labels.forEachIndexed{i,label->DepotAction(label,{lane=i;options=false},Modifier.fillMaxWidth().height(38.dp),primary=index==i)}
                        } else {
                            val ability=Techniques.of(f)
                            val rank=ledger.expansionProfile.techniqueRank(f)
                            val bridge=bridges.getOrNull(index-4)
                            val id=when(index){in 0..2->nextMastery(ledger,f,TankMastery.effects[index]);3->if(rank<Techniques.MAX_RANK)Techniques.rankId(f,rank+1) else null;else->bridge?.id}
                            val detail=remember(ledger,id,index){
                                when{
                                    bridge!=null->"${bridge.a.label} + ${bridge.b.label} · +${bridge.counts} ${bridge.effect.title} counts on both tanks"
                                    index==3->{
                                        val next=(rank+1).coerceAtMost(Techniques.MAX_RANK)
                                        val previous=if(rank==0)"" else "${ability.duration(rank)}s → ${ability.duration(next)}s · "
                                        "Tap Ability · $previous${ability.description(next)}"
                                    }
                                    id!=null->improvement(ledger,f,id)
                                    else->"All ranks owned"
                                }
                            }
                            FitText(if(index==3)"${ability.name} · Permanent license ${rank}/${Techniques.MAX_RANK}" else if(bridge!=null)"Shared research" else "Passive rank ${ledger.masteryRank(f,TankMastery.effects[index])}/${TankMastery.MAX_RANK}",15f,c.ink,Modifier.fillMaxWidth(),true)
                            FitText(detail,14f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                            if(id!=null&&(bridge==null||!ledger.ownsBridge(bridge))){
                                val price=bridge?.gems?:ledger.tankResearchPrice(id)?:0
                                DepotAction("Research · $price Gems",{if(bridge!=null)onBridge(id) else onBuy(f,id)},Modifier.fillMaxWidth().height(38.dp),enabled=bridge?.let(ledger::canBuyBridge)?:ledger.canBuyTankResearch(f,id),primary=true)
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically){
                                SmallButton("Licenses",{licenses=true},Modifier.weight(.45f))
                                if(ledger.prestigeEligible(f)&&onPrestige!=null)SmallButton("Prestige",{prestige=true},Modifier.weight(.55f))
                                else FitText("Prestige at level 10",11f,c.ink2,Modifier.weight(.55f))
                            }
                        }
                    }
                }
            }
        }
    }}
    if(f!=null&&licenses)LegacyResearchDialog(ledger,f,onBuy){licenses=false}
    if(f!=null&&prestige&&onPrestige!=null)PrestigeDialog(ledger,f,{onPrestige(f,it)}){prestige=false}
}

@Composable
private fun Lineage(frames:List<TankEvolution>,focus:TankEvolution?,ledger:Ledger,select:(TankEvolution)->Unit,modifier:Modifier){
    val c=Theme.colors
    var zoom by rememberSaveable(focus){mutableFloatStateOf(1f)}
    var panX by rememberSaveable(focus){mutableFloatStateOf(0f)}
    var panY by rememberSaveable(focus){mutableFloatStateOf(0f)}
    BoxWithConstraints(modifier.depotPanel().semantics{
        customActions=listOf(CustomAccessibilityAction("Zoom in"){zoom=(zoom*1.3f).coerceAtMost(3f);true},
            CustomAccessibilityAction("Fit lineage"){zoom=1f;panX=0f;panY=0f;true})
    }.pointerInput(focus){
        detectTransformGestures{_,pan,factor,_->
            zoom=(zoom*factor).coerceIn(1f,3f)
            panX=(panX+pan.x/density).coerceIn(-size.width/density*.5f,size.width/density*.5f)
            panY=(panY+pan.y/density).coerceIn(-size.height/density*.5f,size.height/density*.5f)
        }
    }){
        val w=maxWidth.value;val h=maxHeight.value
        val points=frames.associateWith{TankSpecializationMap.root(it)}
        val xs=points.values.map{it.x}+(if(focus==null)listOf(0f) else emptyList())
        val ys=points.values.map{it.y}+(if(focus==null)listOf(0f) else emptyList())
        val cx=if(focus==null)0f else (xs.min()+xs.max())/2
        val cy=if(focus==null)0f else (ys.min()+ys.max())/2
        val scale=min((w-78f).coerceAtLeast(1f)/(2*xs.maxOf{abs(it-cx)}.coerceAtLeast(1f)),
            (h-62f).coerceAtLeast(1f)/(2*ys.maxOf{abs(it-cy)}.coerceAtLeast(1f)))
        val compact=frames.size>10
        val nodeWidth=if(compact)32 else 60
        val nodeHeight=if(compact)29 else 46
        // Resolve only overlapping cards at fit scale. Preserve the original radial positions
        // everywhere else. Pan and pinch transform this cached layout as a single unit.
        val layout=remember(frames,focus,w,h){
            val centers=Array(frames.size){i->val p=points.getValue(frames[i]);Offset(w/2+(p.x-cx)*scale,h/2+(p.y-cy)*scale)}
            fun bounded(p:Offset)=Offset(p.x.coerceIn(nodeWidth/2f+1,w-nodeWidth/2f-1),p.y.coerceIn(nodeHeight/2f+1,h-nodeHeight/2f-1))
            repeat(60){
                for(i in centers.indices)for(j in i+1 until centers.size){
                    val d=centers[j]-centers[i]
                    val overlapX=nodeWidth+3f-abs(d.x);val overlapY=nodeHeight+3f-abs(d.y)
                    if(overlapX>0f&&overlapY>0f){
                        val shift=if(overlapX<overlapY)Offset((overlapX+.1f)*.5f*(if(d.x>=0)1 else -1),0f)
                            else Offset(0f,(overlapY+.1f)*.5f*(if(d.y>=0)1 else -1))
                        centers[i]=bounded(centers[i]-shift);centers[j]=bounded(centers[j]+shift)
                    }
                }
            }
            frames.indices.associate{frames[it] to centers[it]}
        }
        fun pos(t:TankEvolution):Offset{
            val origin=Offset(w/2,h/2)
            return origin+Offset(panX,panY)+(layout.getValue(t)-origin)*zoom
        }
        Canvas(Modifier.fillMaxSize()){
            fun px(p:Offset)=Offset(p.x.dp.toPx(),p.y.dp.toPx())
            for(t in frames){
                val parent=OrganicResearch.parent(t)
                if(parent==null&&focus==null||parent in frames)drawLine(if(ledger.ownsTank(t))c.accent else c.line,px(parent?.let(::pos)?:Offset(w/2+panX,h/2+panY)),px(pos(t)),2.dp.toPx())
            }
            for(b in OrganicResearch.bridges)if(b.a in frames&&b.b in frames)
                drawLine(c.coin.copy(alpha=.5f),px(pos(b.a)),px(pos(b.b)),1.dp.toPx(),pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f,5f)))
        }
        if(focus==null)Box(Modifier.align(Alignment.Center).offset(panX.dp,panY.dp).size(42.dp,30.dp).depotPanel(c.raised),contentAlignment=Alignment.Center){
            FitText("Core",12f,if(ledger.tankCore)c.accent else c.ink2,Modifier.fillMaxWidth(),true)
        }
        for(t in frames){
            val p=pos(t);val width=nodeWidth;val height=nodeHeight
            Column(Modifier.offset((p.x-width/2).dp,(p.y-height/2).dp).size(width.dp,height.dp)
                .depotPanel(if(t==focus)c.raised else c.surface).border(if(t==focus)2.dp else 1.dp,if(t==focus||ledger.canUnlockTank(t))c.accent else if(ledger.ownsTank(t))c.ink2 else c.line,RoundedCornerShape(10.dp)).clickable{select(t)}.semantics{contentDescription="Inspect ${t.label}";stateDescription=when{ledger.ownsTank(t)->"Owned";ledger.canUnlockTank(t)->"Available";else->"Locked"}},
                horizontalAlignment=Alignment.CenterHorizontally){
                TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.fillMaxWidth().weight(1f),t)
                if(!compact)FitText(t.label,10f,if(ledger.ownsTank(t))c.accent else c.ink,Modifier.fillMaxWidth())
            }
        }
    }
}
