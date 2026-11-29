package dev.david.tessel.platform.net

import java.io.*
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** One relay body per WebSocket binary message. Plain TLS keeps its original
 * length-prefix framing; HTTPS/HTTP performs a standard RFC6455 upgrade. */
internal interface RelayChannel {
    fun read():ByteArray
    fun write(data:ByteArray)
    fun flush()
}
internal class RawRelayChannel(input:InputStream,output:OutputStream):RelayChannel{
    private val reader=DataInputStream(BufferedInputStream(input))
    private val writer=DataOutputStream(BufferedOutputStream(output))
    override fun read():ByteArray{
        val n=reader.readInt();if(n !in 1..262144)throw IOException("Invalid relay frame")
        return ByteArray(n).also{reader.readFully(it)}
    }
    override fun write(data:ByteArray){require(data.size in 1..262144);writer.writeInt(data.size);writer.write(data)}
    override fun flush(){writer.flush()}
}
internal class WebRelayChannel(input:InputStream,output:OutputStream,uri:URI,port:Int):RelayChannel{
    private val reader=DataInputStream(BufferedInputStream(input))
    private val writer=DataOutputStream(BufferedOutputStream(output))
    private val random=SecureRandom()
    private val writeLock=Any()
    init{
        val key=Base64.getEncoder().encodeToString(ByteArray(16).also{random.nextBytes(it)})
        val path=uri.rawPath?.takeIf{it.isNotEmpty()}?:"/tessel"
        val hostname=uri.host
        val host=if(hostname.contains(':')&&!hostname.startsWith("["))"[$hostname]" else hostname
        val hostHeader="$host:$port"
        writer.write(("GET $path HTTP/1.1\r\nHost: $hostHeader\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n\r\n").toByteArray(Charsets.US_ASCII))
        writer.flush()
        val headers=ByteArrayOutputStream()
        var tail=0
        while(headers.size()<8192){
            val b=reader.read();if(b<0)throw EOFException("Incomplete WebSocket upgrade")
            headers.write(b);tail=(tail shl 8) or b
            if(tail==0x0d0a0d0a)break
        }
        if(tail!=0x0d0a0d0a)throw IOException("WebSocket response headers too large")
        val lines=headers.toString("US-ASCII").split("\r\n")
        if(!lines.first().startsWith("HTTP/1.1 101 ")&&!lines.first().startsWith("HTTP/1.0 101 "))throw IOException("WebSocket upgrade refused. Check /tessel route.")
        val h=lines.drop(1).filter{it.contains(':')}.associate{it.substringBefore(':').trim().lowercase(java.util.Locale.US) to it.substringAfter(':').trim()}
        val expected=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII)))
        if(h["sec-websocket-accept"]!=expected||!h["upgrade"].equals("websocket",true)||h["connection"]?.split(',')?.any{it.trim().equals("upgrade",true)}!=true)throw IOException("Invalid WebSocket upgrade")
        if(h.containsKey("sec-websocket-extensions"))throw IOException("Unexpected WebSocket extension")
    }
    private fun sendFrame(op:Int,data:ByteArray,flush:Boolean=false)=synchronized(writeLock){
        require(data.size<=262144)
        writer.writeByte(0x80 or op)
        when{
            data.size<126->writer.writeByte(0x80 or data.size)
            data.size<=65535->{writer.writeByte(0xfe);writer.writeShort(data.size)}
            else->{writer.writeByte(0xff);writer.writeLong(data.size.toLong())}
        }
        val mask=ByteArray(4).also{random.nextBytes(it)};writer.write(mask)
        val encoded=ByteArray(data.size){i->(data[i].toInt() xor mask[i and 3].toInt()).toByte()}
        writer.write(encoded);if(flush)writer.flush()
    }
    override fun read():ByteArray{
        while(true){
            val a=reader.readUnsignedByte();val b=reader.readUnsignedByte();val op=a and 15
            if(a and 0x80==0||a and 0x70!=0||b and 0x80!=0)throw IOException("Unsupported WebSocket frame")
            val length=when(val n=b and 127){126->reader.readUnsignedShort().toLong();127->reader.readLong();else->n.toLong()}
            if(length<0||length>262144||(op>=8&&length>125))throw IOException("Invalid WebSocket length")
            val data=ByteArray(length.toInt()).also{reader.readFully(it)}
            when(op){2->{if(data.isEmpty())throw IOException("Empty relay body");return data}
                8->throw EOFException("WebSocket closed")
                9->sendFrame(10,data,true)
                10->Unit
                else->throw IOException("Unsupported WebSocket opcode")}
        }
    }
    override fun write(data:ByteArray){require(data.isNotEmpty());sendFrame(2,data)}
    override fun flush(){synchronized(writeLock){writer.flush()}}
}
