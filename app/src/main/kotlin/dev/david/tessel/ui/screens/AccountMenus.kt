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
    var preview by rememberSaveable{mutableStateOf(false)}
    val demo=remember(day){Ledger().apply{
        val run=java.util.UUID(58,1);campaign.begin(run)
        campaign.award(StageReceipt(run,1,TankEvolution.BASIC,2,12,1),day)
    }}
    val data=if(preview)demo else ledger
    val c=Theme.colors
    AdaptiveMenu{
        Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp).testTag("rewards-center")){
            AccountHeader("Rewards",ledger,back)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Daily","Tasks","Milestones").forEachIndexed{i,name->DepotAction(name,{tab=i},Modifier.weight(1f).height(34.dp),primary=tab==i)}
            }
            if(dev.david.tessel.BuildConfig.DEBUG && (ledger.infiniteGold||ledger.infiniteGems)){
                SmallButton(if(preview)"Close sample progress" else "Preview sample progress",{preview=!preview;tab=2},Modifier.fillMaxWidth())
            }
            if(tab==0)DailySupplyContent(ledger,day,claimDaily,back,withHeader=false)
            else {
                val milestone=tab==2
                FitText(if(preview)"Sample progress · disposable preview" else if(ledger.infiniteGold||ledger.infiniteGems)"Unranked test run · no XP or rewards" else if(milestone)"Lifetime milestones · claim each completed target" else "Daily tasks · reset 00:00 UTC",12f,c.ink2,Modifier.fillMaxWidth())
                val tasks=if(milestone)TaskMetric.entries.toList() else ledger.campaign.featuredTasks(day)
                Row(Modifier.fillMaxSize().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    for(m in tasks){
                        val target=CampaignBook.target(m,milestone)
                        val n=data.campaign.progress(m,milestone,day)
                        val prize=CampaignBook.prize(m,milestone)
                        val done=!milestone&&ledger.campaign.claimed(m,day)
                        val index=ledger.campaign.claimIndex(m,milestone)
                        Column(Modifier.weight(1f).fillMaxHeight().depotPanel().padding(10.dp),verticalArrangement=Arrangement.SpaceEvenly){
                            Glyph(if(m==TaskMetric.BOSSES)DepotGlyph.ARSENAL else if(milestone)DepotGlyph.MEDAL else DepotGlyph.CONTRACT,c.accent,Modifier.size(32.dp))
                            FitText(m.title,20f,c.ink,Modifier.fillMaxWidth(),true)
                            FitText("$n / $target",16f,c.ink2,Modifier.fillMaxWidth())
                            FitText("${prize.gold} Gold"+if(prize.gems>0)" · ${prize.gems} Gems" else "",14f,c.coin,Modifier.fillMaxWidth())
                            DepotAction(if(done)"Claimed" else "Claim",{claim(m,milestone,index)},Modifier.fillMaxWidth().height(36.dp),enabled=n>=target&&!done&&!preview)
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

internal fun adHelp(state:dev.david.tessel.platform.ads.AdState)=when(state){
    dev.david.tessel.platform.ads.AdState.OFF -> "Optional · tap to enable test ads first"
    dev.david.tessel.platform.ads.AdState.PRIVACY -> "Tap to review consent"
    dev.david.tessel.platform.ads.AdState.UNAVAILABLE -> "No ad available · tap to retry"
    dev.david.tessel.platform.ads.AdState.READY -> "Test ad ready"
    else -> state.label
}
internal fun adActionable(state:dev.david.tessel.platform.ads.AdState)=state !in listOf(dev.david.tessel.platform.ads.AdState.LOADING,dev.david.tessel.platform.ads.AdState.SHOWING)

@Composable
internal fun ContinuePanel(choice:dev.david.tessel.platform.game.GameSurfaceView.DefeatChoice,state:dev.david.tessel.platform.ads.AdState,watch:()->Unit,end:()->Unit,retry:()->Unit,leave:(()->Unit)?=null,reason:String=""){
    val c=Theme.colors
    Box(Modifier.fillMaxSize().background(c.ground.copy(alpha=.88f)),contentAlignment=Alignment.Center){
        Column(Modifier.widthIn(max=360.dp).depotPanel().padding(16.dp).testTag("defeat-choice"),verticalArrangement=Arrangement.spacedBy(8.dp)){
            FitText(if(choice.waiting)"Waiting for the team" else "Campaign defeat",24f,c.ink,Modifier.fillMaxWidth(),true)
            FitText(if(choice.waiting)"Your decision is recorded." else if(choice.canWatch)"One personal continue · ${dev.david.tessel.core.balance.GameBalance.Playtest.Continues.hpPercent}% health" else "Personal continue already used",14f,c.ink2,Modifier.fillMaxWidth())
            FitText("This run · ${choice.kills} personal defeats · ${choice.bosses} team bosses",12f,c.ink2,Modifier.fillMaxWidth())
            if(choice.waiting&&leave!=null)DepotAction("Leave match",leave,Modifier.fillMaxWidth().height(38.dp))
            if(!choice.waiting){
                if(choice.canWatch){
                    FitText(if(reason.startsWith("Unranked"))reason else adHelp(state),12f,c.ink2,Modifier.fillMaxWidth())
                    DepotAction("Watch test ad · Continue",watch,Modifier.fillMaxWidth().height(40.dp),enabled=adActionable(state),primary=true)
                }
                if(choice.canWatch&&state==dev.david.tessel.platform.ads.AdState.UNAVAILABLE)SmallButton("Retry loading",retry,Modifier.fillMaxWidth())
                DepotAction("End run",end,Modifier.fillMaxWidth().height(40.dp))
            }
        }
    }
}

@Composable
internal fun WorkshopStore(settings:dev.david.tessel.platform.store.Settings,ledger:Ledger,initial:Int?,
    tick:(Long)->Unit,buy:(WorkshopQuote)->Unit,back:()->Unit,clock:()->Long=System::currentTimeMillis,adState:dev.david.tessel.platform.ads.AdState?=null,onShopAd:()->Unit={}){
    var now by remember{mutableLongStateOf(clock())}
    LaunchedEffect(Unit){while(true){now=clock();kotlinx.coroutines.delay(1000)}}
    val current=Workshop.window(now)
    LaunchedEffect(current){tick(now)}
    val rules=dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics
    val window=ledger.campaign.window
    val stock=remember(window,ledger){Workshop.featured(window,ledger.campaign.featuredOwned,ledger.campaign::featuredRecipeOwned)}
    val tabs=listOf("Featured","Catalog","Owned") + if(adState!=null)listOf("Free Gold") else emptyList()
    var tab by rememberSaveable{mutableIntStateOf(if(initial==null)0 else 1)}
    fun category(id:Int)=Workshop.item(id)?.slot?.title?:GarageCatalog.items[id].slot.name.lowercase().replaceFirstChar{it.uppercase()}
    val grouped=remember{Workshop.ids.groupBy(::category)}
    var group by rememberSaveable{mutableStateOf(initial?.let(::category)?:grouped.keys.first())}
    var choosing by rememberSaveable(tab){mutableStateOf(false)}
    val ids=when(tab){0->stock;1->grouped[group].orEmpty();2->Workshop.ids.filter{Workshop.owned(ledger,it)};else->emptyList()}
    var page by rememberSaveable(tab,group){mutableIntStateOf(if(tab==1&&initial!=null)ids.indexOf(initial).coerceAtLeast(0)/3 else 0)}
    val left=((window+1)*rules.windowHours*3600-now/1000).coerceIn(0,86400)
    val c=Theme.colors
    AdaptiveMenu{Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)){
        AccountHeader("Supply Depot",ledger,back)
        Row(Modifier.fillMaxSize().padding(top=5.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Column(Modifier.width(110.dp).fillMaxHeight().depotPanel().padding(4.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                tabs.forEachIndexed{i,t->DepotNav(t,listOf(DepotGlyph.SHOP,DepotGlyph.TANK,DepotGlyph.CREST,DepotGlyph.GOLD)[i],{tab=i},Modifier.fillMaxWidth().weight(1f),tab==i)}
            }
            Column(Modifier.fillMaxSize()){
                if(tab==1)DepotAction("$group  ▾",{choosing=!choosing},Modifier.fillMaxWidth().height(33.dp))
                else FitText(if(tab==0)"Featured · %d:%02d:%02d".format(left/3600,left/60%60,left%60) else when(tab){1->"All cosmetics";2->"Your collection";else->"Daily test reward"},17f,c.ink,Modifier.fillMaxWidth(),true)
                if(choosing&&tab==1){
                    for(row in grouped.keys.chunked(3))Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        for(name in row)DepotAction(name,{group=name;choosing=false},Modifier.weight(1f).fillMaxHeight())
                    }
                }else if(tab==3 && adState!=null){
                    val remaining=ledger.campaign.remainingAds(now/86400000L,rules.shopAdDailyLimit)
                    val blocked=ledger.infiniteGold||ledger.infiniteGems
                    Column(Modifier.fillMaxSize().depotPanel().padding(12.dp),verticalArrangement=Arrangement.SpaceEvenly){
                        FitText("+${rules.shopAdGold} Gold",22f,c.coin,Modifier.fillMaxWidth(),true)
                        FitText(if(blocked)"Test wallets active · claims paused" else "$remaining / ${rules.shopAdDailyLimit} claims left today · resets at 00:00 UTC",15f,c.ink,Modifier.fillMaxWidth())
                        FitText(adHelp(adState),14f,c.ink2,Modifier.fillMaxWidth())
                        DepotAction("Watch test ad · Gold",onShopAd,Modifier.fillMaxWidth().height(40.dp),enabled=!blocked&&remaining>0&&adActionable(adState))
                    }
                }else{
                    Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        if(ids.isEmpty())FitText(if(tab==2)"Your purchases appear here" else "Collection complete",16f,c.ink2,Modifier.fillMaxWidth())
                        for(id in ids.drop(page*3).take(3)){
                            val f=Workshop.item(id);val q=Workshop.quote(id,if(tab==0)window else null)!!
                            val own=Workshop.owned(ledger,id)
                            val equipped=if(f!=null)ledger.campaign.selected(f.slot.ordinal)==id-Workshop.FIRST else settings.tankLook.get(GarageCatalog.items[id].slot)==id
                            Column(Modifier.weight(1f).fillMaxHeight().depotPanel(if(initial==id)c.raised else c.surface).padding(5.dp)){
                                FitText(f?.let{it.slot.title+" · "+listOf("Standard","Fine","Rare")[it.variant]}?:GarageCatalog.items[id].slot.name,11f,c.ink2,Modifier.fillMaxWidth())
                                WorkshopPreview(settings,ledger,id,Modifier.fillMaxWidth().weight(1f))
                                FitText(f?.title?:GarageCatalog.items[id].label,15f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                                DepotAction(if(own&&equipped)"Equipped" else if(own)"Owned" else "Buy · ${q.price} ${q.currency.label}",{buy(q)},Modifier.fillMaxWidth().height(36.dp),enabled=!own&&(if(q.currency==DepotCurrency.GOLD)ledger.gold else ledger.gems)>=q.price,currency=q.currency)
                            }
                        }
                    }
                    WorkshopPages(page,(ids.size+2)/3){page=it}
                }
            }
        }
    }}
}
