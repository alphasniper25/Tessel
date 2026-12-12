package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.ArsenalLoadout
import java.util.Locale

/** Opening campaign stats, evaluated with the same class and research as a fresh combat seat. */
data class StartingTankStats(val hp:Int,val damage:Float,val speed:Float,val fireRate:Float,val bulletRadius:Float) {
    companion object {
        fun forClass(character:CharacterDef,difficulty:Difficulty,core:Long,profile:ExpansionProfile):StartingTankStats {
            val p=PlayerState()
            p.reset(1,difficulty.bonusHp)
            p.chooseCharacter(0,character,difficulty.bonusHp)
            p.seedResearch(0,core)
            p.expansionProfiles[0]=profile
            return StartingTankStats(p.maxHp[0],p.damage(0),p.moveSpeed(0),p.fireRate(0),p.bulletRadius(0))
        }
    }
}

/** Read-only technical sheet derived from the same frame and baseline player
 * formulas used in combat. No ledger, World, networking or saves involved. */
data class ArsenalStat(val label:String,val value:String)
data class ArsenalFrameStats(val primary:List<ArsenalStat>,val secondary:List<ArsenalStat>,val limitation:String){
    companion object {
        private fun f(v:Float)=String.format(Locale.US,"%.2f",v).trimEnd('0').trimEnd('.')
        fun forFrame(
            frame: TankEvolution,
            profile: ExpansionProfile = ExpansionProfile.EMPTY,
            core: Long = 0L,
            character: CharacterDef = CharacterDef.BALANCED,
            equipment: ArsenalLoadout? = null,
            difficulty: Difficulty? = null,
        ): ArsenalFrameStats {
            val bonusHp = difficulty?.bonusHp ?: 0
            val p = PlayerState().apply {
                reset(1, bonusHp)
                if (difficulty != null || character != CharacterDef.BALANCED) chooseCharacter(0, character, bonusHp)
                evolution[0] = frame
                expansionProfiles[0] = profile
                maxHp[0] += frame.hullBonus
                hp[0] = maxHp[0]
                seedResearch(0, core)
                if (equipment != null) applySoloArsenal(equipment, newRun = true)
            }
            val main=mutableListOf(ArsenalStat("Base HP",p.maxHp[0].toString()),ArsenalStat("Movement","${f(p.moveSpeed(0))} u/s"))
            val unlock = when {
                frame.tier == 0 -> "Starting frame"
                frame.secret -> "Clear stage ${TankEvolution.SECRET_STAGE} as Basic"
                else -> "Clear stage ${CodexCatalog.unlockStage(frame)}"
            }
            val extra=mutableListOf(ArsenalStat("Unlock",unlock), ArsenalStat("Hull bonus","+${frame.hullBonus} HP"))
            if(frame.parent>=0) {
                val parent = TankEvolution.fromId(frame.parent).label
                extra.add(1,ArsenalStat("Previous class",parent))
            }
            val drone=frame.droneSpec
            val limitation=when{
                drone!=null->{
                    main+=ArsenalStat("Drone impact",f(p.droneImpact(0)))
                    val interval=p.droneReplacementTicks(0)/TICK_HZ.toFloat()
                    main+=ArsenalStat("Replacement","${f(interval)} s")
                    extra+=listOf(
                        ArsenalStat("Drone capacity","${drone.cap} units"),
                        ArsenalStat("Drone health","${drone.hp} HP each"),
                        ArsenalStat("Command range","${f(p.droneCommandRange(0))} u"),
                        ArsenalStat("Base drone speed","${f(drone.speed)} u/s"),
                        ArsenalStat("Drone diameter","${f(p.droneRadius(0)*2f)} u"),
                        ArsenalStat("Targets per attack",p.droneTargets(0).toString()),
                        ArsenalStat("Defense",if(p.selectedMode(0)==TankMode.SCREEN)"Two interceptions per drone HP" else "One interception per drone HP"),
                        ArsenalStat("Control",if(frame==TankEvolution.MOTHERSHIP)"24 bays × 4 units. Focus splits the fleet. Tap Guard twice to steer." else "Attack, Focus or Guard. Tap Guard again to steer.")
                    )
                    if(frame==TankEvolution.MOTHERSHIP)"Launches and replaces up to four drones together" else "Replaces lost drones one at a time"
                }
                frame.melee->{
                    val ram = RamGeometry.weapon(frame)!!
                    val shell = ram.centered
                    main+=ArsenalStat("Ram impact",f(p.ramStrikeDamage(0)))
                    main+=ArsenalStat("Shield recharge","${f(p.shieldTicks(0)/TICK_HZ.toFloat())} s")
                    extra+=listOf(ArsenalStat("HP regeneration","${f(p.regenPerSecond(0))} HP/s"),
                        ArsenalStat("Pulse reach","${f(p.pulseReach(0))} u"),
                        ArsenalStat("Ram reach","${f(p.ramReach(0))} u beyond hull"),
                        ArsenalStat(if(shell)"Ram shell diameter" else "Ram head diameter",
                            "${f(2f*(if(shell) RamGeometry.outer(frame,p.ramRadius(0)) else p.ramRadius(0)))} u"),
                        ArsenalStat("Ram knockback","${f(p.ramKnockback(0))} u/s"),
                        ArsenalStat("Ram contact interval","${f(p.ramContactTicks(0)/TICK_HZ.toFloat())} s"),
                        ArsenalStat("Defense",if(shell)"Bullets can damage the collar. A charged shield halves body-contact damage."
                            else "Enemy bullets damage the hull. A charged shield halves body-contact damage."))
                    when (ram) {
                        RamWeapon.SAW -> "The blade slows under contact load. Disable blade motion with the Saw blade control."
                        RamWeapon.WEDGE, RamWeapon.TRIPLE -> "Hold attack to strike in Manual, or toggle Auto Rotate."
                        else -> "This ram strikes around the hull while the tank can move."
                    }
                }
                else->{
                    main+=ArsenalStat("Bullet damage",f(p.damage(0)))
                    main+=ArsenalStat("Damage per second",f(p.damagePerSecond(0)))
                    extra+=listOf(ArsenalStat("Barrels",p.volley(0).toString()),
                        ArsenalStat("Firing pattern",TankWeaponGeometry.pattern(frame)),
                        ArsenalStat("Reload","${f(1f/p.fireRate(0))} s"),
                        ArsenalStat("Range","${f(p.range(0))} u"),
                        ArsenalStat("Extra pierce",p.pierce(0).toString()),
                        ArsenalStat("Bullet speed","${f(p.bulletSpeed(0))} u/s"),
                        ArsenalStat("Projectile diameter","${f(p.bulletRadius(0)*2f)} u"))
                    if(frame.laser)extra+=ArsenalStat("Auto aim","Optional live battle control")
                    when{BuildFilter.CANNON.matches(frame)->"Slow heavy shells; no projectile knockback";BuildFilter.SNIPER.matches(frame)->"Precise aim";BuildFilter.RAPID.matches(frame)->"Lower per-shot power";else->"Positioning and aim"}
                }
            }
            if(!frame.melee){extra+=ArsenalStat("Critical chance","${f(p.criticalChance(0)*100)}%");extra+=ArsenalStat("Critical damage","${f(p.criticalMultiplier(0))}x")}
            return ArsenalFrameStats(main,extra,limitation)
        }
    }
}
