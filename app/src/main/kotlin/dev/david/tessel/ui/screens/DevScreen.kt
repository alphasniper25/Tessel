package dev.david.tessel.ui.screens

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

import android.content.Context
import dev.david.tessel.core.sim.ArsenalFrameStats
import dev.david.tessel.core.dev.EnemyTrial
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.sim.EnemyRoleCatalog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.SkillTree
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.UpgradeOffers
import dev.david.tessel.core.dev.DevScenario
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.audio.Synth
import dev.david.tessel.platform.game.ShopView
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.SolidColor
import dev.david.tessel.ui.components.NavRow
import dev.david.tessel.ui.components.PrimaryButton
import dev.david.tessel.platform.dev.LogExport
import dev.david.tessel.platform.store.DEV_SPEEDS
import dev.david.tessel.platform.store.Dev
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.BackButton
import dev.david.tessel.ui.components.Divider
import dev.david.tessel.ui.components.Group
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.components.SecondaryButton
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.components.ToggleRow
import dev.david.tessel.ui.components.focusRing
import dev.david.tessel.ui.components.pressScale
import dev.david.tessel.ui.theme.Corner
import dev.david.tessel.ui.theme.Space
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type

private val COINS = listOf(0, 500, 5_000, 50_000)

/**
 * Developer options. Everything that changes the game applies to solo runs
 * only, so a team never plays with it, and a run that used any of it is kept
 * out of saves and account progression.
 */
