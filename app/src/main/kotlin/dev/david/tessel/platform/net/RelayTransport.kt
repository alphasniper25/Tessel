package dev.david.tessel.platform.net

import dev.david.tessel.core.net.Wire
import java.io.*
import java.net.*
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** TLS-only private relay. Hostname and Android trust-chain validation are mandatory. */
internal class RelayTransport(
    private val address: String, private val operation: Int, private val name: String,
    private val installId: Long, private val roomCode: String = "",
    private val event: (RelayEvent) -> Unit,
) {
    companion object {
        const val CREATE=2;const val JOIN=3
        private const val PROBE=1
        private const val MAX=262144
        fun endpoint(address:String):Pair<String,Int>?=runCatching{
            val u=URI(address.trim())
            require(u.scheme=="tls"&&u.host!=null&&u.userInfo==null&&u.query==null&&u.fragment==null&&(u.path.isNullOrEmpty()||u.path=="/"))
            val port=if(u.port==-1)8765 else u.port
            require(port in 1..65535)
            u.host to port
        }.getOrNull()
        private fun open(address:String,onSocket:(Socket)->Unit):SSLSocket{
            val (host,port)=endpoint(address)?:throw IOException("Use tls://hostname:8765")
            val raw=Socket()
            onSocket(raw)
            try{
                raw.connect(InetSocketAddress(host,port),8000)
                val factory=SSLSocketFactory.getDefault() as SSLSocketFactory
                val tls=factory.createSocket(raw,host,port,true) as SSLSocket
                onSocket(tls)
                tls.soTimeout=60000
                tls.tcpNoDelay=true
                tls.sslParameters=tls.sslParameters.apply{endpointIdentificationAlgorithm="HTTPS"}
                tls.startHandshake()
                return tls
            }catch(e:Exception){runCatching{raw.close()};throw e}
        }
        private fun frame(block:DataOutputStream.()->Unit):ByteArray {
            val b=ByteArrayOutputStream()
            DataOutputStream(b).use{it.block()}
            return b.toByteArray()
        }
        private fun write(out:DataOutputStream,b:ByteArray){
            require(b.size in 1..MAX)
            out.writeInt(b.size);out.write(b);out.flush()
        }
        private fun read(input:DataInputStream):ByteArray{
            val n=input.readInt();if(n !in 1..MAX)throw IOException("Invalid relay frame")
            return ByteArray(n).also{input.readFully(it)}
        }
        private fun DataOutputStream.text(s:String){val b=s.encodeToByteArray();require(b.size<=256);writeShort(b.size);write(b)}
        private fun DataInputStream.text():String {val n=readUnsignedShort();require(n<=256);return ByteArray(n).also{readFully(it)}.decodeToString()}
        fun probe(address:String,onResult:(Boolean,String)->Unit){
            Thread({
                val result=runCatching{
                    val started=System.nanoTime()
                    open(address,{}).use{socket->
                        write(DataOutputStream(socket.outputStream),byteArrayOf(PROBE.toByte(),1,Wire.VERSION.toByte()))
                        val b=read(DataInputStream(socket.inputStream))
                        require(b.contentEquals(byteArrayOf(101,1,Wire.VERSION.toByte()))){"Relay/game protocol mismatch"}
                    }
                    "TLS verified · "+((System.nanoTime()-started)/1_000_000L)+" ms setup"
                }
                onResult(result.isSuccess,result.getOrElse{"Connection failed · check address, certificate and server"})
            },"relay-probe").apply{isDaemon=true;start()}
        }
    }
    @Volatile private var socket:Socket?=null
    @Volatile private var closed=false
    private val queue=ArrayBlockingQueue<ByteArray>(64)
    fun start(){Thread({run()},"relay-read").apply{isDaemon=true;start()}}
    private fun run(){
        var writer:Thread?=null
        try{
            val s=open(address){candidate->socket=candidate;if(closed)candidate.close()}
            if(closed)return
            val out=DataOutputStream(BufferedOutputStream(s.outputStream))
            val input=DataInputStream(BufferedInputStream(s.inputStream))
            write(out,frame{writeByte(operation);writeByte(1);writeByte(Wire.VERSION);text(name);writeLong(installId);if(operation==JOIN)text(roomCode)})
            writer=Thread({
                try{
                    while(!closed){
                        val data=queue.poll(15,TimeUnit.SECONDS)?:byteArrayOf(7)
                        write(out,data)
                    }
                }catch(_:Exception){runCatching{s.close()}}
            },"relay-write").apply{isDaemon=true;start()}
            while(!closed){
                val packet=read(input);val b=DataInputStream(ByteArrayInputStream(packet))
                val e=when(b.readUnsignedByte()){
                    102->RelayEvent.Created(b.text())
                    103->RelayEvent.Joined(b.text(),b.text())
                    104->RelayEvent.Peer(b.readInt(),b.text(),b.readLong())
                    105->RelayEvent.Data(b.readInt(),ByteArray(b.available()).also{b.readFully(it)})
                    106->RelayEvent.Gone(b.readInt())
                    107->RelayEvent.Error(b.text())
                    108->RelayEvent.Locked
                    109->null
                    else->throw IOException("Unknown relay message")
                }
                if(e!=null&&!closed)event(e)
                if(e is RelayEvent.Error)return
            }
        }catch(_:Exception){
            if(!closed)event(RelayEvent.Error("Server connection closed or unavailable. Check the test server and TLS certificate."))
        }finally{close();writer?.interrupt()}
    }
    fun send(target:Int,bytes:ByteArray,latest:Boolean=false):Boolean{
        if(closed||bytes.size>MAX-5||bytes.size<4)return false
        if(latest&&queue.size>8)return false
        val ok=queue.offer(frame{writeByte(4);writeInt(target);write(bytes)})
        if(!ok&&!latest){runCatching{socket?.close()}}
        return ok
    }
    fun lock():Boolean=(!closed&&queue.offer(byteArrayOf(5))).also{if(!it&&!closed)runCatching{socket?.close()}}
    fun close(){closed=true;runCatching{socket?.close()};queue.clear()}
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
