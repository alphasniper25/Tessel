package dev.david.tessel.core.sim

import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.rng.Rng
import org.junit.Assert.*
import org.junit.Test

class SkillTreeEconomyTest {
    private fun shop(stage: Int = 6): World = World(71).apply {
        reset(1, 71, Difficulty.NORMAL)
        enableExpandedSoloSkills()
        adopt(40, stage, Phase.SHOP, 0, 1, Difficulty.NORMAL, -1, 0f)
        players.coins[0] = 100_000
        shop.open(this)
    }

    private fun World.offer(id: Int, tier: CardRarity = CardRarity.COMMON, promotion: Boolean = false) {
        val checkpoint = capture().apply {
            stockSaved[0] = true
            utilityShop = true
            stock[0][0] = if (promotion) CardCode.promotion(id, tier) else CardCode.pack(id, tier)
        }
        restore(checkNotNull(Checkpoint.read(checkpoint.write())), 71, allowArsenal = true) { true }
    }

    @Test fun freeRefreshConsumesOneAllowanceAndReloadDoesNotGrantItAgain() {
        val w = shop()
        w.offer(Upgrades.FREE_REROLL)
        val shield = w.players.shieldTicks(0)
        val damage = w.players.damage(0)
        assertTrue(w.shop.buy(w, 0, 0))
        assertEquals(1, w.shop.ownedRanks(w, 0, Upgrades.FREE_REROLL))
        assertEquals(0, w.players.levels[0][Upgrades.FREE_REROLL])
        assertEquals(shield, w.players.shieldTicks(0))
        assertEquals(damage, w.players.damage(0), .0001f)
        val coins = w.players.coins[0]
        assertEquals(0, w.shop.rerollPrice(w, 0))
        assertTrue(w.shop.reroll(w, 0))
        assertEquals(coins, w.players.coins[0])
        w.restore(checkNotNull(Checkpoint.read(w.capture().write())), 74, allowArsenal = true) { true }
        assertEquals(0, w.shop.freeRefreshesLeft(w, 0))
        assertTrue(w.shop.rerollPrice(w, 0) > 0)
        w.adopt(40, 7, Phase.SHOP, 0, 1, Difficulty.NORMAL, -1, 0f)
        w.shop.open(w)
        assertEquals(1, w.shop.freeRefreshesLeft(w, 0))
    }

    @Test fun luckIsCompactAndOddsRemainNormalizedAndNonGuaranteed() {
        val w = shop(20)
        val id = Upgrades.UPGRADE_LUCK
        repeat(2) { w.offer(id); assertTrue(w.shop.buy(w, 0, 0)) }
        assertEquals(2, w.shop.ownedRanks(w, 0, id))
        assertEquals(2, w.shop.structuralCapacity(w, 0, id))
        w.offer(id)
        assertFalse(w.shop.canBuy(w, 0, 0))
        val base = CardRarity.weights(0)
        val enhanced = w.shop.abilityData(w, 0).rarityWeights
        assertEquals(100, enhanced.sum())
        assertEquals(3, base.last())
        assertEquals(7, enhanced.last())
        val random = Rng(148)
        val count = (1..20_000).count { CardRarity.roll(random, w.shop.luckPoints(w, 0)) == CardRarity.LEGENDARY }
        assertTrue(count in 1250..1550)
    }

    @Test fun ordinaryRanksAndSuccessivePromotionsRiseInPrice() {
        val w = shop(20)
        val id = Upgrades.SPEED
        w.offer(id)
        val first = w.shop.price(w, 0, 0)
        assertTrue(w.shop.buy(w, 0, 0))
        w.offer(id)
        assertTrue(w.shop.price(w, 0, 0) > first)
        var previous = 0
        for (tier in CardRarity.entries.drop(1)) {
            w.offer(id, tier, promotion = true)
            val price = w.shop.price(w, 0, 0)
            assertTrue(price > previous)
            previous = price
            assertEquals(1, w.shop.targetRank(w, 0, 0))
            assertTrue(w.shop.buy(w, 0, 0))
            assertEquals(1, w.shop.ownedRanks(w, 0, id))
            assertEquals(listOf(tier), w.shop.ownedRarities(w, 0, id))
        }
    }

    @Test fun cataclysmUsesSeparateTacticsAndDoesNotPersistAsPublicDifficulty() {
        val w = World(109).apply { reset(1, 109, Difficulty.IMPOSSIBLE) }
        val ordinary = w.enemyRoleProfile
        w.enableCataclysmPrototype()
        assertTrue(w.cataclysmPrototype)
        assertEquals(Difficulty.IMPOSSIBLE, w.difficulty)
        assertTrue(w.enemyRoleProfile.nearTicks < ordinary.nearTicks)
        assertTrue(w.enemyRoleProfile.spawnMix > ordinary.spawnMix)
        assertEquals(4, Difficulty.entries.size)
        w.reset(1, 109, Difficulty.IMPOSSIBLE)
        assertFalse(w.cataclysmPrototype)
        assertEquals(ordinary, w.enemyRoleProfile)
        w.reset(2, 109, Difficulty.IMPOSSIBLE)
        assertThrows(IllegalArgumentException::class.java) { w.enableCataclysmPrototype() }
    }
}
