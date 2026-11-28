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
