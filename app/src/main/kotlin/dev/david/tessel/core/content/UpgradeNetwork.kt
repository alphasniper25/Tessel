package dev.david.tessel.core.content

import kotlin.math.*

/** Rank chains are independent purchases, not prerequisites. Each family
 * has a shared inner arc, and each rank chain occupies its own angular
 * sector. The geometry is stable across rolls, locks and purchases. */
data class UpgradeMapPoint(val x:Float,val y:Float)
data class UpgradeMapEdge(val a:UpgradeMapPoint,val b:UpgradeMapPoint){
    fun distanceTo(p:UpgradeMapPoint):Float{
        val dx=b.x-a.x;val dy=b.y-a.y
        val length=dx*dx+dy*dy
        val t=if(length>0f)(((p.x-a.x)*dx+(p.y-a.y)*dy)/length).coerceIn(0f,1f) else 0f
        return hypot(p.x-a.x-t*dx,p.y-a.y-t*dy)
    }
}
data class UpgradeRankNode(val id:Int,val rank:Int,val x:Float,val y:Float){
    val point get()=UpgradeMapPoint(x,y)
}
data class UpgradeLane(val id:Int,val nodes:List<UpgradeRankNode>,val entry:UpgradeMapPoint){
    val entrance=UpgradeMapEdge(entry,nodes.first().point)
    val rankEdges=nodes.zipWithNext{a,b->UpgradeMapEdge(a.point,b.point)}
}
data class UpgradeBranch(val family:CardFamily,val x:Float,val y:Float,
    val labelX:Float,val labelY:Float,val lanes:List<UpgradeLane>,
    val trunk:List<UpgradeMapEdge>)
