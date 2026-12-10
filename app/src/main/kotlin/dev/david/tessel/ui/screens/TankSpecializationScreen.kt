package dev.david.tessel.ui.screens

import dev.david.tessel.ui.components.Segmented
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.sim.ArsenalFrameStats
import dev.david.tessel.core.stats.*
import dev.david.tessel.ui.theme.Theme

internal fun tankStats(frame:TankEvolution, profile:ExpansionProfile, skills:Long):List<String> {
    val sheet=ArsenalFrameStats.forFrame(frame,profile,skills)
    val stats=(sheet.primary+sheet.secondary).associate { it.label to it.value }
    val damage=when { frame.drones->"Drone impact"; frame.melee->"Ram impact"; else->"Bullet damage" }
    val reload=when { frame.drones->"Replacement"; frame.melee->"Shield recharge"; else->"Reload" }
    val signature=when(PassiveExpansion.signature(frame)) {
        SignatureEffect.RANGE->"Range"
        SignatureEffect.CALIBER->"Projectile diameter"
        SignatureEffect.CRITICAL->"Critical damage"
        SignatureEffect.DRONE_RADIUS->"Drone diameter"
        SignatureEffect.DRONE_POWER->"Drone diameter"
        SignatureEffect.RAM_POWER->"Movement"
        SignatureEffect.FIRING->"Range"
    }
    val fitting=when{frame.melee->"Pulse reach";frame.drones->"Command range";PassiveExpansion.signature(frame)==SignatureEffect.CALIBER->"Range";else->"Projectile diameter"}
    return listOf(damage,reload,signature,fitting).map(stats::getValue)
}

private data class TankQuote(val label:String,val rank:Int,val id:String?,val price:Int?,
                             val current:String,val next:String?,val capped:Boolean)

