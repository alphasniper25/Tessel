package dev.david.tessel.core.dev

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.CharacterDef

/** Transient scenario editor; deliberately not part of a campaign checkpoint or network action. */
enum class DevReward(val label:String){ AUTO("Normal"), NONE("None"), PERKS("Perk reward"), EVOLUTION("Class reward") }
data class DevScenario(
    val frame:TankEvolution=TankEvolution.BASIC,
    val skillMask:Long=0L,
    val hp:Int=-1,
    val stock:List<Int> = listOf(-1,-1,-1),
    val reward:DevReward=DevReward.AUTO,
    val character:CharacterDef=CharacterDef.BALANCED,
    val bossStage:Int=0,
    val everyShop:Boolean=false,
    val randomBossBuild:Boolean=false,
    val enemyTrial: EnemyTrial? = null,
    val cataclysm: Boolean = false,
)

/** Rehearsal settings live only for a developer run. */
data class EnemyTrial(
    val enemyType: Int? = null,
    val zeroUpgrades: Boolean = true,
    val showDiagnostics: Boolean = true,
)
