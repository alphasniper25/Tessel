package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class SpecialistProgressionTest{
    @Test fun sharedCriticalCardsAndSpecialistCannonCardsApplyToCorrectFrames(){
        for(f in TankEvolution.entries){
            val p=PlayerState().apply{reset(1);evolution[0]=f}
            assertEquals(f.label,!f.melee,Upgrades.offered(Upgrades.CRITICAL_CHANCE,f))
            assertEquals(f.label,!f.melee,Upgrades.offered(Upgrades.CRITICAL_DAMAGE,f))
            assertEquals(f.label,f.heavyCannon,Upgrades.offered(Upgrades.CANNON_CYCLE,f))
            val old=p.fireRate(0)
            if(f.precisionCrit){p.levels[0][Upgrades.CRITICAL_CHANCE]=5;p.levels[0][Upgrades.CRITICAL_DAMAGE]=5;assertEquals(.27f,p.criticalChance(0),.001f);assertEquals(2.5f,p.criticalMultiplier(0),.001f)}
            else if(!f.melee){assertEquals(.05f,p.criticalChance(0),.001f);assertEquals(1.5f,p.criticalMultiplier(0),.001f);p.levels[0][Upgrades.CRITICAL_CHANCE]=5;p.levels[0][Upgrades.CRITICAL_DAMAGE]=5;assertEquals(.20f,p.criticalChance(0),.001f);assertEquals(2.25f,p.criticalMultiplier(0),.001f)}
            else assertEquals(0f,p.criticalChance(0),.001f)
            if(f.heavyCannon){p.levels[0][Upgrades.CANNON_CYCLE]=3;assertEquals(old*1.24f,p.fireRate(0),.001f)}
        }
    }
    @Test fun sharedCriticalRanksProduceActualGunAndDroneCriticalHits(){
        for(frame in listOf(TankEvolution.BASIC,TankEvolution.DREADNOUGHT,TankEvolution.RANGER)){
            val w=World(seed=113);w.spawning=false
            val p=w.players;p.evolution[0]=frame
            p.levels[0][Upgrades.CRITICAL_CHANCE]=5;p.levels[0][Upgrades.CRITICAL_DAMAGE]=5
            val j=w.spawnEnemy(Bestiary.SLAB,500f,500f)
            w.enemies.hp[j]=100000f;w.enemies.maxHp[j]=100000f
            var normal=0;var crit=0
            repeat(128){
                val before=w.enemies.hp[j]
                w.damageEnemy(j,10f,1f,0f,0,projectile=!frame.drones,drone=frame.drones)
                val damage=before-w.enemies.hp[j]
                if(kotlin.math.abs(damage-10f)<.02f)normal++
                else{assertEquals(10f*p.criticalMultiplier(0),damage,.02f);crit++}
            }
            assertTrue(frame.label,normal>0&&crit>0)
        }
    }
    @Test fun allFramesRegenerateAndSalvagerIsEconomyOnly(){
        val p=PlayerState().apply{reset(1)}
        for(f in TankEvolution.entries){p.evolution[0]=f;assertTrue(p.regenIntervalTicks(0)>0)}
        p.perks[0]=1 shl Perks.SIPHON;assertEquals(.15f,p.wealth(0),.001f)
    }
}
