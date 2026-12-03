package dev.david.tessel.platform.net

import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.os.Looper
import androidx.activity.ComponentActivity
import dev.david.tessel.core.net.Wire
import dev.david.tessel.platform.game.GameSurfaceView
import java.net.URI
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkInfo

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class Lobby72Test {
    @Test fun nfcPassesTheFallbackProofWithoutAWifiOrManualPinPrompt(){
        val controller=Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity=controller.get()
        val lobby=CoopLobby(activity,GameSurfaceView(activity))
        try{
            lobby.configureLocal(bluetooth=true,wifi=false,nfc=true)
            lobby.selectOnline(false)
            val invite=NearbyInvite("abc123456789","001234")
            val listener=TapInbox.listener
            assertNotNull(listener)
            assertFalse(listener!!("bad invitation","Host"))
            val receiver=Robolectric.buildService(TapService::class.java).create().get()
            val payload="${invite.encode()}|Host".encodeToByteArray()
            val apdu=byteArrayOf(0x80.toByte(),0x10,0,0,payload.size.toByte())+payload
            assertArrayEquals(byteArrayOf(0x90.toByte(),0),receiver.processCommandApdu(apdu,android.os.Bundle()))
            val state=lobby.state.value as LobbyState.Searching
            assertEquals("Host",state.invite)
            fun pending(name:String)=CoopLobby::class.java.getDeclaredField(name).apply{isAccessible=true}.get(lobby)
            assertEquals(invite.room,pending("wantCode"))
            assertEquals(invite.pin,pending("enteredPin"))
            assertFalse(LobbyAccess.advertisement("Host","Fleet",invite.room).contains(invite.pin))
        }finally{lobby.dismiss();controller.pause().stop().destroy()}
    }

    @Test fun nearbyListsByNameAndProtectsTheNumericCode(){
        val id=LobbyAccess.id()
        val ad=LobbyAccess.advertisement("Grega","Stage|41",id)
        val room=requireNotNull(LobbyAccess.found("phone",ad))
        assertEquals("Stage 41",room.title)
        assertEquals("Grega",room.name)
        assertEquals(id,room.code)
        assertNull(LobbyAccess.found("older","Grega|75|P|$id|Fleet"))
        assertNull(LobbyAccess.found("old","Grega|1234"))
        val pin="001293"
        assertFalse(ad.contains(pin))
        assertEquals(pin,LobbyAccess.readProof(LobbyAccess.proof(pin)))
        assertNull(LobbyAccess.readProof(Wire.lobbySync()))
        assertFalse(LobbyAccess.isChallenge(Wire.lobbySync()))
        assertTrue(LobbyAccess.isChallenge(LobbyAccess.challenge(false)))
        repeat(150){assertTrue(LobbyAccess.validPin(LobbyAccess.newPin()))}
    }

    @Suppress("DEPRECATION")
    @Test fun bothRoomTypesUseOnePinnedOriginAndPrivateDirectInvitesStillNeedThePin(){
        val url=System.getenv("TESSEL_TEST_RELAY")
        assumeTrue(url!=null)
        val address=requireNotNull(url)
        require(URI(address).host=="127.0.0.1")
        val cert=requireNotNull(System.getenv("TESSEL_TEST_PIN"))
        val directory=RoomDirectory(address,cert)
        val controller=Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity=controller.get()
        val cm=activity.getSystemService(ConnectivityManager::class.java)!!
        shadowOf(cm).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI,0,true,true))
        val host=CoopLobby(activity,GameSurfaceView(activity))
        // Robolectric shares one preference directory. Give the second test phone its own install ID.
        activity.getSharedPreferences("tessel",0).edit().remove("player_id").commit()
        val guest=CoopLobby(activity,GameSurfaceView(activity))
        host.roomName="Stage 41"
        fun awaitState(label:String,ready:()->Boolean){
            val until=System.nanoTime()+12_000_000_000L
            while(System.nanoTime()<until){
                shadowOf(Looper.getMainLooper()).idle()
                if(ready())return
                Thread.sleep(15)
            }
            fail("$label: host=${host.state.value}, guest=${guest.state.value}")
        }
        try {
            for((privateRoom,direct) in listOf(false to false,true to true,true to false)){
                host.createPrivate=privateRoom
                host.hostOnline(address,false,cert)
                awaitState("host and directory ready"){host.state.value is LobbyState.Hosting && host.roomListed.value}
                val entry=runBlocking{directory.browse()}.single{it.name=="Stage 41"}
                assertEquals(privateRoom,entry.privateRoom)
                assertTrue(entry.matches(" StAGE "))
                assertTrue(entry.matches(host.myName))
                assertFalse(entry.matches("no such room"))
                val room=host.state.value as LobbyState.Hosting
                if(direct){
                    val error=assertThrows(DirectoryFailure::class.java){runBlocking{directory.enter(entry.id,"")}}
                    assertEquals(403,error.status)
                    assertEquals(room.code,runBlocking{directory.enter(entry.id,room.accessPin)})
                    // A shared transport invite must still go through host-side admission.
                    guest.joinOnline(address,room.code,false,cert)
                    awaitState("six-digit code required"){guest.state.value is LobbyState.PinRequired}
                    assertTrue((host.state.value as LobbyState.Hosting).players.isEmpty())
                    val wrong=if(room.accessPin=="000000")"000001" else "000000"
                    guest.submitPin(wrong)
                    awaitState("wrong code rejected"){(guest.state.value as? LobbyState.PinRequired)?.wrong==true}
                    assertTrue((host.state.value as LobbyState.Hosting).players.isEmpty())
                    guest.submitPin(room.accessPin)
                }else{
                    val invite=runBlocking{directory.enter(entry.id,room.accessPin)}
                    guest.joinOnline(address,invite,false,cert,pin=room.accessPin)
                }
                awaitState("admitted"){guest.state.value is LobbyState.Joined && (host.state.value as? LobbyState.Hosting)?.players?.size==1}
                if(privateRoom && !direct){
                    guest.setReady(true)
                    host.setReady(true)
                    awaitState("both ready"){(host.state.value as? LobbyState.Hosting)?.readiness?.choices?.count{it.ready}==2}
                    host.start()
                    awaitState("match started"){host.state.value is LobbyState.Playing && guest.state.value is LobbyState.Playing}
                    awaitState("started room withdrawn"){runBlocking{directory.browse()}.none{it.id==entry.id}}
                }
                guest.dismiss()
                host.dismiss()
                awaitState("room withdrawn"){runBlocking{directory.browse()}.none{it.id==entry.id}}
            }
        }finally{
            guest.dismiss()
            host.dismiss()
            controller.pause().stop().destroy()
        }
    }
}
