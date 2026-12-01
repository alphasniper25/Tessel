package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B
import java.nio.ByteBuffer

/** The seven existing Gem gates open temporary ranks. Stored separately from account ranks. */
data class RunLayers(val gates: Int = 0, val ranks: Long = 0) {
    fun layers(track: GeneralTrack) = (gates ushr (3 * track.ordinal)) and 7
    fun limit(track: GeneralTrack) = layers(track) * GeneralProgress.PER_LAYER
    fun rank(track: GeneralTrack) = ((ranks ushr (6 * track.ordinal)) and 63).toInt()
    fun price(track: GeneralTrack) = GeneralProgress.goldPrice(rank(track))
    fun next(track: GeneralTrack) = copy(ranks = ranks + (1L shl (6 * track.ordinal)))
    fun withAccount(other: Int) = copy(gates = pack { maxOf(layers(it), RunLayers(other).layers(it)) })
    fun factor(track: GeneralTrack) = 1f + rank(track) * (B.Shop.PassivePrices.runBonusPercent / 100f)
    fun discount(track: GeneralTrack) = 1.0 - rank(track) * (B.Shop.PassivePrices.runDiscountBp / 10000.0)
    fun write(buf: ByteBuffer) { buf.putInt(gates).putLong(ranks) }
    fun valid() = gates ushr (3 * GeneralTrack.entries.size) == 0 &&
        ranks ushr (6 * GeneralTrack.entries.size) == 0L &&
        GeneralTrack.entries.all { layers(it) <= B.Organic.generalCycleLayers && rank(it) <= limit(it) }

    companion object {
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
