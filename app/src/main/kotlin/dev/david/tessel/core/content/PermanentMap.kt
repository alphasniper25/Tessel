package dev.david.tessel.core.content

import kotlin.math.*

data class PermanentPoint(val id:String,val x:Float,val y:Float,val core:SkillNode?=null,val expansion:ExpansionNode?=null,val technique:TechniquePurchase?=null){
    val sector:Int get()=expansion?.sector?:technique?.sector?:-1
    val title:String get()=core?.name?:expansion?.name?:technique?.title?:""
}
data class PermanentLink(val a:String,val b:String)
class PermanentMap(val points:List<PermanentPoint>,val links:List<PermanentLink>){
    val byId=points.associateBy{it.id}
    val minX=points.minOf{it.x}-130f
    val maxX=points.maxOf{it.x}+130f
    val minY=points.minOf{it.y}-130f
    val maxY=points.maxOf{it.y}+130f
    companion object{
        const val GEM_X=2700f
        fun gold(id:Int)="gold:$id"
        /** Purchase order is persisted in the existing ledger field. Reserve
         * every static position first; append new children without moving old
         * nodes, with a spatial index to avoid O(n²) collision tests. */
        fun create(owned:Set<String>):PermanentMap{
            val all=linkedMapOf<String,PermanentPoint>()
            val grid=HashMap<Long,MutableList<PermanentPoint>>()
            fun cell(v:Float)=floor(v/100f).toInt()
            fun key(x:Int,y:Int)=(x.toLong() shl 32) xor (y.toLong() and 0xffffffffL)
            fun insert(p:PermanentPoint){all[p.id]=p;grid.getOrPut(key(cell(p.x),cell(p.y))){ArrayList()}.add(p)}
            fun vacant(x:Float,y:Float):Boolean{
                val gx=cell(x);val gy=cell(y)
                for(i in gx-1..gx+1)for(j in gy-1..gy+1)
                    if(grid[key(i,j)]?.any{hypot(it.x-x,it.y-y)<92f}==true)return false
                return true
            }
            val links=ArrayList<PermanentLink>()
            for(n in SkillGraph.nodes)insert(PermanentPoint(gold(n.id),n.x,n.y,core=n))
            SkillGraph.edges.forEach{links+=PermanentLink(gold(it.a),gold(it.b))}
            SkillSector.entries.forEach{links+=PermanentLink(gold(it.ordinal*9+8),PassiveExpansion.root(0))}
            val roots=ExpansionMap.overview()
            for(p in roots.points){val n=PassiveExpansion.node(p.id)!!;insert(PermanentPoint(p.id,GEM_X+p.x*3.2f,p.y*3.2f,expansion=n))}
            roots.edges.forEach{links+=PermanentLink(it.a,it.b)}
            fun place(parent:PermanentPoint,id:String,index:Int,count:Int,exp:ExpansionNode?=null,tech:TechniquePurchase?=null):PermanentPoint{
                val angle=if(parent.id==PassiveExpansion.root(0))0f else atan2(parent.y,parent.x-GEM_X)
                val mid=angle+(index-(count-1)*.5f)*.49f
                var ring=0
                while(true){
                    val radius=145f+ring*42f
                    for(k in 0..24){
                        val a=mid+(if(k%2==0)1 else -1)*((k+1)/2)*.24f
                        val x=parent.x+cos(a)*radius;val y=parent.y+sin(a)*radius
                        if(vacant(x,y))return PermanentPoint(id,x,y,expansion=exp,technique=tech).also(::insert)
                    }
                    ring++
                }
            }
            val techniqueIds=buildList{
                for(f in TankEvolution.entries)for(rank in 1..Techniques.MAX_RANK)add(Techniques.rankId(f,rank))
                add(Techniques.modeId(1));add(Techniques.modeId(2))
            }
            for(id in techniqueIds){
                val n=Techniques.purchase(id)!!;val p=all[n.parent]!!
                val index=if(id.endsWith("guard"))1 else 0
                place(p,id,index,if(n.sector==Techniques.droneSector)2 else 1,tech=n)
            }
            val visible=linkedSetOf<String>()
            visible.addAll(SkillGraph.nodes.map{gold(it.id)})
            visible.addAll(roots.points.map{it.id})
            // Old v4 saves are sorted, new saves append purchases. Either order
            // has parents before their descendants. Roots are already reserved.
            for(id in owned){
                val parent=all[id]?:continue
                val children=PassiveExpansion.children(id)
                for((i,n) in children.withIndex()){
                    if(n.id !in all)place(parent,n.id,i,children.size,exp=n)
                    visible+=n.id;links+=PermanentLink(id,n.id)
                }
            }
            for(id in techniqueIds){
                val n=Techniques.purchase(id)!!
                if(id in owned||n.parent in owned){visible+=id;links+=PermanentLink(n.parent,id)}
            }
            return PermanentMap(all.values.filter{it.id in visible},links.filter{it.a in visible&&it.b in visible})
        }
    }
}
