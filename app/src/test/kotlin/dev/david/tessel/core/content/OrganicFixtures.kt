package dev.david.tessel.core.content

import dev.david.tessel.core.stats.Ledger

/** Pay real prerequisites using the fixture wallet. Secret discovery is deliberately left to the caller. */
internal fun Ledger.prepareAncestors(frame:TankEvolution) {
    if(!tankCore) check(buyTankCore())
    val parent=OrganicResearch.parent(frame) ?: return
    if(!ownsTank(parent)){prepareAncestors(parent);check(unlockTank(parent))}
}

internal fun Ledger.earnTankPrestige(frame:TankEvolution){
    val run=java.util.UUID.randomUUID()
    check(campaign.begin(run))
    repeat(4){check(campaign.award(dev.david.tessel.core.stats.StageReceipt(run,it+1,frame,40,0,0),0))}
    check(prestige(frame,level(frame)))
}
