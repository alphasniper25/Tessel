package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.Ledger
import org.junit.Assert.*
import org.junit.Test

class Progression73Test {
    @Test fun fireRateRollsEveryGradeWithTwoRanksOpen(){
        val w=World(seed=73)
        w.skipTo(17)
        w.devOpenShop()
        val p=w.players
        val id=Upgrades.FIRE_RATE
        for(item in 0 until Upgrades.count)p.levels[0][item]=Upgrades.runCap(item)
        p.levels[0][id]-=2
        val seen=mutableSetOf<CardRarity>()
        repeat(400){
            p.coins[0]=Int.MAX_VALUE
            assertTrue(w.shop.reroll(w,0))
            val slot=(0 until SHOP_SLOTS).first{w.shop.item(0,it)==id}
            val tier=w.shop.rarity(0,slot)
            seen.add(tier)
            assertEquals(1,w.shop.levelsBought(w,0,slot))
        }
        assertEquals(CardRarity.entries.take(CardRarity.MYTHIC.ordinal).toSet(),seen)
        val before=p.fireRate(0)
        w.shop.devStock(w,listOf(CardCode.pack(id,CardRarity.LEGENDARY)))
        val forecast=w.shop.abilityData(w,0).forecasts[0]
        assertTrue(w.shop.buy(w,0,0))
        assertEquals(Upgrades.runCap(id)-1,p.levels[0][id])
        val bonus = CardRarity.LEGENDARY.strengthPercent-100
        assertEquals(bonus,p.rankPowerBonus[0][id])
        assertTrue(p.fireRate(0)>before)
        assertArrayEquals(forecast,AbilityShopData.values(p,0),.001f)
        w.shop.devStock(w,listOf(CardCode.pack(id,CardRarity.LEGENDARY)))
        assertTrue(w.shop.buy(w,0,0))
        assertEquals(Upgrades.runCap(id),p.levels[0][id])
        assertEquals(2*bonus,p.rankPowerBonus[0][id])
        val copy=Checkpoint.read(w.capture().write())!!
        assertEquals(2*bonus,copy.rankPowerBonus[0][id])
    }

    @Test fun build71FinalLegendaryMigratesAtItsOriginalPower(){
        val data=requireNotNull(javaClass.getResourceAsStream("/build71-final-rank.bin")).use{it.readBytes()}
        val cp=requireNotNull(Checkpoint.read(data))
        assertEquals(Upgrades.runCap(Upgrades.FIRE_RATE),cp.levels[0][Upgrades.FIRE_RATE])
        assertEquals(150,cp.rankPowerBonus[0][Upgrades.FIRE_RATE])
        val again=requireNotNull(Checkpoint.read(cp.write()))
        assertArrayEquals(cp.rankPowerBonus[0],again.rankPowerBonus[0])
    }

    @Test fun oldModeRequestsCannotChangeEitherPlayersTreeSelection(){
        val w=World(seed=75);w.reset(2,75)
        val frame=TankEvolution.BASIC
        val owned=setOf(PassiveExpansion.root(PassiveExpansion.frameId(frame)))
        w.players.expansionProfiles[0]=ExpansionProfile.fromOwned(owned,alternate={true})
        w.players.expansionProfiles[1]=ExpansionProfile.fromOwned(owned,loadFlags={8})
        val host=HostSession(w){_,_,_->true}
        host.connect(1)
        for(action in listOf(Wire.SET_TANK_MODE,Wire.BATTLE_MODE)) for(mode in 0..2){
            host.receive(1,Wire.action(action,mode),0L)
        }
        assertEquals(1,w.players.expansionProfiles[0].modeIndex(frame))
        assertEquals(2,w.players.expansionProfiles[1].modeIndex(frame))
        host.close()
    }

    @Test fun fleetCommandAndTankModeSurviveLobbyAndSaveTogether(){
        val frame=TankEvolution.OVERSEER
        val ledger=Ledger()
        ledger.grantTestCurrency(0,100000)
        for(f in listOf(TankEvolution.BASIC,TankEvolution.SNIPER,frame))check(ledger.checkoutTank(f))
        for(command in 0..2){
            val kit=TankLoadout.DEFAULT.withMode(2).copy(droneMode=command)
            val chosen=ledger.equippedProfile(mapOf(frame to kit))
            val joined=Wire.readLobbyChoice(Wire.lobbyChoice(0,LobbyChoice(expansion=chosen)))!!.second.expansion
            val world=World(75)
            world.players.expansionProfiles[0]=joined
            val checkpoint=world.capture().write()
            val resumed=World(76)
            resumed.restore(Checkpoint.read(checkpoint)!!,76){true}
            val restored=resumed.players.expansionProfiles[0]
            assertEquals(chosen,restored)
            assertEquals(command,restored.droneCommand(frame))
            assertEquals(2,restored.modeIndex(frame))
        }
    }

