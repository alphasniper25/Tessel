package dev.david.tessel.core.sim

import dev.david.tessel.core.content.CampaignEconomy
import dev.david.tessel.core.content.Upgrades
import org.junit.Assert.assertEquals
import org.junit.Test

class BalanceLimitsTest {
    @Test fun aLargeWalletOrRerollCountCannotWrapNegative() {
        assertEquals(Int.MAX_VALUE, CampaignEconomy.addCoins(Int.MAX_VALUE - 2, 5))
        assertEquals(Int.MAX_VALUE, Upgrades.rerollPrice(50, Int.MAX_VALUE))
        assertEquals(12, CampaignEconomy.addCoins(7, 5))
    }
}
