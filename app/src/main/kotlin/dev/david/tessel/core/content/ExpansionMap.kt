package dev.david.tessel.core.content

import kotlin.math.*

/** Deterministic local views of a lazy forest. The full sector map always
 * shows the common gateway, all families and all exact frames. A branch view
 * expands the selected gateway and two nearby generations; deeper nodes can
 * be visited without allocating the exponentially large ungenerated tree. */
data class ExpansionPoint(val id:String,val x:Float,val y:Float)
data class ExpansionEdge(val a:String,val b:String)
data class ExpansionMap(val points:List<ExpansionPoint>,val edges:List<ExpansionEdge>,val width:Float,val height:Float){
    companion object{
        fun overview():ExpansionMap{
            val points=mutableListOf(ExpansionPoint(PassiveExpansion.root(0),0f,0f))
            val edges=mutableListOf<ExpansionEdge>()
            val families=PassiveExpansion.sectors.filter{it.id in 1 until PassiveExpansion.FRAME_BASE}
            var cursor=-PI.toFloat()/2f
            val total=families.sumOf{f->1+PassiveExpansion.sectors.count{it.parent==f.id}}
            for(f in families){
                val frames=PassiveExpansion.sectors.filter{it.parent==f.id}
                val span=2f*PI.toFloat()*(1+frames.size)/total
                val mid=cursor+span*.5f
                val id=PassiveExpansion.root(f.id)
                points+=ExpansionPoint(id,cos(mid)*130f*1.35f,sin(mid)*130f)
                edges+=ExpansionEdge(PassiveExpansion.root(0),id)
                for((i,frame)in frames.withIndex()){
                    val a=cursor+span*(i+.5f)/frames.size
                    val radius=290f+if(i%2==0)0f else 25f
                    val key=PassiveExpansion.root(frame.id)
                    points+=ExpansionPoint(key,cos(a)*radius*1.35f,sin(a)*radius)
                    edges+=ExpansionEdge(id,key)
                }
                cursor+=span
            }
            return ExpansionMap(points,edges,1010f,790f)
        }
        fun branch(focus:String,owned:Set<String>):ExpansionMap{
            val node=PassiveExpansion.node(focus)?:return overview()
            val points=mutableListOf(ExpansionPoint(focus,0f,0f))
            val edges=mutableListOf<ExpansionEdge>()
            val up=PassiveExpansion.parent(node)
            if(up!=null){points+=ExpansionPoint(up,0f,-180f);edges+=ExpansionEdge(up,focus)}
            val children=PassiveExpansion.visibleChildren(focus,owned)
            for((i,n) in children.withIndex()){
                // A lower fan leaves the parent above. All positions are fixed
                // for this focal branch, independent of purchase order.
                val angle=PI.toFloat()*(.13f+.74f*i/(children.size-1).coerceAtLeast(1))
                val r=145f
                points+=ExpansionPoint(n.id,cos(angle)*r*1.30f,sin(angle)*r)
                edges+=ExpansionEdge(focus,n.id)
                val grandchildren=PassiveExpansion.visibleChildren(n.id,owned)
                for((j,g) in grandchildren.withIndex()){
                    val a=angle+(j-(grandchildren.size-1)*.5f)*.135f
                    val rr=310f
                    points+=ExpansionPoint(g.id,cos(a)*rr*1.30f,sin(a)*rr)
                    edges+=ExpansionEdge(n.id,g.id)
                }
            }
            return ExpansionMap(points,edges,970f,680f)
        }
    }
}
