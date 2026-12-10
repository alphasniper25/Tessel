package dev.david.tessel.ui.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
    onCards: () -> Unit = {},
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
    onDevToggle: (() -> Unit)? = null,
    onDeveloper: (() -> Unit)? = null,
) {
    AdaptiveMenu {
    val c=Theme.colors
    var news by rememberSaveable{mutableStateOf(false)}
    if(news){
        androidx.activity.compose.BackHandler{news=false}
        Column(Modifier.fillMaxSize().menuBackGesture{news=false}.background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            AccountHeader("News",ledger){news=false}
            Column(Modifier.verticalScroll(rememberScrollState())){ for(entry in releaseNews){
                Column(Modifier.fillMaxWidth().depotPanel().padding(10.dp)){
                    FitText(entry.edition,11f,c.accent,Modifier.fillMaxWidth())
                    FitText(entry.title,19f,c.ink,Modifier.fillMaxWidth(),true)
                    FitText(entry.detail,14f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                }
            }
        }
        }
        return@AdaptiveMenu
    }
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
            DepotWallet(DepotCurrency.GOLD,ledger.gold,Modifier.widthIn(min=65.dp,max=105.dp)){onWallet(DepotCurrency.GOLD)}
            DepotWallet(DepotCurrency.GEMS,ledger.gems,Modifier.widthIn(min=58.dp,max=85.dp)){onWallet(DepotCurrency.GEMS)}
            ProfileButton(playerName,onProfile)
            DepotAction(
                if(onDevToggle==null) "Settings" else if(settings.devUnlocked) "Dev ON" else "Dev OFF",
                onDevToggle ?: onSettings,
                Modifier.widthIn(min=64.dp).height(42.dp).testTag("home-dev-toggle"),
                primary=onDevToggle!=null && settings.devUnlocked,
            )
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            Column(Modifier.weight(.26f).fillMaxHeight().depotPanel().padding(5.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                DepotNav("Progression",DepotGlyph.TREE,onTree,Modifier.weight(1f).fillMaxWidth())
                DepotNav(if(activeEquipment==null) "Rewards" else "Challenges",DepotGlyph.MEDAL,onRewards,Modifier.weight(1f).fillMaxWidth(),dailyReady)
                DepotNav("News",DepotGlyph.CONTRACT,{news=true},Modifier.weight(1f).fillMaxWidth())
                DepotNav("Logbook",DepotGlyph.ARSENAL,onCards,Modifier.weight(1f).fillMaxWidth())
                DepotNav("Shop",DepotGlyph.SHOP,onShop,Modifier.weight(1f).fillMaxWidth())
                if(onArsenal!=null)DepotNav("Equipment",DepotGlyph.TANK,onArsenal,Modifier.weight(1f).fillMaxWidth())
            }
            Column(Modifier.weight(.42f).fillMaxHeight().depotPanel().padding(8.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    FitText(if(activeEquipment==null) "ACTIVE TANK · CUSTOMIZE" else "ACTIVE TANK · GARAGE",
                        12f,c.accent,Modifier.weight(1f),true)
                    if(onDeveloper!=null) DepotAction("Dev tools",onDeveloper,Modifier.width(75.dp).height(38.dp))
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().clickable(onClickLabel="Open Garage",onClick=onGarage)
                        .testTag("home-garage"),
                    verticalArrangement=Arrangement.spacedBy(3.dp),
                ){
                    Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
                        if(activeEquipment!=null) R4TankPreview(
                            TankEvolution.BASIC,activeEquipment,Modifier.fillMaxSize(),settings.tankClass,settings.tankLook,ledger,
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

        }
        DepotAction(if(coop)"Play Together" else "Play",onPlay,Modifier.fillMaxWidth().height(42.dp),primary=!coop)
    }
}

fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

private data class ReleaseNote(val edition:String,val title:String,val detail:String)
private val releaseNews=listOf(
    ReleaseNote("Build 86","Boss practice and drone steering","Enemy health increased by 50%. Overseer, Overlord and Swarm field larger wings. Tap Guard again, then aim to steer a lead drone."),
    ReleaseNote("Build 84","Workshop and wallets","See item names and prices, open new finishes in the Garage and tap a wallet to find its rewards."),
    ReleaseNote("Build 83","Caliber and Impossible","Caliber widens barrel sleeves. Shorter flashes and trails leave the arena visible. Impossible enemies deal less damage and dodge earlier in late stages."),
    ReleaseNote("Build 82","Campaign progression and co-op","Preview your starting tank and stats. Find hosted saves in Play together. Bosses pay Gems, campaign wins earn more Gold and XP, and co-op speeds up progression."),
    ReleaseNote("Build 81","Cosmetic alignment","Hull markings and attachments turn together. Shorter muzzle flashes, projectile trails and brighter hits make shots easier to follow."),
    ReleaseNote("Build 80","First flight","Try a final tank solo or with a crew. Bosses move through three attack phases. Faster starting tanks and training XP shorten the climb."),
    ReleaseNote("Build 79","Deferred tank evolutions","Stay Basic at stage 5 and choose two tiers at stage 15. Pause controls scale in every shape. Impossible enemies fire faster and anticipate shots earlier."),
    ReleaseNote("Build 78","Smarter opponents and escorts","Impossible enemies learn to evade fire as stages advance. Drones lead moving targets and intercept incoming shots. Restart combat progression from Developer Options."),
    ReleaseNote("Build 77","Campaign balance","Easy opens gently. Hard rewards research. On Impossible, late attacks take a share of your hull. Run cards and passive ranks now scale with stage income."),
    ReleaseNote("Build 76","Nearby co-op","Host and tap phones to join, or share a six-digit code. Wi-Fi is optional. Smaller fleet updates keep every drone and tank finish visible."),
    ReleaseNote("Build 75","Manual controls","Choose one mode per tank in the tank tree. Your ability stays ready until you tap it, even after it recharges."),
    ReleaseNote("Build 74","Fleet command","Abilities activate when ready. Each tank has three combat modes. Mothership launches up to 96 drones and can attack while guarding."),
    ReleaseNote("2 Dec 2026 · Build 73","Run passives and battle controls","Each passive branch has two endpoints. Hold a rank to buy faster. Upgrade rarity keeps its strength in the last slots. Customize your battle buttons in Settings."),
    ReleaseNote("2 Dec 2026 · Build 71","Stage 35 discoveries","Stay Basic through stage 35 to reveal three hidden frames. Unlock a tank for Point Defense and reach tank level 9 for its specialist ability. Browse six rotating offers per category and show your loadout in co-op."),
    ReleaseNote("2 Dec 2026 · Build 69","Workshop shelves","Browse four offers per category, with rotating sales and full-hull colors. Set modes in Tank research and use Upgrade all for the selected tank. Tank abilities remain available in combat."),
    ReleaseNote("2 Dec 2026 · Build 68","Tanks and co-op","Tank stats apply as soon as you buy them. Switch Twin or Triplet to alternating fire, or Machine Gun to Streamline. Each tank also has a timed ability. Hosts choose the campaign difficulty. Late bosses gain health and regular waves pause during boss fights."),
    ReleaseNote("2 Dec 2026 · Build 68","Four-hour shop","Four cosmetic offers rotate together. Fit new chassis, muzzle flashes and hardware, then tap Unequip to clear one slot. Coins & Gems includes six pack sizes and a choice of rewarded ads."),
    ReleaseNote("1 Dec 2026 · Build 67","Tank workshop","Tap the passive core to open six branches. Hold a tank upgrade to train faster, up to rank 69. Browse rotating colors, mounted hardware and afterburn trails in the Shop."),
    ReleaseNote("1 Dec 2026 · Build 66","Four tank paths and team revival","Choose a tank branch, earn ranks by playing, or spend Gems. At a co-op wipe, every pilot can earn an ad reward to resume the same stage together."),
    ReleaseNote("1 Dec 2026 · Build 65","Tank levels","See your tank’s XP on every node. Each level earns a free upgrade. Gems can finish the current level or buy ranks directly."),
    ReleaseNote("1 Dec 2026 · Build 64","Tank tech and boss perks","Unlock a tank with its ability included. Buy its stats beside the rings. Rammer returns incoming shots. Point Defense, Pit Stop and Second Look join the boss rewards."),
    ReleaseNote("1 Dec 2026 · Build 63","Tank cores, XP and upgrade rarity","Tap a tank core for its ability. Tap a ring to see the stat and buy the next rank with Gems. Finished campaigns show tank XP. One-rank shop cards gain strength with rarity, and rank bundles fit the space left."),
    ReleaseNote("1 Dec 2026 · Build 62","Run expansions and tank loadouts","Gem layers open coin ranks during a run. Capped shops draw reserve upgrades. Equip purchased tank research in Loadout and see tank XP after each clear."),
    ReleaseNote("1 Dec 2026 · Build 61","In-run upgrade tree","Between stages, the Upgrade Tree shows your tank’s connected rank paths again. Tap a rank to inspect it or Offers to find a purchase."),
    ReleaseNote("1 Dec 2026 · Build 60","Passive tree and tank rings","Expand the passive tree with Gems. Reach tank level 10 and prestige to open more stat ranks while keeping your purchases."),
    ReleaseNote("1 Dec 2026 · Build 59","Tank research and Logbook","Follow a discovered hull to its parent or its next evolution. Open an upgrade in the Logbook to compare its base and level-one effects."),
    ReleaseNote("30 Nov 2026 · Build 58","Campaign objectives","Personal defeats and team bosses count at the shop or on defeat. Open Rewards to see your totals."),
    ReleaseNote("30 Nov 2026 · Build 58","Supply Depot","Browse the four-hour selection or revisit any finish in the catalog. Find your statistics in your player profile.")
)
