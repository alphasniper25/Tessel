package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Difficulty
import org.junit.Assert.*
import org.junit.Test

class EnemyRoleAiTest {
    private fun arena(difficulty: Difficulty, diagnostics: Boolean = true): World =
        World(6).apply {
            reset(1, 6L, difficulty)
            spawning = false
            enemyAiDiagnosticsEnabled = diagnostics
            players.maxHp[0] = 100
            players.hp[0] = 100
        }

    @Test fun everyExistingIdHasARoleAndAuthoredBossIdentity() {
        val roles = (0 until Bestiary.size).map(EnemyRoleCatalog::role).toSet()
        assertEquals(EnemyRole.entries.toSet(), roles)
        assertEquals(EnemyRole.INTERCEPTOR, EnemyRoleCatalog.role(Bestiary.STALKER))
        assertEquals(EnemyRole.EVASIVE, EnemyRoleCatalog.role(Bestiary.DRIFTER))
        assertEquals(EnemyRole.SUPPORT, EnemyRoleCatalog.role(Bestiary.BROOD))
        assertEquals(EnemyRole.DEFENDER, EnemyRoleCatalog.role(Bestiary.DRONE))
        assertTrue(Bestiary.of(Bestiary.LANCER).boss)
        assertTrue(EnemyRoleCatalog.complements(EnemyRole.FLANKER, EnemyRole.SUPPRESSOR))
    }

    @Test fun anInterceptorProjectsVisibleMovementInEitherDirection() {
        fun prediction(direction: Float): Float {
            val w = arena(Difficulty.IMPOSSIBLE)
            val index = w.spawnEnemy(Bestiary.PIP, w.players.x[0] + 350f, w.players.y[0])
            val input = Array(MAX_PLAYERS) { PlayerInput() }.apply { this[0].moveY = direction }
            repeat(25) { w.step(input) }
            val sample = requireNotNull(w.enemyAiSample(index))
            assertEquals(EnemyRole.INTERCEPTOR, sample.role)
            assertEquals(0, sample.targetSeat)
            assertTrue(sample.steeringX in 0f..ARENA_W && sample.steeringY in 0f..ARENA_H)
            return sample.predictionY - w.players.y[0]
        }
        assertTrue(prediction(1f) > 15f)
        assertTrue(prediction(-1f) < -15f)
        assertEquals(0f, prediction(0f), .01f)
    }

    @Test fun farEnemiesTakeFewerDecisionsThanNearEnemies() {
        fun count(distance: Float): Long {
            val w = arena(Difficulty.HARD)
            w.players.x[0] = 240f
            w.spawnEnemy(Bestiary.DOT, 240f + distance, w.players.y[0])
            val idle = Array(MAX_PLAYERS) { PlayerInput() }
            repeat(55) { w.step(idle) }
            return w.enemyAiMetrics().decisions
        }
        assertTrue(count(165f) > count(870f))
    }

    @Test fun impossibleDashStillTelegraphsItsLockedCharge() {
        val w = arena(Difficulty.IMPOSSIBLE)
        val index = w.spawnEnemy(Bestiary.DASHER, w.players.x[0] + 90f, w.players.y[0])
        val enemies = w.enemies
        enemies.timer[index] = 0
        val input = Array(MAX_PLAYERS) { PlayerInput() }
        w.step(input)
        val entryX = enemies.x[index]
        val aim = enemies.angle[index]
        val warning = GameBalance.Enemies.RoleAi.Difficulties.IMPOSSIBLE.dashWarningTicks
        assertEquals(1, enemies.mode[index])
        repeat(warning - 1) { w.step(input) }
        assertEquals(1, enemies.mode[index])
        assertEquals(entryX, enemies.x[index], .01f)
        assertEquals(aim, enemies.angle[index], .001f)
        assertTrue(enemies.cue[index] > .85f)
        w.step(input)
        assertEquals(2, enemies.mode[index])
    }

    @Test fun impossibleEvasiveRolesDodgeMoreIncomingShotsThanEasy() {
        fun trials(difficulty: Difficulty): Long = (1..24).sumOf { id ->
            val w = arena(difficulty)
            val e = w.enemies
            val x = w.players.x[0] + 280f
            val y = w.players.y[0]
            val index = e.add(id, Bestiary.DRIFTER, x, y, 1000f)
            assertTrue(index >= 0)
            w.bullets.add(2000 + id, x - 118f, y, 450f, 0f, 45, 1f, 5f, 0, 0)
            val idle = Array(MAX_PLAYERS) { PlayerInput() }
            repeat(18) { w.step(idle) }
            val metrics = w.enemyAiMetrics()
            assertTrue(metrics.dodges <= metrics.dodgeAttempts)
            metrics.dodgeAttempts
        }
        assertEquals(0L, trials(Difficulty.EASY))
        assertTrue(trials(Difficulty.IMPOSSIBLE) > 0L)
    }

    @Test fun telemetryDoesNotAlterSeededSimulationOrLeakIntoASave() {
        val observed = arena(Difficulty.IMPOSSIBLE, true)
        val normal = arena(Difficulty.IMPOSSIBLE, false)
        val roles = intArrayOf(Bestiary.DOT, Bestiary.PIP, Bestiary.FANNER, Bestiary.WISP, Bestiary.BROOD)
        roles.forEachIndexed { index, type ->
            for (w in listOf(observed, normal)) {
                w.spawnEnemy(type, w.players.x[0] + 295f, w.players.y[0] + index * 36f - 72f)
            }
        }
        val controls = Array(MAX_PLAYERS) { PlayerInput() }
        repeat(235) { tick ->
            controls[0].moveY = if (tick % 60 < 30) -.5f else .5f
            observed.step(controls)
            normal.step(controls)
            assertEquals(normal.enemies.count, observed.enemies.count)
            assertEquals(normal.hostile.count, observed.hostile.count)
            for (i in 0 until normal.enemies.count) {
                assertEquals(normal.enemies.id[i], observed.enemies.id[i])
                assertEquals(normal.enemies.x[i], observed.enemies.x[i], 0f)
                assertEquals(normal.enemies.y[i], observed.enemies.y[i], 0f)
            }
        }
        assertTrue(observed.enemyAiMetrics().decisions > 0)
        assertTrue(observed.enemyAiMetrics().tacticalNanos > 0)
        assertTrue(observed.enemyAiMetrics().hostileShots > 0)
        assertEquals(0L, normal.enemyAiMetrics().decisions)
        assertArrayEquals(normal.capture().write(), observed.capture().write())
    }

    @Test fun isolatedSpawnReturnsStableIdsAndKeepsOneBossInTheArena() {
        val w = arena(Difficulty.NORMAL)
        assertEquals(-1, w.devSpawnEnemy(-1))
        val id = w.devSpawnEnemy(Bestiary.VENOM)
        assertTrue((0 until w.enemies.count).any { w.enemies.id[it] == id && w.enemies.type[it] == Bestiary.VENOM })
        assertTrue(w.devSpawnEnemy(Bestiary.HEXARCH) >= 0)
        assertEquals(-1, w.devSpawnEnemy(Bestiary.CORE))
        w.devOpenShop()
        assertEquals(-1, w.devSpawnEnemy(Bestiary.DOT))
    }
}
