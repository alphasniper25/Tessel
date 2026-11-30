package dev.david.tessel.core.content

import kotlin.math.*

/** Layout version 1. Polar cells have addresses independent of purchases, screen size and rank cap. */
internal object OrganicResearchGraph {
    const val VERSION = 1
    data class XY(val x: Float, val y: Float)
    data class Cell(val row: Int, val column: Int)
    fun polar(radius: Double, angle: Double) = XY((radius*cos(angle)).toFloat(),(radius*sin(angle)).toFloat())
    private fun jitter(key: String): Double {
        var n = key.hashCode() xor 0x1b873593
        n = (n xor (n ushr 16)) * 0x45d9f3b
        return ((n ushr 8) and 65535) / 65535.0 - .5
    }
    /** A sequence snakes across each patch. Alternating patches meet on the same side. */
    fun cell(index: Int): Cell {
        val row = index / 3
        val col = index % 3
        return Cell(row, if (row % 2 == 0) col else 2-col)
    }
    fun point(key: String, sector: Int, sectors: Int, index: Int, inner: Double, gap: Double, rotation: Double): XY {
        val cell = cell(index)
        val pitch = 2*PI/sectors
        val slotAngle=rotation+pitch*(sector+(cell.column-1)/3.0)
        val drift=.42*sin(slotAngle*3 + cell.row*.43)+.23*cos(slotAngle*5-cell.row*.61)
        val radius = inner + gap*(cell.row + drift + .34*jitter(key))
        val shift = .18*sin(cell.row*1.43 + sector*.81)
        val angle = rotation + pitch*(sector + (cell.column-1 + (shift + .32*jitter("a$key"))*inner/radius)/3)
        return polar(radius,angle)
    }
    /** Cross-row and circumferential neighbors. Prerequisite semantics remain with the caller. */
    fun neighbors(sectors: Int, slots: Map<Triple<Int,Int,Int>,String>, link: (String,String)->Unit) {
        for ((address,id) in slots) {
            val (s,r,c) = address
            val side = if (c < 2) Triple(s,r,c+1) else Triple((s+1)%sectors,r,0)
            slots[side]?.let { link(id,it) }
            slots[Triple(s,r+1,c)]?.let { link(id,it) }
            if ((s+r+c)%2==0) slots[Triple(side.first,r+1,side.third)]?.let { link(id,it) }
        }
    }
    /** Append-only angular child sockets. First two children straddle the parent; later slots bisect gaps. */
    fun childOffset(slot:Int):Double {
        require(slot>=0)
        if(slot<2)return if(slot==0)-.25 else .25
        if(slot==2)return 0.0
        var n=slot-3
        var width=4
        while(n>=width){n-=width;width*=2}
        return (n+.5)/width-.5
    }
    /** Place small local shapes in world tiles, visiting each overlapping item once per query. */
    class Tiles<T>(private val items:List<T>, private val bounds:(T)->Box,private val pitch:Float=1400f) {
        data class Box(val l:Float,val t:Float,val r:Float,val b:Float)
        private class Entry<T>(val item:T,val box:Box,val left:Int,val top:Int)
        private val buckets=HashMap<Long,MutableList<Entry<T>>>()
        private fun cell(x:Float)=floor(x/pitch).toInt()
        private fun key(x:Int,y:Int)=(x.toLong() shl 32) xor (y.toLong() and 0xffffffffL)
        init {
            for(item in items){
                val box=bounds(item);val e=Entry(item,box,cell(box.l),cell(box.t))
                for(x in e.left..cell(box.r))for(y in e.top..cell(box.b))buckets.getOrPut(key(x,y)){ArrayList()}.add(e)
            }
        }
        fun visit(l:Float,t:Float,r:Float,b:Float,draw:(T)->Unit){
            val left=cell(l);val top=cell(t)
            for(x in left..cell(r))for(y in top..cell(b)){
                val batch=buckets[key(x,y)]?:continue
                for(e in batch)if(x==maxOf(left,e.left)&&y==maxOf(top,e.top)&&e.box.l<=r&&e.box.r>=l&&e.box.t<=b&&e.box.b>=t)draw(e.item)
            }
        }
    }
    class Index<T>(points: List<T>, private val x:(T)->Float, private val y:(T)->Float, private val pitch:Float) {
        private fun key(a:Int,b:Int)=(a.toLong() shl 32) xor (b.toLong() and 0xffffffffL)
        private fun cell(v:Float)=floor(v/pitch).toInt()
        private val cells=points.groupBy { key(cell(x(it)),cell(y(it))) }
        fun nearest(px:Float,py:Float,r:Float):T? {
            var best:T?=null
            var distance=r*r
            for (a in cell(px-r)..cell(px+r)) for (b in cell(py-r)..cell(py+r))
                for(p in cells[key(a,b)].orEmpty()){
                    val dx=x(p)-px;val dy=y(p)-py;val d=dx*dx+dy*dy
                    if(d<=distance){best=p;distance=d}
                }
            return best
        }
    }
}
