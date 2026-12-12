package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.ExpansionProfile
import dev.david.tessel.core.content.OrganicResearch
import dev.david.tessel.core.content.PassiveExpansion
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalModifier
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalStat
import dev.david.tessel.core.net.Echo
import dev.david.tessel.core.net.MAX_MESSAGE
import dev.david.tessel.core.net.Protocol
import dev.david.tessel.core.net.Snapshot
import dev.david.tessel.core.net.Wire
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class DirectionalRamTest {
    private val melee = TankEvolution.entries.filter { it.melee }

    @Test fun directionalFramesAimIndependentlyOfMovementAndShield() {
        for (frame in melee.filter { RamGeometry.weapon(it)?.centered == false }) for (difficulty in Difficulty.entries) {
            val world = World(71L).apply {
                reset(seed = 71L, difficulty = difficulty)
                devSetFrame(frame)
                spawning = false
            }
            val p = world.players
            val distance = Balance.PLAYER_RADIUS + Bestiary.of(Bestiary.SLAB).radius + 5f
            val front = target(world, p.x[0] + distance, p.y[0])
            val rear = target(world, p.x[0] - distance, p.y[0])
            p.shieldCooldown[0] = 100
            val inputs = Array(MAX_PLAYERS) { PlayerInput() }
            inputs[0].aimX = 1f
            world.step(inputs)
            assertEquals(frame.label, 0f, p.dealt[0], 0f)
            inputs[0].fire = true
            inputs[0].moveX = -.25f
            world.step(inputs)
            assertEquals(frame.label, p.ramStrikeDamage(0), HP - world.enemies.hp[front], .002f)
            assertEquals(frame.label, HP, world.enemies.hp[rear], 0f)
            assertEquals(frame.label, 0, world.bullets.count)
            assertEquals(frame.label, 0, p.taken[0])
            assertEquals(frame.label, 98, p.shieldCooldown[0])
        }
    }

    @Test fun repeatContactsArePerEnemyAndPerSeatAndBounded() {
        val world = World(83L).apply { reset(2, 83L); spawning = false; remote[1] = true }
        val p = world.players
        p.evolution[1] = TankEvolution.BLITZ
        p.x[0] = p.x[1] - 200f
        val distance = Balance.PLAYER_RADIUS + Bestiary.of(Bestiary.SLAB).radius + 4f
        val j = target(world, p.x[1] + distance, p.y[1])
        val e = world.enemies
        val inputs = Array(MAX_PLAYERS) { PlayerInput() }
        inputs[1].aimX = 1f
        inputs[1].fire = true
        fun stepPinned() {
            e.x[j] = p.x[1] + distance
            e.y[j] = p.y[1]
            e.kx[j] = 0f
            e.ky[j] = 0f
            world.step(inputs)
        }
        stepPinned()
        val damage = p.dealt[1]
        assertTrue(damage > 0f)
        assertEquals(0f, p.dealt[0], 0f)
        assertTrue(e.ramHitAt[1][j] > world.tick)
        assertEquals(0, e.ramHitAt[0][j])
        assertTrue(hypot(e.kx[j], e.ky[j]) in 1f..GameBalance.Tanks.Ram.maximumKnockback)
        val packet = Wire.buffer(MAX_MESSAGE * 2)
        val events = Events()
        Protocol.writeSnapshot(packet, world, false, false, 0, events, events, events, 1, Echo())
        val snapshot = Snapshot()
        Protocol.readSnapshot(Wire.open(Wire.finish(packet)), snapshot)
        assertEquals(1f, snapshot.aimX[1], .01f)
        assertEquals(p.ramRadius(1), snapshot.bulletRadius[1], 0f)
        repeat(p.ramContactTicks(1) - 1) { stepPinned() }
        assertEquals(damage, p.dealt[1], .001f)
        stepPinned()
        assertEquals(2f * damage, p.dealt[1], .001f)
        assertEquals(0f, e.kx[j], 0f)

        e.clear()
        val replacement = target(world, p.x[1] + distance, p.y[1])
        assertEquals(j, replacement)
        stepPinned()
        assertEquals(3f * damage, p.dealt[1], .001f)
    }

    @Test fun gearAndPurchasedSizeUseTheSameGeometryAndStats() {
        val frame = TankEvolution.SPIKE
        val p = PlayerState().apply { reset(1); evolution[0] = frame }
        val base = p.ramRadius(0)
        val rarity = ArsenalRarity.EPIC
        val item = ArsenalItem(1, ArsenalArchetype.DENSE_AMMO, rarity, rarity.rollRange.last,
            modifiers = listOf(ArsenalModifier(ArsenalStat.CALIBER, 8)))
        p.applySoloArsenal(ArsenalLoadout(listOf(item)), newRun = true)
        assertTrue(p.ramRadius(0) > base)
        val gearedReach = p.ramReach(0)
        p.levels[0][Upgrades.CALIBER] = 1
        assertTrue(p.ramReach(0) > gearedReach)
        assertEquals(p.ramRadius(0), p.bulletRadius(0), 0f)
        assertEquals(Balance.PLAYER_RADIUS + p.ramReach(0),
            RamGeometry.offset(frame, p.ramRadius(0)) + p.ramRadius(0), .001f)
        p.levels[0][Upgrades.CALIBER] = 100
        assertEquals(base * GameBalance.Tanks.Ram.maximumSizeScale, p.ramRadius(0), .001f)
        assertEquals(0, p.usefulCardLevels(0, Upgrades.CALIBER, 1))
    }

    @Test fun defaultPulseUsesTheRamImpactEvenWithTheShieldDepleted() {
        for (frame in melee) {
            val w = World(10L).apply { devSetFrame(frame); spawning = false }
            val p = w.players
            p.expansionProfiles[0] = ExpansionProfile.fromOwned(setOf(OrganicResearch.root(frame),
                PassiveExpansion.root(PassiveExpansion.familyId(frame))))
            p.shieldCooldown[0] = 100
            val j = target(w, p.x[0] + p.pulseReach(0) * .5f, p.y[0])
            val expected = p.ramDamage(0) * p.technique(0).pulseStrength(p.techniqueRank(0))
            assertTrue(frame.label, w.activateTechnique(0))
            assertEquals(frame.label, expected, HP - w.enemies.hp[j], .002f)
            assertEquals(frame.label, 100, p.shieldCooldown[0])
        }
    }

    private fun target(world: World, x: Float, y: Float): Int =
        world.spawnEnemy(Bestiary.SLAB, x, y).also {
            world.enemies.hp[it] = HP
            world.enemies.maxHp[it] = HP
        }

    private companion object { const val HP = 1000f }
}
