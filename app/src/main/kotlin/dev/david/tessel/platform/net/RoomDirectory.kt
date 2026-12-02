package dev.david.tessel.platform.net

import java.io.IOException
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

internal data class ListedRoom(val id:String,val name:String,val host:String,val privateRoom:Boolean,val seats:Int,val limit:Int){
    fun matches(query:String)=name.contains(query.trim(),true)||host.contains(query.trim(),true)
}

internal class DirectoryFailure(val status:Int):IOException()
internal interface RoomBrowser {
    suspend fun browse():List<ListedRoom>
    suspend fun enter(id:String,code:String):String
}

internal class RoomDirectory(private val address:String=DefaultRelay.URL,private val pin:String=DefaultRelay.PIN):RoomBrowser {
    private val endpoint=URI(address.trimEnd('/')+"/lobbies/")
    private val tls by lazy { if(pin.isBlank()) HttpsURLConnection.getDefaultSSLSocketFactory() else RelayCertificate.factory(pin,endpoint.host) }

    private suspend fun call(action:String,body:JSONObject):JSONObject=withContext(Dispatchers.IO){
        val conn=endpoint.resolve(action).toURL().openConnection() as HttpsURLConnection
        try{
            conn.instanceFollowRedirects=false
            conn.sslSocketFactory=tls
            conn.connectTimeout=3500
            conn.readTimeout=3500
            conn.requestMethod="POST"
            conn.doOutput=true
            conn.setRequestProperty("Content-Type","application/json")
            conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
            if(conn.responseCode!=200)throw DirectoryFailure(conn.responseCode)
            conn.inputStream.bufferedReader().use{JSONObject(it.readText())}
        }finally{conn.disconnect()}
    }

    override suspend fun browse():List<ListedRoom>{
        val rows=call("browse",JSONObject()).getJSONArray("rooms")
        return List(rows.length()){i->rows.getJSONObject(i).let{
            ListedRoom(it.getString("id"),it.getString("name"),it.getString("host"),it.getBoolean("private"),it.getInt("seats"),it.getInt("limit"))
        }}
    }
    override suspend fun enter(id:String,code:String)=call("enter",JSONObject().put("id",id).put("pin",code)).getString("invite")
    suspend fun publish(data:JSONObject){call("publish",data)}
    suspend fun withdraw(id:String,lease:String){call("withdraw",JSONObject().put("id",id).put("lease",lease))}
}

/** Owned by the host session. Browsing away from the screen does not unlist a waiting room. */
internal class HostedListing{
    val listed=MutableStateFlow(false)
    private var job:Job?=null
    private var generation=0
    fun start(directory:RoomDirectory,scope:CoroutineScope, id:String, details:()->JSONObject){
        stop()
        val g=generation
        val lease=java.util.UUID.randomUUID().toString().replace("-","")
        job=scope.launch{
            try{
                while(isActive){
                    val body=details().put("id",id).put("lease",lease)
                    val ok=try{directory.publish(body);true}catch(e:IOException){false}catch(e:org.json.JSONException){false}
                    if(g==generation)listed.value=ok
                    delay(if(ok)10_000 else 5_000)
                }
            }finally{
                withContext(NonCancellable){runCatching{directory.withdraw(id,lease)}}
            }
        }
    }
    fun stop(){generation++;job?.cancel();job=null;listed.value=false}
}
