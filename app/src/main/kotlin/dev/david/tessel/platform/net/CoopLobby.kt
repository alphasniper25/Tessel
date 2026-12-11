package dev.david.tessel.platform.net

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.BandwidthInfo
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionOptions
import com.google.android.gms.nearby.connection.ConnectionType
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.net.LobbyReady
import dev.david.tessel.core.net.LobbyChoice
import dev.david.tessel.core.net.LobbyStatus
import dev.david.tessel.core.net.Direct
import dev.david.tessel.core.net.LocalAddress
import dev.david.tessel.core.net.Pipe
import dev.david.tessel.core.net.Wire
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.DuelSetup
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.platform.game.GameSurfaceView
import dev.david.tessel.platform.game.Mode
import dev.david.tessel.platform.store.CoopSave
import kotlinx.coroutines.*
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.IOException
import java.net.Inet4Address
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors

data class FoundGame(val endpointId: String, val name: String, val code: String, val title:String=name)

sealed interface LobbyState {
    data object Idle : LobbyState

    /**
     * This phone hosts. [players] are the phones that joined, in seat order. [tapped] is the last phone sent the code by NFC.
     * With [resume] set, it hosts a saved run.
     */
    data class Hosting(
        val code: String,
        val players: List<String>,
        val problem: String? = null,
        val tapped: String? = null,
        val resume: Resume? = null,
        val readiness: LobbyStatus? = null,
        val accessPin:String="",
    ) : LobbyState

    /** Looking for games. With [invite] set, a tap told us which one, and it joins on its own. */
    data class Searching(val games: List<FoundGame>, val problem: String? = null, val invite: String? = null) : LobbyState
    data class Connecting(val host: String) : LobbyState
    data class PinRequired(val host:String,val wrong:Boolean) : LobbyState

    /** In someone's game, waiting for them to start. [players] lists everyone, host first. */
    data class Joined(val host: String, val code: String, val players: List<String>, val readiness: LobbyStatus? = null, val privateRoom:Boolean=false) : LobbyState
    data class Playing(val host: Boolean) : LobbyState

    /** A link dropped mid-game; these are the players being waited for. */
    data class Reconnecting(val names: List<String>, val host: Boolean) : LobbyState
    data class Ended(val message: String, val title: String = "Game over") : LobbyState
}

internal fun hostInvitation(state:LobbyState,playing:Boolean,transport:String,roomName:String=""):String? {
    val host=state as? LobbyState.Hosting?:return null
    if(playing||host.code.isBlank())return null
    if(transport=="Local"){
        val name=roomName.ifBlank { "my game" }
        return "Open Play nearby in TESSEL and tap phones, or choose Join with code, select $name and enter ${host.accessPin.ifBlank { host.code }}."
    }
    if(host.accessPin.isNotEmpty()){
        val direct=if(transport=="Online")" Direct invite: ${host.code}." else ""
        return "Join my private TESSEL ${transport.lowercase()} room. Six-digit code: ${host.accessPin}.$direct"
    }
    return "Join my TESSEL "+transport.lowercase()+" room with code "+host.code
}

/** A saved run being hosted again: who played in seats 1 and up last time, and which of those seats are filled now. */
data class Resume(val stage: Int, val difficulty: Difficulty, val names: List<String>, val filled: List<Boolean>)

/**
 * Finds the other phones and keeps the connections, using Nearby Connections:
 * Bluetooth to find each other, then whatever is fastest (usually a direct
 * Wi-Fi link) to play. No router, no internet, no account.
 *
 * One phone hosts and up to seven join it, in a star. The host advertises
 * the room title and access policy. Guests choose a listed room, or the
 * two phones can hand off the same room using NFC (see
 * Tap.kt). Callbacks arrive on the main thread.
 *
 * Once a game is on and the phones share a local network, game messages
 * skip Nearby and go through a [Pipe] instead, which is many times quicker.
 * The host offers its addresses through Nearby; the joining phone connects;
 * then each side sends DIRECT_ON through Nearby as its last message there, and
 * holds what comes through the pipe until the other side's DIRECT_ON arrives.
 * So nothing is seen out of order. If the pipe breaks, both fall back to
 * Nearby and the host offers again a little later.
 */
class CoopLobby(private val activity: ComponentActivity, private val game: GameSurfaceView,profileDir:java.io.File=activity.filesDir) {
    private val nearby by lazy { Nearby.getConnectionsClient(activity.applicationContext) }
    private var advertisingRequested = false
    private var discoveryRequested = false
    private val main = Handler(Looper.getMainLooper())

    private val stateFlow = MutableStateFlow<LobbyState>(LobbyState.Idle)
    val state: StateFlow<LobbyState> = stateFlow

    private val namePrefs = activity.getSharedPreferences("tessel_identity", android.content.Context.MODE_PRIVATE)
    var myName: String = namePrefs.getString("username", null) ?: deviceName()
        private set

    fun setUsername(value: String) {
        if (stateFlow.value != LobbyState.Idle) return
        myName = value.replace('|', ' ').filterNot { it.isISOControl() }.trim().take(18).ifBlank { deviceName() }
        namePrefs.edit().putString("username", myName).apply()
        TapInbox.name = myName
    }

    private class Seat(var endpoint: String?, val name: String, val id: Long = 0L) {
        var connected = true
        var lowBandwidth=false
        var inFlight = 0L
        var inFlightSince = 0L

        /** The direct pipe, once this host has switched to it. Read on the game thread, so guarded by the seat. */
        var pipe: Pipe? = null
        var token = 0L
        var tries = 0
    }

    // Host side: seats 1..7, by player number once the game starts.
    private val seats = arrayOfNulls<Seat>(MAX_PLAYERS)
    private val readyLobby = LobbyReady()
    private var guestStatus: LobbyStatus? = null
    private val waiting = HashMap<Int, Runnable>()

    // Joining side.
    @Volatile private var hostEndpoint: String? = null
    @Volatile private var hostInFlight = 0L
    @Volatile private var hostInFlightSince = 0L
    private var hostName = ""
    private var mySeat = 0
    private var wantCode: String? = null
    private var needsDiscovery = false

    private var hosting = false
    private var code = ""
    var createPrivate=true
    private var accessPin=""
    private var enteredPin=""
    private var directory:RoomDirectory?=null
    private val listing=HostedListing()
    val roomListed:StateFlow<Boolean> = listing.listed
    private val lobbyScope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private data class Admission(val seat:Int,var tries:Int,val timeout:Runnable,val accept:()->Unit)
    private val admissions=mutableMapOf<String,Admission>()
    private var expectedEndpoint:String?=null
    private fun beginAdmission(endpoint:String,seat:Int,accept:()->Unit){
        if(accessPin.isEmpty()){accept();return}
        val timeout=Runnable{rejectPending(endpoint)}
        admissions[endpoint]=Admission(seat,0,timeout,accept)
        main.postDelayed(timeout,45_000)
        sendBytes(endpoint,LobbyAccess.challenge(false))
    }
    private fun forgetPending(endpoint:String):Admission?{
        val candidate=admissions.remove(endpoint)?:return null
        main.removeCallbacks(candidate.timeout)
        return candidate
    }
    private fun rejectPending(endpoint:String){
        val pending=forgetPending(endpoint)?:return
        if(!playing && seats[pending.seat]?.connected==false)seats[pending.seat]=null
        if(endpoint.startsWith("relay:"))sendBytes(endpoint,Wire.bye()) else disconnectEndpoint(endpoint)
    }
    fun submitPin(pin:String){
        if(state.value !is LobbyState.PinRequired || !LobbyAccess.validPin(pin))return
        enteredPin=pin
        hostEndpoint?.let{stateFlow.value=LobbyState.Connecting(hostName);sendBytes(it,LobbyAccess.proof(pin))}
    }
    private fun announceGuest(endpoint:String){
        sendBytes(endpoint,if(LobbyAccess.validPin(enteredPin))LobbyAccess.proof(enteredPin) else Wire.lobbySync())
    }
    private var playing = false
    private var reconnecting = false
    private var resumed = false
    private val found = LinkedHashMap<String, FoundGame>()

