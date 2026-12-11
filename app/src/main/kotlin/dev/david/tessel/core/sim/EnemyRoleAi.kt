package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.CoreRules
import dev.david.tessel.core.content.EnemyDef
import dev.david.tessel.core.content.Elite
import dev.david.tessel.core.content.Move
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal enum class EnemyRole(val label: String) {
    PURSUER("Pursuer"), INTERCEPTOR("Interceptor"), FLANKER("Flanker"),
    MARKSMAN("Marksman"), SUPPRESSOR("Suppressor"), EVASIVE("Evasive"),
    DEFENDER("Defender"), SUPPORT("Support"), HEAVY_ASSAULT("Heavy assault"),
}

internal object EnemyRoleCatalog {
    private val assignments = Array(Bestiary.size) { EnemyRole.valueOf(B.Enemies.RoleAi.Roster[it].role) }
    fun role(type: Int): EnemyRole = assignments.getOrElse(type) { EnemyRole.PURSUER }
    fun tuning(role: EnemyRole) = B.Enemies.RoleAi.Roles[role.ordinal]

    /** Support and screening bodies go with pushers, flanks and ranged pressure. */
    fun complements(first: EnemyRole, other: EnemyRole): Boolean = when (first) {
        EnemyRole.PURSUER, EnemyRole.HEAVY_ASSAULT ->
            other == EnemyRole.FLANKER || other == EnemyRole.MARKSMAN || other == EnemyRole.SUPPORT
        EnemyRole.FLANKER, EnemyRole.INTERCEPTOR, EnemyRole.EVASIVE ->
            other == EnemyRole.SUPPRESSOR || other == EnemyRole.HEAVY_ASSAULT || other == EnemyRole.PURSUER
        EnemyRole.MARKSMAN, EnemyRole.SUPPRESSOR, EnemyRole.SUPPORT ->
            other == EnemyRole.PURSUER || other == EnemyRole.DEFENDER || other == EnemyRole.INTERCEPTOR
        EnemyRole.DEFENDER -> other == EnemyRole.MARKSMAN || other == EnemyRole.SUPPORT
    }
}

internal data class EnemyAiSample(
    val role: EnemyRole,
    val targetSeat: Int,
    val predictionX: Float,
    val predictionY: Float,
    val steeringX: Float,
    val steeringY: Float,
    val dodging: Boolean,
)

internal data class EnemyAiMetrics(
    val decisions: Long,
    val projectileChecks: Long,
    val dodgeAttempts: Long,
    val dodges: Long,
    val interceptionAttempts: Long,
    val interceptions: Long,
    val hostileShots: Long,
    val hostileHits: Long,
    val tacticalNanos: Long,
)

/** Plans between weapon ticks. Pools, work limits and independent deterministic noise keep the
 * planner local. Only observable displacements inform its movement estimates. */
internal class EnemyRoleAi(private val w: World) {
    private val config get() = B.Enemies.RoleAi
    private val profile get() = B.Enemies.RoleAi.Difficulties[w.difficulty.ordinal]
    private val e get() = w.enemies
    private val pl get() = w.players

    private val identity = IntArray(MAX_ENEMIES)
    private val nextDecision = IntArray(MAX_ENEMIES)
    private val targetSeat = IntArray(MAX_ENEMIES) { -1 }
    private val predictionX = FloatArray(MAX_ENEMIES)
    private val predictionY = FloatArray(MAX_ENEMIES)
    private val goalX = FloatArray(MAX_ENEMIES)
    private val goalY = FloatArray(MAX_ENEMIES)
    private val goalVx = FloatArray(MAX_ENEMIES)
    private val goalVy = FloatArray(MAX_ENEMIES)
    private val blend = FloatArray(MAX_ENEMIES)
    private val priorVx = FloatArray(MAX_ENEMIES)
    private val priorVy = FloatArray(MAX_ENEMIES)

