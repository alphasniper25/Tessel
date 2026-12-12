package dev.david.tessel.platform.store

import android.content.Context
import android.content.pm.ApplicationInfo
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.GarageCatalog
import dev.david.tessel.core.content.TankLoadout
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.design.MenuTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class StickSize(val label: String, val radiusDp: Float) {
    SMALL("Small", 46f),
    MEDIUM("Medium", 56f),
    LARGE("Large", 68f),
}

/** The longest time between break reminders, in minutes. 0 turns them off. */
const val MAX_BREAK_MINUTES = 600

/** What the developer page can change for a solo run. Never applies to a team, and a run that uses any of it is not recorded. */
data class Dev(
    /** Kinds that do not come in. Empty leaves the usual order; anything else brings the rest from the first stage. */
    val off: Set<Int> = emptySet(),
    /** A boss kind that comes in every stage, or -1. */
    val boss: Int = -1,
    val allBosses:Boolean=false,
    val infiniteGold:Boolean=false,
    val infiniteGems:Boolean=false,
    val tweaks: Map<Int, Tweak> = emptyMap(),
    /** Upgrade levels to start a trial run with, by upgrade id. */
    val upgrades: Map<Int, Int> = emptyMap(),
    /** Every enemy that comes in is elite. */
    val elites: Boolean = false,
    /** Perk ids to start a trial run with. */
    val perks: Set<Int> = emptySet(),
    val startStage: Int = 1,
    val startCoins: Int = 0,
    val invincible: Boolean = false,
    val noSpawns: Boolean = false,
    val speed: Float = 1f,
) {
    val active get() = this != Dev()

    /** Anything that changes how a run plays once it is going; a start stage or coins only matter at the start. */
    val changesTheRun get() = invincible || noSpawns || speed != 1f || off.isNotEmpty() || boss >= 0 || allBosses || elites || tweaks.values.any { it != Tweak() }

    fun tweak(kind: Int) = tweaks[kind] ?: Tweak()
}

/** One kind of enemy changed for a trial run: speed and health as multiples, and how much health each of its hits takes. */
data class Tweak(val speed: Float = 1f, val health: Float = 1f, val damage: Int = 1)

val DEV_SPEEDS = listOf(0.5f, 1f, 1.5f, 2f)
val TWEAK_SPEEDS = listOf(0.5f, 1f, 2f, 3f)
val TWEAK_HEALTH = listOf(0.5f, 1f, 2f, 5f, 10f)
val TWEAK_DAMAGE = listOf(1, 2, 3, 5)

private fun encodeTweaks(m: Map<Int, Tweak>) = m.entries.joinToString(";") { (k, t) -> "$k:${t.speed}:${t.health}:${t.damage}" }

private fun decodeTweaks(s: String?): Map<Int, Tweak> = s.orEmpty().split(';').mapNotNull { part ->
    val f = part.split(':')
    if (f.size != 4) return@mapNotNull null
    val k = f[0].toIntOrNull() ?: return@mapNotNull null
    k to Tweak(f[1].toFloatOrNull() ?: 1f, f[2].toFloatOrNull() ?: 1f, f[3].toIntOrNull() ?: 1)
}.toMap()

/** Presentation only. Presets never alter the fixed simulation or network rates. */
enum class FpsLimit(val label:String,val fps:Int){ THIRTY("30",30), SIXTY("60",60), NATIVE("Display",0) }
enum class EffectsQuality(val label:String,val particles:Int,val gridStep:Float){ LOW("Low",72,144f), MEDIUM("Medium",260,72f), HIGH("High",500,72f) }
enum class PerformancePreset(val label:String,val fps:FpsLimit,val effects:EffectsQuality,val audio:Boolean,val menuAudio:Boolean,val vibration:Boolean,val shotVibration:Boolean,val volume:Int){
    SAVER("Battery saver",FpsLimit.THIRTY,EffectsQuality.LOW,true,false,false,false,50),
    CONTROLLED("Controlled",FpsLimit.SIXTY,EffectsQuality.MEDIUM,true,true,true,false,75),
    HIGH("High quality",FpsLimit.NATIVE,EffectsQuality.HIGH,true,true,true,true,75);
    fun apply(s:Settings)=s.copy(fpsLimit=fps,effectsQuality=effects,sound=audio,menuSounds=menuAudio,vibration=vibration,shotVibration=shotVibration,soundVolume=volume)
    fun matches(s:Settings)=apply(s)==s
}

