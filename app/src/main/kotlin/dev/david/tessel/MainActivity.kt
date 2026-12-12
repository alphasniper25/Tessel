package dev.david.tessel

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.david.tessel.core.sim.Bot
import dev.david.tessel.platform.game.GameSurfaceView
import dev.david.tessel.platform.game.Mode
import dev.david.tessel.platform.game.Role
import dev.david.tessel.platform.dev.LogExport
import dev.david.tessel.platform.game.StressRig
import dev.david.tessel.platform.net.CoopLobby
import dev.david.tessel.platform.net.LobbyState
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.platform.store.PreBetaEpoch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.david.tessel.platform.store.SettingsStore
import dev.david.tessel.platform.store.SoloSaves
import dev.david.tessel.platform.update.Updater
import dev.david.tessel.ui.TesselApp
import dev.david.tessel.ui.theme.TesselTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var game: GameSurfaceView
    private lateinit var lobby: CoopLobby
    private var payShop:dev.david.tessel.platform.billing.PlayShop?=null
    private lateinit var updater: Updater
    private var openPlaytestAccountOnRecreate = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        LogExport.installCrashNote(this)
        if (!openCurrentEpoch()) return
        val profiles=getSharedPreferences(PreBetaEpoch.DEVELOPER_PREFS, MODE_PRIVATE)
        val playtest=BuildConfig.DEBUG && profiles.getBoolean("playtest",false)
        val profile=dev.david.tessel.platform.store.LocalProfile(this,playtest)
        val profileDir=profile.directory
        val store=profile.settings
        val ledger = LedgerStore(java.io.File(profileDir, "ledger.dat"), isolatedPlaytest = playtest)
        val arsenal = dev.david.tessel.platform.store.ArsenalStore(java.io.File(profileDir, "arsenal.dat"), ledger)
        if (!arsenal.available) android.widget.Toast.makeText(this,
            "Arsenal migration could not finish. Previous progression is still available.", android.widget.Toast.LENGTH_LONG).show()
        payShop=if(playtest)null else dev.david.tessel.platform.billing.PlayShop(this,ledger)
        ledger.migrateGarage(store.settings.value.cosmeticOwned)
        val owned=ledger.state.value.cosmeticOwned
        store.update{old->old.copy(cosmeticOwned=owned,tankLook=dev.david.tessel.core.content.TankLook.decode(old.tankLook.encode(),owned))}
        val saves = SoloSaves(profileDir)
        game = GameSurfaceView(this)
        game.ledger = ledger
        game.coopEquipment = {
            if (arsenal.available) arsenal.state.value.snapshot() else dev.david.tessel.core.equipment.ArsenalLoadout.EMPTY
        }
        lobby = CoopLobby(this, game,profileDir)
        updater = ViewModelProvider(this)[Updater::class.java]

        // Debug launch options, ignored in release builds by the game view itself.
        val stress = intent.getBooleanExtra("stress", false)
        val loopback = intent.getBooleanExtra("loopback", false)
        if (stress) game.stress = StressRig()
        // Debug runs that start by themselves must not fill the save slots.
        if (!stress && !loopback && !intent.getBooleanExtra("autostart", false)) game.saves = saves
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (debuggable && intent.getBooleanExtra("bot", false)) game.autopilot = Bot()
        if (debuggable && intent.getBooleanExtra("nodirect", false)) lobby.directAllowed = false
        val onStart: (() -> Unit)? = when {
            loopback -> game::startLoopback
            stress || intent.getBooleanExtra("autostart", false) -> { { game.startRun(store.settings.value.difficulty) } }
            else -> null
        }

        // The menus sit in a separate layer above the game. Where they draw
        // nothing that can be touched, touches fall through to the game view
        // untouched, with no translation between toolkits.
        val menus = ComposeView(this).apply {
            setContent {
                TesselTheme(theme = store.settings.collectAsState().value.menuTheme) {
                    TesselApp(game, lobby, store, ledger, saves, updater, onStart, playtest, {
                        if (BuildConfig.DEBUG && game.mode.value == Mode.HOME && store.settings.value.devUnlocked) {
                            if (!playtest) {
                                dev.david.tessel.platform.store.LocalProfile(this@MainActivity, true).settings.update { current ->
                                    current.copy(devUnlocked = true, dev = current.dev.copy(infiniteGold = true, infiniteGems = true))
                                }
                            }
                            openPlaytestAccountOnRecreate = !playtest
                            profiles.edit().putBoolean("playtest", !playtest).apply()
                            lobby.leave()
                            recreate()
                        }
                    }, arsenal = arsenal, initialDeveloperAccount = playtest &&
                        savedInstanceState?.getBoolean("openPlaytestAccount") == true)
                }
            }
        }
        setContentView(
            FrameLayout(this).apply {
                addView(game)
                addView(menus)
            },
        )
        if (updater.updatesEnabled) lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (onStart == null) updater.checkOnStartup()
                combine(game.mode, game.role, lobby.state, game.held, updater.state) { mode, role, lobbyState, held, _ ->
                    mode == Mode.HOME && role == Role.SOLO && lobbyState == LobbyState.Idle && !held
                }.collect { safe ->
                    if (safe) updater.advance(this@MainActivity)
                }
            }
        }
        hideSystemBars()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("openPlaytestAccount", openPlaytestAccountOnRecreate)
    }

    private fun openCurrentEpoch(): Boolean {
        val epoch = PreBetaEpoch(this)
        val state = runCatching { epoch.status() }.getOrNull()
        if (state == PreBetaEpoch.Status.READY) return true
        fun applyReset() {
            lifecycleScope.launch {
                val completed = withContext(Dispatchers.IO) { runCatching { epoch.accept() }.isSuccess }
                if (completed) recreate()
                else android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("TESSEL reset could not finish")
                    .setMessage("The game will remain closed until the migration is complete. Retry the reset or exit.")
                    .setPositiveButton("Retry") { _, _ -> recreate() }
                    .setNegativeButton("Exit") { _, _ -> finish() }
                    .setCancelable(false).show()
            }
        }
        if (state == PreBetaEpoch.Status.RESUME) {
            applyReset()
        } else if (state == PreBetaEpoch.Status.CONSENT) {
            android.app.AlertDialog.Builder(this)
                .setTitle("One-time pre-beta reset")
                .setMessage("Continue to permanently erase older local gameplay progress, including gear, currencies, unlocks, builds, history and saved runs. Your online identity and verified purchase records stay available. Reinstalling an older build cannot restore erased progress.")
                .setPositiveButton("Reset and continue") { _, _ -> applyReset() }
                .setNegativeButton("Exit") { _, _ -> finish() }
                .setCancelable(false).show()
        } else {
            android.app.AlertDialog.Builder(this).setTitle("TESSEL cannot read its save epoch")
                .setMessage("Exit to protect the existing save.")
                .setPositiveButton("Exit") { _, _ -> finish() }.setCancelable(false).show()
        }
        return false
    }

    override fun onResume() {
        super.onResume()
        payShop?.resume()
        if (::game.isInitialized) game.setResumed(true)
    }

    override fun onPause() {
        // Coming back to a run that kept going without you is no fun. In co-op this pauses both phones.
        if (::game.isInitialized) {
            game.pause()
            game.setResumed(false)
        }
        super.onPause()
    }

    override fun onDestroy() {
        payShop?.close()
        if (isFinishing && ::lobby.isInitialized) lobby.leave()
        super.onDestroy()
    }

    /**
     * Controller sticks drive the game while a run is on. In the menus they
     * are left alone, and Android turns them into d-pad presses that move
     * the focus ring from button to button.
     */
    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        // Always read, so a stick let go in a menu is not still pushed when the run resumes.
        if (!::game.isInitialized) return super.dispatchGenericMotionEvent(ev)
        val fromController = game.gamepad.onMotion(ev)
        if (fromController && game.mode.value == Mode.PLAYING) return true
        return super.dispatchGenericMotionEvent(ev)
    }

    /** Start pauses and resumes. B already acts as Back, which the menus handle. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::game.isInitialized && event.keyCode == KeyEvent.KEYCODE_BUTTON_START) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                when (game.mode.value) {
                    Mode.PLAYING -> game.pause()
                    Mode.PAUSED -> game.resume()
                    else -> Unit
                }
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The bars come back after a dialog or the notification shade.
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
