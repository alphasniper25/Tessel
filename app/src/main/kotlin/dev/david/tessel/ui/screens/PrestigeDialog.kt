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
    val after=if(expected>=ledger.prestigeLimit(frame))before else OrganicResearch.prestigeCounts((expected+1).coerceAtMost(ledger.prestigeLimit(frame)))
    Dialog(onDismissRequest=dismiss) {
        Column(Modifier.fillMaxWidth().depotPanel().padding(12.dp).testTag("prestige-preview"),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Glyph(DepotGlyph.CREST,c.accent,Modifier.size(30.dp));Spacer(Modifier.width(8.dp));FitText(if(confirm)"Confirm prestige" else if(expected>ledger.prestigeLimit(frame))"Legacy prestige $expected · Final mastery" else "${frame?.label?:"General"} prestige · $expected / ${ledger.prestigeLimit(frame)}",20f,c.ink,Modifier.fillMaxWidth(),true)}
            val limit=ledger.prestigeLimit(frame)
            val locked=if(frame==null)"${ledger.coreRemaining} core nodes · ${ledger.ranksRemaining} ranks · ${ledger.gatesRemaining} gates left" else
                "${(dev.david.tessel.core.stats.CampaignBook.levels.last()-ledger.campaign.experience(frame)).coerceAtLeast(0)} XP to level 10"
            FitText(if(expected>=limit)"Final mastery" else if(eligible)"Ready to prestige" else locked,18f,c.accent,Modifier.fillMaxWidth(),true)
            if(frame!=null && expected<TankMastery.RINGS-1)
                FitText("Opens tier ${expected+2} for Gem stat upgrades.",15f,c.ink,Modifier.fillMaxWidth(),true)
            if(frame==null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                for(t in GeneralTrack.entries)Box(Modifier.weight(1f).height(5.dp).background(if(ledger.rank(t)>=ledger.cycleRanks)c.accent else c.track))
            }
            if(frame==null)FitText("Combat research $before → $after · +${B.Organic.critPointsPerPrestige} crit training per prestige (95 max)",14f,c.ink,Modifier.fillMaxWidth())
            else{
                val gain=remember(ledger,frame){
                    val sector=PassiveExpansion.frameId(frame)
                    val count=ledger.expansionProfile.count(sector,ExpansionEffect.POWER)
                    100f*(PassiveExpansion.percent(count+after-before,sector)-PassiveExpansion.percent(count,sector))
                }
                FitText("Permanent weapon power +${"%.2f".format(java.util.Locale.US,gain)}%",14f,c.ink,Modifier.fillMaxWidth())
            }
            FitText(if(frame==null)"Resets cycle ranks and gates. Keeps core research and wallet." else "Restarts this tank at level 1. Purchased stats and earned track speed carry forward.",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                SmallButton("Cancel",dismiss,Modifier.weight(1f))
                if(missing!=null&&!eligible&&expected<limit)SmallButton("Show missing",missing,Modifier.weight(1f))
                SmallButton(if(expected>=ledger.prestigeLimit(frame))"Final mastery" else if(frame!=null)"Prestige tank" else if(confirm)"Confirm reset" else "Review reset",{
                    if(frame!=null || confirm){if(commit(expected))dismiss()}else confirm=true
                },Modifier.weight(1.4f),enabled=eligible)
            }
        }
    }
}