class UpgradeNetwork(val branches:List<UpgradeBranch>,val width:Float,val height:Float,
    val centerX:Float=0f,val centerY:Float=0f,
    val extensionX:Float=0f,val extensionY:Float=0f){
    val lanes=branches.flatMap{it.lanes}
    val nodes=lanes.flatMap{it.nodes}
    val ids=lanes.map{it.id}
    // This is the exact set of line segments drawn by the Compose canvas.
    val edges=branches.flatMap{b->b.trunk+b.lanes.flatMap{listOf(it.entrance)+it.rankEdges}}
    companion object{
        const val NODE_RADIUS=11f
        const val STEP=32f
        const val EDGE_CLEARANCE=NODE_RADIUS+4f
        private const val FIRST_RADIUS=130f
        private const val JUNCTION_RADIUS=64f
        private const val STRETCH=1.24f
        private const val GAP=.115f
        private val order=listOf(CardFamily.GUN,CardFamily.RAM,CardFamily.ECONOMY,CardFamily.MOBILITY,CardFamily.HEALTH)
        private fun weight(capacity:Int)=capacity.toFloat().pow(.72f)+1.4f
        private fun px(r:Float,a:Float)=r*cos(a)*STRETCH
        private fun py(r:Float,a:Float)=r*sin(a)
        private fun point(r:Float,a:Float)=UpgradeMapPoint(px(r,a),py(r,a))
        // Legacy overload: stock, caps and gates never change geometry.
        @Suppress("UNUSED_PARAMETER")
        fun create(frame:TankEvolution,caps:IntArray,offered:Set<Int> = emptySet())=create(frame)
        fun create(frame:TankEvolution):UpgradeNetwork = build(frame, false) { Upgrades.runCap(it) }

        internal fun createWithEquipment(
            frame: TankEvolution, opportunityGrades: List<Int>, expandedSolo: Boolean = false,
        ): UpgradeNetwork =
            build(frame, expandedSolo) { ArsenalUpgradeOpportunities.capacity(it, opportunityGrades.getOrElse(it) { 0 }, expandedSolo) }

        internal fun createWithAffinities(frame: TankEvolution, extraRanks: (Int) -> Int): UpgradeNetwork {
            val baseline = build(frame, true) { Upgrades.runCap(it, true) }
            val branches = baseline.branches.map { branch ->
                branch.copy(lanes = branch.lanes.map { lane ->
                    val extra = extraRanks(lane.id).coerceIn(0, 127 - lane.nodes.size)
                    val last = lane.nodes.last()
                    val angle = atan2(last.y, last.x / STRETCH)
                    val radius = hypot(last.x / STRETCH, last.y)
                    lane.copy(nodes = lane.nodes + List(extra) { i ->
                        val next = radius + STEP * (i + 1)
                        UpgradeRankNode(lane.id, last.rank + i + 1, px(next, angle), py(next, angle))
                    })
                })
            }
            val extended = branches.flatMap { it.lanes }.flatMap { it.nodes }
            val dx = (extended.maxOfOrNull { abs(it.x - baseline.centerX) } ?: 0f) - baseline.width / 2f
            val dy = (extended.maxOfOrNull { abs(it.y - baseline.centerY) } ?: 0f) - baseline.height / 2f
            return UpgradeNetwork(branches, baseline.width, baseline.height, baseline.centerX, baseline.centerY,
                (dx + NODE_RADIUS + 20f).coerceAtLeast(0f), (dy + NODE_RADIUS + 22f).coerceAtLeast(0f))
        }

        private fun build(frame: TankEvolution, expandedSolo: Boolean, capacity: (Int) -> Int): UpgradeNetwork {
            val groups=order.mapNotNull{f->
                val ids=(0 until Upgrades.count).filter{id->
                    Upgrades.family(id,frame)==f&&Upgrades.offered(id,frame,expandedSolo)
                }
                if(ids.isEmpty())null else f to ids
            }
            val total=groups.sumOf{g->g.second.sumOf{weight(capacity(it)).toDouble()}}.toFloat().coerceAtLeast(1f)
            var cursor=-PI.toFloat()*.43f
            val out=mutableListOf<UpgradeBranch>()
            for((family,ids) in groups){
                val groupWeight=ids.sumOf{weight(capacity(it)).toDouble()}.toFloat()
                val span=(2f*PI.toFloat()-GAP*groups.size)*groupWeight/total
                val start=cursor+GAP*.5f
                val middle=start+span*.5f
                var angle=start
                val joint=point(JUNCTION_RADIUS,middle)
                val taps=mutableListOf(middle to joint)
                val lanes=ids.map{id->
                    val cap=capacity(id)
                    val width=span*weight(cap)/groupWeight
                    val mid=angle+width*.5f
                    val nodes=mutableListOf<UpgradeRankNode>()
                    // Each rank center has a margin to its own angular boundaries.
                    // This avoids overlap even at narrow specialist sectors.
                    var r=max(FIRST_RADIUS,(NODE_RADIUS+5f)/sin(width*.5f).coerceAtLeast(.02f)+1f)
                    var firstAngle=mid
                    var tailAngle=mid
                    while(nodes.size<cap){
                        val margin=asin(((NODE_RADIUS+5f)/r).coerceIn(0f,.99f))
                        val sep=2f*asin((STEP/(2f*r)).coerceIn(0f,.99f))
                        val count=minOf(cap-nodes.size,7,max(1,floor((width-2f*margin).coerceAtLeast(0f)/sep+1e-4f).toInt()+1))
                        var row=List(count){k->mid+(k-(count-1)*.5f)*sep}
                        val last=nodes.lastOrNull()
                        if(last!=null){
                            fun distance(a:Float)=hypot(px(r,a)-last.x,py(r,a)-last.y)
                            if(distance(row.last())<distance(row.first()))row=row.reversed()
                            val transition=UpgradeMapEdge(last.point,point(r,row.first()))
                            // A short final row (or one that changes width) can
                            // make the diagonal cut through its preceding row.
                            // Keep the existing centered layout whenever safe;
                            // otherwise start the next row at the tail's angle.
                            if(nodes.dropLast(1).any{transition.distanceTo(it.point)<EDGE_CLEARANCE}||
                                row.drop(1).any{transition.distanceTo(point(r,it))<EDGE_CLEARANCE}){
                                val low=angle+margin;val high=angle+width-margin
                                val direction=if(high-tailAngle>tailAngle-low)1f else -1f
                                val reach=if(direction>0f)high-tailAngle else tailAngle-low
                                val n=minOf(cap-nodes.size,7,max(1,floor(reach.coerceAtLeast(0f)/sep+1e-4f).toInt()+1))
                                row=List(n){k->tailAngle+direction*k*sep}
                            }
                        }else firstAngle=row.first()
                        for(a in row)nodes+=UpgradeRankNode(id,nodes.size+1,px(r,a),py(r,a))
                        tailAngle=row.last()
                        r+=STEP
                    }
                    // Route each entrance radially along its own wedge. Do not
                    // draw a diagonal from the family junction across other lanes.
                    val entry=if(abs(firstAngle-middle)<1e-6f)joint else point(JUNCTION_RADIUS,firstAngle)
                    if(entry!=joint)taps+=firstAngle to entry
                    angle+=width
                    UpgradeLane(id,nodes,entry)
                }
                val arc=taps.sortedBy{it.first}.map{it.second}.distinct()
                val trunk=listOf(UpgradeMapEdge(UpgradeMapPoint(0f,0f),joint))+
                    arc.zipWithNext{a,b->UpgradeMapEdge(a,b)}
                out+=UpgradeBranch(family,joint.x,joint.y,px(93f,middle),py(93f,middle),lanes,trunk)
                cursor+=span+GAP
            }
            val all=out.flatMap{it.lanes}.flatMap{it.nodes}
            val minX=min(-90f,all.minOfOrNull{it.x}?:0f)-NODE_RADIUS-20f
            val maxX=max(90f,all.maxOfOrNull{it.x}?:0f)+NODE_RADIUS+20f
            val minY=min(-90f,all.minOfOrNull{it.y}?:0f)-NODE_RADIUS-22f
            val maxY=max(90f,all.maxOfOrNull{it.y}?:0f)+NODE_RADIUS+22f
            return UpgradeNetwork(out,maxX-minX,maxY-minY,(maxX+minX)*.5f,(maxY+minY)*.5f)
        }
    }
}

