package dev.david.tessel.core.content

import kotlin.math.*

data class GeneralPoint(val id:String,val x:Float,val y:Float,val core:SkillNode?=null,val track:GeneralTrack?=null,val layer:Int=0,val step:Int=-1){
    val gate get()=track!=null&&step==-1
    val rankIndex get()=layer*GeneralProgress.PER_LAYER+step
}
data class GeneralEdge(val a:String,val b:String,val adjacency:Boolean=false)
class GeneralMap(val points:List<GeneralPoint>,val edges:List<GeneralEdge>){
    internal val index=OrganicResearchGraph.Index(points,{it.x},{it.y},160f)
    val byId=points.associateBy{it.id}
    val minX=points.minOf{it.x}-100f
    val maxX=points.maxOf{it.x}+100f
    val minY=points.minOf{it.y}-100f
    val maxY=points.maxOf{it.y}+100f
    companion object{
        fun coreId(id:Int)="core:$id"
        fun id(t:GeneralTrack,layer:Int,step:Int)="repeat:${t.ordinal}:$layer:$step"
        private val ordered = listOf(GeneralTrack.REFRESH,GeneralTrack.FORTUNE,GeneralTrack.TRADE,GeneralTrack.REPAIR,GeneralTrack.MOVEMENT,GeneralTrack.RATE,GeneralTrack.DAMAGE)
        fun point(t:GeneralTrack,layer:Int,step:Int):GeneralPoint {
            val key=id(t,layer,step)
            val at=OrganicResearchGraph.point(key,ordered.indexOf(t),ordered.size,layer*9+step+1,990.0,190.0,-2.72)
            return GeneralPoint(key,at.x,at.y,track=t,layer=layer,step=step)
        }
        @Suppress("UNUSED_PARAMETER")
        fun create(ranks:List<Int>,gates:List<Int>,windowTrack:GeneralTrack?=null,windowLayer:Int=0):GeneralMap {
            val points=SkillGraph.nodes.map { GeneralPoint(coreId(it.id),it.x/1.25f,it.y/.67f,core=it) }.toMutableList()
            val edges=SkillGraph.edges.map{GeneralEdge(coreId(it.a),coreId(it.b))}.toMutableList()
            val seen=HashSet<Set<String>>()
            fun link(a:String,b:String,side:Boolean=false){if(seen.add(setOf(a,b)))edges+=GeneralEdge(a,b,side)}
            val slots=mutableMapOf<Triple<Int,Int,Int>,String>()
            for ((s,t) in ordered.withIndex()) {
                val opened=gates.getOrElse(t.ordinal){0}
                var previous=coreId(t.coreId)
                for (layer in 0 until dev.david.tessel.core.balance.GameBalance.Organic.generalCycleLayers) {
                    if(layer>opened || layer*GeneralProgress.PER_LAYER>ranks.getOrElse(t.ordinal){0})break
                    val last=if(layer<opened)7 else -1
                    for(step in -1..last){
                        val p=point(t,layer,step);points+=p;link(previous,p.id);previous=p.id
                        val cell=OrganicResearchGraph.cell(layer*9+step+1)
                        slots[Triple(s,cell.row,cell.column)]=p.id
                    }
                }
            }
            OrganicResearchGraph.neighbors(ordered.size,slots){a,b->link(a,b,true)}
            return GeneralMap(points,edges)
        }
    }
}
