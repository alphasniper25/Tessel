package dev.david.tessel.core.net

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.World
import org.junit.Assert.*
import org.junit.Test

class CoopXpReconnectTest {
    private val damage = Upgrades.DAMAGE

    private fun stageOne(): World = World(117).apply {
        reset(2, 117, Difficulty.IMPOSSIBLE)
        enableCoopCampaignSkills()
        enableCampaignXp()
        adopt(1, 1, Phase.SHOP, 0, 2, difficulty, -1, 0f)
        shop.open(this)
        for (seat in 0 until 2) checkNotNull(xpFor(seat)).award(20_000_000)
    }

    private class Loop(val world: World) {
        var time = 10_000_000L
        var sentAction: ByteArray? = null
        val client = ClientSession(1, 2) { bytes, _ ->
            sentAction = bytes
            true
        }
        val host = HostSession(world) { recipient, bytes, _ ->
            check(recipient == 1)
            client.receive(bytes, time)
            true
        }

        init {
            host.connect(1)
            host.announceStart()
            refresh()
        }

        fun refresh() {
            time += 200_000_000L
            host.pump(time, false, false)
        }

        fun buy(id: Int): ByteArray {
            val snapshot = checkNotNull(client.latest)
            assertTrue(snapshot.hasShop)
            sentAction = null
            client.spendXp(id, false, snapshot.stage, snapshot.xpPoints[1])
            return checkNotNull(sentAction)
        }

        fun deliver(bytes: ByteArray) = host.receive(1, bytes, ++time)
    }

    @Test fun stageOneGuestCanSpendBeyondOldOpeningAllowance() {
        val w = stageOne()
        val wallet = checkNotNull(w.xpFor(1))
        val capacity = w.shop.structuralCapacity(w, 1, damage)
        val oldAllowance = Upgrades.soloRankLimit(capacity, 1)
        assertTrue(capacity > oldAllowance)
        assertTrue(wallet.unspent >= capacity)
        val loop = Loop(w)
        val start = wallet.unspent
        for (rank in 1..capacity) {
            val before = w.players.damage(1)
            val snapshot = checkNotNull(loop.client.latest)
            assertEquals(capacity, snapshot.xpCapacity[damage])
            assertTrue("Guest has SP and rank ${rank - 1}/$capacity at stage one", snapshot.xpFlags[damage] and 1 != 0)
            loop.deliver(loop.buy(damage))
            assertEquals(rank, w.players.levels[1][damage])
            assertEquals(start - rank, wallet.unspent)
            assertTrue(w.players.damage(1) > before)
            assertEquals(0, w.players.levels[0][damage])
            loop.refresh()
        }
        assertEquals(0, checkNotNull(loop.client.latest).xpUseful[damage])
        assertEquals(0, checkNotNull(loop.client.latest).xpFlags[damage] and 1)
    }

    @Test fun guestReconnectAndSaveRejectReplayWithoutDisablingFreshSpend() {
        val w = stageOne()
        val loop = Loop(w)
        val wallet = checkNotNull(w.xpFor(1))
        val initial = wallet.unspent
        val first = loop.buy(damage)
        loop.deliver(first)
        loop.refresh()
        assertEquals(initial - 1, wallet.unspent)
        val queued = loop.buy(damage)
        loop.host.disconnect(1)
        loop.deliver(queued)
        assertEquals(initial - 1, wallet.unspent)
        loop.host.connect(1)
        loop.refresh()
        assertEquals(initial - 1, checkNotNull(loop.client.latest).xpPoints[1])
        loop.deliver(first)
        assertEquals(initial - 1, wallet.unspent)

        val restored = World(118)
        restored.restore(checkNotNull(Checkpoint.read(w.capture().write())), 118) { true }
        val resumed = Loop(restored)
        val restoredWallet = checkNotNull(restored.xpFor(1))
        assertEquals(wallet.snapshot(), restoredWallet.snapshot())
        assertEquals(1, restored.players.levels[1][damage])
        assertEquals(0, restored.players.levels[0][damage])
        assertNotEquals(w.xpActionEpoch, restored.xpActionEpoch)
        resumed.deliver(queued)
        assertEquals(initial - 1, restoredWallet.unspent)
        val fresh = resumed.buy(damage)
        resumed.deliver(fresh)
        resumed.deliver(fresh)
        assertEquals(initial - 2, restoredWallet.unspent)
        assertEquals(2, restored.players.levels[1][damage])
        assertEquals(0, restored.players.levels[0][damage])
    }
}