data class Settings(
    val difficulty: Difficulty = Difficulty.NORMAL,
    val stickSize: StickSize = StickSize.MEDIUM,
    val leftHanded: Boolean = false,
    val followStick: Boolean = true,
    val vibration: Boolean = true,
    val shotVibration: Boolean = true,
    val sound: Boolean = true,
    val showStats: Boolean = false,
    /** Ping and link type in co-op, top right. */
    val showLink: Boolean = true,
    /** Minutes between break reminders, 0 for off. */
    val breakEvery: Int = 0,
    val tutorialSeen: Boolean = false,
    val devUnlocked: Boolean = false,
    val dev: Dev = Dev(),
    val tankClass: CharacterDef = CharacterDef.BALANCED,
    val cosmeticOwned: Int = GarageCatalog.defaultMask,
    val tankLook: TankLook = TankLook(),
    val tankLoadouts: Map<TankEvolution,TankLoadout> = emptyMap(),
    val cameraZoom: Float = 1.60f,
    val soundVolume: Int = 75,
    val menuSounds: Boolean = true,
    val fpsLimit:FpsLimit=FpsLimit.SIXTY,
    val effectsQuality:EffectsQuality=EffectsQuality.MEDIUM,
    val nearbyBluetooth:Boolean=true,
    val nearbyWifi:Boolean=true,
    val nfcPairing:Boolean=true,
    val relayAddress:String="",
    val relayCertificatePin:String="",
    val allowInsecureRelay:Boolean=false,
    val rewardedContinues:Boolean=false,
    val battleLayout: Map<BattleButton,ButtonPlacement> = emptyMap(),
    val abilityTreeShop:Boolean=true, // Legacy preference retained; live shop always uses the map.
    val menuTheme: MenuTheme = MenuTheme.SPECTRUM,
    val screenShake: Boolean = true,
    val cosmeticParticles: Boolean = true,
)

/** Settings in one small preferences file. Writes happen off the main thread. */
class SettingsStore(context: Context,preferencesName:String="tessel") {
    private val prefs = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    private val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private val settingsFlow = MutableStateFlow(readSettings().let{if(dev.david.tessel.BuildConfig.DEBUG)it else it.copy(devUnlocked=false,dev=Dev(),allowInsecureRelay=false,relayCertificatePin="")})
    val settings: StateFlow<Settings> = settingsFlow

