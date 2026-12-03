package dev.david.tessel.core.net

import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.sim.*
import kotlin.math.PI
import org.junit.Assert.*
import org.junit.Test

class NearbyFleetTest {
    @Test fun stage41FleetRetainsEveryDroneAndUsesFewerBytesOnTheWire(){
        val w=World(76)
        w.reset(2,76)
        w.skipTo(41)
        w.spawning=false
        w.devSetFrame(TankEvolution.MOTHERSHIP)
        val inputs=Array(MAX_PLAYERS){PlayerInput()}
        repeat(500){w.step(inputs);w.events.clear()}
        val wing=w.droneWing
        assertEquals(96,wing.count(0))
        repeat(80){i->w.spawnEnemy(Bestiary.SLAB,120f+(i%16)*100,70f+(i/16)*120)}
        val now=Wire.buffer(MAX_MESSAGE)
        val old=Wire.buffer(MAX_MESSAGE)
        val group=Wire.buffer(MAX_MESSAGE)
        val oldGroup=Wire.buffer(MAX_MESSAGE)
        val events=Events()
        val encoder=SnapshotPacket.Encoder()
        var before=0
        var after=0
        repeat(60){
            w.step(inputs);w.step(inputs);w.events.clear()
            Protocol.writeSnapshot(now,w,false,false,0,events,events,events,1,Echo())
            group.clear()
            Protocol.writeDrones(group,wing,w.playerCount)
            val groupBytes=group.array().copyOf(group.position())
            val raw=now.array().copyOf(now.position())
            val start=(0..raw.size-groupBytes.size).first{i->groupBytes.indices.all{raw[i+it]==groupBytes[it]}}
            oldGroup.clear()
            val count=wing.hp.count{it>0}
            oldGroup.put(255.toByte()).putShort(count.toShort())
            for(i in wing.hp.indices)if(wing.hp[i]>0){
                oldGroup.putShort(i.toShort()).put(wing.hp[i].toByte())
                Wire.putPos(oldGroup,wing.x[i]);Wire.putPos(oldGroup,wing.y[i])
                oldGroup.put((wing.angle[i]*(127/PI).toFloat()).toInt().coerceIn(-127,127).toByte())
                oldGroup.put(wing.visualPulse[i].toByte())
            }
            old.clear()
            old.put(raw,0,start).put(oldGroup.array(),0,oldGroup.position())
            val tail=start+groupBytes.size
            old.put(raw,tail,raw.size-tail)
            before+=encoder.encode(old).size
            after+=encoder.encode(now).size
            val legacy=Snapshot();val compact=Snapshot()
            Protocol.readSnapshot(Wire.open(Wire.finish(old)),legacy)
            Protocol.readSnapshot(Wire.open(Wire.finish(now)),compact)
            assertArrayEquals(legacy.droneHp,compact.droneHp)
            assertArrayEquals(legacy.droneX,compact.droneX,0f)
            assertArrayEquals(legacy.droneY,compact.droneY,0f)
            assertArrayEquals(legacy.dronePulse,compact.dronePulse)
            assertArrayEquals(legacy.droneAngle,compact.droneAngle,0f)
            assertEquals(count,compact.liveDrones)
        }
        encoder.close()
        println("Stage 41 · 60 compressed snapshots · Build 75 $before bytes · Build 76 $after bytes")
        assertTrue(after<before)
    }

    @Test fun aSlowRadioOnlyReducesItsOwnSnapshotRate(){
        val w=World(76).apply{reset(3,76)}
        val sends=IntArray(3)
        val host=HostSession(w){p,_,_->sends[p]++;true}
        try{
            host.connect(1);host.connect(2)
            host.lowBandwidth={it==1}
            for(ms in listOf(1000L,1034L,1067L,1101L,1134L)){
                host.pump(ms*1_000_000L,false,false)
            }
            assertEquals(3,sends[1])
            assertEquals(5,sends[2])
        }finally{host.close()}
    }

    @Test fun blockedNearbySendKeepsGameEventsAndBoundsDroneSparks(){
        val w=World(76).apply{reset(2,76)}
        val sent=mutableListOf<ByteArray>()
        val host=HostSession(w){_,bytes,_->sent.add(bytes);true}
        val decoder=SnapshotPacket.Decoder()
        try {
            host.connect(1)
            host.canSendSnapshot={false}
            val events=Events()
            repeat(80){events.add(Events.DRONE_STRIKE,0,1f,2f)}
            events.add(Events.TECHNIQUE,0,3f,4f)
            host.collect(events);host.pump(1_000_000_000L,false,false)
            assertTrue(sent.isEmpty())
            host.canSendSnapshot={true}
            host.pump(1_050_000_000L,false,false)
            val snapshot=Snapshot()
            Protocol.readSnapshot(decoder.decode(sent.single())!!,snapshot)
            assertEquals(4,(0 until snapshot.events.count).count{snapshot.events.kind[it]==Events.DRONE_STRIKE})
            assertTrue(snapshot.events.has(Events.TECHNIQUE))
        }finally{host.close();decoder.close()}
    }
}
