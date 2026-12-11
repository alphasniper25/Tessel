package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.SkillBonus
import dev.david.tessel.core.content.TankEvolution
import java.nio.ByteBuffer

/** IDs from solo checkpoints written before the campaign upgrade tree was restored. */
enum class ArsenalRank(val amount: Int) {
    DAMAGE(3), RELOAD(3), CRIT(150), CRIT_POWER(6), HULL(2), MOVEMENT(2);

    companion object {
        const val CAP = 8
    }
}

enum class ArsenalPassive(val bonus: SkillBonus? = null, val amount: Int = 0) {
    SIGHTLINE(SkillBonus.RANGE, 8),
    VELOCITY(amount = 10),
    PENETRATOR(amount = 1),
    RECLAIM(SkillBonus.FREE_REFRESH, 1),
    SURPLUS(SkillBonus.CARD_DISCOUNT, 8),
    REFIT(SkillBonus.REROLL_DISCOUNT, 10),
    MEDPACK(SkillBonus.HEAL_POWER, 1),
    TRIAGE(SkillBonus.HEAL_DISCOUNT, 8),
    REPAIR(amount = 8),
    PICKUP(SkillBonus.PICKUP, 10),
    FORTUNE(SkillBonus.LUCK, 3),
    FOOTWORK(amount = 8);

    val previous: ArsenalPassive? get() = if (ordinal % 3 == 0) null else entries[ordinal - 1]
}

data class ArsenalRunSummary(
    val activeEquipment: List<String>,
    val purchaseCount: Int,
    val activePassives: List<String> = emptyList(),
)

/** Completed legacy purchases retain their original effects. New campaigns keep this payload empty. */
class ArsenalRunProgress private constructor(
    private val ranks: Int,
    private val equipment: Int,
    private val passives: Int,
) {
    fun rank(skill: ArsenalRank): Int = (ranks ushr (4 * skill.ordinal)) and 15
    fun trained(slot: ArsenalSlot): Boolean = equipment and (1 shl slot.id) != 0
    fun owns(passive: ArsenalPassive): Boolean = passives and (1 shl passive.ordinal) != 0
    val purchaseCount: Int = ArsenalRank.entries.sumOf(::rank) + Integer.bitCount(equipment) + Integer.bitCount(passives)

    fun summary(loadout: ArsenalLoadout, frame: TankEvolution): ArsenalRunSummary = ArsenalRunSummary(
        loadout.items.filter { it.modifiers.isNotEmpty() || it.archetype.hasPassive }.map { item ->
            if (item.archetype.isVisualEffect) {
                val bonuses = item.combinedModifiers().filter { it.condition?.matches(frame) != false }
                return@map (listOf(item.title) + bonuses.map { it.label() }).joinToString(" � ")
            }
            val affinity = item.archetype.affinity
            val note = when {
                affinity == null -> ""
                affinity.matches(frame) -> " · +${item.percent}% ${affinity.stat.title.lowercase()}"
                else -> " · ${affinity.title} bonus inactive"
            }
            val training = if (trained(item.slot)) " · Trained" else ""
            "${item.title} · +${item.percent}% ${item.archetype.stat.title.lowercase()}$note$training"
        },
        purchaseCount,
        ArsenalPassive.entries.filter(::owns).map { it.name.lowercase().replaceFirstChar(Char::uppercaseChar) },
    )

    internal fun fillBonuses(out: IntArray) {
        out.fill(0)
        for (node in ArsenalPassive.entries) {
            val bonus = node.bonus
            if (bonus != null && owns(node)) out[bonus.ordinal] += node.amount
        }
    }

    internal fun percent(loadout: ArsenalLoadout, stat: ArsenalStat, frame: TankEvolution): Int {
        val training = loadout.items.sumOf { item ->
            if (!item.archetype.hasTraining || !trained(item.slot)) 0 else {
                val affinity = item.archetype.affinity
                val base = if (item.archetype.stat == stat && stat != ArsenalStat.HULL) TRAINING_PERCENT else 0
                base + if (affinity != null && affinity.stat == stat && affinity.matches(frame)) TRAINING_PERCENT else 0
            }
        }
        val base = when (stat) {
            ArsenalStat.DAMAGE -> ArsenalRank.DAMAGE.amount * rank(ArsenalRank.DAMAGE)
            ArsenalStat.RELOAD -> ArsenalRank.RELOAD.amount * rank(ArsenalRank.RELOAD)
            ArsenalStat.MOVEMENT -> ArsenalRank.MOVEMENT.amount * rank(ArsenalRank.MOVEMENT)
            ArsenalStat.RECOVERY -> if (owns(ArsenalPassive.REPAIR)) ArsenalPassive.REPAIR.amount else 0
            else -> 0
        }
        return training + base
    }

    internal fun write(buffer: ByteBuffer, expanded: Boolean = false) {
        buffer.putInt(ranks)
        if (expanded) buffer.putShort(equipment.toShort()) else {
            require(equipment ushr Byte.SIZE_BITS == 0)
            buffer.put(equipment.toByte())
        }
        buffer.putShort(passives.toShort())
    }

    companion object {
        val EMPTY = ArsenalRunProgress(0, 0, 0)
        const val BYTES = 7
        const val EXPANDED_BYTES = 8
        private const val TRAINING_PERCENT = 4

        internal fun read(buffer: ByteBuffer, loadout: ArsenalLoadout, expanded: Boolean = false): ArsenalRunProgress {
            val ranks = buffer.int
            val equipment = if (expanded) buffer.short.toInt() and 0xffff else buffer.get().toInt() and 0xff
            val passives = buffer.short.toInt()
            val progress = ArsenalRunProgress(ranks, equipment, passives)
            require(ranks ushr (4 * ArsenalRank.entries.size) == 0 && ArsenalRank.entries.all { progress.rank(it) <= ArsenalRank.CAP })
            val allowed = loadout.items.filter { it.archetype.hasTraining }.fold(0) { slots, item -> slots or (1 shl item.slot.id) }
            require(equipment and allowed.inv() == 0 && passives ushr ArsenalPassive.entries.size == 0)
            require(ArsenalPassive.entries.all { !progress.owns(it) || it.previous?.let(progress::owns) != false })
            return progress
        }
    }
}
