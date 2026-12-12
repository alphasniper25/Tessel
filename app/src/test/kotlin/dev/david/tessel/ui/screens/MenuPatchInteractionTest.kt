package dev.david.tessel.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.stats.*
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.theme.TesselTheme
import dev.david.tessel.platform.net.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w914dp-h411dp-land-night-240dpi")
class MenuPatchInteractionTest{
    @get:Rule val ui=createAndroidComposeRule<ComponentActivity>()

    @Test fun soloPresetUpdatesThePreviewAndStartsWithThatEquipment() {
        val item = ArsenalItem(1, ArsenalArchetype.LAMINATE_ARMOR, ArsenalRarity.COMMON, 4)
        val inventory = ArsenalInventory(
            items = mapOf(item.id to item),
            presets = listOf(
                ArsenalPreset("Preset 1", emptyMap()),
                ArsenalPreset("Scout loadout", mapOf(item.slot to item.id)),
                ArsenalPreset("Preset 3", emptyMap()),
            ),
        )
        var started: ArsenalLoadout? = null
        ui.setContent { TesselTheme {
            PlayPanel(emptyList(), Difficulty.NORMAL, 0, {}, { started = it }, {}, {}, inventory = inventory)
        } }
        ui.onNodeWithTag("play-preset-preview").assertIsDisplayed()
        ui.onNodeWithText("Scout loadout").performClick()
        ui.onNodeWithTag("play-preset-preview").assertIsDisplayed()
        ui.onNodeWithText("New Run", ignoreCase = true).performClick()
        ui.runOnIdle { assertEquals(inventory.snapshot(1), started) }
    }

    @Test fun developerTankUnlockIsGatedAndRequiresAnExplicitConfirmation() {
        val calls = java.util.concurrent.atomic.AtomicInteger()
        var settings by mutableStateOf(Settings())
        ui.setContent { TesselTheme {
            DevScreen(settings, "94", false, { settings = it(settings) }, {}, {}, { _, _ -> },
                { _, _ -> }, { _, _, _ -> }, {}, {}, onMaxTanks = { calls.incrementAndGet() },
                playtestProfile = true, onBack = {}, arsenalLedger = Ledger())
        } }
        ui.onNodeWithTag("developer-unlock-tanks").assertDoesNotExist()
        ui.onNodeWithTag("developer-mode-status").performClick()
        val unlock = ui.onNodeWithTag("developer-unlock-tanks")
        ui.onNodeWithText("Account").performClick()
        unlock.assertIsDisplayed()
        assertEquals(0, calls.get())
        unlock.performClick()
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(0, calls.get())
        unlock.performClick()
        ui.onNodeWithTag("confirm-developer-unlock-tanks").performClick()
        ui.waitUntil(5000) {
            ui.onAllNodesWithText("Tank progression saved to the playtest profile.").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(1, calls.get())
    }


    @Test fun progressResetExecutesOnlyAfterConfirmation() {
        val calls = java.util.concurrent.atomic.AtomicInteger()
        ui.setContent { TesselTheme {
            DevScreen(Settings(devUnlocked=true), "78", false, {}, {}, {}, { _, _ -> }, { _, _ -> },
                { _, _, _ -> }, {}, {}, onResetProgress={ calls.incrementAndGet(); true }, onBack={})
        } }
        fun tap(label:String) { ui.onNodeWithText(label).performScrollTo().performClick() }
        ui.onNodeWithText("Account").performClick()
        tap("Reset progression")
        ui.onNodeWithText("Cancel").performClick()
        assertEquals(0, calls.get())
        tap("Reset progression")
        ui.onNodeWithText("Confirm reset").performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText("Progress reset. Start a new run.").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, calls.get())
    }

