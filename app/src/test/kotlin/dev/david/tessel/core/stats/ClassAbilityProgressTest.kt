package dev.david.tessel.core.stats

import dev.david.tessel.core.balance.GameBalance as Balance
import dev.david.tessel.core.content.TankAbilityRoster
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankLoadout
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.content.TechniqueKind
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.World
import dev.david.tessel.platform.store.LedgerStore
import java.io.File
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ClassAbilityProgressTest {
    @get:Rule val folder = TemporaryFolder()
    private val basic = TankEvolution.BASIC

    @Test fun levelsPreserveMovementAndNeverGrantAnAbility() {
        val ledger = account()
        repeat(9) { assertTrue(ledger.buyTankLevel(ledger.tankLevelQuote(basic)!!)) }
        val before = ledger.classLevelMovementBonus(basic)
        assertTrue(before > 0f)
        assertEquals(9, ledger.freeTankUpgrades(basic))
        val restored = Ledger.read(ledger.write())!!
        assertEquals(CampaignBook.levels.last(), restored.campaign.experience(basic))
        assertEquals(before, restored.classLevelMovementBonus(basic), 0.00001f)
        assertTrue(TankAbilityRoster.forClass(basic).none { restored.abilityUnlocked(basic, it.choice) })
        assertEquals(0, restored.expansionProfile.techniqueRank(basic))
        val run = UUID(453, 1)
        assertTrue(restored.campaign.begin(run))
        val gems = restored.gems
        assertTrue(restored.campaign.award(StageReceipt(run, 1, basic, 1, 0, 0), 0))
        assertTrue(restored.abilityUnlocked(basic, 0))
        assertEquals(gems, restored.gems)
        assertFalse(restored.buyAbility(basic, 0))
        assertEquals(1, restored.expansionProfile.techniqueRank(basic))
    }

    @Test fun verifiedProgressPersistsBeforeInspectionAndDevProgressDoesNotCount() {
        val run = UUID(453, 2)
        val dev = UUID(453, 3)
        val ledger = account()
        assertTrue(ledger.campaign.begin(run))
        assertTrue(ledger.campaign.begin(dev))
        assertTrue(ledger.campaign.markUnranked(dev))
        assertFalse(ledger.campaign.award(StageReceipt(dev, 50, basic, 1, 127, 1), 0))
        assertTrue(ledger.campaign.award(StageReceipt(run, 5, basic, 1, 14, 1), 0))
        val restored = Ledger.read(ledger.write())!!
        val progress = restored.campaign.abilityProgress(basic)
        assertEquals(1, progress.clears)
        assertEquals(14, progress.bestKills)
        assertEquals(5, progress.deepestBoss)
        assertFalse(restored.abilityUnlocked(basic, 2))
        assertFalse(restored.abilityUnlocked(basic, 3))
        assertFalse(restored.campaign.award(StageReceipt(run, 5, basic, 1, 127, 1), 0))
        assertEquals(progress, restored.campaign.abilityProgress(basic))
    }

    @Test fun oldFlightStageRecordsImportOnlyPreviouslyValidSelectionsAndXp() {
        val ledger = account()
        repeat(3) { assertTrue(ledger.buyTankLevel(ledger.tankLevelQuote(basic)!!)) }
        val bytes = ledger.write()
        assertEquals(13, bytes[2].toInt())
        // Build 104 stored two interleaved unsigned bytes for each reserved frame.
        val start = bytes.size - CampaignBook.FRAMES * 2
        bytes.fill(0, start)
        bytes[start] = 2
        val restored = Ledger.read(bytes)!!
        assertTrue(restored.abilityUnlocked(basic, 0))
        assertTrue(restored.abilityUnlocked(basic, 1))
        assertFalse(restored.abilityUnlocked(basic, 2))
        assertEquals(4, CampaignBook.level(restored.campaign.experience(basic)))
        val savedSelection = TankLoadout.decode(TankLoadout.encode(mapOf(basic to TankLoadout(ability = 1))))
        val roundtrip = Ledger.read(restored.write())!!
        assertEquals(1, roundtrip.equippedProfile(savedSelection).choice(basic))
        assertEquals(TechniqueKind.FIELD_REPAIR, TankAbilityRoster.get(basic, savedSelection.getValue(basic).ability)!!.technique.kind)
        assertEquals(TechniqueKind.AUTO_AIM, TankAbilityRoster.get(basic, 0)!!.technique.kind)
        assertEquals(restored.gems, roundtrip.gems)
    }

    @Test fun simultaneousGemUnlockCommitsOnceAndPreservesThePurchasedEntitlement() {
        val ledger = account()
        val wallet = ledger.gems
        val price = TankAbilityRoster.get(basic, 3)!!.gems
        val file = folder.newFile("ledger.dat").apply { writeBytes(ledger.write()) }
        val store = LedgerStore(file)
        val pool = Executors.newFixedThreadPool(3)
        try {
            val results = pool.invokeAll(List(6) { Callable { store.buyAbility(basic, 3) } })
            assertEquals(1, results.count { it.get() })
        } finally {
            pool.shutdownNow()
        }
        val reopened = LedgerStore(file)
        assertTrue(reopened.state.value.abilityUnlocked(basic, 3))
        assertFalse(reopened.buyAbility(basic, 3))
        assertEquals(wallet - price, reopened.state.value.gems)
    }

    @Test fun aFailedCommitLeavesTheGemBalanceAndEntitlementsTogether() {
        val ledger = account()
        val dir = folder.newFolder("account")
        val file = File(dir, "ledger.dat").apply { writeBytes(ledger.write()) }
        val store = LedgerStore(file)
        assertTrue(dir.renameTo(File(folder.root, "moved")))
        dir.writeText("simulate an unavailable account directory")
        assertFalse(store.buyAbility(basic, 2))
        assertEquals(ledger.gems, store.state.value.gems)
        assertFalse(store.state.value.abilityUnlocked(basic, 2))
        val persisted = Ledger.read(File(folder.root, "moved/ledger.dat").readBytes())!!
        assertFalse(persisted.abilityUnlocked(basic, 2))
        assertEquals(ledger.gems, persisted.gems)
    }

    @Test fun prismBroadsideRailStillRunsTheExistingWideBeam() {
        val railgun = TankEvolution.PRISM
        val ledger = Ledger().apply { maxTankTree() }
        val kit = mapOf(railgun to TankLoadout(ability = 3))
        val profile = Ledger.read(ledger.write())!!.equippedProfile(kit)
        assertEquals(3, profile.choice(railgun))
        val ability = TankAbilityRoster.get(railgun, 3)!!.technique
        assertEquals("Broadside rail", ability.name)
        assertEquals(TechniqueKind.RAIL_BURST, ability.kind)
        val world = World(seed = 0x453L)
        world.devSetFrame(railgun)
        val player = world.players
        player.expansionProfiles[0] = profile
        val before = player.bulletRadius(0)
        val base = TankWeaponGeometry.projectileMounts(railgun, projectileRadius = before).single()
        assertTrue(world.activateTechnique(0))
        val during = player.bulletRadius(0)
        assertEquals(before * Balance.Abilities.Curves.railWidthMultiplier, during, .0001f)
        val widened = TankWeaponGeometry.projectileMounts(railgun, projectileRadius = during).single()
        assertTrue(widened.tipWidth >= base.tipWidth)
        assertEquals(base.tipX, widened.tipX, 0f)
        world.spawning = false
        val input = Array(MAX_PLAYERS) { PlayerInput() }
        input[0].fire = true
        input[0].aimX = 1f
        world.step(input)
        assertEquals(1, world.bullets.count)
        assertEquals(during, world.bullets.radius[0], .0001f)
    }

    @Test fun everyClassHasAStableAndDifferentiatedRoster() {
        val roster = TankEvolution.entries.flatMap(TankAbilityRoster::forClass)
        assertEquals(33 * 4, roster.size)
        assertEquals(roster.size, roster.map { it.id }.distinct().size)
        assertEquals(33, roster.filter { it.choice == 0 }.map { it.technique.name }.distinct().size)
        assertTrue(roster.all { it.gems > 0 && it.achievement.target > 0 })
    }

    private fun account() = Ledger().apply {
        grantTestCurrency(0, 2000)
        check(checkoutTank(basic))
    }
}