@Composable
fun DevScreen(
    settings: Settings,
    version: String,
    inRun: Boolean,
    onChange: ((Settings) -> Settings) -> Unit,
    onBreakNow: () -> Unit,
    onTutorial: () -> Unit,
    onStartRun: (Difficulty,DevScenario) -> Unit,
    onStartShop: (Difficulty,DevScenario)->Unit,
    onResult:(Difficulty,DevScenario,Boolean)->Unit,
    onSound:(Synth.Sound)->Unit,
    onHaptic:(Int)->Unit,
    liveShop:ShopView?=null,
    onWallet:(Int,Int)->Unit={_,_->},
    onCatalog:((Boolean)->Int)?=null,
    onMaxTanks:(()->Int)?=null,
    playtestProfile:Boolean=false,
    onSwitchProfile:(()->Unit)?=null,
    onResetProgress:(()->Boolean)?=null,
    backLabel:String="Settings",
    sandbox:Boolean=false,
    onCheckUpdates: (() -> Unit)? = null,
    equipmentLab: Boolean = false,
    onBack: () -> Unit,
    arsenalLedger: Ledger? = null,
    currentRun: dev.david.tessel.platform.game.RunSummary? = null,
    aiReadout: String? = null,
    onSpawnTrialEnemy: ((Int) -> Unit)? = null,
    developerCrateStore: dev.david.tessel.platform.store.ArsenalStore? = null,
    initialAccount: Boolean = false,
) {
    if (!BuildConfig.DEBUG) return
    val c = Theme.colors
    val context = LocalContext.current
    val dev = settings.dev
    fun change(next: (Dev) -> Dev) = onChange { it.copy(dev = next(it.dev)) }
    var exported by remember { mutableStateOf<String?>(null) }
    var difficulty by remember { mutableStateOf(settings.difficulty) }
    var character by remember { mutableStateOf(settings.tankClass) }
    var frame by remember { mutableStateOf(TankEvolution.BASIC) }
    var skillMask by remember { mutableStateOf(0L) }
    var health by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf(listOf(-1,-1,-1)) }
    var section by rememberSaveable { mutableStateOf(if (initialAccount) 1 else 0) }
    androidx.compose.runtime.LaunchedEffect(initialAccount) { if (initialAccount) section = 1 }
    var confirmSettingsReset by rememberSaveable { mutableStateOf(false) }
    var aiEnemy by rememberSaveable { mutableIntStateOf(0) }
    var aiOverlay by rememberSaveable { mutableStateOf(true) }
    fun setDeveloperEnabled(enabled: Boolean) {
        onChange { current ->
            if (enabled) current.copy(devUnlocked = true)
            else current.copy(devUnlocked = false, dev = Dev())
        }
    }
    androidx.compose.runtime.LaunchedEffect(frame){stock=stock.map{raw->if(CardCode.item(raw)>=0&&!Upgrades.offered(CardCode.item(raw),frame))-1 else raw}}
    fun scenario()=DevScenario(frame,skillMask,health.toIntOrNull()?:-1,stock,DevReward.NONE,character)

    Column(
        Modifier
            .fillMaxSize()
            .background(c.ground)
            .windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = Space.x4)) {
            BackButton(backLabel, onBack, Modifier.align(Alignment.CenterStart))
            Text("Developer Options", Type.headline, c.ink, Modifier.align(Alignment.Center))
            DepotAction(if (settings.devUnlocked) "DEV ON" else "DEV OFF", { setDeveloperEnabled(!settings.devUnlocked) },
                Modifier.align(Alignment.CenterEnd).width(78.dp).height(40.dp).testTag("developer-mode-status"),
                primary = settings.devUnlocked)
        }
        if (!settings.devUnlocked) {
            Text("Turn developer mode on to access sandbox tools.", Type.body, c.ink2, Modifier.padding(Space.x4))
            return@Column
        }
        if(inRun&&!sandbox)Text("Leave the normal run to start a developer sandbox.",Type.footnote,c.ink2,Modifier.padding(horizontal=Space.x4))
        Segmented(listOf("Combat", "Account", "Equipment lab", "Diagnostics"), section, { section = it },
            Modifier.fillMaxWidth().padding(horizontal = Space.x4))
        if (section == 2 && equipmentLab) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Space.x4), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((label, route) in listOf("Workshop" to "forge",
                    "Shop" to "market", "Challenges" to "challenges", "In-game upgrades" to "upgrades")) {
                    DepotAction(label, {
                        context.startActivity(android.content.Intent().setClassName(context,"dev.david.tessel.PreviewActivity")
                            .putExtra("tessel_preview",route))
                    }, Modifier.weight(1f).height(36.dp))
                }
            }
            Box(Modifier.weight(1f)) {
                ArsenalLab(settings.showStats, { enabled -> onChange { it.copy(showStats = enabled) } })
            }
            return@Column
        }
        val scroll = androidx.compose.runtime.key(section) { rememberScrollState() }
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.x4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 800.dp).fillMaxWidth().padding(top = Space.x2),
                verticalArrangement = Arrangement.spacedBy(Space.x3),
            ) {
                if (section == 1 && !inRun) {
                    if (developerCrateStore != null) DeveloperBulkCrates(developerCrateStore)
                    if (onSwitchProfile != null) {
                        if (playtestProfile) DepotAction("Return to main profile", onSwitchProfile,
                            Modifier.fillMaxWidth().height(40.dp), primary = true)
                        else Group("Equipment Crates") {
                            Column(Modifier.fillMaxWidth().padding(Space.x3), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Open test crates in the playtest profile. Its equipment, wallets and saves are separate.",
                                    Type.footnote, c.ink2)
                                DepotAction("Open playtest profile", onSwitchProfile, Modifier.fillMaxWidth().height(40.dp)
                                    .testTag("dev-crates-open-playtest"))
                            }
                        }
                    }
                }
                if (section == 1 && onMaxTanks != null && !inRun) {
                    DeveloperTankUnlock(onMaxTanks, if (playtestProfile) "playtest profile" else "main profile",
                        Modifier.fillMaxWidth().height(40.dp))
                }
                if(section == 0 && (!inRun||sandbox)){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        PrimaryButton("Open Shop Preview",{onStartShop(difficulty,scenario())},Modifier.weight(1f))
                        SecondaryButton("Try a Run With These",{onStartRun(difficulty,scenario())},Modifier.weight(1f))
                    }
                    DepotAction("Cataclysm prototype", {
                        onStartRun(Difficulty.IMPOSSIBLE, scenario().copy(cataclysm = true))
                    }, Modifier.fillMaxWidth().height(40.dp).testTag("cataclysm-prototype"))
                    Column(Modifier.testTag("boss-rehearsal")) {
                        BossPracticeControls(difficulty, { difficulty = it }, onStartRun, grid = arsenalLedger != null)
                    }
                    Group("Enemy AI rehearsal") {
                        Column(Modifier.padding(Space.x3), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                SmallButton("Previous", { aiEnemy = (aiEnemy + Bestiary.size - 1) % Bestiary.size })
                                FitText("${Bestiary.of(aiEnemy).name} · ${EnemyRoleCatalog.role(aiEnemy).label}",
                                    14f, c.ink, Modifier.weight(1f).testTag("ai-enemy-selected"), true)
                                SmallButton("Next", { aiEnemy = (aiEnemy + 1) % Bestiary.size })
                            }
                            Segmented(Difficulty.entries.map { it.label }, difficulty.ordinal,
                                { difficulty = Difficulty.entries[it] }, Modifier.testTag("ai-rehearsal-difficulty"))
                            ToggleRow("AI target and movement overlay", aiOverlay, { aiOverlay = it })
                            if (aiOverlay) FitText("Teal · Steering   Amber · Dodge   Violet · Predicted target",
                                11f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                DepotAction("Rehearse enemy", {
                                    onStartRun(difficulty, DevScenario(frame = frame, character = character,
                                        enemyTrial = EnemyTrial(enemyType = aiEnemy, showDiagnostics = aiOverlay)))
                                }, Modifier.weight(1f).height(40.dp).testTag("ai-rehearse-enemy"))
                                DepotAction("Zero-upgrade campaign", {
                                    onStartRun(difficulty, DevScenario(enemyTrial = EnemyTrial(showDiagnostics = aiOverlay)))
                                }, Modifier.weight(1f).height(40.dp).testTag("ai-zero-upgrade"))
                            }
                            if (onSpawnTrialEnemy != null) {
                                DepotAction("Spawn selected enemy", { onSpawnTrialEnemy(aiEnemy) },
                                    Modifier.fillMaxWidth().height(40.dp).testTag("ai-spawn-enemy"))
                            }
                        }
                    }
                }
                if(section == 1 && !inRun){
                    if (arsenalLedger != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DepotWallet(DepotCurrency.GOLD, arsenalLedger)
                            DepotWallet(DepotCurrency.GEMS, arsenalLedger)
                        }
                    }
                    Group("Test wallet",footer="Debug only. Unlimited spending does not change the stored balances. Unlocks purchased during testing stay on this test account. Turn off to restore normal balances."){
                        val scope=rememberCoroutineScope()
                        var busy by remember{mutableStateOf(false)}
                        var status by remember{mutableStateOf("")}
                        var confirming by rememberSaveable{mutableStateOf(false)}
                        if (onCatalog != null) {
                            ActionLine("Buy all","Max all shop items, abilities, tank levels and research. Prestige the passive tree and every tank to the cap.",!busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        val n = withContext(Dispatchers.IO) { onCatalog(true) }
                                        status = when {
                                            n < 0 -> "Changes could not be saved"
                                            n == 0 -> "Already complete"
                                            else -> "$n unlocks saved"
                                        }
                                    } finally { busy = false }
                                }
                            }
                        }
                        ToggleRow("Infinite Gold",dev.infiniteGold,{v->change{it.copy(infiniteGold=v)}})
                        ToggleRow("Infinite Gems",dev.infiniteGems,{v->change{it.copy(infiniteGems=v)}})
                        if (onResetProgress != null) {
                            if (!confirming) {
                                ActionLine("Reset progression","Restart player XP, tank research and the passive skill tree.",!busy) {
                                    status=""
                                    confirming=true
                                }
                            } else {
                                Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                    Text("Reset progression?",Type.subhead,c.ink)
                                    Text("This clears player and tank XP, tank discoveries, abilities, stat upgrades and prestige. You keep your Gold, Gems, cosmetics, rewards and saved runs.",Type.footnote,c.ink2)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        SecondaryButton("Cancel",{confirming=false},Modifier.weight(1f))
                                        SecondaryButton("Confirm reset",{
                                            if(!busy) {
                                                busy=true
                                                confirming=false
                                                scope.launch {
                                                    try {
                                                        val saved=withContext(Dispatchers.IO){onResetProgress()}
                                                        status=if(saved) "Progress reset. Start a new run." else "Reset could not be saved."
                                                    } finally {busy=false}
                                                }
                                            }
                                        },Modifier.weight(1f),tint=c.danger)
                                    }
                                }
                            }
                        }
                        if(status.isNotEmpty())Text(status,Type.footnote,c.ink2)
                        if(status.startsWith("Progress reset") && (dev.infiniteGold || dev.infiniteGems))
                            Text("Turn off both infinite wallet switches to earn XP in a new run.",Type.footnote,c.ink2)
                    }
                }
                if (section == 0) {
                if(liveShop?.devPreview==true){
                    Group("Live shop state",footer="Updates the currently open test shop, without restarting it."){
                        var coins by remember(liveShop.coins){mutableStateOf(liveShop.coins.toString())}
                        var hp by remember(liveShop.hp){mutableStateOf(liveShop.hp.toString())}
                        Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Text("Coins",Type.subhead,c.ink);NumberEntry(coins,{coins=it},Modifier.fillMaxWidth())
                            Text("HP / ${liveShop.maxHp}",Type.subhead,c.ink);NumberEntry(hp,{hp=it},Modifier.fillMaxWidth())
                            PrimaryButton("Apply live wallet & HP",{onWallet(coins.toIntOrNull()?:0,hp.toIntOrNull()?:1)},Modifier.fillMaxWidth())
                        }
                    }
                }
                Group(
                    "Solo Trial",
                    footer = "These only reach an explicit developer trial or shop preview. Play on the home screen is always a normal run. A team never gets them. A trial run is not saved, not counted and not in the logbook.",
                ) {
                    Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text("Difficulty",Type.subhead,c.ink)
                        Segmented(Difficulty.entries.map{it.label},difficulty.ordinal,{difficulty=Difficulty.entries[it]})
                        Text("Starting passive",Type.subhead,c.ink)
                        Segmented(CharacterDef.entries.map{it.label},character.ordinal,{character=CharacterDef.entries[it]})
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = Space.x4, vertical = Space.x2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Start Stage", Type.body, c.ink)
                            Text("Skips the shops before it. New runs.", Type.footnote, c.ink3)
                        }
                        Nudge("-5") { change { it.copy(startStage = (it.startStage - 5).coerceAtLeast(1)) } }
                        Nudge("-1") { change { it.copy(startStage = (it.startStage - 1).coerceAtLeast(1)) } }
                        NumberEntry(dev.startStage.toString(),{raw->raw.toIntOrNull()?.let{v->change{it.copy(startStage=v.coerceIn(1,50))}}},Modifier.width(58.dp))
                        Nudge("+1") { change { it.copy(startStage = (it.startStage + 1).coerceAtMost(50)) } }
                        Nudge("+5") { change { it.copy(startStage = (it.startStage + 5).coerceAtMost(50)) } }
                    }
                    Divider()
                    Column(Modifier.padding(horizontal = Space.x4, vertical = Space.x3)) {
                        Text("Start Coins", Type.body, c.ink)
                        Spacer(Modifier.height(Space.x2))
                        NumberEntry(dev.startCoins.toString(),{raw->change{it.copy(startCoins=(raw.toIntOrNull()?:0).coerceIn(0,100_000_000))}},Modifier.fillMaxWidth())
                        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            COINS.forEach{n->SecondaryButton(n.toString(),{change{it.copy(startCoins=n)}},Modifier.weight(1f))}
                        }
                    }
                    Divider()
                    ToggleRow("Invincible", dev.invincible, { v -> change { it.copy(invincible = v) } }, detail = "Hits still show, but cost no health.")
                    Divider()
                    ToggleRow("No Enemies", dev.noSpawns, { v -> change { it.copy(noSpawns = v) } }, detail = "Nothing spawns. The stage clock still runs.")
                    Divider()
                    Column(Modifier.padding(horizontal = Space.x4, vertical = Space.x3)) {
                        Text("Game Speed", Type.body, c.ink)
                        Spacer(Modifier.height(Space.x2))
                        Segmented(
                            options = DEV_SPEEDS.map { if (it == 1f) "1x" else "${it}x".replace(".0x", "x") },
                            selected = DEV_SPEEDS.indexOf(dev.speed).coerceAtLeast(0),
                            onSelect = { i -> change { it.copy(speed = DEV_SPEEDS[i]) } },
                        )
                    }
                }

                Group("Elites and Perks", footer = "Elites: every enemy that comes is elite. Perks: taken at the start of a trial run.") {
                    ToggleRow("Elite Enemies", dev.elites, { v -> change { it.copy(elites = v) } })
                    for (k in Perks.bossCards) {
                        Divider()
                        ToggleRow(
                            Perks.of(k).name,
                            k in dev.perks,
                            { v -> change { it.copy(perks = if (v) it.perks + k else it.perks - k) } },
                            detail = Perks.of(k).blurb,
                        )
                    }
                }

                Group("Starting Upgrades", footer = "Levels a trial run begins with. Only for Try a Run With These.") {
                    SecondaryButton("Set all to zero",{change{it.copy(upgrades=emptyMap())}},Modifier.fillMaxWidth().padding(Space.x3))
                    for (id in 0 until Upgrades.count) {
                        val def = Upgrades.of(id)
                        val level = dev.upgrades[id] ?: 0
                        fun set(n: Int) = change {
                            val v = n.coerceIn(0, def.maxLevel)
                            it.copy(upgrades = if (v == 0) it.upgrades - id else it.upgrades + (id to v))
                        }
                        if (id > 0) Divider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = Space.x4, vertical = Space.x2),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(def.name, Type.body, c.ink)
                                Text(def.blurb, Type.footnote, c.ink3, maxLines = 1)
                            }
                            Nudge("0") { set(0) }
                            Nudge("-1") { set(level - 1) }
                            NumberEntry(level.toString(),{set(it.toIntOrNull()?:0)},Modifier.width(58.dp))
                            Nudge("+1") { set(level + 1) }
                            Nudge("Max") { set(def.maxLevel) }
                        }
                    }
                }



                Group("Tank & scenario",footer="All settings on this page apply only to an unrecorded solo sandbox."){
                    Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text("Starting frame · ${frame.label}",Type.headline,c.ink)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            for(f in TankEvolution.entries)SecondaryButton(f.label,{frame=f},tint=if(f==frame)c.accent else c.ink)
                        }
                        Text("Starting HP (blank = full)",Type.footnote,c.ink2)
                        NumberEntry(health,{health=it},Modifier.fillMaxWidth())
                    }
                    Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text("Shop preview stock",Type.headline,c.ink)
                        for(slot in 0..2){
                            val raw=stock[slot];val id=CardCode.item(raw)
                            var defaultRarity by remember(slot,frame){mutableStateOf(CardRarity.COMMON)}
                            val rarity=if(id>=0)CardCode.tier(raw) else defaultRarity
                            if(id>=0&&!Upgrades.availableAt(id,dev.startStage))Text("This card requires stage "+Upgrades.firstStage(id)+". Increase Start Stage to buy it.",Type.footnote,c.danger)
                            Text("Offer ${slot+1}: "+if(id<0)"Random" else Upgrades.cardName(id,frame)+" · "+CardCode.tier(raw).label,Type.subhead,if(id<0)c.ink2 else c.accent)
                            Segmented(CardRarity.entries.map{it.label},rarity.ordinal,{i->
                                defaultRarity=CardRarity.entries[i]
                                if(id>=0)stock=stock.toMutableList().also{it[slot]=CardCode.pack(id,defaultRarity)}
                            })
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                SecondaryButton("Random",{stock=stock.toMutableList().also{it[slot]=-1}},tint=if(id<0)c.accent else c.ink)
                                for(u in (0 until Upgrades.count).filter{Upgrades.offered(it,frame)})SecondaryButton(Upgrades.cardName(u,frame),{
                                    stock=stock.toMutableList().also{a->
                                        for(i in a.indices)if(CardCode.item(a[i])==u)a[i]=-1
                                        a[slot]=CardCode.pack(u,rarity)
                                    }
                                },tint=if(id==u)c.accent else c.ink)
                            }
                        }
                    }
                }
                Group("Skill ownership",footer="Choose any node for a sandbox, even if its prerequisites are not owned."){
                    Row(Modifier.padding(Space.x3),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        SecondaryButton("All skills",{skillMask=SkillGraph.MASK},Modifier.weight(1f))
                        SecondaryButton("Clear skills",{skillMask=0L},Modifier.weight(1f))
                    }
                    for(n in SkillGraph.nodes){
                        ToggleRow(n.name,SkillGraph.owns(skillMask,n.id),{v->skillMask=if(v)skillMask or SkillGraph.bit(n.id) else skillMask and SkillGraph.bit(n.id).inv()},detail=n.description)
                    }
                }
                Group("Enemies and bosses"){
                    DevEnemyOptions(settings,onChange)
                }
                }
                if (section == 3) {
                    if (aiReadout != null) Group("Enemy AI diagnostics") {
                        Text(aiReadout, Type.body, c.ink, Modifier.padding(Space.x3).testTag("ai-rehearsal-metrics"))
                    }
                    val projection = remember(frame, skillMask, character, difficulty) {
                        ArsenalFrameStats.forFrame(
                            frame, core = skillMask, character = character, difficulty = difficulty,
                        )
                    }
                    Group("Damage and modifiers") {
                        Column(Modifier.padding(Space.x3), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val pilot = currentRun?.you
                            if (currentRun != null && pilot != null) {
                                val dps = pilot.damage.toFloat() / currentRun.seconds.coerceAtLeast(1)
                                Text("Damage dealt · ${pilot.damage}", Type.body, c.ink)
                                Text("Run average · ${"%.1f".format(java.util.Locale.US, dps)} damage/s", Type.body, c.ink)
                            } else {
                                Text("${frame.label} · Trial starting stats", Type.subhead, c.ink)
                                for (stat in projection.primary) Text("${stat.label} · ${stat.value}", Type.body, c.ink2)
                            }
                            val abilities = SkillGraph.nodes.filter { SkillGraph.owns(currentRun?.skillNodes ?: skillMask, it.id) }
                            val gear = currentRun?.arsenal
                            val modifiers = abilities.map { it.name } + currentRun?.perks.orEmpty() +
                                gear?.activeEquipment.orEmpty() + gear?.activePassives.orEmpty()
                            Text(modifiers.joinToString(" · ").ifEmpty { "No active modifiers" }, Type.footnote, c.ink2)
                        }
                    }
                Group("Screen & feedback tests"){
                    if(!inRun||sandbox){
                        Row(Modifier.padding(Space.x3),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            SecondaryButton("Victory screen",{onResult(difficulty,scenario(),true)},Modifier.weight(1f))
                            SecondaryButton("Defeat screen",{onResult(difficulty,scenario(),false)},Modifier.weight(1f))
                        }
                    }
                    Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(5.dp)){
                        Text("Audio cues",Type.headline,c.ink)
                        for(row in Synth.Sound.entries.chunked(3)){
                            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                for(sound in row)SecondaryButton(sound.name.replace('_',' '),{onSound(sound)},Modifier.weight(1f))
                                repeat(3-row.size){Spacer(Modifier.weight(1f))}
                            }
                        }
                        Text("Haptic feedback",Type.headline,c.ink)
                        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                            SecondaryButton("Shot",{onHaptic(0)},Modifier.weight(1f))
                            SecondaryButton("Hit",{onHaptic(1)},Modifier.weight(1f))
                            SecondaryButton("Down",{onHaptic(2)},Modifier.weight(1f))
                        }
                        Text("Audio and vibration respect your current settings.",Type.caption,c.ink2)
                    }
                }
                DepotAction(if(settings.showStats) "FPS / frame time · ON" else "FPS / frame time",
                    { onChange { it.copy(showStats = !it.showStats) } }, Modifier.fillMaxWidth().height(40.dp))
                }
                if (section == 2) {
                    Text("Return Home to use disposable equipment previews.", Type.footnote, c.ink2)
                }
                if (section == 3) {
                Group("Tools", footer = exported) {
                    if (onCheckUpdates != null) {
                        ActionLine("Check for Updates", "Check the selected GitHub release channel.") { onCheckUpdates() }
                        Divider()
                    }
                    TelemetryControls()
                    ActionLine("Export Log", "Writes a text file and opens the share sheet.") {
                        exported = exportLog(context, settings, version)
                    }
                    Divider()
                    ActionLine("Break Reminder Now", if (inRun) "Pauses the run with the reminder card." else "Only while a run is on.", enabled = inRun) { onBreakNow() }
                    Divider()
                    ActionLine("Open Tutorial", "Starts the practice, also from here.", enabled = !inRun) { onTutorial() }
                    Divider()
                    ActionLine("Show Welcome Prompt Again", "Offers the tutorial the way a new install does.") {
                        onChange { it.copy(tutorialSeen = false) }
                    }
                }
                }

                if (section == 1) Group("Reset", footer = "Restore developer settings to their defaults.") {
                    Column(Modifier.padding(Space.x3)) {
                        SecondaryButton("Reset Developer Settings", { confirmSettingsReset = true }, Modifier.fillMaxWidth(), tint = c.danger)
                    }
                }
                Spacer(Modifier.height(Space.x4))
            }
        }
    }
    if (confirmSettingsReset) Dialog(onDismissRequest = { confirmSettingsReset = false }) {
        Column(Modifier.depotPanel().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Restore developer settings?", Type.headline, c.ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("Cancel", { confirmSettingsReset = false })
                SmallButton("Reset settings", {
                    change { Dev() }
                    frame=TankEvolution.BASIC;skillMask=0L;health="";stock=listOf(-1,-1,-1)
                    confirmSettingsReset = false
                }, active = true)
            }
        }
    }
}

