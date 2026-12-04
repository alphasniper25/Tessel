package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.*
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import kotlin.math.roundToInt

class TankTechPerksTest {
    private val basic=TankEvolution.BASIC
    private val input=Array(MAX_PLAYERS){PlayerInput()}

    @Test fun oneUnlockChargesOnceAndIncludesTheAbilityOnExistingAccounts(){
        val l=Ledger()
        val price=l.tankCheckoutPrice(basic)
        l.grantTestCurrency(0,price-1)
        assertFalse(l.checkoutTank(basic))
        assertFalse(l.tankCore)
        assertEquals(price-1,l.gems)
        l.grantTestCurrency(0,1)
        assertTrue(l.checkoutTank(basic))
        assertEquals(0,l.gems)
        assertFalse(l.checkoutTank(basic))
        assertFalse(Techniques.rankId(basic,1) in l.expansions)
        assertEquals(1,Ledger.read(l.write())!!.expansionProfile.techniqueRank(basic))
        assertEquals(0,l.expansionProfile.techniqueRank(TankEvolution.TWIN))
        val disabled=mapOf(basic to TankLoadout.DEFAULT.toggle(TankLoadout.ABILITY))
        assertEquals(0,l.equippedProfile(disabled).techniqueRank(basic))
        l.grantTestCurrency(0,500)
        val rank2=Techniques.rankId(basic,2)
        assertFalse(l.buyTankResearch(basic,Techniques.rankId(basic,1)))
        assertTrue(l.buyTankResearch(basic,rank2))
        assertEquals(2,Ledger.read(l.write())!!.expansionProfile.techniqueRank(basic))
    }

    private fun fittingValue(p:PlayerState,frame:TankEvolution):Float=when{
        frame.melee->p.pulseReach(0)
        frame.drones->p.droneCommandRange(0)
        PassiveExpansion.signature(frame)==SignatureEffect.CALIBER->p.range(0)
        else->p.bulletRadius(0)
    }

    @Test fun all33FittingsChangeTheirCombatStatAndRespectSavedLoadouts(){
        for(f in TankEvolution.entries){
            val l=Ledger().apply{setTestWallet(false,true);merge(Tally().apply{discover(f)});prepareAncestors(f)}
            assertTrue(l.checkoutTank(f))
            val w=World(seed=8);w.devSetFrame(f)
            val p=w.players
            p.expansionProfiles[0]=l.expansionProfile
            val base=fittingValue(p,f)
            val other=TankEvolution.entries.first{it!=f}
            val id=TankFitting.id(f,1)
            assertFalse(l.buyTankResearch(other,id))
            assertTrue(l.buyTankResearch(f,id))
            assertFalse(l.buyTankResearch(f,id))
            val profile=Ledger.read(l.write())!!.expansionProfile
            p.expansionProfiles[0]=profile
            assertTrue(f.label,fittingValue(p,f)>base)
            assertEquals(1f,profile.fittingFactor(other),0f)
            val disabled=TankLoadout.decode(setOf("${f.name},16,0"))
            p.expansionProfiles[0]=l.equippedProfile(TankLoadout.decode(TankLoadout.encode(disabled)))
            assertTrue(fittingValue(p,f)>base)
            p.expansionProfiles[0]=profile
            val cp=w.capture()
            assertEquals(Checkpoint.FITTING_FORMAT,cp.write()[2].toInt())
            assertEquals(profile,Checkpoint.read(cp.write())!!.expansionProfiles[0])
            cp.campaignId=UUID(1,2)
            val wrapped=Checkpoint.read(cp.write())!!
            assertEquals(cp.campaignId,wrapped.campaignId)
            assertEquals(profile,wrapped.expansionProfiles[0])
            val packet=Wire.lobbyChoice(1,LobbyChoice(expansion=profile))
            assertEquals(profile,Wire.readLobbyChoice(packet)!!.second.expansion)
            assertNull(Wire.readLobbyChoice(packet.copyOf(packet.size-4)))
        }
        assertTrue(Wire.currentLobbyRules(Wire.lobbySync()))
        assertFalse(Wire.currentLobbyRules(Wire.lobbySync().copyOf(4)))
    }

    @Test fun prestigeAddsPermanentPowerAndPreservesOwnedFittings(){
        val l=Ledger().apply {
            setTestWallet(true,true)
            completeCycle(basic)
        }
        val initialFitting=TankFitting.rank(basic,l.expansions)
        var profile=l.expansionProfile
        val sibling=profile.factor(TankEvolution.TWIN,ExpansionEffect.POWER)
        for(cycle in 1..B.Organic.prestigeCap){
            if(cycle==1){
                assertTrue(l.prestigeEligible(basic))
                assertTrue(l.prestige(basic,0))
            }else{
                assertFalse(l.prestigeEligible(basic))
                l.earnTankPrestige(basic)
            }
            val next=l.expansionProfile
            assertTrue(next.factor(basic,ExpansionEffect.POWER)>profile.factor(basic,ExpansionEffect.POWER))
            assertEquals(sibling,next.factor(TankEvolution.TWIN,ExpansionEffect.POWER),0f)
            assertEquals(1,CampaignBook.level(l.campaign.experience(basic)))
            assertEquals(cycle,l.level(basic))
            assertEquals(initialFitting,TankFitting.rank(basic,l.expansions))
            profile=next
        }
        assertEquals(profile,Ledger.read(l.write())!!.expansionProfile)
    }

