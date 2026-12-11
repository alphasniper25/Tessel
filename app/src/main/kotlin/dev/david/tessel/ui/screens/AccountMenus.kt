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
internal fun TankRootDetails(ledger:Ledger,frame:TankEvolution,modifier:Modifier){
    val c=Theme.colors
    var details by rememberSaveable(frame){mutableStateOf(false)}
    var statPage by rememberSaveable(frame){mutableIntStateOf(0)}
    val xp=ledger.campaign.experience(frame);val level=CampaignBook.level(xp)
    val profile=remember(ledger){ledger.expansionProfile}
    val base=remember(frame){ArsenalFrameStats.forFrame(frame)}
    val actual=remember(frame,profile,ledger.researchSkills){ArsenalFrameStats.forFrame(frame,profile,ledger.researchSkills)}
    val groups=remember(base,actual){(base.primary+base.secondary).zip(actual.primary+actual.secondary)
        .filterNot{it.first.label in listOf("Unlock","Previous class")}.chunked(3)}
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
