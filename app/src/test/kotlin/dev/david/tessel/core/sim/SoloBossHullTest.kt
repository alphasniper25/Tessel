package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Difficulty
import org.junit.Assert.*
import org.junit.Test

class SoloBossHullTest {
    private fun world(stage: Int, difficulty: Difficulty, seats: Int = 1) = World(61).apply {
        reset(seats, 61L, difficulty)
        skipTo(stage)
    }

    @Test fun bonusVariesByBossStageAndDifficulty() {
        val early = world(5, Difficulty.NORMAL)
        val late = world(40, Difficulty.NORMAL)
        assertTrue(early.soloBossHull(Bestiary.HEXARCH) > 1f)
        assertTrue(early.soloBossHull(Bestiary.LANCER) > early.soloBossHull(Bestiary.HEXARCH))
        assertTrue(late.soloBossHull(Bestiary.HEXARCH) > early.soloBossHull(Bestiary.HEXARCH))
        assertTrue(world(40, Difficulty.EASY).soloBossHull(Bestiary.LANCER) <
            world(40, Difficulty.HARD).soloBossHull(Bestiary.LANCER))
        for (difficulty in Difficulty.entries) {
            val end = world(50, difficulty)
            assertTrue((Bestiary.bossOrder.toList() + Bestiary.CORE).all { end.soloBossHull(it) in 1.01f..1.15f })
        }
    }

    @Test fun normalSpawnsApplyHullPatchAndScriptedEscortsKeepTheirOldHealth() {
        val solo = world(50, Difficulty.HARD)
        val type = Bestiary.LANCER
        val regular = solo.spawnEnemy(type, 180f, 230f)
        val escort = solo.spawnEnemy(type, 360f, 230f, scriptedEscort = true)
        val original = Bestiary.of(type).hp * solo.bossHpScale()
        assertEquals(original, solo.enemies.maxHp[escort], .001f)
        assertEquals(original * solo.soloBossHull(type), solo.enemies.maxHp[regular], .001f)
        assertEquals(1f, solo.soloBossHull(Bestiary.DOT), 0f)
    }

    @Test fun coopBossesKeepTheirOriginalHealthEvenAfterASeatLeaves() {
        val coop = world(20, Difficulty.NORMAL, 2)
        coop.removePlayer(1)
        val type = Bestiary.GYRE
        val boss = coop.spawnEnemy(type, 180f, 230f)
        assertEquals(1f, coop.soloBossHull(type), 0f)
        assertEquals(Bestiary.of(type).hp * coop.bossHpScale(), coop.enemies.maxHp[boss], .001f)
    }
}
