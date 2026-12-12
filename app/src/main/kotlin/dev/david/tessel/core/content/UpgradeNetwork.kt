package dev.david.tessel.core.content

import kotlin.math.*

data class UpgradeMapPoint(val x: Float, val y: Float)
data class UpgradeMapEdge(
    val a: UpgradeMapPoint, val b: UpgradeMapPoint,
    private val linkStart: UpgradeMapPoint = a, private val linkEnd: UpgradeMapPoint = b,
) {
    fun connects(point: UpgradeMapPoint): Boolean = point == linkStart || point == linkEnd

    fun distanceTo(p: UpgradeMapPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val length = dx * dx + dy * dy
        val t = if (length > 0f) (((p.x - a.x) * dx + (p.y - a.y) * dy) / length).coerceIn(0f, 1f) else 0f
        return hypot(p.x - a.x - t * dx, p.y - a.y - t * dy)
    }
}

data class UpgradeRankNode(val id: Int, val rank: Int, val x: Float, val y: Float) {
    val point get() = UpgradeMapPoint(x, y)
}

data class UpgradeLane internal constructor(
    val id: Int, val nodes: List<UpgradeRankNode>, val entry: UpgradeMapPoint,
    val baselineCapacity: Int, internal val start: Float, internal val span: Float,
) {
    val entrance = UpgradeMapEdge(entry, nodes.first().point)
    val rankPaths = nodes.zipWithNext { a, b -> circlePath(a.point, b.point) }
    val rankEdges = rankPaths.flatten()
}

data class UpgradeBranch(
    val family: CardFamily, val x: Float, val y: Float, val labelX: Float, val labelY: Float,
    val lanes: List<UpgradeLane>, val trunk: List<UpgradeMapEdge>,
)

private fun polar(radius: Float, angle: Float) = UpgradeMapPoint(radius * cos(angle), radius * sin(angle))
private fun angle(p: UpgradeMapPoint) = atan2(p.y, p.x)
private fun radius(p: UpgradeMapPoint) = hypot(p.x, p.y)
private const val TURN = 6.2831855f

/** Unit-circle arcs rendered and tested with the same short segments. */
private fun circlePath(a: UpgradeMapPoint, b: UpgradeMapPoint): List<UpgradeMapEdge> {
    val ring = radius(a)
    if (abs(ring - radius(b)) > .01f) return listOf(UpgradeMapEdge(a, b))
    val start = angle(a)
    val sweep = ((angle(b) - start + TURN * 1.5f) % TURN) - TURN * .5f
    val slices = ceil(abs(sweep) / .092f).toInt().coerceAtLeast(1)
    val points = List(slices + 1) { index ->
        when (index) {
            0 -> a
            slices -> b
            else -> polar(ring, start + sweep * index / slices)
        }
    }
    return points.zipWithNext { from, to -> UpgradeMapEdge(from, to, a, b) }
}

