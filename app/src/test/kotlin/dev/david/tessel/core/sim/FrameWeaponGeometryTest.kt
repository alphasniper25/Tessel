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
            assertEquals(f.label,when(f){TankEvolution.MOTHERSHIP->24;TankEvolution.OVERSEER->4;TankEvolution.OVERLORD->6;TankEvolution.SWARM,TankEvolution.DREADNOUGHT->8;else->f.barrels},mounts.size)
            assertEquals(if(f.drones||f.melee)0 else f.barrels,TankWeaponGeometry.projectileMounts(f).size)
            for(m in mounts){
                if(TankWeaponGeometry.usesYoke(f))assertTrue(f.label,abs(m.rootX)<.65f) else assertTrue(f.label,hypot(m.rootX,m.rootY)<.65f)
                assertTrue(f.label,hypot(m.tipX,m.tipY)>1f)
                assertTrue(f.label,m.width>0f&&m.tipWidth>0f)
                assertEquals(1f,hypot(m.dx,m.dy),.0001f)
            }
        }
    }
    @Test fun parallelFramesReallyFireStraightAndSeparate(){
        for(f in listOf(TankEvolution.TWIN,TankEvolution.TRIPLET,TankEvolution.QUAD_GUARD,TankEvolution.ARTILLERY)){
            val mounts=TankWeaponGeometry.projectileMounts(f)
            for(m in mounts){assertEquals(0f,m.angle,.0001f);assertEquals(.8f,m.directionX(.8f,.6f),.0001f);assertEquals(.6f,m.directionY(.8f,.6f),.0001f)}
            assertEquals(mounts.size,mounts.map{it.tipY}.toSet().size)
            for(i in 1 until mounts.size)assertTrue(f.label,abs(mounts[i].tipY-mounts[i-1].tipY)>(mounts[i].tipWidth+mounts[i-1].tipWidth)*.5f)
        }
    }
    @Test fun coverageAndCrossfireHaveIntentionalSymmetry(){
        for(f in listOf(TankEvolution.FAN,TankEvolution.QUAD,TankEvolution.TEMPEST,TankEvolution.GATLING)){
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
    @Test fun focusConvergesAndGatlingFansOut(){
        for(r in listOf(4f,8.8f,12f)){
            val mounts=TankWeaponGeometry.projectileMounts(TankEvolution.FOCUS,projectileRadius=r)
            for(m in mounts){
                val y=m.tipY+(TankWeaponGeometry.FOCUS_DISTANCE-m.tipX)*m.dy/m.dx
                assertEquals(0f,y,.001f)
            }
            assertTrue(mounts.first().dy>0f&&mounts.last().dy<0f)
            val gat=TankWeaponGeometry.projectileMounts(TankEvolution.GATLING,projectileRadius=r)
            assertTrue(gat.first().dy<0f&&gat.last().dy>0f)
        }
        assertEquals(TankEvolution.MINIGUN.ordinal,TankEvolution.GATLING.parent)
        assertEquals(TankEvolution.TRIPLET.ordinal,TankEvolution.FOCUS.parent)
    }
    @Test fun caliberWidensSleevesWithoutMovingMuzzlesOrExpandingTheHull(){
        for(f in TankEvolution.entries.filter{!it.melee&&!it.drones}){
            val p=PlayerState().apply{reset(1);evolution[0]=f}
            val base=TankWeaponGeometry.projectileMounts(f)
            p.levels[0][Upgrades.CALIBER]=Upgrades.runCap(Upgrades.CALIBER)
            if(f.heavyCannon)p.levels[0][Upgrades.CANNON_PAYLOAD]=Upgrades.runCap(Upgrades.CANNON_PAYLOAD)
            val radius=p.bulletRadius(0)
            val m=TankWeaponGeometry.projectileMounts(f,p.volley(0),radius)
            for(k in m.indices){
                assertEquals(base[k].length,m[k].length,0f)
                assertEquals(base[k].tipX,m[k].tipX,.0001f)
                assertEquals(base[k].tipY,m[k].tipY,.0001f)
                assertTrue(m[k].tipWidth<=base[k].tipWidth*1.301f)
                assertTrue(TankWeaponGeometry.shotArtRadius(f,radius)<=Balance.PLAYER_RADIUS*.64f)
                assertTrue(f.label,m[k].tipWidth>base[k].tipWidth)
                assertTrue(f.label,abs(m[k].rootX)<.65f)
                assertEquals(1f,hypot(m[k].dx,m[k].dy),.0001f)
                if(!TankWeaponGeometry.usesYoke(f))assertTrue(hypot(m[k].rootX,m[k].rootY)<.65f)
            }
            assertSame(m,TankWeaponGeometry.projectileMounts(f,p.volley(0),radius))
        }
    }
    @Test fun upgradedCannonHostAndPilotUseIdenticalMuzzles(){
        val w=World(seed=80);w.spawning=false
        val p=w.players;p.evolution[0]=TankEvolution.ARTILLERY
        p.levels[0][Upgrades.CALIBER]=8;p.levels[0][Upgrades.CANNON_PAYLOAD]=5
        val input=Array(MAX_PLAYERS){PlayerInput()};input[0].aimX=.6f;input[0].aimY=.8f;input[0].fire=true
        val x=p.x[0];val y=p.y[0];val r=Balance.PLAYER_RADIUS
        val snap=Snapshot();snap.hp[0]=10;snap.evolution[0]=p.evolution[0];snap.volley[0]=p.volley(0);snap.bulletSpeed[0]=p.bulletSpeed(0);snap.range[0]=p.range(0);snap.fireRate[0]=p.fireRate(0);snap.bulletRadius[0]=p.bulletRadius(0);snap.moveSpeed[0]=p.moveSpeed(0);snap.pierce[0]=p.pierce(0)
        val pilot=Pilot();pilot.place(x,y);assertTrue(pilot.step(input[0],snap,0));w.step(input)
        val m=TankWeaponGeometry.projectileMounts(p.evolution[0],p.volley(0),p.bulletRadius(0))
        assertEquals(2,w.bullets.count);assertEquals(2,pilot.shots.count)
        for(k in m.indices){
            val ox=x+m[k].muzzleX(.6f,.8f)*r;val oy=y+m[k].muzzleY(.6f,.8f)*r
            assertEquals(ox,w.bullets.prevX[k],.001f);assertEquals(oy,w.bullets.prevY[k],.001f)
            assertEquals(ox,pilot.shots.prevX[k],.001f);assertEquals(oy,pilot.shots.prevY[k],.001f)
            assertEquals(w.bullets.radius[k],pilot.shots.radius[k],.001f)
        }
    }
    @Test fun legacyBasicUsesActualVolleyCount(){
        for(n in 1..9)assertEquals(n,TankWeaponGeometry.projectileMounts(TankEvolution.BASIC,n).size)
    }
}
