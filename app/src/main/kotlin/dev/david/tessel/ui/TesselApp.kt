package dev.david.tessel.ui
import dev.david.tessel.ui.screens.menuBackGesture

import dev.david.tessel.platform.ads.requestRewarded
import androidx.activity.compose.BackHandler
import dev.david.tessel.ui.screens.LogbookScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import dev.david.tessel.platform.game.GameSurfaceView
import dev.david.tessel.platform.game.Mode
import dev.david.tessel.platform.game.Role
import dev.david.tessel.platform.game.RunSummary
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.net.CoopLobby
import dev.david.tessel.platform.net.LobbyState
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.Dev
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.platform.store.MAX_BREAK_MINUTES
import dev.david.tessel.platform.store.SettingsStore
import dev.david.tessel.platform.store.SoloSaves
import dev.david.tessel.platform.update.Updater
import dev.david.tessel.ui.screens.UpdateDialog
import dev.david.tessel.ui.components.PauseButton
import dev.david.tessel.ui.components.PrimaryButton
import dev.david.tessel.ui.components.SecondaryButton
import dev.david.tessel.ui.components.Sheet
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.screens.BreakPanel
import dev.david.tessel.ui.screens.MinutesPanel
import dev.david.tessel.ui.screens.DevEnemiesScreen
import dev.david.tessel.ui.screens.DevScreen
import dev.david.tessel.ui.screens.HomeScreen
import dev.david.tessel.ui.screens.R4ChallengesScreen
import dev.david.tessel.ui.screens.R4EquipmentScreen
import dev.david.tessel.ui.screens.R4FusionScreen
import dev.david.tessel.ui.screens.R4GarageScreen
import dev.david.tessel.ui.screens.R4ShopScreen
import dev.david.tessel.ui.screens.R4ShopTab
import dev.david.tessel.ui.screens.LobbyScreen
import dev.david.tessel.ui.screens.NoticeCard
import dev.david.tessel.ui.screens.PausePanel
import dev.david.tessel.ui.screens.PlayPanel
import dev.david.tessel.ui.screens.RunOverCard
import dev.david.tessel.ui.screens.SettingsScreen
import dev.david.tessel.ui.screens.rememberUpgradeMapSession
import dev.david.tessel.ui.screens.StatsScreen
import dev.david.tessel.ui.screens.TutorialCard
import kotlinx.coroutines.delay
import dev.david.tessel.ui.theme.Space
import dev.david.tessel.ui.theme.Springs
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type

/**
 * Everything drawn over the game: home, lobby, settings, pause, shop and the
 * end card. The game view sits underneath and gets every touch these leave alone.
 */
