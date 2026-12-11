package dev.david.tessel.core.net

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.stats.StageReceipt
import dev.david.tessel.core.sim.StageContract
import java.nio.ByteBuffer
import java.util.UUID

/** Optional, versioned campaign records in the snapshot envelope. */
data class CampaignMessage(val kind:Int,val id:UUID,val attempt:Int=0,val seat:Int=0,val value:Int=0,
    val stage:Int=0,val frame:Int=0,val kills:Int=0,val bosses:Int=0,val contractOutcome:Int=0){
    fun bytes():ByteArray{
        val b=Wire.buffer(44);Wire.begin(b,TYPE)
        writeFields(b)
        return Wire.finish(b)
    }
    fun writeFields(b:ByteBuffer){
        b.put(if (contractOutcome == 0) 1 else 2).put(kind.toByte()).putLong(id.mostSignificantBits).putLong(id.leastSignificantBits)
        b.putInt(attempt).put(seat.toByte()).putInt(value).put(stage.toByte()).put(frame.toByte()).putShort(kills.toShort()).put(bosses.toByte())
        if (contractOutcome != 0) b.put(contractOutcome.toByte())
    }
    fun receipt()=StageReceipt(id,stage,TankEvolution.entries[frame],value,kills,bosses,kind!=PARTIAL)
    fun receiptContract(): StageContract? = StageContract.fromId(contractOutcome and 3)
    fun receiptContractWon(): Boolean = contractOutcome and 4 != 0
    companion object{
        const val READY_PROMPT=2
        const val TYPE=16
        const val CAPABILITY=1;const val BEGIN=2;const val RECEIPT=3;const val DECIDE=4;const val ANSWER=5
        const val RESUME=6;const val END=7;const val COMBAT_CAP=8;const val PARTIAL=9;const val SHORT_CLEAR=10
        val ZERO=UUID(0,0)
        fun contractResult(contract: StageContract?, won: Boolean) =
            if (contract == null) 0 else contract.id or (if (won) 4 else 0)
        fun read(bytes:ByteArray):CampaignMessage?{
            if(bytes.size !in 36..37 || Wire.typeOf(bytes)!=TYPE)return null
            return readFields(Wire.open(bytes))
        }
        fun readFields(b:ByteBuffer):CampaignMessage?{
            val size = b.remaining()
            if (size !in 32..33 || b.get().toInt() != size - 31) return null
            val kind=b.get().toInt();val id=UUID(b.long,b.long)
            val m=CampaignMessage(kind,id,b.int,b.get().toInt(),b.int,b.get().toInt(),b.get().toInt(),b.short.toInt(),b.get().toInt(),
                if (size == 33) b.get().toInt() else 0)
            if(kind !in CAPABILITY..SHORT_CLEAR||m.seat !in 0..7||m.attempt<0||m.stage !in 0..50||m.frame !in TankEvolution.entries.indices||m.kills !in 0..10000||m.bosses !in 0..32)return null
            if(kind !in listOf(CAPABILITY,COMBAT_CAP)&&id==ZERO)return null
            if(kind in listOf(CAPABILITY,COMBAT_CAP)&&(id!=ZERO||m.value!=0))return null
            if(kind==BEGIN && m.value !in 0..2)return null
            if(kind==DECIDE && m.value !in 0..READY_PROMPT || kind==ANSWER && m.value !in 0..1)return null
            if(kind==RECEIPT&&(m.stage==0||m.value !in 1..dev.david.tessel.core.balance.GameBalance.Playtest.Xp.maxPerStage))return null
            if(kind in listOf(PARTIAL,SHORT_CLEAR)&&(m.stage==0||m.value!=0))return null
            if (size == 33 && (kind !in listOf(RECEIPT, SHORT_CLEAR) ||
                    m.contractOutcome !in 1..7 || m.contractOutcome == 4 || !StageContract.offered(m.stage))) return null
            return m
        }
    }
}