    @Test fun remainingBossCardsCanBeOfferedPickedAndSaved(){
        val cards=listOf(Perks.PIT_STOP,Perks.SECOND_LOOK)
        assertFalse(Perks.POINT_DEFENSE in Perks.bossCards)
        for(card in cards){
            val w=World(seed=42)
            w.skipTo(10)
            w.players.perks[0]=Perks.bossCards.filter{it !in cards}.fold(0){mask,id->mask or (1 shl id)}
            w.shop.open(w)
            val offered=(0 until Perks.OFFERED).map{w.shop.perkOffer(0,it)}
            assertEquals(cards.toSet(),offered.filter{it>=0}.toSet())
            assertTrue(w.shop.pickPerk(w,0,offered.indexOf(card)))
            assertTrue(w.players.has(0,card))
            assertEquals(w.players.perks[0],Checkpoint.read(w.capture().write())!!.perks[0])
        }
    }

    @Test fun pointDefenseProtectsGunlessTanksOncePerCooldown(){
        for(f in listOf(TankEvolution.RAMMER,TankEvolution.OVERSEER)){
            val w=World(seed=11)
            w.spawning=false
            w.devSetFrame(f)
            val p=w.players
            p.invuln[0]=0
            p.shieldCooldown[0]=999
            p.perks[0]=1 shl Perks.POINT_DEFENSE
            fun incoming(id:Int){
                w.hostile.add(id,p.x[0],p.y[0],0f,0f,20,1f,3f,0,-1)
                w.step(input)
            }
            val hp=p.hp[0]
            incoming(101)
            assertEquals(f.label,hp,p.hp[0])
            assertEquals(f.label,B.Tanks.Perks.pointDefenseSeconds*TICK_HZ,p.defenseCooldown[0])
            incoming(102)
            assertTrue(f.label,p.hp[0]<hp)
        }
    }

    @Test fun rammerPulseReturnsOnlyTheNearestThreeIncomingShots(){
        val w=World(seed=10);w.spawning=false;w.devSetFrame(TankEvolution.RAMMER)
        val p=w.players
        val f=p.evolution[0]
        p.expansionProfiles[0]=ExpansionProfile.fromOwned(setOf(OrganicResearch.root(f),PassiveExpansion.root(PassiveExpansion.familyId(f))))
        val h=w.hostile
        for((i,d) in listOf(50f,20f,40f,30f,15f).withIndex()){
            h.add(100+i,p.x[0]+d,p.y[0],if(i==4)250f else -250f,0f,120,1f,4f,0,-1)
        }
        assertTrue(w.activateTechnique(0))
        assertEquals(setOf(1,2,3),(0 until h.count).filter{h.life[it]==0}.toSet())
        assertEquals(3,w.bullets.count)
        for(i in 0 until w.bullets.count){
            assertEquals(0,w.bullets.owner[i])
            assertEquals(250f,w.bullets.vx[i],0f)
            assertTrue(w.bullets.damage[i]>0f)
        }
        val enemy=w.spawnEnemy(Bestiary.SLAB,p.x[0]+62f,p.y[0])
        w.enemies.hp[enemy]=10000f;w.enemies.maxHp[enemy]=10000f
        repeat(15){w.step(input)}
        assertTrue(w.enemies.hp[enemy]<10000f)
        assertFalse(w.activateTechnique(0))
    }

    @Test fun pitStopHealsSurvivorsAndSecondLookDiscountsOnlyTheFirstPaidReroll(){
        val w=World(seed=9)
        val p=w.players
        p.perks[0]=(1 shl Perks.PIT_STOP) or (1 shl Perks.SECOND_LOOK)
        p.seedResearch(0,SkillGraph.bit(0))
        p.coins[0]=10000
        p.hp[0]=3
        repeat(2){
            w.devOpenShop()
            val hp=p.hp[0]
            assertEquals(0,w.shop.rerollPrice(w,0))
            assertTrue(w.shop.reroll(w,0))
            val discounted=(Upgrades.rerollPrice(w.stage,0)*B.Tanks.Perks.firstRerollPercent/100.0).roundToInt().coerceAtLeast(1)
            val coins=p.coins[0]
            assertEquals(discounted,w.shop.rerollPrice(w,0))
            assertTrue(w.shop.reroll(w,0))
            assertEquals(coins-discounted,p.coins[0])
            assertEquals(Upgrades.rerollPrice(w.stage,1),w.shop.rerollPrice(w,0))
            w.nextStage()
            assertEquals(hp+B.Tanks.Perks.pitStopHeal,p.hp[0])
        }
        p.hp[0]=0;w.devOpenShop();w.nextStage()
        assertEquals(p.maxHp[0]/2,p.hp[0])
    }

    @Test fun lastStandAlsoBoostsRamImpactAtTwoHp(){
        val w=World(seed=11);w.devSetFrame(TankEvolution.RAMMER)
        val p=w.players
        val base=p.ramDamage(0)
        p.perks[0]=1 shl Perks.LAST_STAND
        p.hp[0]=3;assertEquals(base,p.ramDamage(0),0f)
        p.hp[0]=2;assertEquals(base*B.Tanks.Perks.lastStandDamage,p.ramDamage(0),.001f)
    }
}
