package dev.david.tessel.platform.net

/** Reserve before acceptance. Never discard an accepted frame: it may carry
 * unique events or hit reports. Credit is returned by the destination receipt. */
internal class RelayWindow(private val limit:Int){
    private data class Pending(val target:Int,val at:Long)
    private val pending=linkedMapOf<Int,Pending>()
    private var next=1
    @Synchronized fun reserve(target:Int,now:Long):Int?{
        if(pending.values.count{it.target==target}>=limit)return null
        while(next==0||pending.containsKey(next))next++
        val seq=next++
        pending[seq]=Pending(target,now)
        return seq
    }
    @Synchronized fun acknowledge(target:Int,sequence:Int):Boolean{
        if(pending[sequence]?.target!=target)return false
        pending.remove(sequence)
        return true
    }
    @Synchronized fun expired(now:Long)=pending.values.any{now-it.at>=12_000_000_000L}
    @Synchronized fun clear(){pending.clear()}
}
