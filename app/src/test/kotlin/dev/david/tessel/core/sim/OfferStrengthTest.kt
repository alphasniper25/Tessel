package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.ArsenalArchetype
import dev.david.tessel.core.equipment.ArsenalItem
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.net.*
import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.balance.GameBalance.Arsenal.CombatTree.SoloRepeatableStrength
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Test

class OfferStrengthTest {
    private fun shop(frame:TankEvolution=TankEvolution.BASIC, stage:Int=43):World {
        val w=World(seed=63)
        w.reset(1,63)
        w.adopt(40,stage,Phase.SHOP,0,1,Difficulty.NORMAL,-1,0f)
        w.players.evolution[0]=frame
        w.players.coins[0]=1_000_000
        w.shop.open(w)
        return w
    }

    @Test fun previousLegendaryLockBuysOneRankAndNeverRaisesItsQuote(){
        val w=shop()
        val cp=w.capture()
        val id=Upgrades.DAMAGE
        val cap=Upgrades.runCap(id)
        for(room in 1..5){
            cp.levels[0][id]=cap-room
            cp.stock[0][0]=CardCode.pack(id,CardRarity.LEGENDARY)
            cp.locked[0][0]=true
            cp.quotes[0][0]=23
            w.restore(Checkpoint.read(cp.write())!!,63){true}
            assertEquals(CardRarity.LEGENDARY,w.shop.rarity(0,0))
            assertEquals(1,w.shop.levelsBought(w,0,0))
            assertTrue(w.shop.locked(0,0))
            assertTrue(w.shop.price(w,0,0)<=23)
            assertTrue(w.shop.buy(w,0,0))
            assertEquals(cap-room+1,w.players.levels[0][id])
        }
    }

    @Test fun normalDrawsOfferOneRankAndSpecialCardsCanRollDifferentStrengths(){
        val w=shop()
        for(id in 0 until Upgrades.count)if(!UpgradeOffers.hasQuality(id))
            w.players.levels[0][id]=(Upgrades.runCap(id)-3).coerceAtLeast(0)
        val qualities=mutableMapOf<Int,MutableSet<CardRarity>>()
        repeat(400){
            w.shop.open(w)
            for(slot in 0 until SHOP_SLOTS){
                val id=w.shop.item(0,slot)
                if(id<0)continue
                val tier=w.shop.rarity(0,slot)
                if(UpgradeOffers.hasQuality(id))qualities.getOrPut(id){mutableSetOf()}.add(tier)
                assertEquals(1,w.shop.levelsBought(w,0,slot))
            }
        }
        assertTrue(qualities.values.any{CardRarity.LEGENDARY in it && CardRarity.COMMON in it})
    }

    @Test fun everyGradeQuotesAndBuysExactlyOneRepeatableRankAtItsOwnStrength() {
        val upgrade = Upgrades.DAMAGE
        var previousDamage = 0f
        for (tier in CardRarity.entries) {
            val w = shop()
            val pilot = w.players
            val shop = w.shop
            val before = pilot.damage(0)
            shop.devStock(w, listOf(CardCode.pack(upgrade,tier)))
            assertEquals(1,shop.levelsBought(w,0,0))
            val quote = shop.price(w,0,0)
            val expected = (Upgrades.price(upgrade,0,w.stage,w.difficulty) *
                tier.premium * GameBalance.Shop.balancedMultiplier).roundToInt().coerceAtLeast(1)
            assertEquals(expected,quote)
            val forecast = shop.abilityData(w,0).forecasts[0][TankMetric.DAMAGE.ordinal]
            assertTrue(shop.buy(w,0,0))
            assertFalse(shop.buy(w,0,0))
            assertEquals(1,pilot.levels[0][upgrade])
            assertEquals(tier.strengthPercent-100,pilot.rankPowerBonus[0][upgrade])
            assertEquals(1_000_000-quote,pilot.coins[0])
            assertEquals(quote,pilot.upgradeSpent[0][upgrade])
            assertEquals(forecast,pilot.damage(0),.0001f)
            val gain = Upgrades.amount(upgrade,UpgradeStat.DAMAGE)*tier.strengthPercent/100f
            assertEquals(before*(1f+gain),pilot.damage(0),.0001f)
            assertTrue(pilot.damage(0)>previousDamage)
            previousDamage = pilot.damage(0)
        }
    }