    private val tap = TapReader(activity) { result -> onTap(result) }

    /** The co-op run this phone hosted that can be carried on, if any. */
    val save = CoopSave(java.io.File(profileDir,"hosted-runs"))

    val localPlayers = dev.david.tessel.platform.store.LocalPlayers(activity.getSharedPreferences("recent-crews",0))
    var roomName = save.suggestedName()
    private fun transportName() = if (isRelay) "Online" else "Local"
    private fun recordGuests(present: BooleanArray) {
        val encounter=java.util.UUID.randomUUID().toString()
        for(i in 1 until present.size) if(present[i])
            localPlayers.met(localPlayers.key(seatIds[i],encounter,i),seatNames[i])
    }
    fun shareRoom() {
        val text=hostInvitation(state.value,playing,transportName(),roomName)?:return
        val share=android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,text)
        activity.startActivity(android.content.Intent.createChooser(share,"Share room code"))
    }

    /** Stays with this install, so a saved run can give each phone its own seat back. */
    private val myId: Long = activity.getSharedPreferences("tessel", android.content.Context.MODE_PRIVATE).let { prefs ->
        prefs.getLong(KEY_ID, 0L).takeIf { it != 0L } ?: SecureRandom().nextLong().let { if (it == 0L) 1L else it }.also {
            prefs.edit().putLong(KEY_ID, it).apply()
        }
    }

    // Host: the saved run being hosted again, and who sits where in the run being played (read on the game thread).
    private var resuming: Checkpoint? = null
    @Volatile private var seatIds = LongArray(MAX_PLAYERS)
    @Volatile private var seatNames = Array(MAX_PLAYERS) { "" }

    // Joining side: everyone's names by player number, from the host's last roster.
    private var lastRoster: List<String> = emptyList()

    /** Debug builds can switch the direct link off, to compare against Nearby alone. */
    var directAllowed = true
    private var localBluetooth=true
    private var localWifi=true
    private var localNfc=true
    private var onlineSelected=false
    @Volatile private var relay:RelayTransport?=null
    private var relayLocked=false
    private var pendingStart:(()->Unit)?=null
    val isRelay get()=relay!=null
    fun configureLocal(bluetooth:Boolean,wifi:Boolean,nfc:Boolean){
        localBluetooth=bluetooth;localWifi=wifi;localNfc=nfc
        if(!isRelay&&(stateFlow.value is LobbyState.Searching)&&!bluetooth){reset();stateFlow.value=LobbyState.Idle}
        updateTap()
    }
    fun selectOnline(value:Boolean){onlineSelected=value;updateTap()}
    private fun endpoint(id:Int)="relay:$id"
    private fun relayId(endpoint:String)=endpoint.removePrefix("relay:").toIntOrNull()?:-1
    private fun sendBytes(to:String,bytes:ByteArray,latest:Boolean=false):Boolean{
        if(to.startsWith("relay:"))return relay?.send(relayId(to),bytes,latest)==true
        nearby.sendPayload(to,Payload.fromBytes(bytes));return true
    }
    private fun disconnectEndpoint(to:String){if(!to.startsWith("relay:"))nearby.disconnectFromEndpoint(to)}
    fun hostOnline(address:String,allowHttp:Boolean=false,certificatePin:String="",saved:Checkpoint?=null){openRelay(address,true,"",allowHttp,certificatePin,saved)}
    fun joinOnline(address:String,room:String,allowHttp:Boolean=false,certificatePin:String="",pin:String=""){openRelay(address,false,room,allowHttp,certificatePin,guestPin=pin)}
    private fun openRelay(address:String,asHost:Boolean,room:String,allowHttp:Boolean,certificatePin:String,saved:Checkpoint?=null,guestPin:String=""){
        if(!Readiness.internet(activity).canAttempt){stateFlow.value=LobbyState.Ended(Readiness.internet(activity).detail,"No network");return}
        if(RelayTransport.endpoint(address,allowHttp)==null){stateFlow.value=LobbyState.Ended("Enter https://hostname/tessel or tls://hostname:8765. HTTP requires debug opt-in.","Invalid server address");return}
        reset();enteredPin=guestPin;accessPin=if(asHost && createPrivate)LobbyAccess.newPin() else "";onlineSelected=true;hosting=asHost;resuming=if(asHost)saved else null
        directory=if(asHost && address.startsWith("https://"))RoomDirectory(address,certificatePin) else null
        if(asHost && saved!=null) readyLobby.chooseDifficulty(saved.difficulty)
        if(asHost && saved==null)readyLobby.chooseTraining(tutorialRoomRequested)
        if(asHost)readyLobby.set(0,readyLobby.revision,LobbyChoice(game.preferredCharacter,game.legacyOfferMask(),false,game.preferredLook,game.researchMask(),game.expansionProfile(),initialPreset,game.coopEquipment()))
        stateFlow.value=LobbyState.Connecting("Ubuntu server")
        lateinit var connection:RelayTransport
        connection=RelayTransport(address,if(asHost)RelayTransport.CREATE else RelayTransport.JOIN,myName,myId,room,allowHttp,certificatePin){
            e->main.post{if(relay===connection)runCatching{relayEvent(e)}.onFailure{end("Invalid server message.","Server connection ended")}}
        }
        relay=connection;updateTap();connection.start()
    }
    private fun relayEvent(event:RelayEvent){
        when(event){
            is RelayEvent.Created->{
                code=event.code;publishHosting()
                val roomDirectory=directory ?: return
                listing.start(roomDirectory,lobbyScope,LobbyAccess.id()){
                    JSONObject().put("name",LobbyAccess.title(roomName,48).ifBlank{myName}).put("host",myName)
                        .put("private",accessPin.isNotEmpty()).put("pin",accessPin).put("invite",code)
                        .put("seats",activeLobbySeats().size).put("limit",resuming?.players?:MAX_PLAYERS)
                }
            }
            is RelayEvent.Joined->{code=event.code;hostName=event.host;hostEndpoint=endpoint(0);stateFlow.value=LobbyState.Connecting(hostName);announceGuest(endpoint(0))}
            is RelayEvent.Peer->{
                if(!hosting||playing||event.id !in 1 until MAX_PLAYERS)return
                val saved=resuming
                val seat=if(saved==null)(1 until MAX_PLAYERS).firstOrNull{seats[it]==null}
                    else (1 until saved.players).firstOrNull{seats[it]==null&&event.installId!=0L&&saved.ids[it]==event.installId}
                        ?:(1 until saved.players).firstOrNull{seats[it]==null&&!comingBack(saved,it)}
                if(seat==null){sendBytes(endpoint(event.id),Wire.bye());return}
                val endpoint=endpoint(event.id)
                val player=Seat(endpoint,event.name,event.installId).apply{connected=false}
                seats[seat]=player
                beginAdmission(endpoint,seat){player.connected=true;readyLobby.clear(seat);membershipChanged()}
            }
            is RelayEvent.Data->{
                val from=endpoint(event.id)
                if((hosting&&(from in admissions || seatOf(from)>0))||(!hosting&&event.id==0))receiveBytes(from,event.bytes)
            }
            is RelayEvent.Gone->{
                val seat=forgetPending(endpoint(event.id))?.seat ?: seatOf(endpoint(event.id));if(seat>0){seats[seat]=null;readyLobby.clear(seat);membershipChanged()}
            }
            is RelayEvent.Error->end(event.message,"Server connection ended")
            RelayEvent.Locked->{relayLocked=true;val start=pendingStart;pendingStart=null;if(start!=null&&readyLobby.allReady(activeLobbySeats()))start() else end("Room membership or readiness changed. Create a new room and ready everyone again.","Room changed")}
        }
    }

    // Direct link. Sockets are opened and closed on [io], never on the main thread.
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "lobby-io").apply { isDaemon = true } }
    private val random = SecureRandom()
    private var listener: Direct.Listener? = null // io thread only
    private val hostLock = Any()
    private var hostPipe: Pipe? = null // guarded by hostLock
    private var pendingPipe: Pipe? = null
    private var pendingToken = 0L
    private var earlyOn = 0L
    private var savedOffer: Wire.Offer? = null

    /**
     * Phone Wi-Fi naps between packets to save power, which adds delay in
     * spikes. While linked to another phone, this asks Android to keep it
     * awake (on Android 10 and later; older ones get the high-performance mode).
     */
    @Suppress("DEPRECATION")
    private val wifiLock = activity.applicationContext.getSystemService(WifiManager::class.java)?.createWifiLock(
        if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF,
        "Tessel co-op",
    )?.apply { setReferenceCounted(false) }

    init {
        game.onCheckpoint = { cp ->
            if (cp == null) {
                save.clear();true
            } else {
                val ids = seatIds
                val names = seatNames
                for (p in 0 until cp.players) {
                    cp.ids[p] = ids[p]
                    cp.names[p] = names[p]
                }
                save.write(cp).also{ok->if(!ok)main.post{
                    android.widget.Toast.makeText(activity,"Checkpoint write failed. The previous saved run is still available.",android.widget.Toast.LENGTH_LONG).show()
                }}
            }
        }
        game.onCampaignRematch = { save.begin(save.suggestedName(),transportName()) }
        game.onSaved = { cp -> main.post { savedForLater(cp.nextStage) } }
        TapInbox.name = myName
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner){listing.stop();lobbyScope.cancel()}
            override fun onResume(owner: LifecycleOwner) {
                resumed = true
                updateTap()
            }

            override fun onPause(owner: LifecycleOwner) {
                resumed = false
                updateTap()
            }
        })
    }

    /** The host's sends to the other players, by player number. */
    val toPlayers = object : HostLink {
        override fun lowBandwidth(player:Int):Boolean {
            val seat=seats.getOrNull(player) ?: return false
            return synchronized(seat){seat.pipe==null && seat.lowBandwidth}
        }
        override fun canSendSnapshot(player:Int):Boolean {
            val seat=seats.getOrNull(player) ?: return false
            synchronized(seat){
                if(!seat.connected || seat.endpoint==null)return false
                seat.pipe?.let{return it.canSendLatest()}
                return isRelay || seat.inFlight==0L || SystemClock.elapsedRealtime()-seat.inFlightSince>=STALE_MS
            }
        }

        override fun send(player: Int, bytes: ByteArray, latest: Boolean): Boolean {
            val seat = seats.getOrNull(player) ?: return false
            synchronized(seat) {
                seat.pipe?.let { return it.send(bytes, latest) }
                val to = seat.endpoint ?: return false
                if (!seat.connected) return false
                if(to.startsWith("relay:"))return sendBytes(to,bytes,latest)
                if (latest && seat.inFlight != 0L && SystemClock.elapsedRealtime() - seat.inFlightSince < STALE_MS) return false
                val payload = Payload.fromBytes(bytes)
                if (latest) {
                    seat.inFlight = payload.id
                    seat.inFlightSince = SystemClock.elapsedRealtime()
                }
                nearby.sendPayload(to, payload)
                return true
            }
        }
    }

    /** A joining phone's sends to the host. */
    val toHost = object : Link {
        override fun send(bytes: ByteArray, latest: Boolean): Boolean {
            synchronized(hostLock) {
                hostPipe?.let { return it.send(bytes, latest) }
                val to = hostEndpoint ?: return false
                if(to.startsWith("relay:"))return sendBytes(to,bytes,latest)
                if (latest && hostInFlight != 0L && SystemClock.elapsedRealtime() - hostInFlightSince < STALE_MS) return false
                val payload = Payload.fromBytes(bytes)
                if (latest) {
                    hostInFlight = payload.id
                    hostInFlightSince = SystemClock.elapsedRealtime()
                }
                nearby.sendPayload(to, payload)
                return true
            }
        }
    }

    /** With [saved] set, hosts that run again instead of a new one. */
    fun host(saved: Checkpoint? = null) {
        if(!localBluetooth)return
        reset();onlineSelected=false
        resuming = saved
        if (saved != null) readyLobby.chooseDifficulty(saved.difficulty)
        hosting = true
        if(saved==null)readyLobby.chooseTraining(tutorialRoomRequested)
        readyLobby.set(0, readyLobby.revision, LobbyChoice(game.preferredCharacter, game.legacyOfferMask(), false, game.preferredLook,game.researchMask(),game.expansionProfile(),initialPreset,game.coopEquipment()))
        accessPin=LobbyAccess.newPin()
        code=LobbyAccess.id().take(12)
        publishHosting()
        advertise()
        updateTap()
    }

    fun join() {
        if(!localBluetooth)return
        reset();onlineSelected=false
        stateFlow.value = LobbyState.Searching(emptyList())
        discover()
    }

    /** Starts looking if a tap asked to join before this phone was ready to search. */
    fun ensureLooking() {
        if (!needsDiscovery) return
        needsDiscovery = false
        discover()
    }

    fun connect(target: FoundGame,pin:String="") {
        enteredPin=pin
        expectedEndpoint=target.endpointId
        code = target.code
        hostName = target.name
        wantCode = null
        stateFlow.value = LobbyState.Connecting(target.name)
        nearby.requestConnection("$myName|join|$myId", target.endpointId, lifecycle, connectionOptions())
            .addOnFailureListener { e ->
                if (statusOf(e) == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT) return@addOnFailureListener
                stateFlow.value = LobbyState.Searching(found.values.toList(), "Could not connect to ${target.name}. Try again.")
            }
    }

    private fun activeLobbySeats(): List<Int> = listOf(0) + (1 until MAX_PLAYERS).filter { seats[it]?.connected == true }

    private fun membershipChanged() {
        readyLobby.rosterChanged()
        publishHosting()
        broadcastRoster()
        broadcastReady()
    }

    private fun broadcastReady() {
        val active = activeLobbySeats()
        for (p in active.drop(1)) seats[p]?.endpoint?.let {
            sendBytes(it,Wire.lobbyStatus(readyLobby.status(active,p)))
        }
    }

    var tutorialRoomRequested=false
    var initialPreset=0
    fun chooseTraining(value:Boolean){
        if(!hosting || playing || resuming!=null || pendingStart!=null || relayLocked)return
        readyLobby.chooseTraining(value)
        publishHosting()
        broadcastReady()
    }
    fun choosePreset(value:Int){
        if(value !in dev.david.tessel.core.tutorial.Showcase.entries.indices)return
        val old=if(hosting) readyLobby.get(0) else guestStatus?.let{it.choices[it.self]} ?: return
        updateChoice(old.copy(preset=value,ready=false))
    }
    fun chooseCharacter(character: CharacterDef) {
        val old = if (hosting) readyLobby.get(0) else guestStatus?.let { it.choices[it.self] } ?: return
        updateChoice(old.copy(character = character, ready = false, missionMask = game.legacyOfferMask(), appearance = game.preferredLook,researchSkills=game.researchMask(),expansion=game.expansionProfile()))
    }

    fun setReady(value: Boolean) {
        val old = if (hosting) readyLobby.get(0) else guestStatus?.let { it.choices[it.self] } ?: return
        val equipment = game.coopEquipment()
        if (value && !(if (hosting) readyLobby.training else guestStatus?.training == true) && equipment.items.any { it.testOnly }) {
            end("Unequip developer equipment before joining a co-op campaign.", "Co-op equipment")
            return
        }
        updateChoice(old.copy(ready = value, missionMask = game.legacyOfferMask(), appearance = game.preferredLook,
            researchSkills=game.researchMask(),expansion=game.expansionProfile(),equipment=equipment))
    }

    private fun updateChoice(choice: LobbyChoice) {
        if (playing) return
        if (hosting) {
            readyLobby.set(0, readyLobby.revision, choice)
            publishHosting(); broadcastReady()
        } else {
            val s = guestStatus ?: return
            hostEndpoint?.let { sendBytes(it,Wire.lobbyChoice(s.revision,choice)) }
        }
    }

    /** Host only: starts the run on every phone. */
    fun setRoomDifficulty(value: Difficulty) {
        if (!hosting || playing || resuming != null || pendingStart != null || relayLocked) return
        if (readyLobby.chooseDifficulty(value)) { publishHosting(); broadcastReady() }
    }

    fun start() {
        if (!hosting || playing || !readyLobby.allReady(activeLobbySeats()) || arriving.isNotEmpty() || admissions.isNotEmpty()) return
        val choices = activeLobbySeats().map(readyLobby::get)
        if (!readyLobby.training && choices.any { choice -> choice.equipment.items.any { it.testOnly } }) {
            end("Every player needs a preset without developer equipment to start the campaign.", "Co-op equipment")
            return
        }
        if(isRelay&&!relayLocked){
            if(pendingStart==null){pendingStart={start()};if(relay?.lock()!=true){pendingStart=null;end("Unable to lock server room.")}}
            return
        }
        resuming?.let {
            startSaved(it)
            return
        }
        // Seats are packed so players are numbered 1, 2, 3... with no gaps.
        val taken = seats.filterNotNull().filter { it.connected }
        if (taken.isEmpty()) return
        if (!readyLobby.training && !save.begin(roomName,transportName())) {
            end("All hosted save slots are full. Delete a saved run to start a new campaign.", "Saved runs full")
            return
        }
        seats.fill(null)
        taken.forEachIndexed { k, seat -> seats[k + 1] = seat }
        val players = taken.size + 1
        stopLooking()
        playing = true
        listing.stop()
        updateTap()
        val names = listOf(myName) + taken.map { it.name }
        seatNames = Array(MAX_PLAYERS) { names.getOrElse(it) { "" } }
        seatIds = LongArray(MAX_PLAYERS) { if (it == 0) myId else seats[it]?.id ?: 0L }
        broadcastRoster(names)
        game.names = names
        stateFlow.value = LobbyState.Playing(host = true)
        recordGuests(BooleanArray(players){true})
        game.startCoopHost(toPlayers, if(readyLobby.training) Difficulty.EASY else readyLobby.difficulty, players, null, choices,readyLobby.training)
        for (k in 1 until players) offerDirect(k)
    }

    /** Carries on the saved run with whoever came back. Seats nobody filled stay empty. */
    private fun startSaved(cp: Checkpoint) {
        if (!cp.expandedSoloSkills) {
            end("This hosted run uses the old campaign rules. Start a new room for the current skill tree.", "New run required")
            return
        }
        val seated = BooleanArray(cp.players) { it == 0 || seats[it]?.connected == true }
        if (seated.count { it } < 2) return
        if (!game.canResume(cp) || !save.activate(cp)) {
            end("This checkpoint is no longer resumable.", "Run unavailable")
            return
        }
        stopLooking()
        playing = true
        listing.stop()
        resuming = null
        updateTap()
        val names = List(cp.players) { k -> if (k == 0) myName else seats[k]?.takeIf { seated[k] }?.name ?: cp.names[k] }
        seatNames = Array(MAX_PLAYERS) { names.getOrElse(it) { "" } }
        seatIds = LongArray(MAX_PLAYERS) { k ->
            when {
                k == 0 -> myId
                k < cp.players && seated[k] -> seats[k]?.id ?: 0L
                k < cp.players -> cp.ids[k]
                else -> 0L
            }
        }
        broadcastRoster(names)
        game.names = names
        stateFlow.value = LobbyState.Playing(host = true)
        recordGuests(seated)
        game.continueCoopHost(toPlayers, cp, seated)
        for (k in 1 until cp.players) if (seated[k]) offerDirect(k)
    }

    /** Throws away the saved run. */
    fun discardSave() = save.discardSelected()

    /** Host only, while waiting on a dropped phone: play on without it. */
    fun continueWithout() {
        for (seat in waiting.keys.toList()) giveUpOn(seat)
    }

    /**
     * Leaving on purpose: tells everyone, then drops everything. A host who
     * [abandons][abandon] a run also throws away its save.
     */
    fun leave(abandon: Boolean = false) {
        if (abandon && hosting && playing && !readyLobby.training) save.clear()
        tutorialRoomRequested=false
        initialPreset=0
        closePipes()
        val bye = Wire.bye()
        val ends = ArrayList<String>()
        hostEndpoint?.let { ends += it }
        for (s in seats) s?.endpoint?.let { ends += it }
        val online=relay
        if(online==null)for (to in ends) sendBytes(to,bye)
        else {relay=null;online.finish()}
        // Give the goodbye a moment to go out before the links close.
        main.postDelayed({ ends.forEach { disconnectEndpoint(it) } }, 300)
        hostEndpoint = null
        seats.fill(null)
        reset()
        stateFlow.value = LobbyState.Idle
    }

    /** Back to the start after an ended session has been read. */
    fun dismiss() {
        reset()
        stateFlow.value = LobbyState.Idle
    }

    private fun reset() {
        listing.stop();directory=null;accessPin="";enteredPin="";expectedEndpoint=null;lastRoster=emptyList()
        for((endpoint,pending) in admissions){main.removeCallbacks(pending.timeout);disconnectEndpoint(endpoint)}
        admissions.clear()
        relay?.close();relay=null;relayLocked=false;pendingStart=null
        closePipes()
        resuming = null
        stopLooking()
        hostEndpoint?.let { disconnectEndpoint(it) }
        for (s in seats) s?.endpoint?.let { disconnectEndpoint(it) }
        seats.fill(null)
        hostEndpoint = null
        hostInFlight = 0L
        found.clear()
        arriving.clear()
        readyLobby.reset()
        guestStatus = null
        hosting = false
        playing = false
        reconnecting = false
        wantCode = null
        needsDiscovery = false
        for (r in waiting.values) main.removeCallbacks(r)
        waiting.clear()
        main.removeCallbacks(hostGone)
        updateTap()
    }

    private fun stopLooking() {
        if (advertisingRequested) {
            advertisingRequested = false
            nearby.stopAdvertising()
        }
        if (discoveryRequested) {
            discoveryRequested = false
            nearby.stopDiscovery()
        }
    }

    private fun wifiAvailable()=localWifi && Readiness.wifiOn(activity)
    private fun localConnectionType()=if(wifiAvailable()) ConnectionType.BALANCED else ConnectionType.NON_DISRUPTIVE
    private fun connectionOptions()=ConnectionOptions.Builder().setConnectionType(localConnectionType()).build()

    private fun advertise() {
        if(isRelay||!localBluetooth)return
        val options = AdvertisingOptions.Builder().setStrategy(STRATEGY).setConnectionType(localConnectionType()).build()
        advertisingRequested = true
        nearby.startAdvertising(LobbyAccess.advertisement(myName,roomName,code), SERVICE_ID, lifecycle, options)
            .addOnFailureListener { e ->
                if (statusOf(e) == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING) return@addOnFailureListener
                if (!playing) publishHosting(problem = describe(e))
            }
    }

    private fun discover() {
        if(isRelay||!localBluetooth)return
        val options = DiscoveryOptions.Builder().setStrategy(STRATEGY).build()
        discoveryRequested = true
        nearby.startDiscovery(SERVICE_ID, discovery, options)
            .addOnFailureListener { e ->
                if (statusOf(e) == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING) return@addOnFailureListener
                if (!reconnecting) stateFlow.value = LobbyState.Searching(found.values.toList(), describe(e))
            }
    }

    private fun publishHosting(problem: String? = null, tapped: String? = null) {
        val names = seats.filterNotNull().filter { it.connected }.map { it.name }
        val resume = resuming?.let { cp ->
            Resume(
                cp.nextStage,
                cp.difficulty,
                names = (1 until cp.players).map { k -> seats[k]?.takeIf { it.connected }?.name ?: cp.names[k] },
                filled = (1 until cp.players).map { k -> seats[k]?.connected == true },
            )
        }
        stateFlow.value = LobbyState.Hosting(code, names, problem, tapped, resume, readyLobby.status(activeLobbySeats(), 0),accessPin)
    }

    /** [names] by player number, host first; by default everyone in the lobby. */
    private fun broadcastRoster(names: List<String> = listOf(myName) + seats.filterNotNull().filter { it.connected }.map { it.name }) {
        val bytes = Wire.roster(names)
        for (s in seats) if (s != null && s.connected) s.endpoint?.let { sendBytes(it,bytes) }
    }

    private fun seatOf(endpointId: String): Int {
        for (k in 1 until MAX_PLAYERS) if (seats[k]?.endpoint == endpointId) return k
        return -1
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val game=LobbyAccess.found(endpointId,info.endpointName) ?: return
            val theirCode=game.code
            if (reconnecting) {
                if (theirCode == code){expectedEndpoint=endpointId;nearby.requestConnection("$myName|back|$mySeat", endpointId, lifecycle, connectionOptions())}
                return
            }
            found[endpointId] = game
            if (wantCode != null && theirCode == wantCode) {
                connect(game,enteredPin)
                return
            }
            val now = stateFlow.value
            if (now is LobbyState.Searching) stateFlow.value = now.copy(games = found.values.toList())
        }

        override fun onEndpointLost(endpointId: String) {
            found.remove(endpointId)
            val now = stateFlow.value
            if (now is LobbyState.Searching) stateFlow.value = now.copy(games = found.values.toList())
        }
    }

    // Seats being filled, by endpoint, between the knock and the connection result.
    private val arriving = HashMap<String, Int>()

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (!hosting) {
                // Only the selected host may receive the private-room proof.
                if(endpointId==expectedEndpoint)nearby.acceptConnection(endpointId, payloads) else nearby.rejectConnection(endpointId)
                return
            }
            val parts = info.endpointName.split('|')
            val name = parts.getOrElse(0) { "Player" }
            val id = if (parts.getOrNull(1) == "join") parts.getOrNull(2)?.toLongOrNull() ?: 0L else 0L
            val saved = resuming
            val free = { k: Int -> seats[k] == null && k !in arriving.values }
            val seat = if (parts.getOrNull(1) == "back") {
                // A phone that dropped out mid-game, coming back to its own seat.
                val s = parts.getOrNull(2)?.toIntOrNull() ?: -1
                if (playing && s in waiting.keys && s !in arriving.values && admissions.values.none{it.seat==s}) s else -1
            } else if (playing) {
                -1
            } else if (saved != null) {
                // A saved run: each phone gets its own seat back; another phone may take a seat nobody came back to.
                (1 until saved.players).firstOrNull { free(it) && id != 0L && saved.ids[it] == id }
                    ?: (1 until saved.players).firstOrNull { k -> free(k) && !comingBack(saved, k) }
                    ?: -1
            } else {
                (1 until MAX_PLAYERS).firstOrNull(free) ?: -1
            }
            if (seat < 0) {
                nearby.rejectConnection(endpointId)
                return
            }
            arriving[endpointId] = seat
            if (seats[seat] == null) seats[seat] = Seat(null, name, id).apply { connected = false }
            nearby.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            val ok = result.status.statusCode == ConnectionsStatusCodes.STATUS_OK
            if (hosting) {
                val seat = arriving.remove(endpointId) ?: return
                val s = seats[seat] ?: return
                if (!ok) {
                    if (!playing) seats[seat] = null
                    return
                }
                s.endpoint = endpointId
                beginAdmission(endpointId,seat){
                    s.connected = true
                    s.inFlight = 0L
                    updateTap()
                    if (playing) {
                        waiting.remove(seat)?.let { main.removeCallbacks(it) }
                        game.linkRestored(seat)
                        s.tries = 0
                        offerDirect(seat)
                        if (waiting.isEmpty()) {
                            stopLooking()
                            stateFlow.value = LobbyState.Playing(host = true)
                        } else {
                            publishWaiting()
                        }
                    } else {
                        readyLobby.clear(seat)
                        membershipChanged()
                    }
                }
                return
            }

            if (!ok) {
                if (reconnecting) return
                stateFlow.value = LobbyState.Searching(found.values.toList(), "That did not connect. Try again.")
                return
            }
            if(endpointId!=expectedEndpoint){disconnectEndpoint(endpointId);return}
            hostEndpoint = endpointId
            hostInFlight = 0L
            stopLooking()
            updateTap()
            if (reconnecting) {
                if(enteredPin.isNotEmpty())announceGuest(endpointId)
                reconnecting = false
                main.removeCallbacks(hostGone)
                game.linkRestored(0)
                stateFlow.value = LobbyState.Playing(host = false)
            } else {
                stateFlow.value = LobbyState.Connecting(hostName)
                announceGuest(endpointId)
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (hosting) {
                forgetPending(endpointId)?.let{if(!playing)seats[it.seat]=null;return}
                val seat = seatOf(endpointId)
                if (seat < 0) return
                val s = seats[seat] ?: return
                closePipe(seat)
                s.connected = false
                s.endpoint = null
                updateTap()
                if (playing) {
                    // Hold the game for a while in case the phone comes back.
                    val giveUp = Runnable { giveUpOn(seat) }
                    waiting[seat] = giveUp
                    main.postDelayed(giveUp, RECONNECT_MS)
                    game.linkLost(seat)
                    publishWaiting()
                    advertise()
                } else {
                    seats[seat] = null
                    readyLobby.clear(seat)
                    membershipChanged()
                }
                return
            }
            if (endpointId != hostEndpoint) return
            closeHostPipes()
            hostEndpoint = null
            updateTap()
            if (playing) {
                reconnecting = true
                stateFlow.value = LobbyState.Reconnecting(listOf(hostName), host = false)
                game.linkLost(0)
                discover()
                main.postDelayed(hostGone, RECONNECT_MS)
            } else {
                end("$hostName closed the game.")
            }
        }

        override fun onBandwidthChanged(endpointId: String, info: BandwidthInfo) {
            Log.d(TAG, "link quality ${info.quality}")
            val quality = when (info.quality) {
                BandwidthInfo.Quality.HIGH -> 3
                BandwidthInfo.Quality.MEDIUM -> 2
                BandwidthInfo.Quality.LOW -> 1
                else -> 0
            }
            val player=if(hosting)seatOf(endpointId) else 0
            if(hosting)seats.getOrNull(player)?.let{s->synchronized(s){s.lowBandwidth=quality==1}}
            game.setLinkQuality(player,quality)
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            receiveBytes(endpointId,bytes)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.IN_PROGRESS) return
            synchronized(hostLock){if(update.payloadId==hostInFlight)hostInFlight=0L}
            for(s in seats)if(s!=null)synchronized(s){if(s.inFlight==update.payloadId)s.inFlight=0L}
        }
    }

    private fun receiveBytes(endpointId:String,bytes:ByteArray){
        if (Wire.typeOf(bytes) == Wire.VERSION_MISMATCH &&
            (if (hosting) endpointId in admissions || seatOf(endpointId) > 0 else endpointId == hostEndpoint)) {
            end("Update required. Install the same TESSEL build on both phones to play together.")
            return
        }
        if(hosting){
            val pending=admissions[endpointId]
            if(pending!=null){
                if(Wire.typeOf(bytes)!=Wire.LOBBY_SYNC)return
                val pin=LobbyAccess.readProof(bytes)
                if(pin!=null && pin==accessPin){
                    forgetPending(endpointId);pending.accept()
                }else if(pin!=null && ++pending.tries>=5)rejectPending(endpointId)
                else sendBytes(endpointId,LobbyAccess.challenge(pin!=null))
                return
            }
            if(seats.getOrNull(seatOf(endpointId))?.connected!=true)return
            // A challenge and the guest's first proof can cross on either transport.
            if(LobbyAccess.readProof(bytes)!=null)return
        }else if(endpointId==hostEndpoint && LobbyAccess.isChallenge(bytes)){
            val wrong=bytes.last().toInt()!=0
            if(!wrong && LobbyAccess.validPin(enteredPin))announceGuest(endpointId)
            else if(!playing)stateFlow.value=LobbyState.PinRequired(hostName,wrong)
            return
        }
            when (Wire.typeOf(bytes)) {
                Wire.LOBBY_SYNC -> {
                    if (!hosting || playing || seats.getOrNull(seatOf(endpointId))?.connected != true) return
                    if (!Wire.currentLobbyRules(bytes)) { end("Install the same TESSEL build on both phones to play together."); return }
                    if (bytes.size == 8) { broadcastRoster(); broadcastReady() }
                }
                Wire.LOBBY_CHOICE -> {
                    if (!hosting || playing) return
                    val seat = seatOf(endpointId)
                    if (seat <= 0 || seats[seat]?.connected != true) return
                    if(!Wire.currentLobbyRules(bytes)){end("Install the same TESSEL build on both phones to play together.");return}
                    val (epoch, choice) = Wire.readLobbyChoice(bytes) ?: return
                    if (readyLobby.set(seat, epoch, choice)) { publishHosting(); broadcastReady() }
                    else broadcastReady()
                }
                Wire.LOBBY_STATUS -> {
                    if (hosting || playing || endpointId != hostEndpoint) return
                    if(!Wire.currentLobbyRules(bytes)){end("Install the same TESSEL build on both phones to play together.");return}
                    val status = Wire.readLobbyStatus(bytes) ?: return
                    if (guestStatus != null && status.revision < guestStatus!!.revision) return
                    val first = guestStatus == null
                    guestStatus = status
                    if (first) {
                        val choice = status.choices[status.self]
                        if (choice.character != game.preferredCharacter || choice.appearance != game.preferredLook || choice.researchSkills!=game.researchMask() || choice.expansion!=game.expansionProfile()) updateChoice(choice.copy(character = game.preferredCharacter, ready = false, missionMask = game.legacyOfferMask(), appearance = game.preferredLook,researchSkills=game.researchMask(),expansion=game.expansionProfile()))
                    }
                    val now = stateFlow.value
                    if (now is LobbyState.Joined) stateFlow.value = now.copy(readiness = status)
                    else if(now is LobbyState.Connecting || now is LobbyState.PinRequired)
                        stateFlow.value=LobbyState.Joined(hostName,code,lastRoster.ifEmpty{listOf(hostName,myName)},status,privateRoom=enteredPin.isNotEmpty())
                }
                Wire.ROSTER -> {
                    if (hosting || endpointId != hostEndpoint) return
                    val names = Wire.readRoster(bytes)
                    lastRoster = names
                    val now = stateFlow.value
                    if (now is LobbyState.Joined) stateFlow.value = now.copy(players = names)
                }
                Wire.START -> {
                    if (hosting || endpointId != hostEndpoint) return
                    if (playing) {
                        // Play Again on the host: same game, new run.
                        game.deliver(0, bytes)
                        return
                    }
                    if (guestStatus == null) {
                        end("Update required. The host did not confirm the current TESSEL campaign rules.")
                        return
                    }
                    val start = runCatching { Wire.readStart(bytes) }.getOrNull()
                    if (start == null) {
                        end("Update required. The host could not start a compatible TESSEL campaign.")
                        return
                    }
                    mySeat = start.you
                    playing = true
                    val encounter=java.util.UUID.randomUUID().toString()
                    lastRoster.forEachIndexed { i,n -> if(i!=mySeat)localPlayers.recentSeat(encounter,i,n) }
                    game.names = lastRoster
                    stateFlow.value = LobbyState.Playing(host = false)
                    game.startCoopClient(toHost, start.you, start.players,guestStatus?.training==true,start.equipment)
                    savedOffer?.let {
                        savedOffer = null
                        dial(it)
                    }
                }
                Wire.SAVED -> if (!hosting) {
                    end("$hostName saved the game. It carries on at stage ${Wire.readSaved(bytes)} when they host it again and you join.", SAVED_TITLE)
                }
                Wire.DIRECT_OFFER -> {
                    if (isRelay || hosting || !directAllowed || !wifiAvailable()) return
                    val offer = Wire.readDirectOffer(bytes)
                    // The offer can overtake the start; then it waits for it.
                    if (playing) dial(offer) else savedOffer = offer
                }
                Wire.DIRECT_ON -> {
                    if(isRelay)return
                    val token = Wire.readDirectOn(bytes)
                    if (hosting) {
                        val s = seats.getOrNull(seatOf(endpointId)) ?: return
                        // The joining phone's last message through Nearby: let its pipe messages through now.
                        if (token == s.token) s.pipe?.open()
                    } else {
                        hostSwitched(token)
                    }
                }
                Wire.BYE -> {
                    if (hosting) {
                        val seat = seatOf(endpointId)
                        if (seat < 0) return
                        if (playing) {
                            giveUpOn(seat)
                        } else {
                            seats[seat] = null
                            readyLobby.clear(seat)
                            membershipChanged()
                        }
                    } else {
                        end("$hostName left the game.")
                    }
                }
                Wire.VERSION_MISMATCH -> end("These phones have different versions of Tessel. Install the same one on all of them.")
                -1, Wire.HELLO -> Unit
                else -> if(hosting || endpointId==hostEndpoint)game.deliver(if (hosting) seatOf(endpointId) else 0, bytes)
            }
    }

    /** Host: a dropped phone did not come back in time, or left. Its player is gone for this run. */
    private fun giveUpOn(seat: Int) {
        closePipe(seat)
        waiting.remove(seat)?.let { main.removeCallbacks(it) }
        seats[seat]?.endpoint?.let { disconnectEndpoint(it) }
        seats[seat] = null
        game.dropPlayer(seat)
        if (seats.none { it != null }) {
            end("Everyone else left.")
            return
        }
        if (waiting.isEmpty()) {
            stopLooking()
            stateFlow.value = LobbyState.Playing(host = true)
        } else {
            publishWaiting()
        }
    }

    private fun publishWaiting() {
        stateFlow.value = LobbyState.Reconnecting(waiting.keys.sorted().mapNotNull { seats[it]?.name }, host = true)
    }

    private val hostGone = Runnable { end("Lost the connection to $hostName.") }

    private fun end(message: String, title: String = "Game over") {
        reset()
        stateFlow.value = LobbyState.Ended(message, title)
        game.partnerGone()
    }

    /**
     * Host: a seat in a saved run is kept for its own phone while that phone
     * might still turn up, as long as there is another empty seat for a
     * newcomer. Only the last free seats go to other phones.
     */
    private fun comingBack(cp: Checkpoint, k: Int): Boolean {
        if (cp.ids[k] == 0L) return false
        val open = (1 until cp.players).count { seats[it] == null && it !in arriving.values }
        val awaited = (1 until cp.players).count { j -> seats[j] == null && j !in arriving.values && cp.ids[j] != 0L }
        return open > 0 && awaited < open
    }

    /** Host: the run is saved, to carry on at [stage]. Tells everyone, then ends the session; the game screen is already home. */
    private fun savedForLater(stage: Int) {
        val note = Wire.saved(stage)
        val ends = seats.mapNotNull { it?.endpoint }
        closePipes()
        for (to in ends) sendBytes(to,note)
        relay?.let{online->relay=null;online.finish()}
        // Give the message a moment to go out before the links close.
        main.postDelayed({ ends.forEach { disconnectEndpoint(it) } }, 300)
        seats.fill(null)
        reset()
        stateFlow.value = LobbyState.Ended(
            "The game is saved and carries on at stage $stage. To play on, open Play Together and tap Continue. The others join the usual way.",
            SAVED_TITLE,
        )
    }

    // Direct link, host side.

    /** Tells the phone in [seatNo] how to reach this one directly, if this phone is on a local network. */
    private fun offerDirect(seatNo: Int) {
        if (isRelay || !directAllowed || !hosting || !playing || !wifiAvailable()) return
        val seat = seats.getOrNull(seatNo) ?: return
        if (!seat.connected || seat.endpoint == null || seat.pipe != null) return
        val token = random.nextLong().let { if (it == 0L) 1L else it }
        seat.token = token
        seat.tries++
        io.execute {
            val l = listener ?: try {
                Direct.Listener { s, t, socket -> main.post { attach(s, t, socket) } }.also {
                    it.start()
                    listener = it
                }
            } catch (e: IOException) {
                Log.d(TAG, "direct: cannot listen: ${e.message}")
                return@execute
            }
            val addresses = localAddresses().map { it.address }
            if (addresses.isEmpty()) {
                Log.d(TAG, "direct: not on a local network")
                return@execute
            }
            val offer = Wire.directOffer(token, l.port, addresses)
            main.post {
                val s = seats.getOrNull(seatNo) ?: return@post
                if (s.token != token || !playing) return@post
                s.endpoint?.let { nearby.sendPayload(it, Payload.fromBytes(offer)) }
                Log.d(TAG, "direct: offered seat $seatNo ${addresses.joinToString { it.hostAddress ?: "" }} port ${l.port}")
            }
        }
    }

    /** A joining phone connected and said hello. If its token is right, this host switches to the pipe. */
    private fun attach(seatNo: Int, token: Long, socket: Socket) {
        val seat = seats.getOrNull(seatNo)
        val to = seat?.endpoint
        if (seat == null || to == null || !seat.connected || !playing || token == 0L || token != seat.token || seat.pipe != null) {
            io.execute { runCatching { socket.close() } }
            return
        }
        lateinit var pipe: Pipe
        pipe = Pipe(socket, { bytes -> fromPipe(seatNo, bytes) }, { main.post { pipeClosed(seatNo, pipe) } })
        pipe.start()
        synchronized(seat) {
            // The last message through Nearby; everything after this goes through the pipe.
            nearby.sendPayload(to, Payload.fromBytes(Wire.directOn(token)))
            seat.pipe = pipe
        }
        game.setDirect(seatNo, true)
        Log.d(TAG, "direct: seat $seatNo on")
    }

    /** Only game messages travel through a pipe, so they all go straight to the game thread. */
    private fun fromPipe(seatNo: Int, bytes: ByteArray) {
        if (Wire.typeOf(bytes) >= 0) game.deliver(seatNo, bytes)
    }

    private fun pipeClosed(seatNo: Int, pipe: Pipe) {
        val seat = seats.getOrNull(seatNo) ?: return
        synchronized(seat) {
            if (seat.pipe !== pipe) return
            seat.pipe = null
        }
        game.setDirect(seatNo, false)
        Log.d(TAG, "direct: seat $seatNo off, back on Nearby")
        if (seat.tries < DIRECT_TRIES) main.postDelayed({ offerDirect(seatNo) }, DIRECT_RETRY_MS)
    }

    private fun closePipe(seatNo: Int) {
        val seat = seats.getOrNull(seatNo) ?: return
        val pipe = synchronized(seat) { seat.pipe.also { seat.pipe = null } }
        game.setDirect(seatNo, false)
        if (pipe != null) io.execute { pipe.close() }
    }

    // Direct link, joining side.

    /** Tries the host's addresses that share a network with this phone. Off the main thread. */
    private fun dial(offer: Wire.Offer) {
        val seat = mySeat
        io.execute {
            val targets = Direct.reachable(offer.addresses, localAddresses())
            if (targets.isEmpty()) {
                Log.d(TAG, "direct: no shared network with the host")
                return@execute
            }
            val socket = Direct.dial(targets, offer.port, offer.token, seat, ::socketFor)
            if (socket == null) {
                Log.d(TAG, "direct: the host did not answer")
                return@execute
            }
            main.post { attachHost(offer.token, socket) }
        }
    }

    private fun attachHost(token: Long, socket: Socket) {
        if (hosting || !playing || hostEndpoint == null) {
            io.execute { runCatching { socket.close() } }
            return
        }
        lateinit var pipe: Pipe
        pipe = Pipe(socket, { bytes -> fromPipe(0, bytes) }, { main.post { hostPipeClosed(pipe) } })
        pipe.start()
        pendingPipe?.let { old -> io.execute { old.close() } }
        pendingPipe = pipe
        pendingToken = token
        // The host's switch can come through Nearby before this phone has finished connecting.
        if (earlyOn == token) {
            earlyOn = 0L
            hostSwitched(token)
        }
    }

    /** The host's last message through Nearby. Take its pipe messages from here on, and switch this side too. */
    private fun hostSwitched(token: Long) {
        val pipe = pendingPipe
        if (pipe == null || token != pendingToken) {
            earlyOn = token
            return
        }
        pendingPipe = null
        pipe.open()
        val to = hostEndpoint
        synchronized(hostLock) {
            if (to != null) nearby.sendPayload(to, Payload.fromBytes(Wire.directOn(token)))
            hostPipe = pipe
        }
        game.setDirect(0, true)
        Log.d(TAG, "direct: on")
    }

    private fun hostPipeClosed(pipe: Pipe) {
        if (pendingPipe === pipe) pendingPipe = null
        synchronized(hostLock) {
            if (hostPipe !== pipe) return
            hostPipe = null
        }
        game.setDirect(0, false)
        Log.d(TAG, "direct: off, back on Nearby")
    }

    private fun closeHostPipes() {
        val active = synchronized(hostLock) { hostPipe.also { hostPipe = null } }
        val pending = pendingPipe
        pendingPipe = null
        earlyOn = 0L
        game.setDirect(0, false)
        io.execute {
            active?.close()
            pending?.close()
        }
    }

    private fun closePipes() {
        for (k in 1 until MAX_PLAYERS) closePipe(k)
        closeHostPipes()
        savedOffer = null
        io.execute {
            listener?.close()
            listener = null
        }
    }

    /** This phone's addresses on local networks: from the interfaces, and from Android's own list. */
    @Suppress("DEPRECATION")
    private fun localAddresses(): List<LocalAddress> {
        val out = ArrayList(Direct.localAddresses())
        val cm = activity.getSystemService(ConnectivityManager::class.java) ?: return out
        try {
            for (n in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(n)
                if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                val lp = cm.getLinkProperties(n) ?: continue
                for (la in lp.linkAddresses) {
                    val ip = la.address as? Inet4Address ?: continue
                    if (!Direct.isLocal(ip) || out.any { it.address == ip }) continue
                    out += LocalAddress(ip, la.prefixLength)
                }
            }
        } catch (_: SecurityException) {
        }
        return out
    }

    /** A socket tied to the network the host is on, so Android does not send it out over mobile data. */
    @Suppress("DEPRECATION")
    private fun socketFor(target: Inet4Address): Socket {
        val socket = Socket()
        val cm = activity.getSystemService(ConnectivityManager::class.java) ?: return socket
        try {
            for (n in cm.allNetworks) {
                val lp = cm.getLinkProperties(n) ?: continue
                val shared = lp.linkAddresses.any { la ->
                    val a = la.address
                    a is Inet4Address && Direct.sameSubnet(a, target, la.prefixLength)
                }
                if (shared) {
                    n.bindSocket(socket)
                    break
                }
            }
        } catch (_: SecurityException) {
        } catch (_: IOException) {
        }
        return socket
    }

    // NFC. The host reads; everyone else can be read while they are not busy in a run.

    private fun updateTap() {
        val linked = hostEndpoint != null || seats.any { it?.connected == true }
        wifiLock?.let { if (linked && resumed && !isRelay && wifiAvailable()) { if(!it.isHeld)it.acquire() } else if (it.isHeld) it.release() }

        val canRead = resumed && localNfc && localBluetooth && !onlineSelected && !isRelay && hosting && !playing
        tap.set(canRead, if(canRead)NearbyInvite(code,accessPin).encode() else "", myName)
        val canAnswer = resumed && localNfc && localBluetooth && !onlineSelected && !isRelay && !hosting && !playing && hostEndpoint == null
        TapInbox.listener = if (canAnswer) { c, h -> onInvite(c, h) } else null
    }

    private fun onTap(result: TapResult) {
        if (!hosting || playing) return
        when (result) {
            is TapResult.Invited -> publishHosting(tapped = result.name)
            TapResult.Busy -> publishHosting(problem = "That phone needs Tessel open on its home or Play Together screen.")
        }
    }

    private fun onInvite(payload: String, host: String): Boolean {
        val invite=NearbyInvite.read(payload) ?: return false
        val theirCode=invite.room
        if (!localNfc||!localBluetooth||onlineSelected||isRelay||game.mode.value != Mode.HOME) return false
        // Already listed on the Join screen? Go straight there.
        val known = found.values.firstOrNull { it.code == theirCode }
        reset()
        hostName = host
        enteredPin=invite.pin
        if (known != null) {
            connect(known,invite.pin)
            return true
        }
        wantCode = theirCode
        stateFlow.value = LobbyState.Searching(emptyList(), invite = host.ifEmpty { theirCode })
        if (readyToSearch()) {
            discover()
        } else {
            // The lobby screen starts the search once permissions and radios are in order.
            needsDiscovery = true
        }
        return true
    }

    private fun readyToSearch() = localBluetooth && Readiness.missingPermissions(activity).isEmpty() &&
        Readiness.bluetoothOn(activity) && Readiness.locationOk(activity)

    private fun statusOf(e: Exception) = (e as? ApiException)?.statusCode ?: -1

    private fun describe(e: Exception): String {
        val status = statusOf(e)
        return when {
            status == ConnectionsStatusCodes.STATUS_BLUETOOTH_ERROR -> "Bluetooth is not working. Turn it off and on in Android Settings, then retry."
            status in 8030..8049 -> "Nearby permissions missing. Open Manage permissions, allow nearby devices and retry."
            else -> "Could not start (error $status). Check nearby permissions and Bluetooth, then retry."
        }
    }

    private fun deviceName(): String {
        val named = if (Build.VERSION.SDK_INT >= 25) Settings.Global.getString(activity.contentResolver, Settings.Global.DEVICE_NAME) else null
        return (named ?: Build.MODEL ?: "Player").replace("|", " ").take(24)
    }

    private companion object {
        const val TAG = "Tessel"
        const val KEY_ID = "player_id"
        const val SAVED_TITLE = "Saved for later"

        /** Fixed rather than the package name: debug builds carry a suffix and must still find release builds. */
        const val SERVICE_ID = "com.kreatonik.tessel.coop"

        /**
         * One host, up to seven others: a star. The host keeps a link to each
         * phone; the others never talk to each other.
         */
        val STRATEGY: Strategy = Strategy.P2P_STAR

        /** No letters that read as digits (O, I, L) and no digits that read as letters (0, 1). */
        /**
         * A latest-only message waits for the one before it to finish sending.
         * This is only a safety net for a transfer report that never comes;
         * any shorter and a slow link piles up a queue of stale snapshots,
         * which is exactly what makes a joining phone lag behind.
         */
        const val STALE_MS = 1000L
        const val RECONNECT_MS = 20_000L

        /** A broken direct link is offered again after this long, a few times per connection. */
        const val DIRECT_RETRY_MS = 3000L
        const val DIRECT_TRIES = 4
    }
}
