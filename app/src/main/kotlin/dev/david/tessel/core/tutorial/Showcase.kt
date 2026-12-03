package dev.david.tessel.core.tutorial

import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.World

/** Host-authoritative, loaned builds. The same three presets are available to a fresh profile. */
enum class Showcase(val frame:TankEvolution,val specialty:Int,val hint:String) {
    CANNON(TankEvolution.ANNIHILATOR,Upgrades.CALIBER,"Aim the heavy shells. Tap the ability between volleys."),
    FLEET(TankEvolution.MOTHERSHIP,Upgrades.DRONE_POWER,"Aim to direct your fleet. Guard drones intercept incoming shots."),
    RAIL(TankEvolution.PRISM,Upgrades.PIERCE,"Line up a piercing shot, then tap the rail ability.");

    fun equip(w:World,p:Int) {
        val pl=w.players
        pl.maxHp[p]+=frame.hullBonus+6
        pl.hp[p]=pl.maxHp[p]
        pl.evolution[p]=frame
        pl.techniquePreview[p]=true
        for(id in intArrayOf(Upgrades.DAMAGE,Upgrades.FIRE_RATE,specialty))
            pl.levels[p][id]=minOf(3,Upgrades.of(id).maxLevel)
    }
}
