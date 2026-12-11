package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class BossPressure89Test {
    private val idle=Array(MAX_PLAYERS){PlayerInput()}

    @Test fun pressureAndSummonsGrowByDifficultyAndPhase(){
        for(difficulty in Difficulty.entries){
            val t=BossCombatTempo.of(difficulty)
            assertEquals(difficulty==Difficulty.EASY,t.lancerShowsLine())
            for(phase in 1..3){
                assertTrue(t.broodLimit(phase)<=48)
                assertTrue(t.broodSummonTicks(phase)>=90)
                if(phase>1){
                    assertTrue(t.preferredRange(phase)<t.preferredRange(phase-1))
                    assertTrue(t.broodWave(phase)>t.broodWave(phase-1))
                    assertTrue(t.broodSummonTicks(phase)<t.broodSummonTicks(phase-1))
                    assertTrue(t.broodVolleyTicks(phase)<t.broodVolleyTicks(phase-1))
                }
                if(difficulty.ordinal>0){
                    val prev=BossCombatTempo.entries[difficulty.ordinal-1]
                    assertTrue(t.preferredRange(phase)<=prev.preferredRange(phase))
                    assertTrue(t.lancerSpeed(phase)>prev.lancerSpeed(phase))
                    assertTrue(t.broodWave(phase)>prev.broodWave(phase))
                    assertTrue(t.broodDroneVolleyTicks(phase)<prev.broodDroneVolleyTicks(phase))
                }
            }
        }
    }

    @Test fun lancerImpossibleHullReducedOnlyForItsCampaignEncounter(){
        val w=World(seed=89);w.reset(1,89,Difficulty.IMPOSSIBLE);w.skipTo(10)
        val l=w.spawnEnemy(Bestiary.LANCER,500f,400f)
        val h=w.spawnEnemy(Bestiary.HEXARCH,800f,400f)
        assertEquals(Bestiary.of(Bestiary.LANCER).hp*w.bossHpScale()*w.soloBossHull(Bestiary.LANCER)*.85f,w.enemies.maxHp[l],.02f)
        assertEquals(Bestiary.of(Bestiary.HEXARCH).hp*w.bossHpScale()*w.soloBossHull(Bestiary.HEXARCH),w.enemies.maxHp[h],.02f)
    }

    @Test fun queenRepeatsWavesWithinCapAndDoesNotRegainShieldIndefinitely(){
        val w=World(seed=89);w.reset(1,89,Difficulty.IMPOSSIBLE)
        w.spawning=false;w.invincible=true
        val i=w.spawnEnemy(Bestiary.APIARY,ARENA_W*.5f,ARENA_H*.27f)
        val e=w.enemies;e.mode[i]=1;e.battlePhase[i]=3
        val pace=BossCombatTempo.IMPOSSIBLE
        repeat(pace.warning+1){w.step(idle)}
        assertEquals(pace.broodWave(3),w.encounters.guards(i))
        repeat(pace.broodSummonTicks(3)){w.step(idle)}
        assertTrue(w.encounters.guards(i)>pace.broodWave(3))
        var droneShots=0
        repeat(600){
            w.step(idle)
            assertTrue(w.encounters.guards(i)<=pace.broodLimit(3))
            assertTrue(w.hostile.count<=MAX_HOSTILE)
            droneShots=maxOf(droneShots,(0 until w.hostile.count).count{w.hostile.source[it]==Bestiary.DRONE})
        }
        assertTrue("marked drones never fired",droneShots>0)
        assertTrue(w.canDamageEnemy(i))
        assertEquals(EncounterDirector.EXPOSED,e.signal[i])
        val before=e.hp[i]
        w.damageEnemy(i,5f,1f,0f,0)
        assertTrue(e.hp[i]<before)
    }

    @Test fun randomizedBossBuildsUseLegalEarlierShopsAndRealEvolutionGates(){
        for(difficulty in Difficulty.entries)for(stage in 5..50 step 5){
            val w=World(seed=89);w.reset(1,89,difficulty)
            w.startRandomBossRehearsal(stage)
            val p=w.players
            assertEquals(stage,w.stage);assertEquals(Phase.FIGHT,w.phase)
            assertEquals(stage,w.rehearsalBossStage)
            assertEquals(p.maxHp[0],p.hp[0])
            assertTrue(p.coins[0]>=0)
            assertTrue(p.bought(0)>0)
            assertTrue(p.evolution[0].tier<=TankEvolution.targetTier(stage-1))
            if(stage==5)assertEquals(TankEvolution.BASIC,p.evolution[0])
            if(stage<=TankEvolution.SECRET_STAGE)assertFalse(p.evolution[0].secret)
            for(id in 0 until Upgrades.count)if(p.levels[0][id]>0){
                assertTrue(Upgrades.offered(id,p.evolution[0]))
                assertTrue(Upgrades.family(id,p.evolution[0])!=CardFamily.ECONOMY)
                assertTrue(p.levels[0][id]<=Upgrades.runCap(id))
                assertTrue(p.upgradeSpent[0][id]>0)
            }
            for(node in SkillGraph.nodes)if(SkillGraph.owns(p.skillMask(0),node.id))assertTrue(node.minStage<stage)
            assertFalse(p.techniquePreview[0])
            assertEquals(1,p.techniqueRank(0))
            repeat(100){w.step(idle)}
            val bosses=(0 until w.enemies.count).filter{Bestiary.of(w.enemies.type[it]).boss}
            assertEquals(if(stage==30)2 else 1,bosses.size)
            assertTrue(bosses.all{w.enemies.type[it]==Bestiary.campaignBoss(stage)})
        }
    }

    @Test fun differentSeedsProduceVarietyAndIdenticalSeedsReproduceBuilds(){
        fun setup(seed:Long):World=World(seed).apply{reset(1,seed,Difficulty.HARD);startRandomBossRehearsal(40)}
        val one=setup(11);val same=setup(11)
        assertEquals(one.players.evolution[0],same.players.evolution[0])
        assertArrayEquals(one.players.levels[0],same.players.levels[0])
        assertEquals(one.players.perks[0],same.players.perks[0])
        assertEquals(one.players.skillMask(0),same.players.skillMask(0))
        val variety=(1L..8L).map{setup(it)}.map{it.players.evolution[0] to it.players.levels[0].toList()}.toSet()
        assertTrue(variety.size>1)
    }
}
