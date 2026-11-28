package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class AbilityShopDataTest{
    @Test fun exactForecastAndPurchaseMatchAndWireRoundTrips(){
        for(f in TankEvolution.entries){
            val w=World(seed=23);w.devSetFrame(f);w.players.coins[0]=100000;w.devOpenShop()
            w.shop.devReward(w,dev.david.tessel.core.dev.DevReward.NONE)
            val damage=CardCode.pack(Upgrades.DAMAGE,CardRarity.RARE)
            w.shop.devStock(w,listOf(damage,-1,-1))
            val data=w.shop.abilityData(w,0)
            val before=data.metrics[TankMetric.DAMAGE.ordinal]
            val after=data.forecasts[0][TankMetric.DAMAGE.ordinal]
            assertTrue(after>before)
            assertEquals(0,w.players.levels[0][Upgrades.DAMAGE])
            val buf=ByteBuffer.allocate(2048).order(ByteOrder.LITTLE_ENDIAN);data.write(buf);buf.flip()
            val back=AbilityShopData.read(buf)
            assertArrayEquals(data.ranks,back.ranks)
            assertEquals(after,back.forecasts[0][TankMetric.DAMAGE.ordinal],.0001f)
            assertTrue(w.shop.buy(w,0,0))
            assertEquals(after,w.shop.abilityData(w,0).metrics[TankMetric.DAMAGE.ordinal],.0001f)
            assertEquals(3,w.players.levels[0][Upgrades.DAMAGE])
            for(id in 0 until Upgrades.count)if(data.caps[id]>=0)assertTrue(Upgrades.offered(id,f))
        }
    }
}
