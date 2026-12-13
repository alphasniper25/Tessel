package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Techniques
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.net.Echo
import dev.david.tessel.core.net.HostSession
import dev.david.tessel.core.net.Protocol
import dev.david.tessel.core.net.Snapshot
import dev.david.tessel.core.net.Wire
import org.junit.Assert.*
import org.junit.Test

class CampaignRewardCardsTest {
    private fun campaign(seats: Int = 1) = World(117).apply {
        reset(seats, 117, Difficulty.NORMAL)
        if (seats == 1) enableExpandedSoloSkills() else enableCoopCampaignSkills()
        enableCampaignXp()
    }

    private fun shop(w: World, stage: Int) {
        w.adopt(1, stage, Phase.SHOP, 0, w.playerCount, w.difficulty, -1, 0f)
        w.shop.open(w)
    }

    private fun rewards(w: World, seat: Int = 0) = (0 until TankEvolution.REWARD_SLOTS)
        .map { w.shop.rewardOffer(seat, it) }.filter { it >= 0 }

    private fun snapshot(w: World, seat: Int = 1): Snapshot {
        val buffer = Wire.buffer(32768)
        Protocol.writeSnapshot(buffer,w,false,false,0,Events(),Events(),Events(),seat,Echo())
        return Snapshot().also { Protocol.readSnapshot(Wire.open(Wire.finish(buffer)), it) }
    }

    @Test fun ordinaryBossOffersThreeDistinctPerksAndEachIsGrantedOnce() {
        for (perk in Perks.bossCards) {
            val w = campaign()
            val remaining = setOf(perk) + Perks.bossCards.filterNot { it == perk }.take(2)
            val pl = w.players
            pl.perks[0] = Perks.bossCards.filterNot { it in remaining }.fold(0) { bits, id -> bits or (1 shl id) }
            shop(w, 10)
            assertEquals(Perks.OFFERED, rewards(w).size)
            assertEquals(remaining, rewards(w).toSet())
            val before = pl.perks[0]
            val hp = pl.maxHp[0]
            assertTrue(w.shop.pickReward(w, 0, perk))
            assertEquals(before or (1 shl perk), pl.perks[0])
            assertEquals(hp + if (perk == Perks.THICK_SKIN) 2 else 0, pl.maxHp[0])
            assertFalse(w.shop.pickReward(w, 0, perk))
            assertTrue(rewards(w).isEmpty())
            assertEquals(hp + if (perk == Perks.THICK_SKIN) 2 else 0, pl.maxHp[0])
        }
    }

    @Test fun everyFrameUsesItsLegitimateEvolutionAndKeepsXpEquipmentAndCompatibleRanks() {
        for (target in TankEvolution.entries.drop(1)) {
            val parent = TankEvolution.fromId(target.parent)
            val w = campaign()
            val pl = w.players
            pl.evolution[0] = parent
            val body = ArsenalCatalog.generate(1L, 19L, ArsenalSlot.BODY, ArsenalRarity.MYTHIC)
            val loadout = ArsenalLoadout(listOf(body))
            pl.applyArsenal(0, loadout, false, ArsenalRunProgress.EMPTY)
            val wallet = checkNotNull(w.soloXp)
            wallet.award(250_000)
            shop(w, 1)
            assertTrue(w.shop.buyXpRank(w, Upgrades.DAMAGE))
            val points = wallet.snapshot()
            val power = pl.rankPowerBonus[0][Upgrades.DAMAGE]
            val stage = if (target.secret) TankEvolution.SECRET_STAGE else
                (5..50 step 5).first { TankEvolution.targetTier(it) >= target.tier }
            shop(w, stage)
            val offered = rewards(w).mapNotNull(TankEvolution::fromReward)
            assertEquals(target.label, TankEvolution.options(parent, stage).toList(), offered)
            val choice = TankEvolution.REWARD_BASE + target.ordinal
            assertTrue(target.label, w.shop.pickReward(w, 0, choice))
            assertFalse(w.shop.pickReward(w, 0, choice))
            assertEquals(target, pl.evolution[0])
            assertEquals(Techniques.of(target, 0), pl.technique(0))
            assertEquals(points, wallet.snapshot())
            assertEquals(loadout, pl.arsenalLoadouts[0])
            assertEquals(1, pl.levels[0][Upgrades.DAMAGE])
            assertEquals(power, pl.rankPowerBonus[0][Upgrades.DAMAGE])

            val restored = World(118)
            restored.restore(checkNotNull(Checkpoint.read(w.capture().write())), 118, allowArsenal = true) { true }
            assertEquals(target, restored.players.evolution[0])
            assertEquals(loadout, restored.players.arsenalLoadouts[0])
            assertEquals(points, restored.soloXp?.snapshot())
            assertEquals(power, restored.players.rankPowerBonus[0][Upgrades.DAMAGE])
        }
    }

