package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import java.util.Locale

/** Read-only technical sheet derived from the same frame and baseline player
 * formulas used in combat. No ledger, World, networking or saves involved. */
data class ArsenalStat(val label:String,val value:String)
data class ArsenalFrameStats(val primary:List<ArsenalStat>,val secondary:List<ArsenalStat>,val limitation:String){
    companion object {
        private fun f(v:Float)=String.format(Locale.US,"%.2f",v).trimEnd('0').trimEnd('.')
        fun forFrame(frame:TankEvolution,profile:ExpansionProfile=ExpansionProfile.EMPTY,core:Long=0L):ArsenalFrameStats{
            val p=PlayerState().apply{
                reset(1)
                evolution[0]=frame
                expansionProfiles[0]=profile
                maxHp[0]=Balance.PLAYER_HP+frame.hullBonus
                hp[0]=maxHp[0]
                seedResearch(0,core)
            }
            val main=mutableListOf(ArsenalStat("Base HP",p.maxHp[0].toString()),ArsenalStat("Movement","${f(p.moveSpeed(0))} u/s"))
            val extra=mutableListOf(
                ArsenalStat("Unlock",if(frame.tier==0)"Starting frame" else if(frame.secret)"Clear stage ${TankEvolution.SECRET_STAGE} as Basic" else "Clear stage ${CodexCatalog.unlockStage(frame)}"),
                ArsenalStat("Hull bonus","+${frame.hullBonus} HP")
            )
            if(frame.parent>=0)extra.add(1,ArsenalStat("Evolves from",TankEvolution.fromId(frame.parent).label))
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
                        ArsenalStat("Drone speed","${f(drone.speed)} u/s"),
                        ArsenalStat("Drone diameter","${f(p.droneRadius(0)*2f)} u"),
                        ArsenalStat("Targets per attack",p.droneTargets(0).toString()),
                        ArsenalStat("Defense","Absorb shots; each block costs 1 drone HP"),
                        ArsenalStat("Control","Assault, Focus and Guard modes")
                    )
                    "Destroyable units; serial replacement"
                }
                frame.melee->{
                    main+=ArsenalStat("Ram impact",f(p.ramDamage(0)))
                    main+=ArsenalStat("Shield recharge","${f(p.shieldTicks(0)/TICK_HZ.toFloat())} s")
                    extra+=listOf(ArsenalStat("Regeneration","${p.regenSeconds(0)} s per HP"),
                        ArsenalStat("Pulse reach","${f(p.pulseReach(0))} u"),
                        ArsenalStat("Impact radius","${f(frame.impactRadius)} u"),
                        ArsenalStat("Projectile armor",frame.projectileArmor.toString()))
                    "Must move into enemies to deal impact damage"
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
