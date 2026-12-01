package dev.david.tessel.core.net

import dev.david.tessel.core.content.Bestiary
import java.nio.ByteBuffer
import java.util.UUID

/** Optional control message. One bounded team field guide snapshot at a safe boundary. */
data class EncounterReport(val run:UUID,val stage:Int,val seen:Long,val defeated:IntArray){
    fun valid()=run!=UUID(0,0)&&stage in 1..50&&defeated.size==Bestiary.size&&Bestiary.size<64&&
        seen ushr Bestiary.size==0L&&defeated.indices.all{defeated[it] in 0..10000 && (defeated[it]==0 || seen and (1L shl it)!=0L)}
    fun bytes():ByteArray{
        require(valid())
        val b=Wire.buffer(32+2*defeated.size);Wire.begin(b,TYPE)
        writeFields(b)
        return Wire.finish(b)
    }
    fun writeFields(b:ByteBuffer){
        b.put(1).putLong(run.mostSignificantBits).putLong(run.leastSignificantBits).put(stage.toByte()).putLong(seen).put(defeated.size.toByte())
        defeated.forEach{b.putShort(it.toShort())}
    }
    companion object{
        const val TYPE=17
        fun read(data:ByteArray):EncounterReport?{
            if(data.size!=31+2*Bestiary.size||Wire.typeOf(data)!=TYPE)return null
            return readFields(Wire.open(data))
        }
        fun readFields(b:ByteBuffer):EncounterReport?{
            if(b.remaining()!=27+2*Bestiary.size || b.get().toInt()!=1)return null
            val id=UUID(b.long,b.long);val stage=b.get().toInt();val seen=b.long
            if(b.get().toInt()!=Bestiary.size)return null
            return EncounterReport(id,stage,seen,IntArray(Bestiary.size){b.short.toInt()}).takeIf{it.valid()}
        }
    }
}

class EncounterCounter{
    var stage=0;private set
    var seen=0L;private set
    private val counts=IntArray(Bestiary.size)
    fun reset(){stage=0;seen=0;counts.fill(0)}
    fun observe(type:Int,current:Int,kill:Boolean=false){
        if(stage!=current){reset();stage=current}
        seen=seen or (1L shl type)
        if(kill)counts[type]=(counts[type]+1).coerceAtMost(10000)
    }
    fun report(id:UUID)=if(seen!=0L)EncounterReport(id,stage,seen,counts.copyOf()) else null
}
