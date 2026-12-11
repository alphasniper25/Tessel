package dev.david.tessel.core.net

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.UpgradeOffers
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.sim.MAX_PLAYERS

data class LobbyChoice(val character: CharacterDef = CharacterDef.BALANCED, val missionMask: Int = 0, val ready: Boolean = false, val appearance: dev.david.tessel.core.content.TankLook = dev.david.tessel.core.content.TankLook(), val researchSkills:Long=0L,val expansion:dev.david.tessel.core.content.ExpansionProfile=dev.david.tessel.core.content.ExpansionProfile.EMPTY,val preset:Int=0,val equipment:ArsenalLoadout=ArsenalLoadout.EMPTY)
data class LobbyStatus(val revision: Int, val self: Int, val choices: List<LobbyChoice>, val difficulty: Difficulty = Difficulty.NORMAL,val training:Boolean=false)

/** Host owns the roster epoch; old ready packets cannot authorize a changed roster. */
class LobbyReady {
    var revision = 0; private set
    private val choices = Array(MAX_PLAYERS) { LobbyChoice() }
    var difficulty = Difficulty.NORMAL
        private set
    fun chooseDifficulty(value: Difficulty): Boolean {
        if (difficulty == value) return false
        difficulty = value
        rosterChanged()
        return true
    }
    var training=false
        private set
    fun chooseTraining(value:Boolean) {
        if(training==value)return
        training=value
        rosterChanged()
    }
    fun reset() { training=false; revision++; choices.fill(LobbyChoice()); difficulty = Difficulty.NORMAL }
    fun rosterChanged() { revision++; for (p in choices.indices) choices[p] = choices[p].copy(ready = false) }
    fun clear(seat: Int) { choices[seat] = LobbyChoice() }
    fun get(seat: Int) = choices[seat]
    fun set(seat: Int, epoch: Int, choice: LobbyChoice): Boolean {
        if (epoch != revision || seat !in choices.indices || choice.preset !in dev.david.tessel.core.tutorial.Showcase.entries.indices) return false
        choices[seat] = choice.copy(missionMask = choice.missionMask and UpgradeOffers.LEGACY_MASK,researchSkills=dev.david.tessel.core.content.ResearchProgress.connectedMask(choice.researchSkills))
        return true
    }
    fun allReady(seats: List<Int>) = seats.size >= 2 && seats.all { it in choices.indices && choices[it].ready }
    fun status(seats: List<Int>, self: Int) = LobbyStatus(revision, seats.indexOf(self), seats.map { choices[it] }, difficulty,training)
}
