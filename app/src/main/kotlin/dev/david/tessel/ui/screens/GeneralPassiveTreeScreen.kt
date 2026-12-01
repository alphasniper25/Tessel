package dev.david.tessel.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.theme.Theme
import kotlin.math.*

@Composable
fun GeneralPassiveTreeScreen(ledger:Ledger,onGold:(Int)->Unit,onLayer:(GeneralTrack)->Unit,onRank:(GeneralTrack)->Unit,onBack:()->Unit,onTanks:()->Unit={},onPrestige:((Int)->Boolean)?=null,bulk:(()->Int)?=null){
    val c=Theme.colors
    var levels by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var prestige by rememberSaveable { mutableStateOf(false) }
    if(prestige && onPrestige!=null) PrestigeDialog(ledger,null,onPrestige){prestige=false}
    AdaptiveMenu {
        Column(Modifier.fillMaxSize().background(c.ground).padding(8.dp).testTag("unified-passive-tree")){
            Row(Modifier.fillMaxWidth().height(40.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                SmallButton("Home",onBack,Modifier.width(64.dp))
                dev.david.tessel.ui.components.Segmented(listOf("Skill star","Levels"),if(levels)1 else 0,{levels=it==1},Modifier.weight(1f))
                if(onPrestige!=null)SmallButton("Prestige",{prestige=true},Modifier.width(72.dp))
                SmallButton("Tanks",onTanks,Modifier.width(64.dp))
            }
            if(!levels)Box(Modifier.fillMaxSize().testTag("unified-passive-map")){
                SkillTreeScreen(ledger.researchStage,ledger.researchSkills,ledger.gold,true,onGold,onBack,permanent=true,embedded=true)
            }else{
                val track=GeneralTrack.entries[selected]
                val rank=ledger.rank(track)
                val gates=ledger.gates(track)
                val max=ledger.cycleRanks
                val gate=rank>=gates*GeneralProgress.PER_LAYER
                val nodes=GeneralTrack.entries.map{BranchNode(it.title,selected=it==track)}
                Row(Modifier.fillMaxSize().padding(top=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    BranchStar(BranchNode("Levels"),nodes,emptyList(),Modifier.weight(.56f).fillMaxHeight()){node->
                        nodes.indexOf(node).takeIf{it>=0}?.let{selected=it}
                    }
                    Column(Modifier.weight(.44f).fillMaxHeight().depotPanel().verticalScroll(rememberScrollState()).padding(12.dp),
                        verticalArrangement=Arrangement.spacedBy(7.dp)){
                        FitText(track.title,22f,c.ink,Modifier.fillMaxWidth(),true)
                        FitText("Level $rank / $max",16f,c.accent,Modifier.fillMaxWidth())
                        val effect=track.effect
                        val value=if(effect!=null) PassiveExpansion.percent(ledger.expansionProfile.count(0,effect),0,effect)*100f
                            else GeneralProgress.accountBonusBp(track,rank)/100f
                        val benefit=when(track){GeneralTrack.TRADE->"Gold price reduction";GeneralTrack.REFRESH->"Gem price reduction";GeneralTrack.FORTUNE->"Gold earned";else->track.title}
                        FitText(java.lang.String.format(java.util.Locale.US,"%s · %.2f%%",benefit,value),13f,c.ink2,Modifier.fillMaxWidth())
                        val core=SkillGraph.nodes[track.coreId]
                        if(!SkillGraph.owns(ledger.researchSkills,core.id))FitText("Requires ${core.name} in the skill star",13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                        if(rank<max){
                            val price=if(gate)ledger.layerPrice(gates) else ledger.repeatPrice(rank)
                            DepotAction(if(gate)"Open levels ${rank+1}–${rank+GeneralProgress.PER_LAYER} · $price Gems" else "Level ${rank+1} · $price Gold",
                                {if(gate)onLayer(track) else onRank(track)},Modifier.fillMaxWidth().height(42.dp),
                                enabled=if(gate)ledger.canBuyLayer(track) else ledger.canBuyRepeat(track))
                        }
                        DepotWallet(DepotCurrency.GOLD,ledger.gold)
                        DepotWallet(DepotCurrency.GEMS,ledger.gems)
                    }
                }
            }
        }
    }
}
