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
internal fun PrestigeDialog(ledger:Ledger,frame:TankEvolution?,commit:(Int)->Boolean,missing:(()->Unit)?=null,dismiss:()->Unit) {
    val c=Theme.colors
    val expected=rememberSaveable(frame){ledger.level(frame)}
    var confirm by rememberSaveable(frame){mutableStateOf(false)}
    val eligible=ledger.prestigeEligible(frame)&&ledger.level(frame)==expected
    val before=OrganicResearch.prestigeCounts(expected)
    val after=OrganicResearch.prestigeCounts((expected+1).coerceAtMost(B.Organic.prestigeCap))
    Dialog(onDismissRequest=dismiss) {
        Column(Modifier.fillMaxWidth().depotPanel().padding(12.dp).testTag("prestige-preview"),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Glyph(DepotGlyph.CREST,c.accent,Modifier.size(30.dp));Spacer(Modifier.width(8.dp));FitText(if(confirm)"Confirm prestige" else "${frame?.label?:"General"} prestige · $expected / ${B.Organic.prestigeCap}",20f,c.ink,Modifier.fillMaxWidth(),true)}
            val limit=B.Organic.prestigeCap
            val locked=if(frame==null)"${ledger.coreRemaining} core nodes · ${ledger.ranksRemaining} ranks · ${ledger.gatesRemaining} gates left" else
                "${(dev.david.tessel.core.stats.CampaignBook.levels.last()-ledger.campaign.experience(frame)).coerceAtLeast(0)} XP to level 10"
            FitText(if(expected>=limit)"Final mastery" else if(eligible)"Ready to prestige" else locked,18f,c.accent,Modifier.fillMaxWidth(),true)
            if(frame==null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                for(t in GeneralTrack.entries)Box(Modifier.weight(1f).height(5.dp).background(if(ledger.rank(t)>=ledger.cycleRanks)c.accent else c.track))
            }
            FitText("Permanent ${if(frame==null)"combat" else "power"} bonus · $before → $after research counts",14f,c.ink,Modifier.fillMaxWidth())
            FitText(if(frame==null)"Resets cycle ranks and gates. Keeps core research and wallet." else "Resets this tank’s XP and active mastery. Keeps licenses, bridges and wallet.",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                SmallButton("Cancel",dismiss,Modifier.weight(1f))
                if(missing!=null&&!eligible&&expected<limit)SmallButton("Show missing",missing,Modifier.weight(1f))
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
