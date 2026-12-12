package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.*
import dev.david.tessel.core.equipment.ArsenalStat as GearStat
import org.junit.Assert.*
import org.junit.Test

class RamRegenerationTest {
    private val melee = TankEvolution.entries.filter { it.melee }

    @Test fun allMeleeClassesRewardRecoveryRanksAndGearWithoutChangingCombatPower() {
        for (frame in melee) {
            val world = World(13L).apply { devSetFrame(frame) }
            val p = world.players
            val baseline = p.regenPerSecond(0)
            assertTrue(frame.label, baseline in .1f.. .15f)
            val damage = p.ramDamage(0)
            val shield = p.shieldTicks(0)
            val reach = p.ramReach(0)
            val knockback = p.ramKnockback(0)
            val heal = p.shopHeal(0)
            world.devSetUpgrade(Upgrades.REGEN, 3)
            val ranked = p.regenPerSecond(0)
            assertTrue(frame.label, ranked >= baseline * 4f)
            assertEquals(damage, p.ramDamage(0), 0f)
            assertEquals(shield, p.shieldTicks(0))
            assertEquals(reach, p.ramReach(0), 0f)
            assertEquals(knockback, p.ramKnockback(0), 0f)
            assertEquals(heal, p.shopHeal(0))
            p.applySoloArsenal(recoveryKit(), newRun = false)
            assertTrue(frame.label, p.regenPerSecond(0) > ranked * 1.25f)
        }
    }

    @Test fun optimizedRegenerationRecoversThreePipsInCombatWithShieldDepleted() {
        for (difficulty in Difficulty.entries) {
            val world = World(27L).apply {
                reset(seed = 27L, difficulty = difficulty)
                devSetFrame(TankEvolution.LANDMINE)
                spawning = false
            }
            val p = world.players
            world.devSetUpgrade(Upgrades.REGEN, 3)
            p.rankPowerBonus[0][Upgrades.REGEN] = 300
            p.applySoloArsenal(recoveryKit(), newRun = false)
            val interval = p.regenIntervalTicks(0)
            assertEquals(GameBalance.Tanks.Ram.Regeneration.minimumIntervalTicks, interval)
            assertTrue(interval > INVULN_TICKS)
            assertEquals(0, p.usefulCardLevels(0, Upgrades.REGEN, 1))
            p.hp[0] = 1
            p.shieldCooldown[0] = TICK_HZ * 10
            val input = Array(MAX_PLAYERS) { PlayerInput() }
            repeat(interval - 1) { world.step(input) }
            assertEquals(1, p.hp[0])
            repeat(interval * 2 + 1) { world.step(input) }
            assertEquals(4, p.hp[0])
            assertEquals(TICK_HZ * 10 - interval * 3, p.shieldCooldown[0])
            p.hp[0] = p.maxHp[0]
            repeat(interval * 2) { world.step(input) }
            assertEquals(p.maxHp[0], p.hp[0])
            assertEquals(0, p.regenProgress[0])
        }
    }

    @Test fun shopForecastHasExactNativeRecoveryAfterAnEquipmentAssistedPurchase() {
        val world = World(311L).apply {
            enableExpandedSoloSkills()
            devSetFrame(TankEvolution.FORTRESS)
            devOpenShop()
        }
        val p = world.players
        p.applySoloArsenal(recoveryKit(), newRun = false)
        val grade = CardRarity.RARE
        world.shop.devStock(world, listOf(CardCode.pack(Upgrades.REGEN, grade)))
        p.coins[0] = 9999
        val slot = (0 until SHOP_SLOTS).first { world.shop.item(0, it) == Upgrades.REGEN }
        val quote = world.shop.abilityData(world, 0)
        val key = TankMetric.REGEN.ordinal
        assertTrue(quote.forecasts[slot][key] < quote.metrics[key])
        assertTrue(world.shop.buy(world, 0, slot))
        assertEquals(p.regenPerSecond(0), 1f / quote.forecasts[slot][key], .0001f)
        assertEquals(1, p.levels[0][Upgrades.REGEN])
    }

    @Test fun savedMeleeRanksAndEquipmentKeepTheirRecoveryAfterResume() {
        val original = World(601L).apply {
            enableExpandedSoloSkills()
            devSetFrame(TankEvolution.GUARDIAN)
            devOpenShop()
        }
        val gear = recoveryKit()
        original.players.applySoloArsenal(gear, newRun = true, progress = ArsenalRunProgress.EMPTY)
        original.devSetUpgrade(Upgrades.REGEN, 2)
        original.players.rankPowerBonus[0][Upgrades.REGEN] = 45
        val checkpoint = Checkpoint.read(original.capture().write())!!
        val restored = World(602L).apply { restore(checkpoint, 602L, allowArsenal = true) { true } }
        assertEquals(2, restored.players.levels[0][Upgrades.REGEN])
        assertEquals(45, restored.players.rankPowerBonus[0][Upgrades.REGEN])
        assertEquals(gear, restored.players.soloArsenal)
        assertEquals(original.players.regenIntervalTicks(0), restored.players.regenIntervalTicks(0))
    }

    private fun recoveryKit(): ArsenalLoadout {
        val rarity = ArsenalRarity.MYTHIC
        val pieces = ArsenalSlot.available(rarity).filter { ArsenalCatalog.canRollModifier(it, GearStat.RECOVERY) }
        return ArsenalLoadout(pieces.map { slot ->
            val item = ArsenalCatalog.generate(slot.id + 1L, 123L, slot, rarity)
            item.copy(modifiers = List(item.modifierCapacity) {
                ArsenalModifier(GearStat.RECOVERY, GearStat.RECOVERY.rollRange(rarity).last)
            })
        })
    }
}
