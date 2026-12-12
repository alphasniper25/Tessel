package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.rng.Rng
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Test

class SkillTreeEconomyTest {
    private fun shop(stage: Int = 6, difficulty: Difficulty = Difficulty.NORMAL): World = World(71).apply {
        reset(1, 71, difficulty)
        enableExpandedSoloSkills()
        adopt(40, stage, Phase.SHOP, 0, 1, difficulty, -1, 0f)
        players.coins[0] = 100_000
        shop.open(this)
    }

    private fun World.offer(id: Int, tier: CardRarity = CardRarity.COMMON) {
        val checkpoint = capture().apply {
            stockSaved[0] = true
            utilityShop = true
            stock[0][0] = CardCode.pack(id, tier)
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
        val w = shop(21)
        val id = Upgrades.UPGRADE_LUCK
        repeat(2) { w.offer(id); assertTrue(w.shop.buy(w, 0, 0)) }
        assertEquals(2, w.shop.ownedRanks(w, 0, id))
        assertEquals(2, w.shop.structuralCapacity(w, 0, id))
        w.offer(id)
        assertFalse(w.shop.canBuy(w, 0, 0))
        val base = CardRarity.weights(0)
        val enhanced = w.shop.abilityData(w, 0).rarityWeights
        assertEquals(100, enhanced.sum())
        assertEquals(3, base[CardRarity.LEGENDARY.ordinal])
        assertEquals(7, enhanced[CardRarity.LEGENDARY.ordinal])
        val random = Rng(148)
        val count = (1..20_000).count { CardRarity.roll(random, w.shop.luckPoints(w, 0)) == CardRarity.LEGENDARY }
        assertTrue(count in 1250..1550)
    }

    @Test fun ordinaryRanksAndSuccessivePromotionsRiseInPrice() {
        val w = shop(21)
        val id = Upgrades.SPEED
        w.offer(id)
        val first = w.shop.price(w, 0, 0)
        assertTrue(w.shop.buy(w, 0, 0))
        w.offer(id)
        assertTrue(w.shop.price(w, 0, 0) > first)
        var previous = 0
        for (from in CardRarity.entries.take(CardRarity.LEGENDARY.ordinal)) {
            val price = checkNotNull(w.shop.promotionPrice(w, 0, id, 1, from))
            assertTrue(price > previous)
            previous = price
            assertTrue(w.shop.promote(w, 0, id, 1, from))
            assertEquals(1, w.shop.ownedRanks(w, 0, id))
            assertEquals(listOf(CardRarity.entries[from.ordinal + 1]), w.shop.ownedRarities(w, 0, id))
        }
        assertNull(w.shop.promotionPrice(w, 0, id, 1, CardRarity.LEGENDARY))
        assertFalse(w.shop.promote(w, 0, id, 1, CardRarity.LEGENDARY))
    }

    @Test fun outwardPricingMatrixIncreasesAcrossEveryLaneRankAndRarity() {
        val promotionTargets = CardRarity.entries.subList(1, CardRarity.LEGENDARY.ordinal + 1)
        for (difficulty in Difficulty.entries) for (stage in listOf(1, 25, 50)) {
            val w = shop(stage, difficulty)
            w.players.perks[0] = 1 shl Perks.HAGGLER
            for (id in 0 until Upgrades.count) {
                val purchases = IntArray(CardRarity.entries.size)
                val promotions = IntArray(promotionTargets.size)
                for (rank in 1..127) {
                    var previousRarity = 0
                    for (tier in CardRarity.entries) {
                        val price = w.shop.outwardPrice(w, 0, id, rank, tier)
                        assertTrue("purchase $id/$rank/$tier at $stage on $difficulty",
                            price > previousRarity && price > purchases[tier.ordinal])
                        purchases[tier.ordinal] = price
                        previousRarity = price
                    }
                    previousRarity = 0
                    for ((step, tier) in promotionTargets.withIndex()) {
                        val price = w.shop.outwardPrice(w, 0, id, rank, tier, promotion = true)
                        assertTrue("promotion $id/$rank/$tier at $stage on $difficulty",
                            price > previousRarity && price > promotions[step])
                        promotions[step] = price
                        previousRarity = price
                    }
                }
            }
        }
    }

    @Test fun affinityRankPurchaseAndPromotionUseTheSamePersistentNodeQuotes() {
        val w = shop(25, Difficulty.HARD)
        val id = Upgrades.SPEED
        val base = Upgrades.runCap(id, true)
        val gear = (1L..500).asSequence().map {
            ArsenalItem(it, ArsenalArchetype.RAIL_BARREL, ArsenalRarity.LEGENDARY, ArsenalRarity.LEGENDARY.rollRange.first)
        }.first { it.skillAffinity == id }
        w.players.applySoloArsenal(ArsenalLoadout(listOf(gear)), newRun = false, progress = ArsenalRunProgress.EMPTY)
        assertTrue(w.shop.structuralCapacity(w, 0, id) > base)
        w.players.levels[0][id] = base
        w.players.rankPowerBonus[0][id] = Upgrades.rankPower(id, base, CardRarity.COMMON, true)
        w.offer(id)
        w.shop.devReward(w, DevReward.NONE)
        val quote = checkNotNull(w.shop.currentOffer(w, 0, 0))
        assertEquals(id, quote.upgrade)
        assertEquals(base + 1, quote.rank)
        assertEquals(w.shop.outwardPrice(w, 0, id, quote.rank, CardRarity.COMMON), quote.price)
        val wallet = w.players.coins[0]
        assertTrue(w.shop.buyCurrent(w, 0, quote))
        assertEquals(wallet - quote.price, w.players.coins[0])

        val near = checkNotNull(w.shop.promotionPrice(w, 0, id, 1, CardRarity.COMMON))
        val far = checkNotNull(w.shop.promotionPrice(w, 0, id, quote.rank, CardRarity.COMMON))
        assertTrue(far > near)
        fun inspect() = w.shop.abilityData(w, 0).promotionPrices[id][quote.rank - 1]
        assertEquals(far, inspect())
        assertTrue(w.shop.reroll(w, 0))
        assertEquals(far, inspect())

        val save = checkNotNull(Checkpoint.read(w.capture().write()))
        w.restore(save, 77, allowArsenal = true) { true }
        w.shop.devReward(w, DevReward.NONE)
        assertEquals(far, inspect())
        w.players.coins[0] = far - 1
        assertFalse(w.shop.promote(w, 0, id, quote.rank, CardRarity.COMMON))
        assertEquals(far - 1, w.players.coins[0])
        w.players.coins[0] = far
        assertTrue(w.shop.promote(w, 0, id, quote.rank, CardRarity.COMMON))
        assertEquals(0, w.players.coins[0])
        assertEquals(CardRarity.COMMON, w.shop.ownedRarities(w, 0, id).first())
        assertEquals(CardRarity.UNCOMMON, w.shop.ownedRarities(w, 0, id)[quote.rank - 1])
    }

    @Test fun coopRetainsItsLegacyRankPriceAndNoDirectPromotionQuote() {
        val w = World(71).apply {
            reset(2, 71, Difficulty.HARD)
            enableCoopCampaignSkills()
            adopt(40, 25, Phase.SHOP, 0, 2, Difficulty.HARD, -1, 0f)
        }
        val id = Upgrades.SPEED
        val owned = 4
        val checkpoint = w.capture()
        for (seat in 0..1) {
            w.players.levels[seat][id] = owned
            checkpoint.stockSaved[seat] = true
            checkpoint.stock[seat][0] = CardCode.pack(id, CardRarity.COMMON)
        }
        w.shop.bringBack(w, checkpoint)
        var legacy = Upgrades.price(id, owned, w.stage, w.difficulty).toDouble()
        legacy *= 1 + owned * B.Arsenal.CombatTree.Economy.newRankGrowth
        legacy *= B.Shop.balancedMultiplier
        legacy *= B.Arsenal.Campaign.cardPrice
        for (seat in 0..1) {
            assertEquals(legacy.roundToInt(), w.shop.price(w, seat, 0))
            assertNull(w.shop.promotionPrice(w, seat, id, 1, CardRarity.COMMON))
        }
    }

    @Test fun rerollsOnlyOfferNewNodesAndMythicRoundTrips() {
        val w = shop(21)
        val id = Upgrades.SPEED
        w.offer(id)
        assertTrue(w.shop.buy(w, 0, 0))
        val owned = w.shop.ownedRarities(w, 0, id)
        assertTrue(w.shop.reroll(w, 0))
        assertEquals(owned, w.shop.ownedRarities(w, 0, id))
        var mythicSlot = -1
        repeat(2_000) {
            if (mythicSlot < 0) {
                w.shop.open(w)
                for (slot in 0 until SHOP_SLOTS) {
                    assertFalse(w.shop.isPromotion(0, slot))
                    if (w.shop.rarity(0, slot) == CardRarity.MYTHIC && w.shop.item(0, slot) == Upgrades.RANGE) mythicSlot = slot
                }
            }
        }
        assertTrue("native offer generator produced a Mythic rank", mythicSlot >= 0)
        val mythicId = w.shop.item(0, mythicSlot)
        assertTrue(w.shop.buy(w, 0, mythicSlot))
        assertEquals(200, w.players.rankPowerBonus[0][mythicId])
        val saved = w.capture().write()
        assertEquals(3, saved[2].toInt())
        val restored = shop(21)
        restored.restore(checkNotNull(Checkpoint.read(saved)), 85, allowArsenal = true) { true }
        assertTrue(CardRarity.MYTHIC in restored.shop.ownedRarities(restored, 0, mythicId))
        assertEquals(w.players.rankPowerBonus[0][mythicId], restored.players.rankPowerBonus[0][mythicId])
        assertNull(restored.shop.promotionPrice(restored, 0, mythicId, 1, CardRarity.MYTHIC))
    }

    @Test fun promotionKeepsTheExactNodePositionAfterSaveAndResume() {
        val w = shop(21)
        val id = Upgrades.SPEED
        repeat(2) {
            w.offer(id)
            assertTrue(w.shop.buy(w, 0, 0))
        }
        assertTrue(w.shop.promote(w, 0, id, 1, CardRarity.COMMON))
        val expected = listOf(CardRarity.UNCOMMON, CardRarity.COMMON)
        assertEquals(expected, w.shop.ownedRarities(w, 0, id))
        val save = w.capture().write()
        assertEquals(3, save[2].toInt())
        w.restore(checkNotNull(Checkpoint.read(save)), 91, allowArsenal = true) { true }
        assertEquals(expected, w.shop.ownedRarities(w, 0, id))
        assertTrue(w.shop.promote(w, 0, id, 2, CardRarity.COMMON))
        assertEquals(listOf(CardRarity.UNCOMMON, CardRarity.UNCOMMON), w.shop.ownedRarities(w, 0, id))
    }

    @Test fun soldOutNewRanksStillAllowDirectPromotions() = checkSoldOutPromotions(shop(49))

    @Test fun hardStage25DistinguishesSoldOutRanksFromExhaustedProgression() {
        val w = shop(25, Difficulty.HARD)
        resolveShopReward(w)
        assertTrue(w.shop.eligibleOfferCount(w, 0) >= SHOP_SLOTS)
        repeat(SHOP_SLOTS) { assertTrue(w.shop.canBuy(w, 0, it)) }
        checkSoldOutPromotions(w)
    }

    private fun resolveShopReward(w: World) {
        while (w.shop.perkPending(0)) assertTrue(w.shop.pickPerk(w, 0, 0))
    }

    private fun checkSoldOutPromotions(w: World) {
        w.progressionUtilities = false
        for (id in 0 until Upgrades.count) if (w.shop.offered(w, 0, id)) {
            val count = w.shop.rankCapacity(w, 0, id)
            w.players.levels[0][id] = count
            w.players.rankPowerBonus[0][id] = Upgrades.rankPower(id, count, CardRarity.COMMON, true)
        }
        w.shop.open(w)
        resolveShopReward(w)
        assertFalse(w.shop.canReroll(w, 0))
        assertTrue(w.shop.futureProgression(w, 0))
        val price = checkNotNull(w.shop.promotionPrice(w, 0, Upgrades.SPEED, 1, CardRarity.COMMON))
        w.players.coins[0] = price - 1
        assertFalse(w.shop.promote(w, 0, Upgrades.SPEED, 1, CardRarity.COMMON))
        w.players.coins[0] = price
        assertTrue(w.shop.promote(w, 0, Upgrades.SPEED, 1, CardRarity.COMMON))
        assertEquals(0, w.players.coins[0])
    }

    @Test fun quickPurchaseUsesTheExactQuoteAndCannotChargeTwice() {
        val w = shop(21)
        val id = Upgrades.SPEED
        w.offer(id, CardRarity.RARE)
        val quote = checkNotNull(w.shop.currentOffer(w, 0, 0))
        assertEquals(CardRarity.RARE, quote.rarity)
        val otherOffers = (1 until SHOP_SLOTS).map { w.shop.raw(0, it) }
        w.players.coins[0] = quote.price - 1
        assertFalse(w.shop.buyCurrent(w, 0, quote))
        assertEquals(quote.price - 1, w.players.coins[0])
        assertEquals(0, w.shop.ownedRanks(w, 0, id))
        w.players.coins[0] = 100_000
        w.offer(id, CardRarity.RARE)
        val next = checkNotNull(w.shop.currentOffer(w, 0, 0))
        assertNotEquals(quote.generation, next.generation)
        assertFalse(w.shop.buyCurrent(w, 0, quote))
        assertEquals(100_000, w.players.coins[0])
        assertTrue(w.shop.buyCurrent(w, 0, next))
        assertFalse(w.shop.buyCurrent(w, 0, next))
        assertNull(w.shop.currentOffer(w, 0, 0))
        assertEquals(100_000 - next.price, w.players.coins[0])
        assertEquals(listOf(CardRarity.RARE), w.shop.ownedRarities(w, 0, id))
        assertEquals(otherOffers, (1 until SHOP_SLOTS).map { w.shop.raw(0, it) })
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