@Composable
internal fun TesselApp(
    game: GameSurfaceView,
    lobby: CoopLobby,
    store: SettingsStore,
    ledgerStore: LedgerStore,
    soloSaves: SoloSaves,
    updater: Updater,
    onStart: (() -> Unit)?,
    payShop:dev.david.tessel.platform.billing.PlayShop?=null,
    playtestProfile:Boolean=false,switchProfile:(()->Unit)?=null,
    arsenal: ArsenalStore? = null,
) {
    val c = Theme.colors
    val settings by store.settings.collectAsState()
    val ledger by ledgerStore.state.collectAsState()
    val savedRuns by soloSaves.saves.collectAsState()
    val ads=remember(game){(game.context as? android.app.Activity)?.let{dev.david.tessel.platform.ads.continueAds(it)} ?: dev.david.tessel.platform.ads.DisabledContinueAds()}
    val mode by game.mode.collectAsState(context=kotlinx.coroutines.Dispatchers.Main.immediate)
    val battleFrame by game.battleFrame.collectAsState()
    val technique by game.technique.collectAsState()
    val adState by ads.state.collectAsState()
    val decision by game.decision.collectAsState()
    val xpNotice by game.xpNotice.collectAsState()
    val eligibility by game.eligibility.collectAsState()
    androidx.compose.runtime.DisposableEffect(ads){onDispose{ads.close()}}
    androidx.compose.runtime.LaunchedEffect(ads,settings.rewardedContinues){ads.enable(settings.rewardedContinues)}
    val adDiagnostic by ads.diagnostic.collectAsState()
    fun requestAd(placement:dev.david.tessel.platform.ads.AdPlacement,earned:()->Unit){
        ads.requestRewarded(placement,{store.update{it.copy(rewardedContinues=true)}},earned)
    }
    val role by game.role.collectAsState()
    val shop by game.shop.collectAsState()
    val sandbox by game.sandbox.collectAsState()
    val summary by game.summary.collectAsState()
    val runStats by game.runStats.collectAsState()
    val saved by lobby.save.saved.collectAsState()
    val lobbyState by lobby.state.collectAsState()
    val held by game.held.collectAsState()
    val breakDue by game.breakDue.collectAsState()
    val tutorial by game.tutorial.collectAsState()
    val coop = role != Role.SOLO
    val duel by game.duel.collectAsState()
    val rematch by game.rematch.collectAsState()
    val updateState by updater.state.collectAsState()

    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var profileName by remember { mutableStateOf(lobby.myName) }
    var lobbyOpen by rememberSaveable { mutableStateOf(false) }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var cardsOpen by rememberSaveable { mutableStateOf(false) }
    var garageOpen by rememberSaveable { mutableStateOf(false) }
    var arsenalOpen by rememberSaveable { mutableStateOf(false) }
    var fusionOpen by rememberSaveable { mutableStateOf(false) }
    var shopTab by rememberSaveable { mutableStateOf(R4ShopTab.Featured) }
    val activeEquipment = arsenal?.let { equipment ->
        if(equipment.available) equipment.state.collectAsState().value.snapshot() else ArsenalLoadout.EMPTY
    }
    var arsenalDevOpen by rememberSaveable { mutableStateOf(false) }
    var depotCurrency by rememberSaveable { mutableStateOf<dev.david.tessel.core.content.DepotCurrency?>(null) }
    var garageItem by rememberSaveable { mutableStateOf<Int?>(null) }
    var depotOpen by rememberSaveable { mutableStateOf(false) }
    var rewardTab by rememberSaveable { mutableStateOf(0) }
    var dailyOpen by rememberSaveable { mutableStateOf(false) }
    var today by remember { mutableStateOf(System.currentTimeMillis()/86_400_000L) }
    LaunchedEffect(Unit){while(true){today=System.currentTimeMillis()/86_400_000L;delay(30_000)}}
    LaunchedEffect(ledger.cosmeticOwned,ledger.garageMigrated){
        if(ledger.garageMigrated)store.update{old->old.copy(cosmeticOwned=ledger.cosmeticOwned,tankLook=dev.david.tessel.core.content.TankLook.decode(old.tankLook.encode(),ledger.cosmeticOwned))}
    }
    var treeOpen by rememberSaveable { mutableStateOf(false) }
    var playOpen by remember { mutableStateOf(false) }
    var devOpen by rememberSaveable { mutableStateOf(false) }
    var minutesOpen by remember { mutableStateOf(false) }
    val training by game.training.collectAsState()
    var trainingMenu by rememberSaveable { mutableStateOf(false) }
    var preset by rememberSaveable {mutableIntStateOf(0)}
    val canShowUpdate = mode == Mode.HOME && !coop && lobbyState == LobbyState.Idle && !lobbyOpen &&
        !playOpen && !trainingMenu && !held && !arsenalOpen && !arsenalDevOpen && !garageOpen && !depotOpen && !dailyOpen
    val builds=dev.david.tessel.core.tutorial.Showcase.entries
    val startTutorial = {
        settingsOpen = false
        profileOpen = false
        devOpen = false
        store.update { it.copy(tutorialSeen = true) }
        trainingMenu=true
    }
    // Kept after the game clears them, so a closing panel still has something to show.
    var lastShop by remember { mutableStateOf<ShopView?>(null) }
    val upgradeSession=rememberUpgradeMapSession()
    LaunchedEffect(mode){if(mode==Mode.HOME||mode==Mode.OVER)upgradeSession.clear()}
    var lastSummary by remember { mutableStateOf<RunSummary?>(null) }

    LaunchedEffect(settings) { game.applySettings(settings);lobby.configureLocal(settings.nearbyBluetooth,settings.nearbyWifi,settings.nfcPairing);ledgerStore.setTestWallet(settings.devUnlocked&&settings.dev.infiniteGold,settings.devUnlocked&&settings.dev.infiniteGems) }
    LaunchedEffect(shop) { shop?.let { lastShop = it } }
    // Opening the tree is always a deliberate player action.
    LaunchedEffect(mode) { treeOpen=false;if(mode!=Mode.HOME){profileOpen=false;cardsOpen=false;depotOpen=false;dailyOpen=false;arsenalOpen=false;fusionOpen=false;arsenalDevOpen=false} }
    val logbookVisible=cardsOpen && mode==Mode.HOME
    LaunchedEffect(lobbyOpen) { if(!lobbyOpen)profileName=lobby.myName }
    LaunchedEffect(summary) { summary?.let { lastSummary = it } }
    LaunchedEffect(Unit) { onStart?.invoke() }
    // Once the host presses Start, every phone leaves the lobby for the arena.
    // A tap from a host's phone opens the lobby here and joins on its own.
    LaunchedEffect(lobbyState) {
        val s = lobbyState
        if (s is LobbyState.Playing) lobbyOpen = false
        if (s is LobbyState.Searching && s.invite != null && mode == Mode.HOME) {
            settingsOpen = false
            profileOpen = false
            cardsOpen = false
            garageOpen = false
            arsenalOpen = false
            fusionOpen = false
            arsenalDevOpen = false
            depotOpen = false
            dailyOpen = false
            treeOpen = false
            statsOpen = false
            lobbyOpen = true
        }
    }

    androidx.compose.runtime.SideEffect{
        ledgerStore.accountAtHome=mode==Mode.HOME&&!lobbyOpen&&lobbyState==LobbyState.Idle
    }
    androidx.compose.runtime.DisposableEffect(ledgerStore,soloSaves,lobby){
        ledgerStore.savedCampaigns={ (soloSaves.saves.value.mapNotNull{it.checkpoint.campaignId}+lobby.save.runs.value.mapNotNull{it.checkpoint.campaignId}).toSet() }
        onDispose{ledgerStore.savedCampaigns={emptySet()}}
    }
    val leaveCoop = {
        lobby.leave()
        game.leaveRun()
    }
    // Leaving a run on purpose; for the host that also throws the save away.
    val abandonCoop = {
        lobby.leave(abandon = true)
        game.leaveRun()
    }

    val dispatcher=androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val menuOpen=mode!=Mode.PLAYING && (mode!=Mode.HOME || profileOpen || settingsOpen || lobbyOpen || statsOpen || cardsOpen || garageOpen || arsenalOpen || devOpen || arsenalDevOpen || treeOpen || playOpen || depotOpen || dailyOpen)
    Box(Modifier.fillMaxSize().then(if(menuOpen)Modifier.menuBackGesture { dispatcher?.onBackPressed() } else Modifier)) {
        val tutorialNow = tutorial
        if(training && mode==Mode.PLAYING){
            Text("Training boss  ·  Move, aim and tap your ability",Type.footnote,c.ink,
                Modifier.align(Alignment.TopCenter).padding(top=8.dp))
        }
        if (mode == Mode.PLAYING && tutorialNow != null) {
            TutorialCard(
                view = tutorialNow,
                leftHanded = settings.leftHanded,
                onSkip = game::leaveRun,
                onFinish = game::leaveRun,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(top = 8.dp),
            )
        }
        if (mode == Mode.PLAYING) {
            dev.david.tessel.ui.screens.BattleControls(
                settings.battleLayout,battleFrame,technique,tutorialNow==null && !held && !duel,
                game::pause,game::activateTechnique,game::commandDrones
            )
        }
        val waitingOnSomeone = lobbyState is LobbyState.Reconnecting || held
        Sheet(visible = mode == Mode.PAUSED && !breakDue && !settingsOpen && !waitingOnSomeone && !treeOpen, onDismiss = game::resume) {
            PausePanel(
                coop = coop,
                host = role == Role.HOST,
                stats = if (duel) null else runStats,
                duel = duel,
                onResume = game::resume,
                onSettings = { settingsOpen = true },
                onLeave = { if (tutorial != null) game.leaveRun() else if (coop) abandonCoop() else game.abandonRun() },
                practice = tutorial != null || training,
                onTree = if(!duel && tutorial==null) ({ treeOpen=true;game.menuSound() }) else null,
            )
        }

        // A break reminder paused the game: save and stop, or carry on.
        Sheet(visible = mode == Mode.PAUSED && breakDue && !settingsOpen && !waitingOnSomeone, onDismiss = game::resume) {
            BreakPanel(
                coop = coop,
                minutes = settings.breakEvery,
                stats = if (duel) null else runStats,
                duel = duel,
                onKeepPlaying = game::resume,
            )
        }

        // The upgrade network owns all temporary purchases.
        if(mode==Mode.SHOP&&!treeOpen&&!devOpen){
            (shop?:lastShop)?.let{
                dev.david.tessel.ui.screens.UpgradeWorkspace(it,settings.vibration,game::buy,game::heal,game::reroll,game::nextStage,
                    game::pickPerk,game::setCardLocked,game::buySkill,if(sandbox)game::leaveRun else game::saveForLater,
                    onDev=if(it.devPreview&&settings.devUnlocked)({devOpen=true;game.menuSound()})else null,session=upgradeSession,xpNotice=when{
                        sandbox || eligibility.startsWith("Unranked")->"Test run · no XP"
                        xpNotice.isNotEmpty()->xpNotice
                        else->"${it.frame.label} · ${ledger.campaign.experience(it.frame)} XP"
                    })
            }
        }

        decision?.let{choice->dev.david.tessel.ui.screens.ContinuePanel(choice,adState,{requestAd(dev.david.tessel.platform.ads.AdPlacement.CONTINUE){game.decideContinue(choice,true)}},{game.decideContinue(choice,false)},{ads.enable(settings.rewardedContinues)},reason=eligibility,ready={game.decideContinue(choice,true)},leave=if(coop)({leaveCoop()}) else null)}
        RunOverCard(
            visible = mode == Mode.OVER && decision==null,
            summary = summary ?: lastSummary,
            eligibility=eligibility,
            onAgain = { game.playAgain(settings.difficulty) },
            rematch = if (coop) rematch else null,
            onHome = { if (coop) leaveCoop() else game.leaveRun() },
        )

        // A link dropped mid-game: everyone waits a while for it to come back.
        Sheet(visible = waitingOnSomeone && mode != Mode.HOME && mode != Mode.OVER, onDismiss = null) {
            val lost = lobbyState as? LobbyState.Reconnecting
            val names = lost?.names?.joinToString(" and ").orEmpty()
            Column(Modifier.padding(Space.x6)) {
                Text("Connection lost", Type.title3, c.ink)
                val detail = when {
                    lost == null -> "The host is waiting for a player to come back. Hold on."
                    lost.host -> "Waiting for $names to come back. Keep the phones close and keep the selected connection enabled."
                    else -> "Trying to reach $names again. Keep the phones close and keep the selected connection enabled."
                }
                Text(detail, Type.subhead, c.ink2)
                Spacer(Modifier.height(Space.x4))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                    SecondaryButton("Leave Game", abandonCoop, tint = c.danger)
                    if (lost?.host == true) {
                        // Saved with everyone in it, so the missing player has their seat next time.
                        if(!training) Text("Save at the next stage shop.",Type.footnote,c.ink2)
                        PrimaryButton("Play On Without Them", {
                            lobby.continueWithout()
                            game.resume()
                        })
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = mode == Mode.HOME && !settingsOpen && !lobbyOpen && !statsOpen && !cardsOpen && !garageOpen && !treeOpen && !playOpen && !profileOpen && !depotOpen && !dailyOpen && !arsenalOpen && !devOpen,
            enter = fadeIn(Springs.ui()),
            exit = fadeOut(Springs.ui()),
        ) {
            HomeScreen(
                settings = settings,
                ledger = ledger,
                onPlay = { game.menuSound();playOpen = true },
                onTogether = { game.menuSound();lobby.tutorialRoomRequested=false;lobby.initialPreset=0;lobbyOpen = true },
                onStats = { game.menuSound();statsOpen = true },
                onCards = { game.menuSound();cardsOpen = true },
                onGarage = { game.menuSound();garageItem=null;garageOpen = true },
                onArsenal = arsenal?.let { { game.menuSound();arsenalOpen=true } },
                onShop = {
                    game.menuSound()
                    depotCurrency=null;shopTab=R4ShopTab.Featured;depotOpen=true

                },
                onWallet = { currency ->
                    game.menuSound()
                    depotCurrency=currency
                    shopTab=if(currency==dev.david.tessel.core.content.DepotCurrency.GOLD) R4ShopTab.Gold else R4ShopTab.Gems
                    depotOpen=true
                },
                activeEquipment=activeEquipment,
                onDevToggle=if(dev.david.tessel.BuildConfig.DEBUG && arsenal!=null) ({
                    store.update { current ->
                        if(current.devUnlocked) current.copy(devUnlocked=false,dev=Dev())
                        else current.copy(devUnlocked=true)
                    }
                    game.menuSound()
                }) else null,
                onDeveloper=if(dev.david.tessel.BuildConfig.DEBUG && settings.devUnlocked && arsenal!=null) ({
                    devOpen=true;game.menuSound()
                }) else null,
                onRewards={game.menuSound();rewardTab=1;dailyOpen=true},
                dailyReady=ledger.canClaimDaily(today),
                onTree = { game.menuSound();treeOpen=true },
                onSettings = { game.menuSound();settingsOpen = true },
                onProfile = { game.menuSound();profileOpen=true },
                playerName=if(playtestProfile)"Playtest profile" else profileName,
                onLogo = null,
            )
        }

        // Play with runs waiting asks first: a new one, or one of the saved ones. Drawn after the home
        // screen, or that would cover it.
        // Full-screen run setup, not a bottom sheet; no obscured preview or overlapping home controls.
        AnimatedVisibility(
            visible = playOpen && mode == Mode.HOME && !settingsOpen && !lobbyOpen && !statsOpen && !cardsOpen && !garageOpen,
            enter = fadeIn(Springs.ui()), exit = fadeOut(Springs.ui())
        ) {
            PlayPanel(
                saves = savedRuns,
                difficulty = settings.difficulty,
                now = System.currentTimeMillis(),
                onDifficulty = { d -> store.update { it.copy(difficulty = d) } },
                onNew = {
                    playOpen = false
                    game.startRun(settings.difficulty, arsenal = activeEquipment ?: ArsenalLoadout.EMPTY)
                },
                onContinue = { slot ->
                    playOpen = false
                    game.continueRun(slot)
                },
                onDelete = game::discardSave,
                initialCharacter = settings.tankClass,
                ledger = ledger,
                loadouts = settings.tankLoadouts,
                look = settings.tankLook,
                onBack = { playOpen=false;game.menuSound() },
                onNewCharacter = { character ->
                    store.update { it.copy(tankClass = character) }
                    playOpen = false
                    game.startRun(settings.difficulty, character, activeEquipment ?: ArsenalLoadout.EMPTY)
                },
            )
        }

        AnimatedVisibility(visible=profileOpen && mode==Mode.HOME && !settingsOpen && !statsOpen && !cardsOpen && !devOpen,enter=fadeIn(Springs.ui()),exit=fadeOut(Springs.ui())) {
            dev.david.tessel.ui.screens.PlayerProfileScreen(profileName,ledger, onName={lobby.setUsername(it);profileName=lobby.myName},onSettings={settingsOpen=true;game.menuSound()},onStats={statsOpen=true;game.menuSound()},onBack={profileOpen=false;game.menuSound()},onDeveloper=if(dev.david.tessel.BuildConfig.DEBUG&&settings.devUnlocked)({devOpen=true;game.menuSound()}) else null)
        }

        // The lobby and settings slide in from the trailing edge and leave the same way.
        AnimatedVisibility(
            visible = lobbyOpen && mode == Mode.HOME,
            enter = slideInHorizontally(Springs.ui()) { it } + fadeIn(Springs.ui()),
            exit = slideOutHorizontally(Springs.ui()) { it } + fadeOut(Springs.ui()),
        ) {
            LobbyScreen(
                lobby = lobby,
                state = lobbyState,
                saved = saved,
                ledger = ledger,
                settings = settings,
                onChange = store::update,
                onBack = {
                    lobby.leave();lobby.selectOnline(false)
                    lobbyOpen = false
                },
            )
        }

        AnimatedVisibility(
            visible = statsOpen && mode == Mode.HOME,
            enter = slideInHorizontally(Springs.ui()) { it } + fadeIn(Springs.ui()),
            exit = slideOutHorizontally(Springs.ui()) { it } + fadeOut(Springs.ui()),
        ) {
            StatsScreen(
                ledger = ledger,
                now = System.currentTimeMillis(),
                onErase = ledgerStore::erase,
                onBack = { statsOpen = false },
                onCodex = null,
            )
        }

        // Keep the entire app in landscape. Dispose the informational logbook
        // and its combat preview immediately on exit.
        if(logbookVisible) {
            LogbookScreen(ledger,onBack={cardsOpen=false;game.menuSound()},onTap=game::menuSound)
        }

        AnimatedVisibility(visible = garageOpen && mode == Mode.HOME, enter = fadeIn(Springs.ui()), exit = fadeOut(Springs.ui())) {
            if(arsenal?.available==true) R4GarageScreen(arsenal,ledger,dev.david.tessel.core.content.TankEvolution.BASIC,
                onBack={garageOpen=false;game.menuSound()},settings=settings)
            else if(arsenal==null) dev.david.tessel.ui.screens.GarageScreen(settings, ledger, store::update, onBack = { garageOpen = false },equipFinish={ledgerStore.equipFinish(it)},resetFinishes={ledgerStore.resetFinishes()},initialItem=garageItem)
        }

        if(arsenal?.available==true && arsenalOpen && mode==Mode.HOME){
            if(fusionOpen) R4FusionScreen(arsenal,ledger,onBack={fusionOpen=false;game.menuSound()},
                onHome={fusionOpen=false;arsenalOpen=false;game.menuSound()})
            else R4EquipmentScreen(arsenal,ledger,dev.david.tessel.core.content.TankEvolution.BASIC,
                onFusion={fusionOpen=true;game.menuSound()},onBack={arsenalOpen=false;game.menuSound()},settings=settings)
        }

        if(depotOpen && mode==Mode.HOME && arsenal?.available==true){
            R4ShopScreen(arsenal,ledger,today,onBack={depotOpen=false;game.menuSound()},
                initialTab=shopTab,canEarnRewards=!ledger.infiniteGems&&!ledger.infiniteGold)
        }
        if(depotOpen&&mode==Mode.HOME&&arsenal==null){
            LaunchedEffect(payShop){payShop?.resume()}
            val payment=payShop?.state?.collectAsState()?.value?:dev.david.tessel.platform.billing.PayShelf()
            dev.david.tessel.ui.screens.WorkshopStore(settings,ledger,null,{ms->kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){ledgerStore.tickShop(ms)}},{q->
                val bought=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){ledgerStore.checkout(q,System.currentTimeMillis())}
                if(bought)game.menuSound()
                bought
            },{depotOpen=false;game.menuSound()},initialCurrency=depotCurrency,
                onGarage={item -> depotOpen=false;garageItem=item;garageOpen=true;game.menuSound()},
                onRewards={depotOpen=false;rewardTab=0;dailyOpen=true;game.menuSound()},payment=payment,onPay={payShop?.buy(it)},adState=if(dev.david.tessel.BuildConfig.DEBUG)adState else null,onShopAd={currency->
                if(adState==dev.david.tessel.platform.ads.AdState.READY){
                    val token=java.util.UUID.randomUUID().leastSignificantBits
                    val day=System.currentTimeMillis()/86400000L
                    val gems=currency==dev.david.tessel.core.content.DepotCurrency.GEMS
                    if(ledgerStore.reserveShopAd(day,token,gems)){
                        requestAd(dev.david.tessel.platform.ads.AdPlacement.SHOP){ledgerStore.redeemShopAd(day,token,gems)}
                    }
                }else requestAd(dev.david.tessel.platform.ads.AdPlacement.SHOP){}
            })
        }
        if(dailyOpen && mode==Mode.HOME && arsenal?.available==true){
            R4ChallengesScreen(arsenal,ledger,today,onBack={dailyOpen=false;game.menuSound()},
                canEarnRewards=!ledger.infiniteGems&&!ledger.infiniteGold,
                onClaimDailyTask={ metric ->
                    ledgerStore.claimTask(metric,false,today,ledger.campaign.claimIndex(metric,false)).also {
                        if(it) game.menuSound()
                    }
                })
        }
        if(dailyOpen&&mode==Mode.HOME&&arsenal==null){
            dev.david.tessel.ui.screens.RewardsScreen(ledger,today,rewardTab,{if(ledgerStore.claimDaily(today))game.menuSound()},
                {m,mile,expected->if(ledgerStore.claimTask(m,mile,today,expected))game.menuSound()},{dailyOpen=false;game.menuSound()})
        }
        if(arsenal?.available==false && mode==Mode.HOME && (garageOpen || arsenalOpen || depotOpen || dailyOpen)) {
            NoticeCard("Arsenal unavailable","The equipment inventory could not be opened. You can still continue your existing campaigns.","Home",{
                garageOpen=false;arsenalOpen=false;depotOpen=false;dailyOpen=false
            })
        }

        // A new install offers the tutorial once. Drawn after the home screen, or that would cover it.
        Sheet(
            visible = onStart == null && !settings.tutorialSeen && mode == Mode.HOME && !settingsOpen && !lobbyOpen && !statsOpen && !cardsOpen && !garageOpen && !playOpen && !profileOpen && !treeOpen && !depotOpen && !dailyOpen && !arsenalOpen && !devOpen,
            onDismiss = { store.update { it.copy(tutorialSeen = true) } },
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = Space.x6, end = Space.x6, top = Space.x3, bottom = Space.x5),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Column(Modifier.width(420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("New to Tessel?", Type.title2, c.ink, align = TextAlign.Center)
                Spacer(Modifier.height(Space.x1))
                Text(
                    "Borrow a final tank and fight a training boss solo or with a friend. The controls lesson is also available under How to Play.",
                    Type.subhead,
                    c.ink2,
                    align = TextAlign.Center,
                )
                Spacer(Modifier.height(Space.x4))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                    SecondaryButton("Skip", { store.update { it.copy(tutorialSeen = true) } }, Modifier.weight(1f))
                    PrimaryButton("Start Tutorial", startTutorial, Modifier.weight(1f))
                }
              }
            }
        }

        Sheet(visible=trainingMenu && mode==Mode.HOME,onDismiss={trainingMenu=false}) {
            Column(Modifier.width(460.dp).padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Try a final tank",Type.title2,c.ink)
                dev.david.tessel.ui.components.Segmented(builds.map{it.frame.label},preset,{preset=it})
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    dev.david.tessel.ui.screens.EvolutionTankPreview(settings.tankClass,settings.tankLook,builds[preset].frame,Modifier.width(64.dp).height(48.dp))
                    Text(builds[preset].hint,Type.subhead,c.ink,Modifier.weight(1f))
                }
                Text("Defeat the training boss. Builds are loaned for this fight.",Type.footnote,c.ink2)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    PrimaryButton("Play solo",{trainingMenu=false;game.startShowcase(preset)},Modifier.weight(1f))
                    SecondaryButton("Play nearby",{trainingMenu=false;lobby.tutorialRoomRequested=true;lobby.initialPreset=preset;lobby.selectOnline(false);lobbyOpen=true},Modifier.weight(1f))
                }
                SecondaryButton("Learn the controls",{trainingMenu=false;game.startTutorial()},Modifier.fillMaxWidth())
            }
        }

        AnimatedVisibility(
            visible = settingsOpen && !devOpen,
            enter = slideInHorizontally(Springs.ui()) { it } + fadeIn(Springs.ui()),
            exit = slideOutHorizontally(Springs.ui()) { it } + fadeOut(Springs.ui()),
        ) {
            SettingsScreen(
                onAdPrivacy=ads::privacy,adDiagnostic="$eligibility · $adDiagnostic",onTestAd={requestAd(dev.david.tessel.platform.ads.AdPlacement.DIAGNOSTIC){}},
                settings = settings,
                updater = updater,
                updateWhenIdle = canShowUpdate,
                inRun = mode != Mode.HOME,
                onChange = store::update,
                onBack = { settingsOpen = false },
                fromProfile=profileOpen,
                onTutorial = startTutorial,
                onDev = { devOpen = true },
                onEditBreak = { minutesOpen = true },
            )
        }

        AnimatedVisibility(
            visible = dev.david.tessel.BuildConfig.DEBUG && devOpen && !arsenalDevOpen && settings.devUnlocked,
            enter = slideInHorizontally(Springs.ui()) { it } + fadeIn(Springs.ui()),
            exit = slideOutHorizontally(Springs.ui()) { it } + fadeOut(Springs.ui()),
        ) {
            DevScreen(
                settings = settings,
                version = updater.installed,
                onCheckUpdates = if (canShowUpdate && updater.updatesEnabled) updater::check else null,
                onArsenalDev = if(mode==Mode.HOME) ({arsenalDevOpen=true}) else null,
                inRun = mode != Mode.HOME,
                onChange = store::update,
                onBreakNow = {
                    devOpen = false
                    settingsOpen = false
                    game.breakNow()
                },
                onTutorial = startTutorial,
                sandbox=sandbox,
                liveShop=shop.takeIf{mode==Mode.SHOP&&it?.devPreview==true},
                playtestProfile=playtestProfile,onSwitchProfile=if(mode==Mode.HOME && lobbyState==LobbyState.Idle && !lobbyOpen)switchProfile else null,
                onResetProgress=if(dev.david.tessel.BuildConfig.DEBUG && settings.devUnlocked && mode==Mode.HOME && !lobbyOpen && lobbyState==LobbyState.Idle)ledgerStore::resetCombatProgress else null,
                onMaxTanks=if(dev.david.tessel.BuildConfig.DEBUG && settings.devUnlocked)ledgerStore::maxTankTree else null,
                onWallet=game::devWallet,onCatalog=if(dev.david.tessel.BuildConfig.DEBUG&&settings.devUnlocked)ledgerStore::developerCatalog else null,
                backLabel=if(settingsOpen)"Settings" else if(mode==Mode.SHOP)"Shop" else if(profileOpen)"Profile" else "Home",
                onSound=game::devSound,onHaptic=game::devHaptic,
                onResult={ difficulty,scenario,won->
                    devOpen=false;settingsOpen=false;profileOpen=false
                    game.startDevResult(difficulty,scenario,won)
                },
                onStartRun = { difficulty,scenario ->
                    devOpen=false;settingsOpen=false;profileOpen=false
                    game.startDevRun(difficulty,scenario)
                },
                onStartShop = { difficulty,scenario ->
                    devOpen=false;settingsOpen=false;profileOpen=false
                    game.startDevShop(difficulty,scenario)
                },
                onBack = { devOpen = false },
                arsenalLedger=ledger.takeIf { arsenal!=null && !profileOpen && !settingsOpen },
            )
        }

        if (dev.david.tessel.BuildConfig.DEBUG && arsenalDevOpen && settings.devUnlocked) {
            dev.david.tessel.ui.screens.ArsenalLab(settings.showStats, { enabled -> store.update { it.copy(showStats=enabled) } },
                {arsenalDevOpen=false})
        }

        Sheet(visible = minutesOpen && settingsOpen, onDismiss = { minutesOpen = false }) {
            MinutesPanel(
                initial = settings.breakEvery,
                max = MAX_BREAK_MINUTES,
                onSet = { m ->
                    store.update { it.copy(breakEvery = m) }
                    minutesOpen = false
                },
                onCancel = { minutesOpen = false },
            )
        }

        if(treeOpen && !waitingOnSomeone && (mode==Mode.HOME || mode==Mode.SHOP || mode==Mode.PAUSED)) {
            val currentShop=shop.takeIf { mode==Mode.SHOP }
            val run=runStats.takeIf { mode==Mode.PAUSED }
            val runArsenal=currentShop?.arsenal ?: run?.arsenal
            val account=mode==Mode.HOME
            if(account){
                var tanksOpen by rememberSaveable{mutableStateOf(false)}
                if(tanksOpen || arsenal!=null)dev.david.tessel.ui.screens.TankSpecializationScreen(ledger,
                    onUnlock=ledgerStore::checkoutTank,onBuy={frame,id->ledgerStore.buyTankResearch(frame,id)},
                    loadouts=settings.tankLoadouts,onLoadout={f,l->store.update { old->old.copy(tankLoadouts=old.tankLoadouts+(f to l)) }},
                    onUpgradeAll=ledgerStore::upgradeTankStats,
                    onMaxTree=if(dev.david.tessel.BuildConfig.DEBUG && settings.devUnlocked && !lobbyOpen)ledgerStore::maxTankTree else null,
                    tankClass=settings.tankClass,tankLook=settings.tankLook,
                    onMastery=ledgerStore::buyMasteryWithGate,
                    onBuyAbility=ledgerStore::buyAbility,onLevelUp=ledgerStore::buyTankLevel,onTrain=ledgerStore::trainTankRank,
                    onPrestige=if(!lobbyOpen&&lobbyState==LobbyState.Idle)ledgerStore::prestige else null,
                    backLabel=if(arsenal!=null)"Home" else "Passives",equipment=activeEquipment,
                    onBack={if(arsenal!=null)treeOpen=false else tanksOpen=false;game.menuSound()})
                else dev.david.tessel.ui.screens.GeneralPassiveTreeScreen(ledger,{id->ledgerStore.buyResearch(id)},{track->ledgerStore.buyLayer(track)},{track->ledgerStore.buyRepeat(track)},{treeOpen=false;game.menuSound()},
                    onCore=ledgerStore::unlockPassiveCore,bulk=if(dev.david.tessel.BuildConfig.DEBUG&&settings.devUnlocked)({ledgerStore.completeCycle(null)})else null,onTanks={tanksOpen=true;game.menuSound()},onPrestige=if(!lobbyOpen&&lobbyState==LobbyState.Idle)({n->ledgerStore.prestige(null,n)})else null)
            }
            else if(runArsenal!=null)dev.david.tessel.ui.screens.ArsenalPassivesScreen(
                arsenal=runArsenal,coins=currentShop?.coins ?: run?.coinsInHand ?: 0,
                canSpend=currentShop!=null && !currentShop.selfReady,onSpend=game::buySkill,
                onBack={treeOpen=false;game.menuSound()},backLabel=if(mode==Mode.SHOP)"Shop" else "Pause")
            else dev.david.tessel.ui.screens.SkillTreeScreen(
                clearedStage=if(account)ledger.researchStage else currentShop?.stage ?: ((run?.stage ?: 1)-1).coerceAtLeast(0),
                mask=if(account)ledger.researchSkills else currentShop?.skillNodes ?: run?.skillNodes ?: 0L,
                coins=if(account)ledger.gold else currentShop?.coins ?: run?.coinsInHand ?: 0,
                canSpend=account || (currentShop!=null && !currentShop.selfReady),
                runLayers=currentShop?.runLayers ?: dev.david.tessel.core.content.RunLayers.EMPTY,
                onSpend={id->if(account)ledgerStore.buyResearch(id) else game.buySkill(id)},
                permanent=account,
                onBack={treeOpen=false;game.menuSound()},
                backLabel=if(mode==Mode.SHOP)"Shop" else if(mode==Mode.PAUSED)"Pause" else "Home"
            )
        }
        // The partner left, or the link never came back, while the lobby screen was closed.
        val ended = lobbyState as? LobbyState.Ended
        if (ended != null && !lobbyOpen) {
            NoticeCard(ended.title, ended.message, "OK", lobby::dismiss)
        }
    }

    if (canShowUpdate && updater.updatesEnabled) UpdateDialog(updater, updateState) {
        (game.context as? androidx.activity.ComponentActivity)?.let(updater::openPermission)
    }
    BackHandler(enabled=trainingMenu){trainingMenu=false}
    val treeHandlesBack=treeOpen && lobbyState !is LobbyState.Reconnecting && !held && (mode==Mode.HOME||mode==Mode.SHOP||mode==Mode.PAUSED)
    val mapHandlesBack=mode==Mode.SHOP&&(shop?:lastShop)!=null&&!devOpen&&!treeOpen&&!settingsOpen&&!held&&lobbyState !is LobbyState.Reconnecting
    BackHandler(enabled = !logbookVisible && !treeHandlesBack && !mapHandlesBack && (profileOpen || devOpen || arsenalOpen || arsenalDevOpen || treeOpen || settingsOpen || lobbyOpen || statsOpen || garageOpen || depotOpen || dailyOpen || playOpen || mode != Mode.HOME)) {
        when {
            treeOpen -> treeOpen=false
            minutesOpen -> minutesOpen = false
            arsenalDevOpen -> arsenalDevOpen = false
            devOpen -> devOpen = false
            settingsOpen -> settingsOpen = false
            statsOpen -> statsOpen = false
            profileOpen -> profileOpen=false
            cardsOpen -> cardsOpen = false
            garageOpen -> garageOpen = false
            fusionOpen -> fusionOpen = false
            arsenalOpen -> arsenalOpen = false
            depotOpen -> depotOpen = false
            dailyOpen -> dailyOpen = false
            playOpen -> playOpen = false
            lobbyOpen -> {
                lobby.leave()
                lobbyOpen = false
            }
            mode == Mode.PLAYING -> game.pause()
            mode == Mode.PAUSED -> game.resume()
            mode == Mode.OVER && decision!=null -> decision?.let{if(it.waiting&&coop)leaveCoop() else game.decideContinue(it,false)}
            mode == Mode.OVER -> if (coop) leaveCoop() else game.leaveRun()
            // The shop only closes through Next Stage or Ready.
            else -> Unit
        }
    }
}