    private val aimTarget = IntArray(MAX_ENEMIES) { -1 }
    private val aimAngle = FloatArray(MAX_ENEMIES)
    private val aimUntil = IntArray(MAX_ENEMIES)
    private val evadingUntil = IntArray(MAX_ENEMIES)
    private val interceptSeat = IntArray(MAX_ENEMIES) { -1 }
    private val trackedShot = IntArray(MAX_ENEMIES) { -1 }
    private val trackedUntil = IntArray(MAX_ENEMIES)

    private val playerVx = FloatArray(MAX_PLAYERS)
    private val playerVy = FloatArray(MAX_PLAYERS)

    private val allies = Grid(128f, 0f, 0f, ARENA_W, ARENA_H, MAX_ENEMIES)
    private val allyX = FloatArray(MAX_ENEMIES)
    private val allyY = FloatArray(MAX_ENEMIES)
    private val allyId = IntArray(MAX_ENEMIES)
    private val allyType = IntArray(MAX_ENEMIES)
    private var nextGroup = 0

    private val shots = Grid(112f, 0f, 0f, ARENA_W, ARENA_H, MAX_BULLETS)
    private var shotGridTick = -1
    private var late = 0f
    private var steering = 0f
    private var previousStage = -1
    private var previousDifficulty = -1
    private var active = false

    var vx = 0f
        private set
    var vy = 0f
        private set
    private var left = 0
    private var right = 0
    private var screenAlly = -1
    private var frontAlly = -1
    private var commanderNearby = false
    private var recoveryAlly = -1

    var diagnostics = false
        set(value) {
            if (value && !field) clearMetrics()
            field = value
        }
    private var decisions = 0L
    private var projectileChecks = 0L
    private var dodgeAttempts = 0L
    private var dodges = 0L
    private var interceptionAttempts = 0L
    private var interceptions = 0L
    private var hostileShots = 0L
    private var hostileHits = 0L
    private var tacticalNanos = 0L

    fun reset() {
        identity.fill(0)
        targetSeat.fill(-1)
        playerVx.fill(0f)
        playerVy.fill(0f)
        nextGroup = 0
        shotGridTick = -1
        previousStage = -1
        previousDifficulty = -1
        active = false
        clearMetrics()
    }

    private fun clearMetrics() {
        decisions = 0
        projectileChecks = 0
        dodgeAttempts = 0
        dodges = 0
        interceptionAttempts = 0
        interceptions = 0
        hostileShots = 0
        hostileHits = 0
        tacticalNanos = 0
        trackedShot.fill(-1)
        interceptSeat.fill(-1)
    }

    fun sample(i: Int): EnemyAiSample? {
        if (!diagnostics || i !in 0 until e.count || identity[i] != e.id[i] || targetSeat[i] < 0) return null
        return EnemyAiSample(EnemyRoleCatalog.role(e.type[i]), targetSeat[i], predictionX[i], predictionY[i],
            goalX[i], goalY[i], evadingUntil[i] > w.tick)
    }

    fun metrics() = EnemyAiMetrics(decisions, projectileChecks, dodgeAttempts, dodges, interceptionAttempts,
        interceptions, hostileShots, hostileHits, tacticalNanos)

    fun onShot() { if (diagnostics) hostileShots++ }
    fun onShotHit() { if (diagnostics) hostileHits++ }

    fun onProjectileHit(i: Int, id: Int) {
        if (diagnostics && identity[i] == e.id[i] && trackedShot[i] == id) trackedShot[i] = -1
    }

    fun onContact(i: Int, seat: Int) {
        if (diagnostics && i >= 0 && identity[i] == e.id[i] && interceptSeat[i] == seat) {
            interceptions++
            interceptSeat[i] = -1
        }
    }