@Composable
internal fun DeveloperTankUnlock(
    unlock: () -> Int,
    profileName: String,
    modifier: Modifier,
    compact: Boolean = false,
) {
    val c = Theme.colors
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    DepotAction(
        if (compact) "Max tanks" else "Unlock all tanks & abilities",
        { result = null; confirming = true },
        modifier.testTag(if (compact) "max-tank-tree" else "developer-unlock-tanks"),
    )
    if (confirming) Dialog(onDismissRequest = { if (!busy) confirming = false }) {
        Column(
            Modifier.widthIn(max = 380.dp).depotPanel().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FitText("Unlock all tanks & abilities", 19f, c.ink, Modifier.fillMaxWidth(), true)
            val summary = result ?: if (busy) "Saving tank progression…"
                else "Unlocks all tanks and abilities and maxes levels, prestige and stat ranks on the $profileName." +
                    if (profileName == "playtest profile") "" else " To keep your main progress separate, switch to the playtest profile first."
            FitText(summary, 14f, c.ink2, Modifier.fillMaxWidth(), maxLines = 5)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallButton(if (result == null) "Cancel" else "Close", { confirming = false },
                    Modifier.weight(1f), enabled = !busy)
                if (result == null) SmallButton("Confirm unlock", {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                result = when (withContext(Dispatchers.IO) { unlock() }) {
                                    -1 -> "Tank progression could not be saved. Return Home and try again."
                                    0 -> "Tank progression is already complete."
                                    else -> "Tank progression saved to the $profileName."
                                }
                            } finally { busy = false }
                        }
                    }
                }, Modifier.weight(1f).testTag("confirm-developer-unlock-tanks"), enabled = !busy, active = true)
            }
        }
    }
}

