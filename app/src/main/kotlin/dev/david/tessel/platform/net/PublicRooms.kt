package dev.david.tessel.platform.net

import dev.david.tessel.BuildConfig
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal object PublicRooms {
    val defaultOrigin = BuildConfig.ROOM_DIRECTORY_ORIGIN.ifBlank { BuildConfig.ACCOUNT_ORIGIN }
    fun valid(origin:String)=runCatching {
        val uri=URI(origin)
        uri.scheme=="https" && !uri.host.isNullOrBlank() && uri.userInfo==null && uri.fragment==null && uri.query==null && uri.path.orEmpty() in listOf("","/")
    }.getOrDefault(false)
    suspend fun request(origin:String, action:String, body:JSONObject=JSONObject()):JSONObject = withContext(Dispatchers.IO){
        require(valid(origin))
        val conn=URI(origin.trimEnd('/')+"/v1/"+action).toURL().openConnection() as HttpsURLConnection
        try {
            conn.instanceFollowRedirects=false
            conn.connectTimeout=3500
            conn.readTimeout=3500
            conn.requestMethod="POST"
            conn.doOutput=true
            conn.setRequestProperty("Content-Type","application/json")
            conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
            check(conn.responseCode==200)
            conn.inputStream.bufferedReader().use{JSONObject(it.readText())}
        } finally {conn.disconnect()}
    }
}
