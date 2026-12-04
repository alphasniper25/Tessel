package dev.david.tessel.core.sim

/** Fixed ground ports, shared by the authoritative volleys and both renderers. */
object RampartCast {
    const val PORTS=4
    const val WARNING=60
    fun beat(ticks:Int,phase:Int)=if(phase<2 || ticks<120)0 else (ticks-120)%(if(phase==2)360 else 270)
    fun x(boss:Float,port:Int)=(boss+if(port%2==0)-155f else 155f).coerceIn(30f,ARENA_W-30f)
    fun y(boss:Float,port:Int)=(boss+if(port<2)-95f else 95f).coerceIn(30f,ARENA_H-30f)
}
