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
    val id: Int, val nodes: List<UpgradeRankNode>, val entrance: List<UpgradeMapEdge>,
    val baselineCapacity: Int,
) {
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
    if (abs(ring - radius(b)) > .01f) {
        val bend = polar((ring + radius(b)) * .5f, angle(a) + .008f)
        return listOf(UpgradeMapEdge(a, bend, a, b), UpgradeMapEdge(bend, b, a, b))
    }
    val start = angle(a)
    val sweep = ((angle(b) - start + TURN * 1.5f) % TURN) - TURN * .5f
    val slices = ceil(abs(sweep) / .092f).toInt().coerceAtLeast(2)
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
    val edges = branches.flatMap { branch -> branch.trunk + branch.lanes.flatMap { it.entrance + it.rankEdges } }

    companion object {
        const val NODE_RADIUS = 11f
        const val STEP = 32f
        const val EDGE_CLEARANCE = NODE_RADIUS + 4f
        private const val FIRST_RADIUS = 130f
        private const val JUNCTION_RADIUS = 64f
        private const val OUTER_PADDING = NODE_RADIUS * 2.2f
        private const val GAP = .115f
        private const val ENTRANCE_TURN = .31f
        private val order = listOf(CardFamily.GUN, CardFamily.RAM, CardFamily.ECONOMY, CardFamily.MOBILITY, CardFamily.HEALTH)
        private data class Cluster(val id: Int, val baseline: Int, val rows: List<Int>, val inner: Float) {
            val clearance = asin((STEP * .5f + 1f) / inner)
            val arc = rows.indices.maxOf { i ->
                val r = inner + i * STEP
                (rows[i] - 1) * 2f * asin(STEP / (2f * r))
            }
            val width = arc + 2f * clearance
        }

        private fun cluster(id: Int, count: Int, baseline: Int, inner: Float): Cluster {
            val bands = minOf(count, if (count > 24) 5 else 3 + id % 2)
            val weights = List(bands) { i -> inner + i * STEP }
            val total = weights.sum()
            val shares = weights.map { (count - bands) * it / total }
            val rows = shares.map { floor(it).toInt() + 1 }.toMutableList()
            val priority = shares.indices.sortedByDescending { shares[it] - floor(shares[it]) }
            repeat(count - rows.sum()) { rows[priority[it]]++ }
            return Cluster(id, baseline, rows, inner)
        }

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
        ): UpgradeNetwork = build(frame, true, enableUtility) { id ->
            val base = Upgrades.runCap(id, true)
            base + extraRanks(id).coerceIn(0, 127 - base)
        }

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
            // Fit every lane into a small number of circular bands. A concentrated
            // loadout earns angular room instead of extending a radial spoke.
            var inner = FIRST_RADIUS
            var clusters: List<Pair<CardFamily, List<Cluster>>>
            val availableAngle = TURN - GAP * groups.size
            do {
                clusters = groups.map { (family, ids) -> family to ids.map { id ->
                    val base = if (utility(id)) capacity(id) else Upgrades.runCap(id, expandedSolo)
                    cluster(id, capacity(id), base, inner + (id * 17 % 31))
                } }
                inner += STEP
            } while (clusters.sumOf { (_, lanes) -> lanes.sumOf { it.width.toDouble() } } > availableAngle)
            val firstBand = inner - STEP
            val usedAngle = clusters.sumOf { (_, lanes) -> lanes.sumOf { it.width.toDouble() } }.toFloat()
            val stretch = if (usedAngle > 0f) availableAngle / usedAngle else 1f
            var cursor = -PI.toFloat() * .43f
            val branches = clusters.map { (family, layouts) ->
                var begin = cursor + GAP * .5f
                val sectorSpan = layouts.sumOf { it.width.toDouble() }.toFloat() * stretch
                val middle = begin + sectorSpan * .5f
                val joint = polar(JUNCTION_RADIUS, middle - ENTRANCE_TURN)
                val taps = mutableListOf(middle to joint)
                val lanes = layouts.map { layout ->
                    val span = layout.width * stretch
                    val middleAngle = begin + span * .5f
                    val halfArc = (span * .5f - layout.clearance).coerceAtLeast(0f)
                    var from = middleAngle - halfArc
                    var to = middleAngle + halfArc
                    val nodes = buildList {
                        for ((row, count) in layout.rows.withIndex()) {
                            for (i in 0 until count) {
                                val angle = if (count == 1) from else from + (to - from) * i / (count - 1)
                                val p = polar(layout.inner + row * STEP, angle)
                                add(UpgradeRankNode(layout.id, size + 1, p.x, p.y))
                            }
                            if (count > 1) {
                                val previous = from
                                from = to
                                to = previous
                            }
                        }
                    }
                    val firstAngle = atan2(nodes.first().y, nodes.first().x)
                    val tapAngle = begin + ((firstAngle - begin + TURN) % TURN)
                    val entry = if (abs(tapAngle - middle) < .00001f) joint else
                        polar(JUNCTION_RADIUS, tapAngle - ENTRANCE_TURN).also { taps += tapAngle to it }
                    val end = nodes.first().point
                    val points = buildList {
                        add(entry)
                        repeat(6) { index ->
                            val t = (index + 1) / 7f
                            val remaining = 1f - t
                            add(polar(JUNCTION_RADIUS + (firstBand - JUNCTION_RADIUS) * t,
                                firstAngle - ENTRANCE_TURN * remaining * remaining))
                        }
                        add(end)
                    }
                    val entrance = points.zipWithNext { a, b -> UpgradeMapEdge(a, b, entry, end) }
                    UpgradeLane(layout.id, nodes, entrance, layout.baseline).also { begin += span }
                }
                cursor += sectorSpan + GAP
                val path = taps.sortedBy { it.first }.map { it.second }.zipWithNext(::circlePath).flatten()
                val label = polar(94f, middle)
                UpgradeBranch(family, joint.x, joint.y, label.x, label.y, lanes,
                    listOf(UpgradeMapEdge(UpgradeMapPoint(0f, 0f), joint)) + path)
            }
            val diameter = 2f * ((branches.flatMap { it.lanes }.maxOfOrNull { radius(it.nodes.last().point) }
                ?: FIRST_RADIUS) + OUTER_PADDING)
            return UpgradeNetwork(branches, diameter, diameter)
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