    fun begin(enabled: Boolean) {
        active = enabled
        if (!active || e.count == 0) return
        val start = if (diagnostics) System.nanoTime() else 0L
        if (previousStage != w.stage || previousDifficulty != w.difficulty.ordinal) {
            previousStage = w.stage
            previousDifficulty = w.difficulty.ordinal
            late = ((w.stage - 1f) / (CoreRules.STAGE - 1)).coerceIn(0f, 1f)
            steering = profile.coordination + profile.lateCoordinationGain * late
        }
        observePlayers()
        if (profile.coordination > .05f && w.tick >= nextGroup) {
            nextGroup = w.tick + config.groupInterval
            allies.clear()
            for (i in 0 until e.count) {
                if (e.hp[i] <= 0f || Bestiary.of(e.type[i]).boss) continue
                allyId[i] = e.id[i]
                allyType[i] = e.type[i]
                allyX[i] = e.x[i]
                allyY[i] = e.y[i]
                allies.insert(i, allyX[i], allyY[i])
            }
        }
        if (diagnostics) tacticalNanos += System.nanoTime() - start
    }

    private fun observePlayers() {
        for (seat in 0 until w.playerCount) {
            if (!pl.alive(seat)) {
                playerVx[seat] = 0f
                playerVy[seat] = 0f
                continue
            }
            val dx = (pl.x[seat] - pl.prevX[seat]) * TICK_HZ
            val dy = (pl.y[seat] - pl.prevY[seat]) * TICK_HZ
            // A push, pause or remote position correction cannot supply unlimited lead.
            val speed = sqrt(dx * dx + dy * dy)
            val limit = pl.moveSpeed(seat)
            val bounded = if (speed > limit && speed > 1f) limit / speed else 1f
            playerVx[seat] += (dx * bounded - playerVx[seat]) * config.observationResponse
            playerVy[seat] += (dy * bounded - playerVy[seat]) * config.observationResponse
        }
    }

    fun steer(
        i: Int, def: EnemyDef, target: Int, speed: Float, baseX: Float, baseY: Float,
        mayPlan: Boolean, mayDodge: Boolean,
    ) {
        vx = baseX
        vy = baseY
        if (!active || target < 0 || !mayPlan && !mayDodge) {
            if (identity[i] == e.id[i]) {
                targetSeat[i] = -1
                evadingUntil[i] = 0
            }
            return
        }
        val tick = w.tick
        if (identity[i] != e.id[i]) initialize(i, baseX, baseY)
        if (targetSeat[i] >= 0 && targetSeat[i] != target) nextDecision[i] = tick
        if (diagnostics && trackedShot[i] >= 0 && tick > trackedUntil[i]) confirmDodge(i)
        if (tick >= nextDecision[i]) {
            val start = if (diagnostics) System.nanoTime() else 0L
            val role = if (w.tacticalElitesEnabled() && e.elite[i] == Elite.ARMORED) EnemyRole.DEFENDER
                else EnemyRoleCatalog.role(e.type[i])
            val rangeX = pl.x[target] - e.x[i]
            val rangeY = pl.y[target] - e.y[i]
            val distance = sqrt(rangeX * rangeX + rangeY * rangeY).coerceAtLeast(.001f)
            val cadence = if (distance > config.farDistance) profile.farTicks else profile.nearTicks
            nextDecision[i] = tick + (cadence * (1f - (1f - profile.lateIntervalScale) * late)).roundToInt()
            targetSeat[i] = target
            plan(i, def, role, target, distance, rangeX / distance, rangeY / distance, speed, mayPlan)
            if (mayDodge && tick >= evadingUntil[i] && profile.dodgeChance > 0f && w.bullets.count > 0 &&
                unitNoise(e.id[i], tick) < profile.dodgeChance * EnemyRoleCatalog.tuning(role).dodge
            ) tryDodge(i, def.radius, speed, baseX, baseY)
            if (diagnostics) {
                decisions++
                tacticalNanos += System.nanoTime() - start
            }
        }

        if (mayPlan && targetSeat[i] >= 0) {
            val weight = blend[i]
            vx = baseX + (goalVx[i] - baseX) * weight
            vy = baseY + (goalVy[i] - baseY) * weight
        }
        if (mayDodge && w.bullets.count > 0 && tick < evadingUntil[i]) {
            vx += (e.dodgeX[i] * speed - vx) * profile.dodgeSteering
            vy += (e.dodgeY[i] * speed - vy) * profile.dodgeSteering
        }
        if (mayPlan || tick < evadingUntil[i] && mayDodge) {
            val turn = config.turnResponse
            vx = priorVx[i] + (vx - priorVx[i]) * turn
            vy = priorVy[i] + (vy - priorVy[i]) * turn
            val magnitude = vx * vx + vy * vy
            if (magnitude > speed * speed) {
                val scale = speed / sqrt(magnitude)
                vx *= scale
                vy *= scale
            }
            vx = vx.coerceIn((def.radius - e.x[i]) * TICK_HZ, (ARENA_W - def.radius - e.x[i]) * TICK_HZ)
            vy = vy.coerceIn((def.radius - e.y[i]) * TICK_HZ, (ARENA_H - def.radius - e.y[i]) * TICK_HZ)
        }
        priorVx[i] = vx
        priorVy[i] = vy
    }