    @Test fun battleControlsDragScaleAndPersistOnThePhone(){
        val store=dev.david.tessel.platform.store.SettingsStore(ui.activity)
        var saved=false
        ui.setContent { TesselTheme { BattleLayoutEditor(emptyMap(),{layout->store.update { it.copy(battleLayout=layout) };saved=true},{}) } }
        ui.onNodeWithContentDescription("Ability",useUnmergedTree=true).performTouchInput { swipe(center,center+androidx.compose.ui.geometry.Offset(-80f,55f),400) }
        repeat(3){
            ui.onNodeWithContentDescription("Ability",useUnmergedTree=true).performTouchInput { doubleClick() }
            ui.mainClock.advanceTimeBy(400)
        }
        ui.onNodeWithText("Bent pill").assertExists()
        ui.onNodeWithText("0° ↻").performClick()
        ui.onNodeWithText("+").performClick()
        ui.onNodeWithText("110%").assertExists()
        ui.onNodeWithText("Save").performClick()
        assertTrue(saved)
        val id=dev.david.tessel.platform.store.BattleButton.ABILITY
        val position=requireNotNull(dev.david.tessel.platform.store.SettingsStore(ui.activity).settings.value.battleLayout[id])
        assertTrue(position.x<id.default.x && position.y>id.default.y)
        assertTrue(position.scale>1f)
        assertEquals(dev.david.tessel.platform.store.ButtonForm.BENT,position.form)
        assertEquals(1,position.angle)
    }

    @Test fun freshAccountCanTapTheCoreAndUnlockWithoutPlayingTheTutorial(){
        val ledger=Ledger().apply{grantTestCurrency(500,2)}
        var current by mutableStateOf(ledger.copy())
        ui.setContent{TesselTheme{GeneralPassiveTreeScreen(current,{},{},{},{},onCore={
            ledger.unlockPassiveCore().also{current=ledger.copy()}
        })}}
        ui.onNodeWithTag("unified-passive-map").performTouchInput{click(center)}
        ui.onNodeWithText("Unlock core · 2 Gems").assertIsEnabled().performClick()
        ui.onNodeWithText("Six branches open").assertExists()
        assertEquals(0,ledger.gems)
        assertTrue(ledger.buyResearch(1))
        assertTrue(Ledger.read(ledger.write())!!.passiveCoreOwned)
        assertFalse(ledger.unlockPassiveCore())
    }

    @Test fun holdingAPassiveBuysSuccessiveQuotesAndStopsAtTheWalletLimit(){
        val w=dev.david.tessel.core.sim.World(seed=73)
        w.devOpenShop()
        w.adopt(1,17,dev.david.tessel.core.sim.Phase.SHOP,0,1,Difficulty.NORMAL,-1,0f)
        val p=w.players
        p.runLayers[0]=RunLayers(RunLayers.pack{6})
        p.coins[0]=(0 until 5).sumOf{RunLayers.rankPrice(it,w.stage)}
        var layers by mutableStateOf(p.runLayers[0])
        var wallet by mutableIntStateOf(p.coins[0])
        ui.setContent { TesselTheme { SkillTreeScreen(17,SkillGraph.MASK,wallet,true,{action->
            if(w.shop.buySkill(w,0,action)){layers=p.runLayers[0];wallet=p.coins[0]}
        },{},embedded=true,runLayers=layers) } }
        val choices=ui.onNodeWithTag("skill-map").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        ui.runOnIdle{check(choices.first{it.label=="Inspect expanded Bullet speed"}.action())}
        val button=ui.onNodeWithTag("buy-passive-rank")
        button.performTouchInput{click(center)}
        assertEquals(1,layers.sideRank(RunLayers.VELOCITY))
        ui.mainClock.autoAdvance=false
        button.performTouchInput{down(center)}
        ui.mainClock.advanceTimeBy(3000)
        button.performTouchInput{up()}
        ui.mainClock.autoAdvance=true
        button.assertIsNotEnabled()
        assertEquals(0,wallet);assertEquals(5,layers.sideRank(RunLayers.VELOCITY))
        assertEquals(0,layers.rank(GeneralTrack.MOVEMENT))
    }

