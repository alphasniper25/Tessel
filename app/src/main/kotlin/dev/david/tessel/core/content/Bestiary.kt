package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** How a body gets around. */
enum class Move {
    /** Straight at the nearest player. */
    CHASE,

    /** Flies straight and glances off the walls, paying no attention to anyone. */
    BOUNCE,

    /** Holds [EnemyDef.range] away from the nearest player and sidesteps. */
    HOVER,

    /** Circles the nearest player at [EnemyDef.range]. */
    ORBIT,

    /** Walks in, stops, aims a line for a moment, then charges along it. */
    DASH,

    /** Picks a spot inside the arena, parks there and works from it. */
    PARK,

    /** Circles the boss. Chases once the boss is gone. */
    ESCORT,

    /** Each boss has its own routine in the sim. */
    BOSS,
}

/** What it shoots. Hostile shots are always slow, hollow and dodgeable. */
enum class Attack { NONE, AIMED, FAN, RING, SPIRAL, SPAWN }

enum class StatusEffect { NONE, BURN, POISON, FREEZE }

class EnemyDef(
    tuning: B.EnemyTuning,
    val name: String,
    val shape: Shape,
    val radius: Float,
    val hue: Int,
    val tone: Int = 0,
    val move: Move = Move.CHASE,
    val attack: Attack = Attack.NONE,
    val child: Int = -1,
    val faces: Boolean = false,
    val spin: Float = 0f,
    val pack: Boolean = false,
    val boss: Boolean = false,
    val blurb: String = "",
    val status: StatusEffect = StatusEffect.NONE,
) {
    val hp = tuning.hp
    val speed = tuning.speed
    val mass = tuning.mass
    val cost = tuning.cost
    val coins = tuning.coins
    val coinChance = tuning.coinChance
    val range = tuning.range
    val every = tuning.every
    val shots = tuning.shots
    val shotSpeed = tuning.shotSpeed
    val spread = tuning.spread
    val children = tuning.children
    val deathRing = tuning.deathRing
    val from = tuning.from
    val weight = tuning.weight
    val group = tuning.group
    val groupSpread = tuning.groupSpread
    val trailEvery = tuning.trailEvery
    val contactDamage = tuning.contactDamage
    val projectileDamage = tuning.projectileDamage
}

/** Every enemy type, indexed by the type id the sim stores. */
object Bestiary {
    const val DOT = 0
    const val PIP = 1
    const val SLAB = 2
    const val DRIFTER = 3
    const val TICK = 4
    const val DASHER = 5
    const val HALVER = 6
    const val HALFLING = 7
    const val FANNER = 8
    const val BROOD = 9
    const val BLOOM = 10
    const val WISP = 11
    const val QUARTERN = 12
    const val SLIVER = 13
    const val SPINDLE = 14
    const val CINDER = 15
    const val DRONE = 16
    const val HEXARCH = 17
    const val LANCER = 18
    const val APIARY = 19
    const val GYRE = 20
    const val RAMPART = 21
    const val PENDULUM = 22
    const val LATTICE = 23
    const val SOWER = 24
    const val CORE = 25
    const val STALKER = 26
    const val SENTINEL = 27
    const val SHREDDER = 28
    const val EMBER = 29
    const val VENOM = 30
    const val FROST = 31

