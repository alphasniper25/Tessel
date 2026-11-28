package dev.david.tessel.core.content
/** Trial balance templates. All caps count actual living units, not emitters. */
data class DroneSpec(val cap:Int,val hp:Int,val respawn:Float,val speed:Float,val reach:Float,val orbit:Float,val contact:Float,val impact:Float)
private val overseer=DroneSpec(4,3,.78f,285f,340f,65f,.52f,4.745f)
private val overlord=DroneSpec(6,4,.83f,305f,355f,78f,.46f,5.85f)
private val swarm=DroneSpec(8,2,.62f,365f,335f,90f,.42f,7.15f)
private val mothership=DroneSpec(8,6,.57f,335f,410f,98f,.36f,7.15f)
private val dreadnought=DroneSpec(8,7,.44f,375f,465f,106f,.35f,8.58f)
val TankEvolution.droneSpec:DroneSpec? get()=when(this){TankEvolution.OVERSEER->overseer;TankEvolution.OVERLORD->overlord;TankEvolution.SWARM->swarm;TankEvolution.MOTHERSHIP->mothership;TankEvolution.DREADNOUGHT->dreadnought;else->null}
