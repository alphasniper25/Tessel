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
        for(r in 1..TankMastery.MAX_RANK)all+=TankFitting.id(f,r)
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
    val pos=m.byKey.getValue(center.key);val x=pos.x;val y=pos.y
    val scan=measureNanoTime{repeat(1000){
        m.visiblePoints(true,x-1500,y-900,x+1500,y+900){scanned++}
        m.visibleEdges(true,x-1500,y-900,x+1500,y+900){edgeCount++}
    }}
    val retained=heap()-prior
    println("full network nodes=${m.points.size} edges=${m.edges.size} render-model heap delta=$retained bytes generation=${gen/1e6} ms")
    println("1000 viewport traversals=${scan/1e6} ms mean node candidates=${scanned/1000} mean edge candidates=${edgeCount/1000}")
    check(m.points.all{it.key in m.byKey})
    val hullLinks=m.edges.takeLast(m.macroCount)
    fun orient(a:TankSpecializationPoint,b:TankSpecializationPoint,c:TankSpecializationPoint)=
        (b.x-a.x).toDouble()*(c.y-a.y)-(b.y-a.y).toDouble()*(c.x-a.x)
    for(edge in hullLinks){
        val a=m.byKey.getValue(edge.a);val b=m.byKey.getValue(edge.b)
        for(other in m.edges){
            val u=m.byKey.getValue(other.a);val v=m.byKey.getValue(other.b)
            check(orient(a,b,u)*orient(a,b,v)>=0||orient(u,v,a)*orient(u,v,b)>=0){"Inter-region crossing $edge $other"}
        }
        for(p in m.points){
            if(p==a||p==b)continue
            val dx=(b.x-a.x).toDouble();val dy=(b.y-a.y).toDouble()
            val t=(((p.x-a.x)*dx+(p.y-a.y)*dy)/(dx*dx+dy*dy)).coerceIn(0.0,1.0)
            check(kotlin.math.hypot(p.x-a.x-t*dx,p.y-a.y-t*dy)>49.0){"Inter-region line crosses ${p.key}"}
        }
    }
    println("Audited ${hullLinks.size} inter-region links against every edge and node.")
    val profile=l.expansionProfile
    check(ExpansionProfile.read(Wire.buffer(ExpansionProfile.BYTES).also{profile.write(it);it.flip()})==profile)
    val w=World(23);w.reset(players=MAX_PLAYERS,seed=23,difficulty=Difficulty.HARD);for(i in 0 until MAX_PLAYERS)w.players.expansionProfiles[i]=profile
    val captured=w.capture()
    captured.names.indices.forEach{captured.names[it]="x".repeat(60)}
    val cp=captured.write();check(Checkpoint.read(cp)!=null)
    val wire=Wire.buffer(MAX_MESSAGE*2);Protocol.writeSnapshot(wire,w,false,false,0,Events(),Events(),Events(),0,Echo())
    println("frame-full ledger=${l.write().size} profile=${ExpansionProfile.BYTES} eight-seat checkpoint=${cp.size} populated snapshot=${Wire.finish(wire).size} packet ceiling=$MAX_MESSAGE bytes")
    repeat(MAX_ENEMIES){w.enemies.add(it,Bestiary.DOT,300f,300f,2f)}
    repeat(MAX_COINS){w.coins.add(it,500f,500f,0f,0f,1)}
    val born=Events(SNAPSHOT_SHOTS);val gone=Events(SNAPSHOT_SHOTS);val outbox=Events(SNAPSHOT_EVENTS)
    repeat(SNAPSHOT_SHOTS){born.add(1,it);gone.add(1,it)}
    repeat(SNAPSHOT_EVENTS){outbox.add(1,0)}
    w.core.show(1,0,0,1f)
    val hazard=w.core.hazards
    hazard.show(1f,0,0,1f,1f,hazard.x.size,FloatArray(hazard.x.size),FloatArray(hazard.x.size))
    w.adopt(w.tick,45,Phase.SHOP,0,MAX_PLAYERS,Difficulty.HARD,-1,0f);w.shop.open(w)
    wire.clear();Protocol.writeSnapshot(wire,w,false,false,0,outbox,born,gone,0,Echo())
    val dense=Wire.finish(wire);check(dense.size<=MAX_MESSAGE)
    Protocol.readSnapshot(Wire.open(dense),Snapshot())
    println("Capacity fixture of eight seats, full enemies, coins, events and projectile deltas: ${dense.size} snapshot bytes.")
    // Fill the current ownership limit with deep, valid prefixes and retained run history.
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
