package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class BossRehearsalAndFleetTest {
    private val controls = Array(MAX_PLAYERS) { PlayerInput() }

    @Test fun allTenEncountersUseCampaignEconomyChoicesAndRealBosses() {
        for (difficulty in Difficulty.entries) for (boss in 5..50 step 5) {
            var milestoneWallet = 0
            for (everyShop in listOf(false, true)) {
                val w = World(seed = 86).apply { reset(1, 86, difficulty) }
                w.startBossRehearsal(boss, everyShop)
                var last = 0
                var wallet = 0
                while (w.phase == Phase.SHOP) {
                    assertTrue(w.stage > last && w.stage < boss)
                    assertTrue(w.players.coins[0] > wallet)
                    if (everyShop) assertEquals(last + 1, w.stage)
                    else assertTrue(w.stage % 5 == 0 || w.stage == boss - 1)
                    if (w.shop.perkPending(0)) {
                        val before = w.stage
                        w.advanceBossRehearsal()
                        assertEquals(before, w.stage)
                        while (w.shop.perkPending(0)) assertTrue(w.shop.pickPerk(w, 0, 0))
                    }
                    wallet = w.players.coins[0]
                    last = w.stage
                    w.advanceBossRehearsal()
                }
                if (!everyShop) milestoneWallet = wallet else assertEquals(milestoneWallet, wallet)
                assertEquals(boss - 1, last)
                assertEquals(boss, w.stage)
                assertEquals(Phase.FIGHT, w.phase)
                repeat(100) { w.step(controls) }
                val bosses = (0 until w.enemies.count).filter { Bestiary.of(w.enemies.type[it]).boss }
                assertEquals(if (boss == 30) 2 else 1, bosses.size)
                assertTrue(bosses.all { w.enemies.type[it] == Bestiary.campaignBoss(boss) })
                w.reset()
                assertEquals(0, w.rehearsalBossStage)
            }
        }
    }

    @Test fun shopPurchasesCarryAndSingleEncounterEnds() {
        val w = World(seed = 86)
        w.startBossRehearsal(5, false)
        val slot = (0..2).first { w.shop.canBuy(w, 0, it) }
        val id = w.shop.item(0,slot)
        val quote = w.shop.price(w,0,slot)
        val balance = w.players.coins[0]
        assertTrue(w.shop.buy(w,0,slot))
        w.advanceBossRehearsal()
        assertTrue(w.players.levels[0][id] > 0)
        assertEquals(balance-quote,w.players.coins[0])
        repeat(100) { w.step(controls) }
        w.invincible = true
        repeat(1000) {
            for (i in 0 until w.enemies.count) {
                if (w.enemies.hp[i] > 0) w.damageEnemy(i, 100000f, 0f, 0f, 0)
            }
            w.step(controls)
        }
        assertEquals(Phase.OVER,w.phase)
        assertTrue(w.victory)
    }

    @Test fun secondGuardTapSteersTheWingAndRoundTripsForGuests() {
        val w = World(seed = 86)
        w.reset(2, 86)
        w.practice = true
        w.spawning = false
        val pl = w.players
        val p = 1
        val frame = TankEvolution.OVERSEER
        pl.evolution[p] = frame
        repeat(350) { w.step(controls) }
        assertTrue(w.commandDrones(p,2,frame.ordinal))
        assertEquals(2,pl.expansionProfiles[p].droneCommand(frame))
        assertTrue(w.commandDrones(p,2,frame.ordinal))
        controls[p].apply { fire=true; aimX=1f }
        repeat(100) { w.step(controls) }
        val wing = w.droneWing
        val leader = wing.manualLeader[p]
        assertEquals(p*DroneWing.LIMIT,leader)
        assertTrue((leader until leader+8).all { wing.x[it] > pl.x[p]+150 })
        wing.hp[leader] = 0
        w.step(controls)
        val successor = wing.manualLeader[p]
        assertTrue(successor > leader)
        repeat(50) { w.step(controls) }
        assertTrue(wing.hp[leader] > 0)
        assertEquals(successor, wing.manualLeader[p])
        assertEquals(3,Checkpoint.read(w.capture().write())!!.expansionProfiles[p].droneCommand(frame))
        val buffer = Wire.buffer(MAX_MESSAGE)
        Protocol.writeSnapshot(buffer,w,false,false,0,Events(),Events(),Events(),0,Echo())
        val s = Snapshot()
        Protocol.readSnapshot(Wire.open(Wire.finish(buffer)),s)
        assertEquals(successor,s.droneLeader[p]); assertEquals(3,s.droneCommand[p]); assertEquals(0,s.droneCommand[0])
        controls[p].clear()
        repeat(110) { w.step(controls) }
        assertTrue((leader until leader+8).all { hypot(wing.x[it]-pl.x[p],wing.y[it]-pl.y[p]) < 100f })
        assertTrue(w.commandDrones(p,2,frame.ordinal))
        assertEquals(2,pl.expansionProfiles[p].droneCommand(frame))
        assertTrue(w.commandDrones(p,0,frame.ordinal))
        assertEquals(0,pl.expansionProfiles[p].droneCommand(frame))
    }
}
