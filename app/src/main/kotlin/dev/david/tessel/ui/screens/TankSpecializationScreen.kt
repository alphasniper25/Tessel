package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** Pick one connected step. A target on another branch is reached through the current parent. */
private fun nextHull(current:TankEvolution,target:TankEvolution?):TankEvolution? {
    if(target==null || target==current)return null
    var child:TankEvolution?=target
    while(child!=null){
        val parent=TankEvolution.entries.getOrNull(child.parent)
        if(parent==current)return child
        child=parent
    }
    return TankEvolution.entries.getOrNull(current.parent)
}

@Composable
internal fun TankSpecializationScreen(ledger:Ledger,onUnlock:(TankEvolution)->Boolean,
    onBuy:(TankEvolution,String)->Boolean,onBack:()->Unit,onCore:()->Boolean={false},
    onBridge:(String)->Boolean={false},onPrestige:((TankEvolution,Int)->Boolean)?=null,
    backLabel:String="Home",onPassives:(()->Unit)?=null) {
    var focus by rememberSaveable{mutableIntStateOf(TankEvolution.BASIC.ordinal)}
    var lane by rememberSaveable(focus){mutableIntStateOf(0)}
    var licenses by rememberSaveable{mutableStateOf(false)}
    var prestige by rememberSaveable{mutableStateOf(false)}
    var finding by rememberSaveable{mutableStateOf(false)}
    var destination by rememberSaveable{mutableIntStateOf(-1)}
    val f=TankEvolution.fromId(focus)
    val target=TankEvolution.entries.getOrNull(destination)
    val next=nextHull(f,target)
    val known=remember(ledger){TankEvolution.entries.filter(ledger::knowsTank).toSet()}
    val parent=TankEvolution.entries.getOrNull(f.parent)
    val relatives=listOfNotNull(parent)+TankEvolution.entries.filter{it.parent==focus && it in known}
    fun back(){if(parent!=null)focus=parent.ordinal else onBack()}
    BackHandler(onBack=::back)
    val c=Theme.colors
    val bridges=OrganicResearch.bridges.filter{it.applies(f)&&it.a in known&&it.b in known}
    val labels=TankMastery.effects.map{TankMastery.purchase(TankMastery.id(f,it,1))!!.label}+listOf("Ability")+bridges.map{it.title}
    val branches=if(ledger.ownsTank(f))labels.mapIndexed{i,label->BranchNode(label, listOf("Power","Rate","Spec","Ability").getOrNull(i)?:"Link ${i-3}",selected=i==lane)} else emptyList()
    val hub=BranchNode(f.label,tank=f,selected=true)
    val others=relatives.map{BranchNode(it.label,tank=it,selected=it==next)}
    AdaptiveMenu { Column(Modifier.fillMaxSize().background(c.ground).padding(8.dp)){
        Row(Modifier.fillMaxWidth().height(40.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            DepotAction(backLabel,onBack,Modifier.width(80.dp).fillMaxHeight())
            FitText("Tank research",21f,c.ink,Modifier.weight(1f),true)
            DepotWallet(DepotCurrency.GEMS,ledger.gems)
            DepotAction("Find tank",{finding=true},Modifier.width(78.dp).fillMaxHeight())
            if(onPassives!=null && backLabel!="Passives")DepotAction("Passives",onPassives,Modifier.width(80.dp).fillMaxHeight())
        }
        Row(Modifier.fillMaxSize().padding(top=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            BranchStar(hub,branches,others,Modifier.weight(.53f).fillMaxHeight()){node->
                if(node in others){
                    focus=node.tank!!.ordinal
                    if(focus==destination)destination=-1
                }
                else if(node in branches)lane=branches.indexOf(node)
            }
            Column(Modifier.weight(.47f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                FitText(f.label,22f,c.ink,Modifier.fillMaxWidth(),true)
                if(next!=null)FitText("To ${target?.label} · next ${next.label}",13f,c.accent,Modifier.fillMaxWidth())
                if(parent!=null)FitText("Evolved from ${parent.label}",12f,c.ink2,Modifier.fillMaxWidth())
                val owned=ledger.ownsTank(f)
                val xp=ledger.campaign.experience(f)
                val level=CampaignBook.level(xp)
                FitText(f.detail,16f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                FitText("Level $level · $xp XP · Prestige ${ledger.level(f)}",12f,c.accent,Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(4.dp).background(c.track)){Box(Modifier.fillMaxWidth((xp.toFloat()/CampaignBook.levels[minOf(level,9)]).coerceIn(0f,1f)).fillMaxHeight().background(c.accent))}
                if(!owned){
                    val parent=OrganicResearch.parent(f)
                    FitText(if(!ledger.tankCore)"Requires the research core" else parent?.let{"Requires ${it.label} research"}?:"Starting hull",15f,c.ink2,Modifier.fillMaxWidth())
                    val ability=Techniques.of(f)
                    FitText("${ability.name} · ${ability.description(1)}",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                    if(!ledger.tankCore)DepotAction("Unlock core · ${GameBalance.Organic.coreGems} Gems",{onCore()},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.gems>=GameBalance.Organic.coreGems,primary=true)
                    else DepotAction("Unlock ${f.label} · ${ledger.tankRootPrice(f)} Gems",{onUnlock(f)},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.canUnlockTank(f),primary=true)
                }else{
                    val index=lane.coerceIn(labels.indices)
                    FitText(labels[index],17f,c.accent,Modifier.fillMaxWidth(),true)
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
    }}
    if(finding)Dialog(onDismissRequest={finding=false}){
        Column(Modifier.widthIn(max=360.dp).fillMaxWidth().fillMaxHeight(.82f).depotPanel().padding(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                FitText("Find tank",20f,c.ink,Modifier.weight(1f),true)
                SmallButton("Close",{finding=false})
            }
            LazyColumn(verticalArrangement=Arrangement.spacedBy(4.dp)){
                items(known.toList(),key={it.ordinal}){hull->
                    DepotAction(hull.label,{destination=if(hull==f)-1 else hull.ordinal;finding=false},Modifier.fillMaxWidth().height(40.dp))
                }
            }
        }
    }
    if(licenses)LegacyResearchDialog(ledger,f,onBuy){licenses=false}
    if(prestige&&onPrestige!=null)PrestigeDialog(ledger,f,{onPrestige(f,it)}){prestige=false}
}
