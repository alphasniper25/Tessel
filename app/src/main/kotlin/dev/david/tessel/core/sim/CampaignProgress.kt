package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance.Playtest.Xp
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.stats.StageReceipt
import java.util.UUID
import kotlin.math.abs

/** The host measures activity before aim assistance. Each cleared encounter has one frame per seat:
 * the campaign allows evolution only between encounters. Reset any partial count if a frame changes. */
class CampaignProgress {
    private var stage=-1
    private val active=IntArray(MAX_PLAYERS)
    private val frame=IntArray(MAX_PLAYERS){-1}
    private val kills=IntArray(MAX_PLAYERS)
    private var bosses=0
    private val damage=FloatArray(MAX_PLAYERS)
    private val revives=IntArray(MAX_PLAYERS)
    fun reset(){stage=-1;active.fill(0);frame.fill(-1)}
    fun step(w:World,commands:Array<PlayerInput>,localEngaged:Boolean,disconnected:Int){
        if((w.phase!=Phase.FIGHT && w.phase!=Phase.CLEAR)||w.practice||w.duel.on)return
        if(stage!=w.stage){stage=w.stage;active.fill(0);frame.fill(-1);bosses=w.bossesDown}
        for(p in 0 until w.playerCount){
            if(!w.players.alive(p)||disconnected and (1 shl p)!=0)continue
            val f=w.players.evolution[p].ordinal
            if(frame[p]!=f){frame[p]=f;kills[p]=w.players.kills[p];damage[p]=w.players.dealt[p];revives[p]=w.players.revived[p];active[p]=0}
            val input=commands[p]
            val engaged=if(p==0)localEngaged else input.fire || input.ability || abs(input.moveX)+abs(input.moveY)>.08f
            if(engaged&&active[p]<TICK_HZ*600)active[p]++
        }
    }
    fun receipt(w:World,id:UUID,p:Int,cleared:Boolean=true):StageReceipt?{
        if(stage!=w.stage||p !in 0 until w.playerCount||!w.players.present[p])return null
        val f=TankEvolution.entries.getOrNull(frame[p])?:return null
        val participated=active[p]>=Xp.minActiveTicks || w.players.kills[p]>kills[p] || w.players.dealt[p]>damage[p] || w.players.revived[p]>revives[p]
        if(!participated)return null
        val percent = if (w.presentCount()>1) 100+dev.david.tessel.core.balance.GameBalance.Economy.AccountGold.coopBonusPercent else 100
        val points = if (cleared) (active[p].toLong()*(100+f.tier*Xp.tierBonusPercent)*percent /
            (10_000L*Xp.ticksPerPoint)).toInt().coerceIn(1,Xp.maxPerStage) else 0
        return StageReceipt(id,stage,f,points,(w.players.kills[p]-kills[p]).coerceIn(0,10000),(w.bossesDown-bosses).coerceIn(0,32),cleared)
    }
}
