package dev.david.tessel.core.content

import kotlin.math.*

/** Normalized to hull radius. One authored mount supplies the visible barrel,
 * its exact muzzle centre and the actual shot direction. Cached, immutable
 * lists; neither rendering nor firing constructs geometry every frame. */
data class BarrelMount(
    val rootX:Float,val rootY:Float,val angle:Float,val length:Float,
    val width:Float,val tipWidth:Float=width,
){
    val dx=cos(angle);val dy=sin(angle)
    val tipX=rootX+dx*length;val tipY=rootY+dy*length
    fun muzzleX(ax:Float,ay:Float)=ax*tipX-ay*tipY
    fun muzzleY(ax:Float,ay:Float)=ay*tipX+ax*tipY
    fun directionX(ax:Float,ay:Float)=ax*dx-ay*dy
    fun directionY(ax:Float,ay:Float)=ay*dx+ax*dy
}

object TankWeaponGeometry {
    private val none=emptyList<BarrelMount>()
    private fun single(tip:Float,width:Float,tipWidth:Float=width)=
        listOf(BarrelMount(.20f,0f,0f,tip-.20f,width,tipWidth))
    private fun parallel(offsets:List<Float>,tips:List<Float>,width:Float)=
        offsets.mapIndexed{k,y->BarrelMount(.10f,y,0f,tips[k]-.10f,width)}
    private fun fan(n:Int,step:Float,tip:Float,width:Float)=List(n){k->
        val a=(k-(n-1)*.5f)*step
        BarrelMount(.25f*cos(a),.25f*sin(a),a,tip-.25f,width)
    }
    private fun radial(n:Int,tip:Float,width:Float,phase:Float=0f)=List(n){k->
        val a=phase+k*2f*PI.toFloat()/n
        BarrelMount(.28f*cos(a),.28f*sin(a),a,tip-.28f,width)
    }
    private val legacyBasic=Array(9){i->if(i==0)single(1.30f,.50f) else fan(i+1,minOf(.27f,1.9f/i),1.45f,if(i<4).26f else .17f)}
    private val templates=Array(TankEvolution.entries.size){i->
        val f=TankEvolution.entries[i]
        when(f){
            TankEvolution.BASIC->legacyBasic[0]
            TankEvolution.TWIN->parallel(listOf(-.32f,.32f),listOf(1.48f,1.48f),.34f)
            TankEvolution.TRIPLET->parallel(listOf(-.43f,0f,.43f),listOf(1.42f,1.68f,1.42f),.28f)
            TankEvolution.FOCUS->parallel(listOf(-.38f,0f,.38f),listOf(1.68f,1.93f,1.68f),.25f)
            TankEvolution.QUAD_GUARD->parallel(listOf(-.54f,-.18f,.18f,.54f),listOf(1.44f,1.65f,1.65f,1.44f),.24f)
            TankEvolution.QUAD->fan(4,.32f,1.55f,.26f)
            TankEvolution.FAN->fan(3,.45f,1.52f,.30f)
            TankEvolution.CROSSFIRE->radial(4,1.58f,.33f)
            TankEvolution.TEMPEST->fan(8,.28f,1.65f,.20f)
            TankEvolution.MACHINE->single(1.30f,.40f,.72f)
            TankEvolution.MINIGUN->single(1.74f,.43f,.64f)
            TankEvolution.SUPPRESSOR->single(1.83f,.55f,.42f)
            TankEvolution.GATLING->parallel(listOf(-.31f,.31f),listOf(1.65f,1.65f),.31f)
            TankEvolution.DESTROYER->single(1.43f,.92f,.92f)
            TankEvolution.ANNIHILATOR->single(1.65f,1.16f,1.16f)
            TankEvolution.ARTILLERY->parallel(listOf(-.37f,.37f),listOf(1.61f,1.61f),.55f)
            TankEvolution.SNIPER->single(2.0f,.40f)
            TankEvolution.ASSASSIN->single(2.3f,.33f)
            TankEvolution.RANGER->single(2.5f,.30f)
            TankEvolution.MARKSMAN->single(2.0f,.46f)
            TankEvolution.PRISM->single(2.6f,.40f,.27f)
            TankEvolution.OVERSEER,TankEvolution.OVERLORD,TankEvolution.SWARM,TankEvolution.MOTHERSHIP,TankEvolution.DREADNOUGHT->
                radial(f.droneSpec!!.cap,1.55f,if(f.droneSpec!!.cap>6).20f else .30f,PI.toFloat()/f.droneSpec!!.cap)
            TankEvolution.RAMMER,TankEvolution.SMASHER,TankEvolution.FORTRESS,TankEvolution.SPIKE,TankEvolution.BLITZ,TankEvolution.LANDMINE,TankEvolution.GUARDIAN->none
        }
    }
    /** Drones expose physical launch ports, not projectile barrels. */
    fun mounts(frame:TankEvolution,volley:Int=frame.barrels):List<BarrelMount> =
        if(frame==TankEvolution.BASIC)legacyBasic[volley.coerceIn(1,9)-1] else templates[frame.ordinal]
    fun projectileMounts(frame:TankEvolution,volley:Int=frame.barrels):List<BarrelMount> =
        if(frame.drones||frame.melee)none else mounts(frame,volley)

    fun pattern(frame:TankEvolution):String=when(frame){
        TankEvolution.TWIN,TankEvolution.TRIPLET,TankEvolution.FOCUS,TankEvolution.QUAD_GUARD,TankEvolution.GATLING,TankEvolution.ARTILLERY->"Parallel"
        TankEvolution.QUAD,TankEvolution.FAN,TankEvolution.TEMPEST->"Angled fan"
        TankEvolution.CROSSFIRE->"Four directions"
        else->if(frame.drones)"Radial drone launch ports" else if(frame.melee)"No barrels" else "Single forward barrel"
    }
}
