package dev.david.tessel.core.content

import kotlin.math.*

data class UpgradeMapPoint(val x: Float, val y: Float)
data class UpgradeMapEdge(
    val a: UpgradeMapPoint, val b: UpgradeMapPoint,
    val grouping: Boolean = false,
) {
    fun connects(point: UpgradeMapPoint): Boolean = point == a || point == b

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
    val baselineCapacity: Int, val rankPaths: List<List<UpgradeMapEdge>>,
) {
    val rankEdges = rankPaths.flatten()
}

data class UpgradeBranch(
    val family: CardFamily, val x: Float, val y: Float, val labelX: Float, val labelY: Float,
    val lanes: List<UpgradeLane>, val trunk: List<UpgradeMapEdge>,
)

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
        const val NODE_RADIUS = 12f
        const val MAX_VISUAL_RADIUS = NODE_RADIUS * 2f
        const val STEP = 52f
        const val EDGE_CLEARANCE = MAX_VISUAL_RADIUS
        const val LABEL_HALF_WIDTH = 82f
        const val LABEL_HALF_HEIGHT = 14f
        private val labels = mapOf(
            CardFamily.GUN to UpgradeMapPoint(169f, -21f),
            CardFamily.RAM to UpgradeMapPoint(99f, 115f),
            CardFamily.ECONOMY to UpgradeMapPoint(-99f, 132f),
            CardFamily.MOBILITY to UpgradeMapPoint(-166f, 38f),
            CardFamily.HEALTH to UpgradeMapPoint(-139f, -92f),
        )
        private val directions = listOf(Cell(1, 0), Cell(0, 1), Cell(-1, 1), Cell(-1, 0), Cell(0, -1), Cell(1, -1))
        private val order = listOf(CardFamily.GUN, CardFamily.RAM, CardFamily.ECONOMY, CardFamily.MOBILITY, CardFamily.HEALTH)

        private data class Cell(val q: Int, val r: Int) {
            val x: Float get() = STEP * (q + r * .5f)
            val y: Float get() = STEP * (r * .8660254f)
            val point: UpgradeMapPoint get() {
                if (q == 0 && r == 0) return UpgradeMapPoint(0f, 0f)
                val jitterX = ((q * 37 + r * 17) and 7) / 3.5f - 1f
                val jitterY = ((q * 13 + r * 29) and 7) / 3.5f - 1f
                return UpgradeMapPoint(x + jitterX, y + jitterY)
            }
            val radius: Float get() = hypot(x, y)
            fun next(offset: Cell) = Cell(q + offset.q, r + offset.r)
        }

        private data class Rank(val id: Int, val index: Int)
        private data class Placed(val rank: Rank, val cell: Cell, val parent: Cell)
        private data class Growth(
            val family: CardFamily, val seed: Cell, val pending: ArrayDeque<Rank>,
            val placed: MutableList<Placed> = mutableListOf(),
        )
        private data class Placement(val growth: Growth, val cell: Cell, val parent: Cell, val score: Float)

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
            val hub = Cell(0, 0)
            val growth = groups.map { (family, ids) ->
                val seed = directions[order.indexOf(family)]
                val pending = ArrayDeque(buildList {
                    for (rank in 1..ids.maxOf(::capacity)) {
                        for (id in ids) if (capacity(id) >= rank) add(Rank(id, rank))
                    }
                })
                Growth(family, seed, pending)
            }
            val labelCenters = growth.map { labels.getValue(it.family) }
            val occupied = mutableSetOf(hub)
            fun clearsLabels(cell: Cell): Boolean = labelCenters.none { label ->
                val dx = (abs(cell.x - label.x) - LABEL_HALF_WIDTH).coerceAtLeast(0f)
                val dy = (abs(cell.y - label.y) - LABEL_HALF_HEIGHT).coerceAtLeast(0f)
                dx * dx + dy * dy < (MAX_VISUAL_RADIUS + 3f) * (MAX_VISUAL_RADIUS + 3f)
            }
            for (cluster in growth) {
                val rank = cluster.pending.removeFirst()
                cluster.placed += Placed(rank, cluster.seed, hub)
                occupied += cluster.seed
            }

            // Reserve a connected, hub-centered disk independently of category
            // demand. Large affinities fill the same envelope as smaller lanes.
            val packing = occupied.toMutableSet()
            val frontier = java.util.PriorityQueue(compareBy<Cell> { it.radius +
                ((it.q * 19 + it.r * 11) and 15) * .32f }
                .thenBy { it.q }.thenBy { it.r })
            val discovered = packing.toMutableSet()
            fun queueAround(cell: Cell) {
                for (offset in directions) {
                    val candidate = cell.next(offset)
                    if (discovered.add(candidate) && clearsLabels(candidate)) frontier += candidate
                }
            }
            packing.forEach(::queueAround)
            repeat(growth.sumOf { it.pending.size }) {
                val cell = frontier.remove()
                packing += cell
                queueAround(cell)
            }
            fun clear(cell: Cell) = cell in packing && cell !in occupied

            // A shared hex lattice makes separation and planarity structural. Each
            // node enters through a free neighbor of the existing tree.
            while (growth.any { it.pending.isNotEmpty() }) {
                var best: Placement? = null
                for (cluster in growth) {
                    val rank = cluster.pending.firstOrNull() ?: continue
                    fun consider(parents: List<Placed>) {
                        for (parent in parents) for (direction in directions) {
                            val cell = parent.cell.next(direction)
                            if (!clear(cell)) continue
                            val r = cell.radius
                            val forward = (cell.x * cluster.seed.x + cell.y * cluster.seed.y) / STEP
                            val turn = (r - forward) * .54f
                            val groupBreak = if (parent.rank.id == rank.id) 0f else STEP * .19f
                            val stagger = ((cell.q * 19 + cell.r * 11 + rank.id * 3) and 15) * 1.15f
                            val score = r + turn + groupBreak + stagger
                            if (score < (best?.score ?: Float.POSITIVE_INFINITY))
                                best = Placement(cluster, cell, parent.cell, score)
                        }
                    }
                    val previous = best
                    consider(cluster.placed)
                    // A dense neighboring cluster can enclose a small family.
                    // Continue from the exposed rim via a grouping link.
                    if (best === previous && cluster.placed.none { node ->
                            directions.any { clear(node.cell.next(it)) }
                        }) consider(growth.flatMap { it.placed })
                }
                val next = checkNotNull(best)
                next.growth.placed += Placed(next.growth.pending.removeFirst(), next.cell, next.parent)
                occupied += next.cell
            }
            val ranksByCell = growth.flatMap { it.placed }.associate { it.cell to it.rank.id }
            val branches = growth.map { cluster ->
                val root = cluster.placed.first()
                fun edge(node: Placed) = UpgradeMapEdge(node.parent.point, node.cell.point,
                    grouping = ranksByCell[node.parent] != node.rank.id)
                val lanes = cluster.placed.groupBy { it.rank.id }.map { (id, placed) ->
                    val nodes = placed.map {
                        val point = it.cell.point
                        UpgradeRankNode(id, it.rank.index, point.x, point.y)
                    }
                    val entrance = placed.first().takeUnless { it === root }?.let { listOf(edge(it)) }.orEmpty()
                    val baseline = if (utility(id)) capacity(id) else Upgrades.runCap(id, expandedSolo)
                    UpgradeLane(id, nodes, entrance, baseline, placed.drop(1).map { listOf(edge(it)) })
                }
                val label = labels.getValue(cluster.family)
                val center = root.cell.point
                UpgradeBranch(cluster.family, center.x, center.y, label.x, label.y, lanes, listOf(edge(root)))
            }
            val radius = maxOf(occupied.maxOf { hypot(it.point.x, it.point.y) } + MAX_VISUAL_RADIUS + 8f,
                labelCenters.maxOfOrNull { hypot(abs(it.x) + LABEL_HALF_WIDTH, abs(it.y) + LABEL_HALF_HEIGHT) } ?: 0f)
            return UpgradeNetwork(branches, radius * 2f, radius * 2f)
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