    private fun initialize(i: Int, baseX: Float, baseY: Float) {
        identity[i] = e.id[i]
        targetSeat[i] = -1
        nextDecision[i] = w.tick + (e.id[i] and Int.MAX_VALUE) % profile.nearTicks
        aimTarget[i] = -1
        aimUntil[i] = 0
        evadingUntil[i] = 0
        trackedShot[i] = -1
        interceptSeat[i] = -1
        priorVx[i] = baseX
        priorVy[i] = baseY
        e.dodgeX[i] = 0f
        e.dodgeY[i] = 0f
    }

    private fun plan(
        i: Int, def: EnemyDef, role: EnemyRole, target: Int, distance: Float, ux: Float, uy: Float,
        speed: Float, mayPlan: Boolean,
    ) {
        val roleTuning = EnemyRoleCatalog.tuning(role)
        val horizon = min(profile.movementLeadSeconds * roleTuning.movementLead * (.68f + late * .32f),
            distance / speed.coerceAtLeast(1f))
        val tx = projectX(target, horizon)
        val ty = projectY(target, horizon)
        predictionX[i] = tx
        predictionY[i] = ty
        goalX[i] = tx
        goalY[i] = ty
        interceptSeat[i] = -1
        if (!mayPlan) return

        val available = distance > def.radius + 22f
        if (available && profile.coordination > .05f) scanAllies(i, target, ux, uy)
        else { left = 0; right = 0; screenAlly = -1; frontAlly = -1; recoveryAlly = -1; commanderNearby = false }
        val side = if (left == right) if (e.id[i] and 1 == 0) 1f else -1f else if (left < right) 1f else -1f
        val formation = if (commanderNearby) (steering * 1.22f).coerceAtMost(1f) else steering
        val lateral = if (available) side * config.formationWidth * roleTuning.lateral * formation *
            ((distance - 32f) / 140f).coerceIn(0f, 1f) else 0f
        val standOff = when {
            def.move == Move.HOVER || def.move == Move.ORBIT -> def.range * roleTuning.preferredRange
            role == EnemyRole.SUPPORT -> config.formationWidth * roleTuning.preferredRange
            else -> 0f
        }
        var x = tx - ux * standOff - uy * lateral
        var y = ty - uy * standOff + ux * lateral
        if (role == EnemyRole.DEFENDER && screenAlly >= 0) {
            val forward = config.formationWidth * .42f
            x = allyX[screenAlly] + ux * forward - uy * lateral
            y = allyY[screenAlly] + uy * forward + ux * lateral
        } else if (frontAlly >= 0 && (role == EnemyRole.SUPPORT || e.elite[i] == Elite.SUPPORT ||
                w.tacticalElitesEnabled() && role == EnemyRole.MARKSMAN && e.elite[frontAlly] == Elite.ARMORED)) {
            // Keep the existing spawn/support effect behind an actual frontline body.
            val behind = config.formationWidth * .68f
            x = allyX[frontAlly] - ux * behind - uy * lateral
            y = allyY[frontAlly] - uy * behind + ux * lateral
        }
        val trait = e.elite[i]
        val withdrawing = trait == Elite.REGENERATOR && e.eliteAidBudget[i] > 0f &&
            e.hp[i] < e.maxHp[i] * .64f && e.eliteRecoveryReceived[i] < e.maxHp[i] * .24f
        if (withdrawing) {
            val retreat = config.formationWidth * 1.15f
            if (frontAlly >= 0) {
                x = allyX[frontAlly] - ux * retreat
                y = allyY[frontAlly] - uy * retreat
            } else {
                x = e.x[i] - ux * retreat - uy * lateral
                y = e.y[i] - uy * retreat + ux * lateral
            }
            if (distance > config.neighborRadius * .80f) heal(i, i)
        } else if (trait == Elite.SUPPORT && recoveryAlly >= 0 && distance > config.neighborRadius * .45f) {
            heal(i, recoveryAlly)
        }
        x = x.coerceIn(def.radius, ARENA_W - def.radius)
        y = y.coerceIn(def.radius, ARENA_H - def.radius)
        goalX[i] = x
        goalY[i] = y
        val dx = x - e.x[i]
        val dy = y - e.y[i]
        val scale = speed / sqrt(dx * dx + dy * dy).coerceAtLeast(22f)
        goalVx[i] = dx * scale
        goalVy[i] = dy * scale
        blend[i] = if (withdrawing) .88f else (formation * roleTuning.steering).coerceIn(0f, 1f)
        if (diagnostics && role == EnemyRole.INTERCEPTOR && horizon > .08f &&
            squared(tx - pl.x[target], ty - pl.y[target]) >= 12f * 12f
        ) {
            interceptionAttempts++
            interceptSeat[i] = target
        }
    }

