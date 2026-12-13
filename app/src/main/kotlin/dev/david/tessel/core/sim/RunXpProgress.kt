package dev.david.tessel.core.sim

import java.nio.ByteBuffer
import kotlin.math.pow
import kotlin.math.roundToLong

/** Run-local XP and SP for one authoritative player seat. Amounts are in thousandths of XP. */
internal class RunXpProgress private constructor(
    private var xp: Long,
    initialLevel: Int,
    initialUnspent: Int,
    private var spent: Int,
    private var settledBosses: Int,
) {
    var level = initialLevel
        private set
    var unspent = initialUnspent
        private set

    constructor() : this(0, 1, 0, 0, 0)

    fun award(amount: Long) {
        require(amount >= 0)
        xp += amount.coerceAtMost(Long.MAX_VALUE - xp)
        while (level < MAX_LEVEL) {
            val cost = threshold(level)
            if (xp < cost) return
            xp -= cost
            level++
            unspent++
        }
        xp = xp.coerceAtMost(threshold(MAX_LEVEL) - 1)
    }

    /** The caller supplies authoritative stage-clear credit, once all enemies are resolved. */
    fun settleBoss(stage: Int, amount: Long): Boolean {
        require(amount >= 0)
        if (stage !in 5..50 || stage % 5 != 0) return false
        val bit = 1 shl (stage / 5 - 1)
        if (settledBosses and bit != 0) return false
        settledBosses = settledBosses or bit
        award(amount)
        return true
    }

    fun spend(cost: Int): Boolean {
        require(cost > 0)
        if (cost > unspent) return false
        unspent -= cost
        spent += cost
        return true
    }

    fun refund(cost: Int): Boolean {
        require(cost > 0)
        if (cost > spent) return false
        spent -= cost
        unspent += cost
        return true
    }

    fun progress(): Float = xp.toFloat() / threshold(level)

    fun snapshot() = Snapshot(VERSION, xp, level, unspent, spent, settledBosses)

    /** Separate payload. A legacy checkpoint reader must never interpret this as a coin wallet. */
    fun encode(): ByteArray = ByteBuffer.allocate(PAYLOAD_BYTES)
        .putInt(MAGIC)
        .putInt(VERSION)
        .putLong(xp)
        .putInt(level)
        .putInt(unspent)
        .putInt(spent)
        .putInt(settledBosses)
        .array()

    data class Snapshot(
        val version: Int,
        val xp: Long,
        val level: Int,
        val unspent: Int,
        val spent: Int,
        val settledBosses: Int,
    )

    companion object {
        const val VERSION = 1
        const val MAX_LEVEL = 512

        private const val MAGIC = 0x58505350
        private const val PAYLOAD_BYTES = 32

        fun decode(payload: ByteArray): RunXpProgress? {
            if (payload.size != PAYLOAD_BYTES) return null
            val bytes = ByteBuffer.wrap(payload)
            if (bytes.int != MAGIC) return null
            return restore(Snapshot(bytes.int, bytes.long, bytes.int, bytes.int, bytes.int, bytes.int))
        }

        fun threshold(level: Int): Long {
            require(level in 1..MAX_LEVEL)
            val index = (level - 1).toDouble()
            return ((35 + 32 * index + 4.7 * index.pow(1.55)) * 1000).roundToLong()
        }

        fun restore(saved: Snapshot): RunXpProgress? {
            if (saved.version != VERSION || saved.level !in 1..MAX_LEVEL) return null
            if (saved.xp !in 0 until threshold(saved.level)) return null
            if (saved.unspent < 0 || saved.spent < 0 ||
                saved.unspent.toLong() + saved.spent != saved.level.toLong() - 1) return null
            if (saved.settledBosses !in 0..1023) return null
            return RunXpProgress(saved.xp, saved.level, saved.unspent, saved.spent, saved.settledBosses)
        }
    }
}


