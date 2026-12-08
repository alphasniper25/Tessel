package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.balance.GameBalance.Enemies.Encounters as Rules
import dev.david.tessel.core.net.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class Encounter87Test {
    private val idle=Array(MAX_PLAYERS){PlayerInput()}
    private fun fight(type:Int):World = World(seed=87).apply {
        spawning=false;invincible=true
        val i=spawnEnemy(type,ARENA_W*.5f,ARENA_H*.5f)
        enemies.mode[i]=2
        step(idle)
    }

    @Test fun everyMazeHasARouteFromEveryRoomForAnEntireTank(){
        val field=EncounterField()
        for(seed in 1..250)for(phase in 1..3)for(age in intArrayOf(48,175,300)){
            field.configure(Bestiary.GYRE,phase,seed,age)
            val seen=BooleanArray(18);val queue=IntArray(18);var read=0;var write=1;seen[0]=true
            while(read<write){
                val a=queue[read++]
                for(b in intArrayOf(a-6,a+6,a-1,a+1)){
                    if(b !in seen.indices || seen[b] || abs(a%6-b%6)+abs(a/6-b/6)!=1)continue
                    val ax=(a%6+.5f)*ARENA_W/6;val ay=(a/6+.5f)*ARENA_H/3
                    val bx=(b%6+.5f)*ARENA_W/6;val by=(b/6+.5f)*ARENA_H/3
                    if(field.contact(ax,ay,bx,by,Balance.PLAYER_RADIUS)<0){seen[b]=true;queue[write++]=b}
                }
            }
            assertEquals(18,write);assertEquals(phase==3,field.harmful)
            val x=(field.ax[0]+field.bx[0])/2;val y=(field.ay[0]+field.by[0])/2
            assertTrue(field.contact(x-40,y-40,x+40,y+40,3f)>=0)
        }
    }

    @Test fun mirrorReturnsARealHostileShotThenAllowsDamageWhileStopped(){
        val w=fight(Bestiary.LANCER);val e=w.enemies
        repeat(Rules.warningTicks){w.step(idle)}
        assertEquals(EncounterDirector.RUSH,e.signal[0])
        val before=e.hp[0];val shots=w.hostile.count
        repeat(30){w.damageEnemy(0,20f,1f,0f,0,projectile=true)}
        assertEquals(before,e.hp[0],0f);assertEquals(shots+1,w.hostile.count);assertTrue(w.hostile.vx[shots]<0)
        repeat(65){w.step(idle)}
        w.damageEnemy(0,20f,1f,0f,0,projectile=true);assertTrue(e.hp[0]<before)
    }

    @Test fun openingBroodPaysOutAndFirstClearOpensTheHive(){
        val w=fight(Bestiary.APIARY);val e=w.enemies
        repeat(Rules.warningTicks){w.step(idle)}
        assertEquals(BossCombatTempo.NORMAL.broodWave(1),w.encounters.guards(0))
        val before=e.hp[0];w.damageEnemy(0,15f,1f,0f,0);assertEquals(before,e.hp[0],0f)
        for(i in 1 until e.count)if(e.pattern[i]==e.id[0])w.damageEnemy(i,1e6f,1f,0f,0)
        w.damageEnemy(0,15f,1f,0f,0);assertTrue(e.hp[0]<before)
        assertTrue(w.coins.count>=BossCombatTempo.NORMAL.broodWave(1)*2)
    }

    @Test fun platesAbsorbActualDamageAndGuidedMissilesTurnAndExpire(){
        val w=fight(Bestiary.RAMPART);val e=w.enemies
        val hp=e.hp[0];val shield=e.reserve[0]
        assertTrue(shield>0f)
        w.damageEnemy(0,shield+10,1f,0f,0)
        assertEquals(0f,e.reserve[0],.001f);assertEquals(hp-10,e.hp[0],.01f)
        val m=w.encounters.missiles;m.launch(500f,400f,0f,0)
        w.players.x[0]=500f;w.players.y[0]=700f
        m.step(w);assertTrue(m.heading[0]>0);assertTrue(m.heading[0]<=Rules.missileTurn*TICK_SECONDS+.001f)
        repeat(200){m.step(w)};assertEquals(0,m.life.sum())
    }

    @Test fun guestLaserContactMustBeOnAnActivePanelAndCostsOneHull(){
        val w=World(seed=87);w.reset(2,87);w.spawning=false
        val p=w.players
        val field=w.encounters.field
        field.configure(Bestiary.GYRE,3,17,100)
        p.hp[1]=10;p.maxHp[1]=10;p.invuln[1]=0
        p.x[1]=ARENA_W/12;p.y[1]=ARENA_H/6
        w.remoteHurt(1,EncounterField.REMOTE_LASER_CONTACT);assertEquals(10,p.hp[1])
        p.x[1]=(field.ax[0]+field.bx[0])*.5f;p.y[1]=(field.ay[0]+field.by[0])*.5f
        w.remoteHurt(1,EncounterField.REMOTE_LASER_CONTACT);assertEquals(9,p.hp[1])
        w.remoteHurt(1,EncounterField.REMOTE_LASER_CONTACT);assertEquals(9,p.hp[1])
    }

    @Test fun snapCarriesTheSameWallsLandingAndMissile(){
        val w=fight(Bestiary.GYRE);w.damageEnemy(0,10f,0f,0f,0)
        repeat(Rules.warningTicks+2){w.step(idle)}
        w.encounters.missiles.launch(200f,300f,.4f,0)
        val buf=Wire.buffer(MAX_MESSAGE*2);Protocol.writeSnapshot(buf,w,false,false,0,Events(),Events(),Events(),0,Echo())
        val s=Snapshot();Protocol.readSnapshot(Wire.open(Wire.finish(buf)),s)
        assertEquals(EncounterDirector.MAZE,s.bossSignal[0]);assertEquals(w.enemies.markX[0],s.markX[0],1f)
        val replica=EncounterField();replica.configure(s.enemyType[0],s.encounterPhase[0],s.encounterSeed[0],s.encounterAge[0])
        for(k in 0 until replica.count){assertEquals(w.encounters.field.ax[k],replica.ax[k],.01f);assertEquals(w.encounters.field.by[k],replica.by[k],.01f)}
        assertEquals(200f,s.missiles.x[0],1f)
    }
}