class UpgradeNetwork(
    val branches: List<UpgradeBranch>, val width: Float, val height: Float,
    val centerX: Float = 0f, val centerY: Float = 0f,
    val extensionX: Float = 0f, val extensionY: Float = 0f,
) {
    val lanes = branches.flatMap { it.lanes }
    val nodes = lanes.flatMap { it.nodes }
    val ids = lanes.map { it.id }
    val edges = branches.flatMap { branch -> branch.trunk + branch.lanes.flatMap { listOf(it.entrance) + it.rankEdges } }

    companion object {
        const val NODE_RADIUS = 11f
        const val STEP = 32f
        const val EDGE_CLEARANCE = NODE_RADIUS + 4f
        private const val FIRST_RADIUS = 130f
        private const val JUNCTION_RADIUS = 64f
        private const val OUTER_PADDING = NODE_RADIUS * 2.2f
        private const val GAP = .115f
        private val order = listOf(CardFamily.GUN, CardFamily.RAM, CardFamily.ECONOMY, CardFamily.MOBILITY, CardFamily.HEALTH)
        private fun weight(capacity: Int) = capacity.toFloat().pow(.72f) + 1.4f

        // Offers never determine which lanes or nodes exist.
        @Suppress("UNUSED_PARAMETER")
        fun create(frame: TankEvolution, caps: IntArray, offered: Set<Int> = emptySet()) = create(frame)
        fun create(frame: TankEvolution): UpgradeNetwork = build(frame, false, false) { Upgrades.runCap(it) }

        internal fun createWithEquipment(
            frame: TankEvolution, opportunityGrades: List<Int>, expandedSolo: Boolean = false, enableUtility: Boolean = false,
        ): UpgradeNetwork = build(frame, expandedSolo, enableUtility) { id ->
            ArsenalUpgradeOpportunities.capacity(id, opportunityGrades.getOrElse(id) { 0 }, expandedSolo)
        }

        internal fun createWithAffinities(
            frame: TankEvolution, enableUtility: Boolean = false, extraRanks: (Int) -> Int,
        ): UpgradeNetwork {
            val baseline = build(frame, true, enableUtility) { Upgrades.runCap(it, true) }
            val branches = baseline.branches.map { branch ->
                branch.copy(lanes = branch.lanes.map { lane ->
                    val extra = if (enableUtility && Upgrades.isUtility(lane.id)) 0 else
                        extraRanks(lane.id).coerceIn(0, 127 - lane.nodes.size)
                    if (extra == 0) lane else lane.copy(nodes = rankNodes(
                        lane.id, lane.nodes.size + extra, lane.start, lane.span, lane.nodes,
                    ))
                })
            }
            val maxOuter = outerRadius(branches)
            val growth = (maxOuter - baseline.width * .5f).coerceAtLeast(0f)
            // Keep the baseline fit and permit panning into asymmetric later rings.
            return UpgradeNetwork(branches, baseline.width, baseline.height, extensionX = growth, extensionY = growth)
        }

        private fun outerRadius(branches: List<UpgradeBranch>): Float =
            (branches.flatMap { it.lanes }.maxOfOrNull { radius(it.nodes.last().point) } ?: FIRST_RADIUS) + OUTER_PADDING

        private fun build(
            frame: TankEvolution, expandedSolo: Boolean, enableUtility: Boolean, stockCapacity: (Int) -> Int,
        ): UpgradeNetwork {
            fun utility(id: Int) = enableUtility && Upgrades.isUtility(id)
            fun capacity(id: Int) = if (utility(id)) Upgrades.utilityCapacity(id) else stockCapacity(id)
            val groups = order.mapNotNull { family ->
                val ids = (0 until Upgrades.count).filter { id ->
                    (utility(id) || Upgrades.offered(id, frame, expandedSolo)) &&
                        Upgrades.family(id, frame, utility = enableUtility) == family && capacity(id) > 0
                }
                if (ids.isEmpty()) null else family to ids
            }
            val total = groups.sumOf { group -> group.second.sumOf { weight(capacity(it)).toDouble() } }.toFloat().coerceAtLeast(1f)
            var cursor = -PI.toFloat() * .43f
            val branches = groups.map { (family, ids) ->
                val groupWeight = ids.sumOf { weight(capacity(it)).toDouble() }.toFloat()
                val sectorSpan = (TURN - GAP * groups.size) * groupWeight / total
                var begin = cursor + GAP * .5f
                val middle = begin + sectorSpan * .5f
                val joint = polar(JUNCTION_RADIUS, middle)
                val taps = mutableListOf(middle to joint)
                val lanes = ids.map { id ->
                    val cap = capacity(id)
                    val span = sectorSpan * weight(cap) / groupWeight
                    val nodes = rankNodes(id, cap, begin, span)
                    val firstAngle = atan2(nodes.first().y, nodes.first().x)
                    val firstWithinSector = begin + ((firstAngle - begin + TURN) % TURN)
                    val entry = if (abs(firstWithinSector - middle) < .00001f) joint else
                        polar(JUNCTION_RADIUS, firstWithinSector).also { taps += firstWithinSector to it }
                    val baseline = if (utility(id)) cap else Upgrades.runCap(id, expandedSolo)
                    UpgradeLane(id, nodes, entry, baseline, begin, span).also { begin += span }
                }
                cursor += sectorSpan + GAP
                val path = taps.sortedBy { it.first }.map { it.second }.zipWithNext(::circlePath).flatten()
                val label = polar(94f, middle)
                UpgradeBranch(family, joint.x, joint.y, label.x, label.y, lanes,
                    listOf(UpgradeMapEdge(UpgradeMapPoint(0f, 0f), joint)) + path)
            }
            val diameter = outerRadius(branches) * 2f
            return UpgradeNetwork(branches, diameter, diameter)
        }

        private fun rankNodes(
            id: Int, capacity: Int, start: Float, span: Float, base: List<UpgradeRankNode> = emptyList(),
        ): List<UpgradeRankNode> = buildList {
            addAll(base)
            val center = start + span * .5f
            var tail = base.lastOrNull()?.let { start + ((angle(it.point) - start + TURN) % TURN) } ?: center
            var r = base.lastOrNull()?.let { radius(it.point) + STEP } ?:
                max(FIRST_RADIUS, (NODE_RADIUS + 5f) / sin(span * .5f).coerceAtLeast(.02f) + 1f)
            while (size < capacity) {
                val margin = asin(((NODE_RADIUS + 5f) / r).coerceIn(0f, .99f))
                val pitch = 2f * asin((STEP / (2f * r)).coerceIn(0f, .99f))
                val low = start + margin
                val high = start + span - margin
                val first = if (isEmpty()) {
                    val count = minOf(capacity, 7, (floor((high - low).coerceAtLeast(0f) / pitch + .0001f).toInt() + 1))
                    List(count) { center + (it - (count - 1) * .5f) * pitch }
                } else {
                    // Each new ring starts directly outside the previous tail. Only the
                    // arc within that ring bends, so connectors never cut across ranks.
                    val direction = if (high - tail >= tail - low) 1f else -1f
                    val reach = if (direction > 0f) high - tail else tail - low
                    val count = minOf(capacity - size, 7, floor(reach.coerceAtLeast(0f) / pitch + .0001f).toInt() + 1)
                    List(count) { tail + direction * it * pitch }
                }
                for (a in first) {
                    val point = polar(r, a)
                    add(UpgradeRankNode(id, size + 1, point.x, point.y))
                }
                tail = first.last()
                r += STEP
            }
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
    fun hit(map:UpgradeNetwork,w:Float,h:Float,px:Float,py:Float,minRadius:Float):Int? = hitNode(map,w,h,px,py,minRadius)?.id
    fun hitNode(map:UpgradeNetwork,w:Float,h:Float,px:Float,py:Float,minRadius:Float):UpgradeRankNode? {
        val reach=max(minRadius,UpgradeNetwork.NODE_RADIUS*scale(w,h,map))
        var best=reach*reach;var hit:UpgradeRankNode?=null
        for(n in map.nodes){
            val dx=sx(n.x,w,h,map)-px;val dy=sy(n.y,w,h,map)-py
            val d=dx*dx+dy*dy
            if(d<=best){best=d;hit=n}
        }
        return hit
    }
}
