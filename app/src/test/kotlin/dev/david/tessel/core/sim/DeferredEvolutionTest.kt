package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankEvolution.*
import dev.david.tessel.core.net.HostSession
import dev.david.tessel.core.net.Echo
import dev.david.tessel.core.net.Protocol
import dev.david.tessel.core.net.Snapshot
import dev.david.tessel.core.net.Wire
import org.junit.Assert.*
import org.junit.Test

class DeferredEvolutionTest {
    private fun reward(frame:TankEvolution)=TankEvolution.REWARD_BASE+frame.ordinal
    private fun stage(w:World,level:Int) {
        w.adopt(1,level,Phase.SHOP,0,w.playerCount,Difficulty.NORMAL,-1,0f)
        w.shop.open(w)
    }
    private fun reload(w:World):World = World(seed=79).also {
        it.restore(requireNotNull(Checkpoint.read(w.capture().write())),79L){true}
    }
    private fun options(w:World,p:Int=0)=(0 until TankEvolution.REWARD_SLOTS).mapNotNull {
        TankEvolution.fromReward(w.shop.rewardOffer(p,it))
    }

    @Test fun skippedStageFiveResumesBothRammerPathsAfterSavingBetweenPicks() {
        for(branch in listOf(SMASHER,FORTRESS)) {
            var w=World(seed=79)
            stage(w,5)
            assertTrue(w.shop.pickReward(w,0,TankEvolution.STAY_BASIC))
            w=reload(w)
            assertFalse(w.shop.perkPending(0))
            stage(w,15)
            assertTrue(w.shop.pickReward(w,0,reward(RAMMER)))
            assertEquals(listOf(SMASHER,FORTRESS),options(w))
            w=reload(w)
            assertEquals(listOf(SMASHER,FORTRESS),options(w))
            assertFalse(w.shop.pickReward(w,0,reward(RAMMER)))
            assertTrue(w.shop.pickReward(w,0,reward(branch)))
            assertFalse(reload(w).shop.perkPending(0))
            stage(w,25)
            val final=if(branch==SMASHER) SPIKE else GUARDIAN
            assertTrue(w.shop.pickReward(w,0,reward(final)))
            assertEquals(final,w.players.evolution[0])
            assertFalse(w.shop.perkPending(0))
        }
    }

    @Test fun guestReconnectAndRepeatedTapDoNotChooseTheNextTierOrReadyEarly() {
        val w=World(seed=79)
        w.reset(2,79L)
        val host=HostSession(w){_,_,_->true}
        host.connect(1)
        stage(w,5)
        fun tap(id:Int)=host.receive(1,Wire.action(Wire.PERK,id),0L)
        tap(TankEvolution.STAY_BASIC)
        stage(w,15)
        tap(reward(RAMMER))
        host.disconnect(1);host.connect(1)
        tap(reward(RAMMER))
        host.markReady(1)
        assertEquals(0,host.ready and 2)
        assertEquals(listOf(SMASHER,FORTRESS),options(w,1))
        val buffer=Wire.buffer(32768)
        Protocol.writeSnapshot(buffer,w,false,false,0,Events(),Events(),Events(),1,Echo())
        val guest=Snapshot()
        Protocol.readSnapshot(Wire.open(Wire.finish(buffer)),guest)
        assertEquals(listOf(reward(SMASHER),reward(FORTRESS)),guest.perkOffer.filter { it>=0 })
        assertEquals(BASIC,w.players.evolution[0])
        tap(reward(FORTRESS))
        host.markReady(1)
        assertEquals(2,host.ready and 2)
        assertEquals(FORTRESS,w.players.evolution[1])
        host.close()
    }

    @Test fun missingThreeMilestonesAndSecretRoutesRespectStageAndLineage() {
        val w=World(seed=79)
        for(s in listOf(5,15)) {
            stage(w,s)
            assertTrue(w.shop.pickReward(w,0,TankEvolution.STAY_BASIC))
        }
        stage(w,25)
        for(f in listOf(SNIPER,OVERSEER,OVERLORD)) assertTrue(w.shop.pickReward(w,0,reward(f)))
        assertFalse(w.shop.perkPending(0))
        stage(w,35)
        assertTrue(w.shop.pickReward(w,0,reward(TankEvolution.DREADNOUGHT)))
        val secret=World(seed=79)
        for(s in listOf(5,15,25)) {
            stage(secret,s)
            assertTrue(secret.shop.pickReward(secret,0,TankEvolution.STAY_BASIC))
        }
        stage(secret,35)
        assertTrue(secret.shop.pickReward(secret,0,reward(PRISM)))
        assertFalse(secret.shop.perkPending(0))
    }
}
