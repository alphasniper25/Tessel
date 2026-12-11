package dev.david.tessel.platform.store

import dev.david.tessel.core.equipment.ArsenalInventory
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class CompetitiveCrateReceiptTest {
    @get:Rule val folder = TemporaryFolder()

    private val player = "PLR-6Z9193JQEC"
    private val receipt = CompetitiveCrateReceipt("RWD-ef647bc957c324c2", player, "verified", 2, 1)
    private fun wallet() = File(folder.root, "ledger.bin")
    private fun store(account: LedgerStore) = ArsenalStore(File(folder.root, "arsenal.bin"), account)

    @Test fun replayAfterReopenDoesNotGenerateMoreItemsOrAlterWallet() {
        val account = LedgerStore(wallet())
        val open = store(account)
        val workers = Executors.newFixedThreadPool(2)
        try {
            val attempts = List(4) { Callable { open.applyCompetitiveCrates(receipt, player, developerMode = false) } }
            assertTrue(workers.invokeAll(attempts).all { it.get() })
        } finally {
            workers.shutdownNow()
        }
        val items = open.state.value.items
        assertEquals(3, items.size)
        val reopenedWallet = LedgerStore(wallet())
        val reopened = store(reopenedWallet)
        assertTrue(reopened.applyCompetitiveCrates(receipt, player, developerMode = false))
        assertEquals(items, reopened.state.value.items)
        assertEquals(account.state.value.gold, reopenedWallet.state.value.gold)
        assertEquals(account.state.value.gems, reopenedWallet.state.value.gems)
    }

    @Test fun failedDiskCommitLeavesTheReceiptAndInventoryAvailableForRetry() {
        val open = store(LedgerStore(wallet()))
        val saved = File(folder.root, "saved-wallet.bin").toPath()
        val target = wallet().toPath()
        Files.move(target, saved)
        Files.createDirectory(target)
        Files.createFile(target.resolve("block-replace"))
        try {
            assertFalse(open.applyCompetitiveCrates(receipt, player, developerMode = false))
            assertTrue(open.state.value.items.isEmpty())
            assertTrue(open.state.value.competitiveReceipts.isEmpty())
        } finally {
            Files.delete(target.resolve("block-replace"))
            Files.delete(target)
            Files.move(saved, target)
        }
        assertTrue(open.applyCompetitiveCrates(receipt, player, developerMode = false))
        assertEquals(3, store(LedgerStore(wallet())).state.value.items.size)
    }

    @Test fun unverifiedForeignDeveloperAndOutOfBoundsClaimsHaveNoEffect() {
        val account = LedgerStore(wallet())
        val open = store(account)
        val before = wallet().readBytes()
        assertFalse(open.applyCompetitiveCrates(receipt.copy(verification = "test"), player, false))
        assertFalse(open.applyCompetitiveCrates(receipt, "PLR-0000000000", false))
        assertFalse(open.applyCompetitiveCrates(receipt, player, true))
        assertFalse(open.applyCompetitiveCrates(receipt.copy(standard = 10, premium = 1), player, false))
        assertFalse(open.applyCompetitiveCrates(receipt.copy(entitlementId = "bad-id"), player, false))
        assertFalse(ArsenalStore(ArsenalInventory()).applyCompetitiveCrates(receipt, player, false))
        assertArrayEquals(before, wallet().readBytes())
        assertTrue(open.state.value.competitiveReceipts.isEmpty())
    }
}
