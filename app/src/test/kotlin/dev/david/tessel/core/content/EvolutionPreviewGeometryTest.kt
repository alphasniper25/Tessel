package dev.david.tessel.core.content

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class EvolutionPreviewGeometryTest{
    @Test fun everyFrameFitsWithoutClippingOrStretching(){
        assertEquals(33,TankEvolution.entries.size)
        val sizes=listOf(80f to 56f,96f to 120f,150f to 85f,210f to 180f,340f to 100f,320f to 320f)
        for(f in TankEvolution.entries)for(caliber in listOf(TankWeaponGeometry.baseRadius(f),TankWeaponGeometry.baseRadius(f)*3f)){
            val bounds=EvolutionPreviewGeometry.bounds(f,caliber)
            for((w,h) in sizes){
                val p=bounds.fit(w,h)
                assertTrue(f.label,p.radius.isFinite()&&p.radius>0f)
                assertEquals(0f,p.aimX,0f);assertEquals(-1f,p.aimY,0f)
                assertEquals(w/2,p.x+(bounds.left+bounds.right)*p.radius/2,.001f)
                assertEquals(h/2,p.y+(bounds.top+bounds.bottom)*p.radius/2,.001f)
                assertTrue(f.label,p.x+bounds.left*p.radius>=0f)
                assertTrue(f.label,p.x+bounds.right*p.radius<=w)
                assertTrue(f.label,p.y+bounds.top*p.radius>=0f)
                assertTrue(f.label,p.y+bounds.bottom*p.radius<=h)
                val hull=if(f.melee)1.405f else 1f
                assertTrue(p.x-hull*p.radius>=0f&&p.x+hull*p.radius<=w)
                assertTrue(p.y-hull*p.radius>=0f&&p.y+hull*p.radius<=h)
                for(m in TankWeaponGeometry.mounts(f,projectileRadius=caliber)){
                    val dx=m.directionX(p.aimX,p.aimY);val dy=m.directionY(p.aimX,p.aimY)
                    assertEquals(1f,hypot(dx,dy),.0001f)
                    val tx=p.x+m.muzzleX(p.aimX,p.aimY)*p.radius
                    val ty=p.y+m.muzzleY(p.aimX,p.aimY)*p.radius
                    val bx=p.x+(p.aimX*m.rootX-p.aimY*m.rootY)*p.radius
                    val by=p.y+(p.aimY*m.rootX+p.aimX*m.rootY)*p.radius
                    assertEquals(f.label,m.length*p.radius,hypot(tx-bx,ty-by),.001f)
                    for(sign in listOf(-1f,1f)){
                        val root=sign*m.width*p.radius/2
                        val tip=sign*m.tipWidth*p.radius/2
                        assertTrue(f.label,bx-dy*root in 0f..w&&by+dx*root in 0f..h)
                        assertTrue(f.label,tx-dy*tip in 0f..w&&ty+dx*tip in 0f..h)
                    }
                }
            }
        }
    }
    @Test fun parallelWeaponsAreUprightAndFanWeaponsKeepIntentionalAngles(){
        for(f in listOf(TankEvolution.TWIN,TankEvolution.TRIPLET,TankEvolution.QUAD_GUARD,TankEvolution.ARTILLERY)){
            val mounts=TankWeaponGeometry.mounts(f)
            val p=EvolutionPreviewGeometry.bounds(f).fit(180f,150f)
            for(m in mounts){assertEquals(0f,m.directionX(p.aimX,p.aimY),.0001f);assertEquals(-1f,m.directionY(p.aimX,p.aimY),.0001f)}
            assertEquals(mounts.size,mounts.map{it.muzzleX(p.aimX,p.aimY)}.toSet().size)
        }
        for(f in listOf(TankEvolution.FAN,TankEvolution.QUAD,TankEvolution.GATLING,TankEvolution.TEMPEST,TankEvolution.FOCUS)){
            val mounts=TankWeaponGeometry.mounts(f)
            for(i in mounts.indices){
                val a=mounts[i];val b=mounts[mounts.lastIndex-i]
                assertEquals(a.muzzleX(0f,-1f),-b.muzzleX(0f,-1f),.0001f)
                assertEquals(a.muzzleY(0f,-1f),b.muzzleY(0f,-1f),.0001f)
                assertEquals(a.directionX(0f,-1f),-b.directionX(0f,-1f),.0001f)
            }
        }
    }
    @Test fun emptyPreviewHasNoDrawableRadius(){
        val b=EvolutionPreviewGeometry.bounds(TankEvolution.BASIC)
        assertEquals(0f,b.fit(0f,100f).radius,0f)
        assertEquals(0f,b.fit(100f,0f).radius,0f)
    }
}
