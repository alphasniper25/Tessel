package dev.david.tessel.core.content

/** Purchased equipment defaults to equipped, including accounts created before loadouts. */
data class TankLoadout(val disabled: Int = 0, val droneMode: Int = 0, val alternate: Boolean = false) {
    fun equipped(slot: Int) = slot != ABILITY || disabled and (1 shl ABILITY) == 0
    fun toggle(slot: Int) = if (slot == ABILITY) copy(disabled = (disabled xor (1 shl ABILITY)) and (1 shl ABILITY)) else this

    companion object {
        const val ABILITY = 3
        val DEFAULT = TankLoadout()
        fun encode(loadouts: Map<TankEvolution,TankLoadout>) =
            loadouts.filterValues { it != DEFAULT }.map { (frame,l) -> "${frame.name},${l.disabled},${l.droneMode},${if(l.alternate) 1 else 0}" }.toSet()
        fun decode(rows: Set<String>): Map<TankEvolution,TankLoadout> = buildMap {
            for(row in rows) {
                val parts=row.split(',')
                if(parts.size !in 3..4)continue
                val frame=TankEvolution.entries.firstOrNull{it.name==parts[0]} ?: continue
                val disabled=parts[1].toIntOrNull()?.takeIf{it in 0..31} ?: continue
                val mode=parts[2].toIntOrNull()?.takeIf{it in 0..2} ?: continue
                put(frame,TankLoadout(disabled and (1 shl ABILITY),if(frame.drones)mode else 0,parts.getOrNull(3)=="1"))
            }
        }
    }
}
