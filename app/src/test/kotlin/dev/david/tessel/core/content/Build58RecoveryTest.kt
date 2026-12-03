package dev.david.tessel.core.content

import dev.david.tessel.core.net.CampaignMessage
import dev.david.tessel.core.sim.*
import dev.david.tessel.core.stats.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class Build58RecoveryTest {
    @Test fun actualBossDeathsSurviveWipeAndDuplicateReceipts(){
        var l=Ledger()
        val input=Array(MAX_PLAYERS){PlayerInput()};input[1].fire=true
        val log=Tally()
        repeat(10){n->
            val id=UUID(58,n+1L);check(l.campaign.begin(id))
            val w=World(seed=n.toLong()+1);w.reset(2,700+n.toLong());w.spawning=false
            w.onEncounter=log::see;w.onDefeat=log::defeat
            w.players.evolution[1]=listOf(TankEvolution.TWIN,TankEvolution.OVERSEER,TankEvolution.RAMMER)[n%3]
            val meter=CampaignProgress()
            repeat(if(n%2==0)180 else 1){meter.step(w,input,false,0)}
            val boss=w.spawnEnemy(Bestiary.GYRE,500f,200f);w.enemies.mode[boss]=3
            w.enemies.battlePhase[boss]=3
            w.enemies.phaseTicks[boss]=dev.david.tessel.core.balance.GameBalance.Enemies.Phases.actionTicks
            w.damageEnemy(boss,100000f,1f,0f,1)
            val ordinary=w.spawnEnemy(0,400f,150f)
            w.damageEnemy(ordinary,100000f,1f,0f,1)
            val partial=meter.receipt(w,id,1,false)!!
            assertEquals(2,partial.kills);assertEquals(1,partial.bosses);assertEquals(0,partial.xp)
            val wire=CampaignMessage(CampaignMessage.PARTIAL,id,seat=1,stage=partial.stage,frame=partial.frame.ordinal,kills=2,bosses=1)
            val decoded=CampaignMessage.read(wire.bytes())!!.receipt()
            assertEquals(partial,decoded);assertTrue(l.campaign.award(decoded,100));assertFalse(l.campaign.award(decoded,100))
            l=Ledger.read(l.write())!!
            assertFalse(l.campaign.award(decoded,101));assertNull(meter.receipt(w,id,0))
            if(n%2==0){
                val cleared=meter.receipt(w,id,1)!!
                assertTrue(l.campaign.award(cleared,100));assertFalse(l.campaign.award(cleared,100))
            }
            assertTrue(l.campaign.markEnded(id))
        }
        l.merge(log)
        assertEquals(10L,l.campaign.progress(TaskMetric.BOSSES,true,100))
        assertEquals(20L,l.campaign.progress(TaskMetric.KILLS,true,100))
        assertEquals(5L,l.campaign.progress(TaskMetric.STAGES,true,100))
        assertTrue(l.seen[Bestiary.GYRE]);assertEquals(1,l.firstStage[Bestiary.GYRE]);assertEquals(10,l.defeated[Bestiary.GYRE])
        assertEquals(10,l.defeated[0])
    }

    @Test fun hostFieldGuideReceiptsSurviveRestartReplayAndMalformedPackets(){
        val ledger=Ledger();val id=UUID(58,55);check(ledger.campaign.begin(id))
        val counts=dev.david.tessel.core.net.EncounterCounter()
        counts.observe(Bestiary.DOT,4);counts.observe(Bestiary.GYRE,4,true)
        val first=counts.report(id)!!
        val packet=dev.david.tessel.core.net.EncounterReport.read(first.bytes())!!
        assertTrue(ledger.campaign.encounters(packet,ledger))
        val restored=Ledger.read(ledger.write())!!
        assertFalse(restored.campaign.encounters(packet,restored))
        counts.observe(Bestiary.GYRE,4,true)
        assertTrue(restored.campaign.encounters(counts.report(id)!!,restored))
        counts.observe(Bestiary.GYRE,5,true)
        assertTrue(restored.campaign.encounters(counts.report(id)!!,restored))
        assertFalse(restored.campaign.encounters(first,restored))
        assertEquals(3,restored.defeated[Bestiary.GYRE]);assertEquals(4,restored.firstStage[Bestiary.DOT])
        assertNull(dev.david.tessel.core.net.EncounterReport.read(first.bytes().dropLast(1).toByteArray()))
    }

    @Test fun finiteV1RecipesAndWindowOwnershipRoundTrip(){
        val l=Ledger();l.migrateGarage(0);l.grantTestCurrency(100000,10000)
        val all=Workshop.items
        assertEquals(230,all.size);assertEquals(230,all.map{it.id}.distinct().size)
        assertEquals(96,all.subList(24,120).map{Triple(it.slot,it.variant,it.palette)}.distinct().size)
        val rotating=mutableSetOf<Int>()
        for(window in 0L until 240){
            check(l.campaign.acceptWindow(window,Workshop.snapshot(l)))
            val stock=Workshop.featured(window,l.campaign.featuredOwned,l.campaign::featuredRecipeOwned)
            assertEquals(stock.distinct(),stock);rotating.addAll(stock)
            assertEquals(stock,Workshop.featured(window,l.campaign.featuredOwned,l.campaign::featuredRecipeOwned))
        }
        assertTrue(rotating.count{it>=124}>24)
        for(f in all){
            check(l.checkout(Workshop.quote(f.id)!!,239));check(l.campaign.equip(f.slot.ordinal,f.id-100))
        }
        val saved=Ledger.read(l.write())!!
        assertTrue(all.all{Workshop.owned(saved,it.id)})
        assertEquals(119,saved.campaign.selected(FinishSlot.DRONE.ordinal))
        assertEquals(189,saved.campaign.selected(FinishSlot.CHARM.ordinal))
        assertFalse(saved.campaign.acceptWindow(0,0));assertTrue(saved.write().size<Ledger.MAX_FILE_BYTES)
        check(saved.campaign.acceptWindow(240,Workshop.snapshot(saved)))
        assertTrue(Workshop.featured(240,saved.campaign.featuredOwned,saved.campaign::featuredRecipeOwned).all{it<100})
    }

    @Test fun shopAdIsSeparateDurableAndExactlyOnce(){
        var l=Ledger()
        assertTrue(l.campaign.reserveAd(7,52,2));assertFalse(l.redeemShopAd(7,51,30,2))
        check(l.redeemShopAd(7,52,30,2));l=Ledger.read(l.write())!!
        assertEquals(30,l.gold);assertFalse(l.redeemShopAd(7,52,30,2))
        check(l.campaign.reserveAd(7,63,2));assertFalse(l.redeemShopAd(8,63,30,2))
        check(l.redeemShopAd(7,63,30,2));assertFalse(l.campaign.reserveAd(7,64,2))
        assertFalse(l.campaign.reserveAd(6,64,2))
        check(l.campaign.reserveAd(8,65,2));l.setTestWallet(true,false)
        assertFalse(l.redeemShopAd(8,65,30,2))
    }

    @Test fun migrateRealV8Layout(){
        val l=Ledger();l.grantTestCurrency(200,0);check(l.checkout(Workshop.quote(100)!!,0));l.campaign.equip(0,0)
        val bytes=l.write();val v8=bytes.copyOf(bytes.size-(CampaignBook.BYTES-CampaignBook.V8_BYTES));v8[2]=8
        val old=Ledger.read(v8)!!;assertEquals(l.gold,old.gold);assertTrue(old.campaign.ownsEffect(0))
        assertEquals(0,old.campaign.selected(0));assertFalse(old.campaign.ownsEffect(24))
        assertArrayEquals(old.write(),Ledger.read(old.write())!!.write())
    }
}
