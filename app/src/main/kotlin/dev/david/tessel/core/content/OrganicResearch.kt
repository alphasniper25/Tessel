package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Stable catalog IDs are independent of UI layout and language. */
internal object OrganicResearch {
    const val CORE = "tank-research-core-v1"
    val starters = listOf(TankEvolution.BASIC, TankEvolution.TWIN, TankEvolution.MACHINE, TankEvolution.SNIPER, TankEvolution.RAMMER)
    fun parent(frame: TankEvolution) = if (frame in starters) null else TankEvolution.fromId(frame.parent)
    fun root(frame: TankEvolution) = PassiveExpansion.root(PassiveExpansion.frameId(frame))
    data class Bridge(val index: Int, val a: TankEvolution, val b: TankEvolution, val effect: ExpansionEffect,
                      val title: String, val gems: Int, val counts: Int) {
        val id = "bridge-v1:${a.name}:${b.name}:${effect.name}"
        fun applies(frame: TankEvolution) = frame == a || frame == b
    }
    val bridges = B.Organic.Bridges.all.mapIndexed { index, row ->
        Bridge(index, TankEvolution.valueOf(row.first), TankEvolution.valueOf(row.second),
            ExpansionEffect.valueOf(row.effect), row.title, row.gems, row.counts)
    }
    fun prestigeCounts(level: Int) = if (level <= 0) 0 else
        minOf(B.Organic.prestigeCountCap, B.Organic.firstPrestigeCounts + (level - 1) * B.Organic.nextPrestigeCounts)
}
