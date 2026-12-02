package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.*
import org.junit.Assert.*
import org.junit.Test

class Adventure71Test {
    @Test fun stage41CrowdedLinkDeliversRepairAndSelectedFinishes(){
        val w=World(seed=41)
        w.reset(2,41)
        w.skipTo(41)
        repeat(96){w.spawnEnemy(Bestiary.DOT,100f+it*8,150f)}
        val f=TankEvolution.BASIC
        val owned=setOf(PassiveExpansion.root(0),PassiveExpansion.root(PassiveExpansion.frameId(f)),Techniques.rankId(f,1))
        w.players.expansionProfiles[1]=ExpansionProfile.fromOwned(owned,loadFlags={1})
        w.players.maxHp[1]=270;w.players.hp[1]=151
        val guest=ClientSession(1,2){_,_->true}
        var now=1_000_000_000L
        var packets=0
        val host=HostSession(w){_,bytes,_->packets++;guest.receive(bytes,now);true}
        guest.reset();host.connect(1)
        val finishes=IntArray(FinishSlot.entries.size){slot->Workshop.items.last{it.slot.ordinal==slot}.id-Workshop.FIRST}
        host.receive(1,Wire.finishSelection(finishes),now)
        host.pump(now,false,false)
        assertEquals(151,guest.latest!!.hp[1]);assertEquals(270,guest.latest!!.maxHp[1])
        assertEquals(41,guest.latest!!.stage)
        assertArrayEquals(finishes,guest.latest!!.finishes[1])
        host.receive(1,Wire.action(Wire.ACTIVATE_TECHNIQUE,f.ordinal),now)
        val expected=151+Techniques.of(f,1).heal(270,1)
        assertEquals(expected,w.players.hp[1])
        repeat(120){
            now+=16_666_667
            host.pump(now,false,false);guest.frame(now)
        }
        assertEquals(expected,guest.latest!!.hp[1]);assertTrue(guest.latest!!.techniqueCooldown[1]>0)
        assertArrayEquals(finishes,guest.view.players.finishes[1])
        assertTrue("crowded snapshots: $packets",packets in 25..34)
        host.close();guest.close()
    }

    @Test fun legendaryFinalRankPaysItsPowerAndSurvivesResume(){
        val w=World(seed=72);w.skipTo(17);w.devOpenShop()
        val id=Upgrades.DAMAGE
        w.players.levels[0][id]=Upgrades.runCap(id)-1
        w.players.coins[0]=100000
        val before=w.players.damage(0)
        w.shop.devStock(w,listOf(CardCode.pack(id,CardRarity.LEGENDARY)))
        assertTrue(w.shop.finalQuality(w,0,0))
        assertEquals(1,w.shop.levelsBought(w,0,0));assertTrue(w.shop.buy(w,0,0))
        val after=w.players.damage(0)
        assertTrue(after>before)
        val cp=Checkpoint.read(w.capture().write())!!
        val restored=World(seed=72);restored.restore(cp,72){true}
        assertEquals(after,restored.players.damage(0),.0001f)
        restored.players.finishQuality[0][id]=0
        assertTrue(after>restored.players.damage(0))
    }

    @Test fun twoNewBranchesHaveIndependentCapsAndRealEffects(){
        val w=World(seed=71);w.skipTo(17);w.devOpenShop()
        val p=w.players
        p.runLayers[0]=RunLayers(RunLayers.pack{6});p.coins[0]=100000
        val hp=p.maxHp[0];val reach=p.magnet(0)
        for(n in 0 until 69)for(branch in 0..1){
            val action=RunLayers.sideAction(branch,n)
            assertTrue(w.shop.buySkill(w,0,action));assertFalse(w.shop.buySkill(w,0,action))
        }
        assertEquals(hp+69,p.maxHp[0]);assertTrue(p.magnet(0)>reach*2)
        assertTrue(p.runLayers[0].valid());assertFalse(w.shop.buySkill(w,0,RunLayers.sideAction(1,69)))
        val cp=Checkpoint.read(w.capture().write())!!
        assertEquals(p.runLayers[0],cp.runLayers[0])
    }

    @Test fun basicFinalChoiceAndStableDisplayedDamage(){
        val t=Tally()
        t.discoverFinalBasic(TankEvolution.BASIC,34);t.discoverFinalBasic(TankEvolution.TWIN,35)
        assertEquals(0L,t.tankMask)
        t.discoverFinalBasic(TankEvolution.BASIC,35)
        val secrets=TankEvolution.entries.filter{it.secret}
        assertEquals(3,secrets.size)
        val w=World(seed=35);w.skipTo(35);w.devOpenShop()
        assertTrue(secrets.all{t.tankMask and (1L shl it.ordinal)!=0L && (0 until 5).any{slot->w.shop.rewardOffer(0,slot)==TankEvolution.REWARD_BASE+it.ordinal}})
        val p=w.players
        p.perks[0]=1 shl Perks.LAST_STAND
        val initial=w.shop.abilityData(w,0).metrics
        p.hp[0]=1;p.surge[0]=90;p.sinceHit[0]=360
        val other=w.shop.abilityData(w,0).metrics
        for(k in listOf(TankMetric.DAMAGE,TankMetric.FIRE_RATE,TankMetric.RELOAD))assertEquals(initial[k.ordinal],other[k.ordinal],0f)
    }

    @Test fun collectionPurchasesEquipAndMigrateWithoutReplacingCoinsOrPaint(){
        val l=Ledger();l.migrateGarage(0);l.grantTestCurrency(200000,10000)
        for(slot in listOf(FinishSlot.MUZZLE,FinishSlot.HIT,FinishSlot.CHARM,FinishSlot.SKIN,FinishSlot.PAINT)){
            val group=Workshop.items.filter{it.id>=230 && it.slot==slot}
            assertEquals(20,group.size)
            for(item in group){
                assertTrue(l.checkout(Workshop.quote(item.id)!!,0))
                assertTrue(l.campaign.equip(slot.ordinal,item.id-Workshop.FIRST))
            }
        }
        val copy=Ledger.read(l.write())!!
        assertEquals(l.gold,copy.gold);assertEquals(l.gems,copy.gems)
        for(item in Workshop.items.filter{it.id>=230})assertTrue(Workshop.owned(copy,item.id))
        FinishSlot.entries.forEach{assertEquals(l.campaign.selected(it.ordinal),copy.campaign.selected(it.ordinal))}
    }
}
