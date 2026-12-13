package dev.david.tessel.core.equipment

import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Shared Forge extension for inventory records and immutable solo loadouts. */
internal object ArsenalForgeCodec {
    const val ABSENT_VISUAL_ID = 0xffff
    private const val HEADER_BYTES = 11
    private const val MODIFIER_BYTES = 4
    // The historical 'cracked' flag disabled a piece. It therefore means Broken in the current rules.
    private const val BROKEN = 1
    private const val TEST_ONLY = 2
    // Keep the existing record length and nonnegative revision field for older Wire 42 readers.
    // A real Forge counter cannot reach this bit through any supported use.
    private const val THEMED_SKILL_AFFINITY = 1L shl 62
    const val MAX_REVISION = THEMED_SKILL_AFFINITY - 1

    fun requiresExtension(item: ArsenalItem): Boolean =
        !item.usesLegacyModifiers || item.durability != item.rarity.forgeDurability ||
            item.broken || item.forgeRevision != 0L || item.testOnly || item.themedSkillAffinity

    fun requiresUniversalFormat(item: ArsenalItem): Boolean =
        item.visualId != null || item.shiny != null || (item.paletteId ?: 0) > Byte.MAX_VALUE ||
            item.archetype.isVisualEffect && (!item.usesLegacyModifiers || item.testOnly)

    fun bytes(item: ArsenalItem) = HEADER_BYTES + MODIFIER_BYTES * item.modifiers.size

    fun encode(item: ArsenalItem): ByteArray = ByteBuffer.allocate(bytes(item)).apply {
        put(item.modifiers.size.toByte())
        put(item.durability.toByte())
        put(((if (item.broken) BROKEN else 0) or (if (item.testOnly) TEST_ONLY else 0)).toByte())
        putLong(item.forgeRevision or if (item.themedSkillAffinity) THEMED_SKILL_AFFINITY else 0L)
        for (modifier in item.modifiers) {
            put(modifier.stat.id.toByte())
            put(modifier.value.toByte())
            put(if (modifier.locked) 1 else 0)
            put((modifier.legacyAffinity?.id ?: 0).toByte())
        }
    }.array()

    fun read(input: DataInputStream, base: ArsenalItem): ArsenalItem {
        val count = input.readUnsignedByte()
        require(count <= base.modifierCapacity)
        val data = ByteArray(HEADER_BYTES + MODIFIER_BYTES * count)
        data[0] = count.toByte()
        input.readFully(data, 1, data.size - 1)
        return read(ByteBuffer.wrap(data), base)
    }

    fun read(buffer: ByteBuffer, base: ArsenalItem): ArsenalItem {
        val data = buffer.slice().order(ByteOrder.BIG_ENDIAN)
        val count = data.get().toInt() and 255
        require(count <= base.modifierCapacity)
        val durability = data.get().toInt() and 255
        val flags = data.get().toInt()
        require(flags in 0..(BROKEN or TEST_ONLY))
        val revision = data.long
        require(revision >= 0)
        val modifiers = List(count) {
            val stat = requireNotNull(ArsenalStat.fromId(data.get().toInt() and 255))
            val value = data.get().toInt() and 255
            val lock = data.get().toInt()
            require(lock in 0..1)
            val affinityId = data.get().toInt() and 255
            val affinity = if (affinityId == 0) null else requireNotNull(ArsenalAffinity.entries.firstOrNull { it.id == affinityId })
            if (affinity != null) {
                require(affinity == base.archetype.affinity && stat == base.archetype.stat && value == base.percent)
            }
            ArsenalModifier(stat, value, lock == 1, affinity)
        }
        buffer.position(buffer.position() + data.position())
        return base.copy(modifiers = modifiers, durability = durability, broken = flags and BROKEN != 0,
            forgeRevision = revision and MAX_REVISION, testOnly = flags and TEST_ONLY != 0,
            themedSkillAffinity = revision and THEMED_SKILL_AFFINITY != 0L)
    }
}
