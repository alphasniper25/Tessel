package dev.david.tessel.core.equipment

import dev.david.tessel.core.content.Workshop
import dev.david.tessel.core.rng.Rng

/** Stable IDs are local to each slot. Finish IDs are references to existing Workshop artwork. */
enum class ArsenalVisualVariant(val slot: ArsenalSlot, val id: Int, val title: String, val finishId: Int? = null) {
    ENGINE_STANDARD(ArsenalSlot.ENGINE, 0, "Standard housing"),
    ENGINE_SURGE(ArsenalSlot.ENGINE, 1, "Surge housing"),
    ENGINE_BEVELED(ArsenalSlot.ENGINE, 2, "Beveled housing"),
    ENGINE_TWIN(ArsenalSlot.ENGINE, 3, "Twin intake"),
    BARREL_STANDARD(ArsenalSlot.BARREL, 0, "Standard sleeve"),
    BARREL_RAIL(ArsenalSlot.BARREL, 1, "Rail sleeve"),
    BARREL_REINFORCED(ArsenalSlot.BARREL, 2, "Reinforced sleeve"),
    BARREL_STEPPED(ArsenalSlot.BARREL, 3, "Stepped sleeve"),
    BARREL_RIBBED(ArsenalSlot.BARREL, 4, "Ribbed sleeve"),
    TRACKS_STANDARD(ArsenalSlot.TRACKS, 0, "Standard tracks"),
    TRACKS_BRACED(ArsenalSlot.TRACKS, 1, "Reinforced tracks"),
    TRACKS_CHEVRON(ArsenalSlot.TRACKS, 2, "Chevron tracks"),
    TRACKS_SEGMENTED(ArsenalSlot.TRACKS, 3, "Segmented tracks"),
    TRACKS_ROLLER(ArsenalSlot.TRACKS, 4, "Roller tracks"),
    TRACKS_ANGULAR(ArsenalSlot.TRACKS, 5, "Angular tracks"),
    MODULE_STANDARD(ArsenalSlot.MODULE, 0, "Cross module"),
    MODULE_FLEET(ArsenalSlot.MODULE, 1, "Fleet module"),
    MODULE_DIAMOND(ArsenalSlot.MODULE, 2, "Diamond module"),
    MODULE_PAIRED(ArsenalSlot.MODULE, 3, "Split module"),
    VENTS_RECESSED(ArsenalSlot.REAR_VENTS, 0, "Recessed vents"),
    VENTS_RECTANGULAR(ArsenalSlot.REAR_VENTS, 1, "Rectangular vents"),
    VENTS_ANGULAR(ArsenalSlot.REAR_VENTS, 2, "Angular vents"),
    VENTS_DIVIDED(ArsenalSlot.REAR_VENTS, 3, "Divided vents"),
    EXHAUST_PULSE(ArsenalSlot.EXHAUST_EFFECT, 0, "Short flame"),
    EXHAUST_RINGS(ArsenalSlot.EXHAUST_EFFECT, 1, "Energy pulses"),
    EXHAUST_SPARKS(ArsenalSlot.EXHAUST_EFFECT, 2, "Sparks"),
    EXHAUST_PARTICLES(ArsenalSlot.EXHAUST_EFFECT, 3, "Geometric particles"),
    SECONDARY_PODS(ArsenalSlot.SECONDARY_MODULE, 0, "Paired pods"),
    SECONDARY_FINS(ArsenalSlot.SECONDARY_MODULE, 1, "Paired fins"),
    SECONDARY_SENSORS(ArsenalSlot.SECONDARY_MODULE, 2, "Paired sensors"),
    ADDITIONAL_RING(ArsenalSlot.ADDITIONAL_MODULE, 0, "Command ring"),
    ADDITIONAL_SEGMENTS(ArsenalSlot.ADDITIONAL_MODULE, 1, "Segmented ring"),
    ADDITIONAL_CENTER(ArsenalSlot.ADDITIONAL_MODULE, 2, "Center module"),
    MUZZLE_NEEDLE(ArsenalSlot.MUZZLE_EFFECT, 0, "Needle", 233),
    MUZZLE_NEEDLE_II(ArsenalSlot.MUZZLE_EFFECT, 1, "Needle II", 238),
    MUZZLE_NEEDLE_III(ArsenalSlot.MUZZLE_EFFECT, 2, "Needle III", 243),
    MUZZLE_NEEDLE_IV(ArsenalSlot.MUZZLE_EFFECT, 3, "Needle IV", 248),
    MUZZLE_JET(ArsenalSlot.MUZZLE_EFFECT, 4, "Twin jet", 235),
    MUZZLE_FORK(ArsenalSlot.MUZZLE_EFFECT, 5, "Fork", 236),
    MUZZLE_SHOCK(ArsenalSlot.MUZZLE_EFFECT, 6, "Shock rings", 242),
    MUZZLE_PETAL(ArsenalSlot.MUZZLE_EFFECT, 7, "Petal", 239),
    IMPACT_RIPPLE(ArsenalSlot.IMPACT_EFFECT, 0, "Ripple", 250),
    IMPACT_RIPPLE_II(ArsenalSlot.IMPACT_EFFECT, 1, "Ripple II", 255),
    IMPACT_RIPPLE_III(ArsenalSlot.IMPACT_EFFECT, 2, "Ripple III", 260),
    IMPACT_RIPPLE_IV(ArsenalSlot.IMPACT_EFFECT, 3, "Ripple IV", 265),
    IMPACT_SPLINTERS(ArsenalSlot.IMPACT_EFFECT, 4, "Splinters", 256),
    IMPACT_HALO(ArsenalSlot.IMPACT_EFFECT, 5, "Halo", 257),
    IMPACT_SPARKS(ArsenalSlot.IMPACT_EFFECT, 6, "Sparks", 258),
    IMPACT_CROSSFIRE(ArsenalSlot.IMPACT_EFFECT, 7, "Crossfire", 259),
    WAKE_EMBER(ArsenalSlot.TRACK_EFFECT, 0, "Ember afterburn", 223),
    WAKE_ION(ArsenalSlot.TRACK_EFFECT, 1, "Ion afterburn", 224),
    WAKE_TREAD(ArsenalSlot.TRACK_EFFECT, 2, "Tread marks", 225),
    WAKE_ENERGY(ArsenalSlot.TRACK_EFFECT, 3, "Energy trail", 160),
    WAKE_PARTICLES(ArsenalSlot.TRACK_EFFECT, 4, "Geometric particles", 161),
    WAKE_STREAKS(ArsenalSlot.TRACK_EFFECT, 5, "Short streaks", 162);

