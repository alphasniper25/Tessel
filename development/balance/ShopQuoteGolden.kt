package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*

/** Report the existing quote and lock behavior for a reproducible late-game offer. */
fun main() {
    val world = World(seed = 34)
    fun shopStage(stage: Int) {
        world.adopt(40, stage, Phase.SHOP, 0, 1, Difficulty.NORMAL, -1, 0f)
        world.shop.open(world)
    }
    shopStage(45)
    world.players.levels[0][Upgrades.RESERVE_DRIVE] = 26
    world.players.coins[0] = 200000
    val item = CardCode.pack(Upgrades.RESERVE_DRIVE, CardRarity.UNCOMMON)
    world.shop.devStock(world, listOf(item))
    val quote = world.shop.price(world, 0, 0)
    println("stage45 $quote")
    check(world.shop.setLocked(world, 0, 0, true))
    shopStage(46)
    check(world.shop.reroll(world, 0))
    check(world.shop.raw(0, 0) == item)
    check(world.shop.price(world, 0, 0) == quote)
    val restored = World(seed = 203)
    restored.restore(Checkpoint.read(world.capture().write())!!, 203) { true }
    check(restored.shop.raw(0, 0) == item && restored.shop.locked(0, 0))
    println("stage46-locked-after-save ${restored.shop.price(restored, 0, 0)}")
    check(restored.shop.setLocked(restored, 0, 0, false))
    println("stage46-unlocked ${restored.shop.price(restored, 0, 0)}")
}
