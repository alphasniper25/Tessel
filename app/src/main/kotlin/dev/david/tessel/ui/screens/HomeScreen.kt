package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.AccountProgress
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.equipment.ArsenalLoadout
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
    onGarage: () -> Unit = {},
    onTree: () -> Unit = {},
    onProfile: () -> Unit = onSettings,
    playerName: String = "Player",
    onShop: () -> Unit = {},
    onRewards: () -> Unit = {},
    dailyReady:Boolean=false,
    onArsenal: (() -> Unit)? = null,
    onWallet:(DepotCurrency)->Unit = { onShop() },
    activeEquipment: ArsenalLoadout? = null,
    onDeveloper: (() -> Unit)? = null,
    onRankings: (() -> Unit)? = null,
) {
    var offlineRankingsOpen by rememberSaveable { mutableStateOf(false) }
    if (offlineRankingsOpen && onRankings == null) {
        RankingsScreen { offlineRankingsOpen = false }
        return
    }
    AdaptiveMenu {
    val c=Theme.colors
    val best=ledger.bestOverall()
    val xp=ledger.accountXp
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout)
        .padding(8.dp).testTag("h11-home"),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Row(Modifier.fillMaxWidth().height(48.dp).depotPanel().padding(horizontal=6.dp),
            horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
            ShardMark(Modifier.size(29.dp).semantics{contentDescription="Tessel logo"}.then(if(onLogo!=null)Modifier.clickable{onLogo()}else Modifier))
            Column(Modifier.weight(1f)){
                FitText("TESSEL",24f,c.ink,Modifier.fillMaxWidth(),true)
                FitText("Kirigito Studios feat. PEKEKO",10f,c.accent,Modifier.fillMaxWidth())
            }
            DepotWallet(DepotCurrency.GOLD,ledger,Modifier.widthIn(min=65.dp,max=105.dp)){onWallet(DepotCurrency.GOLD)}
            DepotWallet(DepotCurrency.GEMS,ledger,Modifier.widthIn(min=58.dp,max=85.dp)){onWallet(DepotCurrency.GEMS)}
            ProfileButton(playerName,onProfile)
            ArenaRankingsButton(onRankings ?: { offlineRankingsOpen = true })
            val openDeveloper = onDeveloper.takeIf { BuildConfig.DEBUG }
            DepotAction(
                if(openDeveloper==null) "Settings" else if(settings.devUnlocked) "DEV ON" else "DEV OFF",
                openDeveloper ?: onSettings,
                Modifier.widthIn(min=64.dp).height(42.dp).testTag(if (openDeveloper == null) "home-settings" else "home-dev-status"),
                primary=openDeveloper!=null && settings.devUnlocked,
            )
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            Column(Modifier.weight(.26f).fillMaxHeight().depotPanel().padding(5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                DepotNav("Progression",DepotGlyph.TREE,onTree,Modifier.weight(1f).fillMaxWidth())
                DepotNav(if(activeEquipment==null) "Rewards" else "Challenges",DepotGlyph.MEDAL,onRewards,Modifier.weight(1f).fillMaxWidth(),dailyReady)
                DepotNav("Shop",DepotGlyph.SHOP,onShop,Modifier.weight(1f).fillMaxWidth())
                if(onArsenal!=null)DepotNav("Equipment",DepotGlyph.TANK,onArsenal,Modifier.weight(1f).fillMaxWidth())
            }
            Column(Modifier.weight(.42f).fillMaxHeight().depotPanel().padding(8.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
                FitText(if(activeEquipment==null) "ACTIVE TANK · CUSTOMIZE" else "ACTIVE TANK · GARAGE",
                    12f,c.accent,Modifier.fillMaxWidth(),true)
                Column(
                    Modifier.weight(1f).fillMaxWidth().clickable(onClickLabel="Open Garage",onClick=onGarage)
                        .testTag("home-garage"),
                    verticalArrangement=Arrangement.spacedBy(3.dp),
                ){
                    Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
                        if(activeEquipment!=null) R4TankPreview(
                            TankEvolution.BASIC,activeEquipment,Modifier.fillMaxSize(),settings.tankClass,settings.tankLook,ledger,
                            effectsQuality=settings.effectsQuality,
                        )
                        else WorkshopPreview(settings,ledger,null,Modifier.fillMaxSize())
                    }
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment=if(activeEquipment!=null) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        FitText(if(activeEquipment==null) settings.tankClass.label.uppercase() else "BASIC",23f,c.ink,bold=true)
                        FitText("Level ${AccountProgress.level(xp)} · $xp XP",12f,c.ink2)
                        FitText(best?.let{"Best: ${grouped(it.score)} · Stage ${it.stage}"}?:"No campaign record yet",12f,c.ink2)
                    }
                }
            }
            Column(Modifier.weight(.32f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(7.dp)){
                HomeBattleCard(false,onPlay,Modifier.weight(1f).fillMaxWidth())
                HomeBattleCard(true,onTogether,Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
    }
}

@Composable
private fun HomeBattleCard(coop:Boolean,onPlay:()->Unit,modifier:Modifier){
    val c=Theme.colors
    Column(modifier.depotPanel(if(coop)c.raised else c.surface).padding(7.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        FitText(if(coop)"02 / CO-OP" else "01 / SOLO",10f,c.accent,Modifier.fillMaxWidth(),true)
        Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(.65f)){
                FitText(if(coop)"Play together" else "Campaign",22f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                FitText(if(coop)"Team survival" else "Survive. Evolve. Conquer.",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
            }

        }
        DepotAction(if(coop)"Play Together" else "Play",onPlay,Modifier.fillMaxWidth().height(42.dp),primary=!coop)
    }
}

fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)


@Composable
private fun ArenaRankingsButton(onClick: () -> Unit) {
    val c = Theme.colors
    Box(Modifier.size(42.dp).r4Panel(fill = c.track)
        .clickable(role = Role.Button, onClick = onClick).testTag("home-rankings")
        .semantics { contentDescription = "Global Rankings" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val r = size.minDimension
            val cup = Path().apply {
                moveTo(.28f * r, .18f * r)
                lineTo(.72f * r, .18f * r)
                lineTo(.64f * r, .52f * r)
                lineTo(.50f * r, .63f * r)
                lineTo(.36f * r, .52f * r)
                close()
            }
            val stroke = r * .065f
            drawPath(cup, c.ink, style = Stroke(stroke))
            drawArc(c.ink, 95f, 90f, false, Offset(.11f * r, .24f * r), Size(.34f * r, .26f * r), style = Stroke(stroke))
            drawArc(c.ink, -5f, 90f, false, Offset(.55f * r, .24f * r), Size(.34f * r, .26f * r), style = Stroke(stroke))
            drawLine(c.ink, Offset(.50f * r, .62f * r), Offset(.50f * r, .82f * r), stroke)
            drawLine(c.ink, Offset(.32f * r, .82f * r), Offset(.68f * r, .82f * r), stroke)
        }
    }
}
