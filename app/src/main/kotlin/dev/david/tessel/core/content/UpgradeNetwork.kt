package dev.david.tessel.core.content

import kotlin.math.*

/** Presentation-only graph. Each upgrade is an independent rank path; the
 * category buses are not purchase prerequisites. Geometry depends on the
 * compatible catalog, never on a reroll or the currently purchased prefix. */
data class UpgradeRankNode(val id:Int,val rank:Int,val x:Float,val y:Float)
data class UpgradeLane(val id:Int,val side:Int,val labelX:Float,val labelY:Float,val nodes:List<UpgradeRankNode>)
data class UpgradeBranch(val family:CardFamily,val side:Int,val top:Float,val bottom:Float,val hubY:Float,val lanes:List<UpgradeLane>)
class UpgradeNetwork(val branches:List<UpgradeBranch>,val width:Float,val height:Float){
    val lanes=branches.flatMap{it.lanes}
    val nodes=lanes.flatMap{it.nodes}
    val ids=lanes.map{it.id}
    companion object{
        const val NODE_RADIUS=20f
        const val STEP=58f
        const val PER_ROW=10
        const val FIRST_X=330f
        const val BUS_X=120f
        const val LABEL_X=220f
        private const val GAP=26f
        private const val HEADER=56f
        private fun rows(id:Int)=(Upgrades.runCap(id)+PER_ROW-1)/PER_ROW
        private fun laneHeight(id:Int)=rows(id)*STEP+12f
        private data class Group(val family:CardFamily,val ids:List<Int>){
            val height=HEADER+ids.sumOf{laneHeight(it).toDouble()}.toFloat()+12f
        }
        fun create(frame:TankEvolution,caps:IntArray,offered:Set<Int> = emptySet()):UpgradeNetwork{
            val groups=CardFamily.entries.mapNotNull{f->
                val ids=(0 until Upgrades.count).filter{id->
                    Upgrades.of(id).family==f&&Upgrades.offered(id,frame)&&(caps.getOrElse(id){-1}>=0||id in offered)
                }
                if(ids.isEmpty())null else Group(f,ids)
            }
            // Balance vertical footprints on the two sides, then order
            // categories consistently. The horizontal canvas uses the phone's aspect.
            val left=mutableListOf<Group>();val right=mutableListOf<Group>()
            var lh=0f;var rh=0f
            for(g in groups.sortedWith(compareByDescending<Group>{it.height}.thenBy{it.family.ordinal})){
                if(rh<=lh){right+=g;rh+=g.height+GAP}else{left+=g;lh+=g.height+GAP}
            }
            val out=mutableListOf<UpgradeBranch>()
            fun place(groups:List<Group>,side:Int){
                val total=(groups.sumOf{it.height.toDouble()}.toFloat()+GAP*(groups.size-1).coerceAtLeast(0))
                var top=-total/2f
                for(g in groups.sortedBy{it.family.ordinal}){
                    var y=top+HEADER+NODE_RADIUS
                    val lanes=g.ids.map{id->
                        val cap=Upgrades.runCap(id)
                        val start=y
                        val nodes=(0 until cap).map{k->
                            val row=k/PER_ROW;val column=k%PER_ROW
                            val xx=if(row%2==0)column else PER_ROW-1-column
                            UpgradeRankNode(id,k+1,side*(FIRST_X+STEP*xx),start+STEP*row)
                        }
                        y+=laneHeight(id)
                        UpgradeLane(id,side,side*LABEL_X,start,nodes)
                    }
                    val bottom=top+g.height
                    out+=UpgradeBranch(g.family,side,top,bottom,(top+bottom)/2f,lanes)
                    top=bottom+GAP
                }
            }
            place(left,-1);place(right,1)
            val extentX=(out.flatMap{it.lanes}.flatMap{it.nodes}.maxOfOrNull{abs(it.x)}?:FIRST_X)+NODE_RADIUS+32f
            val extentY=maxOf(100f,out.maxOfOrNull{max(abs(it.top),abs(it.bottom))}?:100f)+24f
            return UpgradeNetwork(out,extentX*2f,extentY*2f)
        }
    }
}

/** World-coordinate camera: resizing or opening the inspector never changes
 * the layout or creates a scroll view. Zoom is uniform on both axes. */
data class UpgradeMapCamera(val zoom:Float=1f,val x:Float=0f,val y:Float=0f){
    fun scale(w:Float,h:Float,map:UpgradeNetwork)=min(w/map.width,h/map.height).coerceAtLeast(.001f)*zoom
    fun sx(v:Float,w:Float,h:Float,map:UpgradeNetwork)=w/2f+(v-x)*scale(w,h,map)
    fun sy(v:Float,w:Float,h:Float,map:UpgradeNetwork)=h/2f+(v-y)*scale(w,h,map)
    fun gesture(w:Float,h:Float,map:UpgradeNetwork,cx:Float,cy:Float,dx:Float,dy:Float,factor:Float):UpgradeMapCamera{
        if(w<=0f||h<=0f)return this
        val z=(zoom*factor).coerceIn(1f,9f)
        val old=scale(w,h,map);val next=old*z/zoom
        val wx=x+(cx-w/2f)/old
        val wy=y+(cy-h/2f)/old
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
