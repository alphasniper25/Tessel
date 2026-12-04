package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test

class FrameCardBalanceTest {
    @Test fun allFramesUseCompatibleNamesAndDamageRanks(){
        assertEquals(33,TankEvolution.entries.size)
        for(frame in TankEvolution.entries){
            val p=PlayerState().apply{reset(1);evolution[0]=frame}
            val base=when{frame.drones->p.droneImpact(0);frame.melee->p.ramDamage(0);else->p.damage(0)}
            assertTrue(frame.label,Upgrades.offered(Upgrades.DAMAGE,frame))
            assertEquals(frame.label,frame.melee,Upgrades.offered(Upgrades.RAM_DAMAGE,frame))
            p.levels[0][Upgrades.DAMAGE]=2
            val boosted=when{frame.drones->p.droneImpact(0);frame.melee->p.ramDamage(0);else->p.damage(0)}
            assertEquals(frame.label,base*1.3f,boosted,.001f)
            if(frame.drones){
                assertEquals("Damage",Upgrades.cardName(Upgrades.DAMAGE,frame))
                assertFalse(Upgrades.cardBlurb(Upgrades.DAMAGE,2,frame).contains("bullet"))
                assertTrue(Upgrades.offered(Upgrades.PIERCE,frame));assertTrue(Upgrades.offered(Upgrades.CALIBER,frame))
                assertEquals("Penetration",Upgrades.cardName(Upgrades.PIERCE,frame))
                p.levels[0][Upgrades.PIERCE]=2;p.levels[0][Upgrades.CALIBER]=2
                assertEquals(3,p.droneTargets(0));assertEquals(DroneWing.RADIUS*1.3f*(if(frame==TankEvolution.MOTHERSHIP).53f else 1f),p.droneRadius(0),.001f)
                p.levels[0][Upgrades.DRONE_POWER]=2
                assertEquals(boosted*1.2f,p.droneImpact(0),.001f)
                val range=p.droneCommandRange(0);p.levels[0][Upgrades.RANGE]=1
                assertEquals(range*1.06f,p.droneCommandRange(0),.001f)
                val interval=p.droneReplacementTicks(0);p.levels[0][Upgrades.FIRE_RATE]=1
                assertTrue(p.droneReplacementTicks(0)<interval)
                assertFalse(Upgrades.offered(Upgrades.SHIELD_RECHARGE,frame))
            }else if(frame.melee){
                assertEquals("Ram Impact",Upgrades.cardName(Upgrades.DAMAGE,frame))
                assertTrue(p.shieldTicks(0)>=45)
                for(id in listOf(Upgrades.FIRE_RATE,Upgrades.RANGE,Upgrades.PIERCE,Upgrades.CALIBER,Upgrades.DRONE_POWER,Upgrades.DRONE_RELAY,Upgrades.PHASE_CAPACITOR,Upgrades.CORE_BREAKER))assertFalse("${frame.label}: $id",Upgrades.offered(id,frame))
                assertTrue(Upgrades.offered(Upgrades.SHIELD_RECHARGE,frame))
            }else{
                assertEquals("Damage",Upgrades.cardName(Upgrades.DAMAGE,frame))
                assertFalse(Upgrades.offered(Upgrades.DRONE_POWER,frame))
                assertFalse(Upgrades.offered(Upgrades.SHIELD_RECHARGE,frame))
            }
        }
    }
    @Test fun allFrameShopRollsHaveRealCompatibleCards(){
        for(frame in TankEvolution.entries){
            val w=World(seed=88L+frame.ordinal);w.reset(seed=88L+frame.ordinal);w.skipTo(27)
            w.devSetFrame(frame);w.players.coins[0]=1000000;w.players.missionMask[0]=UpgradeOffers.LEGACY_MASK
            w.devOpenShop();w.shop.devReward(w,dev.david.tessel.core.dev.DevReward.NONE)
            repeat(30){
                val ids=(0 until SHOP_SLOTS).map{w.shop.item(0,it)}
                assertEquals(3,ids.toSet().size)
                for(id in ids)assertTrue("${frame.label}: $id",Upgrades.offered(id,frame))
                assertTrue(w.shop.reroll(w,0))
            }
        }
    }
    @Test fun cappedDroneAndMeleeRegenerationRanksCannotBeSold(){
        val p=PlayerState().apply{reset(1);evolution[0]=TankEvolution.DREADNOUGHT;character[0]=CharacterDef.RAM}
        p.levels[0][Upgrades.RANGE]=10;p.levels[0][Upgrades.FIRE_RATE]=10
        assertEquals(0,p.usefulCardLevels(0,Upgrades.RANGE,1))
        assertEquals(0,p.usefulCardLevels(0,Upgrades.FIRE_RATE,1))
        p.evolution[0]=TankEvolution.RAMMER
        assertEquals(2,p.usefulCardLevels(0,Upgrades.REGEN,3))
        p.levels[0][Upgrades.REGEN]=2
        assertEquals(0,p.usefulCardLevels(0,Upgrades.REGEN,1))
    }
    @Test fun meleeShieldStillProtectsAtRestButOnlyApproachingDealsImpact(){
        for(frame in TankEvolution.entries.filter{it.melee}){
            val w=World(seed=42);w.reset(seed=42);w.spawning=false;w.devSetFrame(frame)
            val p=w.players
            fun enemy(dx:Float):Int{
                val j=w.spawnEnemy(Bestiary.SLAB,p.x[0]+dx,p.y[0])
                w.enemies.hp[j]=10000f;w.enemies.maxHp[j]=10000f;return j
            }
            var j=enemy(25f);val hp=p.hp[0]
            w.hurtPlayer(0,Cause.touch(Bestiary.SLAB))
            assertTrue(p.hp[0] in 1 until hp);assertEquals(10000f,w.enemies.hp[j],.001f)
            assertTrue(p.shieldCooldown[0]>0)
            w.enemies.clear();p.invuln[0]=0;p.shieldCooldown[0]=0
            val inputs=Array(MAX_PLAYERS){PlayerInput()};inputs[0].moveX=1f
            w.step(inputs);j=enemy(-25f)
            assertTrue(p.ramMoving(0))
            w.hurtPlayer(0,Cause.touch(Bestiary.SLAB))
            assertEquals(10000f,w.enemies.hp[j],.001f)
            w.enemies.clear();p.invuln[0]=0;p.shieldCooldown[0]=0
            w.step(inputs);j=enemy(25f)
            w.hurtPlayer(0,Cause.touch(Bestiary.SLAB))
            assertTrue(frame.label,w.enemies.hp[j]<10000f)
            w.enemies.clear();inputs[0].clear();w.step(inputs);assertFalse(p.ramMoving(0))
        }
    }
    @Test fun evolvingIntoDronesPreservesPurchasedDamage(){
        val w=World(seed=89);w.reset(seed=89);w.skipTo(15);w.devSetFrame(TankEvolution.SNIPER)
        w.players.levels[0][Upgrades.DAMAGE]=4;w.players.upgradeSpent[0][Upgrades.DAMAGE]=80
        w.players.levels[0][Upgrades.PIERCE]=2;w.players.upgradeSpent[0][Upgrades.PIERCE]=60
        w.players.levels[0][Upgrades.CALIBER]=3;w.players.upgradeSpent[0][Upgrades.CALIBER]=35
        w.devOpenShop();w.shop.devReward(w,dev.david.tessel.core.dev.DevReward.EVOLUTION)
        val slot=(0 until TankEvolution.REWARD_SLOTS).first{TankEvolution.fromReward(w.shop.rewardOffer(0,it))==TankEvolution.OVERSEER}
        assertTrue(w.shop.pickPerk(w,0,slot))
        assertEquals(4,w.players.levels[0][Upgrades.DAMAGE]);assertEquals(80,w.players.upgradeSpent[0][Upgrades.DAMAGE])
        assertEquals("Damage",Upgrades.cardName(Upgrades.DAMAGE,w.players.evolution[0]))
        assertEquals(2,w.players.levels[0][Upgrades.PIERCE]);assertEquals(60,w.players.upgradeSpent[0][Upgrades.PIERCE])
        assertEquals(3,w.players.levels[0][Upgrades.CALIBER]);assertEquals(35,w.players.upgradeSpent[0][Upgrades.CALIBER])
        assertEquals(3,w.players.droneTargets(0))
        assertEquals(DroneWing.RADIUS*1.45f,w.players.droneRadius(0),.001f)
    }
}
