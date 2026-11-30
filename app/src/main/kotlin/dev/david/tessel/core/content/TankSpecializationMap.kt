package dev.david.tessel.core.content

/** Presentation only: one real evolution hierarchy and one spacious research
 * graph per exact TankEvolution. Stable purchase IDs and balance stay in the
 * existing content/ledger classes. Evolution links are navigation, not gates. */
internal data class TankSpecializationPoint(
    val frame:TankEvolution,val id:String,val x:Float,val y:Float,
    val root:Boolean=false,val depth:Int=0,val lane:Int=-1
){
    val key get()=key(frame,id)
    companion object{fun key(frame:TankEvolution,id:String)="${frame.ordinal}|$id"}
}
internal data class TankSpecializationEdge(val a:String,val b:String,val adjacency:Boolean=false,val backbone:Boolean=false)
internal class TankSpecializationMap(
    val points:List<TankSpecializationPoint>,val edges:List<TankSpecializationEdge>,
    val overview:Boolean=false, val overviewEdges:List<TankSpecializationEdge> = edges, val macroCount:Int=0
){
    val index=OrganicResearchGraph.Index(points,{it.x},{it.y},300f)
    val byKey=points.associateBy{it.key}
    val majors by lazy { points.filter{it.root||it.id.startsWith("bridge-v1:")} }
    private val pointTiles by lazy { OrganicResearchGraph.Tiles(points,{p->OrganicResearchGraph.Tiles.Box(p.x,p.y,p.x,p.y)}) }
    private val edgeTiles by lazy { OrganicResearchGraph.Tiles(edges.dropLast(macroCount),{e->
        val a=byKey.getValue(e.a);val b=byKey.getValue(e.b)
        OrganicResearchGraph.Tiles.Box(minOf(a.x,b.x),minOf(a.y,b.y),maxOf(a.x,b.x),maxOf(a.y,b.y))
    }) }
    fun visiblePoints(local:Boolean,l:Float,t:Float,r:Float,b:Float,draw:(TankSpecializationPoint)->Unit){
        if(local)pointTiles.visit(l,t,r,b,draw) else majors.forEach(draw)
    }
    fun visibleEdges(local:Boolean,l:Float,t:Float,r:Float,b:Float,draw:(TankSpecializationEdge)->Unit){
        if(!local){overviewEdges.forEach(draw);return}
        edgeTiles.visit(l,t,r,b,draw)
        for(i in edges.size-macroCount until edges.size)draw(edges[i])
    }
    val minX=points.minOf{it.x}-ROOT_W*.5f-45f
    val maxX=points.maxOf{it.x}+ROOT_W*.5f+45f
    val minY=points.minOf{it.y}-ROOT_H*.5f-45f
    val maxY=points.maxOf{it.y}+ROOT_H*.5f+45f

    companion object{
        const val ROOT_W=290f
        const val ROOT_H=162f
        const val NODE_W=224f
        const val NODE_H=112f
        const val TYPE_SPACING=390f
        const val TIER_SPACING=440f
        const val LANE_SPACING=260f
        const val STEP=310f
        const val FIRST_X=465f

        fun rootId(frame:TankEvolution)=PassiveExpansion.root(PassiveExpansion.frameId(frame))
        fun familyRoot(frame:TankEvolution)=PassiveExpansion.root(PassiveExpansion.familyId(frame))
        private val evolutionRoots:Map<TankEvolution,TankSpecializationPoint> by lazy{
            val result=linkedMapOf<TankEvolution,TankSpecializationPoint>()
            fun place(f:TankEvolution,depth:Int,angle:Double,width:Double) {
                val pos=OrganicResearchGraph.polar(1700.0+depth*2050.0,angle)
                result[f]=TankSpecializationPoint(f,rootId(f),pos.x,pos.y,root=true)
                TankEvolution.entries.filter{it !in OrganicResearch.starters && it.parent==f.ordinal}.forEachIndexed { slot,child ->
                    place(child,depth+1,angle+width*OrganicResearchGraph.childOffset(slot),width*.47)
                }
            }
            OrganicResearch.starters.forEachIndexed{i,f->place(f,0,-Math.PI/2+i*2*Math.PI/5,2*Math.PI/5)}
            result
        }
        fun root(frame:TankEvolution)=evolutionRoots.getValue(frame)
        fun detailRoot(frame:TankEvolution)=TankSpecializationPoint(frame,rootId(frame),0f,0f,root=true)
        fun belongs(frame:TankEvolution,id:String):Boolean{
            val sector=PassiveExpansion.node(id)?.sector?:Techniques.purchase(id)?.sector?:return false
            return sector==PassiveExpansion.frameId(frame)||sector==PassiveExpansion.familyId(frame)
        }
        fun parent(id:String):String?=PassiveExpansion.node(id)?.let(PassiveExpansion::parent)?:Techniques.purchase(id)?.parent
        fun designedRoots(frame:TankEvolution):List<String>{
            val roots=TankMastery.roots(frame)
            return listOf(roots[0],roots[1],Techniques.rankId(frame,1),roots[2])
        }
        fun allChildren(frame:TankEvolution,id:String):List<String>{
            if(!belongs(frame,id))return emptyList()
            return buildList{
                if(id==rootId(frame))addAll(designedRoots(frame))
                addAll(PassiveExpansion.children(id).map{it.id})
                if(frame.drones&&id==familyRoot(frame)){
                    add(Techniques.modeId(1));add(Techniques.modeId(2))
                }
                val rank=Techniques.rankOf(frame,id)
                if(rank in 1 until Techniques.MAX_RANK)add(Techniques.rankId(frame,rank+1))
            }.distinct()
        }
        /** Newly unlocked tanks show three choices, then the signature path.
         * Old saved branches remain available in the separate legacy view. */
        fun visibleChildren(frame:TankEvolution,id:String,owned:Set<String>):List<String>{
            if(id !in owned)return emptyList()
            val all=allChildren(frame,id)
            if(id==rootId(frame)){
                val current=designedRoots(frame)
                return if(all.none{it in owned})current.take(3) else current
            }
            if(all.any{it in owned})return all
            val special=all.filter{Techniques.purchase(it)!=null}
            val passive=all.filter{Techniques.purchase(it)==null}
            return passive.take((3-special.size).coerceAtLeast(0))+special.take(3)
        }
        /** One full hierarchy, with every regular type placed at its actual
         * parent/child branch. Secret roots have a stable reserved location. */
        fun overview(visible:(TankEvolution)->Boolean={true}):TankSpecializationMap{
            val points=TankEvolution.entries.filter(visible).map(::root)
            val edges=TankEvolution.entries.filter{visible(it)&&OrganicResearch.parent(it)?.let(visible)==true}.map{f->
                TankSpecializationEdge(root(TankEvolution.fromId(f.parent)).key,root(f).key)
            }
            return TankSpecializationMap(points,edges,true)
        }
        /** The main research map keeps every owned deterministic rank and the
         * next available rank on screen, arranged in independent parallel
         * lanes. No node moves when another purchase is made. */
        fun research(frame:TankEvolution,owned:Set<String>):TankSpecializationMap{
            val root=detailRoot(frame)
            val points=arrayListOf(root)
            val edges=ArrayList<TankSpecializationEdge>()
            val slots=mutableMapOf<Triple<Int,Int,Int>,String>()
            val starts=designedRoots(frame)
            val shown=visibleChildren(frame,root.id,owned)
            for((lane,start) in starts.withIndex()){
                if(start !in shown)continue

                var id:String?=start
                var previous=root
                var depth=1
                while(id!=null){
                    val at=OrganicResearchGraph.point(id,lane,4,depth-1,785.0,340.0,-1.2)
                    val cell=OrganicResearchGraph.cell(depth-1)
                    val p=TankSpecializationPoint(frame,id,at.x,at.y,depth=depth,lane=lane)
                    slots[Triple(lane,cell.row,cell.column)]=p.key
                    points+=p;edges+=TankSpecializationEdge(previous.key,p.key)
                    if(id !in owned)break
                    previous=p
                    id=allChildren(frame,id).singleOrNull()
                    depth++
                }
            }
            val used=edges.mapTo(hashSetOf()){setOf(it.a,it.b)}
            OrganicResearchGraph.neighbors(4,slots){a,b->if(used.add(setOf(a,b)))edges+=TankSpecializationEdge(a,b,true)}
            return TankSpecializationMap(points,edges)
        }
        /** One coordinate system for all roots, local upgrades and shared junctions. */
        fun network(ledger:dev.david.tessel.core.stats.Ledger):TankSpecializationMap {
            val core=TankSpecializationPoint(TankEvolution.BASIC,OrganicResearch.CORE,0f,0f,root=true)
            val nodes=arrayListOf(core)
            val edges=ArrayList<TankSpecializationEdge>()
            val regions=LinkedHashMap<TankEvolution,TankSpecializationPoint>()
            val neighborhoods=HashMap<TankEvolution,List<TankSpecializationPoint>>()
            val macroEdges=ArrayList<TankSpecializationEdge>()
            val bridges=OrganicResearch.bridges.filter { ledger.ownsTank(it.a)&&ledger.ownsTank(it.b) }
            val localMaps=TankEvolution.entries.filter(ledger::revealsTank).associateWith { research(it,ledger.expansions) }
            val footprint=localMaps.mapValues { (_,m)->m.points.maxOf { kotlin.math.hypot(it.x,it.y) }+200f }
            fun starter(f:TankEvolution):TankEvolution=OrganicResearch.parent(f)?.let(::starter)?:f
            val scale=HashMap<TankEvolution,Float>()
            for((family,group) in localMaps.keys.groupBy(::starter)){
                val base=root(family)
                val direction=kotlin.math.atan2(base.y,base.x)
                var factor=.8f
                for((i,f) in group.withIndex()){
                    val p=root(f)
                    val radius=kotlin.math.hypot(p.x,p.y)
                    val angle=kotlin.math.abs(kotlin.math.atan2(kotlin.math.sin(kotlin.math.atan2(p.y,p.x)-direction),kotlin.math.cos(kotlin.math.atan2(p.y,p.x)-direction)))
                    val distanceToSide=radius*kotlin.math.sin((Math.PI.toFloat()/5-angle).coerceAtLeast(.01f))
                    factor=maxOf(factor,(footprint.getValue(f)+220f)/distanceToSide)
                    for(g in group.take(i)){
                        val q=root(g)
                        factor=maxOf(factor,(footprint.getValue(f)+footprint.getValue(g)+520f)/kotlin.math.hypot(q.x-p.x,q.y-p.y))
                    }
                }
                scale[family]=factor
            }
            for ((f,local) in localMaps) {
                val factor=scale.getValue(starter(f))
                val anchor=root(f).let{it.copy(x=it.x*factor,y=it.y*factor)}
                regions[f]=anchor
                val localNodes=local.points.filterNot{it.root}.map{it.copy(x=it.x+anchor.x,y=it.y+anchor.y)}
                neighborhoods[f]=localNodes+anchor
                nodes+=anchor
                nodes+=localNodes
                edges+=local.edges
            }
            // Attach each long connection to an outward-facing node of the same neighborhood.
            // Distant LOD collapses that neighborhood to the tank root on the same world map.
            val localPaths=edges.groupBy { it.b }.mapValues { (_,v)->v.firstOrNull{!it.adjacency} }
            val trunks=HashSet<TankSpecializationEdge>()
            fun trace(port:TankSpecializationPoint){
                var key=port.key
                while(true){val next=localPaths[key]?:break;trunks+=next;key=next.a}
            }
            fun connect(a:TankSpecializationPoint,b:TankSpecializationPoint,navigation:Boolean=false) {
                macroEdges+=TankSpecializationEdge(a.key,b.key,navigation,backbone=true)
                val left=if(a.root&&a.id!=OrganicResearch.CORE)neighborhoods.getValue(a.frame) else listOf(a)
                val right=if(b.root&&b.id!=OrganicResearch.CORE)neighborhoods.getValue(b.frame) else listOf(b)
                var u=a;var v=b
                repeat(4) {
                    val dx=(v.x-u.x).toDouble();val dy=(v.y-u.y).toDouble()
                    u=left.maxBy{it.x*dx+it.y*dy};v=right.minBy{it.x*dx+it.y*dy}
                }
                trace(u);trace(v)
                edges+=TankSpecializationEdge(u.key,v.key,navigation,backbone=true)
            }
            for ((f,anchor) in regions) {
                val parent=OrganicResearch.parent(f)
                val upstream=parent?.let(regions::get)?:core
                val b=bridges.firstOrNull{it.a==parent&&it.b==f}
                if(b==null)connect(upstream,anchor,parent!=null&&upstream==core)
                else {
                    val joint=TankSpecializationPoint(f,b.id,(upstream.x+anchor.x)*.5f,(upstream.y+anchor.y)*.5f)
                    nodes+=joint;connect(upstream,joint);connect(joint,anchor)
                }
            }
            return TankSpecializationMap(nodes,edges.map{if(it in trunks)it.copy(backbone=true) else it},true,macroEdges,macroEdges.size)
        }
        /** Compatibility access to old generated purchases and shared drone
         * command licenses. The normal research map never groups types by family.
         * A bounded one-generation branch keeps deep historical saves navigable. */
        fun legacy(frame:TankEvolution,owned:Set<String>,focusId:String):TankSpecializationMap{
            require(belongs(frame,focusId)&&focusId in owned)
            val anchor=TankSpecializationPoint(frame,focusId,0f,0f,root=focusId==rootId(frame))
            val children=allChildren(frame,focusId).filter{it !in designedRoots(frame)}
            val points=arrayListOf(anchor)
            val edges=ArrayList<TankSpecializationEdge>()
            for((i,id) in children.withIndex()){
                val p=TankSpecializationPoint(frame,id,FIRST_X,(i-(children.size-1)*.5f)*LANE_SPACING,depth=1,lane=i)
                points+=p;edges+=TankSpecializationEdge(anchor.key,p.key)
            }
            return TankSpecializationMap(points,edges)
        }
    }
}
