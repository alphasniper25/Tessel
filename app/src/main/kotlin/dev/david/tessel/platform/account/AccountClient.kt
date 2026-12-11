package dev.david.tessel.platform.account

import android.app.Activity
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.credentials.*
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dev.david.tessel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

/** Keep only the short-lived TESSEL bearer, encrypted by a non-exportable per-install key. */
internal interface SessionStorage {
    fun read():String?
    fun write(value:String)
    fun clear()
}

internal class SessionVault(context:Context):SessionStorage{
    private companion object {
        val diskLock = Any()
    }

    private val file=AtomicFile(File(context.noBackupFilesDir,"social.session"))
    private val alias="tessel.account.session.v1"
    private fun key():SecretKey{
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey(alias,null) as? SecretKey)?.let{return it}
        return KeyGenerator.getInstance("AES","AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    override fun read():String? = synchronized(diskLock) {
        if(!file.baseFile.exists())return@synchronized null
        runCatching{
            val data=file.readFully()
            require(data.size in 29..512)
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,data,0,12))
            String(cipher.doFinal(data,12,data.size-12),Charsets.UTF_8)
        }.getOrNull()
    }
    override fun write(value:String) = synchronized(diskLock) {
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val data=cipher.iv+cipher.doFinal(value.toByteArray())
        val stream=file.startWrite()
        try{stream.write(data);file.finishWrite(stream)}catch(e:Exception){file.failWrite(stream);throw e}
    }
    override fun clear() = synchronized(diskLock) { file.delete() }
}

internal class AccountClient(
    private val vault:SessionStorage,originText:String,private val audience:String,
    private val connect:(java.net.URL)->HttpsURLConnection={it.openConnection() as HttpsURLConnection}
){
    constructor(context:Context):this(SessionVault(context.applicationContext),BuildConfig.ACCOUNT_ORIGIN,BuildConfig.GOOGLE_AUDIENCE)
    private val origin=runCatching{URI(originText).takeIf{it.scheme=="https"&&it.host!=null&&it.userInfo==null&&it.query==null&&it.fragment==null&&it.path in listOf("","/")}}.getOrNull()
    val configured=origin!=null&&audience.isNotBlank()
    suspend fun signedIn()=withContext(Dispatchers.IO){vault.read()!=null}

    suspend fun request(action:String,body:JSONObject=JSONObject(),authenticated:Boolean=true):JSONObject=withContext(Dispatchers.IO){
        check(configured){"Staging endpoint and Google client ID required"}
        val connection=connect(origin!!.resolve("/v1/$action").toURL())
        try{
            connection.requestMethod="POST";connection.doOutput=true;connection.instanceFollowRedirects=false
            connection.connectTimeout=8000;connection.readTimeout=12000
            connection.setRequestProperty("Content-Type","application/json")
            if(authenticated)connection.setRequestProperty("Authorization","Bearer "+(vault.read()?:error("Sign in again")))
            connection.outputStream.use{it.write(body.toString().toByteArray())}
            val status=connection.responseCode
            if(status==401&&authenticated)vault.clear()
            val stream=if(status in 200..299)connection.inputStream else connection.errorStream
            val response=stream?.bufferedReader()?.use{reader->
                val buffer=CharArray(2048);val text=StringBuilder()
                while(true){val n=reader.read(buffer);if(n<0)break;check(text.length+n<=32768);text.append(buffer,0,n)}
                JSONObject(text.toString())
            }?:error("Account service unavailable")
            check(status in 200..299){response.optString("error","Account service unavailable")}
            if(action in listOf("logout","delete"))vault.clear()
            response
        }finally{connection.disconnect()}
    }

    suspend fun signIn(activity:Activity){
        val nonce=request("challenge",authenticated=false).getString("nonce")
        val option=GetSignInWithGoogleOption.Builder(audience).setNonce(nonce).build()
        val manager=CredentialManager.create(activity)
        val result=manager.getCredential(activity,GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
        check(result is CustomCredential&&result.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL){"Google sign-in required"}
        val token=GoogleIdTokenCredential.createFrom(result.data).idToken
        exchange(nonce,token)
    }

    internal suspend fun exchange(nonce:String,token:String){
        val session=request("exchange",JSONObject().put("nonce",nonce).put("token",token),false).getString("session")
        withContext(Dispatchers.IO){vault.write(session)}
    }
}

