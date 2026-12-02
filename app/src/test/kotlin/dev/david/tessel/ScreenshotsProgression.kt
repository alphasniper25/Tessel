package dev.david.tessel

import android.graphics.Bitmap
import dev.david.tessel.core.content.Workshop
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.*
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.platform.game.*
import dev.david.tessel.ui.screens.*
import dev.david.tessel.ui.components.Sheet
import dev.david.tessel.ui.theme.TesselTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35],qualifiers="w914dp-h411dp-land-night-420dpi")
class ScreenshotsProgression{
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val out=File(System.getProperty("shots.dir")?:"docs","progression").apply{mkdirs()}
    private fun inspectTankType(label:String){
        val actions=compose.onNodeWithTag("tank-specialization-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle{check(actions.first{it.label=="Inspect $label"}.action())}
        compose.waitForIdle()
    }
    private fun capture(name:String){
        compose.mainClock.advanceTimeBy(1500);compose.waitForIdle()
        File(out,"$name.png").outputStream().use{compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun build74BattleLayout(){
        compose.setContent{TesselTheme{BattleLayoutEditor(mapOf(
            dev.david.tessel.platform.store.BattleButton.ABILITY to dev.david.tessel.platform.store.ButtonPlacement(.75f,.76f,1.35f,dev.david.tessel.platform.store.ButtonForm.BENT,5),
            dev.david.tessel.platform.store.BattleButton.TANK to dev.david.tessel.platform.store.ButtonPlacement(.18f,.61f,1.2f,dev.david.tessel.platform.store.ButtonForm.PILL),
            dev.david.tessel.platform.store.BattleButton.DRONES to dev.david.tessel.platform.store.ButtonPlacement(.80f,.44f,1.1f,dev.david.tessel.platform.store.ButtonForm.RECTANGLE)
        ),{},{})}}
        capture("build74-battle-layout")
    }
    @Test fun build73BattleLayout(){
        compose.setContent{TesselTheme{BattleLayoutEditor(emptyMap(),{},{})}}
        capture("build73-battle-layout")
    }
    @Test fun build73CurrencyShelf(){
        val ledger=dev.david.tessel.core.stats.Ledger()
        compose.setContent{TesselTheme{WorkshopStore(dev.david.tessel.platform.store.Settings(),ledger,null,{},{},{},
            adState=dev.david.tessel.platform.ads.AdState.READY)}}
        compose.onNodeWithText("Coins & Gems").performClick()
        compose.onNodeWithText("50 coins").assertExists()
        capture("build73-currency")
    }
    @Test fun build73RunBranches(){
        val layers=RunLayers(RunLayers.pack{6})
        compose.setContent{TesselTheme{SkillTreeScreen(41,SkillGraph.MASK,500,true,{},{},embedded=true,runLayers=layers)}}
        val entry=compose.onNodeWithTag("skill-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        check(entry.any{it.label=="Inspect expanded Bullet speed"})
        capture("build73-passives")
    }
    private fun sample(frame:TankEvolution,stage:Int=27,firstCard:Int=CardCode.pack(Upgrades.DAMAGE,CardRarity.LEGENDARY)):ShopView{
        val w=World(seed=42);w.skipTo(stage);w.devSetFrame(frame);w.players.coins[0]=if(stage==1)55 else 750
        w.players.missionMask[0]=UpgradeOffers.LEGACY_MASK;if(stage>1){w.devSetUpgrade(Upgrades.DAMAGE,4);w.devSetUpgrade(Upgrades.MAX_HEALTH,2)}
        w.devOpenShop();w.shop.devReward(w,DevReward.NONE)
        val specialized=when{frame.drones->Upgrades.DRONE_POWER;frame.melee->Upgrades.SHIELD_RECHARGE;frame.precisionCrit->Upgrades.CRITICAL_CHANCE;frame.heavyCannon->Upgrades.CANNON_CYCLE;else->Upgrades.CALIBER}
        w.shop.devStock(w,listOf(firstCard,CardCode.pack(specialized,CardRarity.RARE),CardCode.pack(Upgrades.REGEN,CardRarity.COMMON)))
        val p=w.players;val s=w.shop
        val offers=(0 until SHOP_SLOTS).map{slot->
            val id=s.item(0,slot)
            if(id<0)ShopOffer(slot,"Empty","",0,0,0,true,false,empty=true)
            else ShopOffer(slot,Upgrades.cardName(id,frame),Upgrades.offerBlurb(id,s.levelsBought(w,0,slot),frame,s.rarity(0,slot)),p.levels[0][id],Upgrades.runCap(id),s.price(w,0,slot),s.maxed(w,0,slot),s.canBuy(w,0,slot),levels=s.levelsBought(w,0,slot),rarity=s.rarity(0,slot),locked=s.locked(0,slot),upgradeId=id)
        }
        return ShopView(w.stage,p.coins[0],p.hp[0],p.maxHp[0],offers,s.healPrice(w,0),s.healsLeft(0),s.canHeal(w,0),s.rerollPrice(w,0),s.canReroll(w,0),frame=frame,ability=s.abilityData(w,0))
    }
    @Test fun inspectorShowsSingleRankQualityAndItsActualDamage(){
        val view=sample(TankEvolution.BASIC,43,CardCode.pack(Upgrades.CORE_BREAKER,CardRarity.LEGENDARY))
        compose.setContent{TesselTheme{UpgradeWorkspace(view,false,{}, {}, {}, {},{}, {_,_->}, {}, {})}}
        val actions=compose.onNodeWithTag("upgrade-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle{check(actions.first{it.label=="Inspect Core Breaker"}.action())}
        compose.onNodeWithText("Legendary · 250% strength").assertIsDisplayed()
        compose.onNodeWithText("+80% bullet damage").assertExists()
        compose.onNodeWithText("Rank 0 → 1 / 1").assertExists()
        capture("single-rank-strength")
    }

    @Test fun permanentGemSectorPreviews(){
        val ledger=dev.david.tessel.core.stats.Ledger()
        repeat(20){ledger.record(dev.david.tessel.core.stats.RunEntry(1L,Difficulty.IMPOSSIBLE,50,1500,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))}
        listOf(0,1,3,6,8).forEach{check(ledger.buyResearch(it))}
        var state by mutableStateOf(ledger.copy())
        compose.setContent{TesselTheme{UnifiedPassiveTreeScreen(state,{id->if(ledger.buyResearch(id))state=ledger.copy()},{id->if(ledger.buyExpansion(id))state=ledger.copy()}, {})}}
        compose.onNodeWithTag("unified-passive-map").assertExists()
        capture("11-unified-gold-core")
        compose.onNodeWithText("Fit all").performClick();capture("12-unified-entire-map")
        compose.runOnIdle {
            val root=PassiveExpansion.node(PassiveExpansion.root(0))!!
            val actions=compose.onNodeWithTag("unified-passive-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
            check(actions.first{it.label=="Inspect ${root.name}"}.action())
        }
        compose.onNodeWithTag("unified-passive-inspector").assertExists()
        compose.onNodeWithText("Unlock · "+PassiveExpansion.node(PassiveExpansion.root(0))!!.price).performClick()
        check(ledger.expansions.contains(PassiveExpansion.root(0)))
        capture("13-unified-gem-expansion")
        val root=PassiveExpansion.root(0)
        compose.runOnIdle{check(ledger.buyExpansion(PassiveExpansion.children(root).first().id));state=ledger.copy()}
        compose.onNodeWithText("×").performClick()
        compose.onNodeWithText("Fit all").performClick();capture("14-unified-generated-branches")
    }
    @Test fun generalLayerAndLogbookPreviews(){
        val ledger=dev.david.tessel.core.stats.Ledger()
        repeat(30){ledger.record(dev.david.tessel.core.stats.RunEntry(1L,Difficulty.IMPOSSIBLE,50,1500,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))}
        listOf(45,46,48,51,53).forEach{check(ledger.buyResearch(it))}
        val track=GeneralTrack.DAMAGE
        check(ledger.buyLayer(track))
        repeat(3){check(ledger.buyRepeat(track))}
        val tally=dev.david.tessel.core.stats.Tally()
        tally.discover(TankEvolution.TWIN,IntArray(Upgrades.count).also{it[Upgrades.DAMAGE]=2},1)
        tally.see(Bestiary.FANNER,9);ledger.merge(tally)
        var state by mutableStateOf(ledger.copy())
        var screen by mutableIntStateOf(0)
        compose.setContent{TesselTheme{
            if(screen==0)GeneralPassiveTreeScreen(state,{id->if(ledger.buyResearch(id))state=ledger.copy()},{t->if(ledger.buyLayer(t))state=ledger.copy()},{t->if(ledger.buyRepeat(t))state=ledger.copy()},{screen=1})
            else LogbookScreen(state,onBack={screen=0})
        }}
        capture("30-general-passive-core")
        compose.onNodeWithText("Gem expansion").performClick();capture("31-general-passive-layer")
        compose.onNodeWithText("Damage").performClick();capture("32-damage-frontier")
        compose.onNodeWithText("Home").performClick();capture("33-discovery-logbook")
        compose.onNodeWithTag("logbook-tank-"+TankEvolution.BASIC.ordinal).performClick()
        compose.onNodeWithText("Tank research · Gems").assertDoesNotExist()
        compose.onNodeWithTag("tank-diagram").assertIsDisplayed()
        compose.onNodeWithTag("combat-preview").assertIsDisplayed()
        capture("34-landscape-tank-logbook")
        compose.onNodeWithText("Logbook").performClick()
        compose.onNodeWithText("Enemies").performClick();capture("35-enemy-logbook")
        compose.onNodeWithTag("logbook-enemy-"+Bestiary.FANNER).performClick();capture("36-enemy-attack-preview")
    }
    @Test fun sevenGateAndSeparateTankTreePreviews(){
        val l=dev.david.tessel.core.stats.Ledger()
        l.record(dev.david.tessel.core.stats.RunEntry(1L,Difficulty.IMPOSSIBLE,50,1500,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))
        l.grantTestCurrency(1_000_000,100_000)
        for(sector in SkillSector.entries)for(i in listOf(0,1,3,6,8))check(l.buyResearch(sector.ordinal*9+i))
        val tally=dev.david.tessel.core.stats.Tally()
        tally.discover(TankEvolution.TWIN);l.merge(tally)
        var state by mutableStateOf(l.copy())
        var tanks by mutableStateOf(false)
        compose.setContent{TesselTheme{
            if(tanks)HistoricalTankScreen(state,{frame->l.unlockTank(frame).also{state=l.copy()}},{frame,id->l.buyTankResearch(frame,id).also{state=l.copy()}},{tanks=false},onCore={l.buyTankCore().also{state=l.copy()}})
            else GeneralPassiveTreeScreen(state,{id->if(l.buyResearch(id))state=l.copy()},{track->if(l.buyLayer(track))state=l.copy()},{track->if(l.buyRepeat(track))state=l.copy()},{},onTanks={tanks=true})
        }}
        compose.onNodeWithText("Gem expansion").performClick();capture("42-all-major-gem-gates")
        compose.runOnIdle{check(l.buyLayer(GeneralTrack.FORTUNE));repeat(3){check(l.buyRepeat(GeneralTrack.FORTUNE))};state=l.copy()}
        compose.onNodeWithText("Fortune").performClick()
        capture("43-fortune-repeat-branch")
        compose.onNodeWithText("Tanks").performClick()
        compose.onNodeWithTag("tank-specialization-map").assertIsDisplayed()
        capture("47-locked-research-core");inspectTankType("Tank Research Core");compose.onNodeWithText("Unlock core · "+dev.david.tessel.core.balance.GameBalance.Organic.coreGems).performClick();compose.onNodeWithText("Fit all").performClick()
        inspectTankType("Basic")
        capture("44-tank-research-locked")
        compose.onNodeWithText("Unlock tank · "+l.tankRootPrice(TankEvolution.BASIC)).performClick()
        compose.runOnIdle{check(TankSpecializationMap.rootId(TankEvolution.BASIC) in l.expansions)}
        capture("45-tank-unlocked-starter-choices")
        compose.runOnIdle{
            check(l.buyTankResearch(TankEvolution.BASIC,TankSpecializationMap.visibleChildren(TankEvolution.BASIC,TankSpecializationMap.rootId(TankEvolution.BASIC),l.expansions).first()))
            state=l.copy()
        }
        capture("46-tank-progressive-reveal")
        compose.onNodeWithText("Fit all").performClick()
        inspectTankType("Twin")
        compose.onNodeWithText("Twin").assertExists()
        compose.onNodeWithText("Unlock tank · "+l.tankRootPrice(TankEvolution.TWIN)).performClick()
        capture("48-twin-independent-research")
        compose.onNodeWithText("Tank ›").performClick()
        compose.onNodeWithText("Machine Gun").assertExists()
        compose.onNodeWithText("Unlock tank · "+l.tankRootPrice(TankEvolution.MACHINE)).performClick()
        capture("49-machine-gun-independent-research")
        compose.onNodeWithText("Fit all").performClick()
        val exposed=compose.onNodeWithTag("tank-specialization-map").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        check(exposed.none{it.label.contains("Prism")||it.label.contains("Dreadnought")||it.label.contains("Tempest")})
        capture("52-secret-tank-research")
        compose.onNodeWithText("‹ Passives").performClick()
        compose.onNodeWithTag("unified-passive-map").assertIsDisplayed()
    }
    @Test fun abilityMasteryPreviews(){
        val l=dev.david.tessel.core.stats.Ledger()
        l.setTestWallet(true,true)
        val frame=TankEvolution.BASIC
        l.prepareAncestors(frame);check(l.unlockTank(frame))
        val gate=TankMastery.id(frame,ExpansionEffect.POWER,1,true)
        check(l.buyTankResearch(frame,gate))
        repeat(8){check(l.buyTankResearch(frame,TankMastery.id(frame,ExpansionEffect.POWER,it+1)))}
        for(rank in 2..24)check(l.buyTankResearch(frame,Techniques.rankId(frame,rank)))
        val tally=dev.david.tessel.core.stats.Tally()
        tally.discover(TankEvolution.OVERSEER);l.merge(tally)
        l.prepareAncestors(TankEvolution.OVERSEER);check(l.unlockTank(TankEvolution.OVERSEER))
        check(l.expansionProfile.techniqueRank(TankEvolution.OVERSEER)==1)
        var state by mutableStateOf(l.copy())
        compose.setContent{TesselTheme{
            HistoricalTankScreen(state,{f->l.unlockTank(f).also{state=l.copy()}},{f,id->l.buyTankResearch(f,id).also{state=l.copy()}},{})
        }}
        inspectTankType("Basic")
        capture("50-mastery-and-ability-map")
        compose.onNodeWithText("Next").performClick()
        capture("53-deep-ability-frontier")
        compose.onNodeWithText("Fit all").performClick();capture("51-tank-mastery-overview")
        inspectTankType("Overseer")
        compose.onNodeWithText("Legacy & licenses").performClick()
        capture("54-legacy-drone-commands")
    }
    @Test fun techniqueNativePreviews(){
        val ledger=dev.david.tessel.core.stats.Ledger()
        repeat(20){ledger.record(dev.david.tessel.core.stats.RunEntry(1L,Difficulty.IMPOSSIBLE,50,1500,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))}
        listOf(0,1,3,6,8).forEach{check(ledger.buyResearch(it))};check(ledger.buyExpansion(PassiveExpansion.root(0)))
        val ram=TankEvolution.RAMMER
        check(ledger.buyExpansion(PassiveExpansion.root(PassiveExpansion.familyId(ram))))
        ledger.prepareAncestors(ram);check(ledger.unlockTank(ram))
        check(ledger.buyExpansion(PassiveExpansion.root(Techniques.droneSector)))
        var sector by mutableStateOf(PassiveExpansion.frameId(ram))
        var state by mutableStateOf(ledger.copy())
        compose.setContent{TesselTheme{TechniquePanel(state,sector,{id->if(ledger.buyTankResearch(ram,id))state=ledger.copy()}, {})}}
        capture("15-rammer-active-skill")
        compose.onNodeWithText("Unlock · 5").performClick();capture("16-rammer-active-skill-owned")
        compose.runOnIdle{sector=Techniques.droneSector};capture("17-drone-modes")
    }
    @Test fun homeAndDepotNativePreviews(){
        val ledger=dev.david.tessel.core.stats.Ledger()
        repeat(5){ledger.record(dev.david.tessel.core.stats.RunEntry(1L,Difficulty.IMPOSSIBLE,50,1500,100,100,1000,10,1,-1,false,1000,100,0,0,0,5,true))}
        ledger.migrateGarage(GarageCatalog.defaultMask)
        var screen by mutableIntStateOf(0)
        var state by mutableStateOf(ledger.copy())
        val settings=dev.david.tessel.platform.store.Settings()
        compose.setContent{TesselTheme{
            when(screen){
                0->HomeScreen(settings,state,{}, {}, {}, {},onShop={screen=1},onRewards={screen=2},dailyReady=true)
                1->WorkshopStore(settings,state,null,{ms->if(ledger.campaign.acceptWindow(Workshop.window(ms),Workshop.snapshot(ledger)))state=ledger.copy()},{q->if(ledger.checkout(q,Workshop.window(System.currentTimeMillis())))state=ledger.copy()},{screen=0})
                else->RewardsScreen(state,100L,0,{if(ledger.claimDaily(100L))state=ledger.copy()},{_,_,_->},{screen=0})
            }
        }}
        compose.onNodeWithTag("h11-home").assertExists();capture("18-h11-home")
        compose.onNodeWithText("Shop").performClick();compose.onNodeWithText("Colors").assertExists();capture("19-s13-featured")
        compose.onNodeWithText("Owned").assertDoesNotExist()
        compose.onNodeWithText("Effects").performClick();capture("21-featured-cosmetics")
        compose.onNodeWithText("Coins & Gems").performClick();capture("22-workshop-catalog")
        compose.runOnIdle{screen=2};capture("25-daily-supply")
        compose.onNodeWithText("CLAIM FREE REWARD").performClick();compose.onNodeWithText("NEXT REWARD TOMORROW").assertExists()
    }
    @Test fun equippedAbilitiesAndMuzzleShelf(){
        val ledger=dev.david.tessel.core.stats.Ledger().apply{grantTestCurrency(2000,10000);checkoutTank(TankEvolution.BASIC)}
        val now=1000L
        ledger.campaign.acceptWindow(Workshop.window(now),Workshop.snapshot(ledger))
        var tab by mutableIntStateOf(0)
        compose.setContent{TesselTheme{
            if(tab==0)TankSpecializationScreen(ledger,{false},{_,_->false},{},onLoadout={_,_->})
            else WorkshopStore(dev.david.tessel.platform.store.Settings(),ledger,null,{}, {false},{},clock={now})
        }}
        compose.onNodeWithContentDescription("Inspect Basic").performClick()
        compose.onNodeWithText("Level 4").assertIsDisplayed()
        capture("build70-core-abilities")
        compose.runOnIdle{tab=1}
        compose.onNodeWithText("Muzzles").performClick()
        compose.onNodeWithTag("shop-preview").assertIsDisplayed()
        capture("build70-muzzle-shelf")
    }

    @Test fun unifiedMultiplayerHubPreviews(){
        val game=GameSurfaceView(compose.activity)
        val lobby=dev.david.tessel.platform.net.CoopLobby(compose.activity,game)
        var settings by mutableStateOf(dev.david.tessel.platform.store.Settings())
        compose.setContent{TesselTheme{
            LobbyScreen(lobby,dev.david.tessel.platform.net.LobbyState.Idle,null,settings,{},onChange={change->settings=change(settings)},serverProbe={it(false,"Test server unavailable")})
        }}
        compose.onNodeWithTag("unified-multiplayer-hub").assertExists()
        compose.onNodeWithText("Play nearby").performClick()
        capture("26-unified-local-hub")
        compose.onNodeWithText("Connection settings").performClick()
        compose.onNodeWithText("Bluetooth").performClick()
        compose.runOnIdle{check(!settings.nearbyBluetooth)}
        compose.onNodeWithText("Done").performClick()
        capture("27-local-disabled")
        compose.onNodeWithText("Server play").performClick()
        compose.onNodeWithText("Search lobbies").assertExists()
        compose.onNodeWithTag("room-code-field").assertIsDisplayed().performTextInput("ABC234")
        compose.onNodeWithTag("room-code-field").assertTextContains("ABC234")
        val create=compose.onNodeWithText("CREATE ROOM")
        if(dev.david.tessel.platform.net.Readiness.internet(compose.activity).canAttempt)create.assertIsEnabled() else create.assertIsNotEnabled()
        capture("28-unified-server-hub")
    }
    @Test fun uprightEvolutionChoices(){
        var choiceFrame by mutableStateOf(TankEvolution.BASIC)
        var stage by mutableStateOf(5)
        var picked by mutableIntStateOf(-1)
        compose.setContent{
            TesselTheme{
                val shop=remember(choiceFrame,stage){
                    val offers=TankEvolution.options(choiceFrame,stage).mapIndexed{slot,f->
                        PerkOffer(slot,f.label,f.detail,f,id=TankEvolution.REWARD_BASE+f.ordinal)
                    }+listOf(PerkOffer(4,"Stay Basic","Keep your current frame.",id=TankEvolution.STAY_BASIC))
                    ShopView(stage,97,14,15,emptyList(),8,2,false,12,true,coop=true,
                        teamSize=2,perkOffers=offers,frame=choiceFrame)
                }
                UpgradeWorkspace(shop,false,{},{},{},{},{picked=it},{_,_->},{},{})
            }
        }
        compose.onNodeWithText("Choose your tank evolution").assertExists()
        compose.onNodeWithTag("evolution-preview-"+TankEvolution.TWIN.ordinal).assertIsDisplayed()
        compose.onNodeWithTag("evolution-preview-"+TankEvolution.MACHINE.ordinal).assertIsDisplayed()
        compose.onNodeWithTag("evolution-preview-"+TankEvolution.SNIPER.ordinal).assertIsDisplayed()
        compose.onNodeWithTag("evolution-preview-"+TankEvolution.RAMMER.ordinal).assertIsDisplayed()
        capture("37-evolution-stage5-upright")
        compose.onAllNodesWithText("Evolve")[0].performClick()
        compose.runOnIdle{check(picked==0);choiceFrame=TankEvolution.TRIPLET;stage=25}
        capture("38-evolution-parallel-and-fan")
        compose.runOnIdle{choiceFrame=TankEvolution.OVERSEER;stage=25}
        capture("39-evolution-drone-choices")
        compose.runOnIdle{choiceFrame=TankEvolution.DESTROYER;stage=25}
        capture("40-evolution-heavy-cannons")
        compose.runOnIdle{choiceFrame=TankEvolution.BASIC;stage=40}
        capture("41-evolution-late-choices")
    }
    @Test fun progressionViews(){
        var frame by mutableStateOf(TankEvolution.BASIC)
        var stage by mutableStateOf(1)
        var home by mutableStateOf(false)
        compose.setContent{
            TesselTheme{
                Box(Modifier.fillMaxSize()){
                    if(home)SkillTreeScreen(23,SkillGraph.bit(0) or SkillGraph.bit(9),120,true,{}, {},permanent=true)
                    else{
                        val shop=remember(frame,stage){sample(frame,stage)}
                        UpgradeWorkspace(shop,false,{}, {}, {}, {},{}, {_,_->}, {}, {})
                    }
                }
            }
        }
        capture("00-basic-upgrade-tree")
        compose.runOnIdle{stage=27;frame=TankEvolution.DREADNOUGHT};capture("01-drone-upgrade-tree")
        compose.runOnIdle{frame=TankEvolution.RAMMER};capture("02-rammer-upgrade-map")
        compose.runOnIdle{frame=TankEvolution.RANGER};capture("03-sniper-upgrade-map")
        compose.runOnIdle{frame=TankEvolution.ANNIHILATOR};capture("04-cannon-upgrade-map")
        compose.onNodeWithText("Stats").performClick();capture("05-live-stats")
        compose.onNodeWithText("Passives").performClick();capture("06-passives-original")
        compose.onNodeWithText("Upgrade Tree").performClick();capture("07-upgrade-map-fit")
        val fixture=sample(TankEvolution.ANNIHILATOR)
        val graph=UpgradeNetwork.create(fixture.frame,fixture.ability!!.caps,fixture.offers.map{it.upgradeId}.toSet())
        val target=graph.lanes.first{it.id==Upgrades.DAMAGE}.nodes[fixture.ability.ranks[Upgrades.DAMAGE]]
        compose.onNodeWithTag("upgrade-map").performTouchInput{
            val cam=UpgradeMapCamera()
            click(Offset(cam.sx(target.x,width.toFloat(),height.toFloat(),graph),cam.sy(target.y,width.toFloat(),height.toFloat(),graph)))
        }
        compose.onNodeWithTag("upgrade-inspector").assertExists()
        capture("08-upgrade-inspector")
        compose.onNodeWithText("×").performClick()
        compose.onNodeWithTag("upgrade-overview").assertDoesNotExist()
        compose.onNodeWithText("+").performClick();compose.onNodeWithText("+").performClick()
        compose.onNodeWithTag("upgrade-map").performTouchInput{
            swipe(Offset(width*.5f,height*.5f),Offset(width*.58f,height*.38f),400)
        }
        compose.onNodeWithTag("upgrade-overview").assertDoesNotExist()
        capture("09-zoom-and-pan-no-overview")
        compose.onNodeWithText("Fit").performClick()
        compose.onNodeWithTag("upgrade-map").performTouchInput{
            val cam=UpgradeMapCamera()
            click(Offset(cam.sx(target.x,width.toFloat(),height.toFloat(),graph),cam.sy(target.y,width.toFloat(),height.toFloat(),graph)))
        }
        compose.onNodeWithTag("upgrade-inspector").assertExists()
        compose.onNodeWithText("Offers").performClick();compose.onNodeWithTag("upgrade-inspector").assertExists()
        compose.onNodeWithTag("upgrade-overview").assertDoesNotExist()
        capture("29-fit-with-offer")
        compose.onNodeWithText("×").performClick()
        compose.runOnIdle{home=true};capture("10-permanent-skill-tree")
    }
}
