package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StageTest {
    private val idle = Array(MAX_PLAYERS) { PlayerInput() }
    private val world = World(seed = 3).apply { spawning = false }

    private fun stepUntil(limit: Int, done: () -> Boolean): Int {
        var n = 0
        while (!done() && n < limit) {
            world.step(idle)
            n++
        }
        return n
    }

    @Test
    fun anEmptyArenaWaitsThreeSecondsAfterWaveEnds() {
        val ticks=stepUntil(STAGE_TICKS * 2) { world.phase == Phase.SHOP }
        assertEquals(STAGE_TICKS + Balance.CLEAR_SECONDS*TICK_HZ - 1,ticks)
        assertEquals(Phase.SHOP, world.phase)
        assertEquals(STAGE_TICKS, world.stageTicks)
    }

    @Test
    fun stragglersNeverVanishAndShopWaitsForFinalEnemy(){
        world.invincible=true
        stepUntil(STAGE_TICKS){world.stageTicks==STAGE_TICKS-1}
        val j=world.spawnEnemy(Bestiary.SLAB,ARENA_W*.75f,ARENA_H*.75f)
        assertTrue(j>=0)
        repeat(TICK_HZ*20){world.step(idle)}
        assertEquals(Phase.CLEAR,world.phase)
        assertEquals(1,world.enemies.count)
        assertEquals(0,world.clearSecondsLeft)
        world.enemies.hp[0]=0f
        val numbers=mutableSetOf<Int>()
        repeat(Balance.CLEAR_SECONDS*TICK_HZ-1){world.step(idle);numbers+=world.clearSecondsLeft}
        assertEquals((1..Balance.CLEAR_SECONDS).toSet(),numbers)
        assertEquals(Phase.CLEAR,world.phase)
        world.step(idle)
        assertEquals(Phase.SHOP,world.phase)
        assertEquals(0,world.enemies.count)
        assertFalse(world.events.has(Events.ENEMY_GONE))
    }

    @Test
    fun allBossesCanCoexistInDeveloperTrial(){
        world.invincible=true
        world.devAllBosses=true
        world.bringDevBoss()
        repeat(TICK_HZ*10){world.step(idle)}
        val types=(0 until world.enemies.count).map{world.enemies.type[it]}.toSet()
        assertTrue(types.containsAll(Bestiary.bossOrder.toList()+Bestiary.CORE))
        assertEquals(Phase.FIGHT,world.phase)
    }

    @Test
    fun coinsLeftOnTheFloorAreLostWhenTheShopOpens() {
        stepUntil(STAGE_TICKS) { world.stageTicks == STAGE_TICKS - 1 }
        world.coins.add(id = 900, x = 1500f, y = 600f, vx = 0f, vy = 0f, value = 4)
        stepUntil(TICK_HZ * 20) { world.phase == Phase.SHOP }
        assertEquals(dev.david.tessel.core.content.StageRewards.coins(1,0,0), world.players.coins[0])
        assertEquals(dev.david.tessel.core.content.StageRewards.coins(1,0,0), world.players.earned[0])
        assertEquals(0, world.coins.count)
    }

    @Test
    fun theShopWaitsWhileACoinIsStillOnItsWayToYou() {
        stepUntil(STAGE_TICKS) { world.stageTicks == STAGE_TICKS - 1 }
        world.coins.add(id = 901, x = world.players.x[0] + 6f, y = world.players.y[0], vx = 0f, vy = 0f, value = 4)
        stepUntil(TICK_HZ * 20) { world.phase == Phase.SHOP }
        assertEquals(4 + dev.david.tessel.core.content.StageRewards.coins(1,4,0), world.players.coins[0])
    }

    @Test
    fun nothingMovesInTheShop() {
        stepUntil(STAGE_TICKS * 2) { world.phase == Phase.SHOP }
        val tick = world.tick
        world.step(idle)
        assertEquals(tick, world.tick)
    }

    @Test
    fun theNextStageIsFasterAndPaysMore() {
        val speed1 = world.enemySpeedScale()
        stepUntil(STAGE_TICKS * 2) { world.phase == Phase.SHOP }
        world.nextStage()
        assertEquals(2, world.stage)
        assertEquals(Phase.FIGHT, world.phase)
        assertEquals(0, world.stageTicks)
        assertTrue(world.enemySpeedScale() > speed1)
    }

    @Test
    fun enemiesStartSlowerThanTheirListedSpeed() {
        assertTrue(world.enemySpeedScale() < 0.8f)
    }

    @Test
    fun enemiesToughenAfterTheFirstZone() {
        val openingScale = 1.5f * Difficulty.NORMAL.toughness
        assertEquals(openingScale, world.enemyHpScale(), .00001f)
        repeat(3) {
            stepUntil(STAGE_TICKS * 2) { world.phase == Phase.SHOP }
            world.nextStage()
        }
        assertEquals(4, world.stage)
        assertTrue(world.enemyHpScale() > openingScale)
    }

    @Test
    fun difficultyScalesSpeedAndToughness() {
        world.reset(seed = 1, difficulty = Difficulty.HARD)
        val hard = world.enemySpeedScale()
        val hardHp = world.enemyHpScale()
        world.reset(seed = 1, difficulty = Difficulty.EASY)
        assertTrue(hard > world.enemySpeedScale())
        assertTrue(hardHp > world.enemyHpScale())
        assertEquals(Difficulty.EASY, world.difficulty)
    }

    @Test
    fun aFallenTeammateReturnsForTheNextStage() {
        world.reset(players = 2, seed = 4)
        world.players.hp[1] = 0
        stepUntil(STAGE_TICKS * 2) { world.phase == Phase.SHOP }
        world.nextStage()
        assertEquals(START_HP / 2, world.players.hp[1])
        assertFalse(world.over)
    }
}

/** What a player starts with on Normal, which these worlds use. */
private val START_HP = Balance.PLAYER_HP + Difficulty.NORMAL.bonusHp
