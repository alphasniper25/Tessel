package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.AccountProgress
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.ShardMark
import dev.david.tessel.ui.theme.Theme

/** H11: existing native tank art, utility rail, separate solo and co-op launch cards. */
@Composable
fun HomeScreen(
    settings: Settings,
    ledger: Ledger,
    onPlay: () -> Unit,
    onTogether: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit,
    onLogo: (() -> Unit)? = null,
    onCards: () -> Unit = {},
    onGarage: () -> Unit = {},
    onTree: () -> Unit = {},
    onProfile: () -> Unit = onSettings,
    playerName: String = "Player",
    onShop: () -> Unit = {},
    onDaily: () -> Unit = {},
    onRewards: () -> Unit = onDaily,
    dailyReady:Boolean=false,
) {
    AdaptiveMenu {
    val c=Theme.colors
    val best=ledger.bestOverall()
    val xp=AccountProgress.xp(ledger.totals)
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout)
        .padding(8.dp).testTag("h11-home"),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Row(Modifier.fillMaxWidth().height(48.dp).depotPanel().padding(horizontal=6.dp),
            horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
            ShardMark(Modifier.size(29.dp).semantics{contentDescription="Tessel logo"}.then(if(onLogo!=null)Modifier.clickable{onLogo()}else Modifier))
            Column(Modifier.weight(1f)){
                FitText("TESSEL",24f,c.ink,Modifier.fillMaxWidth(),true)
                FitText("KIRIGITO STUDIOS FEAT. PACACO",10f,c.accent,Modifier.fillMaxWidth())
            }
            DepotWallet(DepotCurrency.GOLD,ledger.gold,Modifier.widthIn(min=65.dp,max=105.dp),onShop)
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.widthIn(min=58.dp,max=85.dp),onShop)
            ProfileButton(playerName,onProfile)
            DepotAction("Settings",onSettings,Modifier.width(64.dp).height(42.dp))
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            Column(Modifier.weight(.26f).fillMaxHeight().depotPanel().padding(5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                DepotNav("Daily Rewards",DepotGlyph.GIFT,onDaily,Modifier.weight(1f).fillMaxWidth(),dailyReady)
                DepotNav("Progression",DepotGlyph.TREE,onTree,Modifier.weight(1f).fillMaxWidth())
                DepotNav("Rewards",DepotGlyph.MEDAL,onRewards,Modifier.weight(1f).fillMaxWidth())
                DepotNav("Statistics",DepotGlyph.STATS,onStats,Modifier.weight(1f).fillMaxWidth())
                DepotNav("Logbook",DepotGlyph.ARSENAL,onCards,Modifier.weight(1f).fillMaxWidth())
                DepotNav("Shop",DepotGlyph.SHOP,onShop,Modifier.weight(1f).fillMaxWidth())
            }
            Column(Modifier.weight(.42f).fillMaxHeight().depotPanel().clickable(onClickLabel="Customize active tank",onClick=onGarage).padding(8.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
                FitText("ACTIVE TANK · CUSTOMIZE",12f,c.accent,Modifier.fillMaxWidth(),true)
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
                    HangarPlate(Modifier.fillMaxSize())
                    WorkshopPreview(settings,ledger,null,Modifier.fillMaxSize())
                }
                FitText(settings.tankClass.label.uppercase(),23f,c.ink,Modifier.fillMaxWidth(),true)
                FitText("Level ${AccountProgress.level(xp)} · $xp XP",12f,c.ink2,Modifier.fillMaxWidth())
                FitText(best?.let{"Best: ${grouped(it.score)} · Stage ${it.stage}"}?:"No campaign record yet",12f,c.ink2,Modifier.fillMaxWidth())
            }
            Column(Modifier.weight(.32f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(7.dp)){
                HomeBattleCard(settings,false,onPlay,Modifier.weight(1f).fillMaxWidth())
                HomeBattleCard(settings,true,onTogether,Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
    }
}

@Composable
private fun HomeBattleCard(settings:Settings,coop:Boolean,onPlay:()->Unit,modifier:Modifier){
    val c=Theme.colors
    Column(modifier.depotPanel(if(coop)c.raised else c.surface).padding(7.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        FitText(if(coop)"02 / CO-OP" else "01 / SOLO",10f,c.accent,Modifier.fillMaxWidth(),true)
        Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(.65f)){
                FitText(if(coop)"Play together" else "Campaign",22f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                FitText(if(coop)"Team survival" else "Survive. Evolve. Conquer.",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
            }
            TankPreview(settings.tankClass,settings.tankLook,Modifier.weight(.35f).fillMaxHeight())
        }
        DepotAction(if(coop)"Play Together" else "Play",onPlay,Modifier.fillMaxWidth().height(42.dp),primary=!coop)
    }
}

fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)
