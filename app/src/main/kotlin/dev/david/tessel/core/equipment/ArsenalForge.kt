package dev.david.tessel.core.equipment

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.rng.Rng

enum class ArsenalForgeAction { REROLL, REPAIR, DISMANTLE }

@ConsistentCopyVisibility
data class ArsenalForgeQuote internal constructor(
    val item: ArsenalItem,
    val action: ArsenalForgeAction,
    val gold: Int = 0,
    val gems: Int = 0,
    val goldReward: Int = 0,
    val gemReward: Int = 0,
    val replacementChanceBp: Int = 0,
    val emptySlotFillChanceBp: Int = 0,
    val breakChanceBp: Int = 0,
    val blocked: String? = null,
)

data class ArsenalForgeResult internal constructor(
    val item: ArsenalItem?,
    val changedModifiers: Int = 0,
    val destroyed: Boolean = false,
    val filledModifiers: Int = 0,
)

@ConsistentCopyVisibility
data class ArsenalBulkDismantleQuote internal constructor(
    internal val items: List<ArsenalItem>,
    val gold: Int,
    val gems: Int,
    val rewardsLimited: Boolean,
) {
    val count get() = items.size
}

internal object ArsenalForge {
    private const val FORGE_SEED = 0x54455353464F5247L

    fun quote(
        inventory: ArsenalInventory,
        itemId: Long,
        action: ArsenalForgeAction,
        canEarn: Boolean = true,
    ): ArsenalForgeQuote? {
        val item = inventory.items[itemId] ?: return null
        val tuning = GameBalance.Arsenal.Forge[item.rarity.id]
        val canForge = item.forgeRevision < Long.MAX_VALUE
        val locked = item.modifiers.count { it.locked }
        val emptySlots = item.modifierCapacity - item.modifiers.size
        val notUsable = when {
            item.broken -> "Repair broken equipment first."
            !canForge -> "This item cannot be modified."
            else -> null
        }
        return when (action) {
            ArsenalForgeAction.REROLL -> ArsenalForgeQuote(
                item, action, gold = tuning.rerollGold, gems = locked * tuning.lockGems,
                replacementChanceBp = tuning.replaceBp,
                emptySlotFillChanceBp = if (emptySlots > 0) tuning.fillBp else 0,
                breakChanceBp = if (item.condition == ArsenalCondition.CRACKED) tuning.crackBp else 0,
                blocked = notUsable ?: if (locked == item.modifiers.size && emptySlots == 0) {
                    "Unlock at least one modifier."
                } else null,
            )
            ArsenalForgeAction.REPAIR -> ArsenalForgeQuote(
                item, action, gems = tuning.repairGems,
                blocked = when {
                    !canForge -> "This item cannot be repaired."
                    item.condition == ArsenalCondition.HEALTHY -> "Repair is available when equipment cracks."
                    else -> null
                },
            )
            ArsenalForgeAction.DISMANTLE -> ArsenalForgeQuote(
                item, action,
                goldReward = tuning.dismantleGold,
                gemReward = tuning.dismantleGems,
                blocked = when {
                    inventory.isProtected(item.id) -> "Remove this item from favorites and every saved preset first."
                    !canEarn -> "Turn off the test wallet to collect dismantling rewards."
                    else -> null
                },
            )
        }
    }

    fun bulkDismantleQuote(
        inventory: ArsenalInventory,
        canEarn: Boolean,
        goldRoom: Int = Int.MAX_VALUE,
        gemRoom: Int = Int.MAX_VALUE,
    ): ArsenalBulkDismantleQuote {
        val protected = inventory.favorites + inventory.presets.flatMap { it.slots.values }
        val eligible = inventory.items.values.filter { it.id !in protected }
        var gold = 0L
        var gems = 0L
        for (item in eligible) {
            val tuning = GameBalance.Arsenal.Forge[item.rarity.id]
            gold += tuning.dismantleGold
            gems += tuning.dismantleGems
        }
        val paidGold = if (canEarn) minOf(gold, goldRoom.toLong()).toInt() else 0
        val paidGems = if (canEarn) minOf(gems, gemRoom.toLong()).toInt() else 0
        return ArsenalBulkDismantleQuote(eligible, paidGold, paidGems, gold > paidGold || gems > paidGems)
    }

    fun setLocked(item: ArsenalItem, index: Int, locked: Boolean): ArsenalItem? {
        if (item.broken || item.forgeRevision == Long.MAX_VALUE) return null
        val modifier = item.modifiers.getOrNull(index) ?: return null
        if (locked == modifier.locked) return item
        val modifiers = item.modifiers.toMutableList()
        modifiers[index] = modifier.copy(locked = locked)
        return item.copy(modifiers = modifiers.toList(), forgeRevision = item.forgeRevision + 1)
    }

    fun unlockAll(item: ArsenalItem): ArsenalItem? {
        if (item.broken || item.forgeRevision == Long.MAX_VALUE) return null
        if (item.modifiers.none { it.locked }) return item
        return item.copy(modifiers = item.modifiers.map { if (it.locked) it.copy(locked = false) else it },
            forgeRevision = item.forgeRevision + 1)
    }

    fun commit(quote: ArsenalForgeQuote, rng: Rng = rngFor(quote)): ArsenalForgeResult? {
        if (quote.blocked != null) return null
        val item = quote.item
        if (quote.action == ArsenalForgeAction.DISMANTLE) return ArsenalForgeResult(null)
        val edited = item.copy(forgeRevision = item.forgeRevision + 1)
        return when (quote.action) {
            ArsenalForgeAction.REROLL -> {
                if (quote.breakChanceBp > 0 && rng.int(1, 10000) <= quote.breakChanceBp) {
                    ArsenalForgeResult(null, destroyed = true)
                } else {
                    val replacements = item.modifiers.map { modifier ->
                        if (!modifier.locked && rng.int(1, 10000) <= quote.replacementChanceBp) {
                            requireNotNull(ArsenalCatalog.rollModifier(item.slot, item.rarity, rng))
                        } else modifier
                    }
                    val changed = item.modifiers.indices.count { replacements[it] != item.modifiers[it] }
                    val filled = buildList {
                        repeat(item.modifierCapacity - replacements.size) {
                            if (rng.int(1, 10000) <= quote.emptySlotFillChanceBp) {
                                add(requireNotNull(ArsenalCatalog.rollModifier(item.slot, item.rarity, rng)))
                            }
                        }
                    }
                    ArsenalForgeResult(
                        edited.copy(modifiers = replacements + filled, durability = (item.durability - 1).coerceAtLeast(0)),
                        changedModifiers = changed + filled.size,
                        filledModifiers = filled.size,
                    )
                }
            }
            ArsenalForgeAction.REPAIR -> ArsenalForgeResult(
                edited.copy(broken = false, durability = item.rarity.forgeDurability),
            )
            ArsenalForgeAction.DISMANTLE -> error("Dismantling returns no item")
        }
    }

    private fun rngFor(quote: ArsenalForgeQuote): Rng {
        val item = quote.item
        val identity = item.id xor (item.archetype.id.toLong() shl 40) xor (item.rarity.id.toLong() shl 48)
        val turn = Rng(FORGE_SEED xor item.forgeRevision).nextLong()
        return Rng(identity xor turn xor quote.action.ordinal.toLong())
    }
}
