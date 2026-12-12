package dev.david.tessel.core.stats

import dev.david.tessel.core.balance.GameBalance.Playtest as Rules
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.ClassAbilityProgress
import dev.david.tessel.core.content.TankAbilityRoster
import java.nio.ByteBuffer
import java.util.UUID

/** Only host-generated stage receipts reach this bounded, account-local journal. */
data class StageReceipt(val run: UUID, val stage: Int, val frame: TankEvolution, val xp: Int, val kills: Int, val bosses: Int, val cleared: Boolean = true)
internal fun freeUpgradeText(count:Int)="$count free "+(if(count==1)"upgrade" else "upgrades")
data class TankXpAward(val frame:TankEvolution,val earned:Int,val total:Int)
/** XP within one tank level, projected from the existing cumulative save value. */
data class TankLevelProgress(val level:Int,val earned:Int,val required:Int) {
    val full get()=level==CampaignBook.levels.size
    val remaining get()=required-earned
}
data class TankLevelQuote(val frame:TankEvolution,val prestige:Int,val xp:Int,val gems:Int)
data class AccountPrize(val gold: Int, val gems: Int)
enum class TaskMetric(val title: String) { STAGES("Clear stages"), KILLS("Defeat enemies"), BOSSES("Defeat bosses") }

class CampaignBook {
    companion object {
        const val SLOTS = 32
        const val FRAMES = 64
        const val EFFECT_SLOTS = 8
        const val EDITION_BYTES=4*2*8+(EFFECT_SLOTS+1)*2
        const val V8_BYTES = 8 + FRAMES*4 + 8 + 8 + 3*8*3 + 4 + 8 + 8 + EFFECT_SLOTS + SLOTS*(16+4+4+4+4)
        const val LOG_TYPES=64
        const val BYTES = V8_BYTES + SLOTS * (12+4+LOG_TYPES*2) + 16 + 8 + 3 * 8 + 3 * 8
        private const val LIMIT = 1_000_000_000_000L
        private const val ABILITY_BYTES = FRAMES * 2
        private const val ABILITY_BOOK_V2 = 0xa2
        private const val BOSS_INTERVAL = 5
        val levels = with(Rules.Xp){intArrayOf(level1,level2,level3,level4,level5,level6,level7,level8,level9,level10)}
        fun level(xp:Int) = levels.count { it<=xp }.coerceAtLeast(1)
        fun levelProgress(xp:Int):TankLevelProgress {
            val level=level(xp)
            val index=level-1
            if(level==levels.size){
                val last=levels[index]-levels[index-1]
                return TankLevelProgress(level,last,last)
            }
            return TankLevelProgress(level,(xp-levels[index]).coerceAtLeast(0),levels[index+1]-levels[index])
        }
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
    private val flightStages=IntArray(FRAMES)
    private val abilityEntitlements=IntArray(FRAMES)
    private val bestAbilityKills=IntArray(FRAMES)
    private val deepestAbilityBoss=IntArray(FRAMES)
    fun stagesWith(f:TankEvolution)=flightStages[f.ordinal]
    internal fun abilityProgress(f: TankEvolution) = ClassAbilityProgress(
        stagesWith(f), bestAbilityKills[f.ordinal], deepestAbilityBoss[f.ordinal] * BOSS_INTERVAL,
    )
    fun ownsAbility(f:TankEvolution,choice:Int)=abilityEntitlements[f.ordinal] and (1 shl choice)!=0
    internal fun unlockAbility(f:TankEvolution,choice:Int){abilityEntitlements[f.ordinal]=abilityEntitlements[f.ordinal] or (1 shl choice)}
    val hasAbilityProgress get()=flightStages.any{it>0} || abilityEntitlements.any{it!=0}

    // The existing 128-byte extension has room for 33 three-byte class records.
    // Prior builds only used the first 33 of 64 reserved slots. Keep all later offsets stable.
    fun writeAbilityProgress(b: ByteBuffer) {
        check(TankEvolution.entries.size * 3 < ABILITY_BYTES)
        val start = b.position()
        for (frame in TankEvolution.entries) {
            val i = frame.ordinal
            b.put(flightStages[i].toByte()).put(bestAbilityKills[i].toByte())
                .put((abilityEntitlements[i] or (deepestAbilityBoss[i] shl 4)).toByte())
        }
        while (b.position() < start + ABILITY_BYTES - 1) b.put(0)
        b.put(ABILITY_BOOK_V2.toByte())
    }

    /** True for the original flight-stage/entitlement records, which need legacy unlock migration. */
    fun readAbilityProgress(b: ByteBuffer): Boolean {
        val end = b.position() + ABILITY_BYTES
        require(end <= b.limit())
        if ((b.get(end - 1).toInt() and 255) == ABILITY_BOOK_V2) {
            for (frame in TankEvolution.entries) {
                val i = frame.ordinal
                flightStages[i] = (b.get().toInt() and 255).also { require(it <= 8) }
                bestAbilityKills[i] = (b.get().toInt() and 255).also { require(it <= 127) }
                val packed = b.get().toInt() and 255
                abilityEntitlements[i] = packed and 15
                deepestAbilityBoss[i] = (packed ushr 4).also { require(it <= 50 / BOSS_INTERVAL) }
            }
            while (b.position() < end - 1) require(b.get().toInt() == 0)
            b.get()
            return false
        }
        for (i in flightStages.indices) {
            flightStages[i] = (b.get().toInt() and 255).also { require(it <= 8) }
            abilityEntitlements[i] = (b.get().toInt() and 255).also { require(it and 14 == it) }
        }
        return true
    }
    private val total=LongArray(3)
    private val daily=LongArray(3)
    private val claimedMilestones=LongArray(3)
    var day=-1L;private set
    private var dailyClaims=0
    private var clock=0L
    var window=-1L;private set
    var cosmetics=0L;private set
    private val extended=LongArray(6)
    private val extendedWindow=LongArray(6)
    private val equipped=IntArray(EFFECT_SLOTS+1){-1}
    private data class Entry(val run:UUID,var stage:Int,var flags:Int,val order:Int,var defeatedStage:Int=0, var pending:Int=0, var kills:Int=0, var bosses:Int=0,var logStage:Int=0,val logCounts:IntArray=IntArray(LOG_TYPES))
    private val entries=linkedMapOf<UUID,Entry>()
    fun experience(f:TankEvolution)=xp[f.ordinal]
    internal fun finishLevel(frame:TankEvolution):Boolean {
        val progress=levelProgress(experience(frame))
        if(progress.full)return false
        addTankXp(frame,progress.remaining)
        return true
    }
    internal fun resetTankProgress() {
        xp.fill(0)
        flightStages.fill(0)
        abilityEntitlements.fill(0)
        bestAbilityKills.fill(0)
        deepestAbilityBoss.fill(0)
    }
    fun resetXp(f:TankEvolution){xp[f.ordinal]=0}
    var featuredOwned=0L; private set
    fun acceptWindow(now:Long,owned:Long):Boolean { if(now<=window)return false;window=now;featuredOwned=owned;extra.copyInto(windowExtra);extended.copyInto(extendedWindow);return true }
    // V1 recipe IDs 124..219 use their own bits; the legacy mask stays byte compatible.
    private val extra=LongArray(3)
    private val windowExtra=LongArray(3)
    fun featuredRecipeOwned(index:Int):Boolean = if(index in 130 until dev.david.tessel.core.content.Workshop.items.size)extendedWindow[(index-130)/64] and (1L shl ((index-130)%64))!=0L else index in 24..119 && windowExtra[(index-24)/32] and (1L shl ((index-24)%32))!=0L
    fun ownsEffect(index:Int):Boolean = when(index){
        in 130 until dev.david.tessel.core.content.Workshop.items.size -> extended[(index-130)/64] and (1L shl ((index-130)%64))!=0L
        in 120..129 -> cosmetics and (1L shl (index-96))!=0L
        in 0..23 -> cosmetics and (1L shl index)!=0L
        in 24..119 -> extra[(index-24)/32] and (1L shl ((index-24)%32))!=0L
        else -> false
    }
    fun ownEffect(index:Int){
        require(index in dev.david.tessel.core.content.Workshop.items.indices)
        if(index>=130){val word=(index-130)/64;extended[word]=extended[word] or (1L shl ((index-130)%64))}
        else if(index>=120)cosmetics=cosmetics or (1L shl (index-96))
        else if(index<24) cosmetics=cosmetics or (1L shl index)
        else { val word=(index-24)/32; extra[word]=extra[word] or (1L shl ((index-24)%32)) }
    }
    var adDay=-1L; private set
    var adCount=0; private set
    private var pendingAd=0L
    private var gemAd=false
    fun remainingAds(period:Long,limit:Int)=when { period<adDay -> 0; period>adDay -> limit; else -> (limit-adCount).coerceAtLeast(0) }
    fun reserveAd(period:Long,token:Long,limit:Int,gems:Boolean=false):Boolean{
        if(period<0||token==0L||remainingAds(period,limit)==0)return false
        if(period>adDay){adDay=period;adCount=0}
        pendingAd=token;gemAd=gems
        return true
    }
    fun redeemAd(period:Long,token:Long,limit:Int,gems:Boolean=false):Boolean{
        if(token==0L||period!=adDay||token!=pendingAd||gemAd!=gems||adCount>=limit)return false
        pendingAd=0;gemAd=false; adCount++;return true
    }
    fun selected(slot:Int)=equipped[slot]
    fun equip(slot:Int,index:Int):Boolean{
        if(slot !in equipped.indices || (index != -1 && (!ownsEffect(index) || dev.david.tessel.core.content.Workshop.items.getOrNull(index)?.slot?.ordinal!=slot)) || equipped[slot]==index)return false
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
    /** Executes inside the same ledger transaction as the result and completed flag. */
    fun finish(run:UUID,frame:TankEvolution?,won:Boolean,rewardPercent:Int=100,equipmentXpPercent:Int=0):TankXpAward? {
        if(!markEnded(run) || frame==null || unranked(run))return null
        val base=if(won)Rules.Xp.victoryFinish else Rules.Xp.defeatFinish
        val bonus = equipmentXpPercent.coerceIn(0, dev.david.tessel.core.equipment.ArsenalStat.EXPERIENCE.cap)
        return addTankXp(frame, (base * rewardPercent * (100 + bonus) + 5_000) / 10_000)
    }
    private fun addTankXp(frame:TankEvolution,amount:Int):TankXpAward {
        val before=experience(frame)
        val earned=minOf(amount,(levels.last()-before).coerceAtLeast(0))
        xp[frame.ordinal]=before+earned
        return TankXpAward(frame,earned,before+earned)
    }

    fun unranked(run:UUID)=(entries[run]?.flags?:0) and 512 != 0
    fun markUnranked(run:UUID):Boolean{
        val e=entries[run]?:return false
        if(unranked(run))return false
        e.flags=e.flags or 512;return true
    }
    fun consumed(run:UUID,seat:Int)=seat in 0..7 && (entries[run]?.flags?:0) and (2 shl seat)!=0
    fun consume(run:UUID,seat:Int):Boolean{
        return seat in 0..7 && consumeTeam(run,1 shl seat)
    }
    fun consumeTeam(run:UUID,seats:Int,unranked:Boolean=false):Boolean {
        val e=entries[run] ?: return false
        if(seats !in 1..255 || !open(run) || (e.flags and (seats shl 1))!=0)return false
        e.flags=e.flags or (seats shl 1)
        if(unranked)markUnranked(run)
        return true
    }
    private fun advanceDay(period:Long){
        if(period>day){day=period;daily.fill(0);dailyClaims=0}
    }
    fun encounters(r:dev.david.tessel.core.net.EncounterReport,l:Ledger):Boolean {
        val e=entries[r.run]?:return false
        if(!open(r.run)||unranked(r.run)||!r.valid()||r.stage<e.logStage)return false
        var changed=r.stage>e.logStage
        if(changed){e.logStage=r.stage;e.logCounts.fill(0)}
        for(i in r.defeated.indices){
            if(r.seen and (1L shl i)==0L)continue
            if(!l.seen[i]||r.stage<l.firstStage[i]){
                l.seen[i]=true;l.firstStage[i]=r.stage;changed=true
            }
            val delta=r.defeated[i]-e.logCounts[i]
            if(delta>0){
                l.defeated[i]=(l.defeated[i].toLong()+delta).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                e.logCounts[i]=r.defeated[i];changed=true
            }
        }
        return changed
    }
    fun award(receipt:StageReceipt,period:Long):Boolean{
        val e=entries[receipt.run]?:return false
        if(!open(receipt.run)||unranked(receipt.run)||receipt.stage !in 1..50||receipt.stage<=e.stage||
            receipt.xp !in 0..Rules.Xp.maxPerStage||receipt.kills !in 0..10000||receipt.bosses !in 0..32||period<0)return false
        if(receipt.stage<e.pending || !receipt.cleared && receipt.xp!=0)return false
        if(e.pending!=receipt.stage){e.pending=receipt.stage;e.kills=0;e.bosses=0}
        val killDelta=(receipt.kills-e.kills).coerceAtLeast(0)
        val bossDelta=(receipt.bosses-e.bosses).coerceAtLeast(0)
        if(!receipt.cleared && killDelta==0 && bossDelta==0)return false
        e.kills=maxOf(e.kills,receipt.kills);e.bosses=maxOf(e.bosses,receipt.bosses)
        if(receipt.cleared){
            e.stage=receipt.stage
            val i=receipt.frame.ordinal
            if (receipt.xp > 0) {
                flightStages[i] = (flightStages[i] + 1).coerceAtMost(8)
                bestAbilityKills[i] = maxOf(bestAbilityKills[i], e.kills.coerceAtMost(127))
                if (e.bosses > 0) deepestAbilityBoss[i] = maxOf(deepestAbilityBoss[i], receipt.stage / BOSS_INTERVAL)
                val progress = abilityProgress(receipt.frame)
                for (ability in TankAbilityRoster.forClass(receipt.frame)) {
                    if (ability.achievement.achieved(progress) >= ability.achievement.target) {
                        unlockAbility(receipt.frame, ability.choice)
                    }
                }
            }
        }
        addTankXp(receipt.frame,receipt.xp)
        advanceDay(period)
        val amounts=intArrayOf(if(receipt.cleared)1 else 0,killDelta,bossDelta)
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
        b.putLong(featuredOwned).putInt(dailyClaims).putLong(window).putLong(cosmetics);for(i in 0 until EFFECT_SLOTS)b.put(legacyEquipment(equipped[i]))
        val rows=entries.values.iterator()
        repeat(SLOTS){
            val e=if(rows.hasNext())rows.next() else null
            b.putLong(e?.run?.mostSignificantBits?:0).putLong(e?.run?.leastSignificantBits?:0)
            b.putInt(e?.stage?:0).putInt(e?.flags?:0).putInt(e?.order?:0).putInt(e?.defeatedStage?:0)
        }
        val ext=entries.values.iterator()
        repeat(SLOTS){
            val e=if(ext.hasNext())ext.next() else null
            b.putInt(e?.pending?:0).putInt(e?.kills?:0).putInt(e?.bosses?:0).putInt(e?.logStage?:0)
            repeat(LOG_TYPES){i->b.putShort((e?.logCounts?.get(i)?:0).toShort())}
        }
        b.putLong(adDay).putInt(adCount).putInt(if(gemAd)1 else 0).putLong(pendingAd)
        extra.forEach(b::putLong);windowExtra.forEach(b::putLong)
    }
    fun read(b:ByteBuffer,version:Int=9){
        for(i in xp.indices)xp[i]=b.int.also{require(it in 0..4000)}
        day=b.long.also{require(it>=-1)};clock=b.long.also{require(it in 0..Int.MAX_VALUE.toLong())}
        for(a in listOf(total,daily,claimedMilestones))for(i in a.indices)a[i]=b.long.also{require(it in 0..LIMIT)}
        for(m in TaskMetric.entries)require(daily[m.ordinal]<=total[m.ordinal]&&claimedMilestones[m.ordinal]<=total[m.ordinal])
        featuredOwned=b.long.also{require(it>=0)}
        dailyClaims=b.int.also{require(it in 0..7)};window=b.long.also{require(it>=-1)}
        cosmetics=b.long.also{require(it>=0)}
        for(i in 0 until EFFECT_SLOTS)equipped[i]=(b.get().toInt() and 255).let{if(it==255)-1 else it}.also{require(it in -1..(if(version>=12)229 else 129))}
        entries.clear()
        repeat(SLOTS){
            val id=UUID(b.long,b.long);val e=Entry(id,b.int,b.int,b.int,b.int)
            if(id!=UUID(0,0)){require(e.defeatedStage in 0..50&&e.stage in 0..50&&e.flags in 0..1023&&e.order in 1..clock&&entries.put(id,e)==null)}
            else require(e.stage==0&&e.flags==0&&e.order==0)
        }
        if(version>=9){
            val rows=entries.values.iterator()
            repeat(SLOTS){
                val stage=b.int;val kills=b.int;val bosses=b.int
                require(stage in 0..50&&kills in 0..10000&&bosses in 0..32)
                val logStage=b.int.also{require(it in 0..50)}
                val row=if(rows.hasNext())rows.next() else null
                row?.also{it.pending=stage;it.kills=kills;it.bosses=bosses;it.logStage=logStage}
                repeat(LOG_TYPES){i->val count=b.short.toInt();require(count in 0..10000);row?.logCounts?.set(i,count)}
            }
            adDay=b.long.also{require(it>=-1)};adCount=b.int.also{require(it in 0..100)};gemAd=b.int.also{require(it in 0..1)}==1;pendingAd=b.long
            for(a in listOf(extra,windowExtra))for(i in a.indices)a[i]=b.long.also{require(it in 0..0xffffffffL)}
        }
        if(version<12)require(equipped.all{it == -1 || ownsEffect(it)})
    }
    val hasCollection get()=extended.any{it!=0L} || extendedWindow.any{it!=0L}
    fun writeCollection(b:ByteBuffer){
        for(a in listOf(extended,extendedWindow))for(i in 0..1)b.putLong(a[i])
        b.put(legacyEquipment(equipped.last()))
    }
    fun readCollection(b:ByteBuffer){
        for(a in listOf(extended,extendedWindow))for(i in 0..1)a[i]=b.long
        equipped[EFFECT_SLOTS]=(b.get().toInt() and 255).let{if(it==255)-1 else it}
        require(equipped.withIndex().all{(slot,id)->id == -1 || ownsEffect(id) && dev.david.tessel.core.content.Workshop.items[id].slot.ordinal==slot})
    }
    private fun legacyEquipment(index:Int)=(if(index<=229)index else -1).toByte()
    val hasEditions get()=(extended[1] ushr 36)!=0L || (extendedWindow[1] ushr 36)!=0L ||
        (2 until extended.size).any{extended[it]!=0L || extendedWindow[it]!=0L}
    fun writeEditions(b:ByteBuffer){
        for(a in listOf(extended,extendedWindow))for(i in 2 until a.size)b.putLong(a[i])
        for(index in equipped)b.putShort(index.toShort())
    }
    fun readEditions(b:ByteBuffer){
        for(a in listOf(extended,extendedWindow))for(i in 2 until a.size)a[i]=b.long
        for(slot in equipped.indices){
            val index=b.short.toInt()
            require(index == -1 || ownsEffect(index) && dev.david.tessel.core.content.Workshop.items[index].slot.ordinal==slot)
            equipped[slot]=index
        }
    }
    fun copy()=CampaignBook().also{val b=ByteBuffer.allocate(BYTES+33+EDITION_BYTES);write(b);writeCollection(b);writeEditions(b);b.flip();it.read(b,12);it.readCollection(b);it.readEditions(b);flightStages.copyInto(it.flightStages);abilityEntitlements.copyInto(it.abilityEntitlements);bestAbilityKills.copyInto(it.bestAbilityKills);deepestAbilityBoss.copyInto(it.deepestAbilityBoss)}
}