private fun tankQuote(f:TankEvolution,ledger:Ledger,loadouts:Map<TankEvolution,TankLoadout>,opened:Int,stat:Int):TankQuote{
    val currentProfile=ledger.equippedProfile(loadouts)
    val currentStats=tankStats(f,currentProfile,ledger.researchSkills)
    val effect=TankMastery.effects.getOrNull(stat)
    val rank=if(effect==null)TankFitting.rank(f,ledger.expansions) else ledger.masteryRank(f,effect)
    val label=if(effect==null)TankFitting.label(f) else MasteryPurchase(f,effect,1,false).label
    val current=currentStats[stat]
    val capped=rank>=TankMastery.MAX_RANK
    val id=when{
        capped || rank>=TankMastery.lastRank(opened)->null
        effect==null->TankFitting.id(f,rank+1)
        else->TankMastery.id(f,effect,rank+1)
    }
    val price=id?.let{if(effect==null)ledger.tankResearchPrice(it) else ledger.masteryPrice(f,it)}
    val next=id?.let{
        val preview=ledger.copy(false).apply{setTestWallet(false,true)}
        val bought=if(effect==null)preview.buyTankResearch(f,it) else preview.buyMasteryWithGate(f,it)
        if(bought)tankStats(f,preview.equippedProfile(loadouts),ledger.researchSkills)[stat] else null
    }
    return TankQuote(label,rank,id,price,current,next,capped)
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
    onBuy:(TankEvolution,String)->Boolean,onBack:()->Unit,onPrestige:((TankEvolution,Int)->Boolean)?=null,
    backLabel:String="Home",onPassives:(()->Unit)?=null,
    loadouts:Map<TankEvolution,TankLoadout> = emptyMap(),onLoadout:((TankEvolution,TankLoadout)->Unit)?=null,
    onMastery:((TankEvolution,String)->Boolean)?=null,
    onUpgradeAll:((TankBulkResult)->Boolean)?=null,onMaxTree:(()->Int)?=null,
    tankClass:CharacterDef=CharacterDef.BALANCED,tankLook:TankLook=TankLook(),
    onBuyAbility:((TankEvolution,Int)->Boolean)?=null,onLevelUp:((TankLevelQuote)->Boolean)?=null,
    onTrain:((TankEvolution,String)->Boolean)?=null,equipment:ArsenalLoadout?=null) {
    var focus by rememberSaveable{mutableIntStateOf(TankEvolution.BASIC.ordinal)}
    var training by rememberSaveable { mutableStateOf(false) }
    var lane by rememberSaveable(focus){mutableIntStateOf(0)}
    // -1 shows the overview, 0 the core, and 1–3 the selected research ring.
    var ring by rememberSaveable(focus){mutableIntStateOf(-1)}
    var bulk by rememberSaveable(focus){mutableStateOf(false)}
    var adminBusy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    var prestige by rememberSaveable{mutableStateOf(false)}
    var finding by rememberSaveable{mutableStateOf(false)}
    var destination by rememberSaveable{mutableIntStateOf(-1)}
    val f=TankEvolution.fromId(focus)
    val target=TankEvolution.entries.getOrNull(destination)
    val next=nextHull(f,target)
    val known=remember(ledger){TankEvolution.entries.filter(ledger::researchVisible).toSet()}
    val parent=TankEvolution.entries.getOrNull(f.parent)
    val relatives=listOfNotNull(parent)+TankEvolution.entries.filter{it.parent==focus && it in known}
    val overview=equipment!=null && !training
    fun back(){
        when {
            ring>=0 -> ring=-1
            equipment!=null && training -> training=false
            parent!=null -> focus=if(overview) TankEvolution.BASIC.ordinal else parent.ordinal
            else -> onBack()
        }
    }
    BackHandler(onBack=::back)
    val c=Theme.colors
    val opened=if(ledger.ownsTank(f))ledger.tankRings(f) else 0
    AdaptiveMenu { Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)){
        Row(Modifier.fillMaxWidth().height(40.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            DepotAction(if(training) "Tanks" else backLabel,if(training) ({training=false;ring=-1}) else onBack,
                Modifier.width(80.dp).fillMaxHeight())
            FitText(if(overview) "Tanks" else "Tank training",21f,c.ink,Modifier.weight(1f),true)
            if(onMaxTree!=null)SmallButton("Max tank tree",{
                if(!adminBusy){adminBusy=true;scope.launch{
                    try{kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){onMaxTree()}}finally{adminBusy=false}
                }}
            },Modifier.width(90.dp).testTag("max-tank-tree"),enabled=!adminBusy)
            if(overview) DepotWallet(DepotCurrency.GOLD,ledger)
            DepotWallet(DepotCurrency.GEMS,ledger)
            if(!overview) DepotAction("Find tank",{finding=true},Modifier.width(78.dp).fillMaxHeight())
            if(onPassives!=null && backLabel!="Passives")DepotAction("Passives",onPassives,Modifier.width(80.dp).fillMaxHeight())
        }
        if(overview) {
            Row(Modifier.fillMaxSize().padding(top=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                R4TankGraph(ledger,f,tankClass,tankLook,{ focus=it.ordinal;destination=-1 },
                    Modifier.weight(.74f).fillMaxHeight())
                R4TankInspector(f,ledger,tankClass,tankLook,equipment,{training=true},
                    {focus=TankEvolution.BASIC.ordinal;destination=-1},Modifier.weight(.26f).fillMaxHeight())
            }
        } else {
        Row(Modifier.fillMaxSize().padding(top=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.weight(.53f).fillMaxHeight()){
                TankTechTree(f,relatives,next,opened,ring,lane,Modifier.fillMaxWidth().weight(1f),
                    go={hull->focus=hull.ordinal;if(focus==destination)destination=-1},
                    onCore={ring=0},inspect={tier,stat->ring=tier;lane=stat})
                if(ledger.infiniteGems || ledger.infiniteGold)
                    FitText("Turn off the unlimited wallet to earn XP in runs.",12f,c.ink2,Modifier.fillMaxWidth().padding(top=3.dp))
            }
            val kit=loadouts[f] ?: TankLoadout.DEFAULT
            val quote=remember(ledger,f,loadouts,ring,lane){if(ring in 1..opened)tankQuote(f,ledger,loadouts,opened,lane) else null}
            val free=ledger.freeTankUpgrades(f)
            val canTrain=free>0 && onTrain!=null
            Column(Modifier.weight(.47f).fillMaxHeight().depotPanel().padding(9.dp)){
                TankLevelHeader(f,ledger,opened,tankClass,tankLook,if(onUpgradeAll!=null)({bulk=true})else null,onLevelUp,
                    if(onPrestige!=null)({prestige=true}) else null)
                key(focus,ring,lane){
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top=5.dp),
                        verticalArrangement=Arrangement.spacedBy(5.dp)){
                        if(next!=null)FitText("To ${target?.label} · next ${next.label}",13f,c.accent,Modifier.fillMaxWidth())
                        if(parent!=null)FitText("Evolved from ${parent.label}",12f,c.ink2,Modifier.fillMaxWidth())
                        if(TankEvolution.options(f,45).isEmpty())FitText("Stage 45 · "+f.finalFormName+" · "+f.finalFormDescription,12f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                        val ability=Techniques.of(f)
                        val selected=kit.ability.takeIf{ledger.abilityUnlocked(f,it)} ?: 0
                        if(opened==0){
                            FitText("Pilot this tank in a campaign to unlock it for free.",13f,c.ink2,Modifier.fillMaxWidth())
                            FitText(ability.name,17f,c.accent,Modifier.fillMaxWidth(),true)
                            FitText(ability.description(1),14f,c.ink,Modifier.fillMaxWidth(),maxLines=4)
                            val required=OrganicResearch.parent(f)
                            if(required!=null && !ledger.ownsTank(required))FitText("Unlock ${required.label} first",14f,c.ink2,Modifier.fillMaxWidth())
                            val cost=ledger.tankCheckoutPrice(f)
                            if(cost==0)DepotAction("Unlock ${f.label} · earned", {onUnlock(f)}, Modifier.fillMaxWidth().height(42.dp),enabled=ledger.canCheckoutTank(f),primary=true)
                            else {
                                GemAction("Unlock ${f.label}",cost,ledger.canCheckoutTank(f)){onUnlock(f)}
                                FitText("Or play ${f.label} to level 2 for a free unlock.",12f,c.ink2,Modifier.fillMaxWidth())
                            }
                            FitText("Includes ${ability.name} and passive bullet interception.",12f,c.ink2,Modifier.fillMaxWidth())
                        }else{
                            if(ring<=0){
                                val rank=Techniques.rank(f,ledger.expansions)
                                FitText("Active ability · Rank $rank",17f,c.accent,Modifier.fillMaxWidth(),true)
                                FitText("Tap your ability in battle when ready · Point Defense is passive",12f,c.ink2,Modifier.fillMaxWidth())
                                var inspected by rememberSaveable(focus){mutableIntStateOf(selected)}
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                    for((index,level) in Techniques.unlockLevels.withIndex()){
                                        val unlocked=ledger.abilityUnlocked(f,index)
                                        val equipped=unlocked && selected==index && kit.equipped(TankLoadout.ABILITY)
                                        Column(Modifier.weight(1f).depotPanel(if(inspected==index)c.accent.copy(alpha=.15f) else c.raised)
                                            .clickable{
                                                inspected=index
                                                if(unlocked && !equipped){
                                                    onLoadout?.invoke(f,kit.equipAbility(index))
                                                }
                                            }.padding(5.dp)){
                                            FitText(Techniques.of(f,index).name,13f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                                            FitText(if(!unlocked)"Level $level" else if(equipped)"Equipped" else "Available",12f,if(equipped)c.accent else c.ink2,Modifier.fillMaxWidth())
                                        }
                                    }
                                }
                                val option=Techniques.of(f,inspected)
                                val reach=option.pulseReach(rank)*remember(ledger,f,loadouts){ledger.equippedProfile(loadouts).fittingFactor(f)}
                                FitText(option.description(rank,reach),13f,c.ink,Modifier.fillMaxWidth(),maxLines=4)
                                if(!ledger.abilityUnlocked(f,inspected)){
                                    val played=ledger.campaign.stagesWith(f)
                                    val hint=if(inspected==3)"Level ${Techniques.unlockLevels[inspected]} · Clear ${Techniques.taskStages[inspected]} stages with this tank, or spend ${Techniques.unlockGems[inspected]} gems after ${dev.david.tessel.core.balance.GameBalance.Abilities.specialistGemStages} clears."
                                        else "Free at level ${Techniques.unlockLevels[inspected]}. At level ${Techniques.earlyLevels[inspected]}, clear ${Techniques.taskStages[inspected]} stages or use gems."
                                    FitText("$hint  Stages: $played/${Techniques.taskStages[inspected]}",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                                    if(onBuyAbility!=null)GemAction("Unlock ${option.name}",Techniques.unlockGems[inspected],ledger.canBuyAbility(f,inspected)){
                                        if(onBuyAbility(f,inspected))onLoadout?.invoke(f,kit.equipAbility(inspected))
                                    }
                                }
                                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                    if(rank<Techniques.MAX_RANK){
                                        val id=Techniques.rankId(f,rank+1)
                                        SmallButton(if(canTrain)"Use free upgrade" else "Upgrade · ${ledger.tankResearchPrice(id)} Gems",
                                            {if(canTrain)onTrain?.invoke(f,id) else onBuy(f,id)},Modifier.weight(1f).testTag("upgrade-tank-ability"),
                                            enabled=if(canTrain)ledger.canTrainTankAbility(f,id) else ledger.canBuyTankResearch(f,id),active=true,hold=true)
                                    }
                                }
                                if(onLoadout!=null){
                                    if(inspected==selected)SmallButton(if(kit.equipped(TankLoadout.ABILITY))"Unequip ability" else "Equip ability",
                                        {onLoadout(f,kit.toggle(TankLoadout.ABILITY))},Modifier.fillMaxWidth())
                                    FitText("Tank mode · Choose one for your next run",13f,c.ink2,Modifier.fillMaxWidth())
                                    val modes=(0..2).map{Techniques.mode(f,it)}
                                    val index=kit.modeIndex(f)
                                    Segmented(modes.map{it.title},index,{onLoadout(f,kit.withMode(it))})
                                    FitText(modes[index].description,12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                                }
                                if(f.drones && onLoadout!=null){
                                    FitText("Starting drone order · change it during combat",13f,c.ink2,Modifier.fillMaxWidth())
                                    Segmented(listOf("Attack","Focus","Guard"),kit.droneMode,{onLoadout(f,kit.copy(droneMode=it))})
                                    FitText("Attack targets the closest enemy. Guard surrounds your tank. Focus sends half to attack.",12f,c.ink2,Modifier.fillMaxWidth())
                                }
                            }
                            if(ring>opened){
                                val unlockPrestige=ring-1
                                val hint=if(ledger.prestigeEligible(f))"Tier $ring opens at prestige $unlockPrestige."
                                    else "Reach level 10 with ${f.label} to prestige. Tier $ring opens at prestige $unlockPrestige."
                                FitText(hint,14f,c.accent,Modifier.fillMaxWidth(),maxLines=2)
                            }
                            if(quote!=null){
                                val stat=lane
                                val complete=ring>0 && quote.rank>=TankMastery.lastRank(ring)
                                val previousTier=ring>1 && quote.rank<TankMastery.firstRank(ring)-1
                                val id=if(complete || previousTier)null else quote.id
                                val price=quote.price
                                val rank=quote.rank
                                val label=quote.label
                                Row(Modifier.fillMaxWidth().depotPanel(if(ring in 1..opened && lane==stat)c.raised else c.surface).padding(6.dp),
                                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                    Column(Modifier.weight(1f)){
                                        FitText(label,16f,c.ink,Modifier.fillMaxWidth(),true)
                                        val after=quote.next
                                        val live=if(id!=null && after!=null && after!=quote.current)"${quote.current} → $after" else quote.current
                                        FitText("Rank $rank · $live",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                                    }
                                    if(id!=null && price!=null)SmallButton(if(canTrain)"Use free upgrade" else "$price Gems",
                                        {if(canTrain)onTrain?.invoke(f,id) else if(stat==3)onBuy(f,id) else onMastery?.invoke(f,id)},
                                        Modifier.width(if(canTrain)89.dp else 75.dp).testTag("buy-tank-stat-$stat"),
                                        enabled=quote.next!=null && (canTrain || (stat==3 || onMastery!=null) && ledger.canSpendAccount(DepotCurrency.GEMS,price)),active=true,hold=true)
                                    else FitText(if(previousTier)"Finish tier ${ring-1}" else if(complete)"Tier complete" else if(quote.capped)"At stat cap" else if(opened<TankMastery.RINGS)"Prestige for more" else "Max rank",12f,c.ink2,Modifier.width(75.dp),maxLines=2)
                                }
                            }
                        }
                    }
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
    if(bulk && onUpgradeAll!=null){
        val quote by produceState<TankBulkResult?>(null,ledger,f){
            value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){ledger.copy(false).upgradeTankStats(f)}
        }
        Dialog(onDismissRequest={bulk=false}){
            Column(Modifier.widthIn(max=340.dp).depotPanel().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                FitText("Upgrade all · ${f.label}",19f,c.ink,bold=true)
                val q=quote
                FitText(when{
                    q==null->"Checking available ranks…"
                    q.ranks==0->"No affordable stat ranks in the open tiers."
                    else->"${q.ranks} stat ranks · ${q.free} earned upgrades · ${q.gems} Gems"
                },15f,c.ink2,Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    SmallButton("Close",{bulk=false},Modifier.weight(1f))
                    SmallButton("Buy ranks",{if(q!=null && q.ranks>0){onUpgradeAll(q);bulk=false}},Modifier.weight(1f),enabled=q!=null && q.ranks>0,active=q!=null && q.ranks>0)
                }
            }
        }
    }
    if(prestige&&onPrestige!=null)PrestigeDialog(ledger,f,{onPrestige(f,it)}){prestige=false}
}

@Composable
private fun TankLevelHeader(frame:TankEvolution,ledger:Ledger,opened:Int,tankClass:CharacterDef,tankLook:TankLook,bulk:(()->Unit)?,onLevelUp:((TankLevelQuote)->Boolean)?,onPrestige:(()->Unit)?){
    val c=Theme.colors
    val xp=ledger.campaign.experience(frame)
    val progress=CampaignBook.levelProgress(xp)
    val prestige=ledger.level(frame)
    val quote=ledger.tankLevelQuote(frame)
    val free=ledger.freeTankUpgrades(frame)
    Column(Modifier.fillMaxWidth().testTag("tank-level-header"),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            TankPreview(tankClass,tankLook,Modifier.size(54.dp).testTag("selected-tank-preview"),evolution=frame)
            Column(Modifier.weight(1f)){
                FitText(frame.label,20f,c.ink,Modifier.fillMaxWidth(),true)
                FitText("Level ${progress.level}",15f,c.accent,bold=true)
            }
            if(bulk!=null)SmallButton("Upgrade all",bulk,Modifier.width(84.dp).testTag("upgrade-all"),enabled=opened>0)
        }
        val fraction=if(progress.full)1f else progress.earned.toFloat()/progress.required
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.track).progressSemantics(fraction)){
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(c.accent))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Column(Modifier.weight(1f)){
                val xpLabel=if(progress.full)"$xp XP · Max level" else "${progress.earned} / ${progress.required} XP"
                FitText("$xpLabel · Prestige $prestige",13f,c.ink,Modifier.fillMaxWidth())
                if(opened>0 && (free>0 || !progress.full)){
                    val hint=if(free>0)freeUpgradeText(free) else "Next level earns a free upgrade"
                    FitText(hint,12f,if(free>0)c.accent else c.ink2,Modifier.fillMaxWidth())
                }
            }
            if(quote!=null && onLevelUp!=null){
                val unit=if(quote.gems==1)"Gem" else "Gems"
                val affordable=ledger.canSpendAccount(DepotCurrency.GEMS,quote.gems)
                SmallButton("Level up · ${quote.gems} $unit",{onLevelUp(quote)},
                    Modifier.width(134.dp).testTag("tank-level-up"),enabled=affordable,active=affordable,hold=true)
            }else if(onPrestige!=null && ledger.prestigeEligible(frame))
                SmallButton(if(opened<TankMastery.RINGS)"Prestige · opens tier ${opened+1}" else "Prestige",onPrestige,Modifier.width(116.dp))
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

@Composable
private fun GemAction(label:String,price:Int,enabled:Boolean,onClick:()->Unit){
    DepotAction("$label · $price Gems",onClick,Modifier.fillMaxWidth().height(42.dp),
        enabled=enabled,primary=true,currency=DepotCurrency.GEMS)
}