    @Test fun holdingAcceleratesAndStopsOnRelease(){
        var n=0
        ui.setContent{TesselTheme{SmallButton("Buy",{n++},Modifier.size(100.dp).testTag("hold"),hold=true)}}
        val button=ui.onNodeWithTag("hold")
        button.performTouchInput{click(center)}
        assertEquals(1,n)
        ui.mainClock.autoAdvance=false
        button.performTouchInput{down(center)}
        ui.mainClock.advanceTimeBy(1100)
        val early=n
        ui.mainClock.advanceTimeBy(1100)
        val middle=n
        ui.mainClock.advanceTimeBy(1100)
        val late=n
        button.performTouchInput{up()}
        ui.mainClock.advanceTimeBy(1000)
        assertTrue("No hold purchases: $early",early>1)
        assertTrue("Counts $early, $middle, $late",late-middle>middle-early)
        assertEquals(late,n)
        ui.mainClock.autoAdvance=true
    }

    @Test fun upgradeMapRestoresBothPreviousShopLayouts(){
        val frame=TankEvolution.BASIC
        val id=Upgrades.DAMAGE
        val oldCamera=UpgradeMapSession.StateSaver.restore(listOf(frame.ordinal.toFloat(),2f,17f,-8f,id.toFloat()))!!
        oldCamera.useFrame(frame)
        assertEquals(id,oldCamera.selected)
        assertEquals(dev.david.tessel.core.content.UpgradeMapCamera(2f,17f,-8f),oldCamera.camera)
        val circleMenu=UpgradeMapSession.StateSaver.restore(listOf(frame.ordinal,Upgrades.family(id,frame).ordinal,id))!!
        circleMenu.useFrame(frame)
        assertEquals(id,circleMenu.selected)
        assertEquals(dev.david.tessel.core.content.UpgradeMapCamera(),circleMenu.camera)
        circleMenu.useFrame(TankEvolution.TWIN)
        assertEquals(-1,circleMenu.selected)
    }

    @Test fun gemWalletOpensGemsAndOffersAEarnedRouteWithNoPlayPrices() {
        var rewards=false
        ui.setContent { TesselTheme {
            WorkshopStore(Settings(),Ledger(),null,{},{false},{},initialCurrency=DepotCurrency.GEMS,onRewards={rewards=true})
        } }
        ui.onNodeWithText("Defeat bosses and finish campaigns to earn Gems.").assertIsDisplayed()
        ui.onNodeWithText("Open Rewards").performClick()
        assertTrue(rewards)
        ui.onNodeWithText("Gold").performClick()
        ui.onNodeWithText("Clear stages and defeat bosses to earn Gold.").assertIsDisplayed()
    }

    @Test fun discountedGoldOfferShowsGlyphsBesideBothPrices(){
        val ledger=Ledger().apply{migrateGarage(0)}
        val millis=60000L
        val window=Workshop.window(millis)
        ledger.campaign.acceptWindow(window,Workshop.snapshot(ledger))
        val offer=Workshop.offers(ledger,window).first{
            it.currency==DepotCurrency.GOLD && it.price<Workshop.quote(it.id)!!.price
        }
        val regular=Workshop.quote(offer.id)!!.price
        ui.setContent {TesselTheme{
            WorkshopStore(Settings(),ledger,null,{}, {false},{},clock={millis})
        }}
        ui.onNodeWithText(Workshop.shelf(offer.id).title).performClick()
        ui.onNodeWithTag("store-list").performScrollToKey(offer.id)
        ui.onNodeWithTag("offer-${offer.id}").performClick()
        val glyph=hasTestTag("depot-price-glyph-GOLD")
        val tile=hasAnyAncestor(hasTestTag("offer-${offer.id}"))
        ui.onNode(glyph and tile,useUnmergedTree=true).assertIsDisplayed()
        ui.onNode(hasText("Sale · ${offer.price} Gold") and tile,useUnmergedTree=true).assertExists()
        ui.onNode(glyph and !hasAnyAncestor(hasTestTag("store-list")),useUnmergedTree=true).assertIsDisplayed()
        ui.onNodeWithText("Sale · was $regular Gold").assertExists()
        ui.onNodeWithTag("buy-${offer.id}").assertIsNotEnabled()
    }

