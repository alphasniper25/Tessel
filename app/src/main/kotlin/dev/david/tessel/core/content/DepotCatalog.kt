package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Prices are provisional test values. No cash, advertising or external entitlement is granted here. */
enum class DepotCurrency(val label:String){ GOLD("Gold"), GEMS("Gems") }
data class DepotCosmetic(val id:Int,val currency:DepotCurrency,val price:Int)
data class DepotPack(val currency:DepotCurrency,val amount:Int,val samplePrice:String){
    val productId get()="tessel_${if(currency==DepotCurrency.GOLD)"coins" else "gems"}_$amount"
}
data class DailySupply(val gold:Int=0,val gems:Int=0)
object DepotCatalog{
    const val GOLD_AD_LIMIT=3
    const val GEM_AD_LIMIT=1
    const val GOLD_AD_REWARD=100
    const val GEM_AD_REWARD=1
    val cosmetics=GarageCatalog.items.filter{it.cost>0}.map{
        when(it.id){
            26->DepotCosmetic(it.id,DepotCurrency.GEMS,12)
            27->DepotCosmetic(it.id,DepotCurrency.GEMS,16)
            28->DepotCosmetic(it.id,DepotCurrency.GEMS,18)
            24->DepotCosmetic(it.id,DepotCurrency.GEMS,B.Economy.CosmeticGems.indigo)
            25->DepotCosmetic(it.id,DepotCurrency.GEMS,B.Economy.CosmeticGems.rose)
            else->DepotCosmetic(it.id,DepotCurrency.GOLD,it.cost)
        }
    }
    fun cosmetic(id:Int)=cosmetics.firstOrNull{it.id==id}
    val packs=listOf(
        DepotPack(DepotCurrency.GOLD,500,"€0.99"),
        DepotPack(DepotCurrency.GOLD,2750,"€4.99"),
        DepotPack(DepotCurrency.GOLD,5750,"€9.99"),
        DepotPack(DepotCurrency.GOLD,9600,"€15.99"),
        DepotPack(DepotCurrency.GOLD,19000,"€29.99"),
        DepotPack(DepotCurrency.GOLD,34000,"€49.99"),
        DepotPack(DepotCurrency.GEMS,8,"€0.99"),
        DepotPack(DepotCurrency.GEMS,45,"€4.99"),
        DepotPack(DepotCurrency.GEMS,96,"€9.99"),
        DepotPack(DepotCurrency.GEMS,160,"€15.99"),
        DepotPack(DepotCurrency.GEMS,320,"€29.99"),
        DepotPack(DepotCurrency.GEMS,575,"€49.99")
    )
    fun packs(currency:DepotCurrency)=packs.filter{it.currency==currency}
    val daily=List(7) { day -> B.Economy.Daily[day].let { DailySupply(it.gold, it.gems) } }
}
