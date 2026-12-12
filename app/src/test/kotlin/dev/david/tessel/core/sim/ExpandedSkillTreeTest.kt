package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class ExpandedSkillTreeTest {
    private fun fingerprint(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun shop(frame: TankEvolution = TankEvolution.BASIC, difficulty: Difficulty = Difficulty.NORMAL): World {
        return World(71).apply {
            reset(1,71,difficulty)
            enableExpandedSoloSkills()
            adopt(40,17,Phase.SHOP,0,1,difficulty,-1,0f)
            players.evolution[0] = frame
            players.coins[0] = 100_000
            shop.open(this)
        }
    }

    @Test fun legacyMultiplayerRankScheduleRemainsStable() {
        for (capacity in 1..16) {
            var previous = 0
            for (stage in 1..50) {
                val limit = Upgrades.soloRankLimit(capacity, stage)
                assertTrue(limit in maxOf(1, previous)..capacity)
                for (rank in 1..capacity) {
                    assertEquals(rank <= limit, Upgrades.soloRankStage(rank, capacity) <= stage)
                }
                previous = limit
            }
            assertEquals(capacity, previous)
        }
    }

    @Test fun legacyRanksAndLockedQuoteSurviveTheRemovalOfSoloStageGates() {
        val w = shop()
        val id = Upgrades.DAMAGE
        val capacity = w.shop.rankCapacity(w, 0, id)
        val currentLimit = Upgrades.soloRankLimit(capacity, w.stage)
        assertTrue(currentLimit < capacity)
        val save = w.capture().apply {
            stockSaved[0] = true
            levels[0][id] = currentLimit
            stock[0][0] = CardCode.pack(id, CardRarity.LEGENDARY)
            locked[0][0] = true
            quotes[0][0] = 33
        }
        w.restore(checkNotNull(Checkpoint.read(save.write())), 71, allowArsenal = true) { true }
        assertEquals(capacity - w.players.levels[0][id], w.shop.remainingLevels(w, 0, id))
        assertEquals(1, w.shop.levelsBought(w, 0, 0))
        assertTrue(w.shop.price(w, 0, 0) <= 33)
        assertTrue(w.shop.buy(w, 0, 0))
        assertEquals(currentLimit + 1, w.players.levels[0][id])
        w.restore(checkNotNull(Checkpoint.read(w.capture().write())), 72, allowArsenal = true) { true }
        assertEquals(currentLimit + 1, w.players.levels[0][id])
        assertEquals(capacity - w.players.levels[0][id], w.shop.remainingLevels(w, 0, id))
    }

    @Test fun directSoloLanesFollowTheActualFrameAcrossEveryDifficulty() {
        for (frame in TankEvolution.entries) {
            val map = UpgradeNetwork.createWithEquipment(frame, emptyList(), expandedSolo = true)
            assertTrue(frame.label, map.ids.none(Upgrades::isReserve))
            val secondary = if (frame.melee) Upgrades.SHIELD_RECHARGE else Upgrades.FIRE_RATE
            assertTrue(frame.label, map.ids.containsAll(listOf(
                Upgrades.DAMAGE, secondary, Upgrades.DAMAGE_RESISTANCE, Upgrades.PICKUP_EFFICIENCY,
            )))
            assertEquals(frame.drones, Upgrades.DRONE_SPEED in map.ids)
            assertEquals(!frame.drones && !frame.melee, Upgrades.VELOCITY in map.ids)
            assertTrue(map.lanes.first { it.id == Upgrades.DAMAGE }.nodes.size > Upgrades.runCap(Upgrades.DAMAGE))
            for (difficulty in Difficulty.entries) {
                val w = shop(frame, difficulty)
                val before = w.players.coins[0]
                val reroll = w.shop.rerollPrice(w,0)
                assertTrue(w.shop.reroll(w,0))
                assertEquals(before-reroll,w.players.coins[0])
                for (id in (0 until SHOP_SLOTS).map { w.shop.item(0,it) }) assertTrue(id in map.ids)
            }
        }
    }

    @Test fun oldReserveRanksAndStrengthSurviveWhileOnlyStaleStockIsReplaced() {
        val old = World(71)
        old.adopt(40,17,Phase.SHOP,0,1,Difficulty.NORMAL,-1,0f)
        val legacy = old.players
        legacy.coins[0] = 920
        legacy.hp[0] = 12
        legacy.maxHp[0] = 17
        for (id in Upgrades.RESERVE_POWER..Upgrades.RESERVE_DRIVE) {
            legacy.levels[0][id] = 3
            legacy.rankPowerBonus[0][id] = 50
            legacy.upgradeSpent[0][id] = 170
        }
        val damage = legacy.damage(0)
        val movement = legacy.moveSpeed(0)
        val buys = legacy.bought(0)
        val stock = old.capture().apply {
            stockSaved[0] = true
            stock[0][0] = CardCode.pack(Upgrades.RESERVE_HULL,CardRarity.LEGENDARY)
            stock[0][1] = CardCode.pack(Upgrades.DAMAGE,CardRarity.COMMON)
            locked[0][0] = true
            locked[0][1] = true
            quotes[0][0] = 19
            quotes[0][1] = 13
            rerolls[0] = 4
        }
        val originalBytes = stock.write()
        // Generated with the Build 99 native compiler artifact and the same legacy inputs.
        assertEquals(646,originalBytes.size)
        assertEquals("7a1e6cc31d3d905a43fe2e301a2f38589c85b40215f0d7ccfa454cee972afbb1",fingerprint(originalBytes))
        var saved = checkNotNull(Checkpoint.read(originalBytes))
        assertEquals(31,saved.loadedUpgradeCount)
        assertArrayEquals(originalBytes,saved.write())
        val world = World(81)
        val rerollPrice = Upgrades.rerollPrice(17,4)
        repeat(2) {
            world.restore(saved,81,allowArsenal=true) { true }
            val resumed = world.players
            assertEquals(920,resumed.coins[0])
            assertEquals(12,resumed.hp[0])
            assertEquals(17,resumed.maxHp[0])
            assertEquals(damage,resumed.damage(0),.0001f)
            assertEquals(movement,resumed.moveSpeed(0),.0001f)
            assertEquals(buys,resumed.bought(0))
            for (id in Upgrades.RESERVE_POWER..Upgrades.RESERVE_DRIVE) {
                assertEquals(3,resumed.levels[0][id])
                assertEquals(170,resumed.upgradeSpent[0][id])
                assertEquals(50,resumed.rankPowerBonus[0][id])
            }
            assertTrue(world.shop.item(0,0) >= 0)
            assertFalse(Upgrades.isReserve(world.shop.item(0,0)))
            assertFalse(world.shop.locked(0,0))
            assertEquals(CardCode.pack(Upgrades.DAMAGE,CardRarity.COMMON),world.shop.raw(0,1))
            assertEquals(-1,world.shop.item(0,2))
            assertTrue(world.shop.locked(0,1))
            assertEquals(rerollPrice,world.shop.rerollPrice(world,0))
            saved = checkNotNull(Checkpoint.read(world.capture().write()))
            assertEquals(13,saved.quotes[0][1])
            assertEquals(4,saved.rerolls[0])
            assertEquals(Upgrades.count,saved.loadedUpgradeCount)
        }
    }

    @Test fun newRanksForecastActualStatsAndPersistLegendaryStrength() {
        val examples = listOf(
            Triple(Upgrades.DAMAGE_RESISTANCE,TankEvolution.RAMMER,TankMetric.DAMAGE_RESISTANCE),
            Triple(Upgrades.PICKUP_EFFICIENCY,TankEvolution.BASIC,TankMetric.PICKUP_EFFICIENCY),
            Triple(Upgrades.DRONE_SPEED,TankEvolution.OVERSEER,TankMetric.DRONE_SPEED),
            Triple(Upgrades.VELOCITY,TankEvolution.PRISM,TankMetric.PROJECTILE_SPEED),
        )
        for ((id,frame,metric) in examples) {
            val w = shop(frame)
            w.shop.devStock(w,listOf(CardCode.pack(id,CardRarity.LEGENDARY)))
            val data = w.shop.abilityData(w,0)
            val forecast = data.forecasts[0][metric.ordinal]
            assertTrue(frame.label, forecast > data.metrics[metric.ordinal])
            val quote = w.shop.price(w,0,0)
            assertTrue(w.shop.buy(w,0,0))
            assertEquals(100_000-quote,w.players.coins[0])
            assertEquals(forecast,AbilityShopData.values(w.players,0)[metric.ordinal],.0001f)
            val saved = checkNotNull(Checkpoint.read(w.capture().write()))
            assertEquals(quote,saved.upgradeSpent[0][id])
            assertTrue(saved.rankPowerBonus[0][id] > 0)
            w.restore(saved,73,allowArsenal=true) { true }
            assertEquals(forecast,AbilityShopData.values(w.players,0)[metric.ordinal],.0001f)
        }
    }

    @Test fun anOldSoldOutShopRecoversDirectStockWithoutPayingForAReroll() {
        val saved = Checkpoint(Difficulty.NORMAL, 17, 100, 1, true, 3).apply {
            loadedUpgradeCount = Upgrades.RESERVE_POWER
            present[0] = true
            hp[0] = 10
            maxHp[0] = 10
            stockSaved[0] = true
            for (id in 0 until Upgrades.RESERVE_POWER) levels[0][id] = Upgrades.of(id).maxLevel
        }
        val w = World(71)
        w.restore(saved,71,allowArsenal=true) { true }
        assertEquals(0,w.players.coins[0])
        assertTrue((0 until SHOP_SLOTS).all { w.shop.item(0,it) >= 0 && !Upgrades.isReserve(w.shop.item(0,it)) })
    }

    @Test fun resistanceAndEfficiencyFeedTheNativeDamageAndPickupPaths() {
        fun trial(train: Boolean): Pair<Int, Int> {
            val w = shop()
            w.players.coins[0] = 0
            if (train) {
                w.players.levels[0][Upgrades.DAMAGE_RESISTANCE] = 3
                w.players.levels[0][Upgrades.PICKUP_EFFICIENCY] = 3
            }
            w.players.hp[0] = 100
            w.players.maxHp[0] = 100
            w.hurtPlayer(0,Cause.NONE,loss=30,allowRam=false)
            val lost = 100 - w.players.hp[0]
            w.adopt(40,17,Phase.FIGHT,0,1,Difficulty.NORMAL,-1,0f)
            w.spawning = false
            w.coins.add(1,w.players.x[0],w.players.y[0],0f,0f,200)
            w.step(Array(MAX_PLAYERS) { PlayerInput() })
            return lost to w.players.coins[0]
        }
        val baseline = trial(false)
        val trained = trial(true)
        assertTrue(trained.first < baseline.first)
        assertTrue(trained.second > baseline.second)
    }

    @Test fun equipmentExtendsTheNewLanesWithoutAddingOneToAnIncompatibleFrame() {
        val w = shop()
        val item = ArsenalItem(1,ArsenalArchetype.LAMINATE_ARMOR,ArsenalRarity.MYTHIC,ArsenalRarity.MYTHIC.rollRange.first)
        w.players.applySoloArsenal(ArsenalLoadout(listOf(item)),newRun=false)
        val affinity = ArsenalUpgradeOpportunities.affinityFor(item, TankEvolution.BASIC)
        assertEquals(Upgrades.runCap(affinity, true) + item.rarity.id + 1, w.shop.rankCapacity(w, 0, affinity))
        assertFalse(w.shop.offered(w,0,Upgrades.DRONE_SPEED))
        w.reset(2,71,Difficulty.NORMAL)
        w.adopt(40,17,Phase.SHOP,0,2,Difficulty.NORMAL,-1,0f)
        assertTrue(w.shop.reservesOpen(w,0))
        assertFalse(w.shop.offered(w,0,Upgrades.DAMAGE_RESISTANCE))
        val encoded = w.capture().write()
        assertEquals(532,encoded.size)
        assertEquals("fb4d99a1416f50537cefde5160fd14b4f00ee4279c0df36dc4ea3f1249335357",fingerprint(encoded))
        assertEquals(31,checkNotNull(Checkpoint.read(encoded)).loadedUpgradeCount)
        assertArrayEquals(encoded,checkNotNull(Checkpoint.read(encoded)).write())
    }
}
