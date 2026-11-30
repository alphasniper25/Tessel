package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.net.*
import dev.david.tessel.core.stats.Ledger
import java.security.MessageDigest

/** Compare actual encoded bytes from the baseline and candidate using identical inputs. */
fun main() {
    fun fingerprint(label: String, bytes: ByteArray) {
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        println("$label ${bytes.size} $hash")
    }
    // Captured from the original v6 fixture. The v7 ledger deliberately adds bounded account-only data.
    val saved = java.util.Base64.getDecoder().decode("VEwGAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAIAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAOwEAAAAAAAAAAAAAAAAAACfAAAAAwACMToCODoHODp0ZWNoMZMQAAABEQAAAAAAAAABAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA==")
    val migrated = Ledger.read(saved)!!
    check(migrated.tankCore && migrated.ownsTank(TankEvolution.BASIC))
    check(migrated.expansionProfile.techniqueRank(TankEvolution.BASIC) == 1)
    check(migrated.ownsCosmetic(1) && migrated.lastDailyDay == 17L)
    val encoded = migrated.write()
    check(Ledger.read(encoded)!!.write().contentEquals(encoded))
    fingerprint("ledger", saved)
    val w = World(seed = 832)
    w.reset(players = 2, seed = 832, difficulty = Difficulty.HARD)
    w.spawning = false
    val input = Array(MAX_PLAYERS) { PlayerInput() }
    repeat(STAGE_TICKS + Balance.CLEAR_SECONDS * TICK_HZ + 1) { w.step(input) }
    check(w.phase == Phase.SHOP)
    w.players.coins[0] = 10000
    check(w.shop.setLocked(w, 0, 0, true))
    val quote = w.shop.price(w, 0, 0)
    val checkpoint = w.capture().write()
    val loaded = Checkpoint.read(checkpoint)!!
    check(loaded.locked[0][0] && loaded.quotes[0][0] == quote)
    fingerprint("checkpoint", checkpoint)
    val buffer = Wire.buffer(MAX_MESSAGE * 2)
    Protocol.writeSnapshot(buffer, w, false, false, 0, Events(), Events(), Events(), 0, Echo())
    val bytes = Wire.finish(buffer)
    val snapshot = Snapshot()
    Protocol.readSnapshot(Wire.open(bytes), snapshot)
    check(snapshot.shopPrice[0] == quote)
    fingerprint("wire36", bytes)
}