    fun update(change: (Settings) -> Settings) {
        val before=settingsFlow.value
        val requested=change(before)
        // A fingerprint never silently follows a changed URL.
        val raw=if(requested.relayAddress!=before.relayAddress)requested.copy(relayCertificatePin="") else requested
        val next=if(dev.david.tessel.BuildConfig.DEBUG)raw else raw.copy(devUnlocked=false,dev=Dev(),allowInsecureRelay=false,relayCertificatePin="")
        if (next == settingsFlow.value) return
        settingsFlow.value = next
        prefs.edit()
            .putString(KEY_DIFFICULTY, next.difficulty.name)
            .putString(KEY_STICK, next.stickSize.name)
            .putBoolean(KEY_LEFT, next.leftHanded)
            .putBoolean("stick_follow",next.followStick)
            .putBoolean(KEY_VIBRATION, next.vibration)
            .putBoolean(KEY_SHOT_VIBRATION, next.shotVibration)
            .putBoolean(KEY_SOUND, next.sound)
            .putInt("sound_volume", next.soundVolume.coerceIn(0,100))
            .putBoolean("menu_sounds", next.menuSounds)
            .putString("fps_limit",next.fpsLimit.name)
            .putBoolean("rewarded_continues",next.rewardedContinues)
            .putString("effects_quality",next.effectsQuality.name)
            .putBoolean("cosmetic_particles",next.cosmeticParticles)
            .putBoolean("screen_shake",next.screenShake)
            .putString("menu_theme", next.menuTheme.name)
            .putBoolean("ability_tree_shop",next.abilityTreeShop)
            .putBoolean("nearby_bluetooth",next.nearbyBluetooth)
            .putBoolean("nearby_wifi",next.nearbyWifi)
            .putBoolean("nfc_pairing",next.nfcPairing)
            .putString("relay_address",next.relayAddress)
            .putString("relay_certificate_pin",next.relayCertificatePin)
            .putBoolean("allow_insecure_relay",next.allowInsecureRelay)
            .putBoolean(KEY_STATS, next.showStats)
            .putBoolean(KEY_LINK, next.showLink)
            .putInt(KEY_BREAK, next.breakEvery)
            .putBoolean(KEY_TUTORIAL, next.tutorialSeen)
            .putBoolean(KEY_DEV_UNLOCKED, next.devUnlocked)
            .putString(KEY_DEV_OFF, next.dev.off.joinToString(","))
            .putInt(KEY_DEV_BOSS, next.dev.boss)
            .putBoolean("dev_all_bosses",next.dev.allBosses)
            .putBoolean("dev_infinite_gold",next.dev.infiniteGold)
            .putBoolean("dev_infinite_gems",next.dev.infiniteGems)
            .putString(KEY_DEV_TWEAKS, encodeTweaks(next.dev.tweaks))
            .putBoolean(KEY_DEV_ELITES, next.dev.elites)
            .putString(KEY_DEV_PERKS, next.dev.perks.joinToString(","))
            .putString(KEY_DEV_UPGRADES, next.dev.upgrades.entries.joinToString(";") { "${it.key}:${it.value}" })
            .putInt(KEY_DEV_STAGE, next.dev.startStage)
            .putInt(KEY_DEV_COINS, next.dev.startCoins)
            .putBoolean(KEY_DEV_INVINCIBLE, next.dev.invincible)
            .putBoolean(KEY_DEV_NO_SPAWNS, next.dev.noSpawns)
            .putFloat(KEY_DEV_SPEED, next.dev.speed)
            .putStringSet("battle_layout",ButtonPlacement.encode(next.battleLayout))
            .putString("tank_class", next.tankClass.name)
            .putInt("cosmetic_owned", next.cosmeticOwned)
            .putString("tank_look", next.tankLook.encode())
            .putStringSet("tank_loadouts", TankLoadout.encode(next.tankLoadouts))
            .putFloat("camera_zoom", next.cameraZoom)
            .apply()
    }

