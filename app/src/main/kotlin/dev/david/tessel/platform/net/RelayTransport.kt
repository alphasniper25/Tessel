package dev.david.tessel.platform.net

import dev.david.tessel.core.net.Wire
import java.io.*
import java.net.*
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.SSLException

/** Private relay: normal TLS trust or an explicitly pinned test certificate. */
internal class RelayTransport(
    private val address: String, private val operation: Int, private val name: String,
    private val installId: Long, private val roomCode: String = "", private val allowHttp:Boolean=false,
    private val certificatePin:String="",
    private val event: (RelayEvent) -> Unit,
) {
    companion object {
        const val CREATE=2;const val JOIN=3
        // The deployed relay routes by the outer message type; peers independently validate the game protocol.
        private const val ROUTING_VERSION=36
        const val VERSION=2
        private const val PROBE=1
        private const val MAX=262144
        private fun uri(address:String,allowHttp:Boolean):URI?=runCatching{
            val u=URI(address.trim())
            require(u.host!=null&&u.userInfo==null&&u.query==null&&u.fragment==null)
            require(u.scheme=="tls"||u.scheme=="https"||(u.scheme=="http"&&allowHttp&&dev.david.tessel.BuildConfig.DEBUG))
            require(u.scheme!="tls"||u.path.isNullOrEmpty()||u.path=="/")
            require(u.rawPath.orEmpty().length<=256&&u.rawPath.orEmpty().none{it.isWhitespace()||it.isISOControl()})
            require(u.port==-1||u.port in 1..65535)
            u
        }.getOrNull()
        fun endpoint(address:String,allowHttp:Boolean=false):Pair<String,Int>?=uri(address,allowHttp)?.let{u->
            u.host to if(u.port!=-1)u.port else when(u.scheme){"https"->443;"http"->80;else->8765}
        }
        private fun open(address:String,allowHttp:Boolean,certificatePin:String,onSocket:(Socket)->Unit):Pair<Socket,RelayChannel>{
            val u=uri(address,allowHttp)?:throw IOException("Use https://host/tessel or tls://host:8765; HTTP requires debug opt-in")
            val (host,port)=endpoint(address,allowHttp)!!
            if(certificatePin.isNotBlank()&&(u.scheme=="http"||(!dev.david.tessel.BuildConfig.DEBUG&&!DefaultRelay.isPinnedDefault(address,certificatePin))||RelayCertificate.normalize(certificatePin)==null))throw RelayFailure("Invalid certificate fingerprint. Use HTTPS and the 64 hex digits supplied by Hermes.")
            val raw=Socket().apply{tcpNoDelay=true;keepAlive=true;sendBufferSize=64*1024;receiveBufferSize=64*1024}
            onSocket(raw)
            try{
                raw.connect(InetSocketAddress(host,port),7000)
                raw.soTimeout=8000
                val socket:Socket=if(u.scheme=="http")raw else{
                    val factory=if(certificatePin.isBlank())SSLSocketFactory.getDefault() as SSLSocketFactory else RelayCertificate.factory(certificatePin,host)
                    val tls=factory.createSocket(raw,host,port,true) as SSLSocket
                    onSocket(tls)
                    tls.soTimeout=8000;tls.tcpNoDelay=true
                    tls.enabledProtocols=tls.supportedProtocols.filter{it=="TLSv1.2"||it=="TLSv1.3"}.toTypedArray()
                    tls.sslParameters=tls.sslParameters.apply{endpointIdentificationAlgorithm="HTTPS"}
                    tls.startHandshake()
                    // Enforce again after the handshake (including resumed sessions).
                    if(certificatePin.isNotBlank())RelayCertificate.verify(tls.session.peerCertificates.first() as java.security.cert.X509Certificate,certificatePin,host)
                    tls
                }
                val channel=if(u.scheme=="tls")RawRelayChannel(socket.inputStream,socket.outputStream) else WebRelayChannel(socket.inputStream,socket.outputStream,u,port)
                socket.soTimeout=15000
                return socket to channel
            }catch(e:Exception){runCatching{raw.close()};throw e}
        }
        private fun frame(block:DataOutputStream.()->Unit):ByteArray {
            val b=ByteArrayOutputStream()
            DataOutputStream(b).use{it.block()}
            return b.toByteArray()
        }
        private fun DataOutputStream.text(s:String){val b=s.encodeToByteArray();require(b.size<=256);writeShort(b.size);write(b)}
        private fun DataInputStream.text():String {val n=readUnsignedShort();require(n<=256);return ByteArray(n).also{readFully(it)}.decodeToString()}
        internal fun explain(e:Throwable):String=when(e){
            is UnknownHostException->"Server name not found. Check the hostname, DNS or VPN."
            is SSLException->"Secure connection rejected. The server certificate may have changed or expired. Contact the server operator."
            is java.security.cert.CertificateException->"Server certificate does not match the saved fingerprint, IP or validity period. Check with Hermes."
            is SocketTimeoutException->"Server timed out. Check signal, VPN, port and server status."
            is NoRouteToHostException->"No route to server. Enable Wi-Fi or mobile data and check VPN."
            is ConnectException->"Server refused connection. Check the address, port and whether Hermes started the service."
            is RelayFailure->e.message?:"Server rejected connection."
            is EOFException->"Connection closed. Check Wi-Fi/mobile data or ask the host for a new room."
            is SocketException->"Network connection lost. Check Wi-Fi/mobile data and try again."
            is IOException->if(e.message?.contains("WebSocket")==true)"WebSocket route rejected. Check server URL and /tessel gateway." else "Unable to connect. Check the server address, network and protocol version."
            else->"Unable to connect. Check the server address, network and protocol version."
        }
        fun probe(address:String,allowHttp:Boolean=false,certificatePin:String="",onResult:(Boolean,String)->Unit){
            Thread({
                val result=runCatching{
                    val (socket,channel)=open(address,allowHttp,certificatePin,{})
                    socket.use{
                        socket.soTimeout=5000
                        val started=System.nanoTime()
                        channel.write(byteArrayOf(PROBE.toByte(),VERSION.toByte(),ROUTING_VERSION.toByte()));channel.flush()
                        val b=channel.read()
                        if(b.firstOrNull()==107.toByte())throw RelayFailure(DataInputStream(ByteArrayInputStream(b,1,b.size-1)).text())
                        if(!b.contentEquals(byteArrayOf(101,VERSION.toByte(),ROUTING_VERSION.toByte())))throw RelayFailure("Version mismatch. Update the Ubuntu relay and both phones.")
                        (if(address.startsWith("http://"))"Unencrypted test · relay RTT " else if(certificatePin.isNotBlank())"Pinned TLS verified · relay RTT " else "TLS verified · relay RTT ")+((System.nanoTime()-started)/1_000_000L)+" ms"
                    }
                }
                onResult(result.isSuccess,result.getOrElse{explain(it)})
            },"relay-probe").apply{isDaemon=true;start()}
        }
    }
    @Volatile private var socket:Socket?=null
    @Volatile private var closed=false
    private val queue=ArrayBlockingQueue<ByteArray>(96)
    private val window=RelayWindow(if(operation==CREATE)3 else 4)
    @Volatile private var finishing=false
    @Volatile private var established=false
    private val sendLock=Any()
    fun start(){Thread({run()},"relay-read").apply{isDaemon=true;start()}}
    private fun run(){
        var writer:Thread?=null
        try{
            val (s,channel)=open(address,allowHttp,certificatePin){candidate->socket=candidate;if(closed)candidate.close()}
            if(closed)return
            channel.write(frame{writeByte(operation);writeByte(VERSION);writeByte(ROUTING_VERSION);text(name);writeLong(installId);if(operation==JOIN)text(roomCode)});channel.flush()
            writer=Thread({
                try{
                    var lastPing=System.nanoTime()
                    while(!closed){
                        val data=queue.poll(300,TimeUnit.MILLISECONDS)
                        if(data!=null){
                            channel.write(data)
                            var terminal=data[0]==6.toByte()
                            repeat(3){
                                if(!terminal){
                                    val next=queue.poll()
                                    if(next!=null){channel.write(next);terminal=next[0]==6.toByte()}
                                }
                            }
                            channel.flush()
                            if(terminal)break
                        }
                        val now=System.nanoTime()
                        if(now-lastPing>=3_000_000_000L){channel.write(byteArrayOf(7));channel.flush();lastPing=now}
                        if(window.expired(now))throw SocketTimeoutException("Delivery acknowledgement timeout")
                    }
                }catch(_:Exception){runCatching{s.close()}}
            },"relay-write").apply{isDaemon=true;start()}
            while(!closed){
                val packet=channel.read();val b=DataInputStream(ByteArrayInputStream(packet))
                val e=when(b.readUnsignedByte()){
                    102->{established=true;RelayEvent.Created(b.text())}
                    103->{established=true;RelayEvent.Joined(b.text(),b.text())}
                    104->RelayEvent.Peer(b.readInt(),b.text(),b.readLong())
                    105->{
                        val sender=b.readInt();val seq=b.readInt()
                        if(b.available()<8 || b.readUnsignedByte()!=84 || b.readUnsignedByte()!=83 || b.readUnsignedByte()!=ROUTING_VERSION)
                            throw RelayFailure("Install the same TESSEL build on every phone.")
                        val routedType=b.readUnsignedByte()
                        val payload=ByteArray(b.available()).also{b.readFully(it)}
                        if(Wire.typeOf(payload)!=routedType)throw RelayFailure("Install the same TESSEL build on every phone.")
                        if(!closed&&!finishing){
                            event(RelayEvent.Data(sender,payload))
                            if(seq!=0&&!queue.offer(frame{writeByte(8);writeInt(sender);writeInt(seq)}))throw IOException("Receipt queue full")
                        }
                        null
                    }
                    106->RelayEvent.Gone(b.readInt())
                    107,111->RelayEvent.Error(b.text())
                    108->RelayEvent.Locked
                    109->null
                    110->{window.acknowledge(b.readInt(),b.readInt());null}
                    else->throw IOException("Unknown relay message")
                }
                if(e!=null&&!closed&&!finishing)event(e)
                if(e is RelayEvent.Error)return
            }
        }catch(e:Exception){
            if(!closed&&!finishing)event(RelayEvent.Error(explain(e)))
        }finally{close();writer?.interrupt()}
    }
    fun send(target:Int,bytes:ByteArray,latest:Boolean=false):Boolean=synchronized(sendLock){
        if(closed||finishing||bytes.size>MAX-13||bytes.size<4||Wire.typeOf(bytes)<0)return@synchronized false
        if(latest&&queue.size>24)return@synchronized false
        val seq=if(latest)window.reserve(target,System.nanoTime())?:return@synchronized false else 0
        val ok=queue.offer(frame{writeByte(4);writeInt(target);writeInt(seq);writeByte(84);writeByte(83);writeByte(ROUTING_VERSION);writeByte(Wire.typeOf(bytes));write(bytes)})
        if(!ok){
            if(latest)window.acknowledge(target,seq) else runCatching{socket?.close()}
        }
        ok
    }
    fun lock():Boolean=(!closed&&!finishing&&queue.offer(byteArrayOf(5))).also{if(!it&&!closed)runCatching{socket?.close()}}
    /** Flush previously accepted game frames before closing the session. */
    fun finish(){
        synchronized(sendLock){
            if(closed||finishing)return
            if(!established){close();return}
            finishing=true
            if(!queue.offer(byteArrayOf(6)))close()
        }
    }
    fun close(){closed=true;runCatching{socket?.close()};queue.clear();window.clear()}
}
internal sealed interface RelayEvent{
    data class Created(val code:String):RelayEvent
    data class Joined(val code:String,val host:String):RelayEvent
    data class Peer(val id:Int,val name:String,val installId:Long):RelayEvent
    data class Data(val id:Int,val bytes:ByteArray):RelayEvent
    data class Gone(val id:Int):RelayEvent
    data class Error(val message:String):RelayEvent
    data object Locked:RelayEvent
}

private class RelayFailure(message:String):IOException(message)
