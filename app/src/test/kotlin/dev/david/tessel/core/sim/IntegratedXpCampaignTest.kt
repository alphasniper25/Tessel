package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Upgrades
import org.junit.Assert.*
import org.junit.Test

class IntegratedXpCampaignTest {
    @Test fun rankSpendingUsesNativePowerAndRoundTripsInTheActualCheckpoint() {
        val w = World(19)
        w.reset(1, 19, Difficulty.NORMAL)
        w.enableExpandedSoloSkills()
        w.enableSoloXp()
        val wallet = checkNotNull(w.soloXp)
        wallet.award(250_000)
        w.devOpenShop()
        val id = Upgrades.DAMAGE
        val damage = w.shop.abilityData(w, 0).xpPreviews[id]
        assertTrue(damage.nextRank > damage.current)
        assertTrue(w.shop.buyXpRank(w, id))
        val afterRank = w.shop.abilityData(w, 0).xpPreviews[id]
        assertEquals(damage.nextRank, afterRank.current, 0.0001f)
        assertTrue(afterRank.promotion > afterRank.current)
        assertTrue(w.shop.promoteXpRank(w, id))
        assertEquals(afterRank.promotion, w.shop.abilityData(w, 0).xpPreviews[id].current, 0.0001f)
        val rate = Upgrades.FIRE_RATE
        val reload = w.shop.abilityData(w, 0).xpPreviews[rate]
        assertTrue(reload.nextRank < reload.current)
        assertTrue(w.shop.buyXpRank(w, rate))
        assertEquals(reload.nextRank, w.shop.abilityData(w, 0).xpPreviews[rate].current, 0.0001f)
        assertEquals(1, w.players.levels[0][id])
        assertEquals(0, w.players.coins[0])
        val power = w.players.rankPowerBonus[0][id]
        assertTrue(power > 0)

        val bytes = w.capture().write()
        val checkpoint = checkNotNull(Checkpoint.read(bytes))
        assertNull(Checkpoint.read(bytes.copyOf(20)))
        val restored = World(20)
        restored.restore(checkpoint, 20, allowArsenal = true) { true }
        assertEquals(wallet.snapshot(), restored.soloXp?.snapshot())
        assertEquals(power, restored.players.rankPowerBonus[0][id])
        assertEquals(1, restored.players.levels[0][id])
        assertEquals(2, restored.players.upgradeSpent[0][id])
        assertEquals(0, restored.players.coins[0])
    }

    @Test fun hostSpendIsSeatScopedAndDuplicateOrStalePacketsCannotSpendAgain() {
        val w = World(100)
        w.reset(2, 100, Difficulty.NORMAL)
        w.enableCoopCampaignSkills()
        w.enableCampaignXp()
        w.adopt(1, 1, Phase.SHOP, 0, 2, w.difficulty, -1, 0f)
        w.shop.open(w)
        val guest = checkNotNull(w.xpFor(1))
        guest.award(250_000)
        val current = guest.unspent
        val id = Upgrades.DAMAGE
        val host = dev.david.tessel.core.net.HostSession(w) { _, _, _ -> true }
        val wire = dev.david.tessel.core.net.Wire
        host.connect(1)
        host.receive(1, wire.xpAction(wire.BUY_XP_RANK, id, w.stage + 1, current, w.xpActionEpoch), 1)
        host.receive(1, wire.xpAction(wire.BUY_XP_RANK, id, w.stage, current, w.xpActionEpoch xor 1L), 1)
        assertEquals(current, guest.unspent)
        val packet = wire.xpAction(wire.BUY_XP_RANK, id, w.stage, current, w.xpActionEpoch)
        host.receive(1, packet, 2)
        host.receive(1, packet, 3)
        assertEquals(current - 1, guest.unspent)
        assertEquals(1, w.players.levels[1][id])
        assertEquals(0, w.players.levels[0][id])
        assertEquals(0, w.xpFor(0)?.unspent)
        val oldPeer = wire.hello("older build").also { it[2] = 40 }
        assertEquals(wire.VERSION_MISMATCH, wire.typeOf(oldPeer))

        val buffer = wire.buffer(dev.david.tessel.core.net.MAX_MESSAGE * 2)
        val protocol = dev.david.tessel.core.net.Protocol
        protocol.writeSnapshot(buffer, w, false, false, 0, Events(), Events(), Events(), 1, dev.david.tessel.core.net.Echo())
        val decoded = dev.david.tessel.core.net.Snapshot()
        val snapshot = wire.finish(buffer)
        protocol.readSnapshot(wire.open(snapshot), decoded)
        assertEquals(guest.unspent, decoded.xpPoints[1])
        assertEquals(guest.level, decoded.xpLevel[1])
        assertEquals(w.xpActionEpoch, decoded.xpActionEpoch)
        assertEquals(w.shop.structuralCapacity(w, 1, id), decoded.xpCapacity[id])
        assertEquals(w.shop.abilityData(w, 1).xpPreviews[id], decoded.xpPreviews[id])
        val legacySize = snapshot.size - (Int.SIZE_BYTES + Upgrades.count * 3 * Float.SIZE_BYTES)
        protocol.readSnapshot(wire.open(snapshot.copyOf(legacySize)), decoded)
        assertTrue(decoded.xpPreviews.isEmpty())
        assertEquals(guest.unspent, decoded.xpPoints[1])

        assertTrue(guest.settleBoss(5, 50_000))
        val checkpoint = checkNotNull(Checkpoint.read(w.capture().write()))
        val restored = World(101)
        restored.restore(checkpoint, 101) { true }
        val freshGuest = checkNotNull(restored.xpFor(1))
        assertEquals(guest.snapshot(), freshGuest.snapshot())
        assertFalse(freshGuest.settleBoss(5, 50_000))
        assertEquals(1, restored.players.levels[1][id])
        assertEquals(0, restored.players.levels[0][id])
    }

    @Test fun oldCoinCheckpointsStillRestoreTheirOriginalWallet() {
        val w = World(2)
        w.reset(1, 2, Difficulty.NORMAL)
        w.players.coins[0] = 67
        val restored = World(3)
        restored.restore(checkNotNull(Checkpoint.read(w.capture().write())), 3) { true }
        assertNull(restored.soloXp)
        assertEquals(67, restored.players.coins[0])
    }
}
