package dev.david.tessel.ui.screens

import dev.david.tessel.platform.ads.AdState
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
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
        DepotAction("Home",back,Modifier.width(70.dp).fillMaxHeight())
        FitText(title.uppercase(),22f,c.ink,Modifier.weight(1f),true)
        DepotWallet(DepotCurrency.GOLD,ledger);DepotWallet(DepotCurrency.GEMS,ledger)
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
        Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp).slideTabs(tab,3){tab=it}.testTag("rewards-center")){
            AccountHeader("Rewards",ledger,back)
            dev.david.tessel.ui.components.Segmented(listOf("Daily","Tasks","Milestones"),tab,{tab=it})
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
internal fun ContinuePanel(choice:dev.david.tessel.platform.game.GameSurfaceView.DefeatChoice,state:dev.david.tessel.platform.ads.AdState,watch:()->Unit,end:()->Unit,retry:()->Unit,leave:(()->Unit)?=null,reason:String="",ready:()->Unit={}){
    val c=Theme.colors
    Box(Modifier.fillMaxSize().background(c.ground.copy(alpha=.88f)),contentAlignment=Alignment.Center){
        Column(Modifier.widthIn(max=360.dp).depotPanel().padding(16.dp).testTag("defeat-choice"),verticalArrangement=Arrangement.spacedBy(8.dp)){
            FitText(if(choice.waiting)"Waiting for the team" else if(choice.readyPhase)"Ready to revive?" else "Campaign defeat",24f,c.ink,Modifier.fillMaxWidth(),true)
            FitText(if(choice.readyPhase) (if(choice.waiting)"Ready. Waiting for the rest of the team." else "Everyone earned the revive. The stage resumes when all players tap Ready.") else if(choice.waiting)"Reward earned. Waiting for the other players." else if(choice.teammates>1)"All ${choice.teammates} players must earn an ad reward to resume this stage." else if(choice.canWatch)"One continue · ${dev.david.tessel.core.balance.GameBalance.Playtest.Continues.hpPercent}% health" else "Personal continue already used",14f,c.ink2,Modifier.fillMaxWidth())
            FitText("This run · ${choice.kills} personal defeats · ${choice.bosses} team bosses",12f,c.ink2,Modifier.fillMaxWidth())
            if(choice.waiting&&leave!=null)DepotAction("Leave match",leave,Modifier.fillMaxWidth().height(38.dp))
            if(!choice.waiting){
                if(choice.readyPhase)DepotAction("Ready",ready,Modifier.fillMaxWidth().height(40.dp),primary=true)
                if(choice.canWatch){
                    FitText(if(reason.startsWith("Unranked"))reason else adHelp(state),12f,c.ink2,Modifier.fillMaxWidth())
                    DepotAction(if(choice.teammates>1)"Watch ad to revive team" else "Watch test ad · Continue",watch,Modifier.fillMaxWidth().height(40.dp),enabled=adActionable(state),primary=true)
                }
                if(choice.canWatch&&state==dev.david.tessel.platform.ads.AdState.UNAVAILABLE)SmallButton("Retry loading",retry,Modifier.fillMaxWidth())
                DepotAction("End run",end,Modifier.fillMaxWidth().height(40.dp))
            }
        }
    }
}

@Composable
internal fun WorkshopStore(settings:dev.david.tessel.platform.store.Settings,ledger:Ledger,initial:Int?,
    tick:suspend (Long)->Unit,buy:suspend (WorkshopQuote)->Boolean,back:()->Unit,clock:()->Long=System::currentTimeMillis,adState:dev.david.tessel.platform.ads.AdState?=null,onShopAd:(DepotCurrency)->Unit={},payment:dev.david.tessel.platform.billing.PayShelf=dev.david.tessel.platform.billing.PayShelf(),onPay:(String)->Unit={}, initialCurrency:DepotCurrency?=null, onGarage:(Int)->Unit={}, onRewards:()->Unit={},currencyOnly:Boolean=false){
    var now by remember{mutableLongStateOf(clock())}
    LaunchedEffect(currencyOnly){while(true){now=clock();kotlinx.coroutines.delay(if(currencyOnly)30_000 else 1000)}}
    val current=Workshop.window(now)
    LaunchedEffect(current,currencyOnly){if(!currencyOnly)tick(now)}
    val rules=dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics
    val window=ledger.campaign.window
    val tabs=if(currencyOnly)listOf("Gold & Gems") else Workshop.Shelf.entries.map{it.title}+"Gold & Gems"
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable(initial,initialCurrency){mutableIntStateOf(if(initialCurrency!=null) tabs.lastIndex else initial?.takeIf{it in Workshop.ids}?.let{Workshop.shelf(it).ordinal}?:0)}
    var gems by rememberSaveable(initialCurrency){mutableStateOf(initialCurrency==DepotCurrency.GEMS)}
    var buying by remember { mutableStateOf(false) }
    var receipt by rememberSaveable(tab,window) { mutableStateOf<Int?>(null) }
    var error by remember(tab,window) { mutableStateOf<String?>(null) }
    var pick by rememberSaveable(initial){mutableStateOf(initial)}
    val offers=remember(ledger,window,tab,currencyOnly){if(currencyOnly)emptyMap() else Workshop.offers(ledger,window).filter{Workshop.shelf(it.id).ordinal==tab}.associateBy{it.id}}
    val ids=offers.keys
    val selected=pick?.takeIf{it in ids}?:ids.firstOrNull()
    val left=((window+1)*rules.windowHours*3600-now/1000).coerceIn(0,86400)
    val c=Theme.colors
    AdaptiveMenu{Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)
        .slideTabs(tab,tabs.size){tab=it;pick=null}){
        AccountHeader(if(currencyOnly)"Gold & Gems" else "Shop",ledger,back)
        if(!currencyOnly)dev.david.tessel.ui.components.Segmented(tabs,tab,{tab=it;pick=null})
        if(currencyOnly||tab==tabs.lastIndex){
            val currency=if(gems)DepotCurrency.GEMS else DepotCurrency.GOLD
            val packs=DepotCatalog.packs(currency).filter { it.productId in payment.prices }
            val remaining=ledger.campaign.remainingAds(now/86400000L,rules.shopAdDailyLimit)
            val blocked=ledger.infiniteGems||ledger.infiniteGold
            Column(Modifier.fillMaxSize().padding(top=5.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
                    SmallButton("Gold",{gems=false},Modifier.width(64.dp),active=!gems)
                    SmallButton("Gems",{gems=true},Modifier.width(64.dp),active=gems)
                    FitText(payment.message,12f,c.ink2,Modifier.weight(1f),maxLines=2)
                }
                payment.premiumPrice?.let{price->
                    Row(Modifier.fillMaxWidth().depotPanel().padding(5.dp),verticalAlignment=Alignment.CenterVertically){
                        FitText("Premium · Double campaign Gold and two Dusk liveries. Renews monthly until canceled.",12f,c.ink2,Modifier.weight(1f),maxLines=3)
                        SmallButton(if(payment.premiumActive)"Active" else "$price / month",{onPay(dev.david.tessel.platform.billing.PREMIUM_PRODUCT)},enabled=!payment.busy && !payment.premiumActive)
                    }
                }
                if(adState!=null){
                    val completed=rules.shopAdDailyLimit-remaining
                    val reward=DepotCatalog.shopAdReward(gems,completed)
                    val label=if(gems) if(reward==1)"Gem" else "Gems" else "Gold"
                    Row(Modifier.fillMaxWidth().depotPanel().padding(5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        Column(Modifier.weight(1f)){
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                                for(step in 0 until rules.shopAdDailyLimit){
                                    val amount=DepotCatalog.shopAdReward(gems,step)
                                    val color=when{step<completed->c.ink2;step==completed->depotTint(currency);else->c.ink}
                                    FitText(if(step<completed)"✓$amount" else "+$amount",14f,color,Modifier.weight(1f),true)
                                }
                            }
                            FitText(if(blocked)"Test wallets active" else "$completed / ${rules.shopAdDailyLimit} claimed today",12f,c.ink2,Modifier.fillMaxWidth())
                        }
                        val action=when {
                            remaining==0 -> "Complete for today"
                            adState==AdState.OFF -> "Enable rewarded ads"
                            adState==AdState.PRIVACY -> "Review ad consent"
                            adState==AdState.UNAVAILABLE -> "Retry loading ad"
                            adState==AdState.LOADING -> "Loading ad…"
                            adState==AdState.SHOWING -> "Ad in progress"
                            else -> "Watch ad · +$reward $label"
                        }
                        DepotAction(action,{onShopAd(currency)},Modifier.weight(1f).height(40.dp).testTag("reward-currency"),
                            enabled=!blocked && remaining>0 && adActionable(adState),currency=currency)
                    }
                }
                if (packs.isEmpty()) {
                    Row(Modifier.fillMaxWidth().depotPanel().padding(8.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Glyph(if(gems) DepotGlyph.GEM else DepotGlyph.GOLD,depotTint(currency),Modifier.size(28.dp))
                        FitText(if(gems) "Defeat bosses and finish campaigns to earn Gems." else "Clear stages and defeat bosses to earn Gold.",
                            15f,c.ink,Modifier.weight(1f),maxLines=2)
                        DepotAction("Open Rewards",onRewards,Modifier.width(112.dp).height(44.dp))
                    }
                } else key(currency){LazyVerticalGrid(GridCells.Adaptive(132.dp),Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement=Arrangement.spacedBy(5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    val starter=packs.first()
                    item(key=starter.productId,span={androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan)}){
                        val price=payment.prices[starter.productId]
                        Row(Modifier.fillMaxWidth().depotPanel().padding(6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Glyph(if(gems)DepotGlyph.GEM else DepotGlyph.GOLD,depotTint(currency),Modifier.size(24.dp))
                            FitText("${starter.amount} "+if(gems)"gems" else "Gold",18f,c.ink,Modifier.weight(1f),true)
                            DepotAction(price?:"${starter.samplePrice} · Preview",{onPay(starter.productId)},Modifier.width(130.dp).height(36.dp).testTag("pack-${starter.productId}"),enabled=price!=null&&!payment.busy,primary=price!=null)
                        }
                    }
                    items(packs.drop(1),key={it.productId}){pack->
                        val price=payment.prices[pack.productId]
                        Column(Modifier.fillMaxWidth().depotPanel().padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Row(Modifier.fillMaxWidth().heightIn(min=37.dp),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                                val tier=packs.indexOf(pack)+1
                                val tint=depotTint(currency)
                                Box(Modifier.width((18+tier*5).dp).height(30.dp),contentAlignment=Alignment.CenterStart){
                                    repeat(tier){i->
                                        Glyph(if(gems)DepotGlyph.GEM else DepotGlyph.GOLD,tint,Modifier.offset(x=(i*5).dp,y=(if(i%2==0)1 else -2).dp).size(18.dp))
                                    }
                                }
                                FitText(pack.amount.toString()+" "+if(gems)"gems" else "Gold",16f,c.ink,Modifier.weight(1f),true)
                            }
                            DepotAction(price?:"${pack.samplePrice} · Preview",{onPay(pack.productId)},Modifier.fillMaxWidth().height(32.dp).testTag("pack-${pack.productId}"),enabled=price!=null&&!payment.busy,primary=price!=null)
                        }
                    }
                }}

            }
        }else{
            val countdown=if (current < window) "Current offers held after clock change" else "New offers in %d:%02d:%02d".format(left/3600,left/60%60,left%60)
            if(selected==null && receipt==null){
                Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                    FitText(if(window<0) "Loading offers…" else "Shelf cleared · $countdown",16f,c.ink2,Modifier.padding(12.dp))
                }
            }else{
                val showingReceipt=receipt!=null
                val itemId=receipt ?: selected ?: return@Column
                val quote=offers[itemId]
                val regular=Workshop.quote(itemId)!!.price
                Row(Modifier.fillMaxSize().padding(top=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Column(Modifier.weight(.39f).fillMaxHeight().depotPanel().padding(8.dp)){
                        val title=Workshop.item(itemId)?.title?:GarageCatalog.items[itemId].label
                        FitText(title,19f,c.ink,Modifier.fillMaxWidth(),true)
                        if(quote!=null && quote.price<regular)DepotPrice("Sale · was $regular ${quote.currency.label}",quote.currency,13f,Modifier.fillMaxWidth())
                        WorkshopPreview(settings,ledger,itemId,Modifier.fillMaxWidth().weight(1f).testTag("shop-preview"))
                        if(showingReceipt) {
                            FitText("Added to Garage",14f,c.accent,Modifier.fillMaxWidth().semantics { liveRegion=LiveRegionMode.Polite })
                            DepotAction("View in Garage",{onGarage(itemId)},Modifier.fillMaxWidth().height(44.dp),primary=true)
                        } else if(quote!=null) {
                            val balance=if(quote.currency==DepotCurrency.GOLD) ledger.gold else ledger.gems
                            val affordable=ledger.canSpendAccount(quote.currency,quote.price)
                            error?.let { FitText(it,12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2) }
                            val label=when {
                                buying -> "Buying…"
                                !affordable -> "Need ${quote.price-balance} more ${quote.currency.label}"
                                else -> "Buy · ${quote.price} ${quote.currency.label}"
                            }
                            DepotAction(label,{
                                if(!buying) {
                                    buying=true
                                    scope.launch {
                                        try {
                                            if(buy(quote)) {
                                                if(tab==Workshop.shelf(itemId).ordinal) receipt=itemId
                                            } else error="Purchase did not complete. Check the offer and try again."
                                        } finally { buying=false }
                                    }
                                }
                            },Modifier.fillMaxWidth().height(44.dp).testTag("buy-$itemId"),
                                enabled=!buying && affordable && current<=window,currency=quote.currency)
                        }
                    }
                    Column(Modifier.weight(.61f).fillMaxHeight()){
                        FitText(countdown,13f,c.ink2,Modifier.fillMaxWidth())
                        key(tab){LazyVerticalGrid(GridCells.Adaptive(97.dp),Modifier.fillMaxSize().testTag("store-list"),
                            horizontalArrangement=Arrangement.spacedBy(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                            items(ids.toList(),key={it}){id->
                                val label=Workshop.item(id)?.title?:GarageCatalog.items[id].label
                                val offer=offers.getValue(id)
                                val sale=offer.price<Workshop.quote(id)!!.price
                                val border=if(!showingReceipt && id==selected)c.accent else c.track
                                Column(Modifier.height(76.dp).depotPanel().border(1.dp,border,RoundedCornerShape(8.dp))
                                    .clickable(enabled=!buying,role=Role.Button){pick=id;receipt=null;error=null}.semantics{contentDescription=label;this.selected=!showingReceipt && id==selected}.testTag("offer-$id").padding(3.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally){
                                    WorkshopPreview(settings,ledger,id,Modifier.fillMaxWidth().weight(1f),animated=false)
                                    FitText(label,12f,c.ink,Modifier.fillMaxWidth(),true)
                                    DepotPrice((if(sale)"Sale · " else "")+"${offer.price} ${offer.currency.label}",offer.currency,11f,Modifier.fillMaxWidth())
                                }
                            }
                        }}
                    }
                }
            }
        }
    }}
}
