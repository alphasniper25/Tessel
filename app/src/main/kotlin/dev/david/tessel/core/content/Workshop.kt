package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance.Playtest.Cosmetics
import dev.david.tessel.core.stats.Ledger

enum class FinishSlot(val title:String){TRIM("Paint trim"),SKIN("Livery"),CHARM("Trinket"),TRAIL("Trail"),MUZZLE("Muzzle"),HIT("Impact"),BREAK("Destruction"),DRONE("Shot trail"),PAINT("Hull color")}
data class Finish(val id:Int,val slot:FinishSlot,val variant:Int,val title:String,val pattern:Int=0,val palette:Int=variant,val templateId:Int=id,val alternate:Boolean=false)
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
    private val classicItems=legacy + FinishSlot.entries.take(8).flatMap{slot->
        List(Cosmetics.recipesPerSlotV1){n->
            val palette=(n/3+slot.ordinal)%4
            val shape=n%3
            Finish(FIRST+24+slot.ordinal*12+n,slot,shape,
                "${palettes[palette]} ${motifs[shape]} · ${slot.title}",1+n/3,palette)
        }
    }
    private val hardware=listOf(
        Finish(220,FinishSlot.CHARM,0,"Side pods",palette=1),
        Finish(221,FinishSlot.CHARM,1,"Front plow",palette=2),
        Finish(222,FinishSlot.CHARM,2,"Twin fins",palette=3),
        Finish(223,FinishSlot.TRAIL,0,"Ember afterburn",palette=0),
        Finish(224,FinishSlot.TRAIL,1,"Ion afterburn",palette=1),
        Finish(225,FinishSlot.TRAIL,2,"Tread marks",palette=2),
        Finish(226,FinishSlot.MUZZLE,0,"Solar lance",palette=0),
        Finish(227,FinishSlot.MUZZLE,1,"Ion rings",palette=1),
        Finish(228,FinishSlot.CHARM,1,"Sensor dishes",palette=2),
        Finish(229,FinishSlot.CHARM,2,"Armored skirts",palette=3)
    )
    private val colorNames = listOf("Vermilion","Tangerine","Saffron","Lemon","Chartreuse","Moss","Mint","Jade","Seafoam","Turquoise","Ice","Sky","Cobalt","Indigo","Violet","Orchid","Rose","Berry","Pearl","Graphite")
    val paintColors = intArrayOf(0xE94A41,0xF39747,0xEAB431,0xF2E560,0xB9DA4F,0x739650,0x8BDFAC,0x37BD89,0x79C6AD,0x3CC6CF,0xAEDEF4,0x71B9EB,0x5287DE,0x706CC7,0xA57DEC,0xCE85D6,0xED98BD,0xC95C86,0xDDE0D9,0x75808F).map { it or (255 shl 24) }
    private val collections = listOf(
        FinishSlot.MUZZLE to listOf("Jet","Fork","Shock ring","Needle","Petal"),
        FinishSlot.HIT to listOf("Ripple","Splinters","Halo","Sparks","Crossfire"),
        FinishSlot.CHARM to listOf("Side vents","Fins","Antennae","Stabilizers","Sensor pods"),
        FinishSlot.SKIN to listOf("Darts","Bands","Rivets","Panels","Spokes"),
        FinishSlot.PAINT to emptyList()
    )
    private val editions=listOf("Scout","Vector","Pulse","Nova")
    private val collectionItems = collections.flatMapIndexed { group,(slot,names) ->
        List(20) { n ->
            val title=if(slot==FinishSlot.PAINT) colorNames[n] else "${editions[n/5]} ${names[n%5]}"
            Finish(230+20*group+n,slot,n%5,title,1+n/5,n)
        }
    }
    private val originals=classicItems+hardware+collectionItems
    val items=originals+originals.map { original ->
        original.copy(id=original.id+originals.size,title="Dusk "+original.title,alternate=true)
    }
    private val slotItems=FinishSlot.entries.map { slot -> items.indices.filter { items[it].slot==slot } }
    private val slotCode=IntArray(items.size).also { codes ->
        for(group in slotItems){require(group.size<255);group.forEachIndexed { index,item -> codes[item]=index }}
    }
    fun encodeSlot(index:Int)=if(index<0)255 else slotCode[index]
    fun decodeSlot(slot:Int,code:Int)=if(code==255)-1 else slotItems[slot][code]

    /** Cool violet shadows and warm highlights give each existing swatch a second finish. */
    fun tint(item:Finish,argb:Int):Int{
        if(!item.alternate)return argb
        val r=(argb ushr 16) and 255;val g=(argb ushr 8) and 255;val b=argb and 255
        return (255 shl 24) or (((b*3+r)/6+42) shl 16) or (((r*2+g)/5+19) shl 8) or ((g*2+b)/5+66)
    }
    fun paint(index:Int)=items.getOrNull(index)?.takeIf{it.slot==FinishSlot.PAINT}?.let{tint(it,paintColors[it.palette])}
    fun section(id:Int):String {
        val f=item(id) ?: return GarageCatalog.items[id].slot.name.lowercase().replaceFirstChar{it.uppercase()}
        return if(f.slot==FinishSlot.MUZZLE && f.templateId in 230..249)collections[0].second[f.variant] else f.slot.title
    }
    val ids=DepotCatalog.cosmetics.map{it.id}+items.map{it.id}
    fun item(id:Int)=items.getOrNull(id-FIRST)
    fun window(millis:Long)=millis.coerceAtLeast(0)/(Cosmetics.windowHours*3_600_000L)
    fun quote(id:Int,window:Long?=null):WorkshopQuote?{
        val f=item(id)
        if(f!=null)return if(f.variant==2 || f.templateId in 245..249 || f.templateId in 265..269)WorkshopQuote(id,DepotCurrency.GEMS,Cosmetics.gemPrice,window)
            else WorkshopQuote(id,DepotCurrency.GOLD,Cosmetics.baseGold+f.variant*Cosmetics.variantGold,window)
        return DepotCatalog.cosmetic(id)?.let{WorkshopQuote(id,it.currency,it.price,window)}
    }
    enum class Shelf(val title:String){COLORS("Colors"),BODY("Bodywork"),ATTACHMENTS("Attachments"),EFFECTS("Effects"),MUZZLES("Muzzles")}
    fun shelf(id:Int):Shelf {
        val finish=item(id)
        return when {
            finish?.slot==FinishSlot.PAINT || finish==null && GarageCatalog.items[id].slot==CosmeticSlot.PAINT->Shelf.COLORS
            finish?.slot==FinishSlot.MUZZLE->Shelf.MUZZLES
            finish?.slot==FinishSlot.TRIM->Shelf.BODY
            finish?.slot==FinishSlot.CHARM->Shelf.ATTACHMENTS
            finish==null || finish.slot==FinishSlot.SKIN->Shelf.BODY
            else->Shelf.EFFECTS
        }
    }
    private val colors=ids.filter{ shelf(it)==Shelf.COLORS }.sortedBy{Integer.rotateLeft(it*0x45d9f3b,11)}
    fun colors(window:Long):List<Int>{
        if(window<0)return emptyList()
        val start=(Math.floorMod(window,colors.size.toLong()).toInt()*6)%colors.size
        return List(minOf(6,colors.size)){i->colors[(start+i)%colors.size]}
    }
    fun index(id:Int)=when{ id>=226->59+id-226;id>=220->50+id-220;id in 26..28->56+id-26;id>=FIRST->26+id-FIRST;else->id }
    fun owned(l:Ledger,id:Int)=if(id<FIRST)l.ownsCosmetic(id) else item(id)!=null&&l.campaign.ownsEffect(id-FIRST)
    fun snapshot(l:Ledger)=ids.filter{it<FIRST+24 || it in 220..229}.fold(0L){mask,id->if(owned(l,id))mask or (1L shl index(id)) else mask}
    /** Window-opening ownership is frozen so buying a card leaves an empty place until the next rotation. */
    fun stock(window:Long,owned:Long,recipeOwned:(Int)->Boolean):List<Int>{
        if(window<0)return emptyList()
        val available=ids.filter{if(it in 124..219 || it>=230)!recipeOwned(it-FIRST) else owned and (1L shl index(it))==0L}
        return Shelf.entries.flatMap { category ->
            val group=available.filter { shelf(it)==category }.sortedBy { id ->
                if(id in 26..28 || id>=220) id-1000 else id
            }
            if(group.isEmpty()) emptyList() else {
                val start=(Math.floorMod(window,group.size.toLong())*6 % group.size).toInt()
                List(minOf(6,group.size)) { offset -> group[(start+offset)%group.size] }
            }
        }
    }

    /** One remaining offer in each shelf has a rotating markdown. All quotes use the same inventory snapshot. */
    fun offers(ledger:Ledger,window:Long):List<WorkshopQuote> {
        val available=stock(ledger,window).filterNot { owned(ledger,it) }
        return available.groupBy(::shelf).flatMap { (category,ids) ->
            val sale=ids[Math.floorMod(window + category.ordinal,ids.size.toLong()).toInt()]
            ids.map { id ->
                val base=quote(id,window)!!
                if(id==sale)base.copy(price=(base.price*3/4).coerceAtLeast(1)) else base
            }
        }
    }
    fun stock(ledger:Ledger,window:Long)=stock(window,ledger.campaign.featuredOwned,ledger.campaign::featuredRecipeOwned)
    fun featured(window:Long,owned:Long,recipeOwned:(Int)->Boolean={false}):List<Int>{
        if(window<0)return emptyList()
        val available=ids.filter{if(it in FIRST+24 until 220 || it>=230)!recipeOwned(it-FIRST) else owned and (1L shl index(it))==0L}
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
