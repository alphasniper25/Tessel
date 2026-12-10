package dev.david.tessel.platform.account

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class AccountStagingTest{
    private class MemorySession:SessionStorage{
        var token:String?=null
        override fun read()=token
        override fun write(value:String){token=value}
        override fun clear(){token=null}
    }
    @Test fun realHttpsAndroidClientAndSqliteService()=runBlocking{
        val root=generateSequence(File(System.getProperty("user.dir")).absoluteFile){it.parentFile}.first{File(it,"accounts/service.py").exists()}
        val dir=Files.createTempDirectory("tessel-accounts").toFile()
        var server:Process?=null
        try{
            val cert=File(dir,"cert.pem")
            val gen=ProcessBuilder("openssl","req","-x509","-newkey","rsa:2048","-nodes","-days","1","-subj","/CN=localhost","-addext","subjectAltName=DNS:localhost","-keyout",File(dir,"key.pem").path,"-out",cert.path)
                .redirectErrorStream(true).start()
            gen.inputStream.readBytes();assertEquals(0,gen.waitFor())
            val fixture=File(root,"app/src/test/resources/account_fixture.py")
            server=ProcessBuilder(System.getenv("PYTHON") ?: "python3","-B",fixture.path,File(root,"accounts").path,dir.path).redirectError(ProcessBuilder.Redirect.INHERIT).start()
            val origin="https://localhost:"+server.inputStream.bufferedReader().readLine().toInt()
            val ca=KeyStore.getInstance(KeyStore.getDefaultType()).apply{
                load(null);cert.inputStream().use{setCertificateEntry("test CA",CertificateFactory.getInstance("X.509").generateCertificate(it))}
            }
            val tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply{init(ca)}
            val tls=SSLContext.getInstance("TLS").apply{init(null,tm.trustManagers,null)}
            fun client()=AccountClient(MemorySession(),origin,"test-web"){url->(url.openConnection() as HttpsURLConnection).apply{sslSocketFactory=tls.socketFactory}}
            val a=client();val b=client()
            suspend fun login(c:AccountClient,name:String):String{
                val nonce=c.request("challenge",authenticated=false).getString("nonce")
                c.exchange(nonce,"$name/$nonce")
                return c.request("list").getString("code")
            }
            val alice=login(a,"alice");val bob=login(b,"bob")
            a.request("request",JSONObject().put("code",bob))
            assertEquals("incoming",b.request("list").getJSONArray("contacts").getJSONObject(0).getString("state"))
            b.request("accept",JSONObject().put("code",alice))
            assertEquals("friend",a.request("list").getJSONArray("contacts").getJSONObject(0).getString("state"))
            b.request("block",JSONObject().put("code",alice));assertEquals(0,a.request("list").getJSONArray("contacts").length())
            a.request("logout");assertFalse(a.signedIn())
            assertFalse(AccountClient(MemorySession(),"http://localhost","test-web").configured)
        }finally{server?.destroyForcibly()?.waitFor();dir.deleteRecursively()}
    }
}
