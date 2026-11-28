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
    @Test fun allFramesRegenerateAndSalvagerIsEconomyOnly(){
        val p=PlayerState().apply{reset(1)}
        for(f in TankEvolution.entries){p.evolution[0]=f;assertTrue(p.regenSeconds(0)>0)}
        p.perks[0]=1 shl Perks.SIPHON;assertEquals(.15f,p.wealth(0),.001f)
    }
}
