package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** The seven existing Gem gates open temporary ranks. Stored separately from account ranks. */
data class RunLayers(val gates: Int = 0, val ranks: Long = 0, val extraRanks: Int = 0) {
    fun layers(track: GeneralTrack) = (gates ushr (3 * track.ordinal)) and 7
    fun limit(track: GeneralTrack) = if (layers(track) == B.Organic.generalCycleLayers) FINAL_RANK else layers(track) * GeneralProgress.PER_LAYER
    fun rank(track: GeneralTrack) = (((ranks ushr (6 * track.ordinal)) and 63) or (((ranks ushr (42 + track.ordinal)) and 1) shl 6)).toInt()
    fun price(track: GeneralTrack, stage: Int) = rankPrice(rank(track), stage)
    fun sideRank(branch: Int): Int = if (branch < 2)
        ((ranks ushr (49 + branch * 7)) and 127).toInt()
    else (extraRanks ushr (7 * (branch - 2))) and 127
    fun sideLimit(branch: Int) = limit(sideParents[branch])
    fun nextSide(branch: Int): RunLayers {
        val n = sideRank(branch) + 1
        require(n <= sideLimit(branch))
        if (branch >= 2) {
            val shift = (branch - 2) * 7
            return copy(extraRanks = (extraRanks and (127 shl shift).inv()) or (n shl shift))
        }
        val shift = 49 + branch * 7
        return copy(ranks = (ranks and (127L shl shift).inv()) or (n.toLong() shl shift))
    }
    fun next(track: GeneralTrack): RunLayers {
        val n = rank(track) + 1
        require(n <= limit(track))
        // Preserve the original six bits per track. Each track gets one spare high bit.
        val low = 6 * track.ordinal
        val high = 42 + track.ordinal
        val clear = ranks and ((63L shl low) or (1L shl high)).inv()
        return copy(ranks = clear or ((n.toLong() and 63) shl low) or ((n.toLong() shr 6) shl high))
    }
    fun withAccount(other: Int) = copy(gates = pack { maxOf(layers(it), RunLayers(other).layers(it)) })
    fun factor(track: GeneralTrack) = 1f + rank(track) * (B.Shop.PassivePrices.runBonusPercent / 100f)
    fun discount(track: GeneralTrack) = 1.0 - rank(track) * (B.Shop.PassivePrices.runDiscountBp / 10000.0)
    fun write(buf: ByteBuffer, extended: Boolean = extraRanks != 0) {
        buf.putInt(if (extended) gates or Int.MIN_VALUE else gates).putLong(ranks)
        if (extended) buf.putInt(extraRanks)
    }
    fun valid() = gates ushr (3 * GeneralTrack.entries.size) == 0 &&
        ranks >= 0 && extraRanks ushr 21 == 0 && sideParents.indices.all { sideRank(it) <= sideLimit(it) } &&
        GeneralTrack.entries.all { layers(it) <= B.Organic.generalCycleLayers && rank(it) <= limit(it) }

    companion object {
        const val FINAL_RANK = 69
        const val SIDE_ACTION = 1024
        val sideParents = listOf(GeneralTrack.FORTUNE, GeneralTrack.REPAIR, GeneralTrack.MOVEMENT, GeneralTrack.TRADE, GeneralTrack.REFRESH)
        val sideNames = listOf("Pickup magnet", "Hull capacity", "Bullet speed", "Field medicine", "Rarity tuning")
        val sideDetails = listOf("+1.5% pickup reach", "+1 max HP", "+1.5% bullet speed", "0.75% off shop heals", "+0.75% chance to raise an offer by one grade per rank")
        const val VELOCITY = 2
        const val MEDICINE = 3
        const val RARITY = 4
        fun rankPrice(rank: Int, stage: Int): Int {
            val r = rank.coerceIn(0,FINAL_RANK)
            val base = B.Shop.rankBase + r * B.Shop.rankLinear + r * r / B.Shop.rankQuadraticDivisor
            return (base * CampaignEconomy.purchaseScale(stage)).roundToInt()
        }
        fun sideAction(branch: Int, rank: Int) = SIDE_ACTION + rank * sideParents.size + branch
        val EMPTY = RunLayers()
        fun pack(count: (GeneralTrack) -> Int): Int = GeneralTrack.entries.fold(0) { bits, track ->
            bits or (count(track).coerceIn(0, B.Organic.generalCycleLayers) shl (3 * track.ordinal))
        }
        fun read(buf: ByteBuffer): RunLayers {
            val header = buf.int
            return RunLayers(header and Int.MAX_VALUE, buf.long, if (header < 0) buf.int else 0).also { require(it.valid()) }
        }
        fun action(track: GeneralTrack, rank: Int) = SkillGraph.COUNT + rank * GeneralTrack.entries.size + track.ordinal
        fun track(action: Int) = GeneralTrack.entries[(action - SkillGraph.COUNT) % GeneralTrack.entries.size]
        fun expectedRank(action: Int) = (action - SkillGraph.COUNT) / GeneralTrack.entries.size
    }
}
