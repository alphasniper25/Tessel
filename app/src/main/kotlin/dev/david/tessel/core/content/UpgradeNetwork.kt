package dev.david.tessel.core.content

import kotlin.math.*

/** Rank chains are independent purchases, not prerequisites. Radial sectors
 * are weighted by their compatible rank counts. All lines are straight.
 * The layout is stable across rolls, locks and purchases. */
data class UpgradeRankNode(val id:Int,val rank:Int,val x:Float,val y:Float)
data class UpgradeLane(val id:Int,val nodes:List<UpgradeRankNode>)
data class UpgradeBranch(val family:CardFamily,val x:Float,val y:Float,
    val labelX:Float,val labelY:Float,val lanes:List<UpgradeLane>)
class UpgradeNetwork(val branches:List<UpgradeBranch>,val width:Float,val height:Float,
    val centerX:Float=0f,val centerY:Float=0f){
    val lanes=branches.flatMap{it.lanes}
    val nodes=lanes.flatMap{it.nodes}
    val ids=lanes.map{it.id}
    companion object{
        const val NODE_RADIUS=11f
        const val STEP=32f
        private const val FIRST_RADIUS=130f
        private const val STRETCH=1.62f
        private const val GAP=.115f
        private val order=listOf(CardFamily.GUN,CardFamily.RAM,CardFamily.ECONOMY,CardFamily.MOBILITY,CardFamily.HEALTH)
        private fun weight(id:Int)=sqrt(Upgrades.runCap(id).toFloat())+1.4f
        private fun px(r:Float,a:Float)=r*cos(a)*STRETCH
        private fun py(r:Float,a:Float)=r*sin(a)
        fun create(frame:TankEvolution,caps:IntArray,offered:Set<Int> = emptySet()):UpgradeNetwork{
            val groups=order.mapNotNull{f->
                val ids=(0 until Upgrades.count).filter{id->
                    Upgrades.of(id).family==f&&Upgrades.offered(id,frame)&&(caps.getOrElse(id){-1}>=0||id in offered)
                }
                if(ids.isEmpty())null else f to ids
            }
            val total=groups.sumOf{g->g.second.sumOf{weight(it).toDouble()}}.toFloat().coerceAtLeast(1f)
            var cursor=-PI.toFloat()*.43f
            val out=mutableListOf<UpgradeBranch>()
            for((family,ids) in groups){
                val groupWeight=ids.sumOf{weight(it).toDouble()}.toFloat()
                val span=(2f*PI.toFloat()-GAP*groups.size)*groupWeight/total
                val start=cursor+GAP*.5f
                val middle=start+span*.5f
                var angle=start
                val lanes=ids.map{id->
                    val cap=Upgrades.runCap(id)
                    val width=span*weight(id)/groupWeight
                    val mid=angle+width*.5f
                    val nodes=mutableListOf<UpgradeRankNode>()
                    // Each rank center has a margin to its own angular boundaries.
                    // This avoids overlap even at narrow specialist sectors.
                    var r=max(FIRST_RADIUS,(NODE_RADIUS+5f)/sin(width*.5f).coerceAtLeast(.02f)+1f)
                    while(nodes.size<cap){
                        val margin=asin(((NODE_RADIUS+5f)/r).coerceIn(0f,.99f))
                        val sep=2f*asin((STEP/(2f*r)).coerceIn(0f,.99f))
                        val count=minOf(cap-nodes.size,4,max(1,floor((width-2f*margin).coerceAtLeast(0f)/sep+1e-4f).toInt()+1))
                        val row=List(count){k->
                            val a=mid+(k-(count-1)*.5f)*sep
                            UpgradeRankNode(id,0,px(r,a),py(r,a))
                        }
                        val last=nodes.lastOrNull()
                        fun distance(n:UpgradeRankNode)=if(last==null)0f else hypot(n.x-last.x,n.y-last.y)
                        val ordered=if(last!=null&&distance(row.last())<distance(row.first()))row.reversed() else row
                        for(n in ordered)nodes+=n.copy(rank=nodes.size+1)
                        r+=STEP
                    }
                    angle+=width
                    UpgradeLane(id,nodes)
                }
                out+=UpgradeBranch(family,px(64f,middle),py(64f,middle),px(93f,middle),py(93f,middle),lanes)
                cursor+=span+GAP
            }
            val all=out.flatMap{it.lanes}.flatMap{it.nodes}
            val minX=min(-90f,all.minOfOrNull{it.x}?:0f)-NODE_RADIUS-20f
            val maxX=max(90f,all.maxOfOrNull{it.x}?:0f)+NODE_RADIUS+20f
            val minY=min(-90f,all.minOfOrNull{it.y}?:0f)-NODE_RADIUS-22f
            val maxY=max(90f,all.maxOfOrNull{it.y}?:0f)+NODE_RADIUS+22f
            return UpgradeNetwork(out,maxX-minX,maxY-minY,(maxX+minX)*.5f,(maxY+minY)*.5f)
        }
    }
}

/** A fit camera centers the actual map bounds rather than wasting canvas
 * area around the hub. Pan is in world units and zoom is uniform. */
data class UpgradeMapCamera(val zoom:Float=1f,val x:Float=0f,val y:Float=0f){
    fun scale(w:Float,h:Float,map:UpgradeNetwork)=min(w/map.width,h/map.height).coerceAtLeast(.001f)*zoom
    fun sx(v:Float,w:Float,h:Float,map:UpgradeNetwork)=w/2f+(v-map.centerX-x)*scale(w,h,map)
    fun sy(v:Float,w:Float,h:Float,map:UpgradeNetwork)=h/2f+(v-map.centerY-y)*scale(w,h,map)
    fun gesture(w:Float,h:Float,map:UpgradeNetwork,cx:Float,cy:Float,dx:Float,dy:Float,factor:Float):UpgradeMapCamera{
        if(w<=0f||h<=0f)return this
        val z=(zoom*factor).coerceIn(1f,9f)
        val old=scale(w,h,map);val next=old*z/zoom
        val wx=x+(cx-w/2f)/old;val wy=y+(cy-h/2f)/old
        val bx=max(0f,map.width/2f-w/(2f*next))+if(z>1f)map.width*.06f else 0f
        val by=max(0f,map.height/2f-h/(2f*next))+if(z>1f)map.height*.06f else 0f
        return UpgradeMapCamera(z,(wx-(cx-w/2f+dx)/next).coerceIn(-bx,bx),(wy-(cy-h/2f+dy)/next).coerceIn(-by,by))
    }
    fun hit(map:UpgradeNetwork,w:Float,h:Float,px:Float,py:Float,minRadius:Float):Int?{
        val reach=max(minRadius,UpgradeNetwork.NODE_RADIUS*scale(w,h,map))
        var best=reach*reach;var id:Int?=null
        for(n in map.nodes){
            val dx=sx(n.x,w,h,map)-px;val dy=sy(n.y,w,h,map)-py
            val d=dx*dx+dy*dy
            if(d<=best){best=d;id=n.id}
        }
        return id
    }
}
