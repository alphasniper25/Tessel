package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger

/** This probe runs only in the temporary recompiled, deliberately edited configuration. */
fun main() {
    check(STAGE_TICKS == 27 * TICK_HZ)
    val player = PlayerState().apply { reset(1) }
    check(player.damage(0) == Balance.BULLET_DAMAGE * 2f)
    check(Techniques.of(TankEvolution.BASIC).recovery(1) == 47)
    check(GeneralProgress.goldPrice(0) == 122)
    check(TankMastery.purchase(TankMastery.roots(TankEvolution.BASIC).first())!!.price == 7)
    check(Upgrades.price(Upgrades.DAMAGE, 0, 1) == 19)
    check(Bestiary.of(Bestiary.DOT).hp == 9f)
    val ledger = Ledger()
    check(ledger.claimDaily(1) && ledger.gold == 303)
    ledger.grantTestCurrency(0, 8)
    val before = ledger.gems
    check(ledger.buyTankCore() && before - ledger.gems == 7)
    check(OrganicResearch.prestigeCounts(1) == 1 && OrganicResearch.prestigeCounts(3) == 3)
    check(dev.david.tessel.core.stats.CampaignBook.level(166)==9)
    check(Workshop.quote(100)!!.price==122)
    ledger.grantTestCurrency(0,100)
    check(ledger.checkoutTank(TankEvolution.BASIC))
    val quote=ledger.tankLevelQuote(TankEvolution.BASIC)!!
    check(quote.gems==3*dev.david.tessel.core.stats.CampaignBook.levels[1])
    val balance=ledger.gems
    check(ledger.buyTankLevel(quote) && ledger.gems==balance-quote.gems)
    check(CampaignScaling.incomingHit(50,Difficulty.IMPOSSIBLE,80,100) == 30)
    check(Techniques.of(TankEvolution.PRISM,3).duration(1) == 7)
    check(RunLayers.rankPrice(0,1) == 17 && Techniques.unlockGems[1] == 11)
    println("Seventeen edited JSON fields reached production gameplay and purchase callers.")
}
