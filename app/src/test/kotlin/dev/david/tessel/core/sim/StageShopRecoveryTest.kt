package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class StageShopRecoveryTest {
    private val reserves=Upgrades.RESERVE_POWER..Upgrades.RESERVE_DRIVE
    private fun savedShop(stage:Int,players:Int=1):Checkpoint {
        val cp=Checkpoint(Difficulty.NORMAL,stage,stage*3900,players,true,2)
        for(p in 0 until players){
            cp.present[p]=true; cp.hp[p]=19; cp.maxHp[p]=27; cp.coins[p]=808
            cp.evolution[p]=TankEvolution.MACHINE
            cp.skillNodes[p]=SkillGraph.MASK; cp.startingSkillNodes[p]=SkillGraph.MASK
            cp.stockSaved[p]=true
        }
        return cp
    }

    @Test fun stageThirteenThroughFifteenCanRerollAndBuyReservesFromOlderEmptySaves(){
        for(stage in 13..15){
            val cp=savedShop(stage)
            for(u in 0 until Upgrades.count)if(u !in reserves && Upgrades.offered(u,TankEvolution.MACHINE))cp.levels[0][u]=Upgrades.runCap(u)
            val w=World(seed=62)
            w.restore(Checkpoint.read(cp.write())!!,62){true}
            while(w.shop.perkPending(0))assertTrue(w.shop.pickPerk(w,0,0))
            assertTrue(w.shop.reservesOpen(w,0));assertEquals(1,w.shop.freeRefreshesLeft(w,0))
            assertTrue(w.shop.reroll(w,0));assertEquals(808,w.players.coins[0]);assertEquals(0,w.shop.freeRefreshesLeft(w,0))
            assertEquals(reserves.toSet(),(0 until SHOP_SLOTS).map{w.shop.item(0,it)}.toSet())
            val slot=(0 until SHOP_SLOTS).first{w.shop.canBuy(w,0,it)}
            val id=w.shop.item(0,slot);val price=w.shop.price(w,0,slot);val amount=w.shop.levelsBought(w,0,slot)
            assertTrue(w.shop.buy(w,0,slot));assertEquals(808-price,w.players.coins[0]);assertEquals(amount,w.players.levels[0][id])
        }
    }

    @Test fun freeRollRemainsWhenTrulyMaxedAndAStaleLockCannotStrandASeat(){
        val cp=savedShop(13)
        for(i in 0 until Upgrades.count)cp.levels[0][i]=Upgrades.runCap(i)
        for(slot in 0 until SHOP_SLOTS){
            cp.stock[0][slot]=CardCode.pack(Upgrades.CORE_BREAKER,CardRarity.LEGENDARY)
            cp.locked[0][slot]=true;cp.quotes[0][slot]=8
        }
        val w=World(seed=62);w.restore(cp,62){true}
        assertFalse(w.shop.reroll(w,0));assertEquals(1,w.shop.freeRefreshesLeft(w,0))
        cp.levels[0][Upgrades.RESERVE_POWER]=0;w.restore(cp,62){true}
        assertTrue(w.shop.reroll(w,0));assertEquals(808,w.players.coins[0])
    }

    @Test fun allSevenLanesAreBoundedPaidRunOnlyAndSurviveASave(){
        val l=Ledger().apply{buyEverything()}
        val w=World(seed=62);w.restore(savedShop(13),62){true};val pl=w.players
        pl.runLayers[0]=RunLayers().withAccount(l.runGates);pl.coins[0]=1000000
        val initial=l.write()
        val damage=pl.damage(0);val rate=pl.fireRate(0);val regen=pl.regenIntervalTicks(0);val move=pl.moveSpeed(0);val wealth=pl.wealth(0)
        for(t in GeneralTrack.entries){
            val id=RunLayers.action(t,0)
            val before=pl.coins[0];assertTrue(w.shop.buySkill(w,0,id));assertFalse(w.shop.buySkill(w,0,id))
            assertEquals(before-RunLayers.rankPrice(0,w.stage),pl.coins[0])
        }
        assertTrue(pl.damage(0)>damage);assertTrue(pl.fireRate(0)>rate);assertTrue(pl.regenIntervalTicks(0)<regen);assertTrue(pl.moveSpeed(0)>move)
        assertTrue(pl.wealth(0)>wealth);assertTrue(pl.runLayers[0].discount(GeneralTrack.REFRESH)<1);assertTrue(pl.runLayers[0].discount(GeneralTrack.TRADE)<1)
        val state=pl.runLayers[0]
        val round=Checkpoint.read(w.capture().write())!!
        assertEquals(state,round.runLayers[0]);w.restore(round,77){true};assertEquals(state,pl.runLayers[0])
        assertArrayEquals(initial,l.write());w.reset();assertEquals(RunLayers.EMPTY,pl.runLayers[0])
        w.restore(savedShop(13),62){true};pl.runLayers[0]=RunLayers(RunLayers.pack{if(it==GeneralTrack.DAMAGE)1 else 0})
        pl.coins[0]=100000
        repeat(8){assertTrue(w.shop.buySkill(w,0,RunLayers.action(GeneralTrack.DAMAGE,it)))}
        assertFalse(w.shop.buySkill(w,0,RunLayers.action(GeneralTrack.DAMAGE,8)))
        assertFalse(w.shop.buySkill(w,0,RunLayers.action(GeneralTrack.TRADE,0)))
    }

    @Test fun hostOwnsTheTransactionAndTheGuestReadsItsOwnRanks(){
        val w=World(seed=62);w.restore(savedShop(13,2),62){true}
        val host=HostSession(w){_,_,_->true};host.connect(1)
        val t=GeneralTrack.DAMAGE;host.receive(1,Wire.runGates(RunLayers.pack{if(it==t)1 else 0}),1)
        val buy=Wire.action(Wire.BUY_RUN_TRACK+t.ordinal,0)
        host.receive(1,buy,2);host.receive(1,buy,3)
        assertEquals(1,w.players.runLayers[1].rank(t));assertEquals(808-RunLayers.rankPrice(0,w.stage),w.players.coins[1]);assertEquals(808,w.players.coins[0])
        val buf=Wire.buffer(32768)
        Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),1,Echo())
        val s=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(buf)),s);assertEquals(w.players.runLayers[1],s.runLayers)
        Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),0,Echo())
        Protocol.readSnapshot(Wire.open(Wire.finish(buf)),s);assertEquals(RunLayers.EMPTY,s.runLayers)
        host.close()
    }

    @Test fun everyCoopTrackReaches69WithoutCollidingWithCampaignActions(){
        val w=World(seed=70);w.restore(savedShop(13,2),70){true}
        val host=HostSession(w){_,_,_->true};host.connect(1)
        val pl=w.players
        pl.coins[1]=10000000
        val gates=RunLayers.pack{dev.david.tessel.core.balance.GameBalance.Organic.generalCycleLayers}
        host.receive(1,Wire.runGates(gates),1L)
        val buf=Wire.buffer(MAX_MESSAGE*2)
        for(rank in 0 until 69){
            for(t in GeneralTrack.entries){
                val packet=Wire.action(Wire.BUY_RUN_TRACK+t.ordinal,rank)
                assertFalse(packet[4].toInt() in listOf(Wire.JOIN_CAMPAIGN,Wire.SHARE_ENCOUNTERS,Wire.REVIVE_VOTE,Wire.SET_RUN_GATES))
                assertNull(Wire.campaignAction(packet,1))
                val before=pl.coins[1]
                host.receive(1,packet,2L);host.receive(1,packet,3L)
                assertEquals(rank+1,pl.runLayers[1].rank(t))
                assertEquals(before-RunLayers.rankPrice(rank,w.stage),pl.coins[1])
            }
            if(rank in listOf(47,62,63,68)){
                val round=Checkpoint.read(w.capture().write())!!
                assertEquals(pl.runLayers[1],round.runLayers[1])
                Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),1,Echo())
                val s=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(buf)),s)
                assertEquals(pl.runLayers[1],s.runLayers)
            }
        }
        assertEquals(RunLayers.EMPTY,pl.runLayers[0])
        for(t in GeneralTrack.entries)assertFalse(w.shop.buySkill(w,1,RunLayers.action(t,69)))
        host.close()
    }

    @Test fun earnedQuickClearXpCreditsTheActualTankOnce(){
        val w=World(seed=62);w.players.evolution[0]=TankEvolution.MACHINE
        val meter=CampaignProgress();meter.step(w,Array(MAX_PLAYERS){PlayerInput()},false,0)
        val id=UUID(62,1);assertNull(meter.receipt(w,id,0))
        w.players.dealt[0]+=10f
        val r=meter.receipt(w,id,0)!!
        assertEquals(1,r.xp);assertEquals(0,meter.receipt(w,id,0,false)!!.xp)
        val l=Ledger();assertTrue(l.campaign.begin(id));assertTrue(l.campaign.award(r,0));assertFalse(l.campaign.award(r,0))
        assertEquals(1,Ledger.read(l.write())!!.campaign.experience(TankEvolution.MACHINE))
        assertEquals(0,l.campaign.experience(TankEvolution.BASIC))
    }

    @Test fun gemBundleAndLoadoutRetainOwnershipAndEnforcePrerequisites(){
        val l=Ledger().apply{grantTestCurrency(0,1000);check(buyTankCore());check(unlockTank(TankEvolution.BASIC))}
        val f=TankEvolution.BASIC;val effect=ExpansionEffect.POWER
        assertTrue(l.buyAbility(f,0))
        val id=TankMastery.id(f,effect,1);val price=l.masteryPrice(f,id)!!
        val old=l.gems;assertTrue(l.buyMasteryWithGate(f,id));assertEquals(old-price,l.gems)
        assertFalse(l.buyMasteryWithGate(f,id));assertFalse(l.buyMasteryWithGate(f,TankMastery.id(f,effect,9)))
        assertEquals(1,l.expansionProfile.techniqueRank(f))
        val own=l.expansionProfile
        val kit=mapOf(f to TankLoadout.DEFAULT.toggle(0).toggle(TankLoadout.ABILITY))
        val active=l.equippedProfile(kit)
        assertEquals(own.factor(f,effect),active.factor(f,effect),0f);assertEquals(0,active.techniqueRank(f))
        assertEquals(1,own.techniqueRank(f));assertEquals(1,l.masteryRank(f,effect))
        assertEquals(kit,TankLoadout.decode(TankLoadout.encode(kit)))
        assertEquals(active, Wire.readLobbyChoice(Wire.lobbyChoice(1,LobbyChoice(expansion=active)))!!.second.expansion)
    }
}
