package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics
import dev.david.tessel.core.stats.Ledger

enum class FinishSlot(val title:String){TRIM("Paint trim"),SKIN("Livery"),CHARM("Trinket"),TRAIL("Trail"),MUZZLE("Muzzle"),HIT("Impact"),BREAK("Destruction"),DRONE("Drone launch")}
data class Finish(val id:Int,val slot:FinishSlot,val variant:Int,val title:String,val pattern:Int=0,val palette:Int=variant)
data class WorkshopQuote(val id:Int,val currency:DepotCurrency,val price:Int,val window:Long?=null)
object Workshop{
    const val FIRST=100
    private val legacy=listOf(
        "Amber edging","Ice piping","Verdigris rivets","Split chevron","Lunar bands","Circuit trace",
        "Compass pin","Twin pennants","Orbit charm","Ion wake","Ember stitches","Glacier track",
        "Crown flash","Forked spark","Petal flare","Prism fracture","Ripple arc","Stitch marks",
        "Split facets","Orbit fragments","Three-point bloom","Vector launch","Wake rings","Diamond lift"
    ).mapIndexed{i,name->Finish(FIRST+i,FinishSlot.entries[i/3],i%3,name)}
    // Descriptor order, geometry and palette for version one are immutable across releases.
    private val palettes=listOf("Copper","Glacier","Jade","Lilac")
    private val motifs=listOf("Arc","Chevron","Crown")
    val items=legacy + FinishSlot.entries.flatMap{slot->
        List(Cosmetics.recipesPerSlotV1){n->
            val palette=(n/3+slot.ordinal)%4
            val shape=n%3
            Finish(FIRST+24+slot.ordinal*12+n,slot,shape,
                "${palettes[palette]} ${motifs[shape]} · ${slot.title}",1+n/3,palette)
        }
    }
    val ids=DepotCatalog.cosmetics.map{it.id}+items.map{it.id}
    fun item(id:Int)=items.getOrNull(id-FIRST)
    fun window(millis:Long)=millis.coerceAtLeast(0)/(Cosmetics.windowHours*3_600_000L)
    fun quote(id:Int,window:Long?=null):WorkshopQuote?{
        val f=item(id)
        if(f!=null)return if(f.variant==2)WorkshopQuote(id,DepotCurrency.GEMS,Cosmetics.gemPrice,window)
            else WorkshopQuote(id,DepotCurrency.GOLD,Cosmetics.baseGold+f.variant*Cosmetics.variantGold,window)
        return DepotCatalog.cosmetic(id)?.let{WorkshopQuote(id,it.currency,it.price,window)}
    }
    fun index(id:Int)=if(id>=FIRST)26+id-FIRST else id
    fun owned(l:Ledger,id:Int)=if(id<FIRST)l.ownsCosmetic(id) else item(id)!=null&&l.campaign.ownsEffect(id-FIRST)
    fun snapshot(l:Ledger)=ids.filter{it<FIRST+24}.fold(0L){mask,id->if(owned(l,id))mask or (1L shl index(id)) else mask}
    fun featured(window:Long,owned:Long,recipeOwned:(Int)->Boolean={false}):List<Int>{
        if(window<0)return emptyList()
        val available=ids.filter{if(it>=FIRST+24)!recipeOwned(it-FIRST) else owned and (1L shl index(it))==0L}
        if(available.isEmpty())return emptyList()
        val groups=available.groupBy{item(it)?.slot?.ordinal?.plus(4)?:GarageCatalog.items[it].slot.ordinal}.toSortedMap().values.toList()
        val out=ArrayList<Int>()
        for(round in 0 until available.size){
            val g=groups[Math.floorMod(window+round,groups.size.toLong()).toInt()]
            val salt=java.lang.Integer.rotateLeft((g.first()+1)*0x45d9f3b,11)
            val slot=Math.floorMod(window*7+Cosmetics.catalogSeed+round/groups.size+salt,g.size.toLong()).toInt()
            val id=g[slot]
            if(id !in out)out+=id
            if(out.size==Cosmetics.featuredSlots)break
        }
        return (out+available.filter{it !in out}).take(Cosmetics.featuredSlots)
    }
}