    @Test fun nativeBuild100LegendaryBundleRetainsAllPurchasedRanksAndStrength() {
        val bytes = requireNotNull(javaClass.getResourceAsStream("/build100-legendary-bundle.bin")).use { it.readBytes() }
        val saved = requireNotNull(Checkpoint.read(bytes))
        val id = Upgrades.DAMAGE
        val world = World(83)
        val shop = world.shop
        val pilot = world.players
        world.restore(saved,83,allowArsenal=true) { true }
        assertEquals(5,pilot.levels[0][id])
        assertEquals(750,pilot.rankPowerBonus[0][id])
        assertEquals(275,pilot.upgradeSpent[0][id])
        assertEquals(99_725,pilot.coins[0])
        assertEquals(4.74375f,pilot.damage(0),.0001f)
        assertTrue(shop.locked(0,0))
        assertEquals(CardRarity.LEGENDARY,shop.rarity(0,0))
        assertEquals(1,shop.levelsBought(world,0,0))
        val quote = shop.price(world,0,0)
        assertTrue(quote<=495)
        assertTrue(shop.buy(world,0,0))
        val newSave = requireNotNull(Checkpoint.read(world.capture().write()))
        assertEquals(6,newSave.levels[0][id])
        assertEquals(750+CardRarity.LEGENDARY.strengthPercent-100,newSave.rankPowerBonus[0][id])
        assertEquals(275+quote,newSave.upgradeSpent[0][id])
        assertEquals(99_725-quote,newSave.coins[0])
    }

    @Test fun soloRepeatableCurveMatchesTheOfferForecastAndSavedPurchase() {
        val strengths = with(SoloRepeatableStrength) { listOf(common,uncommon,rare,epic,legendary,mythic) }
        val upgrade = Upgrades.DAMAGE
        for (tier in CardRarity.entries) {
            val w = shop()
            w.enableExpandedSoloSkills()
            val pilot = w.players
            val before = pilot.damage(0)
            val strength = strengths[tier.ordinal]
            assertEquals(strength,Upgrades.offerStrengthPercent(upgrade,tier,expandedSolo=true))
            assertEquals(tier.strengthPercent,Upgrades.offerStrengthPercent(upgrade,tier))
            val blurb = Upgrades.offerBlurb(upgrade,1,TankEvolution.BASIC,tier,expandedSolo=true)
            if (strength == 100) assertEquals(Upgrades.cardBlurb(upgrade,1,TankEvolution.BASIC),blurb)
            else assertTrue(blurb.contains("$strength%"))
            w.shop.devStock(w,listOf(CardCode.pack(upgrade,tier)))
            val forecast = w.shop.abilityData(w,0).forecasts[0][TankMetric.DAMAGE.ordinal]
            assertTrue(w.shop.buy(w,0,0))
            assertEquals(1,pilot.levels[0][upgrade])
            assertEquals(strength-100,pilot.rankPowerBonus[0][upgrade])
            val gain = Upgrades.amount(upgrade,UpgradeStat.DAMAGE)*strength/100f
            assertEquals(before*(1f+gain),forecast,.0001f)
            assertEquals(forecast,pilot.damage(0),.0001f)
            val saved = requireNotNull(Checkpoint.read(w.capture().write()))
            w.restore(saved,63,allowArsenal=true) { true }
            assertEquals(forecast,pilot.damage(0),.0001f)
        }
    }

    @Test fun anExistingNumericRareRankKeepsItsValueBesideANewSoloRank() {
        val w = shop()
        val upgrade = Upgrades.DAMAGE
        val old = w.capture().apply {
            levels[0][upgrade] = 4
            rankPowerBonus[0][upgrade] = 50
        }
        w.restore(requireNotNull(Checkpoint.read(old.write())),63,allowArsenal=true) { true }
        val pilot = w.players
        val step = Upgrades.amount(upgrade,UpgradeStat.DAMAGE)
        assertEquals(4.5f*step,pilot.upgradeDelta(0,UpgradeStat.DAMAGE),.0001f)
        w.shop.devStock(w,listOf(CardCode.pack(upgrade,CardRarity.RARE)))
        assertTrue(w.shop.buy(w,0,0))
        assertEquals(5,pilot.levels[0][upgrade])
        assertEquals(50+SoloRepeatableStrength.rare-100,pilot.rankPowerBonus[0][upgrade])
        assertEquals((4.5f+SoloRepeatableStrength.rare/100f)*step,pilot.upgradeDelta(0,UpgradeStat.DAMAGE),.0001f)
    }

    @Test fun aNativeRerollCanRollLegendaryForTheOnlyRemainingRankWithOrWithoutGear() {
        val ammo = ArsenalItem(1, ArsenalArchetype.DENSE_AMMO, ArsenalRarity.MYTHIC, 9)
        val loadouts = listOf(ArsenalLoadout.EMPTY, ArsenalLoadout(listOf(ammo)))
        for (loadout in loadouts) {
            val w = shop(stage=49)
            val pilot = w.players
            val shop = w.shop
            val upgrade = Upgrades.DAMAGE
            w.enableExpandedSoloSkills()
            w.progressionPromotions = false
            w.progressionUtilities = false
            pilot.applySoloArsenal(loadout, newRun = false)
            for (id in 0 until Upgrades.count) pilot.levels[0][id] = shop.rankCapacity(w, 0, id)
            val capacity = pilot.levels[0][upgrade]
            assertEquals(Upgrades.runCap(upgrade, true) +
                dev.david.tessel.core.content.ArsenalUpgradeOpportunities.extraRanks(loadout, TankEvolution.BASIC, upgrade), capacity)
            pilot.levels[0][upgrade]--
            shop.open(w)

            var attempts = 0
            do {
                pilot.coins[0] = 1_000_000
                val rerollPrice = shop.rerollPrice(w, 0)
                assertTrue(shop.reroll(w, 0))
                assertEquals(1_000_000 - rerollPrice, pilot.coins[0])
                assertEquals(listOf(upgrade, -1, -1), (0 until SHOP_SLOTS).map { shop.item(0, it) })
                assertEquals(1, shop.levelsBought(w, 0, 0))
                attempts++
            } while (shop.rarity(0, 0) != CardRarity.LEGENDARY && attempts < 512)

            assertEquals(CardRarity.LEGENDARY, shop.rarity(0, 0))
            val price = shop.price(w, 0, 0)
            val coins = pilot.coins[0]
            val forecast = shop.abilityData(w, 0).forecasts[0][TankMetric.DAMAGE.ordinal]
            assertTrue(shop.buy(w, 0, 0))
            assertEquals(capacity, pilot.levels[0][upgrade])
            assertEquals(CardRarity.LEGENDARY.strengthPercent - 100, pilot.rankPowerBonus[0][upgrade])
            assertEquals(forecast, pilot.damage(0), .0001f)
            assertEquals(coins - price, pilot.coins[0])
            assertFalse(shop.canReroll(w, 0))
        }
    }

