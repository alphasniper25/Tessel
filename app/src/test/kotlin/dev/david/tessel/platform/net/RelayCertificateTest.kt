package dev.david.tessel.platform.net

import java.io.File
import java.net.ServerSocket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.nio.file.Files
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import org.junit.Assert.*
import org.junit.Test

class RelayCertificateTest {
    @Test fun fingerprintNormalizationIsStrict(){
        val hex="ab".repeat(32)
        assertEquals(hex,RelayCertificate.normalize("sha256 Fingerprint="+hex.chunked(2).joinToString(":").uppercase()))
        assertEquals(hex,RelayCertificate.normalize(hex))
        assertNull(RelayCertificate.normalize("abc"))
        assertNull(RelayCertificate.normalize("z".repeat(64)))
    }
    @Test fun generatedSelfSignedIpCertificatePassesOnlyItsExactPinAndHost(){
        val dir=Files.createTempDirectory("tessel-tls-test").toFile()
        try{
            val store=File(dir,"test.p12")
            val keytool=File(System.getProperty("java.home"),"bin/keytool").absolutePath
            val process=ProcessBuilder(keytool,"-genkeypair","-alias","test","-keyalg","RSA","-keysize","2048","-validity","2",
                "-dname","CN=127.0.0.1","-ext","SAN=IP:127.0.0.1","-ext","EKU=serverAuth","-storetype","PKCS12",
                "-keystore",store.absolutePath,"-storepass","testpass","-keypass","testpass","-noprompt").redirectErrorStream(true).start()
            assertTrue("keytool timeout",process.waitFor(30,TimeUnit.SECONDS))
            assertEquals(process.inputStream.bufferedReader().readText(),0,process.exitValue())
            val ks=KeyStore.getInstance("PKCS12").apply{store.inputStream().use{load(it,"testpass".toCharArray())}}
            val cert=ks.getCertificate("test") as X509Certificate
            val pin=RelayCertificate.fingerprint(cert)
            RelayCertificate.verify(cert,pin,"127.0.0.1")
            assertThrows(CertificateException::class.java){RelayCertificate.verify(cert,"00".repeat(32),"127.0.0.1")}
            assertThrows(CertificateException::class.java){RelayCertificate.verify(cert,pin,"127.0.0.2")}
            val km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply{init(ks,"testpass".toCharArray())}
            val ctx=SSLContext.getInstance("TLS").apply{init(km.keyManagers,null,null)}
            (ctx.serverSocketFactory.createServerSocket(0) as SSLServerSocket).use{server->
                server.soTimeout=5000
                val task=FutureTask<Unit>{
                    (server.accept() as SSLSocket).use{s->s.soTimeout=5000;s.startHandshake();s.outputStream.write(42);s.outputStream.flush()}
                }
                Thread(task).apply{isDaemon=true;start()}
                (RelayCertificate.factory(pin,"127.0.0.1").createSocket("127.0.0.1",server.localPort) as SSLSocket).use{s->
                    s.soTimeout=5000
                    s.sslParameters=s.sslParameters.apply{endpointIdentificationAlgorithm="HTTPS"}
                    s.startHandshake()
                    assertEquals(42,s.inputStream.read())
                }
                task.get(5,TimeUnit.SECONDS)
            }
        }finally{dir.deleteRecursively()}
    }
}
