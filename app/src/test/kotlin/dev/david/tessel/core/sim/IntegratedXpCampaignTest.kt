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
        assertTrue(w.shop.buyXpRank(w, id))
        assertTrue(w.shop.promoteXpRank(w, id))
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
