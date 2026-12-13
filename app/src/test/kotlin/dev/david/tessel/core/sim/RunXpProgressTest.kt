package dev.david.tessel.core.sim

import org.junit.Assert.*
import org.junit.Test

class RunXpProgressTest {
    @Test fun fractionalCarryAndMultiLevelAwards() {
        val run = RunXpProgress()
        val first = RunXpProgress.threshold(1)
        val second = RunXpProgress.threshold(2)
        run.award(first - 1)
        assertEquals(1, run.level)
        run.award(second + 2)
        assertEquals(3, run.level)
        assertEquals(2, run.unspent)
        assertEquals(1L, run.snapshot().xp)
    }

    @Test fun duplicateBossClearAfterRestoreCannotAwardAgain() {
        val run = RunXpProgress()
        assertTrue(run.settleBoss(5, 90_000))
        assertFalse(run.settleBoss(6, 90_000))
        val restored = RunXpProgress.restore(run.snapshot())!!
        assertFalse(restored.settleBoss(5, 90_000))
        assertEquals(run.snapshot(), restored.snapshot())
        assertTrue(restored.settleBoss(50, 90_000))
        assertFalse(restored.settleBoss(50, 90_000))
    }

    @Test fun binarySnapshotRejectsLegacyOrDamagedPayloads() {
        val run = RunXpProgress()
        run.settleBoss(5, 90_000)
        val encoded = run.encode()
        val decoded = RunXpProgress.decode(encoded)!!
        assertEquals(run.snapshot(), decoded.snapshot())
        assertFalse(decoded.settleBoss(5, 90_000))
        assertNull(RunXpProgress.decode(encoded.copyOf(encoded.size - 1)))
        assertNull(RunXpProgress.decode(encoded.copyOf(encoded.size + 1)))
        assertNull(RunXpProgress.decode(encoded.copyOf().apply { this[0] = 0 }))
        assertNull(RunXpProgress.decode(encoded.copyOf().apply { this[7] = 2 }))
    }

    @Test fun spendsAndRefundsConservePointsAndRejectOverdraw() {
        val run = RunXpProgress()
        run.award(200_000)
        val earned = run.unspent
        assertTrue(run.spend(2))
        assertFalse(run.spend(earned))
        assertFalse(run.refund(3))
        assertTrue(run.refund(2))
        assertEquals(earned, run.unspent)
    }

    @Test fun saturationAndMalformedRestoresAreBounded() {
        val run = RunXpProgress()
        run.award(Long.MAX_VALUE)
        run.award(Long.MAX_VALUE)
        assertEquals(RunXpProgress.MAX_LEVEL, run.level)
        assertNotNull(RunXpProgress.restore(run.snapshot()))
        assertNull(RunXpProgress.restore(run.snapshot().copy(version = 99)))
        assertNull(RunXpProgress.restore(run.snapshot().copy(spent = Int.MAX_VALUE)))
        assertNull(RunXpProgress.restore(run.snapshot().copy(settledBosses = 1024)))
    }
}

