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
    fun shopAdReward(gems:Boolean, completed:Int):Int {
        val step = completed.coerceIn(0, B.Playtest.Cosmetics.shopAdDailyLimit-1)
        return if (gems) 1 + step/2 else B.Playtest.Cosmetics.shopAdGold + step*10
    }
    val legacyProducts = setOf("tessel_coins_500","tessel_coins_2750","tessel_coins_5750","tessel_coins_9600",
        "tessel_coins_19000","tessel_coins_34000","tessel_gems_8","tessel_gems_45","tessel_gems_96",
        "tessel_gems_160","tessel_gems_320","tessel_gems_575")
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
        DepotPack(DepotCurrency.GOLD,50,"€1.00"),
        DepotPack(DepotCurrency.GOLD,275,"€4.99"),
        DepotPack(DepotCurrency.GOLD,575,"€9.99"),
        DepotPack(DepotCurrency.GOLD,960,"€15.99"),
        DepotPack(DepotCurrency.GOLD,1900,"€29.99"),
        DepotPack(DepotCurrency.GOLD,3400,"€49.99"),
        DepotPack(DepotCurrency.GEMS,2,"€1.00"),
        DepotPack(DepotCurrency.GEMS,12,"€4.99"),
        DepotPack(DepotCurrency.GEMS,25,"€9.99"),
        DepotPack(DepotCurrency.GEMS,42,"€15.99"),
        DepotPack(DepotCurrency.GEMS,82,"€29.99"),
        DepotPack(DepotCurrency.GEMS,150,"€49.99")
    )
    fun packs(currency:DepotCurrency)=packs.filter{it.currency==currency}
    val daily=List(7) { day -> B.Economy.Daily[day].let { DailySupply(it.gold, it.gems) } }
}
