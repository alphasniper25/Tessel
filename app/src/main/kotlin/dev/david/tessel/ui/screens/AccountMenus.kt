package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.ArsenalFrameStats
import dev.david.tessel.core.stats.*
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun AccountHeader(title:String,ledger:Ledger,back:()->Unit){
    val c=Theme.colors
    Row(Modifier.fillMaxWidth().height(42.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        DepotAction("‹ Home",back,Modifier.width(70.dp).fillMaxHeight())
        FitText(title.uppercase(),22f,c.ink,Modifier.weight(1f),true)
        DepotWallet(DepotCurrency.GOLD,ledger.gold);DepotWallet(DepotCurrency.GEMS,ledger.gems)
    }
}

@Composable
internal fun RewardsScreen(ledger:Ledger,day:Long,initial:Int,claimDaily:()->Unit,claim:(TaskMetric,Boolean,Long)->Unit,back:()->Unit){
    var tab by rememberSaveable(initial){mutableIntStateOf(initial)}
    val c=Theme.colors
    AdaptiveMenu{
        Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp).testTag("rewards-center")){
            AccountHeader("Rewards",ledger,back)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Daily","Tasks","Milestones").forEachIndexed{i,name->DepotAction(name,{tab=i},Modifier.weight(1f).height(34.dp),primary=tab==i)}
            }
            if(tab==0)DailySupplyContent(ledger,day,claimDaily,back,withHeader=false)
            else {
                val milestone=tab==2
                val tasks=if(milestone)TaskMetric.entries.toList() else ledger.campaign.featuredTasks(day)
                Row(Modifier.fillMaxSize().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    for(m in tasks){
                        val target=CampaignBook.target(m,milestone)
                        val n=ledger.campaign.progress(m,milestone,day)
                        val prize=CampaignBook.prize(m,milestone)
                        val done=!milestone&&ledger.campaign.claimed(m,day)
                        val index=ledger.campaign.claimIndex(m,milestone)
                        Column(Modifier.weight(1f).fillMaxHeight().depotPanel().padding(10.dp),verticalArrangement=Arrangement.SpaceEvenly){
                            Glyph(if(m==TaskMetric.BOSSES)DepotGlyph.ARSENAL else if(milestone)DepotGlyph.MEDAL else DepotGlyph.CONTRACT,c.accent,Modifier.size(32.dp))
                            FitText(m.title,20f,c.ink,Modifier.fillMaxWidth(),true)
                            FitText("${minOf(n,target)} / $target",16f,c.ink2,Modifier.fillMaxWidth())
                            FitText("${prize.gold} Gold"+if(prize.gems>0)" · ${prize.gems} Gems" else "",14f,c.coin,Modifier.fillMaxWidth())
                            DepotAction(if(done)"Claimed" else "Claim",{claim(m,milestone,index)},Modifier.fillMaxWidth().height(36.dp),enabled=n>=target&&!done)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TankRootDetails(ledger:Ledger,frame:TankEvolution,modifier:Modifier){
    val c=Theme.colors
    var details by rememberSaveable(frame){mutableStateOf(false)}
    var statPage by rememberSaveable(frame){mutableIntStateOf(0)}
    val xp=ledger.campaign.experience(frame);val level=CampaignBook.level(xp)
    val profile=remember(ledger){ledger.expansionProfile}
    val base=remember(frame){ArsenalFrameStats.forFrame(frame)}
    val actual=remember(frame,profile,ledger.researchSkills){ArsenalFrameStats.forFrame(frame,profile,ledger.researchSkills)}
    val groups=remember(base,actual){(base.primary+base.secondary).zip(actual.primary+actual.secondary)
        .filterNot{it.first.label in listOf("Unlock","Evolves from")}.chunked(3)}
    Column(modifier,verticalArrangement=Arrangement.SpaceEvenly){
        Row(verticalAlignment=Alignment.CenterVertically){
            TankPreview(CharacterDef.BALANCED,TankLook(),Modifier.size(36.dp),frame)
            FitText("Tier ${frame.tier} · Prestige ${ledger.level(frame)}",13f,c.ink,Modifier.weight(1f))
        }
        if(details){
            for((a,b) in groups[statPage%groups.size])FitText("${a.label}  ${a.value} → ${b.value}",12f,c.ink,Modifier.fillMaxWidth())
            FitText("Balanced · Normal · no run upgrades",11f,c.ink2,Modifier.fillMaxWidth())
        }else{
            FitText("Level $level · $xp / ${CampaignBook.levels.last()} XP",14f,c.accent,Modifier.fillMaxWidth(),true)
            Box(Modifier.fillMaxWidth().height(4.dp).background(c.track)){Box(Modifier.fillMaxWidth((xp.toFloat()/CampaignBook.levels.last()).coerceIn(0f,1f)).fillMaxHeight().background(c.accent))}
            FitText(if(level==10)"Level 10 complete" else "${CampaignBook.levels[level]-xp} XP to level ${level+1}",12f,c.ink2,Modifier.fillMaxWidth())
            FitText("Ability ${profile.techniqueRank(frame)} · ${TankMastery.effects.sumOf{ledger.masteryRank(frame,it)}} mastery ranks",12f,c.ink,Modifier.fillMaxWidth())
            FitText("Shared links ${OrganicResearch.bridges.count{it.applies(frame)&&ledger.ownsBridge(it)}} · ${Techniques.of(frame).name}",12f,c.ink2,Modifier.fillMaxWidth())
        }
        Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){
            SmallButton(if(details)"Overview" else "Compare stats",{details=!details},Modifier.weight(1f))
            if(details&&groups.size>1)SmallButton("More ${statPage+1}/${groups.size}",{statPage=(statPage+1)%groups.size},Modifier.weight(1f))
        }
    }
}

@Composable
internal fun BulkButton(action:()->Int,enabled:Boolean){
    var confirm by remember{mutableStateOf(false)};var result by remember{mutableStateOf<String?>(null)}
    SmallButton("Buy all",{confirm=true},Modifier.width(66.dp))
    if(confirm)androidx.compose.ui.window.Dialog(onDismissRequest={confirm=false}){
        Column(Modifier.depotPanel().testTag("bulk-confirm").padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            FitText(result?:if(enabled)"Complete eligible purchases on this tree?" else "Enable both developer wallets to complete this tree.",16f,Theme.colors.ink,Modifier.fillMaxWidth(),maxLines=2)
            FitText("Local test purchases persist. Stage and secret discovery requirements still apply.",12f,Theme.colors.ink2,Modifier.fillMaxWidth(),maxLines=2)
            Row{SmallButton("Close",{confirm=false;result=null},Modifier.weight(1f));SmallButton("Complete tree",{val n=action();result="$n purchases completed"},Modifier.weight(1f),enabled=enabled&&result==null)}
        }
    }
}

@Composable
internal fun ContinuePanel(choice:dev.david.tessel.platform.game.GameSurfaceView.DefeatChoice,state:dev.david.tessel.platform.ads.AdState,watch:()->Unit,end:()->Unit,retry:()->Unit,leave:(()->Unit)?=null){
    val c=Theme.colors
    Box(Modifier.fillMaxSize().background(c.ground.copy(alpha=.88f)),contentAlignment=Alignment.Center){
        Column(Modifier.widthIn(max=360.dp).depotPanel().padding(16.dp).testTag("defeat-choice"),verticalArrangement=Arrangement.spacedBy(8.dp)){
            FitText(if(choice.waiting)"Waiting for the team" else "Campaign defeat",24f,c.ink,Modifier.fillMaxWidth(),true)
            FitText(if(choice.waiting)"Your decision is recorded." else if(choice.canWatch)"One personal continue · ${dev.david.tessel.core.balance.GameBalance.Playtest.Continues.hpPercent}% health" else "Personal continue already used",14f,c.ink2,Modifier.fillMaxWidth())
            if(choice.waiting&&leave!=null)DepotAction("Leave match",leave,Modifier.fillMaxWidth().height(38.dp))
            if(!choice.waiting){
                if(choice.canWatch)DepotAction(state.label,watch,Modifier.fillMaxWidth().height(40.dp),enabled=state==dev.david.tessel.platform.ads.AdState.READY)
                if(choice.canWatch&&state==dev.david.tessel.platform.ads.AdState.UNAVAILABLE)SmallButton("Retry loading",retry,Modifier.fillMaxWidth())
                DepotAction("End run",end,Modifier.fillMaxWidth().height(40.dp))
            }
        }
    }
}

@Composable
internal fun WorkshopStore(settings:dev.david.tessel.platform.store.Settings,ledger:Ledger,initial:Int?,
    tick:(Long)->Unit,buy:(WorkshopQuote)->Unit,back:()->Unit,clock:()->Long=System::currentTimeMillis){
    var now by remember{mutableLongStateOf(clock())}
    LaunchedEffect(Unit){while(true){now=clock();kotlinx.coroutines.delay(1000)}}
    val current=Workshop.window(now)
    LaunchedEffect(current){tick(now)}
    var featured by rememberSaveable{mutableStateOf(initial==null)}
    var currency by rememberSaveable{mutableStateOf<DepotCurrency?>(null)}
    var picked by rememberSaveable{mutableStateOf(initial)}
    var page by rememberSaveable(featured){mutableIntStateOf(if(!featured&&initial!=null)Workshop.ids.indexOf(initial).coerceAtLeast(0)/6 else 0)}
    val window=ledger.campaign.window
    val ids=if(featured)Workshop.featured(window,ledger.campaign.featuredOwned) else Workshop.ids
    val end=(window+1)*dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics.windowHours*3600L
    val left=(end-now/1000L).coerceIn(0,86400)
    val c=Theme.colors
    AdaptiveMenu{Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)){
        AccountHeader("Supply Depot",ledger,back)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            DepotAction("Featured",{currency=null;featured=true;picked=null},Modifier.width(98.dp).height(35.dp),primary=featured&&currency==null)
            DepotAction("Catalog",{currency=null;featured=false;picked=null},Modifier.width(98.dp).height(35.dp),primary=!featured&&currency==null)
            for(v in DepotCurrency.entries)DepotAction(v.label,{currency=v},Modifier.width(62.dp).height(35.dp),primary=currency==v)
            if(featured&&currency==null)FitText("Refresh in %d:%02d:%02d".format(left/3600,left/60%60,left%60),13f,c.ink2,Modifier.weight(1f))
        }
        if(currency!=null){CurrencyPreviews(currency!!);return@Column}
        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.weight(.55f).fillMaxHeight(),verticalArrangement=Arrangement.SpaceEvenly){
                if(ids.isEmpty())FitText("All featured items owned",18f,c.ink,Modifier.fillMaxWidth())
                for(row in ids.drop(page*6).take(6).chunked(2))Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    for(id in row){val q=Workshop.quote(id)!!
                        DepotAction(Workshop.item(id)?.title?:GarageCatalog.items[id].label,{picked=id},Modifier.weight(1f).height(38.dp),primary=id==picked,currency=q.currency)}
                }
                WorkshopPages(page,(ids.size+5)/6){page=it}
            }
            val id=picked?.takeIf{it in ids}?:ids.firstOrNull()
            if(id!=null)Column(Modifier.weight(.45f).fillMaxHeight(),horizontalAlignment=Alignment.CenterHorizontally){
                WorkshopPreview(settings,ledger,id,Modifier.fillMaxWidth().weight(1f))
                val q=Workshop.quote(id,if(featured)window else null)!!;val own=Workshop.owned(ledger,id)
                FitText(Workshop.item(id)?.title?:GarageCatalog.items[id].label,18f,c.ink,Modifier.fillMaxWidth(),true)
                val finish=Workshop.item(id)
                val equipped=if(finish!=null)ledger.campaign.selected(finish.slot.ordinal)==id-Workshop.FIRST else settings.tankLook.get(GarageCatalog.items[id].slot)==id
                DepotAction(if(equipped)"Equipped" else if(own)"Owned" else "Buy · ${q.price} ${q.currency.label}",{buy(q)},Modifier.fillMaxWidth().height(38.dp),enabled=!own&&(if(q.currency==DepotCurrency.GOLD)ledger.gold else ledger.gems)>=q.price,primary=!own)
            }
        }
    }}
}
