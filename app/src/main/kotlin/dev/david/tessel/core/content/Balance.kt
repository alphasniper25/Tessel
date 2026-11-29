package dev.david.tessel.core.content

import dev.david.tessel.core.balance.GameBalance as B

/** Starting numbers. Distances are arena units, speeds are units per second. */
object Balance {
    const val PLAYER_RADIUS = 14f

    /** How much of an overlap between two players each one backs out of. Above half, so a bump springs a little. */
    const val PUSH_SHARE = 0.55f

    /** Cut from 220 after user test #2 ("too overpowered at the start"); Speed upgrades buy it back. */
    const val PLAYER_SPEED = B.Global.Base.playerSpeed
    const val PLAYER_HP = B.Global.Base.playerHp
    const val INVULN_SECONDS = B.Global.Base.invulnSeconds

    /** Cut from 3.5 after user test #2; Fire Rate upgrades buy it back. */
    const val FIRE_RATE = B.Global.Base.fireRate
    const val BULLET_SPEED = B.Global.Base.bulletSpeed
    const val BULLET_RANGE = B.Global.Base.bulletRange
    const val BULLET_RADIUS = B.Global.Base.bulletRadius
    const val BULLET_DAMAGE = B.Global.Base.bulletDamage

    /** Radians between neighbouring bullets of one multishot volley, about 7 degrees. */
    const val MULTISHOT_SPREAD = B.Global.Base.multishotSpread

    /** Speed a hit adds to an enemy of mass 1. */
    const val KNOCKBACK = B.Global.Base.knockback

    /** Getting hit pushes nearby enemies away, so the player is not hit again the moment the grace period ends. */
    const val HIT_SHOVE = B.Global.Base.hitShove
    const val HIT_SHOVE_RADIUS = B.Global.Base.hitShoveRadius

    const val COIN_RADIUS = 5f
    const val MAGNET_RADIUS = B.Global.Base.magnetRadius

    // Co-op: a player at 0 health is down, not out. They crawl at a fraction
    // of their speed and come back if their partner stands close for a while.
    const val DOWNED_SPEED = B.Global.Base.downedSpeed
    const val REVIVE_REACH = B.Global.Base.reviveReach
    const val REVIVE_SECONDS = B.Global.Base.reviveSeconds

    /** A remote player's reported position is accepted, but it may not move faster than this times its speed. */
    const val REMOTE_SLACK = 1.6f

    const val STAGE_SECONDS = B.Global.Base.stageSeconds

    /** After a stage ends the stragglers get this long before the shop opens anyway. */
    const val CLEAR_SECONDS = B.Global.Base.clearSeconds

    // Enemy speed starts well below the listed speeds and grows each stage,
    // plus a little within a stage, up to a ceiling.
    const val ENEMY_SPEED_START = B.Global.Base.enemySpeedStart
    const val ENEMY_SPEED_PER_STAGE = B.Global.Base.enemySpeedPerStage
    const val ENEMY_SPEED_MAX = B.Global.Base.enemySpeedMax
    const val ENEMY_SPEED_IN_STAGE = B.Global.Base.enemySpeedInStage

    /** Enemies keep their listed health through the first zone, then gain this much per stage. */
    const val ENEMY_HP_PER_STAGE = B.Global.Base.enemyHpPerStage
    const val ENEMY_HP_FROM_STAGE = B.Global.Base.enemyHpFromStage

    /** Coin value multiplies by this each stage. */
    const val COIN_GROWTH = CampaignEconomy.PICKUP_GROWTH

    // Enemy shots: hollow, slow enough to read, a little faster and more frequent each stage.
    const val HOSTILE_RADIUS = B.Global.Base.hostileRadius
    const val HOSTILE_SECONDS = B.Global.Base.hostileSeconds
    const val HOSTILE_SPEED_PER_STAGE = B.Global.Base.hostileSpeedPerStage
    const val HOSTILE_SPEED_MAX = B.Global.Base.hostileSpeedMax
    const val ATTACK_RATE_PER_STAGE = B.Global.Base.attackRatePerStage
    const val ATTACK_RATE_MAX = B.Global.Base.attackRateMax

    /** How long a shooter glows before it fires, so a shot never comes from nowhere. */
    const val TELL_SECONDS = B.Global.Base.tellSeconds

    // Dashers and the Lancer.
    const val DASH_WINDUP = B.Global.Base.dashWindup
    const val DASH_SPEED = B.Global.Base.dashSpeed
    const val DASH_SECONDS = B.Global.Base.dashSeconds
    const val DASH_RECOVER = B.Global.Base.dashRecover

    // More players: more enemies rather than tougher ones, and a boss that lasts.
    const val CROWD_PER_PLAYER = B.Global.Base.crowdPerPlayer
    const val HP_PER_PLAYER = B.Global.Base.hpPerPlayer
    const val BOSS_HP_PER_PLAYER = B.Global.Base.bossHpPerPlayer
    const val SOFT_CAP = B.Global.Base.softCap
    const val SOFT_CAP_PER_PLAYER = B.Global.Base.softCapPerPlayer

    /** While a boss is up the director sends this share of its usual stream. */
    const val BOSS_STAGE_SPAWNS = B.Global.Base.bossStageSpawns

    /** Each time the boss line comes round again, bosses get this much more health. */
    const val BOSS_HP_PER_ROUND = B.Global.Base.bossHpPerRound
}
