package dev.david.tessel.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import dev.david.tessel.platform.net.RoomBrowser
import dev.david.tessel.platform.net.RoomDirectory
import dev.david.tessel.platform.net.ListedRoom
import dev.david.tessel.platform.net.DirectoryFailure
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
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
import dev.david.tessel.platform.net.CoopLobby
import dev.david.tessel.platform.net.DefaultRelay
import dev.david.tessel.platform.net.RelayTransport
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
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
internal fun LobbyScreen(lobby:CoopLobby,state:LobbyState,saved:Checkpoint?,settings:Settings,onBack:()->Unit,
    onChange:((Settings)->Settings)->Unit={},directory:RoomBrowser=remember{RoomDirectory()},serverProbe:((Boolean,String)->Unit)->Unit={result->RelayTransport.probe(DefaultRelay.URL,false,DefaultRelay.PIN,result)}){
    AdaptiveMenu{
        UnifiedMultiplayerHub(lobby,state,saved,settings,onBack,onChange,directory,serverProbe)
    }
}
@Composable
private fun UnifiedMultiplayerHub(lobby:CoopLobby,state:LobbyState,saved:Checkpoint?,settings:Settings,onBack:()->Unit,onChange:((Settings)->Settings)->Unit,directory:RoomBrowser,serverProbe:((Boolean,String)->Unit)->Unit){
    val c=Theme.colors;val context=LocalContext.current
    var online by rememberSaveable{mutableStateOf(lobby.isRelay||state is LobbyState.Idle)}
    var library by rememberSaveable{mutableStateOf(false)}
    val address=DefaultRelay.URL;val pin=DefaultRelay.PIN
    val focusManager=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    var missing by remember{mutableStateOf(Readiness.missingPermissions(context))}
    var bluetooth by remember{mutableStateOf(Readiness.bluetoothOn(context))}
    var wifi by remember{mutableStateOf(Readiness.wifiOn(context))}
    var location by remember{mutableStateOf(Readiness.locationOk(context))}
    var nfc by remember{mutableStateOf(TapReader.state(context))}
    var network by remember{mutableStateOf(Readiness.internet(context))}
    val services=remember{Readiness.playServices(context)}
    var room by rememberSaveable{mutableStateOf("")}
    var privateRoom by rememberSaveable { mutableStateOf(lobby.createPrivate) }
    var query by rememberSaveable(online) { mutableStateOf("") }
    var name by remember(lobby.roomName) { mutableStateOf(lobby.roomName) }
    var onlineRooms by remember { mutableStateOf(emptyList<ListedRoom>()) }
    var remote by remember(online) { mutableStateOf<ListedRoom?>(null) }
    var local by remember(online) { mutableStateOf<FoundGame?>(null) }
    var issue by remember(online) { mutableStateOf("") }
    var browsingStatus by remember { mutableStateOf("Looking for rooms…") }
    var refresh by remember { mutableIntStateOf(0) }
    var submitted by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()
    val listed by lobby.roomListed.collectAsState()
    val browsing = state is LobbyState.Idle || state is LobbyState.Searching
    fun join(code:String, secret:String=""){
        if(submitted || code.length!=6 || !network.canAttempt)return
        submitted=true
        keyboard?.hide()
        focusManager.clearFocus()
        lobby.joinOnline(address,code,false,pin,secret)
    }
    fun enter(entry:ListedRoom, secret:String){
        if(pending?.isActive==true)return
        issue=""
        pending=scope.launch {
            try {
                val invite=directory.enter(entry.id,secret)
                remote=null
                join(invite,secret)
            } catch(e:DirectoryFailure){
                issue=when(e.status){
                    403 -> "Incorrect code. Try again."
                    429 -> "Too many attempts. Try again in a minute."
                    404 -> "That room has closed or filled up."
                    else -> "Could not join. Try again."
                }
                if(e.status==404){remote=null;refresh++}
            } catch(e:java.io.IOException){issue="Directory unavailable. Try again or use a direct invite."}
              catch(e:org.json.JSONException){issue="Could not read the room invitation."}
        }
    }
    LaunchedEffect(state){if(state !is LobbyState.Connecting && state !is LobbyState.Joined)submitted=false}
    LaunchedEffect(online,browsing,network.canAttempt,refresh){
        if(!online || !browsing || !network.canAttempt){onlineRooms=emptyList();return@LaunchedEffect}
        while(true){
            try{
                onlineRooms=directory.browse()
                browsingStatus="No open rooms"
            }catch(e:java.io.IOException){onlineRooms=emptyList();browsingStatus="Directory unavailable · direct invites still work"}
             catch(e:org.json.JSONException){onlineRooms=emptyList();browsingStatus="Could not read the room list"}
            delay(8_000)
        }
    }
    LaunchedEffect(online,library,browsing){if(!browsing || library){pending?.cancel();remote=null;local=null}}
    val challenge=state as? LobbyState.PinRequired
    if(challenge!=null || remote!=null || local!=null){
        val title=remote?.name ?: local?.title ?: challenge?.host.orEmpty()
        PinEntry(title,if(challenge?.wrong==true)"Incorrect code. Try again." else issue,{
            pending?.cancel()
            if(challenge!=null)lobby.dismiss()
            remote=null;local=null;issue=""
        }){digits->
            when{
                challenge!=null -> lobby.submitPin(digits)
                remote!=null -> enter(remote!!,digits)
                local!=null -> {val game=local!!;local=null;lobby.connect(game,digits)}
            }
        }
    }
    var probe by remember{mutableStateOf("Checking server…")}
    var verified by remember{mutableStateOf(false)}
    var checking by remember{mutableStateOf(false)}
    LaunchedEffect(Unit){
        while(true){
            missing=Readiness.missingPermissions(context);bluetooth=Readiness.bluetoothOn(context);wifi=Readiness.wifiOn(context);location=Readiness.locationOk(context);nfc=TapReader.state(context)
            network=Readiness.internet(context)
            delay(1000)
        }
    }
    LaunchedEffect(online){lobby.selectOnline(online)}
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){missing=Readiness.missingPermissions(context)}
    fun open(action:String){
        val intent=Intent(action)
        if(action==AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)intent.data=Uri.fromParts("package",context.packageName,null)
        runCatching{context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
    }
    val localReady=services&&missing.isEmpty()&&bluetooth&&wifi&&location&&settings.nearbyBluetooth&&settings.nearbyWifi
    val inPrep=state is LobbyState.Hosting||state is LobbyState.Joined||state is LobbyState.Connecting||state is LobbyState.Ended||state is LobbyState.Reconnecting||state is LobbyState.PinRequired
    LaunchedEffect(online,network,inPrep){
        if(!online||inPrep){checking=false;return@LaunchedEffect}
        if(!network.canAttempt){verified=false;checking=false;probe=network.detail;return@LaunchedEffect}
        while(true){
            checking=true
            val result=suspendCancellableCoroutine<Pair<Boolean,String>>{continuation->
                serverProbe{ok,detail->if(continuation.isActive)continuation.resume(ok to detail)}
            }
            verified=result.first;probe=result.second;checking=false
            delay(if(verified)30_000L else 6_000L)
        }
    }
    LaunchedEffect(online,localReady,state is LobbyState.Idle){
        if(!online && localReady && state is LobbyState.Idle)lobby.join()
    }
    if(library){
        CrewLibrary(lobby.save,lobby.localPlayers,lobby.roomName,{lobby.roomName=it},online,if(online)network.canAttempt else localReady,
            { cp-> library=false;lobby.createPrivate=privateRoom; if(online){lobby.hostOnline(address,false,pin,cp)} else lobby.host(cp) },{library=false},shareRoom=if(state is LobbyState.Hosting&&state.code.isNotBlank())lobby::shareRoom else null)
        return
    }
    if(state is LobbyState.Searching&&state.invite!=null&&localReady)LaunchedEffect(state.invite){lobby.ensureLooking()}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp).testTag("unified-multiplayer-hub"),
        verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth().height(46.dp).depotPanel().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            DepotAction("Home",onBack,Modifier.width(75.dp).height(38.dp))
            FitText(if(inPrep)"MATCH PREPARATION" else "PLAY TOGETHER",23f,c.ink,Modifier.weight(1f),true)
            if (!inPrep) DepotAction("Runs & friends",{library=true},Modifier.width(100.dp).height(36.dp))
            if (state is LobbyState.Hosting && state.code.isNotBlank()) DepotAction("Share code",lobby::shareRoom,Modifier.width(98.dp).height(36.dp))
            FitText(if(online)"ONLINE / TLS" else "LOCAL MULTIPLAYER",12f,if(online)c.ink2 else c.accent,Modifier.widthIn(max=140.dp),true)
        }
        if(inPrep){
            if(online && state is LobbyState.Hosting)FitText(if(listed)"Room listed in search" else "Waiting for directory · direct invites work",12f,c.ink2,Modifier.fillMaxWidth())
            if(state is LobbyState.Hosting || state is LobbyState.Joined) RoomPreparation(lobby,state)
            else Column(Modifier.weight(1f).fillMaxWidth().depotPanel().padding(8.dp)){
                Stage(lobby,state,saved,settings)
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth().height(54.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            HubMode("01 / LOCAL","Play nearby",DepotGlyph.TANK,!online,{if(online){pending?.cancel();lobby.dismiss();online=false}},Modifier.weight(1f).fillMaxHeight())
            HubMode("02 / ONLINE","Server play",DepotGlyph.SERVER,online,{if(!online){pending?.cancel();lobby.dismiss();online=true}},Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().depotPanel().padding(6.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                FitText("CONNECTION STATUS",10f,c.accent,Modifier.fillMaxWidth(),true)
                FitText(if(online)if(!network.canAttempt)network.detail else if(checking&&!verified)"Connecting…" else probe else "Bluetooth · "+if(bluetooth&&settings.nearbyBluetooth)"On" else "Off",13f,if(online&&verified||!online&&bluetooth&&settings.nearbyBluetooth)c.accent else c.ink2,Modifier.weight(1f).fillMaxWidth(),true,maxLines=2)
                FitText(if(online)network.detail else "Wi-Fi · "+if(wifi&&settings.nearbyWifi)"On" else "Off",12f,c.ink2,Modifier.weight(1f).fillMaxWidth(),maxLines=2)
            }
        }
        var showRadios by remember { mutableStateOf(false) }
        if(!online && showRadios)Dialog(onDismissRequest={showRadios=false}){
            Column(Modifier.widthIn(max=390.dp).depotPanel().padding(10.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    HubToggle("Bluetooth","Nearby radio",settings.nearbyBluetooth,{v->onChange{it.copy(nearbyBluetooth=v)}},Modifier.height(42.dp).fillMaxWidth())
                    HubToggle("Wi-Fi / LAN","Nearby & direct link",settings.nearbyWifi,{v->onChange{it.copy(nearbyWifi=v)}},Modifier.height(42.dp).fillMaxWidth())
                    HubToggle("NFC pairing","Automatic quick tap",settings.nfcPairing,{v->onChange{it.copy(nfcPairing=v)}},Modifier.height(42.dp).fillMaxWidth())
                    DepotAction(if(missing.isNotEmpty())"Allow nearby access" else if(!bluetooth)"Bluetooth settings" else if(!wifi)"Wi-Fi settings" else if(!location)"Location settings" else "Manage permissions",
                        {when{missing.isNotEmpty()->ask.launch(Readiness.permissions());!bluetooth->open(AndroidSettings.ACTION_BLUETOOTH_SETTINGS);!wifi->open(AndroidSettings.ACTION_WIFI_SETTINGS);!location->open(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS);else->open(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS)}},Modifier.fillMaxWidth().height(35.dp))
                    Row(Modifier.fillMaxWidth().height(55.dp).depotPanel(c.raised).padding(5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        Glyph(DepotGlyph.NFC,c.accent,Modifier.size(30.dp))
                        Column(Modifier.weight(1f)){
                            FitText("NFC QUICK CONNECT",12f,c.accent,Modifier.fillMaxWidth(),true)
                            FitText(when{!settings.nfcPairing->"Disabled";nfc==NfcState.NONE->"Not supported on this phone";nfc==NfcState.OFF->"Turn on NFC in Android";else->"Host a room, then tap phones back to back."},11f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                        }
                        if(settings.nfcPairing&&nfc==NfcState.OFF)DepotAction("Enable",{open(AndroidSettings.ACTION_NFC_SETTINGS)},Modifier.width(74.dp).height(36.dp))
                    }
                DepotAction("Done",{showRadios=false},Modifier.fillMaxWidth().height(38.dp))
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Column(Modifier.weight(.38f).fillMaxHeight().depotPanel().padding(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                CrewField("Room name",name){name=it.take(32);lobby.roomName=name}
                Segmented(listOf("Public","Private"),if(privateRoom)1 else 0,{privateRoom=it==1;lobby.createPrivate=privateRoom})
                DepotAction(if(online)"CREATE ROOM" else "HOST LOCAL ROOM",{
                    lobby.createPrivate=privateRoom
                    if(online)lobby.hostOnline(address,false,pin) else lobby.host()
                },Modifier.fillMaxWidth().height(38.dp),enabled=if(online)network.canAttempt else localReady,primary=true)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    if(!online)SmallButton("Connection settings",{showRadios=true})
                    if(online && !network.canAttempt)SmallButton("Network settings",{open(AndroidSettings.ACTION_WIRELESS_SETTINGS)})
                    if(saved!=null)SmallButton("Continue saved co-op",{
                        lobby.createPrivate=privateRoom
                        if(online)lobby.hostOnline(address,false,pin,saved) else lobby.host(saved)
                    })
                }
            }
            Column(Modifier.weight(.62f).fillMaxHeight().depotPanel().padding(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    Box(Modifier.weight(1f).testTag("lobby-search")){CrewField("Search lobbies",query){query=it}}
                    SmallButton("Refresh",{if(online)refresh++ else if(localReady)lobby.join()})
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    if(issue.isNotBlank() && remote==null)FitText(issue,13f,c.danger,Modifier.fillMaxWidth(),maxLines=2)
                    if(online){
                        val rows=onlineRooms.filter{it.matches(query)}
                        if(rows.isEmpty())FitText(if(!network.canAttempt)network.detail else if(onlineRooms.isEmpty())browsingStatus else "No matching rooms",14f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                        rows.forEach{item->
                            SmallButton("${item.name} · ${item.host} · ${item.seats}/${item.limit} · "+if(item.privateRoom)"Private · Enter code" else "Public · Join",{
                                issue=""
                                if(item.privateRoom)remote=item else enter(item,"")
                            },Modifier.fillMaxWidth())
                        }
                    }else{
                        val searching=state as? LobbyState.Searching
                        val games=searching?.games.orEmpty()
                        val matches=games.filter{it.title.contains(query.trim(),true)||it.name.contains(query.trim(),true)}
                        if(matches.isEmpty())FitText(when{
                            !services->"Google Play services unavailable"
                            !localReady->"Open connection settings to enable nearby access."
                            searching?.problem!=null->searching.problem
                            games.isNotEmpty()->"No matching rooms"
                            else->"Scanning for nearby rooms…"
                        },14f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                        matches.forEach{g->SmallButton("${g.title} · ${g.name} · "+if(g.privateRoom)"Private · Enter code" else "Public · Join",{
                            issue=""
                            if(g.privateRoom)local=g else lobby.connect(g)
                        },Modifier.fillMaxWidth())}
                    }
                }
                if(online){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        BasicTextField(room,{v->room=v.uppercase(java.util.Locale.ROOT).filter{it in "ABCDEFGHJKMNPQRSTUVWXYZ23456789"}.take(6);if(room.length==6)join(room)},singleLine=true,
                            keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Characters,autoCorrectEnabled=false,imeAction=ImeAction.Done),
                            keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={join(room)}),
                            textStyle=Type.headline.copy(color=c.ink,fontSize=25.sp,letterSpacing=.18.em,textAlign=TextAlign.Center),cursorBrush=SolidColor(c.accent),
                            modifier=Modifier.weight(1.3f).heightIn(min=40.dp).depotPanel(c.raised).padding(horizontal=14.dp,vertical=10.dp).testTag("room-code-field"),
                            decorationBox={inner->Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){if(room.isEmpty())Text("Direct invite",Type.footnote,c.ink3);inner()}})

                        DepotAction("JOIN ROOM",{join(room)},Modifier.weight(1f).height(38.dp),enabled=network.canAttempt&&room.length==6)
                    }
                }
            }
        }
    }
}
@Composable
internal fun PinEntry(title:String, message:String, cancel:()->Unit, submit:(String)->Unit){
    val c=Theme.colors
    var digits by remember(title){mutableStateOf("")}
    var sent by remember(title){mutableStateOf(false)}
    // Keep retries available even when two successive failures have the same message.
    fun done(){if(!sent && digits.length==6){sent=true;val code=digits;digits="";submit(code)}}
    Dialog(onDismissRequest=cancel){
        Column(Modifier.widthIn(max=360.dp).depotPanel().padding(12.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            FitText(title,20f,c.ink,Modifier.fillMaxWidth(),true)
            FitText("Enter the host’s six-digit code",14f,c.ink2)
            BasicTextField(digits,{digits=it.filter{ch->ch in '0'..'9'}.take(6);sent=false;if(digits.length==6)done()},
                singleLine=true,textStyle=Type.headline.copy(color=c.ink),cursorBrush=SolidColor(c.accent),
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword,imeAction=ImeAction.Done),
                keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={done()}),
                modifier=Modifier.fillMaxWidth().depotPanel(c.raised).padding(10.dp).testTag("lobby-pin"))
            if(message.isNotEmpty())FitText(message,13f,c.danger,Modifier.fillMaxWidth(),maxLines=2)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                SmallButton("Cancel",cancel,Modifier.weight(1f))
                DepotAction("Join",{done()},Modifier.weight(1f).height(38.dp),enabled=digits.length==6)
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

        is LobbyState.Hosting, is LobbyState.Joined -> RoomPreparation(lobby,state)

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

        is LobbyState.PinRequired -> WaitingLine("Waiting for the room code")
        is LobbyState.Connecting -> WaitingLine("Connecting to ${state.host}")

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
private fun RoomPreparation(lobby:CoopLobby,state:LobbyState){
    val host=state as? LobbyState.Hosting
    val guest=state as? LobbyState.Joined
    val resume=host?.resume
    val status=host?.readiness ?: guest?.readiness
    val choice=status?.choices?.getOrNull(status.self)
    val names=if(host!=null)listOf(lobby.myName)+host.players else guest?.players.orEmpty()
    val code=host?.accessPin?.takeIf{it.isNotEmpty()} ?: host?.code ?: guest?.takeUnless{it.privateRoom}?.code.orEmpty()
    val difficulty=resume?.difficulty ?: status?.difficulty ?: Difficulty.NORMAL
    val ready=status?.choices?.count{it.ready} ?: 0
    val c=Theme.colors
    val context=LocalContext.current
    Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Column(Modifier.weight(.43f).fillMaxHeight().depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                FitText(code.ifBlank{if(guest?.privateRoom==true)"Private room" else "Opening room…"},22f,c.accent,Modifier.weight(1f),true)
                if(code.isNotBlank())SmallButton("Copy code",{
                    context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("TESSEL room",code))
                })
            }
            if(host!=null)FitText(if(host.accessPin.isNotEmpty())"Private · six-digit entry code" else "Public · anyone can join",12f,c.ink2)
            FitText("Players · $ready / ${names.size} ready",14f,c.ink,Modifier.fillMaxWidth(),true)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(3.dp)){
                names.forEachIndexed{i,name->
                    FitText("$name · "+readyLabel(status,i,if(i==0)"Host" else null),13f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
                }
                resume?.names?.forEachIndexed{i,name->if(!resume.filled[i]) FitText("$name · Away",12f,c.ink2)}
                host?.problem?.let{FitText(it,12f,c.danger,Modifier.fillMaxWidth(),maxLines=3)}
                host?.tapped?.let{FitText("Code sent to $it",12f,c.ink2)}
            }
        }
        Column(Modifier.weight(.57f).fillMaxHeight().depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            FitText(if(resume!=null)"Saved run · Stage ${resume.stage}" else "Campaign difficulty",16f,c.ink,Modifier.fillMaxWidth(),true)
            if(host!=null && resume==null)Segmented(Difficulty.entries.map{it.label},difficulty.ordinal,{lobby.setRoomDifficulty(Difficulty.entries[it])})
            else FitText(difficulty.label,15f,c.accent)
            if(choice!=null && resume==null){
                FitText("Your tank class",14f,c.ink,Modifier.fillMaxWidth(),true)
                Segmented(CharacterDef.entries.map{it.label},choice.character.ordinal,{lobby.chooseCharacter(CharacterDef.fromId(it))})
            }
            Spacer(Modifier.weight(1f))
            FitText(when{choice==null->"Synchronizing lobby…";names.size<2->"Waiting for a second player";guest!=null->"The host starts when everyone is ready";else->"Everyone must be ready to start"},12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                DepotAction(if(choice?.ready==true)"Not ready" else "Ready",{choice?.let{lobby.setReady(!it.ready)}},Modifier.weight(1f).height(38.dp),enabled=choice!=null)
                if(host!=null)DepotAction(if(resume==null)"Start" else "Continue",lobby::start,Modifier.weight(1f).height(38.dp),
                    enabled=status!=null && status.choices.size>=2 && status.choices.all{it.ready} && (resume==null || resume.filled.any{it}),primary=true)
            }
        }
    }
}

/** The co-op run this phone saved: where it stands and who was in it. Discarding asks once more. */
@Composable
internal fun SavedGame(saved: Checkpoint, onContinue: () -> Unit, onDiscard: () -> Unit,canContinue:Boolean=true) {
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
                    PrimaryButton("Continue", onContinue, Modifier.weight(1f),enabled=canContinue)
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
        Text(game.title, Type.body, c.ink, Modifier.weight(1f), maxLines = 1)
        Text(if(game.privateRoom)"Private" else "Public", Type.headline.merge(Type.numbers).copy(letterSpacing = 0.08.em), c.ink)
    }
}