    @Test fun guestEvolutionKeepsCompatibleRanksAndRefundsOnlyIncompatibleInvestmentOnce() {
        val w = campaign(2)
        val wallet = checkNotNull(w.xpFor(1))
        wallet.award(250_000)
        shop(w, 1)
        assertTrue(w.shop.buyXpRank(w, Upgrades.DAMAGE, 1))
        assertTrue(w.shop.buyXpRank(w, Upgrades.FIRE_RATE, 1))
        val before = wallet.snapshot()
        val damagePower = w.players.rankPowerBonus[1][Upgrades.DAMAGE]

        shop(w, 5)
        val host = HostSession(w) { _, _, _ -> true }
        host.connect(1)
        val choice = TankEvolution.REWARD_BASE + TankEvolution.RAMMER.ordinal
        assertTrue(choice in snapshot(w).perkOffer)
        val action = Wire.action(Wire.PERK, choice)
        host.receive(1, action, 1)
        host.disconnect(1)
        host.connect(1)
        host.receive(1, action, 2)

        val guest = snapshot(w)
        assertEquals(TankEvolution.RAMMER, guest.evolution[1])
        assertEquals(TankEvolution.BASIC, guest.evolution[0])
        assertEquals(1, guest.ability?.ranks?.get(Upgrades.DAMAGE))
        assertEquals(0, w.players.levels[1][Upgrades.FIRE_RATE])
        assertEquals(damagePower, w.players.rankPowerBonus[1][Upgrades.DAMAGE])
        assertEquals(before.copy(unspent = before.unspent + 1, spent = before.spent - 1), wallet.snapshot())
        assertEquals(wallet.unspent, guest.xpPoints[1])
        host.close()
    }

    @Test fun soloHealUsesNeitherCoinsNorSkillPointsAndResetsAtTheNextStage() {
        val w = campaign()
        shop(w, 1)
        val wallet = checkNotNull(w.soloXp).snapshot()
        w.players.hp[0] = 1
        assertEquals(1, w.shop.healsLeft(w, 0))
        assertTrue(w.shop.heal(w, 0))
        w.players.hp[0] = 1
        assertFalse(w.shop.heal(w, 0))
        assertEquals(0, w.shop.healsLeft(w, 0))
        shop(w, 2)
        assertTrue(w.shop.heal(w, 0))
        assertEquals(wallet, w.soloXp?.snapshot())
        assertEquals(0, w.players.coins[0])
    }

    @Test fun guestRewardAndFreeHealAreAuthoritativeSeatLocalAndOnceOnlyAfterResume() {
        val w = campaign(2)
        shop(w, 10)
        val host = HostSession(w) { _, _, _ -> true }
        host.connect(1)
        val guestsOptions = snapshot(w).perkOffer.filter { it >= 0 }
        assertEquals(Perks.OFFERED, guestsOptions.size)
        val perk = guestsOptions.first()
        val wallet = checkNotNull(w.xpFor(1))
        val beforeXp = wallet.snapshot()
        val reward = Wire.action(Wire.PERK, perk)
        host.receive(1, reward, 1)
        host.receive(1, reward, 2)
        assertEquals(1 shl perk, snapshot(w).perks[1])
        assertEquals(0, w.players.perks[0])
        assertTrue(snapshot(w).perkOffer.all { it < 0 })

        val pl = w.players
        pl.hp[1] = 1
        pl.coins[1] = 0
        val beforeHeal = snapshot(w)
        assertTrue(beforeHeal.canHeal)
        assertEquals(1, xpHealsLeft(beforeHeal.healsLeft))
        val heal = Wire.action(Wire.HEAL)
        host.receive(1, heal, 3)
        val healed = pl.hp[1]
        assertTrue(healed > 1)
        host.receive(1, heal, 4)
        assertEquals(healed, pl.hp[1])
        assertEquals(0, xpHealsLeft(snapshot(w).healsLeft))
        assertEquals(1, w.shop.healsLeft(w, 0))
        assertEquals(beforeXp, wallet.snapshot())
        assertEquals(0, pl.coins[1])

        val resumed = World(118)
        resumed.restore(checkNotNull(Checkpoint.read(w.capture().write())), 118, allowArsenal = true) { true }
        assertEquals(0, resumed.shop.healsLeft(resumed, 1))
        assertFalse(resumed.shop.heal(resumed, 1))
        shop(resumed, 11)
        resumed.players.hp[1] = 1
        assertEquals(1, resumed.shop.healsLeft(resumed, 1))
        assertTrue(resumed.shop.heal(resumed, 1))
        assertEquals(beforeXp, resumed.xpFor(1)?.snapshot())
        assertEquals(0, resumed.players.coins[1])
        host.close()
    }
}
