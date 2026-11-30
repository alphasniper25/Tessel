package dev.david.tessel.core.stats

import dev.david.tessel.core.balance.GameBalance.Playtest as Rules
import dev.david.tessel.core.content.TankEvolution
import java.nio.ByteBuffer
import java.util.UUID

/** Only host-generated stage receipts reach this bounded, account-local journal. */
data class StageReceipt(val run: UUID, val stage: Int, val frame: TankEvolution, val xp: Int, val kills: Int, val bosses: Int)
data class AccountPrize(val gold: Int, val gems: Int)
enum class TaskMetric(val title: String) { STAGES("Clear stages"), KILLS("Defeat enemies"), BOSSES("Defeat bosses") }

class CampaignBook {
    companion object {
        const val SLOTS = 32
        const val FRAMES = 64
        const val EFFECT_SLOTS = 8
        const val BYTES = 8 + FRAMES*4 + 8 + 8 + 3*8*3 + 4 + 8 + 8 + EFFECT_SLOTS + SLOTS*(16+4+4+4+4)
        private const val LIMIT = 1_000_000_000_000L
        val levels = with(Rules.Xp){intArrayOf(level1,level2,level3,level4,level5,level6,level7,level8,level9,level10)}
        fun level(xp:Int) = levels.count { it<=xp }.coerceAtLeast(1)
        fun target(metric:TaskMetric,milestone:Boolean):Long = with(Rules.Rewards) {
            when(metric){
                TaskMetric.STAGES -> if(milestone)milestoneStages else dailyStageTarget
                TaskMetric.KILLS -> if(milestone)milestoneKills else dailyKillTarget
                TaskMetric.BOSSES -> if(milestone)milestoneBosses else dailyBossTarget
            }.toLong()
        }
        fun prize(metric:TaskMetric,milestone:Boolean)=with(Rules.Rewards){
            if(milestone)AccountPrize(milestoneGold,milestoneGems) else AccountPrize(when(metric){
                TaskMetric.STAGES->stageGold;TaskMetric.KILLS->killGold;TaskMetric.BOSSES->bossGold
            },if(metric==TaskMetric.KILLS)0 else dailyGems)
        }
    }
    private val xp=IntArray(FRAMES)
    private val total=LongArray(3)
    private val daily=LongArray(3)
    private val claimedMilestones=LongArray(3)
    var day=-1L;private set
    private var dailyClaims=0
    private var clock=0L
    var window=-1L;private set
    var cosmetics=0L;private set
    private val equipped=IntArray(EFFECT_SLOTS){-1}
    private data class Entry(val run:UUID,var stage:Int,var flags:Int,val order:Int,var defeatedStage:Int=0)
    private val entries=linkedMapOf<UUID,Entry>()
    fun experience(f:TankEvolution)=xp[f.ordinal]
    fun resetXp(f:TankEvolution){xp[f.ordinal]=0}
    var featuredOwned=0L; private set
    fun acceptWindow(now:Long,owned:Long):Boolean { if(now<=window)return false;window=now;featuredOwned=owned;return true }
    fun ownsEffect(index:Int)=index in 0..62 && cosmetics and (1L shl index)!=0L
    fun ownEffect(index:Int){require(index in 0..62);cosmetics=cosmetics or (1L shl index)}
    fun selected(slot:Int)=equipped[slot]
    fun equip(slot:Int,index:Int):Boolean{
        if(slot !in equipped.indices || (index != -1 && !ownsEffect(index)) || equipped[slot]==index)return false
        equipped[slot]=index;return true
    }
    fun begin(run:UUID,protected:Set<UUID> = emptySet()):Boolean{
        if(run in entries || run==UUID(0,0) || clock>=Int.MAX_VALUE)return false
        if(entries.size==SLOTS){
            val victim=entries.values.filter{it.run !in protected}.minWithOrNull(compareBy<Entry>{if(it.flags and 1!=0)0 else 1}.thenBy{it.order})?:return false
            entries.remove(victim.run)
        }
        entries[run]=Entry(run,0,0,(++clock).toInt());return true
    }
    fun open(run:UUID)=entries[run]?.let{it.flags and 1==0}==true
    fun freeze(run:UUID,stage:Int):Boolean {
        val e=entries[run]?:return false
        if(!open(run)||stage !in 1..50||stage<e.defeatedStage)return false
        e.defeatedStage=stage;return true
    }
    fun resumable(run:UUID,stage:Int,shop:Boolean):Boolean {
        val e=entries[run]?:return false
        return open(run)&&(stage>e.defeatedStage||shop&&stage==e.defeatedStage)
    }
    fun completed(run:UUID)=entries[run]?.let{it.flags and 1!=0}==true
    fun markEnded(run:UUID):Boolean {val e=entries[run]?:return false;if(e.flags and 1!=0)return false;e.flags=e.flags or 1;return true}
    fun unranked(run:UUID)=(entries[run]?.flags?:0) and 512 != 0
    fun markUnranked(run:UUID):Boolean{
        val e=entries[run]?:return false
        if(unranked(run))return false
        e.flags=e.flags or 512;return true
    }
    fun consumed(run:UUID,seat:Int)=seat in 0..7 && (entries[run]?.flags?:0) and (2 shl seat)!=0
    fun consume(run:UUID,seat:Int):Boolean{
        val e=entries[run]?:return false
        if(seat !in 0..7||!open(run)||consumed(run,seat))return false
        e.flags=e.flags or (2 shl seat);return true
    }
    private fun advanceDay(period:Long){
        if(period>day){day=period;daily.fill(0);dailyClaims=0}
    }
    fun award(receipt:StageReceipt,period:Long):Boolean{
        val e=entries[receipt.run]?:return false
        if(!open(receipt.run)||unranked(receipt.run)||receipt.stage !in 1..50||receipt.stage<=e.stage||
            receipt.xp !in 1..Rules.Xp.maxPerStage||receipt.kills !in 0..10000||receipt.bosses !in 0..32||period<0)return false
        e.stage=receipt.stage
        xp[receipt.frame.ordinal]=(experience(receipt.frame)+receipt.xp).coerceAtMost(levels.last())
        advanceDay(period)
        val amounts=intArrayOf(1,receipt.kills,receipt.bosses)
        for(i in amounts.indices){
            total[i]=(total[i]+amounts[i]).coerceAtMost(LIMIT)
            if(period==day)daily[i]=(daily[i]+amounts[i]).coerceAtMost(LIMIT)
        }
        return true
    }
    fun featuredTasks(period:Long)=List(2){TaskMetric.entries[Math.floorMod(period.coerceAtLeast(day)+it,3L).toInt()]}
    fun progress(m:TaskMetric,milestone:Boolean,period:Long):Long{
        val i=m.ordinal
        return if(milestone)(total[i]-claimedMilestones[i]*target(m,true)).coerceAtLeast(0) else if(period==day)daily[i] else 0
    }
    fun claimIndex(m:TaskMetric,milestone:Boolean)=if(milestone)claimedMilestones[m.ordinal] else 0L
    fun claimed(m:TaskMetric,period:Long)=period==day && dailyClaims and (1 shl m.ordinal)!=0
    fun claim(m:TaskMetric,milestone:Boolean,period:Long,expected:Long):Boolean{
        if(period<day||period<0||expected!=claimIndex(m,milestone)||progress(m,milestone,period)<target(m,milestone))return false
        if(milestone)claimedMilestones[m.ordinal]++ else {
            if(m !in featuredTasks(period)||claimed(m,period))return false
            dailyClaims=dailyClaims or (1 shl m.ordinal)
        }
        return true
    }
    fun write(b:ByteBuffer){
        xp.forEach(b::putInt);b.putLong(day).putLong(clock)
        for(a in listOf(total,daily,claimedMilestones))a.forEach(b::putLong)
        b.putLong(featuredOwned).putInt(dailyClaims).putLong(window).putLong(cosmetics);equipped.forEach{b.put(it.toByte())}
        val rows=entries.values.iterator()
        repeat(SLOTS){
            val e=if(rows.hasNext())rows.next() else null
            b.putLong(e?.run?.mostSignificantBits?:0).putLong(e?.run?.leastSignificantBits?:0)
            b.putInt(e?.stage?:0).putInt(e?.flags?:0).putInt(e?.order?:0).putInt(e?.defeatedStage?:0)
        }
    }
    fun read(b:ByteBuffer){
        for(i in xp.indices)xp[i]=b.int.also{require(it in 0..4000)}
        day=b.long.also{require(it>=-1)};clock=b.long.also{require(it in 0..Int.MAX_VALUE.toLong())}
        for(a in listOf(total,daily,claimedMilestones))for(i in a.indices)a[i]=b.long.also{require(it in 0..LIMIT)}
        for(m in TaskMetric.entries)require(daily[m.ordinal]<=total[m.ordinal]&&claimedMilestones[m.ordinal]<=total[m.ordinal])
        featuredOwned=b.long.also{require(it>=0)}
        dailyClaims=b.int.also{require(it in 0..7)};window=b.long.also{require(it>=-1)}
        cosmetics=b.long.also{require(it>=0)}
        for(i in equipped.indices)equipped[i]=b.get().toInt().also{require(it == -1||ownsEffect(it))}
        entries.clear()
        repeat(SLOTS){
            val id=UUID(b.long,b.long);val e=Entry(id,b.int,b.int,b.int,b.int)
            if(id!=UUID(0,0)){require(e.defeatedStage in 0..50&&e.stage in 0..50&&e.flags in 0..1023&&e.order in 1..clock&&entries.put(id,e)==null)}
            else require(e.stage==0&&e.flags==0&&e.order==0)
        }
    }
    fun copy()=CampaignBook().also{val b=ByteBuffer.allocate(BYTES);write(b);b.flip();it.read(b)}
}