    @Test fun purchasesLeaveBothStoreListsAndCanBeEquippedFromGarage(){
        val ledger=Ledger().apply{migrateGarage(0);grantTestCurrency(20000,1000)}
        val millis=60000L
        val window=Workshop.window(millis)
        ledger.campaign.acceptWindow(window,Workshop.snapshot(ledger))
        val stock=Workshop.stock(ledger,window).filterNot{Workshop.owned(ledger,it)}
        val id=stock.first()
        var state by mutableStateOf(ledger.copy())
        var store by mutableStateOf(true)
        var settings by mutableStateOf(Settings())
        ui.setContent {TesselTheme{
            if(store)WorkshopStore(settings,state,null,{}, {q->
                assertEquals(id,q.id);ledger.checkout(q,window).also{check(it);state=ledger.copy()}
            },{store=false},clock={millis})
            else GarageScreen(settings,state,{settings=it(settings)},{},equipFinish={item->
                val finish=Workshop.item(item)!!
                val ix=item-Workshop.FIRST
                assertTrue(ledger.campaign.equip(finish.slot.ordinal,if(ledger.campaign.selected(finish.slot.ordinal)==ix)-1 else ix));state=ledger.copy()
            })
        }}
        ui.onNodeWithTag("offer-$id").performClick()
        ui.onNodeWithTag("buy-$id").assertIsDisplayed().performClick()
        ui.onNodeWithTag("buy-$id").assertDoesNotExist()
        ui.onNodeWithText("Added to Garage").assertIsDisplayed()
        ui.onAllNodesWithText("Buy ·",substring=true).assertCountEquals(0)
        ui.onNodeWithText("Gold & Gems").performClick()
        ui.onNodeWithText("Colors").performClick()
        val catalog=ui.onNodeWithTag("store-list").fetchSemanticsNode().config
        val lookup=catalog[androidx.compose.ui.semantics.SemanticsProperties.IndexForKey]
        assertEquals(-1,lookup(id))
        ui.onNodeWithText("Home").performClick()
        ui.onNodeWithText("Bodywork").performClick()
        ui.onNodeWithTag("equip-$id").assertDoesNotExist()
        ui.onNodeWithText("Colors").performClick()
        ui.onNodeWithTag("garage-grid").performScrollToKey(id)
        ui.onNodeWithTag("equip-$id").performClick()
        ui.onNodeWithTag("equip-$id").assertIsEnabled().performClick()
        assertEquals(TankLook(),settings.tankLook)
        Workshop.item(id)?.let{assertEquals(-1,ledger.campaign.selected(it.slot.ordinal))}
    }

