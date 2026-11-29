package dev.david.tessel.core.content

import kotlin.math.*

data class GeneralPoint(val id:String,val x:Float,val y:Float,val core:SkillNode?=null,val track:GeneralTrack?=null,val layer:Int=0,val step:Int=-1){
    val gate get()=track!=null&&step==-1
    val rankIndex get()=layer*GeneralProgress.PER_LAYER+step
}
data class GeneralEdge(val a:String,val b:String)
class GeneralMap(val points:List<GeneralPoint>,val edges:List<GeneralEdge>){
    val byId=points.associateBy{it.id}
    val minX=points.minOf{it.x}-100f
    val maxX=points.maxOf{it.x}+100f
    val minY=points.minOf{it.y}-100f
    val maxY=points.maxOf{it.y}+100f
    companion object{
        fun coreId(id:Int)="core:$id"
        fun id(t:GeneralTrack,layer:Int,step:Int)="repeat:${t.ordinal}:$layer:$step"
        private fun angle(t:GeneralTrack)=when(t){
            GeneralTrack.DAMAGE->2.83f;GeneralTrack.RATE->2.38f
            GeneralTrack.REPAIR->.52f;GeneralTrack.MOVEMENT->1.57f
        }
        fun point(t:GeneralTrack,layer:Int,step:Int):GeneralPoint{
            val radius=965f+layer*900f+(step+1)*99f
            val wave=if(step<0)0f else sin((step+1)*1.6f)*.09f
            val a=angle(t)+wave
            return GeneralPoint(id(t,layer,step),cos(a)*radius*1.25f,sin(a)*radius*.67f,track=t,layer=layer,step=step)
        }
        /** Load only a bounded window around a lane's frontier once it grows
         * very large. A layer jump can navigate older windows. Coordinates
         * are independent of purchases, unlocks and viewport. */
        fun create(ranks:List<Int>,gates:List<Int>,windowTrack:GeneralTrack?=null,windowLayer:Int=0):GeneralMap{
            val points=SkillGraph.nodes.map{GeneralPoint(coreId(it.id),it.x,it.y,core=it)}.toMutableList()
            val edges=SkillGraph.edges.map{GeneralEdge(coreId(it.a),coreId(it.b))}.toMutableList()
            for(t in GeneralTrack.entries){
                val rank=ranks.getOrElse(t.ordinal){0};val unlocked=gates.getOrElse(t.ordinal){0}
                val last=minOf(GeneralProgress.MAX_RANK/GeneralProgress.PER_LAYER,GeneralProgress.layer(rank))
                val middle=if(windowTrack==t)windowLayer.coerceIn(0,last) else last
                val from=max(0,middle-12)
                val to=min(last,middle+12)
                var previous=if(from==0)coreId(t.coreId)else null
                for(layer in from..to){
                    val gate=point(t,layer,-1)
                    points+=gate;previous?.let{edges+=GeneralEdge(it,gate.id)}
                    previous=gate.id
                    if(layer<unlocked){
                        for(step in 0 until GeneralProgress.PER_LAYER){
                            if(layer*GeneralProgress.PER_LAYER+step>=GeneralProgress.MAX_RANK)break
                            val p=point(t,layer,step);points+=p
                            edges+=GeneralEdge(previous!!,p.id);previous=p.id
                        }
                    }
                }
            }
            return GeneralMap(points,edges)
        }
    }
}