    private fun readSettings() = Settings(
        difficulty = enumOr(prefs.getString(KEY_DIFFICULTY, null), Difficulty.NORMAL),
        stickSize = enumOr(prefs.getString(KEY_STICK, null), StickSize.MEDIUM),
        leftHanded = prefs.getBoolean(KEY_LEFT, false),
        followStick = prefs.getBoolean("stick_follow",true),
        vibration = prefs.getBoolean(KEY_VIBRATION, true),
        shotVibration = prefs.getBoolean(KEY_SHOT_VIBRATION, true),
        sound = prefs.getBoolean(KEY_SOUND, true),
        soundVolume = prefs.getInt("sound_volume",75).coerceIn(0,100),
        menuSounds = prefs.getBoolean("menu_sounds",true),
        fpsLimit=enumOr(prefs.getString("fps_limit",null),FpsLimit.SIXTY),
        rewardedContinues=prefs.getBoolean("rewarded_continues",false),
        effectsQuality=enumOr(prefs.getString("effects_quality",null),EffectsQuality.MEDIUM),
        cosmeticParticles=prefs.getBoolean("cosmetic_particles",true),
        screenShake=prefs.getBoolean("screen_shake",true),
        menuTheme = enumOr(prefs.getString("menu_theme", null), MenuTheme.SPECTRUM),
        nearbyBluetooth=prefs.getBoolean("nearby_bluetooth",true),
        nearbyWifi=prefs.getBoolean("nearby_wifi",true),
        nfcPairing=prefs.getBoolean("nfc_pairing",true),
        relayAddress=prefs.getString("relay_address","").orEmpty().take(200),
        relayCertificatePin=if(dev.david.tessel.BuildConfig.DEBUG)prefs.getString("relay_certificate_pin","").orEmpty().take(160) else "",
        allowInsecureRelay=dev.david.tessel.BuildConfig.DEBUG&&prefs.getBoolean("allow_insecure_relay",false),
        abilityTreeShop=true, // Old installs cannot reopen the retired card shop.
        showStats = prefs.getBoolean(KEY_STATS, debuggable),
        showLink = prefs.getBoolean(KEY_LINK, true),
        breakEvery = prefs.getInt(KEY_BREAK, 0).coerceIn(0, MAX_BREAK_MINUTES),
        tutorialSeen = prefs.getBoolean(KEY_TUTORIAL, false),
        devUnlocked = dev.david.tessel.BuildConfig.DEBUG && prefs.getBoolean(KEY_DEV_UNLOCKED, true),
        battleLayout = ButtonPlacement.decode(prefs.getStringSet("battle_layout",emptySet()).orEmpty()),
        tankClass = enumOr(prefs.getString("tank_class", null), CharacterDef.BALANCED),
        cosmeticOwned = prefs.getInt("cosmetic_owned", GarageCatalog.defaultMask),
        tankLoadouts = TankLoadout.decode(prefs.getStringSet("tank_loadouts",emptySet()).orEmpty()),
        tankLook = TankLook.decode(prefs.getString("tank_look", null), prefs.getInt("cosmetic_owned", GarageCatalog.defaultMask)),
        cameraZoom = when(prefs.getFloat("camera_zoom", 1.60f)){1f->1f;1.25f,1.85f->1.85f;else->1.60f},
        dev = Dev(
            off = prefs.getString(KEY_DEV_OFF, null).orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet(),
            boss = prefs.getInt(KEY_DEV_BOSS, -1),
            allBosses=prefs.getBoolean("dev_all_bosses",false),
            infiniteGold=prefs.getBoolean("dev_infinite_gold",false),
            infiniteGems=prefs.getBoolean("dev_infinite_gems",false),
            tweaks = decodeTweaks(prefs.getString(KEY_DEV_TWEAKS, null)),
            elites = prefs.getBoolean(KEY_DEV_ELITES, false),
            perks = prefs.getString(KEY_DEV_PERKS, null).orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet(),
            upgrades = prefs.getString(KEY_DEV_UPGRADES, null).orEmpty().split(';').mapNotNull {
                val f = it.split(':')
                val id = f.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
                val n = f.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                id to n
            }.toMap(),
            startStage = prefs.getInt(KEY_DEV_STAGE, 1).coerceIn(1, 99),
            startCoins = prefs.getInt(KEY_DEV_COINS, 0).coerceAtLeast(0),
            invincible = prefs.getBoolean(KEY_DEV_INVINCIBLE, false),
            noSpawns = prefs.getBoolean(KEY_DEV_NO_SPAWNS, false),
            speed = prefs.getFloat(KEY_DEV_SPEED, 1f).takeIf { it in DEV_SPEEDS } ?: 1f,
        ),
    )

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val KEY_DIFFICULTY = "difficulty"
        const val KEY_STICK = "stick_size"
        const val KEY_LEFT = "left_handed"
        const val KEY_VIBRATION = "vibration"
        const val KEY_SHOT_VIBRATION = "shot_vibration"
        const val KEY_SOUND = "sound"
        const val KEY_STATS = "show_stats"
        const val KEY_LINK = "show_link"
        const val KEY_BREAK = "break_every"
        const val KEY_TUTORIAL = "tutorial_seen"
        const val KEY_DEV_UNLOCKED = "dev_unlocked_v2"
        const val KEY_DEV_OFF = "dev_off"
        const val KEY_DEV_BOSS = "dev_boss"
        const val KEY_DEV_TWEAKS = "dev_tweaks"
        const val KEY_DEV_UPGRADES = "dev_upgrades"
        const val KEY_DEV_ELITES = "dev_elites"
        const val KEY_DEV_PERKS = "dev_perks"
        const val KEY_DEV_STAGE = "dev_stage"
        const val KEY_DEV_COINS = "dev_coins"
        const val KEY_DEV_INVINCIBLE = "dev_invincible"
        const val KEY_DEV_NO_SPAWNS = "dev_no_spawns"
        const val KEY_DEV_SPEED = "dev_speed"
    }
}
