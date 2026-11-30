package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger

/** Pay real prerequisites using the fixture wallet. Secret discovery is deliberately left to the caller. */
internal fun Ledger.prepareAncestors(frame:TankEvolution) {
    if(!tankCore) check(buyTankCore())
    val parent=OrganicResearch.parent(frame) ?: return
    if(!ownsTank(parent)){prepareAncestors(parent);check(unlockTank(parent))}
}