    @Test fun allSingleRankCardForecastsMatchPurchasesAndSavedCombatStatsAtEveryRarity(){
        val frames=listOf(TankEvolution.BASIC,TankEvolution.OVERSEER,TankEvolution.RAMMER)
        for(frame in frames)for(id in 0 until Upgrades.count){
            if(!UpgradeOffers.hasQuality(id)||!Upgrades.offered(id,frame))continue
            val byTier=mutableListOf<FloatArray>()
            for(tier in CardRarity.entries){
                val w=shop(frame)
                w.enableExpandedSoloSkills()
                assertEquals(tier.strengthPercent,Upgrades.offerStrengthPercent(id,tier,expandedSolo=true))
                w.shop.devStock(w,listOf(CardCode.pack(id,tier)))
                val quote=w.shop.price(w,0,0)
                val before=w.players.coins[0]
                val data=w.shop.abilityData(w,0)
                assertEquals(1,w.shop.levelsBought(w,0,0))
                assertTrue("Purchase $id $frame $tier",w.shop.buy(w,0,0))
                assertEquals(1,w.players.levels[0][id]);assertEquals(before-quote,w.players.coins[0])
                val actual=AbilityShopData.values(w.players,0)
                assertArrayEquals(data.forecasts[0],actual,.0001f)
                byTier.add(actual)
                val cp=Checkpoint.read(w.capture().write())!!
                val resumed=World(seed=79)
                resumed.restore(cp,79){true}
                assertArrayEquals(actual,AbilityShopData.values(resumed.players,0),.0001f)
            }
            assertTrue("No legendary benefit for $frame $id",byTier.first().indices.any{
                byTier.first()[it].isFinite() && kotlin.math.abs(byTier.first()[it]-byTier.last()[it])>.0001f
            })
        }
    }

    @Test fun coOpReceivesEachSeatsAuthoritativeQuoteAndStatForecast(){
        val w=World(seed=11)
        w.reset(2,11)
        w.adopt(40,43,Phase.SHOP,0,2,Difficulty.NORMAL,-1,0f)
        val cp=w.capture()
        val id=Upgrades.DAMAGE
        for(seat in 0..1){
            cp.stockSaved[seat]=true
            cp.stock[seat][0]=CardCode.pack(id,if(seat==0)CardRarity.COMMON else CardRarity.LEGENDARY)
            cp.coins[seat]=500000
        }
        w.restore(cp,11){true}
        for(seat in 0..1){
            val buf=Wire.buffer(MAX_MESSAGE*2)
            Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),seat,Echo())
            val s=Snapshot()
            Protocol.readSnapshot(Wire.open(Wire.finish(buf)),s)
            assertEquals(w.shop.rarity(seat,0),s.shopRarity[0])
            assertEquals(w.shop.price(w,seat,0),s.shopPrice[0])
            assertEquals(1,s.shopLevels[0])
            val metric=TankMetric.DAMAGE.ordinal
            val preview=s.ability!!.forecasts[0][metric]
            assertTrue(w.shop.buy(w,seat,0))
            assertEquals(1,w.players.levels[seat][id])
            assertEquals(preview,w.players.damage(seat),.0001f)
        }
        assertTrue(w.players.damage(1)>w.players.damage(0))
    }

    @Test fun coreBreakerScalesItsOwnBonusWhileOlderPurchasesRetainTheirAuthoredValue(){
        val w=shop()
        val base=w.players.damage(0)
        val id=Upgrades.CORE_BREAKER
        for(tier in CardRarity.entries){
            w.players.levels[0][id]=1
            w.players.cardQuality[0]=UpgradeOffers.withQuality(0,id,tier)
            assertEquals(base*(1f+.32f*tier.strengthPercent/100),w.players.damage(0),.0001f)
        }
        w.players.cardQuality[0]=0
        assertEquals(base*1.8f,w.players.damage(0),.0001f)
    }
}
