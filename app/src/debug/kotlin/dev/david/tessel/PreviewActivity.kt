package dev.david.tessel

import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.core.dev.DevScenario
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.RunEntry
import dev.david.tessel.platform.game.GameSurfaceView
import dev.david.tessel.platform.game.Mode
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.Dev
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.BackButton
import dev.david.tessel.ui.components.PrimaryButton
import dev.david.tessel.ui.components.SecondaryButton
import dev.david.tessel.ui.components.Sheet
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.screens.AdaptiveMenu
import dev.david.tessel.ui.screens.ArsenalLab
import dev.david.tessel.ui.screens.BattleControls
import dev.david.tessel.ui.screens.BossPracticeControls
import dev.david.tessel.ui.screens.NoticeCard
import dev.david.tessel.ui.screens.R4ChallengesScreen
import dev.david.tessel.ui.screens.R4EquipmentScreen
import dev.david.tessel.ui.screens.R4ForgeScreen
import dev.david.tessel.ui.screens.R4ShopScreen
import dev.david.tessel.ui.screens.R4ShopTab
import dev.david.tessel.ui.screens.UpgradeWorkspace
import dev.david.tessel.ui.theme.TesselTheme
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type

internal enum class PreviewRoute(val slug: String) {
    EQUIPMENT("equipment"),
    FORGE("forge"),
    MARKET("market"),
    CHALLENGES("challenges"),
    LAB("lab"),
    UPGRADES("upgrades"),
    BOSS("boss");

    companion object {
        const val EXTRA = "tessel_preview"
        fun from(intent: Intent): PreviewRoute? {
            val requested = intent.getStringExtra(EXTRA)
            return if (requested == "fusion") FORGE else entries.firstOrNull { it.slug == requested }
        }
    }
}

/** Separate debug task. It never opens MainActivity, the account, lobby, or saves. */
class PreviewActivity : ComponentActivity() {
    private var game: GameSurfaceView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = PreviewRoute.from(intent)
        if (route == null) {
            finish()
            return
        }
        val fixture by lazy(::previewInventory)
        val settings = Settings(
            devUnlocked = true,
            showStats = true,
            dev = if (route == PreviewRoute.UPGRADES) Dev(startStage = 12, startCoins = 750) else Dev(),
        )
        val gameView = if (route == PreviewRoute.UPGRADES || route == PreviewRoute.BOSS) {
            GameSurfaceView(this).also { it.applySettings(settings) }
        } else null
        game = gameView
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val menu = ComposeView(this).apply {
            setContent {
                TesselTheme {
                    key(route) {
                        if (gameView != null) PreviewGame(route, gameView, settings, fixture.snapshot(), ::finish)
                        else if (route == PreviewRoute.LAB) {
                            var stats by rememberSaveable { mutableStateOf(false) }
                            ArsenalLab(stats, { stats = it }, ::finish)
                        } else PreviewArsenal(route, fixture, ::finish)
                    }
                }
            }
        }
        setContentView(FrameLayout(this).apply {
            if (gameView != null) addView(gameView)
            addView(menu)
        })
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    override fun onResume() {
        super.onResume()
        game?.setResumed(true)
    }

    override fun onPause() {
        game?.pause()
        game?.setResumed(false)
        super.onPause()
    }
}

@Composable
private fun PreviewArsenal(route: PreviewRoute, fixture: ArsenalInventory, close: () -> Unit) {
    val store = remember(fixture) { ArsenalStore(fixture) }
    val ledger = remember {
        Ledger().apply {
            grantTestCurrency(2_500,120)
            record(RunEntry(1L, Difficulty.NORMAL, 6, 180, 875, 72, 110, 1, 1, -1,
                false, 1_400, 300, 6, 0, 0, 4))
        }
    }
    val forgeLedger = remember(ledger) { ledger.copy().apply { setTestWallet(gold = true, gems = true) } }
    var forge by rememberSaveable { mutableStateOf(route == PreviewRoute.FORGE) }
    when {
        forge -> R4ForgeScreen(store, forgeLedger, if (route == PreviewRoute.FORGE) close else ({ forge = false }),
            onHome = close, developer = true)
        route==PreviewRoute.EQUIPMENT -> R4EquipmentScreen(store,ledger,TankEvolution.BASIC,{forge=true},close)
        route==PreviewRoute.MARKET -> R4ShopScreen(store,ledger,PREVIEW_DAY,close,R4ShopTab.Gear,
            canEarnRewards=false,clock={PREVIEW_DAY*86_400_000L+3_600_000L},purchasesEnabled=false)
        route==PreviewRoute.CHALLENGES -> R4ChallengesScreen(store,ledger,PREVIEW_DAY,close,canEarnRewards=false)
        else -> error("No account preview for ${route.slug}")
    }
}

@Composable
private fun PreviewGame(
    route: PreviewRoute,
    game: GameSurfaceView,
    settings: Settings,
    loadout: ArsenalLoadout,
    close: () -> Unit,
) {
    val mode by game.mode.collectAsState()
    val shop by game.shop.collectAsState()
    var difficulty by rememberSaveable { mutableStateOf(Difficulty.NORMAL) }
    val boss = route == PreviewRoute.BOSS
    val stop = if (boss) game::leaveRun else close
    LaunchedEffect(game) {
        if (!boss) game.startDevShop(difficulty, DevScenario(reward = DevReward.NONE), arsenalPreview = loadout)
    }
    when (mode) {
        Mode.HOME -> {
            BackHandler(onBack = close)
            if (boss) AdaptiveMenu {
                Column(
                    Modifier.fillMaxSize().background(Theme.colors.ground)
                        .verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BackButton("Back", close)
                    BossPracticeControls(difficulty, { difficulty = it }, game::startDevRun)
                }
            } else NoticeCard("Upgrade preview", "Opening the test shop…", "Close", close)
        }
        Mode.SHOP -> shop?.let {
            UpgradeWorkspace(
                it, settings.vibration, game::buy, game::heal, game::reroll, game::nextStage,
                game::pickPerk, game::setCardLocked, stop, xpNotice = "Preview · no rewards",
            )
        }
        Mode.PLAYING -> {
            val frame by game.battleFrame.collectAsState()
            val technique by game.technique.collectAsState()
            BackHandler(onBack = game::pause)
            BattleControls(settings.battleLayout, frame, technique, true, game::pause, game::activateTechnique, game::commandDrones)
        }
        Mode.PAUSED -> {
            BackHandler(onBack = game::resume)
            Sheet(visible = true, onDismiss = game::resume) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Preview paused", Type.title2, Theme.colors.ink)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Resume", game::resume, Modifier.weight(1f))
                        SecondaryButton("Exit trial", stop, Modifier.weight(1f))
                    }
                }
            }
        }
        Mode.OVER -> {
            BackHandler(onBack = stop)
            NoticeCard("Preview finished", "The trial has no account rewards.", "Exit trial", stop)
        }
    }
}

private const val PREVIEW_DAY = 16L

private fun previewInventory(): ArsenalInventory {
    val base = ArsenalInventory()
    val slots = ArsenalSlot.base
    val items = List(slots.size * 2) { index ->
        val id = index + 1L
        ArsenalCatalog.generate(id, 90 + id, slots[index % slots.size], ArsenalRarity.entries[index % ArsenalRarity.entries.size])
    }
    val equipped = items.take(3).associate { it.slot to it.id }
    return base.copy(
        items = items.associateBy { it.id },
        favorites = setOf(items.last().id),
        presets = base.presets.mapIndexed { index, preset -> if (index == 0) preset.copy(slots = equipped) else preset },
        nextId = items.size + 1L,
    )
}
