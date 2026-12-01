package dev.david.tessel.platform.game

import dev.david.tessel.platform.net.RelayEvent
import dev.david.tessel.platform.net.RelayTransport
import java.net.URI
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Optional two-client play-through against a pinned loopback copy of the owner's 18.6 relay. */
internal class RelayTestRoom private constructor(val host:RelayTransport,val guest:RelayTransport):AutoCloseable {
    override fun close(){guest.close();host.close()}
    companion object {
        fun open(hostGame:GameSurfaceView, guestGame:GameSurfaceView):RelayTestRoom? {
            val url=System.getenv("TESSEL_TEST_RELAY") ?: return null
            require(URI(url).host=="127.0.0.1" && URI(url).scheme=="https")
            val pin=requireNotNull(System.getenv("TESSEL_TEST_PIN"))
            val h=LinkedBlockingQueue<RelayEvent>()
            val g=LinkedBlockingQueue<RelayEvent>()
            val host=RelayTransport(url,RelayTransport.CREATE,"Host",1,certificatePin=pin){e->
                if(e is RelayEvent.Data)hostGame.deliver(e.id,e.bytes) else h.add(e)
            }
            host.start()
            var guest:RelayTransport?=null
            try {
                val created=h.poll(8,TimeUnit.SECONDS)
                check(created is RelayEvent.Created){"Create failed: $created"}
                guest=RelayTransport(url,RelayTransport.JOIN,"Guest",2,created.code,certificatePin=pin){e->
                    if(e is RelayEvent.Data)guestGame.deliver(e.id,e.bytes) else g.add(e)
                }
                guest.start()
                val joined=g.poll(8,TimeUnit.SECONDS)
                check(joined is RelayEvent.Joined){"Join failed: $joined"}
                check(h.poll(8,TimeUnit.SECONDS) is RelayEvent.Peer)
                check(host.lock() && h.poll(8,TimeUnit.SECONDS) is RelayEvent.Locked)
                return RelayTestRoom(host,guest)
            }catch(e:Throwable){guest?.close();host.close();throw e}
        }
    }
}
