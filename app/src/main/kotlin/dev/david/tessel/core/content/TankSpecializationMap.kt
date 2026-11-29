package dev.david.tessel.core.content

import kotlin.math.*

/** A stable, spaced map of every tank. Only owned parents reveal children.
 * Draw two generations per cell; an explicit focus opens deeper windows in
 * the same tank cell. This keeps even a 16k-node save inexpensive to navigate.
 * Existing PassiveExpansion and Techniques IDs remain the purchase authority. */
internal data class TankSpecializationPoint(val frame:TankEvolution,val id:String,val x:Float,val y:Float,
    val root:Boolean=false,val depth:Int=0){
    val key get()=key(frame,id)
    companion object{fun key(frame:TankEvolution,id:String)="${frame.ordinal}|$id"}
}
internal data class TankSpecializationEdge(val a:String,val b:String)
internal class TankSpecializationMap(val points:List<TankSpecializationPoint>,val edges:List<TankSpecializationEdge>){
    val byKey=points.associateBy{it.key}
    val minX=points.minOf{it.x}-100f;val maxX=points.maxOf{it.x}+100f
    val minY=points.minOf{it.y}-100f;val maxY=points.maxOf{it.y}+100f

    companion object{
        const val CELL_X=1060f
        const val CELL_Y=1020f
        fun rootId(frame:TankEvolution)=PassiveExpansion.root(PassiveExpansion.frameId(frame))
        fun familyRoot(frame:TankEvolution)=PassiveExpansion.root(PassiveExpansion.familyId(frame))
        fun root(frame:TankEvolution):TankSpecializationPoint{
            val row=frame.ordinal/6;val col=frame.ordinal%6
            return TankSpecializationPoint(frame,rootId(frame),(col-2.5f)*CELL_X+(row%2)*90f,
                (row-2.5f)*CELL_Y,root=true)
        }
        fun belongs(frame:TankEvolution,id:String):Boolean{
            val sector=PassiveExpansion.node(id)?.sector?:Techniques.purchase(id)?.sector?:return false
            return sector==PassiveExpansion.frameId(frame)||sector==PassiveExpansion.familyId(frame)
        }
        fun parent(id:String):String?=PassiveExpansion.node(id)?.let(PassiveExpansion::parent)?:Techniques.purchase(id)?.parent
        fun allChildren(frame:TankEvolution,id:String):List<String>{
            if(!belongs(frame,id))return emptyList()
            return buildList{
                if(id==rootId(frame)){
                    val roots=TankMastery.roots(frame)
                    add(roots[0]);add(roots[1]);add(Techniques.rankId(frame,1));add(roots[2])
                }
                addAll(PassiveExpansion.children(id).map{it.id})
                if(frame.drones&&id==familyRoot(frame)){
                    add(Techniques.modeId(1));add(Techniques.modeId(2))
                }
                val rank=Techniques.rankOf(frame,id)
                if(rank in 1 until Techniques.MAX_RANK)add(Techniques.rankId(frame,rank+1))
            }.distinct()
        }
        /** Start with at most three choices. Retain all legacy purchased
         * siblings; after one choice is bought the rest become visible. */
        fun visibleChildren(frame:TankEvolution,id:String,owned:Set<String>):List<String>{
            if(id !in owned)return emptyList()
            val all=allChildren(frame,id)
            if(id==rootId(frame)){
                val current=all.take(4)
                val legacy=all.drop(4)
                // Existing branches remain navigable; new owners see three
                // designed choices, not a wall of random old research.
                if(all.none{it in owned})return current.take(3)
                return current+if(legacy.any{it in owned})legacy else emptyList()
            }
            if(all.any{it in owned})return all
            val special=all.filter{Techniques.purchase(it)!=null}
            val passive=all.filter{Techniques.purchase(it)==null}
            return passive.take((3-special.size).coerceAtLeast(0))+special.take(3)
        }
        fun create(owned:Set<String>,focusFrame:TankEvolution?=null,focusId:String?=null):TankSpecializationMap{
            val points=ArrayList<TankSpecializationPoint>()
            val edges=ArrayList<TankSpecializationEdge>()
            for(frame in TankEvolution.entries){
                val root=root(frame);points+=root
                if(root.id !in owned)continue
                val id=focusId?.takeIf{focusFrame==frame&&it in owned&&belongs(frame,it)}?:root.id
                val focused=id!=root.id
                val anchor=if(focused)TankSpecializationPoint(frame,id,root.x,root.y-126f) else root
                if(focused)points+=anchor
                val all=allChildren(frame,id)
                val shown=visibleChildren(frame,id,owned)
                // A 243-degree arc reserves enough angular spacing even when
                // a shared drone family has four passive and two mode slots.
                val span=if(focused)1.35f*PI.toFloat() else 2f*PI.toFloat()
                val start=if(focused)-PI.toFloat()*.5f-span*.5f else -PI.toFloat()*.5f
                val wedge=span/all.size.coerceAtLeast(1)
                for(child in shown){
                    val slot=all.indexOf(child)
                    val angle=start+(slot+.5f)*wedge
                    val p=TankSpecializationPoint(frame,child,anchor.x+cos(angle)*158f,anchor.y+sin(angle)*158f,depth=1)
                    points+=p;edges+=TankSpecializationEdge(anchor.key,p.key)
                    val grandchildren=allChildren(frame,child)
                    for(grandchild in visibleChildren(frame,child,owned)){
                        val k=grandchildren.indexOf(grandchild)
                        val a=angle+(k-(grandchildren.size-1)*.5f)*wedge*.88f/grandchildren.size.coerceAtLeast(1)
                        val q=TankSpecializationPoint(frame,grandchild,anchor.x+cos(a)*330f,anchor.y+sin(a)*330f,depth=2)
                        points+=q;edges+=TankSpecializationEdge(p.key,q.key)
                    }
                }
            }
            return TankSpecializationMap(points,edges)
        }
    }
}
