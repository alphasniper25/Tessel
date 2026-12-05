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
            TankEvolution.FOCUS->parallel(listOf(-.42f,0f,.42f),listOf(1.68f,1.93f,1.68f),.25f)
            TankEvolution.QUAD_GUARD->parallel(listOf(-.54f,-.18f,.18f,.54f),listOf(1.44f,1.65f,1.65f,1.44f),.24f)
            TankEvolution.QUAD->fan(4,f.spread,1.55f,.26f)
            TankEvolution.FAN->fan(3,f.spread,1.52f,.30f)
            TankEvolution.CROSSFIRE->radial(4,1.58f,.33f)
            TankEvolution.TEMPEST->fan(8,f.spread,1.65f,.20f)
            TankEvolution.MACHINE->single(1.30f,.40f,.72f)
            TankEvolution.MINIGUN->single(1.74f,.43f,.64f)
            TankEvolution.SUPPRESSOR->single(1.83f,.55f,.42f)
            TankEvolution.GATLING->fan(2,f.spread,1.65f,.31f)
            TankEvolution.DESTROYER->single(1.43f,.92f,.92f)
            TankEvolution.ANNIHILATOR->single(1.65f,1.16f,1.16f)
            TankEvolution.ARTILLERY->parallel(listOf(-.37f,.37f),listOf(1.61f,1.61f),.55f)
            TankEvolution.SNIPER->single(2.0f,.40f)
            TankEvolution.ASSASSIN->single(2.3f,.33f)
            TankEvolution.RANGER->single(2.5f,.30f)
            TankEvolution.MARKSMAN->single(2.0f,.46f)
            TankEvolution.PRISM->single(2.6f,.40f,.27f)
            TankEvolution.OVERSEER,TankEvolution.OVERLORD,TankEvolution.SWARM,TankEvolution.MOTHERSHIP,TankEvolution.DREADNOUGHT->
                when (f) {
                    TankEvolution.MOTHERSHIP -> radial(24,1.55f,.14f,PI.toFloat()/24)
                    TankEvolution.OVERSEER -> radial(4,1.55f,.30f,PI.toFloat()/4)
                    TankEvolution.OVERLORD -> radial(6,1.55f,.30f,PI.toFloat()/6)
                    else -> radial(8,1.55f,.20f,PI.toFloat()/8)
                }
            TankEvolution.RAMMER,TankEvolution.SMASHER,TankEvolution.FORTRESS,TankEvolution.SPIKE,TankEvolution.BLITZ,TankEvolution.LANDMINE,TankEvolution.GUARDIAN->none
        }
    }
    /** Actual projectile size; cannon shells have a larger native caliber. */
    fun baseRadius(frame:TankEvolution):Float=Balance.BULLET_RADIUS*when(frame){
        TankEvolution.DESTROYER->1.65f
        TankEvolution.ANNIHILATOR->2f
        TankEvolution.ARTILLERY->1.45f
        else->1f
    }
    const val FOCUS_DISTANCE=13f // hull radii ahead of centre
    private fun parallelFrame(frame:TankEvolution)=frame==TankEvolution.TWIN||frame==TankEvolution.TRIPLET||
        frame==TankEvolution.FOCUS||frame==TankEvolution.QUAD_GUARD||frame==TankEvolution.ARTILLERY
    // Exact caliber cache per thread. Bounded even in long developer sessions.
    private val cache=ThreadLocal.withInitial{object:LinkedHashMap<Long,List<BarrelMount>>(64,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Long,List<BarrelMount>>?)=size>256
    }}
    private fun raw(frame:TankEvolution,volley:Int)=if(frame==TankEvolution.BASIC)legacyBasic[volley.coerceIn(1,9)-1] else templates[frame.ordinal]
    /** Barrel reach and spacing belong to the chassis. Caliber only thickens the sleeve. */
    fun mounts(frame:TankEvolution,volley:Int=frame.barrels,projectileRadius:Float=baseRadius(frame)):List<BarrelMount> {
        val base = raw(frame,volley)
        if (frame.drones || frame.melee) return base
        val native = baseRadius(frame)
        val radius = projectileRadius.takeIf { it.isFinite() && it > 0f } ?: native
        val widthScale = (1f + .2f * (radius/native - 1f)).coerceIn(1f,1.30f)
        if (widthScale == 1f && frame != TankEvolution.FOCUS) return base
        val key = (frame.ordinal.toLong() shl 40) or (base.size.toLong() shl 32) or widthScale.toBits().toLong()
        return cache.get().getOrPut(key) {
            base.map { mount ->
                val angle = if (frame == TankEvolution.FOCUS) atan2(-mount.rootY,FOCUS_DISTANCE-mount.rootX) else mount.angle
                mount.copy(angle=angle,width=mount.width*widthScale,tipWidth=mount.tipWidth*widthScale)
            }
        }
    }

    /** Radius of the bright projectile core in world units. Collision keeps the full upgraded radius. */
    fun shotArtRadius(frame:TankEvolution,physicalRadius:Float):Float {
        val native = baseRadius(frame)
        val radius = physicalRadius.takeIf { it.isFinite() && it > 0f } ?: native
        val limit = when {
            frame.laser -> .64f
            frame.heavyCannon -> .54f
            else -> .35f
        } * Balance.PLAYER_RADIUS
        return (min(radius,native)*.70f + max(0f,radius-native)*.22f).coerceAtMost(limit)
    }
    fun projectileMounts(frame:TankEvolution,volley:Int=frame.barrels,projectileRadius:Float=baseRadius(frame)):List<BarrelMount> =
        if(frame.drones||frame.melee)none else mounts(frame,volley,projectileRadius)
    fun usesYoke(frame:TankEvolution)=parallelFrame(frame)

    fun pattern(frame:TankEvolution):String=when(frame){
        TankEvolution.TWIN,TankEvolution.TRIPLET,TankEvolution.QUAD_GUARD,TankEvolution.ARTILLERY->"Parallel"
        TankEvolution.FOCUS->"Converging triple"
        TankEvolution.GATLING->"Outward rapid fire"
        TankEvolution.QUAD,TankEvolution.FAN,TankEvolution.TEMPEST->"Angled fan"
        TankEvolution.CROSSFIRE->"Four directions"
        else->if(frame.drones)"Radial drone launch ports" else if(frame.melee)"No barrels" else "Single forward barrel"
    }
}
