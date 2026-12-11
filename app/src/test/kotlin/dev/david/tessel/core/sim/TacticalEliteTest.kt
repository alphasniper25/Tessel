package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Elite
import org.junit.Assert.*
import org.junit.Test

class TacticalEliteTest {
    private fun arena(seats: Int = 1) = World(71).apply {
        reset(seats, 71L, Difficulty.IMPOSSIBLE)
        spawning = false
        devElites = true
    }

    @Test fun tacticalTraitsStayOutOfCoopAndBossesAndKeepBaseHealth() {
        val coop = arena(2)
        val ordinary = coop.spawnEnemy(Bestiary.DOT, 100f, 100f)
        coop.makeElite(ordinary, Elite.SUPPORT)
        assertEquals(0, coop.enemies.elite[ordinary])

        val solo = arena()
        val boss = solo.spawnEnemy(Bestiary.LANCER, 100f, 100f)
        solo.makeElite(boss, Elite.COMMANDER)
        assertEquals(0, solo.enemies.elite[boss])

        val enemy = solo.spawnEnemy(Bestiary.DOT, 100f, 100f)
        val baseline = solo.enemies.hp[enemy]
        solo.makeElite(enemy, Elite.REGENERATOR)
        assertEquals(Elite.REGENERATOR, solo.enemies.elite[enemy])
        assertEquals(baseline, solo.enemies.hp[enemy], 0f)
        assertEquals(baseline * .24f, solo.enemies.eliteAidBudget[enemy], .001f)
    }

    @Test fun aWoundedRegeneratorPulsesAndRespectsItsLifetimeCap() {
        val world = arena()
        val enemy = world.spawnEnemy(Bestiary.DOT, world.players.x[0] + 345f, world.players.y[0])
        val pool = world.enemies
        world.makeElite(enemy, Elite.REGENERATOR)
        val maxHp = pool.maxHp[enemy]
        pool.hp[enemy] = maxHp * .35f
        val input = Array(MAX_PLAYERS) { PlayerInput() }
        var sawPulse = false
        repeat(340) {
            world.step(input)
            sawPulse = sawPulse || pool.eliteAidPulseUntil[enemy] > world.tick
        }
        assertTrue(sawPulse)
        assertTrue(pool.eliteRecoveryReceived[enemy] > 0f)
        assertTrue(pool.eliteRecoveryReceived[enemy] <= maxHp * .24f + .001f)
        assertEquals(maxHp * .24f,
            pool.eliteRecoveryReceived[enemy] + pool.eliteAidBudget[enemy], .001f)
    }
}
