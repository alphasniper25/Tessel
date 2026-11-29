package dev.david.tessel.platform.net

import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class RelayWebChannelTest{
    @Test fun binaryUpgradeMaskingAndPingUseExactPath(){
        ServerSocket(0).use{server->
            server.soTimeout=5000
            val task=FutureTask<Unit>{
                server.accept().use{s->
                    s.soTimeout=5000
                    val input=DataInputStream(BufferedInputStream(s.getInputStream()))
                    val out=DataOutputStream(s.getOutputStream())
                    val headers=ByteArrayOutputStream();var tail=0
                    while(tail!=0x0d0a0d0a){val b=input.readUnsignedByte();headers.write(b);tail=(tail shl 8) or b;require(headers.size()<8192)}
                    val text=headers.toString("US-ASCII")
                    assertTrue(text.startsWith("GET /tessel HTTP/1.1\r\n"))
                    val key=text.split("\r\n").first{it.startsWith("Sec-WebSocket-Key:")}.substringAfter(':').trim()
                    val accept=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII)))
                    out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n").toByteArray());out.flush()
                    fun frame(op:Int,expected:ByteArray){
                        assertEquals(0x80 or op,input.readUnsignedByte());val n=input.readUnsignedByte()
                        assertTrue(n and 128!=0);val length=n and 127
                        val mask=ByteArray(4).also{input.readFully(it)}
                        val bytes=ByteArray(length).also{input.readFully(it)}
                        for(i in bytes.indices)bytes[i]=(bytes[i].toInt() xor mask[i and 3].toInt()).toByte()
                        assertArrayEquals(expected,bytes)
                    }
                    frame(2,byteArrayOf(1,2,36))
                    out.write(byteArrayOf(0x89.toByte(),2,5,6));out.write(byteArrayOf(0x82.toByte(),3,101,2,36));out.flush()
                    frame(10,byteArrayOf(5,6))
                }
            }
            Thread(task).apply{isDaemon=true;start()}
            Socket("127.0.0.1",server.localPort).use{s->
                s.soTimeout=5000
                val c=WebRelayChannel(s.getInputStream(),s.getOutputStream(),URI("http://127.0.0.1/tessel"),server.localPort)
                c.write(byteArrayOf(1,2,36));c.flush()
                assertArrayEquals(byteArrayOf(101,2,36),c.read())
            }
            task.get(5,TimeUnit.SECONDS)
        }
    }
}
