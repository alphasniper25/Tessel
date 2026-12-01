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

private fun tankStats(frame:TankEvolution, profile:ExpansionProfile, skills:Long):List<String> {
    val sheet=ArsenalFrameStats.forFrame(frame,profile,skills)
    val stats=(sheet.primary+sheet.secondary).associate { it.label to it.value }
    val damage=when { frame.drones->"Drone impact"; frame.melee->"Ram impact"; else->"Shot damage" }
    val reload=when { frame.drones->"Replacement"; frame.melee->"Shield recharge"; else->"Volley rate" }
    val signature=when(PassiveExpansion.signature(frame)) {
        SignatureEffect.RANGE->"Range"
        SignatureEffect.CALIBER->"Projectile diameter"
        SignatureEffect.CRITICAL->"Critical damage"
        SignatureEffect.DRONE_RADIUS->"Drone diameter"
        SignatureEffect.DRONE_POWER->"Drone impact"
        SignatureEffect.RAM_POWER->"Ram impact"
        SignatureEffect.FIRING->"Volley rate"
    }
    return listOf(damage,reload,signature).map(stats::getValue)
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
    // -1 shows the overview, 0 the core, and 1–3 the selected research ring.
    var ring by rememberSaveable(focus){mutableIntStateOf(-1)}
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
    fun back(){if(ring>=0)ring=-1 else if(parent!=null)focus=parent.ordinal else onBack()}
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
                TankRings(f,relatives,next,opened,ring,lane,Modifier.fillMaxWidth().weight(1f),
                    go={hull->focus=hull.ordinal;if(focus==destination)destination=-1},
                    onCore={ring=0},inspect={tier,stat->ring=tier;lane=stat})
                val xp=ledger.campaign.experience(f)
                val level=CampaignBook.level(xp)
                val xpText=if(level<10)"$xp / ${CampaignBook.levels[level]} XP" else "$xp XP"
                FitText("Level $level · $xpText · Prestige ${ledger.level(f)}",13f,c.accent,Modifier.fillMaxWidth().height(22.dp))
                if(opened>0 && ledger.prestigeEligible(f) && onPrestige!=null)
                    SmallButton(if(opened<TankMastery.RINGS)"Prestige · opens ring ${opened+1}" else "Prestige",
                        {prestige=true},Modifier.fillMaxWidth())
            }
            key(focus,ring,lane){
                Column(Modifier.weight(.47f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        FitText(f.label,22f,c.ink,Modifier.weight(1f),true)
                        if(ring>=0)SmallButton("Overview",{ring=-1})
                    }
                    if(next!=null)FitText("To ${target?.label} · next ${next.label}",13f,c.accent,Modifier.fillMaxWidth())
                    val kit=loadouts[f] ?: TankLoadout.DEFAULT
                    val labels=remember(f){TankMastery.effects.map{TankMastery.purchase(TankMastery.id(f,it,1))!!.label}}
                    when {
                        ring<0 -> {
                            if(parent!=null)FitText("Evolved from ${parent.label}",13f,c.ink2,Modifier.fillMaxWidth())
                            val stats=remember(f,ledger,loadouts){tankStats(f,ledger.equippedProfile(loadouts),ledger.researchSkills)}
                            for(i in 0..1)Row(Modifier.fillMaxWidth()){
                                FitText(labels[i],16f,c.ink2,Modifier.weight(1f))
                                FitText(stats[i],16f,c.ink,Modifier.weight(.6f),true)
                            }
                            FitText(if(opened==0)"Tap the core to unlock" else "Tap the core for its ability, or a ring to upgrade a stat.",
                                14f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                        }
                        !ledger.ownsTank(f) -> {
                            val ability=Techniques.of(f)
                            FitText(ability.name,19f,c.accent,Modifier.fillMaxWidth(),true)
                            FitText(ability.description(1),15f,c.ink,Modifier.fillMaxWidth(),maxLines=3)
                            if(!ledger.tankCore)GemAction("Unlock core",GameBalance.Organic.coreGems,ledger.gems>=GameBalance.Organic.coreGems){onCore()}
                            else {
                                val required=OrganicResearch.parent(f)
                                if(required!=null && !ledger.ownsTank(required))FitText("Unlock ${required.label} first",14f,c.ink2,Modifier.fillMaxWidth())
                                GemAction("Unlock ${f.label}",ledger.tankRootPrice(f),ledger.canUnlockTank(f)){onUnlock(f)}
                            }
                        }
                        ring==0 -> {
                            val ability=Techniques.of(f)
                            val rank=Techniques.rank(f,ledger.expansions)
                            FitText(ability.name,19f,c.accent,Modifier.fillMaxWidth(),true)
                            FitText(ability.description(rank.coerceAtLeast(1)),15f,c.ink,Modifier.fillMaxWidth(),maxLines=4)
                            if(rank>0){
                                val equipped=kit.equipped(TankLoadout.ABILITY)
                                FitText("Rank $rank",14f,c.ink2,Modifier.fillMaxWidth())
                                if(onLoadout!=null)SmallButton(if(equipped)"Unequip ability" else "Equip ability",
                                    {onLoadout(f,kit.toggle(TankLoadout.ABILITY))},Modifier.fillMaxWidth(),active=equipped)
                            }
                            if(rank<Techniques.MAX_RANK){
                                val id=Techniques.rankId(f,rank+1)
                                GemAction(if(rank==0)"Unlock ability" else "Upgrade to rank ${rank+1}",
                                    ledger.tankResearchPrice(id)!!,ledger.canBuyTankResearch(f,id)){onBuy(f,id)}
                            }
                            if(f.drones && onLoadout!=null){
                                FitText("Starting drone command",14f,c.ink2,Modifier.fillMaxWidth())
                                for((mode,name) in listOf("Assault","Focus","Guard").withIndex()){
                                    if(Techniques.allowedMode(Techniques.modes(ledger.expansions),mode)==mode)
                                        SmallButton(name,{onLoadout(f,kit.copy(droneMode=mode))},Modifier.fillMaxWidth(),active=mode==kit.droneMode)
                                    else {
                                        val id=Techniques.modeId(mode)
                                        GemAction("Unlock $name",ledger.tankResearchPrice(id)!!,ledger.canBuyTankResearch(f,id)){onBuy(f,id)}
                                    }
                                }
                            }
                        }
                        else -> {
                            val effect=TankMastery.effects[lane]
                            val rank=ledger.masteryRank(f,effect)
                            val first=TankMastery.firstRank(ring)
                            val last=TankMastery.lastRank(ring)
                            FitText(labels[lane],19f,c.accent,Modifier.fillMaxWidth(),true)
                            FitText("Ring $ring · Ranks $first–$last",13f,c.ink2,Modifier.fillMaxWidth())
                            val withStat=if(kit.equipped(lane))loadouts else loadouts+(f to kit.toggle(lane))
                            val value=remember(ledger,f,lane,withStat){tankStats(f,ledger.equippedProfile(withStat),ledger.researchSkills)[lane]}
                            when {
                                ring>opened -> FitText("Reach level 10 with ${f.label} and prestige to open ring $ring.",15f,c.ink,Modifier.fillMaxWidth(),maxLines=3)
                                rank<first-1 -> FitText("Finish rank ${first-1} in ring ${ring-1} first.",15f,c.ink,Modifier.fillMaxWidth(),maxLines=2)
                                rank>=last -> FitText("$value · Ring complete",16f,c.ink,Modifier.fillMaxWidth())
                                else -> {
                                    val id=TankMastery.id(f,effect,rank+1)
                                    val price=ledger.masteryPrice(f,id)!!
                                    val after=remember(ledger,f,id,withStat){
                                        val preview=ledger.copy(includeHistory=false)
                                        preview.setTestWallet(false,true)
                                        if(preview.buyMasteryWithGate(f,id))tankStats(f,preview.equippedProfile(withStat),preview.researchSkills)[lane] else null
                                    }
                                    if(!kit.equipped(lane))FitText("When equipped",13f,c.ink2,Modifier.fillMaxWidth())
                                    FitText(if(after!=null && value!=after)"$value → $after" else "$value · Rank $rank → ${rank+1}",
                                        18f,c.ink,Modifier.fillMaxWidth(),true)
                                    GemAction("Buy rank ${rank+1}",price,onMastery!=null && after!=null && ledger.gems>=price){onMastery?.invoke(f,id)}
                                }
                            }
                            if(rank>0 && onLoadout!=null)SmallButton(if(kit.equipped(lane))"Unequip stat" else "Equip stat",
                                {onLoadout(f,kit.toggle(lane))},Modifier.fillMaxWidth(),active=kit.equipped(lane))
                            SmallButton("Other upgrades",{showParts=true},Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }}
    if(showParts)Dialog(onDismissRequest={showParts=false}){
        Column(Modifier.widthIn(max=480.dp).fillMaxWidth().fillMaxHeight(.95f).depotPanel().padding(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){FitText("Upgrades",18f,c.ink,Modifier.weight(1f),true);SmallButton("Close",{showParts=false})}
            TankResearchPanel(f,ledger,{onBuy(f,it)},Modifier.weight(1f),bridges,onBridge)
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

@Composable
private fun GemAction(label:String,price:Int,enabled:Boolean,onClick:()->Unit){
    DepotAction("$label · $price Gems",onClick,Modifier.fillMaxWidth().height(42.dp),
        enabled=enabled,primary=true,currency=DepotCurrency.GEMS)
}
