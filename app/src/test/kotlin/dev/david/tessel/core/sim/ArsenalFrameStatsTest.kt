package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.*
import org.junit.Assert.*
import org.junit.Test

class ArsenalFrameStatsTest {
    @Test fun allThirtyThreeFramesUseTheSameFourCalloutsAndCorrectCombatStats(){
        assertEquals(33,TankEvolution.entries.size)
        for(frame in TankEvolution.entries){
            val spec=ArsenalFrameStats.forFrame(frame)
            val p=PlayerState().apply{reset(1);evolution[0]=frame}
            val main=spec.primary.associate{it.label to it.value}
            val detail=spec.secondary.associate{it.label to it.value}
            assertEquals(frame.label,4,main.size)
            assertEquals(Balance.PLAYER_HP+frame.hullBonus,main.getValue("Base HP").toInt())
            assertEquals(p.moveSpeed(0),main.getValue("Movement").substringBefore(" ").toFloat(),.011f)
            if(frame.drones){
                val d=frame.droneSpec!!
                assertEquals(p.damage(0)*d.impact,main.getValue("Drone impact").toFloat(),.011f)
                assertEquals(d.cap,detail.getValue("Drone capacity").substringBefore(" ").toInt())
                assertEquals(d.hp,detail.getValue("Drone health").substringBefore(" ").toInt())
                assertTrue("Bullet damage" !in main && "Barrels" !in detail)
                assertEquals(p.droneReplacementTicks(0)/TICK_HZ.toFloat(),main.getValue("Replacement").substringBefore(" ").toFloat(),.011f)
            }else if(frame.melee){
                assertEquals(p.ramStrikeDamage(0),main.getValue("Ram impact").toFloat(),.011f)
                assertEquals(p.shieldTicks(0)/TICK_HZ.toFloat(),main.getValue("Shield recharge").substringBefore(" ").toFloat(),.011f)
                assertEquals(p.ramReach(0),detail.getValue("Ram reach").substringBefore(" ").toFloat(),.011f)
                val shell = RamGeometry.weapon(frame)?.centered == true
                assertEquals(2f*(if(shell) RamGeometry.outer(frame,p.ramRadius(0)) else p.ramRadius(0)),
                    detail.getValue(if(shell)"Ram shell diameter" else "Ram head diameter").substringBefore(" ").toFloat(),.011f)
                assertTrue("Bullet damage" !in main && "Barrels" !in detail)
                assertTrue("Drone capacity" !in detail)
            }else{
                assertEquals(p.damage(0),main.getValue("Bullet damage").toFloat(),.011f)
                assertEquals(p.damagePerSecond(0),main.getValue("Damage per second").toFloat(),.011f)
                assertEquals(p.volley(0),detail.getValue("Barrels").toInt())
                assertTrue("Drone capacity" !in detail && "Ram impact" !in main)
            }
            if(frame.secret)assertEquals("Clear stage 35 as Basic",detail["Unlock"])
            assertTrue(spec.limitation.isNotBlank())
        }
    }

    @Test fun trainingStatsMatchDifficultyClassAndEquippedGear() {
        val frame = TankEvolution.OVERSEER
        val character = CharacterDef.VANGUARD
        val difficulty = Difficulty.EASY
        val loadout = ArsenalLoadout(listOf(ArsenalItem(1, ArsenalArchetype.FLEET_MODULE, ArsenalRarity.RARE, 6)))
        val player = PlayerState().apply {
            reset(1, difficulty.bonusHp)
            chooseCharacter(0, character, difficulty.bonusHp)
            evolution[0] = frame
            maxHp[0] += frame.hullBonus
            hp[0] = maxHp[0]
            applySoloArsenal(loadout, newRun = true)
        }
        val stats = ArsenalFrameStats.forFrame(frame, character = character, equipment = loadout, difficulty = difficulty)
        val primary = stats.primary.associate { it.label to it.value }
        assertEquals(player.maxHp[0], primary.getValue("Base HP").toInt())
        assertEquals(player.droneImpact(0), primary.getValue("Drone impact").toFloat(), .011f)
        assertEquals(player.moveSpeed(0), primary.getValue("Movement").substringBefore(" ").toFloat(), .011f)
        assertNotEquals(ArsenalFrameStats.forFrame(frame).primary, stats.primary)
    }
}
