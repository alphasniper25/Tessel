package dev.david.tessel.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.testTag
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.net.LobbyStatus
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.DuelSetup
import dev.david.tessel.platform.net.CoopLobby
import dev.david.tessel.platform.net.FoundGame
import dev.david.tessel.platform.net.LobbyState
import dev.david.tessel.platform.net.NfcState
import dev.david.tessel.platform.net.Readiness
import dev.david.tessel.platform.net.TapReader
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.ui.components.BackButton
import dev.david.tessel.ui.components.Divider
import dev.david.tessel.ui.components.Group
import dev.david.tessel.ui.components.NavRow
import dev.david.tessel.ui.components.PrimaryButton
import dev.david.tessel.ui.components.SecondaryButton
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.components.ToggleRow
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.components.pressScale
import dev.david.tessel.ui.theme.Corner
import dev.david.tessel.ui.theme.Space
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type
import kotlinx.coroutines.delay

/** Combined P01/P02: the same connection hub for local and TLS relay sessions. */
@Composable
fun LobbyScreen(lobby:CoopLobby,state:LobbyState,saved:Checkpoint?,settings:Settings,onBack:()->Unit,
    onChange:((Settings)->Settings)->Unit={}){
    AdaptiveMenu{
        UnifiedMultiplayerHub(lobby,state,saved,settings,onBack,onChange)
    }
}
@Composable
private fun UnifiedMultiplayerHub(lobby:CoopLobby,state:LobbyState,saved:Checkpoint?,settings:Settings,onBack:()->Unit,onChange:((Settings)->Settings)->Unit){
    val c=Theme.colors;val context=LocalContext.current
    var online by rememberSaveable{mutableStateOf(lobby.isRelay)}
    val allowHttp=dev.david.tessel.BuildConfig.DEBUG&&settings.devUnlocked&&settings.allowInsecureRelay
    val pin=if(dev.david.tessel.BuildConfig.DEBUG)settings.relayCertificatePin else ""
    var missing by remember{mutableStateOf(Readiness.missingPermissions(context))}
    var bluetooth by remember{mutableStateOf(Readiness.bluetoothOn(context))}
    var wifi by remember{mutableStateOf(Readiness.wifiOn(context))}
    var location by remember{mutableStateOf(Readiness.locationOk(context))}
    var nfc by remember{mutableStateOf(TapReader.state(context))}
    var network by remember{mutableStateOf(Readiness.internet(context))}
    val services=remember{Readiness.playServices(context)}
    var room by rememberSaveable{mutableStateOf("")}
    var probe by remember(settings.relayAddress,allowHttp,pin){mutableStateOf("Not connected")}
    var verified by remember(settings.relayAddress,allowHttp,pin){mutableStateOf(false)}
    var probing by remember(settings.relayAddress,allowHttp,pin){mutableStateOf(false)}
    val currentAddress by androidx.compose.runtime.rememberUpdatedState(settings.relayAddress)
    val currentPin by androidx.compose.runtime.rememberUpdatedState(pin)
    val currentAllowHttp by androidx.compose.runtime.rememberUpdatedState(allowHttp)
    val currentProbe by androidx.compose.runtime.rememberUpdatedState<(Boolean,String)->Unit>({ok,detail->verified=ok;probe=detail;probing=false})
    val main=remember{android.os.Handler(android.os.Looper.getMainLooper())}
    LaunchedEffect(Unit){
        while(true){
            missing=Readiness.missingPermissions(context);bluetooth=Readiness.bluetoothOn(context);wifi=Readiness.wifiOn(context);location=Readiness.locationOk(context);nfc=TapReader.state(context)
            network=Readiness.internet(context)
            delay(1000)
        }
    }
    LaunchedEffect(network){if(!network.canAttempt){verified=false;probe=network.detail;probing=false}else if(probe.startsWith("No active network"))probe="Not connected · retry"}
    LaunchedEffect(online){lobby.selectOnline(online)}
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){missing=Readiness.missingPermissions(context)}
    fun open(action:String){
        val intent=Intent(action)
        if(action==AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)intent.data=Uri.fromParts("package",context.packageName,null)
        runCatching{context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
    }
    val localReady=services&&missing.isEmpty()&&bluetooth&&wifi&&location&&settings.nearbyBluetooth&&settings.nearbyWifi
    val inPrep=state is LobbyState.Hosting||state is LobbyState.Joined||state is LobbyState.Connecting||state is LobbyState.Ended||state is LobbyState.Reconnecting
    if(state is LobbyState.Searching&&state.invite!=null&&localReady)LaunchedEffect(state.invite){lobby.ensureLooking()}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp).testTag("unified-multiplayer-hub"),
        verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth().height(46.dp).depotPanel().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            DepotAction("‹ Home",onBack,Modifier.width(75.dp).height(38.dp))
            FitText(if(inPrep)"MATCH PREPARATION" else "PLAY TOGETHER",23f,c.ink,Modifier.weight(1f),true)
            FitText(if(online)if(settings.relayAddress.startsWith("http://"))"ONLINE / HTTP TEST" else "ONLINE / TLS" else "LOCAL MULTIPLAYER",12f,if(online)c.ink2 else c.accent,Modifier.widthIn(max=140.dp),true)
        }
        if(inPrep){
            Column(Modifier.weight(1f).fillMaxWidth().depotPanel().verticalScroll(rememberScrollState()).padding(12.dp)){
                Stage(lobby,state,saved,settings)
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth().height(70.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            HubMode("01 / LOCAL","Play nearby",DepotGlyph.TANK,!online,{if(online){lobby.dismiss();online=false}},Modifier.weight(1f).fillMaxHeight())
            HubMode("02 / ONLINE","Server play",DepotGlyph.SERVER,online,{if(!online){lobby.dismiss();online=true}},Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().depotPanel().padding(6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                FitText("CONNECTION STATUS",10f,c.accent,Modifier.fillMaxWidth(),true)
                FitText(if(online)if(!network.canAttempt)network.detail else probe else "Bluetooth · "+if(bluetooth&&settings.nearbyBluetooth)"On" else "Off",13f,if(online&&verified||!online&&bluetooth&&settings.nearbyBluetooth)c.accent else c.ink2,Modifier.weight(1f).fillMaxWidth(),true,maxLines=2)
                FitText(if(online)network.detail else "Wi-Fi · "+if(wifi&&settings.nearbyWifi)"On" else "Off",12f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=2)
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            if(!online){
                Column(Modifier.weight(.35f).fillMaxHeight().depotPanel().padding(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    FitText("CONNECTION SETTINGS",12f,c.accent,Modifier.fillMaxWidth(),true)
                    HubToggle("Bluetooth","Nearby radio",settings.nearbyBluetooth,{v->onChange{it.copy(nearbyBluetooth=v)}},Modifier.weight(1f).fillMaxWidth())
                    HubToggle("Wi-Fi / LAN","Nearby & direct link",settings.nearbyWifi,{v->onChange{it.copy(nearbyWifi=v)}},Modifier.weight(1f).fillMaxWidth())
                    HubToggle("NFC pairing","Automatic quick tap",settings.nfcPairing,{v->onChange{it.copy(nfcPairing=v)}},Modifier.weight(1f).fillMaxWidth())
                    DepotAction(if(missing.isNotEmpty())"Allow nearby access" else if(!bluetooth)"Bluetooth settings" else if(!wifi)"Wi-Fi settings" else if(!location)"Location settings" else "Manage permissions",
                        {when{missing.isNotEmpty()->ask.launch(Readiness.permissions());!bluetooth->open(AndroidSettings.ACTION_BLUETOOTH_SETTINGS);!wifi->open(AndroidSettings.ACTION_WIFI_SETTINGS);!location->open(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS);else->open(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)}},Modifier.fillMaxWidth().height(35.dp))
                    FitText("Nearby needs both radios. Toggles control app access; system radios are managed in Android.",10f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                }
                Column(Modifier.weight(.65f).fillMaxHeight().depotPanel().padding(6.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    Row(Modifier.fillMaxWidth().height(32.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        FitText("Nearby rooms",19f,c.ink,Modifier.weight(1f),true)
                        DepotAction("Refresh",{lobby.join()},Modifier.width(86.dp).fillMaxHeight(),enabled=localReady)
                    }
                    val searching=state as? LobbyState.Searching
                    var selected by rememberSaveable{mutableStateOf("")}
                    val games=searching?.games.orEmpty()
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        if(games.isEmpty())FitText(when{
                            !services->"Google Play services unavailable for nearby discovery."
                            !settings.nearbyBluetooth||!settings.nearbyWifi->"Enable both Bluetooth and Wi-Fi in the connection settings. Local play does not require internet."
                            missing.isNotEmpty()->"Nearby access is missing. Tap Allow nearby access. If denied permanently, allow it in Android app settings."
                            !bluetooth->"Turn on Bluetooth in Android settings."
                            !wifi->"Turn on Wi-Fi in Android settings. A connected router is not required."
                            !location->"Enable Location for nearby discovery on this Android version."
                            searching?.problem!=null->searching.problem
                            searching!=null->if(searching.invite!=null)"Joining ${searching.invite}…" else "Scanning for nearby hosts…"
                            else->"Tap Refresh to find a friend's room."
                        },14f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
                        games.forEach{g->DepotNav(g.name+" · "+g.code,DepotGlyph.TANK,{selected=g.endpointId},Modifier.fillMaxWidth().height(42.dp),selected==g.endpointId)}
                        if(saved!=null&&searching==null)DepotAction("Continue saved co-op",{lobby.host(saved)},Modifier.fillMaxWidth().height(38.dp),enabled=localReady)
                    }
                    Row(Modifier.fillMaxWidth().height(55.dp).depotPanel(c.raised).padding(5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        Glyph(DepotGlyph.NFC,c.accent,Modifier.size(30.dp))
                        Column(Modifier.weight(1f)){
                            FitText("NFC QUICK CONNECT",12f,c.accent,Modifier.fillMaxWidth(),true)
                            FitText(when{!settings.nfcPairing->"Disabled";nfc==NfcState.NONE->"Not supported on this phone";nfc==NfcState.OFF->"Turn on NFC in Android";else->"Host a room, then tap phones back to back."},11f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                        }
                        if(settings.nfcPairing&&nfc==NfcState.OFF)DepotAction("Enable",{open(AndroidSettings.ACTION_NFC_SETTINGS)},Modifier.width(74.dp).height(36.dp))
                    }
                    Row(Modifier.fillMaxWidth().height(42.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        DepotAction("HOST LOCAL ROOM",{lobby.host()},Modifier.weight(1f).fillMaxHeight(),enabled=localReady,primary=true)
                        DepotAction("JOIN SELECTED",{games.firstOrNull{it.endpointId==selected}?.let(lobby::connect)},Modifier.weight(1f).fillMaxHeight(),enabled=localReady&&games.any{it.endpointId==selected})
                    }
                }
            }else{
                Column(Modifier.weight(.35f).fillMaxHeight().depotPanel().padding(7.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    FitText("SERVER SETTINGS",12f,c.accent,Modifier.fillMaxWidth(),true)
                    Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){Glyph(DepotGlyph.SERVER,c.accent,Modifier.size(54.dp))}
                    FitText("Ubuntu test server",17f,c.ink,Modifier.fillMaxWidth(),true)
                    if(settings.relayAddress.startsWith("http://"))FitText("UNENCRYPTED TEST ONLY · use a private network",10f,c.danger,Modifier.fillMaxWidth(),true,maxLines=2)
                    else if(pin.isNotBlank())FitText("Self-signed TLS · saved fingerprint",10f,c.accent,Modifier.fillMaxWidth(),true,maxLines=2)
                    BasicTextField(settings.relayAddress,{v->onChange{it.copy(relayAddress=v.trim().take(200))}},singleLine=true,textStyle=Type.subhead.copy(color=c.ink),cursorBrush=SolidColor(c.accent),
                        modifier=Modifier.fillMaxWidth().depotPanel(c.raised).padding(7.dp),decorationBox={inner->if(settings.relayAddress.isBlank())Text("https://host/tessel",Type.footnote,c.ink3);inner()})
                    DepotAction(if(probing)"CHECKING…" else "CONNECT",{
                        val address=settings.relayAddress;probing=true
                        dev.david.tessel.platform.net.RelayTransport.probe(address,allowHttp,pin){ok,message->main.post{if(currentAddress==address&&currentPin==pin&&currentAllowHttp==allowHttp)currentProbe(ok&&Readiness.internet(context).canAttempt,if(Readiness.internet(context).canAttempt)message else Readiness.internet(context).detail)}}
                    },Modifier.fillMaxWidth().height(39.dp),enabled=network.canAttempt&&!probing&&dev.david.tessel.platform.net.RelayTransport.endpoint(settings.relayAddress,allowHttp)!=null)
                    FitText(if(!network.canAttempt)network.detail else if(!verified&&settings.relayAddress.isNotBlank()&&dev.david.tessel.platform.net.RelayTransport.endpoint(settings.relayAddress,allowHttp)==null)"Use https://host/tessel or tls://host:8765. HTTP requires Developer Options." else probe,11f,if(!network.canAttempt)c.danger else if(verified)c.accent else c.ink2,Modifier.fillMaxWidth(),maxLines=4)
                    if(network!=dev.david.tessel.platform.net.InternetReadiness.READY)DepotAction("Network settings",{open(AndroidSettings.ACTION_WIRELESS_SETTINGS)},Modifier.fillMaxWidth().height(34.dp))
                }
                Column(Modifier.weight(.65f).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Column(Modifier.weight(1f).fillMaxWidth().depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        FitText("01 / HOST",11f,c.accent,Modifier.fillMaxWidth(),true)
                        FitText("Create a room",22f,c.ink,Modifier.fillMaxWidth(),true)
                        FitText("Private code · Up to 8 players · Host phone runs the match.",12f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=2)
                        DepotAction("CREATE ROOM",{lobby.hostOnline(settings.relayAddress,allowHttp,pin)},Modifier.fillMaxWidth().height(37.dp),enabled=verified&&network.canAttempt,primary=true)
                    }
                    Column(Modifier.weight(1f).fillMaxWidth().depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        FitText("02 / JOIN",11f,c.accent,Modifier.fillMaxWidth(),true)
                        FitText("Join a friend",21f,c.ink,Modifier.fillMaxWidth(),true)
                        BasicTextField(room,{v->room=v.uppercase().filter{it in "ABCDEFGHJKMNPQRSTUVWXYZ23456789"}.take(6)},singleLine=true,textStyle=Type.headline.copy(color=c.ink,letterSpacing=.15.em),cursorBrush=SolidColor(c.accent),
                            modifier=Modifier.fillMaxWidth().weight(1f).depotPanel(c.raised).padding(7.dp),decorationBox={inner->if(room.isEmpty())Text("ROOM CODE",Type.footnote,c.ink3);inner()})
                        DepotAction("JOIN ROOM",{lobby.joinOnline(settings.relayAddress,room,allowHttp,pin)},Modifier.fillMaxWidth().height(37.dp),enabled=verified&&network.canAttempt&&room.length==6)
                    }
                }
            }
        }
    }
}
@Composable
private fun HubMode(label:String,title:String,glyph:DepotGlyph,selected:Boolean,onClick:()->Unit,modifier:Modifier){
    val c=Theme.colors
    Row(modifier.depotPanel(if(selected)c.accent.copy(alpha=.16f) else c.surface).clickable(onClick=onClick).padding(7.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Column(Modifier.weight(1f)){
            FitText(label,10f,c.accent,Modifier.fillMaxWidth(),true)
            FitText(title,20f,c.ink,Modifier.fillMaxWidth(),true)
            FitText(if(selected)"Selected" else "Select",10f,c.ink2,Modifier.fillMaxWidth())
        }
        Glyph(glyph,c.accent,Modifier.size(34.dp))
    }
}
@Composable
private fun HubToggle(title:String,detail:String,checked:Boolean,onChange:(Boolean)->Unit,modifier:Modifier){
    val c=Theme.colors
    Row(modifier.depotPanel(c.raised).toggleable(value=checked,role=Role.Switch,onValueChange=onChange).padding(5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
        Column(Modifier.weight(1f)){
            FitText(title,13f,c.ink,Modifier.fillMaxWidth(),true)
            FitText(detail,10f,c.ink2,Modifier.fillMaxWidth())
        }
        Box(Modifier.width(33.dp).height(19.dp).background(if(checked)c.accent else c.track,CircleShape).padding(3.dp),
            contentAlignment=if(checked)Alignment.CenterEnd else Alignment.CenterStart){
            Box(Modifier.size(13.dp).background(if(checked)c.ground else c.ink2,CircleShape))
        }
    }
}

@Composable
private fun Stage(lobby: CoopLobby, state: LobbyState, saved: Checkpoint?, settings: Settings) {
    val c = Theme.colors
    val context = LocalContext.current
    var nfc by remember { mutableStateOf(if(settings.nfcPairing&&!lobby.isRelay)TapReader.state(context)else NfcState.NONE) }
    LaunchedEffect(Unit) {
        while (true) {
            nfc = if(settings.nfcPairing&&!lobby.isRelay)TapReader.state(context)else NfcState.NONE
            delay(1000)
        }
    }
    when (state) {
        LobbyState.Idle, is LobbyState.Reconnecting, is LobbyState.Playing -> {
            if (state == LobbyState.Idle) {
                var username by remember { mutableStateOf(lobby.myName) }
                Text("Your player name", Type.footnote, c.ink2)
                BasicTextField(value = username, onValueChange = { username = it.take(18); lobby.setUsername(username) },
                    singleLine = true, textStyle = Type.subhead.copy(color = c.ink), cursorBrush = SolidColor(c.ink),
                    modifier = Modifier.fillMaxWidth().background(c.raised, RoundedCornerShape(8.dp)).padding(12.dp))
                Spacer(Modifier.height(Space.x3))
            }
            if (saved != null) {
                SavedGame(saved, onContinue = { lobby.host(saved) }, onDiscard = lobby::discardSave)
                Spacer(Modifier.height(Space.x6))
            }
            Text("One phone hosts, up to seven join. Every phone needs Tessel, Bluetooth and Wi-Fi. No internet needed.", Type.subhead, c.ink2)
            Spacer(Modifier.height(Space.x5))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                val hostDetail = if (saved != null) "Start a new game. It replaces the saved one." else "Start a game and get a code for your friends."
                ChoiceTile("Host", hostDetail, Modifier.weight(1f)) { lobby.host() }
                ChoiceTile("Join", "Find a game a friend is hosting nearby.", Modifier.weight(1f), lobby::join)
            }
            Spacer(Modifier.height(Space.x4))
            TapHint(nfc, "With NFC on, there is a quicker way: the host taps Host, then you hold your phones back to back.")
        }

        is LobbyState.Hosting -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if(lobby.isRelay)"Server room code" else "Your code", Type.subhead, c.ink2)
                    Text(state.code, Type.display.merge(Type.numbers).copy(fontSize = 56.sp, letterSpacing = 0.12.em), c.ink)
                }
                val joined = state.players.size
                Text(if (joined == 0) "Nobody yet" else "$joined joined", Type.headline.merge(Type.numbers), c.ink2)
            }
            Spacer(Modifier.height(Space.x2))
            if(lobby.isRelay)SecondaryButton("Copy room code",{
                val clipboard=context.getSystemService(android.content.ClipboardManager::class.java)
                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("TESSEL room",state.code))
            },Modifier.fillMaxWidth())
            if (nfc == NfcState.ON) {
                Text("Hold a friend's phone back to back with this one to send them the code. Or they tap Join and pick it.", Type.subhead, c.ink2)
            } else {
                Text(if(lobby.isRelay)"Friends enter this private server room code." else "Friends tap Join and pick this code.", Type.subhead, c.ink2)
                TapHint(nfc, "Turn on NFC to let friends join by holding their phone to yours.")
            }
            state.tapped?.let {
                Spacer(Modifier.height(Space.x2))
                Text("Sent the code to $it.", Type.footnote, c.ink2)
            }
            state.problem?.let {
                Spacer(Modifier.height(Space.x2))
                Text(it, Type.footnote, c.danger)
            }
            Spacer(Modifier.height(Space.x4))
            val resume = state.resume
            val allReady = state.readiness?.let { it.choices.size >= 2 && it.choices.all { c -> c.ready } } == true
            if (resume != null) {
                Group(title = "Saved Game") {
                    PlayerRow(lobby.myName, "Host")
                    resume.names.forEachIndexed { i, name ->
                        Divider()
                        PlayerRow(name, if (resume.filled[i]) "Back" else "Not here yet")
                    }
                }
                Spacer(Modifier.height(Space.x2))
                Text(
                    "Carries on at stage ${resume.stage} on ${resume.difficulty.label}. Each phone gets its own seat back; anyone who does not come sits this one out.",
                    Type.footnote,
                    c.ink3,
                    Modifier.padding(start = Space.x1),
                )
                Spacer(Modifier.height(Space.x5))
                LobbyReadyControls(lobby, state.readiness, settings, canChoose = false)
                PrimaryButton("Continue", { lobby.start(settings.difficulty) }, Modifier.fillMaxWidth(), enabled = allReady && resume.filled.any { it })
            } else if (state.players.isEmpty()) {
                WaitingLine("Waiting for players. Up to seven can join.")
            } else {
                Group(title = "Players") {
                    PlayerRow(lobby.myName, readyLabel(state.readiness, 0, "Host"))
                    state.players.forEachIndexed { i, name ->
                        Divider()
                        PlayerRow(name, readyLabel(state.readiness, i + 1, null))
                    }
                }
                Spacer(Modifier.height(Space.x4))
                var duel by rememberSaveable { mutableStateOf(false) }
                var rounds by rememberSaveable { mutableIntStateOf(1) }
                var health by rememberSaveable { mutableIntStateOf(2) }
                var power by rememberSaveable { mutableIntStateOf(0) }
                Group(title = null) {
                    ToggleRow("Duel", duel, { duel = it; lobby.setReady(false) }, detail = "No enemies. Players shoot each other, last one standing takes the round.")
                }
                Spacer(Modifier.height(Space.x3))
                if (duel) {
                    Text("Rounds to win", Type.footnote.copy(fontWeight = FontWeight.SemiBold), c.ink2, Modifier.padding(start = Space.x1))
                    Spacer(Modifier.height(Space.x1))
                    Segmented(DuelSetup.TARGETS.map { "$it" }, rounds, { rounds = it; lobby.setReady(false) })
                    Spacer(Modifier.height(Space.x3))
                    Text("Health each round", Type.footnote.copy(fontWeight = FontWeight.SemiBold), c.ink2, Modifier.padding(start = Space.x1))
                    Spacer(Modifier.height(Space.x1))
                    Segmented(DuelSetup.HEALTH.map { "$it" }, health, { health = it; lobby.setReady(false) })
                    Spacer(Modifier.height(Space.x3))
                    Text("Starting upgrades for everyone", Type.footnote.copy(fontWeight = FontWeight.SemiBold), c.ink2, Modifier.padding(start = Space.x1))
                    Spacer(Modifier.height(Space.x1))
                    Segmented(DuelSetup.POWER_NAMES.toList(), power, { power = it; lobby.setReady(false) })
                } else {
                    Text(
                        "${settings.difficulty.blurb} More players bring more enemies. Difficulty is chosen in Play.",
                        Type.footnote,
                        c.ink3,
                        Modifier.padding(start = Space.x1),
                    )
                }
                Spacer(Modifier.height(Space.x5))
                val setup = if (duel) DuelSetup(DuelSetup.TARGETS[rounds], DuelSetup.HEALTH[health], power) else null
                LobbyReadyControls(lobby, state.readiness, settings, canChoose = !duel)
                PrimaryButton("Start", { lobby.start(settings.difficulty, setup) }, Modifier.fillMaxWidth(), enabled = allReady)
            }
        }

        is LobbyState.Searching -> {
            // A tap can ask to join before this screen had permission to search.
            LaunchedEffect(state.invite) { lobby.ensureLooking() }
            when {
                state.invite != null -> WaitingLine("Joining ${state.invite}'s game")
                state.games.isEmpty() -> WaitingLine("Looking for games nearby. A friend needs to tap Host first.")
                else -> {
                    Text("Games nearby", Type.footnote.copy(fontWeight = FontWeight.SemiBold), c.ink2, Modifier.padding(start = Space.x4, bottom = Space.x2))
                    Group(title = null) {
                        state.games.forEachIndexed { i, game ->
                            if (i > 0) Divider()
                            FoundRow(game) { lobby.connect(game) }
                        }
                    }
                    Spacer(Modifier.height(Space.x3))
                    Text("Pick the code your friend's screen shows.", Type.footnote, c.ink3, Modifier.padding(start = Space.x4))
                }
            }
            state.problem?.let {
                Spacer(Modifier.height(Space.x3))
                Text(it, Type.footnote, c.danger)
            }
        }

        is LobbyState.Connecting -> WaitingLine("Connecting to ${state.host}")

        is LobbyState.Joined -> {
            Explain("In ${state.host}'s game", "")
            Spacer(Modifier.height(Space.x3))
            Group(title = "Players") {
                state.players.forEachIndexed { i, name ->
                    if (i > 0) Divider()
                    PlayerRow(name, readyLabel(state.readiness, i, if (i == 0) "Host" else if (i == state.readiness?.self) "You" else null))
                }
            }
            Spacer(Modifier.height(Space.x3))
            LobbyReadyControls(lobby, state.readiness, settings, canChoose = true)
            WaitingLine("Everyone must be ready before ${state.host} can start.")
        }

        is LobbyState.Ended -> {
            Explain(state.title, state.message)
            Spacer(Modifier.height(Space.x5))
            PrimaryButton("OK", lobby::dismiss, Modifier.fillMaxWidth())
        }
    }
}

private fun readyLabel(status: LobbyStatus?, index: Int, role: String?): String {
    val choice = status?.choices?.getOrNull(index)
    return listOfNotNull(role, choice?.character?.label, if (choice?.ready == true) "Ready" else "Not ready").joinToString(" · ")
}

@Composable
private fun LobbyReadyControls(lobby: CoopLobby, status: LobbyStatus?, settings: Settings, canChoose: Boolean) {
    val c = Theme.colors
    val choice = status?.choices?.getOrNull(status.self)
    if (choice == null) { WaitingLine("Synchronizing lobby…"); return }
    if (canChoose) {
        Segmented(CharacterDef.entries.map { it.label }, choice.character.ordinal, { lobby.chooseCharacter(CharacterDef.fromId(it)) })
        CharacterPreview(choice.character, settings.tankLook, settings.difficulty, compact = true)
        Text("Character applies to new co-op runs; saved games and duels keep their original stats.", Type.footnote, c.ink3)
    }
    Spacer(Modifier.height(Space.x3))
    Text("${status.choices.count { it.ready }} / ${status.choices.size} ready", Type.subhead, c.ink2)
    SecondaryButton(if (choice.ready) "Not ready" else "Ready", { lobby.setReady(!choice.ready) }, Modifier.fillMaxWidth())
    Spacer(Modifier.height(Space.x3))
}

/** The co-op run this phone saved: where it stands and who was in it. Discarding asks once more. */
@Composable
internal fun SavedGame(saved: Checkpoint, onContinue: () -> Unit, onDiscard: () -> Unit) {
    val c = Theme.colors
    var discarding by remember { mutableStateOf(false) }
    val others = (1 until saved.players).map { saved.names[it] }.filter { it.isNotBlank() }
    val with = when (others.size) {
        0 -> ""
        1 -> "With ${others[0]}. "
        else -> "With ${others.dropLast(1).joinToString(", ")} and ${others.last()}. "
    }
    val where = if (saved.inShop) "Picks up in the shop before it." else "Starts over from the beginning."
    Group(title = "Saved Game") {
        Column(Modifier.fillMaxWidth().padding(Space.x4)) {
            Text("Stage ${saved.nextStage}, ${saved.difficulty.label}", Type.headline, c.ink)
            Text(with + where, Type.subhead, c.ink2)
            Spacer(Modifier.height(Space.x4))
            if (!discarding) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                    SecondaryButton("Discard", { discarding = true }, Modifier.weight(1f), tint = c.danger)
                    PrimaryButton("Continue", onContinue, Modifier.weight(1f))
                }
            } else {
                Text("Discard the saved game? It cannot be brought back.", Type.subhead, c.ink)
                Spacer(Modifier.height(Space.x3))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                    SecondaryButton("Cancel", { discarding = false }, Modifier.weight(1f))
                    SecondaryButton("Discard", onDiscard, Modifier.weight(1f), tint = c.danger)
                }
            }
        }
    }
}

/** Says when NFC could help but is off. Says nothing on phones without NFC. */
@Composable
private fun TapHint(nfc: NfcState, whenOn: String) {
    val c = Theme.colors
    val context = LocalContext.current
    when (nfc) {
        NfcState.NONE -> Unit
        NfcState.ON -> Text(whenOn, Type.footnote, c.ink3)
        NfcState.OFF -> Group(title = null) {
            NavRow(
                "NFC",
                {
                    runCatching {
                        context.startActivity(Intent(AndroidSettings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
                detail = "Turn it on to join by holding phones together.",
                value = "Off",
            )
        }
    }
}

@Composable
private fun PlayerRow(name: String, role: String?) {
    val c = Theme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = Space.x4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Type.body, c.ink, Modifier.weight(1f), maxLines = 1)
        if (role != null) Text(role, Type.subhead, c.ink3)
    }
}

@Composable
private fun Explain(title: String, body: String) {
    val c = Theme.colors
    Text(title, Type.title2, c.ink)
    if (body.isNotEmpty()) {
        Spacer(Modifier.height(Space.x2))
        Text(body, Type.subhead, c.ink2)
    }
}

/** A line of status with a dot that breathes, so the screen does not look stuck. */
@Composable
private fun WaitingLine(text: String) {
    val c = Theme.colors
    val breath = rememberInfiniteTransition(label = "waiting")
    val alpha by breath.animateFloat(0.3f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dot")
    Row(Modifier.fillMaxWidth().padding(vertical = Space.x2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Box(Modifier.size(8.dp).alpha(alpha).clip(CircleShape).background(c.ink2))
        Spacer(Modifier.width(Space.x3))
        Text(text, Type.subhead, c.ink2)
    }
}

@Composable
private fun ChoiceTile(title: String, detail: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Theme.colors
    val source = remember { MutableInteractionSource() }
    Column(
        modifier
            .pressScale(source)
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(Corner.button))
            .background(c.surface)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .padding(Space.x5),
    ) {
        Text(title, Type.title3, c.ink)
        Spacer(Modifier.height(Space.x2))
        Text(detail, Type.subhead, c.ink2)
    }
}

@Composable
private fun FoundRow(game: FoundGame, onClick: () -> Unit) {
    val c = Theme.colors
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.x4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(game.name, Type.body, c.ink, Modifier.weight(1f), maxLines = 1)
        Text(game.code, Type.headline.merge(Type.numbers).copy(letterSpacing = 0.08.em), c.ink)
    }
}
