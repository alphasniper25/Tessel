package dev.david.tessel.core.sim

internal enum class CombatTelemetryEvent { DAMAGE_OUT, DAMAGE_IN, RAM_CONTACT, REGENERATION }

/** Optional observation of resolved production combat. Normal worlds have no sink. */
internal fun interface CombatTelemetry {
    fun record(event: CombatTelemetryEvent, seat: Int, source: Int, amount: Float, flag: Boolean, kind: String)
}