    val finishIndex: Int get() = finishId?.minus(Workshop.FIRST) ?: -1
}

object ArsenalVisuals {
    private const val VARIANT_SALT = 0x56495355414C524FL
    private const val INSTANCE_SALT = -7046029254386353131L
    private val bySlot = ArsenalVisualVariant.entries.groupBy { it.slot }
    private val ids = bySlot.mapValues { (_, variants) -> variants.associateBy { it.id } }

    fun fromId(slot: ArsenalSlot, id: Int): ArsenalVisualVariant? = ids[slot]?.get(id)

    fun roll(slot: ArsenalSlot, seed: Long, itemId: Long): Int? {
        val variants = bySlot[slot] ?: return null
        val rng = Rng(seed xor (itemId * INSTANCE_SALT) xor VARIANT_SALT)
        return variants[rng.int(0, variants.lastIndex)].id
    }

    fun forItem(item: ArsenalItem): ArsenalVisualVariant? {
        val slot = item.slot
        item.visualId?.let { fromId(slot, it) }?.let { return it }
        val oldEffect = ((item.id - 1) % 4).toInt()
        val oldVariant = item.archetype.geometry.variant
        val id = when (slot) {
            ArsenalSlot.ENGINE -> if (oldVariant == ArsenalShapeVariant.SURGE) 1 else 0
            ArsenalSlot.BARREL -> if (oldVariant == ArsenalShapeVariant.RAIL) 1 else 0
            ArsenalSlot.TRACKS -> if (oldVariant == ArsenalShapeVariant.BRACED) 1 else 0
            ArsenalSlot.MODULE -> if (oldVariant == ArsenalShapeVariant.FLEET) 1 else 0
            ArsenalSlot.MUZZLE_EFFECT, ArsenalSlot.IMPACT_EFFECT -> oldEffect
            ArsenalSlot.TRACK_EFFECT -> oldEffect % 3
            else -> 0
        }
        return fromId(slot, id)
    }
}
