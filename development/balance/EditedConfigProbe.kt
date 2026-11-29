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
    println("Eight edited JSON fields reached production gameplay and purchase callers.")
}