    @Test
    @Config(qualifiers="w740dp-h320dp-land-night-240dpi")
    fun classAbilitiesCanBeInspectedBeforeTheClassIsOwned() {
        val ledger = Ledger()
        ui.setContent { TesselTheme { TankSpecializationScreen(ledger, { false }, { _, _ -> false }, {}) } }
        ui.onNodeWithText("Class training").performClick()
        ui.onNodeWithTag("tank-ability-3").performClick()
        val objective = TankAbilityRoster.get(TankEvolution.BASIC, 3)!!.achievement
        ui.onNodeWithText(objective.requirement(TankEvolution.BASIC)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("unlock-tank-ability").assertDoesNotExist()
        ui.onNodeWithText("Unlock Basic", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers="w740dp-h320dp-land-night-240dpi")
    fun tankTrainingShowsMissionCostsAndEquipsOwnedAbilitiesOnTheCompactScreen() {
        val frame = TankEvolution.BASIC
        val ledger = Ledger().apply {
            grantTestCurrency(0, 1000)
            check(checkoutTank(frame))
            check(buyAbility(frame, 0))
        }
        var state by mutableStateOf(ledger.copy())
        var kits by mutableStateOf(mapOf(frame to TankLoadout(alternate = true)))
        ui.setContent { TesselTheme {
            TankSpecializationScreen(state, { false }, { tank, id ->
                ledger.buyTankResearch(tank, id).also { state = ledger.copy() }
            }, {}, loadouts = kits, onLoadout = { tank, kit -> kits = kits + (tank to kit) },
                onMastery = { tank, id -> ledger.buyMasteryWithGate(tank, id).also { state = ledger.copy() } },
                onBuyAbility = { tank, choice -> ledger.buyAbility(tank, choice).also { state = ledger.copy() } })
        } }
        val before = ledger.gems
        ui.onNodeWithText("Class training").performClick()
        ui.onNodeWithText("Tank mode", substring = true).assertDoesNotExist()
        ui.onNodeWithTag("tank-training-actions").assertIsDisplayed()
        ui.onNodeWithTag("selected-tank-preview").assertIsDisplayed()
        ui.onNodeWithTag("tank-next-stats").assertIsDisplayed().performClick()
        ui.onNodeWithTag("tank-ability-2").assertIsDisplayed().performClick()
        val ability = TankAbilityRoster.get(frame, 2)!!
        ui.onNodeWithText(ability.achievement.requirement(frame)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("0 / ${ability.achievement.target} · ${ability.gems} Gems to unlock early")
            .performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Class levels · +0.00% movement").assertExists()
        ui.onNodeWithTag("unlock-tank-ability").assertIsDisplayed().assertIsEnabled().performClick()
        ui.runOnIdle {
            assertEquals(2, ledger.equippedProfile(kits).choice(frame))
            assertEquals(before - Techniques.unlockGems[2], ledger.gems)
        }
        ui.onNodeWithTag("tank-ability-0").performClick()
        ui.onNodeWithTag("equip-tank-ability").assertTextContains("Equip ability").performClick()
        ui.runOnIdle {
            assertEquals(0, ledger.equippedProfile(kits).choice(frame))
            assertTrue(kits.getValue(frame).alternate)
        }
        ui.onNodeWithTag("equip-tank-ability").assertTextContains("Unequip ability").performClick()
        ui.runOnIdle { assertFalse(kits.getValue(frame).equipped(TankLoadout.ABILITY)) }
        ui.onNodeWithText("Stat ranks").performClick()
        for (path in 0..3) ui.onNodeWithTag("tank-rank-$path").assertIsDisplayed()
        val wallet = ledger.gems
        val price = ledger.masteryPrice(frame, TankMastery.id(frame, ExpansionEffect.POWER, 1))!!
        ui.onNodeWithTag("buy-tank-stat-0").assertIsDisplayed().performClick()
        ui.runOnIdle {
            assertEquals(wallet - price, ledger.gems)
            assertEquals(1, ledger.masteryRank(frame, ExpansionEffect.POWER))
        }
        ui.onNodeWithTag("buy-tank-stat-3").assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(1, TankFitting.rank(frame, ledger.expansions)) }
    }

    @Test fun trainingRetainsTheSearchedFrameAndShowsStatsAndAbilitiesDirectly() {
        val frame = TankEvolution.TRIPLET
        val equipment = ArsenalLoadout.EMPTY
        val ledger = Ledger().apply { buyEverything() }
        var exits = 0
        ui.setContent { TesselTheme {
            TankSpecializationScreen(ledger, { false }, { _, _ -> false }, { exits++ }, equipment = equipment)
        } }
        ui.onNodeWithText("Find class").performClick()
        val searchList = hasTestTag("tank-find-list")
        ui.onNode(searchList).performScrollToNode(hasText(frame.label))
        ui.onNode(hasText(frame.label) and hasAnyAncestor(searchList)).performClick()
        ui.onNodeWithTag("r4-tank-TRIPLET").assertIsSelected()
        ui.onNodeWithText("Class training").performClick()
        ui.onNodeWithTag("r4-tank-graph").assertDoesNotExist()
        ui.onNode(hasTestTag("selected-tank-preview") and hasContentDescription(frame.label)).assertIsDisplayed()
        ui.onNodeWithTag("tank-training-stats").assertIsDisplayed()
        val damage = dev.david.tessel.core.sim.ArsenalFrameStats.forFrame(
            frame, ledger.equippedProfile(emptyMap(), includeGeneralResearch = false), equipment = equipment,
        ).primary.first { it.label == "Bullet damage" }
        ui.onNodeWithText("Bullet damage  ${damage.value}").assertIsDisplayed()
        ui.onNodeWithText(Techniques.of(frame).name).assertIsDisplayed()
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithTag("r4-tank-TRIPLET").assertIsSelected()
        ui.runOnIdle { assertEquals(0, exits) }
    }


    @Test fun eachSpecialHullCanReturnToBasicWithoutChangingProgress(){
        val ledger=Ledger()
        val before=ledger.write()
        var mutations=0
        ui.setContent {TesselTheme{
            TankSpecializationScreen(ledger,{mutations++;false},{_,_->mutations++;false},{},
                onLoadout={_,_->mutations++})
        }}
        for(frame in TankEvolution.entries.filter{it.secret}){
            ui.onNodeWithTag("r4-tank-${frame.name}").performClick().assertIsSelected()
            ui.onNodeWithText("Class training").performClick()
            ui.onNode(hasTestTag("selected-tank-preview") and hasContentDescription(frame.label)).assertIsDisplayed()
            ui.onNodeWithText(Techniques.of(frame).name).assertIsDisplayed()
            ui.onNodeWithText("Classes", substring = false).performClick()
            ui.onNodeWithTag("r4-tank-basic").performClick()
            ui.onNodeWithTag("r4-tank-BASIC").assertIsSelected()
        }
        ui.runOnIdle{
            assertEquals(0,mutations)
            assertArrayEquals(before,ledger.write())
        }
    }

    @Test fun buyingAGemExpansionRevealsItsFirstGoldRankOnTheSameMap(){
        val ledger=Ledger().apply{
            grantTestCurrency(200000,1000)
            record(RunEntry(1L,Difficulty.HARD,50,1000,50,50,500,10,1,-1,false,500,40,0,0,0,8,true))
            repeat(SkillGraph.COUNT){for(node in SkillGraph.nodes)buyResearch(node.id)}
        }
        var state by mutableStateOf(ledger.copy())
        ui.setContent {TesselTheme{
            GeneralPassiveTreeScreen(state,{}, {track->check(ledger.buyLayer(track));state=ledger.copy()},
                {track->check(ledger.buyRepeat(track));state=ledger.copy()},{})
        }}
        ui.onNodeWithText("Damage").performClick()
        val gems=ledger.gems;val cost=ledger.layerPrice(0)
        ui.onNodeWithText("Expand · $cost Gems").performClick()
        ui.onNodeWithText("Damage · Rank 1").assertExists()
        ui.onNodeWithTag("depot-price-glyph-GOLD",useUnmergedTree=true).assertIsDisplayed()
        assertEquals(gems-cost,ledger.gems)
        val gold=ledger.gold;val rankPrice=ledger.repeatPrice(0)
        ui.onNodeWithText("Unlock · $rankPrice Gold").performClick()
        assertEquals(gold-rankPrice,ledger.gold)
        val loaded=Ledger.read(ledger.write())!!
        assertEquals(1,loaded.rank(GeneralTrack.DAMAGE));assertEquals(1,loaded.gates(GeneralTrack.DAMAGE))
    }

    @Test
    @Config(qualifiers="w740dp-h320dp-land-night-240dpi")
    fun setupAndFullRoomKeepPrimaryControlsInView(){
        val game=dev.david.tessel.platform.game.GameSurfaceView(ui.activity)
        val lobby=dev.david.tessel.platform.net.CoopLobby(ui.activity,game)
        val names=(1..7).map{"Player $it"}
        val ready=dev.david.tessel.core.net.LobbyStatus(1,0,List(8){dev.david.tessel.core.net.LobbyChoice(character=if(it==1)CharacterDef.VANGUARD else CharacterDef.STRIKER,ready=true)})
        var state by mutableStateOf<dev.david.tessel.platform.net.LobbyState>(dev.david.tessel.platform.net.LobbyState.Idle)
        ui.setContent{TesselTheme{LobbyScreen(lobby,state,null,dev.david.tessel.platform.store.Settings(),{},serverProbe={it(false,"Offline fixture")})}}
        ui.onNodeWithText("Saved co-op runs (0)").assertIsDisplayed().performClick()
        ui.onNodeWithText("Hosted on this phone",substring=true).assertIsDisplayed()
        ui.onNodeWithText("Lobby").performClick()
        ui.onNodeWithText("CREATE ROOM").assertIsDisplayed()
        ui.onNodeWithText("JOIN ROOM").assertIsDisplayed()
        ui.onNodeWithTag("room-code-field").assertIsDisplayed()
        ui.runOnIdle{state=dev.david.tessel.platform.net.LobbyState.Hosting("ABC234",names,readiness=ready)}
        // The lobby preview stays visible for both the host and a joined player.
        ui.onNodeWithTag("coop-tank-preview").assertIsDisplayed()
        ui.onNodeWithText("Start").assertIsDisplayed().assertIsEnabled()
        ui.onNodeWithText("Not ready").assertIsDisplayed()
        ui.onNodeWithText("Impossible").assertIsDisplayed()
        ui.runOnIdle{state=dev.david.tessel.platform.net.LobbyState.Joined("Host","ABC234",listOf("Host")+names,ready.copy(self=1))}
        ui.onNodeWithTag("coop-tank-preview").assertIsDisplayed()
        ui.onNodeWithText("Not ready").assertIsDisplayed().assertIsEnabled()
        ui.onNodeWithText("Start").assertDoesNotExist()
    }

    @Test fun browseFindsBothPrivacyTypesAndOnlyPrivateSelectionOpensThePinDialog(){
        val roomPublic=ListedRoom("a".repeat(32),"Open room","Mira",false,1,8)
        val roomPrivate=ListedRoom("b".repeat(32),"Stage 41","Grega",true,1,8)
        val attempts=mutableListOf<Pair<String,String>>()
        val fake=object:RoomBrowser{
            override suspend fun browse()=listOf(roomPublic,roomPrivate)
            override suspend fun enter(id:String,code:String):String{
                attempts.add(id to code)
                throw DirectoryFailure(if(id==roomPrivate.id)403 else 404)
            }
        }
        val cm=ui.activity.getSystemService(android.net.ConnectivityManager::class.java)!!
        org.robolectric.Shadows.shadowOf(cm).setActiveNetworkInfo(org.robolectric.shadows.ShadowNetworkInfo.newInstance(
            android.net.NetworkInfo.DetailedState.CONNECTED,android.net.ConnectivityManager.TYPE_WIFI,0,true,true))
        val lobby=CoopLobby(ui.activity,dev.david.tessel.platform.game.GameSurfaceView(ui.activity))
        ui.setContent{TesselTheme{LobbyScreen(lobby,LobbyState.Idle,null,Settings(),{},directory=fake,serverProbe={it(true,"Fixture")})}}
        ui.onNodeWithText("Open room · Mira · 1/8 · Public · Join").assertIsDisplayed().performClick()
        ui.runOnIdle{assertEquals(listOf(roomPublic.id to ""),attempts)}
        ui.onNodeWithTag("lobby-pin").assertDoesNotExist()
        ui.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("lobby-search")),useUnmergedTree=true).performTextInput("gReGa")
        ui.onNodeWithText("Open room · Mira · 1/8 · Public · Join").assertDoesNotExist()
        ui.onNodeWithText("Stage 41 · Grega · 1/8 · Private · Enter code").performClick()
        ui.onNodeWithTag("lobby-pin").performTextInput("001234")
        ui.onNodeWithText("Incorrect code. Try again.").assertIsDisplayed()
        ui.runOnIdle{assertEquals(roomPrivate.id to "001234",attempts.last())}
    }

