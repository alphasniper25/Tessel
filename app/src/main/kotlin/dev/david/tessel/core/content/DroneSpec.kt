package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B
/** Trial balance templates. All caps count actual living units, not emitters. */
data class DroneSpec(val cap:Int,val hp:Int,val respawn:Float,val speed:Float,val reach:Float,val orbit:Float,val contact:Float,val impact:Float)
private val overseer=B.Tanks.Drones.OVERSEER.let { DroneSpec(it.cap, it.hp, it.respawn, it.speed, it.reach, it.orbit, it.contact, it.impact) }
private val overlord=B.Tanks.Drones.OVERLORD.let { DroneSpec(it.cap, it.hp, it.respawn, it.speed, it.reach, it.orbit, it.contact, it.impact) }
private val swarm=B.Tanks.Drones.SWARM.let { DroneSpec(it.cap, it.hp, it.respawn, it.speed, it.reach, it.orbit, it.contact, it.impact) }
private val mothership=B.Tanks.Drones.MOTHERSHIP.let { DroneSpec(it.cap, it.hp, it.respawn, it.speed, it.reach, it.orbit, it.contact, it.impact) }
private val dreadnought=B.Tanks.Drones.DREADNOUGHT.let { DroneSpec(it.cap, it.hp, it.respawn, it.speed, it.reach, it.orbit, it.contact, it.impact) }
val TankEvolution.droneSpec:DroneSpec? get()=when(this){TankEvolution.OVERSEER->overseer;TankEvolution.OVERLORD->overlord;TankEvolution.SWARM->swarm;TankEvolution.MOTHERSHIP->mothership;TankEvolution.DREADNOUGHT->dreadnought;else->null}
