package dev.david.tessel.core.content

import dev.david.tessel.core.net.*
import dev.david.tessel.core.sim.*
import dev.david.tessel.core.stats.*
import kotlin.system.measureNanoTime

private fun Ledger.fixtureOwned(ids:Set<String>){
    // Inject a valid large historical fixture, bypassing only its acquisition time.
    Ledger::class.java.getDeclaredField("expansions").apply{isAccessible=true}.set(this,ids)
}
private fun heap():Long{System.gc();Thread.sleep(80);val r=Runtime.getRuntime();return r.totalMemory()-r.freeMemory()}
fun main(){
    val l=Ledger();l.grantTestCurrency(1000000,100000);check(l.buyTankCore())
    val discovery=Tally();TankEvolution.entries.forEach{discovery.discover(it)};l.merge(discovery)
    val all=linkedSetOf<String>()
    for(f in TankEvolution.entries){
        all+=OrganicResearch.root(f);all+=PassiveExpansion.root(PassiveExpansion.familyId(f))
        for(e in TankMastery.effects)for(r in 1..TankMastery.MAX_RANK){
            all+=TankMastery.id(f,e,r);all+=TankMastery.id(f,e,(r-1)/8+1,true)
        }
        for(r in 1..Techniques.MAX_RANK)all+=Techniques.rankId(f,r)
    }
    l.fixtureOwned(all)
    for(b in OrganicResearch.bridges)check(l.buyBridge(b.id))
    var network:TankSpecializationMap?=null
    TankSpecializationMap.network(l)
    val prior=heap()
    val gen=measureNanoTime{network=TankSpecializationMap.network(l)}
    val m=network!!
    var scanned=0;var edgeCount=0
    val center=TankSpecializationMap.root(TankEvolution.TWIN)
    val x=center.x*64f;val y=center.y*64f
    val scan=measureNanoTime{repeat(1000){
        m.visiblePoints(true,x-1500,y-900,x+1500,y+900){scanned++}
        m.visibleEdges(true,x-1500,y-900,x+1500,y+900){edgeCount++}
    }}
    val retained=heap()-prior
    println("full network nodes=${m.points.size} edges=${m.edges.size} render-model heap delta=$retained bytes generation=${gen/1e6} ms")
    println("1000 viewport traversals=${scan/1e6} ms mean node candidates=${scanned/1000} mean edge candidates=${edgeCount/1000}")
    val profile=l.expansionProfile
    check(ExpansionProfile.read(Wire.buffer(ExpansionProfile.BYTES).also{profile.write(it);it.flip()})==profile)
    val w=World(23);w.reset(players=MAX_PLAYERS,seed=23,difficulty=Difficulty.HARD);for(i in 0 until MAX_PLAYERS)w.players.expansionProfiles[i]=profile
    val cp=w.capture().write();check(Checkpoint.read(cp)!=null)
    val wire=Wire.buffer(MAX_MESSAGE*2);Protocol.writeSnapshot(wire,w,false,false,0,Events(),Events(),Events(),0,Echo())
    println("frame-full ledger=${l.write().size} profile=${ExpansionProfile.BYTES} eight-seat checkpoint=${cp.size} populated snapshot=${Wire.finish(wire).size} packet ceiling=$MAX_MESSAGE bytes")
    // Near the historic 16,384 ID limit, use deep, valid prefixes and retained run history.
    val source=linkedSetOf(PassiveExpansion.root(PassiveExpansion.familyId(TankEvolution.BASIC)),OrganicResearch.root(TankEvolution.BASIC))
    var id=OrganicResearch.root(TankEvolution.BASIC)
    repeat(85){id=PassiveExpansion.children(id).first().id;source+=id}
    val frontier=ArrayDeque<String>();frontier.add(id)
    while(source.size<PassiveExpansion.MAX_OWNED){val parent=frontier.removeFirst()
        for(child in PassiveExpansion.children(parent)){source+=child.id;frontier.add(child.id);if(source.size==PassiveExpansion.MAX_OWNED)break}}
    val large=Ledger();large.grantTestCurrency(0,20);check(large.buyTankCore());large.fixtureOwned(source)
    repeat(Ledger.MAX_RUNS){large.record(RunEntry(it.toLong(),Difficulty.NORMAL,50,1000,20,40,1000,10,1,-1,false,500,25,0,0,0,8,true))}
    val bytes=large.write()
    val times=List(5){measureNanoTime{val decoded=Ledger.read(bytes)!!;check(decoded.expansions==source&&decoded.runs.size==Ledger.MAX_RUNS)} / 1e6}.sorted()
    println("deep fixture IDs=${source.size} max-ID-length=${source.maxOf{it.length}} runs=${large.runs.size} bytes=${bytes.size} median-read-ms=${times[2]}")
    val empty=Ledger().write().size
    println("empty ledger=$empty bytes; conservative encoded upper bound="+(empty+Ledger.MAX_RUNS*56+PassiveExpansion.MAX_OWNED*(1+PassiveExpansion.MAX_DEPTH+4)))
}
