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
    backLabel:String="Home",onPassives:(()->Unit)?=null,
    loadouts:Map<TankEvolution,TankLoadout> = emptyMap(),onLoadout:((TankEvolution,TankLoadout)->Unit)?=null,
    onMastery:((TankEvolution,String)->Boolean)?=null) {
    var focus by rememberSaveable{mutableIntStateOf(TankEvolution.BASIC.ordinal)}
    var lane by rememberSaveable(focus){mutableIntStateOf(0)}
    var ring by rememberSaveable(focus){mutableIntStateOf(1)}
    var equipment by rememberSaveable(focus){mutableStateOf(false)}
    var showLoadout by rememberSaveable(focus){mutableStateOf(false)}
    var showParts by rememberSaveable(focus){mutableStateOf(false)}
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
    val opened=if(ledger.ownsTank(f))ledger.tankRings(f) else 0
    AdaptiveMenu { Column(Modifier.fillMaxSize().background(c.ground).padding(8.dp)){
        Row(Modifier.fillMaxWidth().height(40.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            DepotAction(backLabel,onBack,Modifier.width(80.dp).fillMaxHeight())
            FitText("Tank research",21f,c.ink,Modifier.weight(1f),true)
            DepotWallet(DepotCurrency.GEMS,ledger.gems)
            DepotAction("Find tank",{finding=true},Modifier.width(78.dp).fillMaxHeight())
            if(onPassives!=null && backLabel!="Passives")DepotAction("Passives",onPassives,Modifier.width(80.dp).fillMaxHeight())
        }
        Row(Modifier.fillMaxSize().padding(top=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(.53f).fillMaxHeight()){
                TankRings(f,relatives,next,opened,ring,if(equipment)-1 else lane,Modifier.fillMaxWidth().weight(1f),
                go={hull->focus=hull.ordinal;if(focus==destination)destination=-1},
                inspect={tier,stat->ring=tier;lane=stat;equipment=false})
                if(opened>0)FitText(if(opened<3)"$opened of 3 rings open · Level 10 + prestige opens ring ${opened+1}" else "All 3 rings open · Tap a stat",12f,c.ink2,Modifier.fillMaxWidth().height(20.dp))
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
                val nextXp=CampaignBook.levels[minOf(level,9)]
                FitText(if(level==10)"Level 10 reached" else "${nextXp-xp} XP to level ${level+1}",12f,c.ink2,Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(4.dp).background(c.track)){Box(Modifier.fillMaxWidth((xp.toFloat()/CampaignBook.levels[minOf(level,9)]).coerceIn(0f,1f)).fillMaxHeight().background(c.accent))}
                if(!owned){
                    val parent=OrganicResearch.parent(f)
                    FitText(if(!ledger.tankCore)"Requires the research core" else if(parent!=null&&!ledger.ownsTank(parent))"Unlock ${parent.label} first" else "Available for Gem research",15f,c.ink2,Modifier.fillMaxWidth())
                    val ability=Techniques.of(f)
                    FitText("${ability.name} · ${ability.description(1)}",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                    if(!ledger.tankCore)DepotAction("Unlock core · ${GameBalance.Organic.coreGems} Gems",{onCore()},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.gems>=GameBalance.Organic.coreGems,primary=true)
                    else DepotAction("Unlock ${f.label} · ${ledger.tankRootPrice(f)} Gems",{onUnlock(f)},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.canUnlockTank(f),primary=true)
                }else{
                    val effect=TankMastery.effects[lane]
                    val first=TankMastery.firstRank(ring)
                    val last=TankMastery.lastRank(ring)
                    val rank=ledger.masteryRank(f,effect)
                    val label=TankMastery.purchase(TankMastery.id(f,effect,1))!!.label
                    val speed=remember(ledger,f){ArsenalFrameStats.forFrame(f,ledger.expansionProfile,ledger.researchSkills).let{stats->
                        (stats.primary+stats.secondary).firstOrNull{it.label.contains("Move",ignoreCase=true)}?.value
                    }}
                    if(speed!=null)FitText("Track speed · $speed",12f,c.ink2,Modifier.fillMaxWidth())
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        SmallButton("Stats",{equipment=false},Modifier.weight(1f),active=!equipment)
                        SmallButton("Ability",{equipment=true},Modifier.weight(1f),active=equipment)
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        SmallButton("More upgrades",{showParts=true},Modifier.weight(1f))
                        if(onLoadout!=null)SmallButton("Loadout",{showLoadout=true},Modifier.weight(1f))
                    }
                    if(!equipment){
                        FitText("Ring $ring · $label",17f,c.accent,Modifier.fillMaxWidth(),true)
                        FitText("${if(ring<=opened)"Open" else "Locked"} · Ranks $first–$last · $rank owned",13f,c.ink,Modifier.fillMaxWidth())
                        when{
                            rank>=last -> FitText("All ranks in this ring purchased.",14f,c.ink2,Modifier.fillMaxWidth())
                            ring>opened -> FitText("Reach level 10 with ${f.label} and prestige to ${ring-1} to open ring $ring.",14f,c.ink,Modifier.fillMaxWidth(),maxLines=3)
                            rank<first-1 -> FitText("Finish rank ${first-1} in ring ${ring-1} first.",14f,c.ink2,Modifier.fillMaxWidth())
                            else -> {
                                val id=nextMastery(ledger,f,effect)!!
                                val purchase=TankMastery.purchase(id)!!
                                val detail=remember(ledger,id){improvement(ledger,f,id)}
                                FitText(detail,14f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                                if(purchase.gate && onMastery!=null){
                                    val rankId=TankMastery.id(f,effect,rank+1)
                                    val total=ledger.masteryPrice(f,rankId)!!
                                    DepotAction("Buy rank ${rank+1} · $total Gems",{onMastery(f,rankId)},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.gems>=total,primary=true,currency=DepotCurrency.GEMS)
                                    FitText("Includes the new layer",12f,c.ink2,Modifier.fillMaxWidth())
                                }
                                val action=if(purchase.gate)"Open ranks ${rank+1}–${rank+TankMastery.PER_LAYER}" else "Buy rank ${purchase.number}"
                                DepotAction("$action · ${ledger.tankResearchPrice(id)} Gems",{onBuy(f,id)},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.canBuyTankResearch(f,id),primary=true)
                            }
                        }
                    }else{
                        val ability=Techniques.of(f)
                        val abilityRank=Techniques.rank(f,ledger.expansions)
                        val nextRank=(abilityRank+1).coerceAtMost(Techniques.MAX_RANK)
                        FitText("${ability.name} · Rank $abilityRank",17f,c.accent,Modifier.fillMaxWidth(),true)
                        FitText(ability.description(nextRank),14f,c.ink,Modifier.fillMaxWidth(),maxLines=3)
                        if(abilityRank<Techniques.MAX_RANK){
                            val id=Techniques.rankId(f,nextRank)
                            DepotAction("Buy rank $nextRank · ${ledger.tankResearchPrice(id)} Gems",{onBuy(f,id)},Modifier.fillMaxWidth().height(40.dp),enabled=ledger.canBuyTankResearch(f,id),primary=true)
                        }
                        if(f.drones)for(mode in 1..2){
                            val id=Techniques.modeId(mode);val p=Techniques.purchase(id)!!
                            SmallButton(p.title+if(id in ledger.expansions)" · Owned" else " · ${p.price} Gems",{onBuy(f,id)},Modifier.fillMaxWidth(),enabled=ledger.canBuyTankResearch(f,id))
                        }
                        for(bridge in bridges){
                            val ownedLink=ledger.ownsBridge(bridge)
                            FitText("${bridge.title} · ${bridge.a.label} + ${bridge.b.label} · ${bridge.effect.title}",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                            SmallButton(if(ownedLink)"Link owned" else "Link · ${bridge.gems} Gems",{onBridge(bridge.id)},Modifier.fillMaxWidth(),enabled=ledger.canBuyBridge(bridge))
                        }
                    }
                    if(ledger.level(f)<GameBalance.Organic.prestigeCap){
                        val nextRing=if(opened<TankMastery.RINGS)" · opens ring ${opened+1}" else " · permanent power bonus"
                        if(ledger.prestigeEligible(f)&&onPrestige!=null)
                            SmallButton("Prestige$nextRing",{prestige=true},Modifier.fillMaxWidth())
                        else FitText("Next prestige at tank level 10$nextRing",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                    }

                }
            }
        }
    }}
    if(showParts)Dialog(onDismissRequest={showParts=false}){
        Column(Modifier.widthIn(max=480.dp).fillMaxWidth().fillMaxHeight(.95f).depotPanel().padding(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){FitText("Upgrades",18f,c.ink,Modifier.weight(1f),true);SmallButton("Close",{showParts=false})}
            TankResearchPanel(f,ledger,{onBuy(f,it)},Modifier.weight(1f))
        }
    }
    if(showLoadout && onLoadout!=null)Dialog(onDismissRequest={showLoadout=false}){
        val kit=loadouts[f] ?: TankLoadout.DEFAULT
        Column(Modifier.widthIn(max=400.dp).fillMaxWidth().heightIn(max=420.dp).depotPanel().verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){FitText("${f.label} loadout",19f,c.ink,Modifier.weight(1f),true);SmallButton("Close",{showLoadout=false})}
            FitText("Equipped research applies when you use this tank in a new campaign.",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
            for((slot,effect) in TankMastery.effects.withIndex()){
                val name=TankMastery.purchase(TankMastery.id(f,effect,1))!!.label
                val rank=ledger.masteryRank(f,effect)
                SmallButton("$name · "+if(rank==0)"No ranks owned" else if(kit.equipped(slot))"Equipped · $rank" else "Equip · $rank",
                    {onLoadout(f,kit.toggle(slot))},Modifier.fillMaxWidth(),enabled=rank>0,active=rank>0 && kit.equipped(slot))
            }
            val ability=Techniques.rank(f,ledger.expansions)
            SmallButton(Techniques.of(f).name+" · "+if(ability==0)"Unpurchased" else if(kit.equipped(TankLoadout.ABILITY))"Equipped · $ability" else "Equip · $ability",
                {onLoadout(f,kit.toggle(TankLoadout.ABILITY))},Modifier.fillMaxWidth(),enabled=ability>0,active=ability>0 && kit.equipped(TankLoadout.ABILITY))
            if(f.drones){
                FitText("Starting drone command",14f,c.ink,Modifier.fillMaxWidth(),true)
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for((mode,name) in listOf("Assault","Focus","Guard").withIndex())SmallButton(name,{onLoadout(f,kit.copy(droneMode=mode))},Modifier.weight(1f),
                        enabled=Techniques.allowedMode(Techniques.modes(ledger.expansions),mode)==mode,active=kit.droneMode==mode)
                }
            }
        }
    }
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
    if(prestige&&onPrestige!=null)PrestigeDialog(ledger,f,{onPrestige(f,it)}){prestige=false}
}
