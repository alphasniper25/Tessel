package dev.david.tessel.ui.screens

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.equipment.ArsenalCatalog
import dev.david.tessel.core.equipment.ArsenalFile
import dev.david.tessel.core.equipment.ArsenalInventory
import dev.david.tessel.core.equipment.ArsenalRarity
import dev.david.tessel.core.equipment.ArsenalSlot
import dev.david.tessel.core.stats.RunEntry
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.platform.store.LedgerStore
import java.io.DataOutputStream
import java.io.File

internal class R4AccountFixture(directory: File, garageMaster: Boolean = false) {
    val day = 16L
    val now = day * 86_400_000L + 750_000
    val ledgerFile = File(directory, "ledger.dat")
    val arsenalFile = File(directory, "arsenal.dat")
    val wallet = LedgerStore(ledgerFile)
    val items = buildList {
        repeat(12) { index ->
            val slot = ArsenalSlot.base[index % ArsenalSlot.base.size]
            val rarity = if (index == 1) ArsenalRarity.COMMON else
                ArsenalRarity.entries[(index + index / 6) % ArsenalRarity.entries.size]
            add(ArsenalCatalog.generate(index + 1L, 90 + index.toLong(), slot, rarity))
        }
        if (garageMaster) {
            for (rarity in ArsenalRarity.entries) {
                val id = size + 1L
                add(ArsenalCatalog.generate(id, 90 + id, ArsenalSlot.BODY, rarity))
            }
            for (slot in ArsenalSlot.entries.filter { it.minBodyRarity != null }) {
                for (rarity in ArsenalRarity.entries) {
                    val id = size + 1L
                    add(ArsenalCatalog.generate(id, 90 + id, slot, rarity))
                }
            }
        }
    }
    val store: ArsenalStore

    init {
        wallet.grantTestCurrency(12_450, 340)
        wallet.record(RunEntry(1L, Difficulty.NORMAL, 17, 200, 8_100, 371, 3_260, 3, 1, -1,
            false, 1_014, 901, 13, 0, 0, 12))
        val starting = ArsenalInventory()
        val inventory = starting.copy(
            items = items.associateBy { it.id },
            favorites = setOf(items[0].id, items[4].id) + items.filter {
                it.slot == ArsenalSlot.MUZZLE_EFFECT && it.rarity == ArsenalRarity.RARE
            }.map { it.id },
            presets = listOf(starting.presets[0].copy(slots = items.take(5).associate { it.slot to it.id })) + starting.presets.drop(1),
            nextId = items.size + 1L,
        )
        DataOutputStream(arsenalFile.outputStream().buffered()).use { ArsenalFile.write(it, inventory) }
        store = ArsenalStore(arsenalFile, wallet, { now }, { 0L })
    }
}