private fun exportLog(context: Context, settings: Settings, version: String): String =
    runCatching {
        val file = LogExport.write(context, settings, version)
        LogExport.share(context, file)
        "Saved as ${file.name} in the app's files folder."
    }.getOrElse { "Could not write the log: ${it.message}" }

@Composable
private fun ActionLine(title: String, detail: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Theme.colors
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .focusRing(source, corner = 0.dp)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = Space.x4, vertical = Space.x2),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, Type.body, if (enabled) c.ink else c.ink3)
        Text(detail, Type.footnote, c.ink3)
    }
}

@Composable
private fun Nudge(label: String, onClick: () -> Unit) {
    val c = Theme.colors
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .padding(start = Space.x1)
            .pressScale(source)
            .width(44.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(Corner.chip))
            .background(c.track)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, Type.subhead.merge(Type.numbers), c.ink, maxLines = 1)
    }
}

/** Numeric sandbox controls are intentionally bounded by the game-thread setters. */
@Composable
private fun NumberEntry(value:String,onChange:(String)->Unit,modifier:Modifier=Modifier){
    val c=Theme.colors
    BasicTextField(value,{raw->onChange(raw.filter{it.isDigit()}.take(9))},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
        textStyle=Type.body.copy(color=c.ink),cursorBrush=SolidColor(c.accent),
        modifier=modifier.clip(RoundedCornerShape(8.dp)).background(c.track).padding(8.dp))
}
