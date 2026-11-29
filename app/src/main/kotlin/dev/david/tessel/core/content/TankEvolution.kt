package dev.david.tessel.core.content

import kotlin.math.*

/** Stable IDs (ordinal); append only. All weapon geometry is also consumed by the client and renderer.
 * damage is per projectile; barrels are bounded, so extra barrels are not a free DPS multiplier. */
enum class TankEvolution(
    val label: String, val detail: String, val parent: Int, val tier: Int,
    val barrels: Int = 1, val damage: Float = 1f, val rate: Float = 1f,
    val spread: Float = .12f, val reach: Float = 1f, val velocity: Float = 1f,
    val move: Float = 1f, val extraPierce: Int = 0, val ram: Float = 0f,
    val shieldSeconds: Float = 0f, val regenSeconds: Int = 0,
    val drones: Boolean = false, val length: Float = 1.3f, val lateral: Float = .32f,
    val secret: Boolean = false, val laser: Boolean = false,
) {
    BASIC("Basic", "Single standard barrel", -1, 0),
    TWIN("Twin", "Two parallel forward barrels", 0, 1, 2, 0.7616f, 1.05f, spread=0f),
    MACHINE("Machine Gun", "Fast light shots; weak individual hits", 0, 1, 1, 0.767f, 2.1f, length=1.1f),
    SNIPER("Sniper", "Long-range piercing shots; slow reload", 0, 1, 1, 2.15f, .58f, reach=1.55f, velocity=1.4f, extraPierce=1, length=2f),
    RAMMER("Rammer", "Moving impacts; rechargeable contact shield", 0, 1, 0, ram=42f, shieldSeconds=1.15f, regenSeconds=10, move=1.20f),
    TRIPLET("Triplet", "Three parallel barrels; longer centre barrel", 1, 2, 3, 0.6496f, 1.05f, spread=0f),
    QUAD("Quad", "Four forward fan barrels", 1, 2, 4, 0.5824f, 1f, spread=.32f),
    MINIGUN("Minigun", "High sustained fire", 2, 2, 1, 0.7198f, 2.75f, length=1.5f),
    DESTROYER("Destroyer", "Heavy slow-moving shells; no projectile knockback", 2, 2, 1, 6.726f, .31f, reach=1.15f, velocity=.24f, extraPierce=2, length=1.1f),
    ASSASSIN("Assassin", "Precision and long penetration", 3, 2, 1, 3.2f, .48f, reach=1.8f, velocity=1.55f, extraPierce=2, length=2.3f),
    OVERSEER("Overseer", "4 drones; all attack nearby enemies; aim to focus", 3, 2, 2, .80f, 1f, drones=true, lateral=1.9f),
    SMASHER("Smasher", "Fast shielded contact attacks", 4, 2, 0, ram=58f, shieldSeconds=.95f, regenSeconds=10, move=1.30f),
    FORTRESS("Fortress", "Regeneration and impact defense", 4, 2, 0, ram=65f, shieldSeconds=1.05f, regenSeconds=8, move=1.12f),
    FOCUS("Focus", "Three barrels converge on a single point ahead of the tank", 5, 3, 3, 0.784f, 1.08f, spread=0f, extraPierce=1),
    FAN("Fan", "Three outward-angled coverage barrels", 5, 3, 3, 0.8288f, 1.08f, spread=.45f),
    CROSSFIRE("Crossfire", "Four barrels firing in cardinal directions", 6, 3, 4, 0.7168f, 1.08f, spread=1.5707964f),
    QUAD_GUARD("Quad Guard", "Four parallel forward barrels", 6, 3, 4, 0.6608f, 1.08f, spread=0f),
    GATLING("Gatling", "Two outward-angled rapid-fire barrels", 7, 3, 2, 0.4956f, 2.75f, spread=.42f),
    SUPPRESSOR("Suppressor", "Rapid, penetrating stream", 7, 3, 1, 0.826f, 3.0f, extraPierce=1, length=1.7f),
    ANNIHILATOR("Annihilator", "Massive slow shells; long reload, no knockback", 8, 3, 1, 10.62f, .27f, velocity=.18f, extraPierce=3, length=1.2f),
    ARTILLERY("Artillery", "Twin parallel slow cannons; no knockback", 8, 3, 2, 4.484f, .34f, spread=0f, reach=1.3f, velocity=.28f, extraPierce=2),
    RANGER("Ranger", "Extreme-range precise fire", 9, 3, 1, 4.1f, .48f, reach=2.15f, velocity=1.7f, extraPierce=3, length=2.5f),
    MARKSMAN("Marksman", "Faster precision shots", 9, 3, 1, 2.8f, .72f, reach=1.65f, velocity=1.5f, extraPierce=2, length=2f),
    OVERLORD("Overlord", "6 durable drones; slower replacement", 10, 3, 4, .50f, 1.05f, drones=true, lateral=1.7f),
    SWARM("Swarm", "8 light drones; fast replacement, fragile hull", 10, 3, 3, .45f, 1.45f, drones=true, lateral=1.85f),
    SPIKE("Spike", "Powerful impacts", 11, 3, 0, ram=84f, shieldSeconds=.90f, regenSeconds=10, move=1.32f),
    BLITZ("Blitz", "Quick shield recharge", 11, 3, 0, ram=68f, shieldSeconds=.75f, regenSeconds=10, move=1.40f),
    LANDMINE("Landmine", "Heavy impact, strong recovery", 12, 3, 0, ram=97f, shieldSeconds=1.05f, regenSeconds=8, move=1.13f),
    GUARDIAN("Guardian", "Rapid recovery, reliable shield", 12, 3, 0, ram=77f, shieldSeconds=.85f, regenSeconds=8, move=1.15f),
    MOTHERSHIP("Mothership", "8 durable autonomous drones", 23, 4, 8, .36f, 1.12f, drones=true, lateral=2.2f, regenSeconds=14),
    PRISM("Prism Railgun", "Secret: rapid piercing rail pulses and enhanced repair", 0, 4, 1, 11f, .82f, reach=3.5f, velocity=16f, extraPierce=48, regenSeconds=8, length=2.6f, secret=true, laser=true),
    DREADNOUGHT("Dreadnought", "Secret: eight enhanced elite drones and rapid replacement", 0, 4, 8, .53f, 1.25f, reach=1.35f, regenSeconds=8, drones=true, lateral=2.6f, secret=true),
    TEMPEST("Tempest", "Secret: eight high-output fan barrels and rapid repair", 0, 4, 8, .82f, 1.85f, spread=.28f, lateral=.36f, regenSeconds=8, secret=true);

    val precisionCrit get()=this==SNIPER||this==ASSASSIN||this==RANGER||this==MARKSMAN
    val heavyCannon get()=this==DESTROYER||this==ANNIHILATOR||this==ARTILLERY
    val melee get() = barrels == 0
    val hullBonus get() = if(melee) tier*3+3 else if(secret) 6 else 0
    // Impact splash and shield resistance are frame templates, not per-class branches.
    val impactRadius get() = if(melee) 58f + 12f*tier else 0f
    val impactSplash get() = if(melee) .25f else 0f
    val projectileArmor get() = if(melee) 1 + tier/2 else 0
    fun angle(aim:Float,k:Int,n:Int)=aim+(TankWeaponGeometry.mounts(this,n).getOrNull(k)?.angle?:0f)
    fun offset(k: Int, n: Int) = (k-(n-1)/2f)*lateral*Balance.PLAYER_RADIUS
    fun muzzle() = Balance.PLAYER_RADIUS * if (drones) lateral else length
    fun originAngle(aim:Float,k:Int,n:Int)=angle(aim,k,n)
    companion object {
        const val REWARD_BASE = 32
        const val REWARD_SLOTS = 5
        const val STAY_BASIC = 31
        const val SECRET_STAGE = 40
        private val children = Array(entries.size) { id -> entries.filter { it.parent == id }.toTypedArray() }
        fun fromId(id: Int) = entries.getOrElse(id) { BASIC }
        fun options(frame: TankEvolution, stage: Int = 0): Array<TankEvolution> = when {
            frame==BASIC && stage>=SECRET_STAGE -> children[0].filter { it.secret }.toTypedArray()
            else -> children[frame.ordinal].filter { !it.secret }.toTypedArray()
        }
        fun targetTier(stage: Int) = when { stage >= 35 -> 4; stage >= 25 -> 3; stage >= 15 -> 2; stage >= 5 -> 1; else -> 0 }
        fun fromReward(id: Int) = entries.getOrNull(id - REWARD_BASE)?.takeIf { it != BASIC }
        fun validReward(id: Int) = id == STAY_BASIC || id in 0 until Perks.count || fromReward(id) != null
        fun rewardName(id: Int) = if(id==STAY_BASIC) "Stay Basic" else fromReward(id)?.label ?: Perks.of(id).name
        fun rewardDetail(id: Int) = if(id==STAY_BASIC) "Keep your current frame. Some unexpected paths reward patience." else fromReward(id)?.detail ?: Perks.of(id).blurb
    }
}