    private val defs = arrayOf(
        EnemyDef(
            B.Enemies.Types.DOT, "Dot", Shape.CIRCLE, radius = 12f, hue = 185,
            ),
        EnemyDef(
            B.Enemies.Types.PIP, "Pip", Shape.CIRCLE, radius = 7f, hue = 160, tone = 1,
            pack = true,
        ),
        EnemyDef(
            B.Enemies.Types.SLAB, "Slab", Shape.SQUARE, radius = 19f, hue = 248,
            faces = true, ),
        EnemyDef(
            B.Enemies.Types.DRIFTER, "Drifter", Shape.DIAMOND, radius = 13f, hue = 135,
            move = Move.BOUNCE, spin = 2.2f, ),
        EnemyDef(
            B.Enemies.Types.TICK, "Tick", Shape.TRIANGLE, radius = 12f, hue = 205,
            move = Move.HOVER, attack = Attack.AIMED, faces = true, blurb = "Keeps its distance and shoots.",
        ),
        EnemyDef(
            B.Enemies.Types.DASHER, "Dasher", Shape.DART, radius = 13f, hue = 292,
            move = Move.DASH, faces = true, blurb = "Aims a line, then charges down it.",
        ),
        EnemyDef(
            B.Enemies.Types.HALVER, "Halver", Shape.HEXAGON, radius = 17f, hue = 122, tone = -1,
            child = HALFLING, spin = 0.6f, blurb = "Splits in two.",
        ),
        EnemyDef(
            B.Enemies.Types.HALFLING, "Halfling", Shape.HEXAGON, radius = 10f, hue = 122, tone = 1,
            spin = 1.4f,
        ),
        EnemyDef(
            B.Enemies.Types.FANNER, "Fanner", Shape.PENTAGON, radius = 15f, hue = 226,
            move = Move.HOVER, attack = Attack.FAN, faces = true, blurb = "Fires three at once.",
        ),
        EnemyDef(
            B.Enemies.Types.BROOD, "Brood", Shape.OCTAGON, radius = 22f, hue = 322,
            attack = Attack.SPAWN, child = PIP, spin = 0.3f,
            blurb = "Lets out Pips until it is gone.",
        ),
        EnemyDef(
            B.Enemies.Types.BLOOM, "Bloom", Shape.STAR, radius = 16f, hue = 268, tone = 1,
            move = Move.PARK, attack = Attack.RING, spin = 0.8f,
            blurb = "Settles down and pulses rings.",
        ),
        EnemyDef(
            B.Enemies.Types.WISP, "Wisp", Shape.TRIANGLE, radius = 10f, hue = 196, tone = 1,
            move = Move.ORBIT, attack = Attack.AIMED, faces = true, blurb = "Circles you and takes shots.",
        ),
        EnemyDef(
            B.Enemies.Types.QUARTERN, "Quartern", Shape.OCTAGON, radius = 20f, hue = 150, tone = -1,
            child = SLIVER, spin = -0.5f, blurb = "Splits in four.",
        ),
        EnemyDef(
            B.Enemies.Types.SLIVER, "Sliver", Shape.TRIANGLE, radius = 8f, hue = 150, tone = 1,
            faces = true,
        ),
        EnemyDef(
            B.Enemies.Types.SPINDLE, "Spindle", Shape.CROSS, radius = 18f, hue = 308,
            move = Move.PARK, attack = Attack.SPIRAL, spin = 1.2f,
            blurb = "A turning turret.",
        ),
        EnemyDef(
            B.Enemies.Types.CINDER, "Cinder", Shape.PENTAGON, radius = 16f, hue = 343,
            spin = 0.9f, blurb = "Bursts into shots when it breaks.",
        ),
        EnemyDef(
            B.Enemies.Types.DRONE, "Drone", Shape.DIAMOND, radius = 9f, hue = 330, tone = 1,
            move = Move.ESCORT, attack = Attack.AIMED, faces = true,
        ),
        EnemyDef(
            B.Enemies.Types.HEXARCH, "Hexarch", Shape.HEXAGON, radius = 46f, hue = 182, tone = -1,
            move = Move.BOSS, spin = 0.35f, boss = true, blurb = "Changes firing lanes and leads its volleys. Sidestep after the sights lock.",
        ),
        EnemyDef(
            B.Enemies.Types.LANCER, "Lancer", Shape.DART, radius = 40f, hue = 286, tone = -1,
            move = Move.BOSS, faces = true, boss = true, blurb = "Bait its reflective charge, dodge sideways and fire while it vents.",
        ),
        EnemyDef(
            B.Enemies.Types.APIARY, "Apiary", Shape.OCTAGON, radius = 50f, hue = 326, tone = -1,
            move = Move.BOSS, spin = 0.25f, child = DRONE, boss = true,
            blurb = "Clear its marked brood to break the shield and expose the hive.",
        ),
        EnemyDef(
            B.Enemies.Types.GYRE, "Maze Runner", Shape.STAR, radius = 48f, hue = 212, tone = -1,
            move = Move.BOSS, boss = true, blurb = "Hit it to start the maze. Cross the gaps and reach its new perch.",
        ),
        EnemyDef(
            B.Enemies.Types.RAMPART, "Rampart", Shape.SQUARE, radius = 48f, hue = 104, tone = -1,
            move = Move.BOSS, boss = true, blurb = "Break its shield plates. Leave marked impact sites and turn across its seekers.",
        ),
        EnemyDef(
            B.Enemies.Types.PENDULUM, "Pendulum", Shape.DIAMOND, radius = 38f, hue = 172, tone = -1,
            move = Move.BOSS, boss = true, blurb = "Swings round the arena and fires as it passes. Stage 30 brings a twin pair.",
        ),
        EnemyDef(
            B.Enemies.Types.LATTICE, "Slipstream", Shape.CROSS, radius = 46f, hue = 237, tone = -1,
            move = Move.BOSS, boss = true, spin = 0.2f, blurb = "A mirrored shell precedes a blink. Aim at the marked landing point.",
        ),
        EnemyDef(
            B.Enemies.Types.SOWER, "Controller", Shape.PENTAGON, radius = 42f, hue = 112, tone = -1,
            move = Move.BOSS, boss = true, spin = 0.3f, blurb = "Moving gates split the firing lanes. Cross an opening before its burst.",
        ),
        EnemyDef(
            B.Enemies.Types.CORE, "Core", Shape.CIRCLE, radius = 58f, hue = 268, tone = -1,
            move = Move.BOSS, boss = true, spin = 0.15f,
            blurb = "Lights up squares of the floor and takes your perks. Then it calls the other bosses.",
        ),
        EnemyDef(B.Enemies.Types.STALKER, "Stalker", Shape.DART, radius=10f, hue=290,
            move=Move.DASH, faces=true, blurb="Fast hunter that telegraphs a charge."),
        EnemyDef(B.Enemies.Types.SENTINEL, "Sentinel", Shape.HEXAGON, radius=24f, hue=208,
            move=Move.HOVER, attack=Attack.FAN, faces=true, blurb="Heavy ranged fan fire."),
        EnemyDef(B.Enemies.Types.SHREDDER, "Shredder", Shape.CROSS, radius=18f, hue=330,
            move=Move.ORBIT, attack=Attack.RING, spin=1.1f, blurb="Orbits, pulses rings, and bursts on death."),
        EnemyDef(B.Enemies.Types.EMBER, "Ember", Shape.DIAMOND, radius=18f, hue=350,
            faces=true, status=StatusEffect.BURN, blurb="Leaves lingering fire rings. Contact burns."),
        EnemyDef(B.Enemies.Types.VENOM, "Venom", Shape.PENTAGON, radius=19f, hue=115,
            move=Move.HOVER, attack=Attack.AIMED, faces=true,
            status=StatusEffect.POISON, blurb="Poison ticks three times after a hit."),
        EnemyDef(B.Enemies.Types.FROST, "Frost", Shape.HEXAGON, radius=22f, hue=225,
            move=Move.PARK, attack=Attack.RING, status=StatusEffect.FREEZE, blurb="Cold shots briefly freeze movement and fire."),
    )

    /** Bosses in the order they appear, every [BOSS_EVERY] stages, then round again. */
    val bossOrder = intArrayOf(HEXARCH, LANCER, APIARY, GYRE, RAMPART, PENDULUM, LATTICE, SOWER)

    const val BOSS_EVERY = 5

    fun campaignBoss(stage: Int): Int {
        require(stage in BOSS_EVERY..CoreRules.STAGE && stage % BOSS_EVERY == 0)
        return if (stage == CoreRules.STAGE) CORE else bossOrder[(stage / BOSS_EVERY - 1) % bossOrder.size]
    }
    fun encounterName(stage: Int): String = if (stage == 45) "Crown Battery" else if (stage == CampaignScaling.TWIN_STAGE)
        "${of(campaignBoss(stage)).name} twins" else of(campaignBoss(stage)).name

    val size get() = defs.size

    /** Largest body the director sends; bosses are checked separately. */
    val maxRegularRadius = defs.filter { !it.boss }.maxOf { it.radius }

    fun of(type: Int) = defs[type]
}
