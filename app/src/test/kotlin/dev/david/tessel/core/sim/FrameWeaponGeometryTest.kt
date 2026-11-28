package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.Pilot
import dev.david.tessel.core.net.Snapshot
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class FrameWeaponGeometryTest {
    @Test fun all33FramesHaveMountedBarrelsOrCorrectPhysicalPorts(){
        assertEquals(33,TankEvolution.entries.size)
        for(f in TankEvolution.entries){
            val mounts=TankWeaponGeometry.mounts(f)
            assertEquals(f.label,if(f.drones)f.droneSpec!!.cap else f.barrels,mounts.size)
            assertEquals(if(f.drones||f.melee)0 else f.barrels,TankWeaponGeometry.projectileMounts(f).size)
            for(m in mounts){
                assertTrue(f.label,hypot(m.rootX,m.rootY)<.65f)
                assertTrue(f.label,hypot(m.tipX,m.tipY)>1f)
                assertTrue(f.label,m.width>0f&&m.tipWidth>0f)
                assertEquals(1f,hypot(m.dx,m.dy),.0001f)
            }
        }
    }
    @Test fun parallelFramesReallyFireStraightAndSeparate(){
        for(f in listOf(TankEvolution.TWIN,TankEvolution.TRIPLET,TankEvolution.FOCUS,TankEvolution.QUAD_GUARD,TankEvolution.GATLING,TankEvolution.ARTILLERY)){
            val mounts=TankWeaponGeometry.projectileMounts(f)
            for(m in mounts){assertEquals(0f,m.angle,.0001f);assertEquals(.8f,m.directionX(.8f,.6f),.0001f);assertEquals(.6f,m.directionY(.8f,.6f),.0001f)}
            assertEquals(mounts.size,mounts.map{it.tipY}.toSet().size)
            for(i in 1 until mounts.size)assertTrue(f.label,abs(mounts[i].tipY-mounts[i-1].tipY)>(mounts[i].tipWidth+mounts[i-1].tipWidth)*.5f)
        }
    }
    @Test fun coverageAndCrossfireHaveIntentionalSymmetry(){
        for(f in listOf(TankEvolution.FAN,TankEvolution.QUAD,TankEvolution.TEMPEST)){
            val m=TankWeaponGeometry.projectileMounts(f)
            assertTrue(m.first().angle<0f&&m.last().angle>0f)
            for(i in m.indices){assertEquals(m[i].angle,-m[m.lastIndex-i].angle,.0001f);assertEquals(m[i].tipX,m[m.lastIndex-i].tipX,.0001f)}
        }
        val cross=TankWeaponGeometry.projectileMounts(TankEvolution.CROSSFIRE)
        assertEquals(4,cross.size)
        for(i in cross.indices){val a=cross[i];val b=cross[(i+1)%4];assertEquals(0f,a.dx*b.dx+a.dy*b.dy,.0001f)}
    }
    @Test fun actualHostAndJoiningPlayerProjectilesStartAtSharedMuzzles(){
        for(f in TankEvolution.entries){
            if(f.drones||f.melee)continue
            val w=World(seed=80);w.spawning=false;w.players.evolution[0]=f
            val p=w.players
            val input=Array(MAX_PLAYERS){PlayerInput()};input[0].aimX=.8f;input[0].aimY=.6f;input[0].fire=true
            val x=p.x[0];val y=p.y[0];val r=Balance.PLAYER_RADIUS
            val snap=Snapshot();snap.hp[0]=10;snap.evolution[0]=f;snap.volley[0]=p.volley(0);snap.bulletSpeed[0]=p.bulletSpeed(0);snap.range[0]=p.range(0);snap.fireRate[0]=p.fireRate(0);snap.bulletRadius[0]=p.bulletRadius(0);snap.moveSpeed[0]=p.moveSpeed(0);snap.pierce[0]=p.pierce(0)
            val pilot=Pilot();pilot.place(x,y);assertTrue(pilot.step(input[0],snap,0))
            w.step(input)
            val m=TankWeaponGeometry.projectileMounts(f)
            assertEquals(f.label,m.size,w.bullets.count);assertEquals(m.size,pilot.shots.count)
            for(k in m.indices){
                val mount=m[k]
                val ox=x+mount.muzzleX(.8f,.6f)*r;val oy=y+mount.muzzleY(.8f,.6f)*r
                assertEquals(f.label,ox,w.bullets.prevX[k],.001f);assertEquals(oy,w.bullets.prevY[k],.001f)
                assertEquals(ox,pilot.shots.prevX[k],.001f);assertEquals(oy,pilot.shots.prevY[k],.001f)
                assertEquals(w.bullets.vx[k],pilot.shots.vx[k],.001f);assertEquals(w.bullets.vy[k],pilot.shots.vy[k],.001f)
            }
        }
    }
    @Test fun legacyBasicUsesActualVolleyCount(){
        for(n in 1..9)assertEquals(n,TankWeaponGeometry.projectileMounts(TankEvolution.BASIC,n).size)
    }
}
