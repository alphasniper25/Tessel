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
        private val gateAngles=doubleArrayOf(-2.59,-1.55,-.53,.49,1.52,2.38,2.87)
        fun point(t:GeneralTrack,layer:Int,step:Int):GeneralPoint {
            val key=id(t,layer,step)
            val at=OrganicResearchGraph.point(key,ordered.indexOf(t),ordered.size,layer*9+step+1,1020.0,190.0,0.0)
            val coordinate=atan2(at.y.toDouble(),at.x.toDouble())*ordered.size/(2*PI)+1.0/3
            val whole=floor(coordinate).toInt();val left=Math.floorMod(whole,ordered.size);val right=(left+1)%ordered.size
            val angle=gateAngles[left]+(coordinate-whole)*(gateAngles[right]+(if(right==0)2*PI else 0.0)-gateAngles[left])
            val xy=OrganicResearchGraph.polar(hypot(at.x.toDouble(),at.y.toDouble()),angle)
            return GeneralPoint(key,xy.x,xy.y,track=t,layer=layer,step=step)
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
            // Interleave the original sectors with genuinely neighboring core nodes. Reject any
            // edge that crosses a prerequisite or clips a third node, including the central hub.
            val lookup=points.associateBy{it.id}
            fun cross(a:GeneralPoint,b:GeneralPoint,c:GeneralPoint)=(b.x-a.x)*(c.y-a.y)-(b.y-a.y)*(c.x-a.x)
            val core=points.filter{it.core!=null}
            val hub=GeneralPoint("hub",0f,0f)
            val spokes=core.filter{it.core!!.root}.map{hub to it}
            OrganicResearchGraph.neighbors(ordered.size,slots){a,b->link(a,b,true)}
            val occupied=edges.map{lookup.getValue(it.a) to lookup.getValue(it.b)}.toMutableList()
            occupied.addAll(spokes)
            val inner=points.filter{it.track!=null&&it.layer==0&&it.step in -1..1}
            val pairs=(core.flatMapIndexed{i,a->core.drop(i+1).filter{it.core!!.sector!=a.core!!.sector}.map{a to it}}
                + core.flatMap{a->inner.map{b->a to b}}).sortedBy{(a,b)->hypot(a.x-b.x,a.y-b.y)}
            val degree=HashMap<String,Int>()
            for((a,b) in pairs){
                val dx=b.x-a.x;val dy=b.y-a.y;val len=dx*dx+dy*dy
                if(len>(if(b.track==null)400f*400f else 650f*650f)||(degree[a.id]?:0)>=2||(degree[b.id]?:0)>=2)continue
                if(occupied.any{(u,v)->a!=u&&a!=v&&b!=u&&b!=v&&cross(a,b,u)*cross(a,b,v)<0&&cross(u,v,a)*cross(u,v,b)<0})continue
                if((points+hub).any{n->n!=a&&n!=b&&run{val t=(((n.x-a.x)*dx+(n.y-a.y)*dy)/len).coerceIn(0f,1f);hypot(n.x-a.x-t*dx,n.y-a.y-t*dy)<54f}})continue
                if(occupied.any{(u,v)->u==a&&v==b||u==b&&v==a})continue
                edges+=GeneralEdge(a.id,b.id,true);occupied+=a to b
                degree[a.id]=(degree[a.id]?:0)+1;degree[b.id]=(degree[b.id]?:0)+1
            }
            return GeneralMap(points,edges)
        }
    }
}