/** A fit camera centers the actual map bounds rather than wasting canvas
 * area around the hub. Pan is in world units and zoom is uniform. */
data class UpgradeMapCamera(val zoom:Float=1f,val x:Float=0f,val y:Float=0f){
    fun scale(w:Float,h:Float,map:UpgradeNetwork)=min(w/map.width,h/map.height).coerceAtLeast(.001f)*zoom
    fun sx(v:Float,w:Float,h:Float,map:UpgradeNetwork)=w/2f+(v-map.centerX-x)*scale(w,h,map)
    fun sy(v:Float,w:Float,h:Float,map:UpgradeNetwork)=h/2f+(v-map.centerY-y)*scale(w,h,map)
    fun gesture(w:Float,h:Float,map:UpgradeNetwork,cx:Float,cy:Float,dx:Float,dy:Float,factor:Float):UpgradeMapCamera{
        if(w<=0f||h<=0f)return this
        val z=(zoom*factor).coerceIn(.40f,9f)
        val old=scale(w,h,map);val next=old*z/zoom
        val wx=x+(cx-w/2f)/old;val wy=y+(cy-h/2f)/old
        return UpgradeMapCamera(z,wx-(cx-w/2f+dx)/next,wy-(cy-h/2f+dy)/next).bounded(w,h,map)
    }
    fun bounded(w:Float,h:Float,map:UpgradeNetwork):UpgradeMapCamera{
        if(w<=0f||h<=0f)return this
        val z=zoom.coerceIn(.40f,9f)
        if(z<=1f && map.extensionX==0f && map.extensionY==0f)return UpgradeMapCamera(z)
        val sc=copy(zoom=z).scale(w,h,map)
        val bx=max(0f,map.width/2f+map.extensionX-w/(2f*sc))+map.width*.06f
        val by=max(0f,map.height/2f+map.extensionY-h/(2f*sc))+map.height*.06f
        return UpgradeMapCamera(z,x.coerceIn(-bx,bx),y.coerceIn(-by,by))
    }
    fun resized(oldW:Float,oldH:Float,newW:Float,newH:Float,map:UpgradeNetwork):UpgradeMapCamera{
        if(oldW<=0f||oldH<=0f||newW<=0f||newH<=0f||zoom<=1f)return this
        val fit=UpgradeMapCamera().scale(newW,newH,map)
        return copy(zoom=(scale(oldW,oldH,map)/fit).coerceIn(.40f,9f)).bounded(newW,newH,map)
    }
    fun centerOn(wx:Float,wy:Float,w:Float,h:Float,map:UpgradeNetwork)=
        copy(x=wx-map.centerX,y=wy-map.centerY).bounded(w,h,map)
    fun worldX(px:Float,w:Float,h:Float,map:UpgradeNetwork)=map.centerX+x+(px-w/2f)/scale(w,h,map)
    fun worldY(py:Float,w:Float,h:Float,map:UpgradeNetwork)=map.centerY+y+(py-h/2f)/scale(w,h,map)
    fun hit(map:UpgradeNetwork,w:Float,h:Float,px:Float,py:Float,minRadius:Float):Int?{
        val reach=max(minRadius,UpgradeNetwork.NODE_RADIUS*scale(w,h,map))
        var best=reach*reach;var id:Int?=null
        for(n in map.nodes){
            val dx=sx(n.x,w,h,map)-px;val dy=sy(n.y,w,h,map)-py
            val d=dx*dx+dy*dy
            if(d<=best){best=d;id=n.id}
        }
        return id
    }
}
