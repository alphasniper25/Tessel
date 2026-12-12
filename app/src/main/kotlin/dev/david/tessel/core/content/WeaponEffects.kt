package dev.david.tessel.core.content

/** Separate the fitted weapon geometry from the effects its real attack can emit. */
internal enum class WeaponEffects(val mountedBarrel: Boolean, val bulletMotifs: Boolean) {
    BALLISTIC(true, true),
    BEAM(true, false),
    DRONE(false, false),
    RAM(false, false);

    companion object {
        fun of(frame: TankEvolution): WeaponEffects = when {
            frame.melee -> RAM
            frame.drones -> DRONE
            frame.laser -> BEAM
            else -> BALLISTIC
        }
    }
}
