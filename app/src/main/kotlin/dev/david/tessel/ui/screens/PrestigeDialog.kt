package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.theme.Theme

@Composable
internal fun PrestigeDialog(ledger:Ledger,frame:TankEvolution?,commit:(Int)->Boolean,dismiss:()->Unit) {
    val c=Theme.colors
    val expected=rememberSaveable(frame){ledger.level(frame)}
    var confirm by rememberSaveable(frame){mutableStateOf(false)}
    val eligible=ledger.prestigeEligible(frame)&&ledger.level(frame)==expected
    val before=OrganicResearch.prestigeCounts(expected)
    val after=OrganicResearch.prestigeCounts((expected+1).coerceAtMost(B.Organic.prestigeCap))
    Dialog(onDismissRequest=dismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.95f).depotPanel().padding(12.dp).testTag("prestige-preview"),verticalArrangement=Arrangement.spacedBy(5.dp)){
            FitText(if(confirm)"Confirm prestige" else "${frame?.label?:"General"} prestige · $expected / ${B.Organic.prestigeCap}",20f,c.ink,Modifier.fillMaxWidth(),true)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
                if(frame==null)for(t in GeneralTrack.entries){
                    FitText("${t.title} · ${ledger.rank(t)/GeneralProgress.PER_LAYER} / ${B.Organic.generalRequiredLayers} completed layers (${ledger.rank(t)} ranks)",13f,c.ink,Modifier.fillMaxWidth())
                }else{
                    for(e in TankMastery.effects)FitText("${e.title} · ${ledger.masteryRank(frame,e)} / ${B.Organic.tankRequiredRanks} ranks",13f,c.ink,Modifier.fillMaxWidth())
                    FitText("Permanent ability · ${Techniques.rank(frame,ledger.expansions)} / ${B.Organic.abilityMilestone}",13f,c.ink,Modifier.fillMaxWidth())
                }
                val scope=if(frame==null)"All seven repeat tracks reset to zero ranks and gates. Excess historical ranks and purchased gates above the cycle cap carry over." else
                    "Only ${frame.label}’s three cycle mastery tracks and gates reset. Imported mastery retains its permanent stat floor and license record."
                FitText(scope,13f,c.ink2,Modifier.fillMaxWidth(),maxLines=4)
                FitText("Wallets, core research, other tanks, abilities, drone modes, bridges and saved campaigns are kept.",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                FitText("Permanent ${if(frame==null)"combat track" else "exact-type power"} counts: $before → $after. Repeat effects fall immediately and recover as you rebuild.",14f,c.accent,Modifier.fillMaxWidth(),maxLines=3)
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                SmallButton("Cancel",dismiss,Modifier.weight(1f))
                SmallButton(if(expected>=B.Organic.prestigeCap)"Final mastery" else if(confirm)"Confirm reset" else "Review reset",{
                    if(confirm){if(commit(expected))dismiss()}else confirm=true
                },Modifier.weight(1.4f),enabled=eligible)
            }
        }
    }
}

@Composable
internal fun LegacyResearchDialog(ledger:Ledger,frame:TankEvolution,onBuy:(TankEvolution,String)->Boolean,dismiss:()->Unit){
    val c=Theme.colors
    val items=remember(ledger.expansions,frame){ledger.expansions.filter{TankSpecializationMap.belongs(frame,it)&&TankMastery.purchase(it)==null&&Techniques.purchase(it)==null}.sorted()}
    Dialog(onDismissRequest=dismiss){
        Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).depotPanel().padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            FitText("${frame.label} · licenses",19f,c.ink,Modifier.fillMaxWidth(),true)
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f)){
                if(frame.drones)items(2){i->val id=Techniques.modeId(i+1);val t=Techniques.purchase(id)!!
                    SmallButton(t.title+if(id in ledger.expansions)" · owned" else " · ${t.price} Gems",{onBuy(frame,id)},Modifier.fillMaxWidth(),enabled=ledger.canBuyTankResearch(frame,id))}
                items(TankMastery.effects.size){i->val e=TankMastery.effects[i];FitText("${e.title} · veteran ranks ${ledger.veteranRank(frame,e)}, gates ${ledger.veteranGate(frame,e)}",12f,c.ink2,Modifier.fillMaxWidth())}
                items(items.size,key={items[it]}){i->val id=items[i];FitText("${PassiveExpansion.node(id)?.name?:id} · $id",13f,c.ink,Modifier.fillMaxWidth())}
            }
            SmallButton("Close",dismiss,Modifier.fillMaxWidth())
        }
    }
}
