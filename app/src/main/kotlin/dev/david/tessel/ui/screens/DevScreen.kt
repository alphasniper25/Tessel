package dev.david.tessel.ui.screens

import android.content.Context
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
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.SkillTree
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.CardMission
import dev.david.tessel.core.dev.DevScenario
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.core.content.Difficulty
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
import dev.david.tessel.platform.net.RelayTransport
import dev.david.tessel.platform.net.RelayCertificate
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
 * out of the saves, the history and the logbook.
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
    onCredits:(Int,Int)->Unit={_,_->},
    backLabel:String="Settings",
    sandbox:Boolean=false,
    onBack: () -> Unit,
) {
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
    var reward by remember { mutableStateOf(DevReward.AUTO) }
    var allMissions by remember { mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(frame){stock=stock.map{raw->if(CardCode.item(raw)>=0&&!Upgrades.offered(CardCode.item(raw),frame))-1 else raw}}
    fun scenario()=DevScenario(frame,skillMask,health.toIntOrNull()?:-1,stock,reward,allMissions,character)

    Column(
        Modifier
            .fillMaxSize()
            .background(c.ground)
            .windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = Space.x4)) {
            BackButton(backLabel, onBack, Modifier.align(Alignment.CenterStart))
            Text("Developer Options", Type.headline, c.ink, Modifier.align(Alignment.Center))
        }
        if(!inRun||sandbox){
            Row(Modifier.fillMaxWidth().padding(horizontal=Space.x4,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                PrimaryButton("Open Shop Preview",{onStartShop(difficulty,scenario())},Modifier.weight(1f))
                SecondaryButton("Try a Run With These",{onStartRun(difficulty,scenario())},Modifier.weight(1f))
            }
        }else Text("Leave the normal run to start a developer sandbox.",Type.footnote,c.ink2,Modifier.padding(horizontal=Space.x4))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.x6),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(top = Space.x2),
                verticalArrangement = Arrangement.spacedBy(Space.x6),
            ) {
                if(!inRun){
                    Group("Multiplayer server",footer="Self-signed HTTPS: paste the SHA-256 fingerprint from Hermes once. No CA or domain needed. HTTP is unencrypted; private testing only."){
                        var probe by remember(settings.relayAddress,settings.allowInsecureRelay,settings.relayCertificatePin){mutableStateOf("Not tested")}
                        Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Text("Server URL",Type.subhead,c.ink)
                            BasicTextField(settings.relayAddress,{v->onChange{it.copy(relayAddress=v.trim().take(200))}},singleLine=true,textStyle=Type.subhead.copy(color=c.ink),cursorBrush=SolidColor(c.accent),
                                modifier=Modifier.fillMaxWidth().depotPanel(c.raised).padding(10.dp),decorationBox={inner->if(settings.relayAddress.isBlank())Text("https://host/tessel",Type.footnote,c.ink3);inner()})
                            Text("Self-signed certificate fingerprint (optional)",Type.subhead,c.ink)
                            BasicTextField(settings.relayCertificatePin,{v->onChange{it.copy(relayCertificatePin=v.take(160))}},singleLine=true,textStyle=Type.footnote.copy(color=c.ink),cursorBrush=SolidColor(c.accent),
                                modifier=Modifier.fillMaxWidth().depotPanel(c.raised).padding(10.dp),decorationBox={inner->if(settings.relayCertificatePin.isBlank())Text("Paste SHA-256 from Hermes",Type.footnote,c.ink3);inner()})
                            Text(if(settings.relayCertificatePin.isBlank())"Standard HTTPS trust (no pin)" else if(RelayCertificate.normalize(settings.relayCertificatePin)!=null)"Certificate fingerprint set · verify with server operator" else "Fingerprint must contain 64 hex digits",Type.footnote,if(settings.relayCertificatePin.isNotBlank()&&RelayCertificate.normalize(settings.relayCertificatePin)==null)c.danger else c.ink2)
                            ToggleRow("Allow unencrypted HTTP test",settings.allowInsecureRelay,{v->onChange{it.copy(allowInsecureRelay=v)}},detail="Debug only. Room codes and gameplay can be intercepted. Prefer private VPN or trusted HTTPS.")
                            val endpoint=RelayTransport.endpoint(settings.relayAddress,settings.allowInsecureRelay)
                            PrimaryButton("Test server",{
                                probe="Checking…"
                                RelayTransport.probe(settings.relayAddress,settings.allowInsecureRelay,settings.relayCertificatePin){_,message->android.os.Handler(android.os.Looper.getMainLooper()).post{probe=message}}
                            },Modifier.fillMaxWidth(),enabled=endpoint!=null&&(settings.relayCertificatePin.isBlank()||RelayCertificate.normalize(settings.relayCertificatePin)!=null))
                            Text(probe,Type.footnote,c.ink2)
                        }
                    }
                }
                if(!inRun){
                    Group("Test wallet credits",footer="Debug account only. Adds local test Gold and Gems; does not award campaign score or change server data."){
                        var gold by rememberSaveable{mutableStateOf("1000")}
                        var gems by rememberSaveable{mutableStateOf("20")}
                        var message by remember{mutableStateOf("")}
                        Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            Text("Gold to add",Type.subhead,c.coin)
                            NumberEntry(gold,{gold=it},Modifier.fillMaxWidth())
                            Text("Gems to add",Type.subhead,c.accent)
                            NumberEntry(gems,{gems=it},Modifier.fillMaxWidth())
                            PrimaryButton("Grant test credits",{
                                val g=(gold.toIntOrNull()?:0).coerceIn(0,1000000);val m=(gems.toIntOrNull()?:0).coerceIn(0,100000)
                                onCredits(g,m);message="Added $g Gold and $m Gems"
                            },Modifier.fillMaxWidth(),enabled=(gold.toIntOrNull()?:0)>0||(gems.toIntOrNull()?:0)>0)
                            if(message.isNotEmpty())Text(message,Type.footnote,c.accent)
                        }
                    }
                }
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
                    for (k in 0 until SkillTree.ORIGINAL_PERKS) {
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
                    ToggleRow("All mission cards unlocked",allMissions,{allMissions=it})
                    Column(Modifier.padding(Space.x3),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text("Shop reward / evolution",Type.headline,c.ink)
                        Text("Normal uses the selected stage; None opens a plain shop. Evolution forces a valid evolution choice where available.",Type.footnote,c.ink2)
                        Segmented(DevReward.entries.map{it.label},reward.ordinal,{reward=DevReward.entries[it]})
                        val evolutionNames=TankEvolution.options(frame,dev.startStage).map{it.label}
                        if(reward==DevReward.EVOLUTION)Text(if(evolutionNames.isEmpty())"This frame has no further evolution. Select another starting frame." else "Preview choices: "+evolutionNames.joinToString(" · "),Type.footnote,c.accent)
                        for(slot in 0..2){
                            val raw=stock[slot];val id=CardCode.item(raw)
                            var defaultRarity by remember(slot,frame){mutableStateOf(CardRarity.COMMON)}
                            val rarity=if(id>=0)CardCode.tier(raw) else defaultRarity
                            if(id>=0&&!Upgrades.availableAt(id,dev.startStage))Text("This card requires stage "+Upgrades.firstStage(id)+". Increase Start Stage to buy it.",Type.footnote,c.danger)
                            Text("Offer ${slot+1}: "+if(id<0)"Random" else Upgrades.cardName(id,frame)+" · "+CardCode.tier(raw).label,Type.subhead,if(id<0)c.ink2 else c.accent)
                            Segmented(CardRarity.entries.map{it.label},rarity.ordinal,{i->
                                defaultRarity=CardRarity.entries[i]
                                if(id>=0)stock=stock.toMutableList().also{it[slot]=CardCode.pack(id,CardMission.forUpgrade(id)?.rarity?:defaultRarity)}
                            })
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                SecondaryButton("Random",{stock=stock.toMutableList().also{it[slot]=-1}},tint=if(id<0)c.accent else c.ink)
                                for(u in (0 until Upgrades.count).filter{Upgrades.offered(it,frame)})SecondaryButton(Upgrades.cardName(u,frame),{
                                    stock=stock.toMutableList().also{a->
                                        for(i in a.indices)if(CardCode.item(a[i])==u)a[i]=-1
                                        a[slot]=CardCode.pack(u,CardMission.forUpgrade(u)?.rarity?:rarity)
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
                Group("Tools", footer = exported) {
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

                Group("Reset", footer = "Reset puts every option above back to normal. Turn off developer mode to hide this page.") {
                    Row(Modifier.padding(Space.x3), horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                        SecondaryButton("Reset Developer Settings", { change { Dev() };frame=TankEvolution.BASIC;skillMask=0L;health="";stock=listOf(-1,-1,-1);reward=DevReward.AUTO;allMissions=true }, Modifier.weight(1f), tint = c.danger)
                        SecondaryButton("Turn off", { onChange { it.copy(devUnlocked = false, dev = Dev()) }; onBack() }, Modifier.width(96.dp))
                    }
                }
                Spacer(Modifier.height(Space.x4))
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
