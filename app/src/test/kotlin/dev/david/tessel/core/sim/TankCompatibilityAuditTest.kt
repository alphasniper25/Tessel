package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class TankCompatibilityAuditTest{
    @Test fun everyFrameOfferHasCompatibleUsefulEffectsAndExactPurchaseForecast(){
        for(f in TankEvolution.entries)for(id in 0 until Upgrades.count){
            if(!Upgrades.offered(id,f))continue
            val w=World(seed=91L+f.ordinal);w.skipTo(27);w.devSetFrame(f)
            val p=w.players;p.coins[0]=1000000;p.missionMask[0]=UpgradeOffers.LEGACY_MASK
            w.devOpenShop();w.shop.devReward(w,dev.david.tessel.core.dev.DevReward.NONE)
            val rarity=UpgradeOffers.referenceRarity(id)?:CardRarity.RARE
            w.shop.devStock(w,listOf(CardCode.pack(id,rarity),-1,-1))
            assertEquals(id,w.shop.item(0,0))
            val n=w.shop.levelsBought(w,0,0)
            if(n<=0){assertFalse(w.shop.canBuy(w,0,0));continue}
            val data=w.shop.abilityData(w,0)
            assertTrue("${f.label} / ${Upgrades.cardName(id,f)}",w.shop.buy(w,0,0))
            val after=w.shop.abilityData(w,0)
            var changed=false
            for(k in TankMetric.entries){
                val a=data.metrics[k.ordinal];val b=after.metrics[k.ordinal];val preview=data.forecasts[0][k.ordinal]
                if(b.isFinite()){
                    assertEquals("${f.label} / $id / $k",preview,b,.001f)
                    if(!a.isFinite()||abs(a-b)>.0001f)changed=true
                }
            }
            assertTrue("No stat effect for ${f.label} / $id",changed)
        }
    }

    @Test fun normalTankNeverGetsRetaliationFromMixedHullOrLegacyRank(){
        for(f in TankEvolution.entries){
            val p=PlayerState().apply{reset(1);evolution[0]=f}
            p.levels[0][Upgrades.TITAN_PLATING]=1
            p.levels[0][Upgrades.RAM_DAMAGE]=3
            assertEquals(f.label,f.melee,Upgrades.offered(Upgrades.RAM_DAMAGE,f))
            assertEquals(f.label,if(f.melee)CardFamily.RAM else CardFamily.HEALTH,Upgrades.family(Upgrades.TITAN_PLATING,f))
            if(!f.melee){
                assertEquals(0f,p.ramDamage(0),0f)
                assertFalse(Upgrades.cardBlurb(Upgrades.TITAN_PLATING,1,f).contains("retaliation",ignoreCase=true))
            }
        }
    }
    @Test fun cappedShieldDoesNotSellUselessRanks(){
        val p=PlayerState().apply{reset(1);evolution[0]=TankEvolution.BLITZ}
        p.levels[0][Upgrades.SHIELD_RECHARGE]=4
        assertEquals(30,p.shieldTicks(0))
        assertEquals(0,p.usefulCardLevels(0,Upgrades.SHIELD_RECHARGE,3))
    }
    @Test fun oldIncompatibleRanksRefundOnceWithoutRemovingConvertedDroneRanks(){
        val w=World(seed=9);w.players.coins[0]=20
        val cp=w.capture()
        cp.levels[0][Upgrades.RAM_DAMAGE]=3;cp.upgradeSpent[0][Upgrades.RAM_DAMAGE]=90
        cp.levels[0][Upgrades.TITAN_PLATING]=1;cp.upgradeSpent[0][Upgrades.TITAN_PLATING]=120
        w.restore(Checkpoint.read(cp.write())!!,9L){true}
        assertEquals(110,w.players.coins[0]);assertEquals(0,w.players.levels[0][Upgrades.RAM_DAMAGE])
        assertEquals(1,w.players.levels[0][Upgrades.TITAN_PLATING])
        w.restore(Checkpoint.read(w.capture().write())!!,10L){true}
        assertEquals(110,w.players.coins[0])
        val drone=w.capture();drone.evolution[0]=TankEvolution.OVERSEER
        drone.levels[0][Upgrades.PIERCE]=2;drone.levels[0][Upgrades.CALIBER]=3
        w.restore(Checkpoint.read(drone.write())!!,11L){true}
        assertEquals(2,w.players.levels[0][Upgrades.PIERCE]);assertEquals(3,w.players.levels[0][Upgrades.CALIBER])
    }
}