    @Test fun nearbyPrefersTapAndOnlyShowsTheFallbackCodeOnRequest(){
        val lobby=CoopLobby(ui.activity,dev.david.tessel.platform.game.GameSurfaceView(ui.activity))
        val room=FoundGame("phone","Mira","abc123456789","Fleet")
        var state by mutableStateOf<LobbyState>(LobbyState.Searching(listOf(room)))
        ui.setContent {TesselTheme{LobbyScreen(lobby,state,null,Settings(),{})}}
        ui.onNodeWithText("Public").assertDoesNotExist()
        ui.onNodeWithText("Private").assertDoesNotExist()
        ui.onNodeWithText("Join with code").performClick()
        ui.onNodeWithText("Fleet · Mira · Enter code").performClick()
        ui.onNodeWithTag("lobby-pin").assertExists()
        ui.runOnIdle{state=LobbyState.Hosting(room.code,emptyList(),accessPin="004176")}
        ui.onNodeWithText("004176").assertDoesNotExist()
        ui.onNodeWithText("Show join code").performClick()
        ui.onNodeWithText("004176").assertIsDisplayed()
    }

    @Test fun fleetCombatOffersThreeOrdersAndItsEquippedAbility(){
        var taps=0
        val world=dev.david.tessel.core.sim.World(seed=86)
        val frame=TankEvolution.MOTHERSHIP
        world.devSetFrame(frame)
        var order by mutableStateOf(0)
        ui.setContent { TesselTheme {
            BattleControls(emptyMap(),frame,
                dev.david.tessel.platform.game.GameSurfaceView.TechniqueView(rank=1,droneCommand=order),
                true,{},{taps++},{ button ->
                    check(world.commandDrones(0,button,frame.ordinal))
                    order=world.players.expansionProfiles[0].droneCommand(frame)
                })
        } }
        ui.onAllNodes(hasClickAction()).assertCountEquals(5)
        for(label in listOf("Attack","Guard","Focus"))ui.onNodeWithContentDescription(label).assertIsDisplayed()
        ui.onNodeWithContentDescription("Guard").performClick()
        ui.onNodeWithContentDescription("Guard").performClick()
        ui.onNodeWithContentDescription("Lead").assertIsDisplayed().performClick()
        ui.onNodeWithContentDescription("Guard").assertIsDisplayed()
        ui.onNodeWithContentDescription("Pause").assertIsDisplayed()
        ui.onNodeWithContentDescription(Techniques.of(TankEvolution.MOTHERSHIP).name).performTouchInput{click()}
        assertEquals(1,taps)
    }

    @Test fun aimButtonHasACompactTouchTargetAndRespectsCooldown(){
        var cooldown by mutableIntStateOf(0)
        var count=0
        ui.setContent{TesselTheme{Box(Modifier.size(300.dp).testTag("field")){
            TechniqueControl(TankEvolution.BASIC,0,cooldown){count++;cooldown=4}
        }}}
        val node=ui.onNodeWithContentDescription(Techniques.of(TankEvolution.BASIC).name)
        val bounds=node.getUnclippedBoundsInRoot()
        assertEquals(48f,(bounds.right-bounds.left).value,.5f);assertEquals(48f,(bounds.bottom-bounds.top).value,.5f)
        node.performClick();ui.onNodeWithText("4s").assertIsNotEnabled()
        assertEquals(1,count)
        ui.runOnIdle{cooldown=0}
        node.assertIsEnabled()
        assertEquals(1,count)
        node.performTouchInput{click()}
        assertEquals(2,count)
    }
}
