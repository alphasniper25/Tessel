package dev.david.tessel.core.content

import kotlin.math.*

private data class P(val key:String,val x:Double,val y:Double)
private data class E(val a:P,val b:P)
private fun cross(a:P,b:P,c:P)=(b.x-a.x)*(c.y-a.y)-(b.y-a.y)*(c.x-a.x)
private fun distance(a:P,b:P,c:P):Double{
    val x=b.x-a.x;val y=b.y-a.y
    val t=(((c.x-a.x)*x+(c.y-a.y)*y)/(x*x+y*y)).coerceIn(0.0,1.0)
    return hypot(c.x-a.x-t*x,c.y-a.y-t*y)
}
private fun audit(name:String,p:List<P>,edges:List<Pair<String,String>>,radius:Double):Int{
    val ids=p.associateBy{it.key}
    val e=edges.map{E(ids.getValue(it.first),ids.getValue(it.second))}
    var crossings=0;var nodes=0;var clearance=Double.MAX_VALUE
    for((i,a) in p.withIndex())for(j in i+1 until p.size)clearance=minOf(clearance,hypot(a.x-p[j].x,a.y-p[j].y))
    for((i,a) in e.withIndex()){
        for(j in i+1 until e.size){val b=e[j]
            if(cross(a.a,a.b,b.a)*cross(a.a,a.b,b.b)<0 && cross(b.a,b.b,a.a)*cross(b.a,b.b,a.b)<0){
                if(crossings<2)println("$name crosses ${a.a.key} ${a.b.key} / ${b.a.key} ${b.b.key}")
                crossings++
            }
        }
        for(c in p)if(c!=a.a&&c!=a.b&&distance(a.a,a.b,c)<radius){if(nodes<2)println("$name edge near ${a.a.key} ${a.b.key} / ${c.key}");nodes++}
    }
    println("$name nodes=${p.size} edges=${e.size} crossings=$crossings occlusions=$nodes minDistance=$clearance")
    return crossings+nodes+if(clearance<radius*2)1 else 0
}
fun main(){
    val general=GeneralMap.create(List(7){80},List(7){10})
    var bad=audit("general",general.points.map{P(it.id,it.x.toDouble(),it.y.toDouble())},general.edges.map{it.a to it.b},27.0)
    for(f in TankEvolution.entries){
        val owned=linkedSetOf(TankSpecializationMap.rootId(f))
        for(e in TankMastery.effects)for(r in 1..TankMastery.MAX_RANK){owned+=TankMastery.id(f,e,r);owned+=TankMastery.id(f,e,(r-1)/8+1,true)}
        for(r in 1..Techniques.MAX_RANK)owned+=Techniques.rankId(f,r)
        val m=TankSpecializationMap.research(f,owned)
        bad+=audit(f.name,m.points.map{P(it.key,it.x.toDouble(),it.y.toDouble())},m.edges.map{it.a to it.b},50.0)
    }
    val slotsNew=(0..15).map(OrganicResearchGraph::childOffset)
    check(slotsNew.distinct().size==slotsNew.size && slotsNew.all{it in -.5.. .5})
    check(general.edges.any{it.adjacency&&general.byId[it.a]?.track==GeneralTrack.DAMAGE&&general.byId[it.b]?.track==GeneralTrack.REFRESH})
    val future=(0 until 9).flatMap{s->(0 until 18).map{i->val k="$s-$i";val p=OrganicResearchGraph.point(k,s,9,i,1100.0,190.0,-1.0);P(k,p.x.toDouble(),p.y.toDouble())}}
    val slots=(0 until 9).flatMap{s->(0 until 18).map{i->val c=OrganicResearchGraph.cell(i);Triple(s,c.row,c.column) to "$s-$i"}}.toMap()
    val links=mutableListOf<Pair<String,String>>();OrganicResearchGraph.neighbors(9,slots){a,b->links+=a to b}
    bad+=audit("future-9-regions",future,links,26.0)
    check(bad==0){"$bad geometric violations"}
}
