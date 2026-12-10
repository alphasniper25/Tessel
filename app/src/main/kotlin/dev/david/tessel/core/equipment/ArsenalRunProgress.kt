package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.CampaignEconomy
import dev.david.tessel.core.content.SkillBonus
import dev.david.tessel.core.content.TankEvolution
import java.nio.ByteBuffer

/** Six repeatable ranks. This order is part of the solo checkpoint format. */
enum class ArsenalRank(val title: String, val amount: Int, val price: Int) {
    DAMAGE("Damage", 3, 210),
    RELOAD("Reload", 3, 195),
    CRIT("Critical chance", 150, 205),
    CRIT_POWER("Critical damage", 6, 185),
    HULL("Maximum HP", 2, 160),
    MOVEMENT("Movement", 2, 160);

    val effect get() = when (this) {
        DAMAGE -> "+$amount% damage"
        RELOAD -> "+$amount% firing and drone replacement rate"
        CRIT -> "+${amount / 100f} percentage points, up to the tank's cap"
        CRIT_POWER -> "+${amount / 100f}× critical multiplier"
        HULL -> "+$amount maximum HP"
        MOVEMENT -> "+$amount% movement speed"
    }

    fun compatible(frame: TankEvolution): Boolean = when (this) {
        RELOAD, CRIT, CRIT_POWER -> !frame.melee
        else -> true
    }

    companion object {
        const val CAP = 8
    }
}

enum class ArsenalPassiveBranch { OFFENSE, FIRING, SURVIVAL, MOBILITY }

/** Stable IDs in a compact, four-branch solo graph. Each branch connects to the free hub. */
enum class ArsenalPassive(
    val title: String,
    val effect: String,
    val bonus: SkillBonus? = null,
    val amount: Int = 0,
) {
    SIGHTLINE("Sightline", "+8% weapon range. Drone command range gains half the bonus.", SkillBonus.RANGE, 8),
    VELOCITY("High velocity", "+10% projectile speed.", amount = 10),
    PENETRATOR("Penetrator", "Projectiles pierce one additional target.", amount = 1),
    RECLAIM("Salvaged rounds", "+1 free refresh per shop.", SkillBonus.FREE_REFRESH, 1),
    SURPLUS("Supply surplus", "8% discount on newly priced offers.", SkillBonus.CARD_DISCOUNT, 8),
    REFIT("Quick refit", "10% discount on paid shop refreshes.", SkillBonus.REROLL_DISCOUNT, 10),
    MEDPACK("Field medkit", "+1 HP restored per purchased heal.", SkillBonus.HEAL_POWER, 1),
    TRIAGE("Triage", "8% discount on shop healing.", SkillBonus.HEAL_DISCOUNT, 8),
    REPAIR("Patch plating", "+8% health recovery rate.", amount = 8),
    PICKUP("Coin magnet", "+10% coin pickup radius.", SkillBonus.PICKUP, 10),
    FORTUNE("Field salvage", "+3 percentage points each to Epic and Legendary initial offer rolls.", SkillBonus.LUCK, 3),
    FOOTWORK("Breakaway", "+8% movement while below full health.", amount = 8);

    val branch get() = ArsenalPassiveBranch.entries[ordinal / 3]
    val depth get() = ordinal % 3
    val previous: ArsenalPassive? get() = if (depth == 0) null else entries[ordinal - 1]
    val stage get() = 1 + depth * 5
    val price get() = CampaignEconomy.skillPrice(270 + depth * 125, stage).coerceAtLeast(1)
}

@ConsistentCopyVisibility
data class ArsenalRunQuote internal constructor(
    val action: Int,
    val title: String,
    val effect: String,
    val price: Int,
    val owned: String,
    val blocked: String?,
    internal val updated: ArsenalRunProgress,
    internal val healthGain: Int = 0,
    val acquired: Boolean = false,
    val rank: Int = 0,
    val cap: Int = 0,
)

data class ArsenalRunShop(
    val ranks: List<ArsenalRunQuote>,
    val equipment: List<ArsenalRunQuote>,
    val passives: List<ArsenalRunQuote>,
    val activeEquipment: List<String>,
    val purchaseCount: Int,
)

