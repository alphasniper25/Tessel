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
    val labelHalfWidth: Float = UpgradeNetwork.LABEL_HALF_WIDTH,
)

class UpgradeNetwork(
    val branches: List<UpgradeBranch>, val width: Float, val height: Float,
    val centerX: Float = 0f, val centerY: Float = 0f,
    val extensionX: Float = 0f, val extensionY: Float = 0f,
    val familyDividers: List<UpgradeMapEdge> = emptyList(),
) {
    val lanes = branches.flatMap { it.lanes }
    val nodes = lanes.flatMap { it.nodes }
    val ids = lanes.map { it.id }
    val edges = branches.flatMap { branch -> branch.trunk + branch.lanes.flatMap { it.entrance + it.rankEdges } }

    companion object {
        const val NODE_RADIUS = 12f
        const val MAX_VISUAL_RADIUS = NODE_RADIUS * 2f
        const val STEP = 50f
        const val EDGE_CLEARANCE = MAX_VISUAL_RADIUS
        const val LABEL_HALF_WIDTH = 104f
        const val LABEL_HALF_HEIGHT = 17f
        private const val JUNCTION_RADIUS = 64f
        private const val FIRST_RADIUS = 149f
        private const val FAMILY_GAP = .115f
        private val order = listOf(CardFamily.GUN, CardFamily.RAM, CardFamily.ECONOMY, CardFamily.MOBILITY, CardFamily.HEALTH)

        private fun point(radius: Float, angle: Float) =
            UpgradeMapPoint(radius * cos(angle), radius * sin(angle))

        private fun weight(capacity: Int) = capacity.toFloat().pow(.70f) + 1.8f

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
            // The classic layout (80d0a95) gives every stat its own angular
            // lane, with radial entrances off a shared polygonal family trunk.
            fun baseline(id: Int) = if (utility(id)) capacity(id) else Upgrades.runCap(id, expandedSolo)
            fun laneWeight(id: Int) = weight(baseline(id)) + 1.7f * sqrt((capacity(id) - baseline(id)).coerceAtLeast(0).toFloat())
            val totalWeight = groups.sumOf { (_, ids) -> ids.sumOf { laneWeight(it).toDouble() } }.toFloat()
            val usableAngle = 2f * PI.toFloat() - FAMILY_GAP * groups.size
            var cursor = -PI.toFloat() * .43f
            val hub = UpgradeMapPoint(0f, 0f)
            val dividerAngles = mutableListOf<Float>()
            val unlabelled = groups.map { (family, ids) ->
                dividerAngles += cursor
                val span = usableAngle * ids.sumOf { laneWeight(it).toDouble() }.toFloat() / totalWeight
                val start = cursor + FAMILY_GAP * .5f
                val middle = start + span * .5f
                val joint = point(JUNCTION_RADIUS, middle)
                val taps = mutableMapOf(middle to joint)
                var angle = start
                val lanes = ids.map { id ->
                    val width = usableAngle * laneWeight(id) / totalWeight
                    val mid = angle + width * .5f
                    val tap = taps.getOrPut(mid) { point(JUNCTION_RADIUS, mid) }
                    val ranks = capacity(id)
                    val clearance = MAX_VISUAL_RADIUS + 1.5f
                    var radius = max(FIRST_RADIUS, clearance / sin(width * .5f) + 1f)
                    var tail = mid
                    val nodes = ArrayList<UpgradeRankNode>(ranks)
                    var direction = 1f
                    // Radial row transitions and straight chords keep each
                    // stat connected as its equipment ranks extend outward.
                    while (nodes.size < ranks) {
                        val boundary = if (direction > 0) angle + width else angle
                        val margin = asin(clearance / radius)
                        val stride = 2f * asin(STEP / (2f * radius))
                        val reach = abs(boundary - tail) - margin
                        val count = minOf(ranks - nodes.size, 7, 1 + floor((reach / stride).coerceAtLeast(0f)).toInt())
                        repeat(count) { index ->
                            val p = point(radius, tail + direction * stride * index)
                            nodes += UpgradeRankNode(id, nodes.size + 1, p.x, p.y)
                        }
                        tail += direction * stride * (count - 1)
                        if (count > 1 || direction < 0f) direction = -direction
                        radius += STEP
                    }
                    angle += width
                    UpgradeLane(id, nodes, listOf(UpgradeMapEdge(tap, nodes.first().point)), baseline(id),
                        nodes.zipWithNext { a, b -> listOf(UpgradeMapEdge(a.point, b.point)) })
                }
                val rail = taps.toSortedMap().values.zipWithNext { a, b -> UpgradeMapEdge(a, b) }
                cursor += span + FAMILY_GAP
                UpgradeBranch(family, joint.x, joint.y, joint.x, joint.y, lanes, listOf(UpgradeMapEdge(hub, joint)) + rail)
            }
            val nodes = unlabelled.flatMap { it.lanes }.flatMap { it.nodes }
            val branches = placeLabels(unlabelled, nodes)
            val dividers = familyDividers(branches, dividerAngles)
            val pad = MAX_VISUAL_RADIUS + 10f
            val left = minOf(nodes.minOfOrNull { it.x }?.minus(pad) ?: -pad,
                branches.minOfOrNull { it.labelX - it.labelHalfWidth } ?: 0f,
                dividers.minOfOrNull { min(it.a.x, it.b.x) - 4f } ?: 0f)
            val right = maxOf(nodes.maxOfOrNull { it.x }?.plus(pad) ?: pad,
                branches.maxOfOrNull { it.labelX + it.labelHalfWidth } ?: 0f,
                dividers.maxOfOrNull { max(it.a.x, it.b.x) + 4f } ?: 0f)
            val top = minOf(nodes.minOfOrNull { it.y }?.minus(pad) ?: -pad,
                branches.minOfOrNull { it.labelY - LABEL_HALF_HEIGHT } ?: 0f,
                dividers.minOfOrNull { min(it.a.y, it.b.y) - 4f } ?: 0f)
            val bottom = maxOf(nodes.maxOfOrNull { it.y }?.plus(pad) ?: pad,
                branches.maxOfOrNull { it.labelY + LABEL_HALF_HEIGHT } ?: 0f,
                dividers.maxOfOrNull { max(it.a.y, it.b.y) + 4f } ?: 0f)
            return UpgradeNetwork(branches, right - left, bottom - top, (left + right) * .5f, (top + bottom) * .5f,
                familyDividers = dividers)
        }

        /** The rays run in the actual gaps between classic family wedges.
         * Skip the portions underneath labels, and keep guides out of the rank graph. */
        private fun familyDividers(branches: List<UpgradeBranch>, angles: List<Float>): List<UpgradeMapEdge> {
            if (branches.size < 2) return emptyList()
            val reach = branches.map { branch -> branch.lanes.maxOf { lane ->
                lane.nodes.maxOf { hypot(it.x, it.y) }
            } }
            fun axisInterval(center: Float, half: Float, unit: Float): Pair<Float, Float>? {
                if (abs(unit) < .0001f) return if (abs(center) <= half)
                    Float.NEGATIVE_INFINITY to Float.POSITIVE_INFINITY else null
                val a = (center - half) / unit
                val b = (center + half) / unit
                return min(a, b) to max(a, b)
            }
            return buildList {
                angles.forEachIndexed { index, angle ->
                    val previous = (index + branches.lastIndex) % branches.size
                    val end = (min(reach[previous], reach[index]) * .76f).coerceIn(174f, 300f)
                    val horizontal = cos(angle)
                    val vertical = sin(angle)
                    val gaps = branches.mapNotNull { label ->
                        val x = axisInterval(label.labelX, label.labelHalfWidth + 4f, horizontal) ?: return@mapNotNull null
                        val y = axisInterval(label.labelY, LABEL_HALF_HEIGHT + 4f, vertical) ?: return@mapNotNull null
                        val near = max(x.first, y.first)
                        val far = min(x.second, y.second)
                        (near to far).takeIf { near < far }
                    }.sortedBy { it.first }
                    var from = JUNCTION_RADIUS + 19f
                    fun emit(until: Float) {
                        if (until - from >= 20f) add(UpgradeMapEdge(point(from, angle), point(until, angle)))
                    }
                    for ((near, far) in gaps) {
                        emit(min(near, end))
                        from = max(from, far)
                    }
                    emit(end)
                }
            }
        }

        private fun placeLabels(
            branches: List<UpgradeBranch>, nodes: List<UpgradeRankNode>,
        ): List<UpgradeBranch> {
            val placed = mutableListOf<UpgradeBranch>()
            fun distanceToLabel(at: UpgradeMapPoint, halfWidth: Float, x: Float, y: Float) = hypot(
                (abs(at.x - x) - halfWidth).coerceAtLeast(0f),
                (abs(at.y - y) - LABEL_HALF_HEIGHT).coerceAtLeast(0f),
            )
            return branches.map { branch ->
                val angle = atan2(branch.y, branch.x)
                fun clear(at: UpgradeMapPoint, halfWidth: Float) =
                    distanceToLabel(at, halfWidth, 0f, 0f) >= 32f &&
                        placed.none { abs(it.labelX - at.x) < it.labelHalfWidth + halfWidth + 4f &&
                            abs(it.labelY - at.y) < LABEL_HALF_HEIGHT * 2f + 4f } &&
                        nodes.none { distanceToLabel(at, halfWidth, it.x, it.y) < MAX_VISUAL_RADIUS + 2f }
                val minimumWidth = 56f
                var bestScore = Float.POSITIVE_INFINITY
                var best: UpgradeBranch? = null
                for (radius in 78..242 step 6) {
                    for (offset in listOf(0f, .12f, -.12f, .24f, -.24f, .36f, -.36f, .5f, -.5f,
                        .64f, -.64f, .8f, -.8f, 1f, -1f, 1.14f, -1.14f)) {
                        val at = point(radius.toFloat(), angle + offset)
                        for (halfWidth in listOf(LABEL_HALF_WIDTH, 92f, 80f, 68f, minimumWidth)) {
                            val distance = max(100, radius) + max(0, 100 - radius) * .25f
                            val score = distance + abs(offset) * 55f + (LABEL_HALF_WIDTH - halfWidth) * .75f
                            if (score < bestScore && clear(at, halfWidth)) {
                                bestScore = score
                                best = branch.copy(labelX = at.x, labelY = at.y, labelHalfWidth = halfWidth)
                            }
                        }
                    }
                }
                val label = best ?: generateSequence(242f) { it + 12f }
                    .map { point(it, angle) }.first { clear(it, minimumWidth) }
                    .let { branch.copy(labelX = it.x, labelY = it.y, labelHalfWidth = minimumWidth) }
                label.also { placed += it }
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
