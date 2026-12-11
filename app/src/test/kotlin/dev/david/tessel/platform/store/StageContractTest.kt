package dev.david.tessel.platform.store

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.StageContract
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.stats.StageReceipt
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StageContractTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun stageStartCheckpointRestoresContractAndItsStage() {
        val world = World(21)
        val stage = (2..49).first(StageContract::offered)
        world.skipTo(stage)
        world.soloContract = StageContract.HEAVY
        val encoded = world.capture().write()
        val saved = requireNotNull(Checkpoint.read(encoded))
        val restored = World(22)
        restored.restore(saved, 25, allowArsenal = true) { true }
        assertEquals(stage, restored.stage)
        assertEquals(StageContract.HEAVY, restored.soloContract)
        assertFalse(StageContract.HEAVY.cleared(4, 8, 100, Difficulty.NORMAL))
        assertTrue(StageContract.HEAVY.cleared(6, 8, 0, Difficulty.NORMAL))
        assertFalse(StageContract.PURSUIT.cleared(8, 8, 0, Difficulty.IMPOSSIBLE))
        encoded[3] = 100
        assertNull(Checkpoint.read(encoded))
    }

    @Test fun clearAndGoldCommitOnceAcrossRestart() {
        val path = File(folder.root, "ledger.dat")
        val ledger = LedgerStore(path)
        val run = UUID.randomUUID()
        assertTrue(ledger.beginCampaign(run))
        val receipt = StageReceipt(run, 4, TankEvolution.BASIC, 2, 20, 0)
        val reward = StageContract.GLASS.gold(Difficulty.NORMAL)
        val balance = ledger.state.value.gold
        assertTrue(ledger.grantStage(receipt, 10, contractGold = reward))
        val reopened = LedgerStore(path)
        assertFalse(reopened.grantStage(receipt, 10, contractGold = reward))
        assertEquals(balance + reward, reopened.state.value.gold)
    }
}
