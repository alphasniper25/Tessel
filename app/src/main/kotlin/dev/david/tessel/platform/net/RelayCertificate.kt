package dev.david.tessel.platform.net

import java.net.InetAddress
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/** Explicit per-endpoint identity for a privately operated relay. No system
 * trust store changes, no trust-all manager, no automatic certificate fallback.
 * The leaf must match the independently supplied SHA-256 fingerprint AND
 * its validity period and subject alternative name must match the endpoint. */
internal object RelayCertificate {
    fun normalize(input:String):String? {
        val raw=input.trim().replace(Regex("(?i)^sha\\s*[-]?\\s*256\\s*(fingerprint)?\\s*[:=]?\\s*"),"")
        val hex=raw.replace(Regex("[:\\s]"),"").lowercase(Locale.ROOT)
        return hex.takeIf{it.length==64&&it.all{ch->ch in '0'..'9'||ch in 'a'..'f'}}
    }

    private fun digest(hex:String)=ByteArray(32){i->hex.substring(i*2,i*2+2).toInt(16).toByte()}
    fun fingerprint(certificate:X509Certificate):String =
        MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString(""){ "%02x".format(Locale.ROOT,it.toInt() and 255) }

    private fun ipBytes(host:String):ByteArray? {
        val h=host.removePrefix("[").removeSuffix("]")
        if(':' in h){
            if(h.any{it !in "0123456789abcdefABCDEF:."})return null
            return runCatching{InetAddress.getByName(h).address}.getOrNull()
        }
        val parts=h.split('.')
        if(parts.size!=4||parts.any{it.isEmpty()||it.any{ch->ch !in '0'..'9'}||(it.toIntOrNull()?:-1) !in 0..255})return null
        return ByteArray(4){parts[it].toInt().toByte()}
    }
    fun matchesHost(certificate:X509Certificate,host:String):Boolean {
        val ip=ipBytes(host)
        val sans=certificate.subjectAlternativeNames?:return false
        return sans.any{entry->
            val value=entry.getOrNull(1)
            when {
                ip!=null&&entry.getOrNull(0)==7 -> {
                    val candidate=when(value){is ByteArray->value;is String->ipBytes(value);else->null}
                    candidate!=null&&MessageDigest.isEqual(ip,candidate)
                }
                ip==null&&entry.getOrNull(0)==2 -> (value as? String)?.equals(host,true)==true
                else->false
            }
        }
    }

    fun verify(certificate:X509Certificate,expected:String,host:String) {
        val pin=normalize(expected)?:throw CertificateException("Invalid relay fingerprint")
        if(!MessageDigest.isEqual(digest(pin),MessageDigest.getInstance("SHA-256").digest(certificate.encoded)))
            throw CertificateException("Relay fingerprint mismatch")
        certificate.checkValidity()
        if(!matchesHost(certificate,host))throw CertificateException("Relay certificate IP/hostname mismatch")
        val usage=certificate.extendedKeyUsage
        if(usage!=null&&"1.3.6.1.5.5.7.3.1" !in usage&&"2.5.29.37.0" !in usage)
            throw CertificateException("Certificate is not for TLS servers")
    }

    fun factory(pin:String,host:String):SSLSocketFactory {
        require(normalize(pin)!=null)
        val manager=object:X509TrustManager {
            override fun getAcceptedIssuers():Array<X509Certificate> = emptyArray()
            override fun checkClientTrusted(chain:Array<out X509Certificate>?,authType:String?) {
                throw CertificateException("Client certificates not supported")
            }
            override fun checkServerTrusted(chain:Array<out X509Certificate>?,authType:String?) {
                val cert=chain?.firstOrNull()?:throw CertificateException("No server certificate")
                verify(cert,pin,host)
            }
        }
        return SSLContext.getInstance("TLS").apply{init(null,arrayOf(manager),null)}.socketFactory
    }
}