    @Test fun fiveSideBranchesSurviveSavesAndShopSnapshots(){
        val w=World(seed=73);w.skipTo(17);w.devOpenShop()
        val pl=w.players
        pl.runLayers[0]=RunLayers(RunLayers.pack{6})
        pl.coins[0]=1_000_000
        val speed=pl.bulletSpeed(0)
        val heal=w.shop.healPrice(w)
        for(n in 0 until 69)for(branch in RunLayers.sideParents.indices){
            val action=RunLayers.sideAction(branch,n)
            assertTrue(w.shop.buySkill(w,0,action))
            assertFalse(w.shop.buySkill(w,0,action))
        }
        assertEquals(speed*2.035f,pl.bulletSpeed(0),.01f)
        assertTrue(w.shop.healPrice(w)<heal)
        val copy=Checkpoint.read(w.capture().write())!!
        assertEquals(pl.runLayers[0],copy.runLayers[0])
        val buf=Wire.buffer(MAX_MESSAGE*2)
        Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),0,Echo())
        val guest=Snapshot()
        Protocol.readSnapshot(Wire.open(Wire.finish(buf)),guest)
        assertEquals(pl.runLayers[0],guest.runLayers)
    }

    @Test fun historicalFourthPrestigeRetainsEarnedBenefitsAfterReload(){
        val l=Ledger()
        l.setTestWallet(true,true)
        repeat(3){rank->l.completeCycle(null);assertTrue(l.prestige(null,rank))}
        Ledger::class.java.getDeclaredField("generalPrestige").apply{isAccessible=true;setInt(l,4)}
        val loaded=requireNotNull(Ledger.read(l.write()))
        assertEquals(4,loaded.level(null))
        assertEquals(95,loaded.expansionProfile.critTraining)
        assertFalse(loaded.prestige(null,4))
    }

    @Test fun thirdGeneralPrestigeGrantsGuaranteedCritOnGunsAndDrones(){
        val l=Ledger()
        l.setTestWallet(true,true)
        repeat(3){ rank ->
            assertTrue(l.completeCycle(null)>0)
            assertTrue(l.prestige(null,rank))
        }
        assertFalse(l.prestige(null,3))
        val copy=Ledger.read(l.write())!!
        val buf=Wire.buffer(ExpansionProfile.BYTES)
        copy.expansionProfile.write(buf);buf.flip()
        val pl=PlayerState().apply{reset(1);expansionProfiles[0]=ExpansionProfile.read(buf)}
        for(frame in TankEvolution.entries.filterNot{it.melee}){
            pl.evolution[0]=frame
            assertEquals(1f,pl.criticalChance(0),0f)
            assertTrue(pl.criticalMultiplier(0)>=4.35f-.0001f)
        }
    }

    @Test fun eachDroneCoreEnablesAllThreeCommands(){
        for(frame in TankEvolution.entries.filter{it.drones}){
            val core=PassiveExpansion.root(PassiveExpansion.frameId(frame))
            val p=PlayerState().apply{reset(1);evolution[0]=frame}
            assertEquals(Techniques.ALL_MODES,p.droneModes(0))
            p.expansionProfiles[0]=ExpansionProfile.fromOwned(setOf(core,PassiveExpansion.root(PassiveExpansion.familyId(frame))))
            assertEquals(Techniques.ALL_MODES,p.droneModes(0))
            for(mode in 0..2) assertEquals(mode,p.droneMode(0,mode))
        }
    }

    @Test fun rewardLadderPaysOncePerCompletedAd(){
        for(gems in listOf(false,true)){
            val l=Ledger()
            val expected=if(gems)listOf(1,1,2,2,3) else listOf(30,40,50,60,70)
            for((step,reward) in expected.withIndex()){
                val token=step+1L
                val amount=DepotCatalog.shopAdReward(gems,l.campaign.adCount)
                assertEquals(reward,amount)
                assertTrue(l.campaign.reserveAd(12,token,5,gems))
                assertTrue(l.redeemShopAd(12,token,amount,5,gems))
                assertFalse(l.redeemShopAd(12,token,amount,5,gems))
            }
            assertFalse(l.campaign.reserveAd(12,8L,5,gems))
            val saved=Ledger.read(l.write())!!
            assertEquals(expected.sum(),if(gems)saved.gems else saved.gold)
            assertTrue(saved.campaign.reserveAd(13,9L,5,gems))
            assertEquals(expected.first(),DepotCatalog.shopAdReward(gems,saved.campaign.adCount))
        }
    }
}
