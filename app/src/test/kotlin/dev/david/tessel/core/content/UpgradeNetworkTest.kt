package dev.david.tessel.core.content

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class UpgradeNetworkTest{
    /** Inclusive intersection check: even an unrelated endpoint touching a
     * line is an error. Shared junction endpoints are allowed, overlapping
     * collinear rays are not. */
    private fun cross(a:UpgradeMapPoint,b:UpgradeMapPoint,c:UpgradeMapPoint)=
        (b.x-a.x).toDouble()*(c.y-a.y)-(b.y-a.y).toDouble()*(c.x-a.x)
    private fun intersects(a:UpgradeMapEdge,b:UpgradeMapEdge):Boolean{
        val shared=listOf(a.a,a.b).firstOrNull{it==b.a||it==b.b}
        if(shared!=null){
            val p=if(a.a==shared)a.b else a.a
            val q=if(b.a==shared)b.b else b.a
            return abs(cross(shared,p,q))<.001&&
                (p.x-shared.x).toDouble()*(q.x-shared.x)+(p.y-shared.y).toDouble()*(q.y-shared.y)>0.0
        }
        val s1=cross(a.a,a.b,b.a);val s2=cross(a.a,a.b,b.b)
        val t1=cross(b.a,b.b,a.a);val t2=cross(b.a,b.b,a.b)
        fun opposite(p: Double, q: Double) = p > .001 && q < -.001 || p < -.001 && q > .001
        if (opposite(s1, s2) && opposite(t1, t2)) return true
        return a.distanceTo(b.a)<.001f||a.distanceTo(b.b)<.001f||
            b.distanceTo(a.a)<.001f||b.distanceTo(a.b)<.001f
    }

    @Test fun allRenderedEdgesArePlanarAndClearOfUnrelatedRanks(){
        for(frame in TankEvolution.entries) for (expandedSolo in listOf(false, true)) {
            val graph=UpgradeNetwork.createWithEquipment(frame, emptyList(), expandedSolo)
            val edges=graph.edges
            for((i,edge) in edges.withIndex()){
                assertNotEquals(frame.label,edge.a,edge.b)
                for(p in listOf(edge.a,edge.b)){
                    assertTrue(abs(p.x-graph.centerX)<=graph.width/2f)
                    assertTrue(abs(p.y-graph.centerY)<=graph.height/2f)
                }
                for(j in i+1 until edges.size){
                    if (intersects(edge, edges[j]))
                        fail("${frame.label}: crossing/overlapping edges $edge and ${edges[j]}")
                }
                for(node in graph.nodes){
                    if(edge.connects(node.point))continue
                    if (edge.distanceTo(node.point) < UpgradeNetwork.EDGE_CLEARANCE - .02f)
                        fail("${frame.label}: edge $edge touches unrelated rank $node")
                }
            }
        }
    }

    @Test fun everyRankHasAConnectedUniquePathFromHub(){
        for(frame in TankEvolution.entries){
            val map=UpgradeNetwork.create(frame)
            val links=mutableMapOf<UpgradeMapPoint,MutableSet<UpgradeMapPoint>>()
            for(e in map.edges){
                links.getOrPut(e.a){mutableSetOf()}.add(e.b)
                links.getOrPut(e.b){mutableSetOf()}.add(e.a)
            }
            val hub=UpgradeMapPoint(0f,0f)
            val seen=mutableSetOf(hub)
            val queue=ArrayDeque<UpgradeMapPoint>().apply{add(hub)}
            while(queue.isNotEmpty()){
                val p=queue.removeFirst()
                for(q in links[p].orEmpty())if(seen.add(q))queue.add(q)
            }
            assertEquals(frame.label,links.keys,seen)
            assertEquals(frame.label,seen.size-1,map.edges.size)
            assertTrue(frame.label,map.nodes.all{it.point in seen})
            val caps=IntArray(Upgrades.count){-1}
            assertEquals(map.edges,UpgradeNetwork.create(frame,caps,setOf(Upgrades.DAMAGE)).edges)
            assertEquals(map.edges,UpgradeNetwork.create(frame,caps,setOf(Upgrades.REGEN)).edges)
        }
    }

    @Test fun compatibleConnectedRankPathsForAllFrames(){
        for(f in TankEvolution.entries){
            val caps=IntArray(Upgrades.count){if(Upgrades.offered(it,f))Upgrades.runCap(it) else -1}
            val graph=UpgradeNetwork.create(f,caps)
            assertEquals(f.label,caps.indices.filter{caps[it]>=0}.toSet(),graph.ids.toSet())
            assertEquals(graph.ids.size,graph.ids.toSet().size)
            assertEquals(graph.nodes.size,graph.ids.sumOf{Upgrades.runCap(it)})
            for(lane in graph.lanes){
                assertEquals((1..Upgrades.runCap(lane.id)).toList(),lane.nodes.map{it.rank})
                for (edge in lane.rankEdges) assertEquals(UpgradeNetwork.STEP, hypot(edge.a.x-edge.b.x, edge.a.y-edge.b.y), 3f)
            }
            for(i in graph.nodes.indices){
                val a=graph.nodes[i]
                assertTrue(abs(a.x-graph.centerX)+UpgradeNetwork.NODE_RADIUS<=graph.width/2f)
                assertTrue(abs(a.y-graph.centerY)+UpgradeNetwork.NODE_RADIUS<=graph.height/2f)
                for(j in i+1 until graph.nodes.size){
                    val b=graph.nodes[j]
                    assertTrue("${f.label}: $a overlaps $b",hypot(a.x-b.x,a.y-b.y)>=2*UpgradeNetwork.MAX_VISUAL_RADIUS+1f)
                }
            }
        }
    }
    @Test fun onlyCompatibleTracksAndNoRerollReflow(){
        val f=TankEvolution.OVERLORD
        val caps=IntArray(Upgrades.count){if(Upgrades.offered(it,f)&&Upgrades.firstStage(it)<=1)Upgrades.runCap(it) else -1}
        val a=UpgradeNetwork.create(f,caps,setOf(Upgrades.DAMAGE,Upgrades.PIERCE))
        val b=UpgradeNetwork.create(f,caps,setOf(Upgrades.CALIBER,Upgrades.REGEN))
        assertEquals(a.nodes,b.nodes)
        val late=IntArray(Upgrades.count){if(Upgrades.offered(it,f))Upgrades.runCap(it) else -1}
        assertEquals(a.nodes,UpgradeNetwork.create(f,late).nodes)
        assertEquals(a.nodes,UpgradeNetwork.create(f,IntArray(Upgrades.count){-1}).nodes)
        assertTrue(Upgrades.PIERCE in a.ids&&Upgrades.CALIBER in a.ids)
        assertFalse(Upgrades.SHIELD_RECHARGE in a.ids)
        val ram=UpgradeNetwork.create(TankEvolution.RAMMER,caps)
        assertFalse(Upgrades.PIERCE in ram.ids);assertFalse(Upgrades.FIRE_RATE in ram.ids)
    }
    @Test fun allFamiliesHaveDistinctConnectedRadialBranches(){
        for(f in TankEvolution.entries){
            val caps=IntArray(Upgrades.count){if(Upgrades.offered(it,f))Upgrades.runCap(it) else -1}
            val map=UpgradeNetwork.create(f,caps)
            for(b in map.branches){
                assertTrue(b.lanes.isNotEmpty())
                assertEquals(64f, hypot(b.x, b.y), .01f)
                assertTrue("${f.label} ${b.family} heading at ${hypot(b.labelX, b.labelY)}u",
                    hypot(b.labelX, b.labelY) in 77f..155f)
                assertTrue(b.lanes.all { lane ->
                    val entry = lane.entrance.single()
                    entry.b == lane.nodes.first().point && abs(cross(UpgradeMapPoint(0f, 0f), entry.a, entry.b)) < .01
                })
            }
            assertEquals(map.branches.size,map.branches.map{it.family}.toSet().size)
        }
    }

    @Test fun straightFamilyDividersStayClearOfRanksLabelsAndLinks() {
        val hub = UpgradeMapPoint(0f, 0f)
        for (frame in TankEvolution.entries) {
            for (extra in listOf(0, 78)) {
                val map = UpgradeNetwork.createWithAffinities(frame, enableUtility = true) { id ->
                    if (id == Upgrades.REGEN) extra else 0
                }
                assertTrue(frame.label, map.branches.all { hypot(it.labelX, it.labelY) in 77f..155f })
                assertTrue(frame.label, map.familyDividers.isNotEmpty())
                for (divider in map.familyDividers) {
                    assertEquals(0.0, cross(hub, divider.a, divider.b), .015)
                    assertTrue(frame.label, map.edges.none { intersects(it, divider) })
                    assertTrue(frame.label, map.nodes.all {
                        divider.distanceTo(it.point) >= UpgradeNetwork.MAX_VISUAL_RADIUS + 1f
                    })
                    for (branch in map.branches) {
                        val dx = branch.labelHalfWidth
                        val dy = UpgradeNetwork.LABEL_HALF_HEIGHT
                        val corners = listOf(
                            UpgradeMapPoint(branch.labelX - dx, branch.labelY - dy),
                            UpgradeMapPoint(branch.labelX + dx, branch.labelY - dy),
                            UpgradeMapPoint(branch.labelX + dx, branch.labelY + dy),
                            UpgradeMapPoint(branch.labelX - dx, branch.labelY + dy),
                        )
                        assertTrue(frame.label, listOf(divider.a, divider.b).none {
                            abs(it.x - branch.labelX) <= dx && abs(it.y - branch.labelY) <= dy
                        })
                        assertTrue(frame.label, (corners + corners.first()).zipWithNext().none { (a, b) ->
                            intersects(UpgradeMapEdge(a, b), divider)
                        })
                    }
                }
            }
        }
    }

    @Test fun everyFrameCatalogRemainsStableEvenWhenAllOffersAreSoldOrLocked(){
        for(f in TankEvolution.entries){
            val empty=IntArray(Upgrades.count){-1}
            val graph=UpgradeNetwork.create(f)
            assertEquals(graph.nodes,UpgradeNetwork.create(f,empty).nodes)
            for(id in 0 until Upgrades.count){
                val caps=empty.copyOf().also{it[id]=Upgrades.runCap(id)}
                assertEquals(f.label,graph.nodes,UpgradeNetwork.create(f,caps,setOf(id)).nodes)
            }
            assertEquals(f.melee,Upgrades.RAM_DAMAGE in graph.ids)
        }
    }
    @Test fun zoomedCameraPreservesScaleAcrossInspectorResizeAndOverviewMapping(){
        val map=UpgradeNetwork.create(TankEvolution.BASIC)
        val before=UpgradeMapCamera(3f,0f,0f)
        val after=before.resized(900f,300f,540f,300f,map)
        assertEquals(before.scale(900f,300f,map),after.scale(540f,300f,map),.001f)
        val node=map.nodes.last()
        val fit=UpgradeMapCamera()
        val x=fit.sx(node.x,180f,120f,map);val y=fit.sy(node.y,180f,120f,map)
        assertEquals(node.x,fit.worldX(x,180f,120f,map),.001f)
        assertEquals(node.y,fit.worldY(y,180f,120f,map),.001f)
        val cam=UpgradeMapCamera(6f).centerOn(node.x,node.y,540f,300f,map)
        assertTrue(cam.sx(node.x,540f,300f,map) in 0f..540f)
        assertTrue(cam.sy(node.y,540f,300f,map) in 0f..300f)
    }
    @Test fun fullFitKeepsEveryRankAndGlowInsideAllRepresentativeViewports(){
        val viewports=listOf(1450f to 420f,900f to 300f,520f to 250f,330f to 170f,400f to 250f,390f to 350f)
        for(frame in TankEvolution.entries){
            val map=UpgradeNetwork.create(frame)
            for((w,h) in viewports){
                val cam=UpgradeMapCamera()
                val radius=UpgradeNetwork.NODE_RADIUS*cam.scale(w,h,map)*2.05f
                for(node in map.nodes){
                    val x=cam.sx(node.x,w,h,map);val y=cam.sy(node.y,w,h,map)
                    assertTrue("${frame.label} rank ${node.rank} at ${w}x${h}: $x,$y r=$radius",x-radius>=-.01f&&x+radius<=w+.01f&&y-radius>=-.01f&&y+radius<=h+.01f)
                    assertEquals(node.id,cam.hit(map,w,h,x,y,0f))
                }
            }
        }
    }
    @Test fun concentratedExtensionsPreserveEveryRankAndFitTheClassicBranches() {
        for (frame in TankEvolution.entries) {
            val base = UpgradeNetwork.createWithAffinities(frame, enableUtility = true) { 0 }
            val expanded = UpgradeNetwork.createWithAffinities(frame, enableUtility = true) { id ->
                when (id) {
                    Upgrades.REGEN -> 78
                    else -> 0
                }
            }
            for (node in expanded.nodes) for (other in expanded.nodes) {
                if (node == other) continue
                assertTrue(hypot(node.x - other.x, node.y - other.y) >= 2 * UpgradeNetwork.MAX_VISUAL_RADIUS + 1f)
            }
            for (id in listOf(Upgrades.UPGRADE_LUCK, Upgrades.FREE_REROLL)) {
                val utility = expanded.lanes.single { it.id == id }
                assertEquals(Upgrades.utilityCapacity(id), utility.nodes.size)
                assertEquals(CardFamily.ECONOMY, expanded.branches.single { utility in it.lanes }.family)
            }
            for (lane in base.lanes) {
                val detailed = expanded.lanes.single { it.id == lane.id }
                assertEquals(lane.nodes.map { it.rank }, detailed.nodes.take(lane.nodes.size).map { it.rank })
                assertEquals(lane.baselineCapacity, detailed.baselineCapacity)
                assertTrue(detailed.rankPaths.all { it.size == 1 })
            }
            for ((i, edge) in expanded.edges.withIndex()) {
                for (j in i + 1 until expanded.edges.size)
                    if (intersects(edge, expanded.edges[j]))
                        fail("${frame.label}: $edge crosses ${expanded.edges[j]}")
                for (node in expanded.nodes) {
                    if (edge.connects(node.point)) continue
                    if (edge.distanceTo(node.point) < UpgradeNetwork.EDGE_CLEARANCE - .02f)
                        fail("${frame.label}: $edge too close to $node")
                }
            }
            val outer = expanded.nodes.maxBy { hypot(it.x, it.y) }
            val fit = UpgradeMapCamera()
            val moved = fit.centerOn(outer.x, outer.y, 470f, 230f, expanded)
            val x = moved.sx(outer.x, 470f, 230f, expanded)
            val y = moved.sy(outer.y, 470f, 230f, expanded)
            assertEquals(outer, moved.hitNode(expanded, 470f, 230f, x, y, 0f))
            assertTrue(x in 0f..470f && y in 0f..230f)
        }
    }

    @Test fun cameraFitAndHitMatchAfterResize(){
        val f=TankEvolution.BASIC
        val caps=IntArray(Upgrades.count){if(Upgrades.offered(it,f))Upgrades.runCap(it) else -1}
        val map=UpgradeNetwork.create(f,caps)
        val node=map.nodes[map.nodes.size/2]
        for((w,h) in listOf(900f to 300f,520f to 250f,390f to 730f)){
            val fit=UpgradeMapCamera()
            assertTrue(map.nodes.all{fit.sx(it.x,w,h,map) in 0f..w&&fit.sy(it.y,w,h,map) in 0f..h})
            val cam=UpgradeMapCamera(3f,node.x-map.centerX,node.y-map.centerY)
            assertEquals(node.id,cam.hit(map,w,h,w/2f,h/2f,2f))
        }
    }
}