/** Optional state for new solo campaigns. Existing campaigns never enter this purchase namespace. */
class ArsenalRunProgress private constructor(
    private val ranks: Int,
    private val equipment: Int,
    private val passives: Int,
) {
    fun rank(skill: ArsenalRank): Int = (ranks ushr (4 * skill.ordinal)) and 15
    fun trained(slot: ArsenalSlot): Boolean = equipment and (1 shl slot.id) != 0
    fun owns(passive: ArsenalPassive): Boolean = passives and (1 shl passive.ordinal) != 0
    val purchaseCount: Int = ArsenalRank.entries.sumOf(::rank) + Integer.bitCount(equipment) + Integer.bitCount(passives)

    fun quotes(loadout: ArsenalLoadout, frame: TankEvolution, stage: Int, coins: Int): ArsenalRunShop = ArsenalRunShop(
        ArsenalRank.entries.map { quoteRank(it, frame, stage, coins) },
        loadout.items.filter { it.archetype.hasTraining }.map { quoteEquipment(it, frame, stage, coins) },
        ArsenalPassive.entries.map { quotePassive(it, stage, coins) },
        loadout.items.filter { it.archetype.hasPassive }.map { item ->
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
    )

    internal fun quote(action: Int, loadout: ArsenalLoadout, frame: TankEvolution, stage: Int, coins: Int): ArsenalRunQuote? {
        if (action !in -(PASSIVE_START + ArsenalPassive.entries.lastIndex)..-1) return null
        val code = -action
        return when {
            code >= PASSIVE_START -> ArsenalPassive.entries.getOrNull(code - PASSIVE_START)?.let { quotePassive(it, stage, coins) }
            code >= EQUIPMENT_START -> loadout.items.firstOrNull { it.slot.id == code - EQUIPMENT_START && it.archetype.hasTraining }
                ?.let { quoteEquipment(it, frame, stage, coins) }
            else -> ArsenalRank.entries.getOrNull((code - 1) / RANK_STRIDE)?.let { quoteRank(it, frame, stage, coins) }
        }?.takeIf { it.action == action }
    }

    private fun quoteRank(skill: ArsenalRank, frame: TankEvolution, stage: Int, coins: Int): ArsenalRunQuote {
        val rank = rank(skill)
        val price = CampaignEconomy.skillPrice(skill.price + rank * 60, stage).coerceAtLeast(1)
        val blocked = when {
            rank >= ArsenalRank.CAP -> "Max rank"
            !skill.compatible(frame) -> "Unavailable on this tank"
            coins < price -> "Need ${price - coins} more coins"
            else -> null
        }
        val next = ArsenalRunProgress(ranks + (1 shl (4 * skill.ordinal)), equipment, passives)
        return ArsenalRunQuote(
            -(1 + skill.ordinal * RANK_STRIDE + rank), skill.title, skill.effect, price,
            "Rank $rank / ${ArsenalRank.CAP}", blocked, next, if (skill == ArsenalRank.HULL) skill.amount else 0,
            rank = rank, cap = ArsenalRank.CAP,
        )
    }

    private fun quoteEquipment(item: ArsenalItem, frame: TankEvolution, stage: Int, coins: Int): ArsenalRunQuote {
        val price = CampaignEconomy.skillPrice(350, stage).coerceAtLeast(1)
        val trained = trained(item.slot)
        val blocked = when {
            trained -> "Trained"
            coins < price -> "Need ${price - coins} more coins"
            else -> null
        }
        val next = ArsenalRunProgress(ranks, equipment or (1 shl item.slot.id), passives)
        return ArsenalRunQuote(
            -(EQUIPMENT_START + item.slot.id), "Tune ${item.title}", trainingEffect(item, frame), price,
            if (trained) "Trained" else item.slot.title, blocked, next, if (item.archetype.stat == ArsenalStat.HULL) 2 else 0, acquired = trained,
            rank = if(trained) 1 else 0, cap = 1,
        )
    }

    private fun quotePassive(passive: ArsenalPassive, stage: Int, coins: Int): ArsenalRunQuote {
        val owned = owns(passive)
        val price = passive.price
        val parent = passive.previous
        val blocked = when {
            owned -> "Owned"
            parent != null && !owns(parent) -> "Requires ${parent.title}"
            stage < passive.stage -> "Unlocks at stage ${passive.stage}"
            coins < price -> "Need ${price - coins} more coins"
            else -> null
        }
        val next = ArsenalRunProgress(ranks, equipment, passives or (1 shl passive.ordinal))
        return ArsenalRunQuote(-(PASSIVE_START + passive.ordinal), passive.title, passive.effect, price,
            if (owned) "Owned" else "", blocked, next, acquired = owned)
    }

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
        private const val RANK_STRIDE = ArsenalRank.CAP + 1
        private const val EQUIPMENT_START = 64
        private const val PASSIVE_START = 80

        internal fun trainingEffect(item: ArsenalItem, frame: TankEvolution): String {
            val effect = item.archetype.stat
            val affinity = item.archetype.affinity
            val main = when (effect) {
                ArsenalStat.HULL -> "+2 maximum HP"
                else -> "+$TRAINING_PERCENT% ${effect.title.lowercase()}"
            }
            val extra = affinity?.let {
                val state = if (it.matches(frame)) "" else " (inactive)"
                " · +$TRAINING_PERCENT% ${it.stat.title.lowercase()} on ${it.title}$state"
            }.orEmpty()
            return main + extra
        }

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