    private fun scanAllies(i: Int, seat: Int, ux: Float, uy: Float) {
        left = 0
        right = 0
        screenAlly = -1
        frontAlly = -1
        commanderNearby = false
        recoveryAlly = -1
        val tactical = w.tacticalElitesEnabled()
        var candidateWound = .72f
        val x = e.x[i]
        val y = e.y[i]
        val range = config.neighborRadius
        val limit = range * range
        val tx = pl.x[seat]
        val ty = pl.y[seat]
        val ourDistance = squared(tx - x, ty - y)
        var nearestScreen = limit
        var nearestFront = limit
        var checked = 0
        for (row in allies.row(y - range)..allies.row(y + range)) {
            for (col in allies.col(x - range)..allies.col(x + range)) {
                var j = allies.head[row * allies.cols + col]
                while (j >= 0 && checked++ < config.allySampleLimit) {
                    val ally = j
                    j = allies.next[j]
                    if (ally >= e.count || allyId[ally] != e.id[ally] || e.hp[ally] <= 0f || ally == i) continue
                    val dx = allyX[ally] - x
                    val dy = allyY[ally] - y
                    val distance = squared(dx, dy)
                    if (distance > limit) continue
                    if (ux * dy - uy * dx > 0f) left++ else right++
                    val trait = e.elite[ally]
                    if (tactical && trait == Elite.COMMANDER) commanderNearby = true
                    if (tactical && e.elite[i] == Elite.SUPPORT && e.eliteAidBudget[i] > 0f &&
                        e.eliteRecoveryReceived[ally] < e.maxHp[ally] * .24f) {
                        val wound = e.hp[ally] / e.maxHp[ally]
                        if (wound < candidateWound) {
                            candidateWound = wound
                            recoveryAlly = ally
                        }
                    }
                    val allyRole = if (tactical && trait == Elite.ARMORED) EnemyRole.DEFENDER
                        else EnemyRoleCatalog.role(allyType[ally])
                    when (allyRole) {
                        EnemyRole.MARKSMAN, EnemyRole.SUPPORT -> if (distance < nearestScreen) {
                            nearestScreen = distance
                            screenAlly = ally
                        }
                        EnemyRole.PURSUER, EnemyRole.DEFENDER, EnemyRole.INTERCEPTOR, EnemyRole.HEAVY_ASSAULT -> {
                            val priority = if (tactical && trait == Elite.ARMORED) distance * .35f else distance
                            if (priority < nearestFront && squared(tx - allyX[ally], ty - allyY[ally]) < ourDistance) {
                                nearestFront = priority
                                frontAlly = ally
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    /** Both the source and each receiver have a lifetime budget; swapping pool rows preserves them. */
    private fun heal(source: Int, target: Int) {
        if (w.tick < e.eliteAidAt[source] || w.tick < e.eliteAidPulseUntil[target]) return
        val maxHp = e.maxHp[target]
        val room = (maxHp * .24f - e.eliteRecoveryReceived[target]).coerceAtLeast(0f)
        val amount = minOf(e.eliteAidBudget[source], room, maxHp - e.hp[target],
            maxHp * (.045f + profile.coordination * .025f))
        if (amount <= 0f) return
        val cooldown = (config.groupInterval * (6f - 2f * profile.coordination)).roundToInt()
        e.eliteAidAt[source] = w.tick + cooldown.coerceAtLeast(config.groupInterval)
        e.eliteAidBudget[source] -= amount
        e.eliteRecoveryReceived[target] += amount
        e.hp[target] += amount
        e.eliteAidPulseUntil[source] = w.tick + config.groupInterval * 2
        e.eliteAidPulseUntil[target] = w.tick + config.groupInterval * 2
    }

    private fun prepareShots() {
        if (shotGridTick == w.tick) return
        shotGridTick = w.tick
        val b = w.bullets
        shots.clear()
        for (j in 0 until b.count) if (b.life[j] > 0) shots.insert(j, b.x[j], b.y[j])
    }

    private fun tryDodge(i: Int, radius: Float, speed: Float, baseX: Float, baseY: Float) {
        prepareShots()
        val b = w.bullets
        val x = e.x[i]
        val y = e.y[i]
        val sight = profile.projectileSight + late * config.lateSightGain
        val horizon = profile.projectileHorizon
        var earliest = horizon
        var bullet = -1
        var evadeX = 0f
        var evadeY = 0f
        var checks = 0
        for (row in shots.row(y - sight)..shots.row(y + sight)) {
            for (col in shots.col(x - sight)..shots.col(x + sight)) {
                var at = shots.head[row * shots.cols + col]
                var samples = 0
                while (at >= 0 && samples++ < config.projectileCellLimit) {
                    val j = at
                    at = shots.next[j]
                    checks++
                    val dx = b.x[j] - x
                    val dy = b.y[j] - y
                    if (squared(dx, dy) > sight * sight || b.lastHit[j] == e.id[i]) continue
                    val rx = b.vx[j] - baseX
                    val ry = b.vy[j] - baseY
                    val relativeSq = squared(rx, ry)
                    if (relativeSq < 1f) continue
                    val t = -(dx * rx + dy * ry) / relativeSq
                    if (t <= 0f || t >= earliest || t > b.life[j] * TICK_SECONDS) continue
                    val missX = dx + t * rx
                    val missY = dy + t * ry
                    val reach = radius + b.radius[j] + config.projectileClearance
                    val missSq = squared(missX, missY)
                    if (missSq > reach * reach || speed * profile.dodgeSteering * t < (reach - sqrt(missSq)) * .7f) continue
                    val inverse = 1f / sqrt(relativeSq)
                    var nx = -ry * inverse
                    var ny = rx * inverse
                    val side = nx * missX + ny * missY
                    if (side > .01f || side >= -.01f && (e.id[i] and 1) != 0) {
                        nx = -nx
                        ny = -ny
                    }
                    if (!inside(x + nx * reach, y + ny * reach, radius)) {
                        nx = -nx
                        ny = -ny
                        if (!inside(x + nx * reach, y + ny * reach, radius)) continue
                    }
                    earliest = t
                    evadeX = nx
                    evadeY = ny
                    bullet = j
                }
            }
        }
        if (diagnostics) projectileChecks += checks.toLong()
        if (bullet < 0) return
        e.dodgeX[i] = evadeX
        e.dodgeY[i] = evadeY
        evadingUntil[i] = w.tick + config.evadeHoldTicks
        if (diagnostics) {
            dodgeAttempts++
            trackedShot[i] = b.id[bullet]
            trackedUntil[i] = w.tick + ceil(earliest * TICK_HZ).toInt() + 2
        }
    }

    private fun confirmDodge(i: Int) {
        val id = trackedShot[i]
        // A removed shot is inconclusive: it could have hit another target or expired.
        val b = w.bullets
        for (j in 0 until b.count) {
            if (b.id[j] == id && b.life[j] > 0 && b.lastHit[j] != e.id[i]) {
                dodges++
                break
            }
        }
        trackedShot[i] = -1
    }

    fun lockAim(i: Int, target: Int, baseSpeed: Float, until: Int) {
        if (!active || target < 0) return
        if (identity[i] != e.id[i]) initialize(i, 0f, 0f)
        aimAngle[i] = predictShot(i, target, baseSpeed)
        aimTarget[i] = target
        aimUntil[i] = until
    }

    fun lockedAim(i: Int, target: Int): Float =
        if (active && identity[i] == e.id[i] && aimTarget[i] == target && w.tick <= aimUntil[i]) aimAngle[i] else Float.NaN

    fun shotAim(i: Int, target: Int, baseSpeed: Float): Float {
        val locked = lockedAim(i, target)
        return if (locked.isFinite()) locked else predictShot(i, target, baseSpeed)
    }

    fun dashAim(i: Int, target: Int): Float {
        val horizon = if (active) profile.movementLeadSeconds * .75f else 0f
        return atan2(projectY(target, horizon) - e.y[i], projectX(target, horizon) - e.x[i])
    }

    private fun predictShot(i: Int, target: Int, baseSpeed: Float): Float {
        val x = e.x[i]
        val y = e.y[i]
        if (!active) return atan2(pl.y[target] - y, pl.x[target] - x)
        val role = EnemyRoleCatalog.role(e.type[i])
        val rule = EnemyRoleCatalog.tuning(role)
        val reach = sqrt(squared(pl.x[target] - x, pl.y[target] - y))
        val flight = reach / (baseSpeed * w.hostileSpeedScale()).coerceAtLeast(1f)
        val horizon = min(flight, profile.attackLeadSeconds * rule.aimLead)
        val error = (unitNoise(e.id[i], w.tick / 2) * 2f - 1f) * profile.aimErrorRadians * rule.aimScatter
        return atan2(projectY(target, horizon) - y, projectX(target, horizon) - x) + error
    }

    private fun projectX(seat: Int, time: Float) =
        (pl.x[seat] + playerVx[seat] * time).coerceIn(0f, ARENA_W)

    private fun projectY(seat: Int, time: Float) =
        (pl.y[seat] + playerVy[seat] * time).coerceIn(0f, ARENA_H)

    private fun unitNoise(id: Int, tick: Int): Float {
        var mixed = id * 0x1679AB19 xor (tick * 0x045D9F3B)
        mixed = (mixed xor (mixed ushr 16)) * 0x045D9F3B
        return ((mixed xor (mixed ushr 16)) ushr 8) * (1f / 16777216f)
    }

    private fun inside(x: Float, y: Float, radius: Float) =
        x >= radius && x <= ARENA_W - radius && y >= radius && y <= ARENA_H - radius

    private fun squared(x: Float, y: Float) = x * x + y * y
}
