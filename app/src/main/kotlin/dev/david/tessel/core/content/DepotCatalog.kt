package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Prices are provisional test values. No cash, advertising or external entitlement is granted here. */
enum class DepotCurrency(val label:String){ GOLD("Gold"), GEMS("Gems") }
data class DepotCosmetic(val id:Int,val currency:DepotCurrency,val price:Int)
data class DepotPack(val currency:DepotCurrency,val amount:Int,val samplePrice:String)
data class DailySupply(val gold:Int=0,val gems:Int=0)
object DepotCatalog{
    const val GOLD_AD_LIMIT=3
    const val GEM_AD_LIMIT=1
    const val GOLD_AD_REWARD=100
    const val GEM_AD_REWARD=1
    val cosmetics=GarageCatalog.items.filter{it.cost>0}.map{
        when(it.id){
            24->DepotCosmetic(it.id,DepotCurrency.GEMS,B.Economy.CosmeticGems.indigo)
            25->DepotCosmetic(it.id,DepotCurrency.GEMS,B.Economy.CosmeticGems.rose)
            else->DepotCosmetic(it.id,DepotCurrency.GOLD,it.cost)
        }
    }
    fun cosmetic(id:Int)=cosmetics.firstOrNull{it.id==id}
    val packs=listOf(
        DepotPack(DepotCurrency.GOLD,1000,"€1.99"),
        DepotPack(DepotCurrency.GOLD,3000,"€4.99"),
        DepotPack(DepotCurrency.GOLD,7500,"€9.99"),
        DepotPack(DepotCurrency.GEMS,20,"€1.99"),
        DepotPack(DepotCurrency.GEMS,60,"€4.99"),
        DepotPack(DepotCurrency.GEMS,150,"€9.99")
    )
    fun packs(currency:DepotCurrency)=packs.filter{it.currency==currency}
    val daily=List(7) { day -> B.Economy.Daily[day].let { DailySupply(it.gold, it.gems) } }
}
