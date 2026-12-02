package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B
import java.nio.ByteBuffer

/** The seven existing Gem gates open temporary ranks. Stored separately from account ranks. */
data class RunLayers(val gates: Int = 0, val ranks: Long = 0) {
    fun layers(track: GeneralTrack) = (gates ushr (3 * track.ordinal)) and 7
    fun limit(track: GeneralTrack) = if (layers(track) == B.Organic.generalCycleLayers) FINAL_RANK else layers(track) * GeneralProgress.PER_LAYER
    fun rank(track: GeneralTrack) = (((ranks ushr (6 * track.ordinal)) and 63) or (((ranks ushr (42 + track.ordinal)) and 1) shl 6)).toInt()
    fun price(track: GeneralTrack) = rankPrice(rank(track))
    fun sideRank(branch: Int) = ((ranks ushr (49 + branch * 7)) and 127).toInt()
    fun sideLimit(branch: Int) = limit(sideParents[branch])
    fun nextSide(branch: Int): RunLayers {
        val n = sideRank(branch) + 1
        require(n <= sideLimit(branch))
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
    fun write(buf: ByteBuffer) { buf.putInt(gates).putLong(ranks) }
    fun valid() = gates ushr (3 * GeneralTrack.entries.size) == 0 &&
        ranks >= 0 && sideParents.indices.all { sideRank(it) <= sideLimit(it) } &&
        GeneralTrack.entries.all { layers(it) <= B.Organic.generalCycleLayers && rank(it) <= limit(it) }

    companion object {
        const val FINAL_RANK = 69
        const val SIDE_ACTION = 1024
        val sideParents = listOf(GeneralTrack.FORTUNE, GeneralTrack.REPAIR)
        val sideNames = listOf("Pickup magnet", "Hull capacity")
        fun rankPrice(rank: Int) = 12 + rank * 2 + rank * rank / 24
        fun sideAction(branch: Int, rank: Int) = SIDE_ACTION + rank * 2 + branch
        val EMPTY = RunLayers()
        fun pack(count: (GeneralTrack) -> Int): Int = GeneralTrack.entries.fold(0) { bits, track ->
            bits or (count(track).coerceIn(0, B.Organic.generalCycleLayers) shl (3 * track.ordinal))
        }
        fun read(buf: ByteBuffer) = RunLayers(buf.int, buf.long).also { require(it.valid()) }
        fun action(track: GeneralTrack, rank: Int) = SkillGraph.COUNT + rank * GeneralTrack.entries.size + track.ordinal
        fun track(action: Int) = GeneralTrack.entries[(action - SkillGraph.COUNT) % GeneralTrack.entries.size]
        fun expectedRank(action: Int) = (action - SkillGraph.COUNT) / GeneralTrack.entries.size
    }
}
