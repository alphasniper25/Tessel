package dev.david.tessel.core.content

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class UpgradeNetworkTest{
    @Test fun compatibleConnectedRankPathsForAllFrames(){
        for(f in TankEvolution.entries){
            val caps=IntArray(Upgrades.count){if(Upgrades.offered(it,f))Upgrades.runCap(it) else -1}
            val graph=UpgradeNetwork.create(f,caps)
            assertEquals(f.label,caps.indices.filter{caps[it]>=0}.toSet(),graph.ids.toSet())
            assertEquals(graph.ids.size,graph.ids.toSet().size)
            assertEquals(graph.nodes.size,graph.ids.sumOf{Upgrades.runCap(it)})
            for(lane in graph.lanes){
                assertEquals((1..Upgrades.runCap(lane.id)).toList(),lane.nodes.map{it.rank})
                for((a,b) in lane.nodes.zipWithNext())assertTrue(hypot(a.x-b.x,a.y-b.y)>=UpgradeNetwork.STEP-.001f)
            }
            for(i in graph.nodes.indices){
                val a=graph.nodes[i]
                assertTrue(abs(a.x-graph.centerX)+UpgradeNetwork.NODE_RADIUS<=graph.width/2f)
                assertTrue(abs(a.y-graph.centerY)+UpgradeNetwork.NODE_RADIUS<=graph.height/2f)
                for(j in i+1 until graph.nodes.size){
                    val b=graph.nodes[j]
                    assertTrue("${f.label}: $a overlaps $b",hypot(a.x-b.x,a.y-b.y)>=2*UpgradeNetwork.NODE_RADIUS+8f-.01f)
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
                assertTrue(hypot(b.x,b.y)>=63f)
                for(lane in b.lanes)assertTrue(lane.nodes.all{hypot(it.x,it.y)>=129f})
            }
            assertEquals(map.branches.size,map.branches.map{it.family}.toSet().size)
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
