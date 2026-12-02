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
                radial(if(f==TankEvolution.MOTHERSHIP)24 else f.droneSpec!!.cap,1.55f,if(f==TankEvolution.MOTHERSHIP).14f else if(f.droneSpec!!.cap>6).20f else .30f,PI.toFloat()/f.droneSpec!!.cap)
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
    /** Hull-local scalable mounts. Width includes the projectile plus a wall;
     * multi-barrel turrets use a shared hull-mounted transverse yoke. */
    fun mounts(frame:TankEvolution,volley:Int=frame.barrels,projectileRadius:Float=baseRadius(frame)):List<BarrelMount>{
        val base=raw(frame,volley)
        if(frame.drones||frame.melee)return base
        val radius=projectileRadius.takeIf{it.isFinite()&&it>0f}?:baseRadius(frame)
        val n=base.size
        val key=(frame.ordinal.toLong() shl 40) or (n.toLong() shl 32) or (radius.toBits().toLong() and 0xffffffffL)
        val c=cache.get()
        return c.getOrPut(key){
            val diameter=2f*radius/Balance.PLAYER_RADIUS
            val minimum=diameter*1.10f
            val widths=base.map{max(it.width,minimum)}
            val tips=base.map{max(it.tipWidth,minimum)}
            val growth=(radius/baseRadius(frame)-1f).coerceAtLeast(0f)
            if(parallelFrame(frame)){
                val step=max(base.zipWithNext().maxOfOrNull{(a,b)->abs(b.rootY-a.rootY)}?:0f,
                    max(widths.maxOrNull()?:minimum,tips.maxOrNull()?:minimum)+.10f)
                base.mapIndexed{k,m->
                    val tip=m.length+.22f*growth
                    // Outer Focus barrels point toward one common aim point.
                    // Enlarge the root spacing slightly to keep the muzzles distinct.
                    val y=(k-(n-1)*.5f)*step*(if(frame==TankEvolution.FOCUS)1.22f else 1f)
                    val a=if(frame==TankEvolution.FOCUS)atan2(-y,FOCUS_DISTANCE-m.rootX) else 0f
                    BarrelMount(m.rootX,y,a,tip,widths[k],tips[k])
                }
            }else if(n>1){
                // Fanned/radial mounts are rooted in the hull. Extend their
                // tips as caliber grows so neighboring muzzle faces stay apart.
                val step=abs(base[1].angle-base[0].angle)
                val clearance=(tips.maxOrNull()?:minimum)+.08f
                val reach=clearance/(2f*sin(step*.5f).coerceAtLeast(.10f))
                base.mapIndexed{k,m->
                    val root=hypot(m.rootX,m.rootY)
                    // Tempest has symmetric stepped banks rather than eight
                    // uniformly extended barrels. Neighboring shells still
                    // have room at their muzzles even at maximum caliber.
                    val distance=if(frame==TankEvolution.TEMPEST){
                        val bank=min(k,n-1-k)
                        val short=max(m.length+root+.14f*growth,clearance/(2f*sin(step).coerceAtLeast(.10f))+.10f)
                        when{
                            bank==n/2-1->reach
                            bank%2==0->short
                            else->max(short+clearance+.06f,reach*.74f)
                        }
                    }else reach
                    val length=max(m.length+.22f*growth,distance-root)
                    BarrelMount(m.rootX,m.rootY,m.angle,length,widths[k],tips[k])
                }
            }else base.mapIndexed{k,m->
                val length=if(frame.heavyCannon)max(m.length+.30f*growth,tips[k]*.90f) else m.length+.30f*growth
                BarrelMount(m.rootX,m.rootY,m.angle,length,widths[k],tips[k])
            }
        }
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
