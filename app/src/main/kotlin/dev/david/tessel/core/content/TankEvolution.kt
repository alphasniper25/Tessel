package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

import kotlin.math.*

/** Stable IDs (ordinal); append only. All weapon geometry is also consumed by the client and renderer.
 * damage is per projectile; barrels are bounded, so extra barrels are not a free DPS multiplier. */
enum class TankEvolution(
    val label: String, val detail: String, val parent: Int, val tier: Int,
    tuning: B.FrameTuning,
    val drones: Boolean = false, val length: Float = 1.3f, val lateral: Float = .32f,
    val secret: Boolean = false, val laser: Boolean = false,
) {
    BASIC("Basic", "Single standard barrel", -1, 0, B.Tanks.Frames.BASIC),
    TWIN("Twin", "Two parallel forward barrels", 0, 1, B.Tanks.Frames.TWIN),
    MACHINE("Machine Gun", "Fast light shots; weak individual hits", 0, 1, B.Tanks.Frames.MACHINE, length=1.1f),
    SNIPER("Sniper", "Long-range piercing shots; slow reload", 0, 1, B.Tanks.Frames.SNIPER, length=2f),
    RAMMER("Rammer", "Aim a mounted ram. A separate shield softens body contact.", 0, 1, B.Tanks.Frames.RAMMER),
    TRIPLET("Triplet", "Three parallel barrels; longer centre barrel", 1, 2, B.Tanks.Frames.TRIPLET),
    QUAD("Quad", "Four forward fan barrels", 1, 2, B.Tanks.Frames.QUAD),
    MINIGUN("Minigun", "High sustained fire", 2, 2, B.Tanks.Frames.MINIGUN, length=1.5f),
    DESTROYER("Destroyer", "Heavy slow-moving shells; no projectile knockback", 2, 2, B.Tanks.Frames.DESTROYER, length=1.1f),
    ASSASSIN("Assassin", "Precision and long penetration", 3, 2, B.Tanks.Frames.ASSASSIN, length=2.3f),
    OVERSEER("Overseer", "8 drones. Tap Guard twice to steer with the aim stick", 3, 2, B.Tanks.Frames.OVERSEER, drones=true, lateral=1.9f),
    SMASHER("Smasher", "Three floating rams with manual aim or auto rotation", 4, 2, B.Tanks.Frames.SMASHER),
    FORTRESS("Fortress", "360° saw collar slows under load. Strong recovery.", 4, 2, B.Tanks.Frames.FORTRESS),
    FOCUS("Focus", "Three barrels converge on a single point ahead of the tank", 5, 3, B.Tanks.Frames.FOCUS),
    FAN("Fan", "Three outward-angled coverage barrels", 5, 3, B.Tanks.Frames.FAN),
    CROSSFIRE("Crossfire", "Four barrels firing in cardinal directions", 6, 3, B.Tanks.Frames.CROSSFIRE),
    QUAD_GUARD("Quad Guard", "Four parallel forward barrels", 6, 3, B.Tanks.Frames.QUAD_GUARD),
    GATLING("Gatling", "Two outward-angled rapid-fire barrels", 7, 3, B.Tanks.Frames.GATLING),
    SUPPRESSOR("Suppressor", "Rapid, penetrating stream", 7, 3, B.Tanks.Frames.SUPPRESSOR, length=1.7f),
    ANNIHILATOR("Annihilator", "Massive slow shells; long reload, no knockback", 8, 3, B.Tanks.Frames.ANNIHILATOR, length=1.2f),
    ARTILLERY("Artillery", "Twin parallel slow cannons; no knockback", 8, 3, B.Tanks.Frames.ARTILLERY),
    RANGER("Ranger", "Extreme-range precise fire", 9, 3, B.Tanks.Frames.RANGER, length=2.5f),
    MARKSMAN("Marksman", "Faster precision shots", 9, 3, B.Tanks.Frames.MARKSMAN, length=2f),
    OVERLORD("Overlord", "16 heavy drones. Higher damage per hit, slower replacement", 10, 3, B.Tanks.Frames.OVERLORD, drones=true, lateral=1.7f),
    SWARM("Swarm", "24 light drones. Lower impact, faster replacement", 10, 3, B.Tanks.Frames.SWARM, drones=true, lateral=1.85f),
    SPIKE("Spike", "Spiked perimeter with powerful impact", 11, 3, B.Tanks.Frames.SPIKE),
    BLITZ("Blitz", "Fast triple ram and quick shield recharge", 11, 3, B.Tanks.Frames.BLITZ),
    LANDMINE("Landmine", "Reinforced collar with heavy outward knockback", 12, 3, B.Tanks.Frames.LANDMINE),
    GUARDIAN("Guardian", "Double shell, rapid recovery and reliable shield", 12, 3, B.Tanks.Frames.GUARDIAN),
    MOTHERSHIP("Mothership", "24 launch bays, four miniature drones each. Command the fleet in Attack, Focus or Guard", 0, 4, B.Tanks.Frames.MOTHERSHIP, drones=true, lateral=2.2f, secret=true),
    PRISM("Prism Railgun", "Secret: rapid piercing rail pulses and enhanced repair", 0, 4, B.Tanks.Frames.PRISM, length=2.6f, secret=true, laser=true),
    DREADNOUGHT("Dreadnought", "16 elite heavy drones with reinforced hulls", 23, 4, B.Tanks.Frames.DREADNOUGHT, drones=true, lateral=2.6f),
    TEMPEST("Tempest", "Secret: eight high-output fan barrels and rapid repair", 0, 4, B.Tanks.Frames.TEMPEST, lateral=.36f, secret=true);

    val finalFormName get()=when(PassiveExpansion.family(this)){
        SpecializationFamily.BASIC -> "Vanguard Prime"
        SpecializationFamily.MULTIBARREL -> "Broadside"
        SpecializationFamily.RAPID -> "Cyclone"
        SpecializationFamily.PRECISION -> "Longbow"
        SpecializationFamily.CANNON -> "Siege Engine"
        SpecializationFamily.DRONE -> "Fleet Admiral"
        SpecializationFamily.MELEE -> "Juggernaut"
    }
    val finalFormDescription get()=when(PassiveExpansion.family(this)){
        SpecializationFamily.MULTIBARREL -> "Faster volleys and one extra layer of piercing."
        SpecializationFamily.RAPID -> "Faster firing and movement."
        SpecializationFamily.PRECISION -> "Faster projectiles with increased damage."
        SpecializationFamily.CANNON -> "Heavier shells pierce one more target."
        SpecializationFamily.DRONE -> "Higher drone impact and faster fleet cruising."
        SpecializationFamily.MELEE -> "Higher ram impact and faster movement."
        SpecializationFamily.BASIC -> "Higher shell damage and faster movement."
    }
    val barrels = tuning.barrels
    val damage = tuning.damage
    val rate = tuning.rate
    val spread = tuning.spread
    val reach = tuning.reach
    val velocity = tuning.velocity
    val move = tuning.move
    val extraPierce = tuning.extraPierce
    val ram = tuning.ram
    val shieldSeconds = tuning.shieldSeconds
    val regenSeconds = tuning.regenSeconds

    val precisionCrit get()=this==SNIPER||this==ASSASSIN||this==RANGER||this==MARKSMAN
    val heavyCannon get()=this==DESTROYER||this==ANNIHILATOR||this==ARTILLERY
    val melee get() = barrels == 0
    val hullBonus get() = if(melee) tier*B.Tanks.Hull.ramHpPerTier+B.Tanks.Hull.ramBaseHp else if(secret) B.Tanks.Hull.secretHp else 0
    // Impact splash and shield resistance are frame templates, not per-class branches.
    val impactRadius get() = if(melee) B.Tanks.Hull.splashRadius + B.Tanks.Hull.radiusPerTier*tier else 0f
    val impactSplash get() = if(melee) B.Tanks.Hull.splashShare else 0f
    val projectileArmor get() = if(melee) B.Tanks.Hull.armorBase + tier/B.Tanks.Hull.tiersPerArmor else 0
    fun angle(aim:Float,k:Int,n:Int)=aim+(TankWeaponGeometry.mounts(this,n).getOrNull(k)?.angle?:0f)
    fun offset(k: Int, n: Int) = (k-(n-1)/2f)*lateral*Balance.PLAYER_RADIUS
    fun muzzle() = Balance.PLAYER_RADIUS * if (drones) lateral else length
    fun originAngle(aim:Float,k:Int,n:Int)=angle(aim,k,n)
    companion object {
        const val REWARD_BASE = 32
        const val REWARD_SLOTS = 5
        const val STAY_BASIC = 31
        const val SECRET_STAGE = B.Global.Evolution.secretStage
        private val children = Array(entries.size) { id -> entries.filter { it.parent == id }.toTypedArray() }
        fun fromId(id: Int) = entries.getOrElse(id) { BASIC }
        fun options(frame: TankEvolution, stage: Int = 0): Array<TankEvolution> = when {
            frame==BASIC && stage>=SECRET_STAGE -> children[0].filter { it.secret }.toTypedArray()
            else -> children[frame.ordinal].filter { !it.secret }.toTypedArray()
        }
        fun targetTier(stage: Int) = when { stage >= B.Global.Evolution.tierFour -> 4; stage >= B.Global.Evolution.tierThree -> 3; stage >= B.Global.Evolution.tierTwo -> 2; stage >= B.Global.Evolution.tierOne -> 1; else -> 0 }
        fun fromReward(id: Int) = entries.getOrNull(id - REWARD_BASE)?.takeIf { it != BASIC }
        fun validReward(id: Int) = id == STAY_BASIC || id in 0 until Perks.count || fromReward(id) != null
        fun rewardName(id: Int) = if(id==STAY_BASIC) "Stay Basic" else fromReward(id)?.label ?: Perks.of(id).name
        fun rewardDetail(id: Int) = if(id==STAY_BASIC) "Keep your current frame. Some unexpected paths reward patience." else fromReward(id)?.detail ?: Perks.of(id).blurb
    }
}
