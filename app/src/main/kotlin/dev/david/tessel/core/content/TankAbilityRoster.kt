package dev.david.tessel.core.content

/** Choices remain the two-bit IDs shared by saves and the combat snapshot. */
internal data class TankAbility(
    val frame: TankEvolution,
    val choice: Int,
    val technique: TechniqueDef,
    val achievement: TankAbilityMission,
    val gems: Int,
) {
    val id get() = frame.ordinal * CHOICES + choice

    companion object {
        const val CHOICES = 4
    }
}

/** The rewards journal observes cleared stages, personal kills and cleared bosses in both modes. */
internal data class ClassAbilityProgress(val clears: Int, val bestKills: Int, val deepestBoss: Int)

internal object TankAbilityRoster {
    private val byFrame = TankEvolution.entries.map { frame ->
        val firstBoss = (frame.tier.coerceAtMost(3) * 10 + 5)
        val kills = when {
            frame.drones -> 26
            frame.melee -> 16
            frame.heavyCannon || frame.precisionCrit || frame.laser -> 18
            frame.barrels > 1 -> 24
            else -> 20
        } + frame.tier * 2
        val objectives = listOf(
            if (frame == TankEvolution.BASIC) clears(1) else when {
                frame.drones || frame.barrels > 1 -> stageKills(kills - 6)
                frame.melee || frame.heavyCannon -> boss(firstBoss)
                else -> clears(2)
            },
            clears(2 + frame.tier.coerceAtMost(2)),
            stageKills(kills),
            boss((firstBoss + 15).coerceAtMost(45)),
        )
        objectives.mapIndexed { choice, mission ->
            val gems = Techniques.unlockGems[if (choice == 0) 1 else choice]
            TankAbility(frame, choice, Techniques.of(frame, choice), mission, gems)
        }
    }

    fun forClass(frame: TankEvolution): List<TankAbility> = byFrame[frame.ordinal]
    fun get(frame: TankEvolution, choice: Int): TankAbility? = forClass(frame).getOrNull(choice)

    private fun clears(target: Int) = TankAbilityMission(TankAbilityMissionKind.CLEAR_STAGES, target)
    private fun stageKills(target: Int) = TankAbilityMission(TankAbilityMissionKind.STAGE_KILLS, target)
    private fun boss(target: Int) = TankAbilityMission(TankAbilityMissionKind.CLEAR_BOSS, target)
}
