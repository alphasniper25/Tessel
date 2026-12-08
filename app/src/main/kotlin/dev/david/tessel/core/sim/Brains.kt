package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.balance.GameBalance as B

import dev.david.tessel.core.content.Attack
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.CampaignScaling
import dev.david.tessel.core.content.TechniqueKind
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Elite
import dev.david.tessel.core.content.EnemyDef
import dev.david.tessel.core.content.Move
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.min
import kotlin.math.sqrt

private const val TWO_PI = (2 * PI).toFloat()
private const val TURN = 0.12f
private const val KNOCK_DECAY = 0.86f
private val TELL_TICKS = (Balance.TELL_SECONDS * TICK_HZ).toInt()
private val WINDUP_TICKS = (Balance.DASH_WINDUP * TICK_HZ).toInt()
private val DASH_TICKS = (Balance.DASH_SECONDS * TICK_HZ).toInt()
private val RECOVER_TICKS = (Balance.DASH_RECOVER * TICK_HZ).toInt()

// Steps of the charging routine, kept in EnemyPool.mode.
private const val APPROACH = 0
private const val WINDUP = 1
private const val CHARGE = 2
private const val RECOVER = 3

/** Bosses walk down from the top edge to about here before they start. */
private const val BOSS_ENTRY_Y = 170f

/**
 * Movement and attacks for every enemy, one tick at a time. Each type is a
 * mix of a few moves and attacks from its table row; bosses have their own
 * routines below. Nothing here allocates.
 */
internal class Brains(private val w: World) {
    /** Drones alive this tick; the Apiary is shielded while any fly. */
    var escorts = 0
        private set

    private val evasion = ImpossibleEvasion()
    private val leadX=FloatArray(MAX_PLAYERS)
    private val leadY=FloatArray(MAX_PLAYERS)

    // Desired velocity from the last move, read straight after.
    private var dvx = 0f
    private var dvy = 0f

    /** Sets up a body that just appeared. */
    fun prepare(i: Int) {
        val e = w.enemies
        val def = Bestiary.of(e.type[i])
        val rng = w.rng
        if (def.attack != Attack.NONE) e.timer[i] = seconds(def.every * rng.range(0.6f, 1.1f) + 0.8f)
        e.aux[i] = 0f
        when (def.move) {
            Move.HOVER, Move.ORBIT -> e.aux[i] = rng.sign()
            Move.BOUNCE -> {
                // Heads for a random point inside, so it crosses the arena rather than hugging an edge.
                val a = atan2(rng.range(120f, ARENA_H - 120f) - e.y[i], rng.range(200f, ARENA_W - 200f) - e.x[i])
                e.vx[i] = cos(a)
                e.vy[i] = sin(a)
            }
            Move.PARK -> {
                e.vx[i] = rng.range(150f, ARENA_W - 150f)
                e.vy[i] = rng.range(120f, ARENA_H - 120f)
            }
            Move.ESCORT -> e.aux[i] = rng.range(0f, TWO_PI)
            Move.DASH -> e.timer[i] = seconds(rng.range(0.5f, 1.5f))
            Move.BOSS -> {
                e.timer[i] = seconds(1.2f)
                e.modeTicks[i] = 0
            }
            Move.CHASE -> Unit
        }
    }

    /** Type of the enemy whose turn it is, so its shots carry its name. */
    private var shooter = -1

    fun think() {
        val e = w.enemies
        escorts = 0
        for (i in 0 until e.count) if (e.type[i] == Bestiary.DRONE && e.hp[i] > 0f) escorts++

        val baseScale = w.enemySpeedScale()
        val rate = w.attackRate()
        val cleanup=w.cleanupPursuit
        val smart = !cleanup && w.difficulty == Difficulty.IMPOSSIBLE && !w.practice && !w.duel.on
        if (smart){
            evasion.prepare(w)
            val pl=w.players
            for(p in 0 until w.playerCount){
                val cap=pl.moveSpeed(p)*TICK_SECONDS
                leadX[p]=(pl.x[p]-pl.prevX[p]).coerceIn(-cap,cap)*TICK_HZ
                leadY[p]=(pl.y[p]-pl.prevY[p]).coerceIn(-cap,cap)*TICK_HZ
            }
        }
        // Things released this tick wait for the next one.
        val n = e.count
        for (i in 0 until n) {
            if (e.hp[i] <= 0f) continue
            val def = Bestiary.of(e.type[i])
            val scale = baseScale * w.devSpeed[e.type[i]] * (if (e.elite[i] == Elite.FAST) Elite.SPEED else 1f)
            shooter = e.type[i]
            if (e.flash[i] > 0) e.flash[i]--
            val pursuing = !def.boss && w.phase==Phase.CLEAR &&
                (cleanup || e.type[i]==Bestiary.DRIFTER)
            // Recover a stranded body before choosing its approach direction.
            if(pursuing && !inside(i,def.radius)){
                keepIn(i,def.radius)
                e.prevX[i]=e.x[i];e.prevY[i]=e.y[i]
            }
            val target = w.nearestPlayer(e.x[i], e.y[i],visibleOnly=true)
            dvx = 0f
            dvy = 0f
            // A boss borrowed by the Core may be in its bubble, or flying back to it.
            if (e.elite[i] == Elite.TETHERED && w.core.tend(i)) continue
            if(pursuing){
                // If every pilot is cloaked, approach a living pilot for cleanup
                // without granting the shooting AI a visible target.
                val approach=if(target>=0)target else w.nearestPlayer(e.x[i],e.y[i])
                chase(i,approach,maxOf(165f,def.speed*scale))
            } else when (def.move) {
                Move.CHASE -> chase(i, target, def.speed * scale)
                Move.BOUNCE -> bounce(i, def, def.speed * scale)
                Move.HOVER -> hover(i, def, target, def.speed * scale)
                Move.ORBIT -> orbit(i, def, target, def.speed * scale)
                Move.DASH -> dash(i, def, target, def.speed * scale, rate)
                Move.PARK -> park(i, target, def.speed * scale)
                Move.ESCORT -> escort(i, def, target, def.speed * scale)
                Move.BOSS -> boss(i, def, target, scale, rate)
            }
            val mobileBoss=def.boss && e.signal[i]==0 && w.stage>=15 && e.mode[i]>0 && e.type[i] in mobileBossTypes && e.elite[i]!=Elite.TETHERED
            if (smart && !pursuing && w.bullets.count > 0 && (!def.boss || mobileBoss) && def.move != Move.PARK &&
                (def.move != Move.DASH || e.mode[i] == APPROACH) && inside(i, def.radius)) {
                evasion.steer(w,i,dvx,dvy,def.radius)
                if (e.dodgeX[i] != 0f || e.dodgeY[i] != 0f) {
                    val blend = evasion.steering
                    val speed = def.speed * scale * if(mobileBoss) 1f+w.stage/50f else 1f
                    dvx = dvx * (1f - blend) + e.dodgeX[i] * speed * blend
                    dvy = dvy * (1f - blend) + e.dodgeY[i] * speed * blend
                    val reach = def.radius
                    dvx = dvx.coerceIn((reach-e.x[i])*TICK_HZ,(ARENA_W-reach-e.x[i])*TICK_HZ)
                    dvy = dvy.coerceIn((reach-e.y[i])*TICK_HZ,(ARENA_H-reach-e.y[i])*TICK_HZ)
                }
            } else {
                e.dodgeX[i]=0f
                e.dodgeY[i]=0f
            }
            e.x[i] += (dvx + e.kx[i]) * TICK_SECONDS
            e.y[i] += (dvy + e.ky[i]) * TICK_SECONDS
            if (w.phase == Phase.CLEAR && !def.boss || def.boss && e.mode[i]!=0) keepIn(i,def.radius)
            e.kx[i] *= KNOCK_DECAY
            e.ky[i] *= KNOCK_DECAY
            if(def.trailEvery>0 && (w.tick+e.id[i]) % def.trailEvery==0 && inside(i,0f)) {
                // Stationary pooled projectiles, using the existing spawn protocol and expiry.
                w.spawnHostile(e.prevX[i], e.prevY[i], 0f, 0f, shooter)
            }

            val locked = def.move == Move.DASH && e.mode[i] != APPROACH
            if (def.faces && !locked && def.move != Move.BOSS && target >= 0) {
                e.angle[i] = turn(e.angle[i], angleTo(i, target), TURN)
            } else if (def.spin != 0f && e.signal[i]==0) {
                e.angle[i] = wrap(e.angle[i] + def.spin * TICK_SECONDS)
            }

            if (def.attack != Attack.NONE && def.move != Move.BOSS) attack(i, def, target, rate)
        }
    }

    /** What a body leaves behind when it breaks. */
    fun died(j: Int) {
        val e = w.enemies
        val def = Bestiary.of(e.type[j])
        shooter = e.type[j]
        val x = e.x[j]
        val y = e.y[j]
        if (def.child >= 0 && def.children > 0 && def.attack != Attack.SPAWN && !def.boss) {
            val start = w.rng.range(0f, TWO_PI)
            for (k in 0 until def.children) {
                val a = start + k * TWO_PI / def.children
                val c = w.spawnEnemy(def.child, x + cos(a) * def.radius * 0.5f, y + sin(a) * def.radius * 0.5f)
                if (c >= 0) {
                    e.kx[c] = cos(a) * 200f
                    e.ky[c] = sin(a) * 200f
                }
            }
        }
        if (def.deathRing > 0) ring(x, y, def.deathRing, w.rng.range(0f, TWO_PI), 160f, def.radius)
        when (e.elite[j]) {
            Elite.SPLITTING -> {
                val start = w.rng.range(0f, TWO_PI)
                for (k in 0 until 3) {
                    val a = start + k * TWO_PI / 3f
                    val c = w.spawnEnemy(Bestiary.PIP, x + cos(a) * def.radius * 0.5f, y + sin(a) * def.radius * 0.5f)
                    if (c >= 0) {
                        e.kx[c] = cos(a) * 220f
                        e.ky[c] = sin(a) * 220f
                    }
                }
            }
            Elite.BURSTING -> ring(x, y, 8, w.rng.range(0f, TWO_PI), 160f, def.radius)
        }
    }

    private fun chase(i: Int, target: Int, speed: Float) {
        if (target < 0) return
        val e = w.enemies
        val dx = w.players.x[target] - e.x[i]
        val dy = w.players.y[target] - e.y[i]
        val d = sqrt(dx * dx + dy * dy)
        if (d < 0.001f) return
        dvx = dx / d * speed
        dvy = dy / d * speed
    }

    private fun bounce(i: Int, def: EnemyDef, speed: Float) {
        val e = w.enemies
        val r = def.radius
        if (e.x[i] < r && e.vx[i] < 0f || e.x[i] > ARENA_W - r && e.vx[i] > 0f) e.vx[i] = -e.vx[i]
        if (e.y[i] < r && e.vy[i] < 0f || e.y[i] > ARENA_H - r && e.vy[i] > 0f) e.vy[i] = -e.vy[i]
        dvx = e.vx[i] * speed
        dvy = e.vy[i] * speed
    }

    private fun hover(i: Int, def: EnemyDef, target: Int, speed: Float) {
        if (target < 0) return
        val e = w.enemies
        val dx = w.players.x[target] - e.x[i]
        val dy = w.players.y[target] - e.y[i]
        val d = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
        val ux = dx / d
        val uy = dy / d
        if (!inside(i, def.radius)) {
            dvx = ux * speed
            dvy = uy * speed
            return
        }
        when {
            d > def.range * B.Enemies.Movement.hoverApproach -> {
                dvx = ux * speed
                dvy = uy * speed
            }
            d < def.range * B.Enemies.Movement.hoverRetreat -> {
                dvx = -ux * speed * B.Enemies.Movement.hoverRetreatSpeed
                dvy = -uy * speed * B.Enemies.Movement.hoverRetreatSpeed
            }
            else -> {
                // Sidestep around the player, turning back at the walls.
                val side = e.aux[i]
                dvx = -uy * side * speed * B.Enemies.Movement.hoverStrafeSpeed
                dvy = ux * side * speed * B.Enemies.Movement.hoverStrafeSpeed
                val nx = e.x[i] + dvx * TICK_SECONDS
                val ny = e.y[i] + dvy * TICK_SECONDS
                val r = def.radius
                if (nx < r || nx > ARENA_W - r || ny < r || ny > ARENA_H - r) {
                    e.aux[i] = -side
                    dvx = -dvx
                    dvy = -dvy
                }
            }
        }
        keepIn(i, def.radius)
    }

    private fun orbit(i: Int, def: EnemyDef, target: Int, speed: Float) {
        if (target < 0) return
        val e = w.enemies
        val tx = w.players.x[target]
        val ty = w.players.y[target]
        val a = atan2(e.y[i] - ty, e.x[i] - tx) + e.aux[i] * 0.45f
        seek(i, (tx + cos(a)*def.range).coerceIn(def.radius,ARENA_W-def.radius),
            (ty + sin(a)*def.range).coerceIn(def.radius,ARENA_H-def.radius),speed)
        if (inside(i, def.radius)) keepIn(i, def.radius)
    }

    private fun dash(i: Int, def: EnemyDef, target: Int, speed: Float, rate: Float) {
        val e = w.enemies
        e.modeTicks[i]++
        when (e.mode[i]) {
            APPROACH -> {
                chase(i, target, speed)
                e.cue[i] = 0f
                if (e.timer[i] > 0) e.timer[i]--
                if (target < 0 || e.timer[i] > 0 || !inside(i, def.radius)) return
                val dx = w.players.x[target] - e.x[i]
                val dy = w.players.y[target] - e.y[i]
                if (dx * dx + dy * dy > def.range * def.range) return
                e.angle[i] = atan2(dy, dx)
                enter(i, if(w.difficulty==Difficulty.IMPOSSIBLE) CHARGE else WINDUP)
            }
            WINDUP -> {
                val windup = if(w.difficulty==Difficulty.HARD) WINDUP_TICKS*3/4 else WINDUP_TICKS
                e.cue[i] = e.modeTicks[i] / windup.toFloat()
                if (e.modeTicks[i] >= windup) enter(i, CHARGE)
            }
            CHARGE -> {
                e.cue[i] = 0f
                val s = Balance.DASH_SPEED * w.enemySpeedScale()
                dvx = cos(e.angle[i]) * s
                dvy = sin(e.angle[i]) * s
                if (e.modeTicks[i] >= DASH_TICKS || !inside(i, -def.radius)) enter(i, RECOVER)
            }
            RECOVER -> {
                chase(i, target, speed * 0.35f)
                if (e.modeTicks[i] >= RECOVER_TICKS) {
                    enter(i, APPROACH)
                    e.timer[i] = seconds(1.3f / rate)
                }
            }
        }
    }

    private fun park(i: Int, target: Int, speed: Float) {
        val e = w.enemies
        if (e.mode[i] == 0) {
            seek(i, e.vx[i], e.vy[i], speed)
            val dx = e.vx[i] - e.x[i]
            val dy = e.vy[i] - e.y[i]
            if (dx * dx + dy * dy < 36f) e.mode[i] = 1
        } else {
            // Settled, but still creeping toward the nearest player so it cannot be left behind forever.
            chase(i, target, speed * 0.15f)
        }
    }

    private fun escort(i: Int, def: EnemyDef, target: Int, speed: Float) {
        val b = w.boss
        if (b < 0) {
            chase(i, target, speed)
            return
        }
        val e = w.enemies
        val bx = e.x[b]
        val by = e.y[b]
        val a = atan2(e.y[i] - by, e.x[i] - bx) + 0.5f
        val reach = Bestiary.of(e.type[b]).radius + def.range * 0.5f + 30f * sin(e.aux[i] + w.tick * 0.03f)
        seek(i, bx + cos(a) * reach, by + sin(a) * reach, speed)
    }

    private fun attack(i: Int, def: EnemyDef, target: Int, rate: Float) {
        val e = w.enemies
        if (e.type[i]==Bestiary.DRONE && e.signal[i]==EncounterDirector.BROOD && e.pattern[i]!=0){
            if(target<0 || !inside(i,0f)){e.cue[i]=0f;return}
            val pace=BossCombatTempo.of(w.difficulty)
            val phase=e.battlePhase[i].coerceIn(1,3)
            if(e.timer[i]>0)e.timer[i]--
            e.cue[i]=if(e.timer[i]<18)1f-e.timer[i]/18f else 0f
            if(e.timer[i]>0)return
            e.timer[i]=(pace.broodDroneVolleyTicks(phase)*w.rng.range(.88f,1.12f)).toInt().coerceAtLeast(22)
            e.cue[i]=0f
            // Leave room for the queen and other emitters in the fixed hostile pool.
            val n=pace.broodDroneShots(phase)
            if(w.hostile.count+n<=MAX_HOSTILE-48)
                fan(e.x[i],e.y[i],shotAim(i,target,def.shotSpeed),n,.18f,def.shotSpeed,def.radius)
            return
        }
        if (target < 0 || !inside(i, 0f) || def.move == Move.PARK && e.mode[i] == 0) {
            e.cue[i] = 0f
            return
        }
        if (e.timer[i] > 0) e.timer[i]--
        val tells = def.attack != Attack.SPIRAL
        e.cue[i] = if (tells && e.timer[i] < TELL_TICKS) 1f - e.timer[i] / TELL_TICKS.toFloat() else 0f
        if (e.timer[i] > 0) return
        e.timer[i] = seconds(def.every / rate * w.rng.range(0.85f, 1.15f))
        e.cue[i] = 0f
        val x = e.x[i]
        val y = e.y[i]
        val r = def.radius
        when (def.attack) {
            Attack.AIMED, Attack.FAN -> fan(x, y, shotAim(i,target,def.shotSpeed), def.shots, def.spread, def.shotSpeed, r)
            Attack.RING -> {
                ring(x, y, def.shots, e.aux[i], def.shotSpeed, r)
                e.aux[i] += 0.31f
            }
            Attack.SPIRAL -> {
                ring(x, y, def.shots, e.angle[i], def.shotSpeed, r)
            }
            Attack.SPAWN -> {
                if (e.aux[i] < def.children && w.enemies.count < MAX_ENEMIES - 20) {
                    val a = w.rng.range(0f, TWO_PI)
                    val c = w.spawnEnemy(def.child, x + cos(a) * r, y + sin(a) * r)
                    if (c >= 0) {
                        e.kx[c] = cos(a) * 160f
                        e.ky[c] = sin(a) * 160f
                    }
                    e.aux[i] += 1f
                }
            }
            Attack.NONE -> Unit
        }
    }

    private fun shotAim(i:Int,target:Int,baseSpeed:Float):Float {
        if(w.difficulty!=Difficulty.IMPOSSIBLE || w.practice || w.duel.on) return angleTo(i,target)
        val pl=w.players
        val x=pl.x[target]-w.enemies.x[i]
        val y=pl.y[target]-w.enemies.y[i]
        val flight=sqrt(x*x+y*y)/(baseSpeed*w.hostileSpeedScale()).coerceAtLeast(1f)
        val frames=min(flight,evasion.aimLead)*TICK_HZ
        return atan2(y+(pl.y[target]-pl.prevY[target])*frames,x+(pl.x[target]-pl.prevX[target])*frames)
    }

    // Bosses. Each walks in from the top, then runs its routine in three
    // phases: above two thirds of its health, above one third, and the rest.

    private fun boss(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float) {
        val e = w.enemies
        if (e.mode[i] == 0) {
            dvy = B.Enemies.Phases.entrySpeed * 1.35f
            if (e.y[i] >= BOSS_ENTRY_Y) enter(i, if(e.type[i]==Bestiary.GYRE && e.elite[i]!=Elite.TETHERED) 2 else 1)
            return
        }
        e.modeTicks[i]++
        if(e.type[i]==Bestiary.GYRE && e.mode[i]==1 && e.elite[i]==Elite.TETHERED){
            gyre(i,def,target,scale,rate,1)
            return
        }
        if(e.type[i]==Bestiary.CORE && e.mode[i]==2){
            core(i,def,target,scale,rate)
            return
        }
        val phase = e.battlePhase[i]
        if (e.phaseTicks[i] < Int.MAX_VALUE) e.phaseTicks[i]++
        if (e.phaseTicks[i]==1) e.timer[i] = minOf(e.timer[i],TELL_TICKS)
        if(w.encounters.think(i,target,scale)) return
        // Each phase has a readable opening even when a team reaches its damage gate immediately.
        if (e.phaseTicks[i]==TELL_TICKS && target>=0) {
            val aim=angleTo(i,target)
            val x=e.x[i];val y=e.y[i];val radius=def.radius
            when(e.type[i]){
                Bestiary.HEXARCH -> ring(x,y,6,aim+HALF_PI/3,170f+phase*12,radius)
                Bestiary.LANCER -> for(sign in intArrayOf(-1,1))fan(x,y,aim+sign*.44f,phase,.13f,190f,radius)
                Bestiary.APIARY -> fan(x,y,aim,1+2*phase,.22f,150f,radius)
                Bestiary.GYRE -> ring(x,y,phase+2,e.angle[i]+HALF_PI,160f,radius)
                Bestiary.RAMPART -> fan(x,y,aim,3+2*phase,.28f,125f,radius)
                Bestiary.PENDULUM -> for(side in intArrayOf(-1,1))fan(x,y,aim+side*HALF_PI,phase+1,.18f,180f,radius)
                Bestiary.LATTICE -> ring(x,y,4,if(phase%2==0)HALF_PI/2 else 0f,200f,radius)
                Bestiary.SOWER -> ring(x,y,4+phase*2,aim+.25f,80f,radius)
                Bestiary.CORE -> fan(x,y,aim,1+2*phase,.16f,200f,radius)
            }
        }
        when (e.type[i]) {
            Bestiary.HEXARCH -> hexarch(i, def, target, scale, rate, phase)
            Bestiary.LANCER -> lancer(i, def, target, scale, rate, phase)
            Bestiary.APIARY -> apiary(i, def, target, scale, rate, phase)
            Bestiary.GYRE -> gyre(i, def, target, scale, rate, phase)
            Bestiary.RAMPART -> rampart(i, def, target, scale, rate, phase)
            Bestiary.PENDULUM -> {
                var twin=false
                if(w.stage==CampaignScaling.TWIN_STAGE && e.elite[i]!=Elite.TETHERED)for(j in 0 until e.count)if(j!=i && e.type[j]==Bestiary.PENDULUM && e.hp[j]>0f){twin=true;break}
                pendulum(i, def, target, scale, rate*(if(twin)CampaignScaling.TWIN_FIRE_SHARE else 1f), phase,twin)
            }
            Bestiary.LATTICE -> lattice(i, def, target, scale, rate, phase)
            Bestiary.SOWER -> sower(i, def, target, scale, rate, phase)
            Bestiary.CORE -> core(i, def, target, scale, rate)
        }
        val charging = e.type[i] == Bestiary.LANCER && e.mode[i] == LANCE_CHARGE
        val setPiece=e.type[i]==Bestiary.GYRE && e.mode[i]==1 ||
            e.type[i]==Bestiary.CORE && e.mode[i]==2
        if (!charging && !setPiece && target>=0 && e.type[i]!=Bestiary.LANCER) {
            val a=angleTo(i,target)
            val direction=if ((w.tick/100+e.id[i])%2==0) 1f else -1f
            val v=B.Enemies.Phases.strafeSpeed*(.7f+.3f*phase)*direction
            dvx-=sin(a)*v
            dvy+=cos(a)*v
        }
        if(e.phaseTicks[i] in 1 until TELL_TICKS) e.cue[i]=maxOf(e.cue[i],e.phaseTicks[i]/TELL_TICKS.toFloat())
        if(e.type[i]==Bestiary.LATTICE && phase>=2) {
            val beat=(e.phaseTicks[i]-1) % (if(phase==2) 300 else 210)
            if(beat in 1..TELL_TICKS) e.cue[i]=beat/TELL_TICKS.toFloat()
            if(beat==TELL_TICKS){
                ring(e.x[i],e.y[i],4,e.angle[i]+HALF_PI/2,135f,def.radius)
                blink(i,def.radius)
            }
        }
        // In late co-op, cover the other pilots too. Stagger the pairs and leave an open lane.
        if(w.difficulty==Difficulty.IMPOSSIBLE && w.stage>=15 && w.playerCount>1 && !setPiece && !charging){
            val interval=(185-w.stage-phase*12).coerceAtLeast(85)
            if(e.phaseTicks[i]%interval==TELL_TICKS && target>=0){
                for(p in 0 until w.playerCount)if(p!=target && w.players.alive(p) && !w.players.activeKind(p,TechniqueKind.STEALTH)){
                    val a=shotAim(i,p,200f);val space=.23f
                    shoot(e.x[i],e.y[i],a-space,200f,def.radius)
                    shoot(e.x[i],e.y[i],a+space,200f,def.radius)
                }
            }
        }
        if(e.type[i]==Bestiary.PENDULUM){
            val beat=if(phase<2)0 else (e.phaseTicks[i]+(if(w.stage==30 && e.id[i]%2==0)130 else 0))%(if(phase==2)330 else 250)
            e.cue[i]=when(beat){
                in 81..125 -> .52f+(beat-81)*.24f/44f
                in 126..168 -> .80f+(beat-126)*.20f/42f
                else -> e.cue[i]*.48f
            }
            if(e.cue[i]>=.79f)for(p in 0 until w.playerCount)if(!w.remote[p] && w.players.alive(p)){
                val dx=w.players.x[p]-e.x[i];val dy=w.players.y[p]-e.y[i]
                val push=PendulumWave.displacement(e.cue[i],dx,dy)
                val r=Balance.PLAYER_RADIUS
                w.players.x[p]=(w.players.x[p]+dx*push).coerceIn(r,ARENA_W-r)
                w.players.y[p]=(w.players.y[p]+dy*push).coerceIn(r,ARENA_H-r)
            }
        }
        if(e.type[i]==Bestiary.RAMPART){
            val beat=RampartCast.beat(e.phaseTicks[i],phase)
            if(beat in 1..RampartCast.WARNING){
                dvx=0f;dvy=0f;e.kx[i]=0f;e.ky[i]=0f
                e.cue[i]=.55f+.45f*beat/RampartCast.WARNING
                if(beat==RampartCast.WARNING){
                    for(port in 0 until RampartCast.PORTS){
                        ring(RampartCast.x(e.x[i],port),RampartCast.y(e.y[i],port),
                            4+phase,port*.35f,135f,8f)
                    }
                }
            }else e.cue[i]*=.48f
        }
        if (!charging) keepIn(i, def.radius)
    }

    /** Pick the safest of four bounded landing positions. Never blink onto a player. */
    private fun blink(i:Int,r:Float) {
        val e=w.enemies
        val reach=B.Enemies.Phases.blinkDistance
        var bx=e.x[i]; var by=e.y[i]; var best=0f
        for(k in 0..3) {
            val a=(k+.5f)*HALF_PI
            val x=(e.x[i]+cos(a)*reach).coerceIn(r,ARENA_W-r)
            val y=(e.y[i]+sin(a)*reach).coerceIn(r,ARENA_H-r)
            if (kotlin.math.abs(x-e.x[i])+kotlin.math.abs(y-e.y[i])<reach*.5f) continue
            var safe=Float.MAX_VALUE
            for(p in 0 until w.playerCount) if(w.players.alive(p)) {
                val dx=x-w.players.x[p]; val dy=y-w.players.y[p]
                safe=minOf(safe,dx*dx+dy*dy)
            }
            if(safe>best){best=safe;bx=x;by=y}
        }
        if(best>(r+95f)*(r+95f)){
            e.x[i]=bx;e.prevX[i]=bx;e.y[i]=by;e.prevY[i]=by
        }
    }

    /** Slow to chase in its first form; in its second it sits in the middle of its bubbles. */
    private fun core(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float) {
        val e = w.enemies
        when (e.mode[i]) {
            1 -> chase(i, target, def.speed * scale * (2.1f+.20f*w.difficulty.ordinal+.18f*(e.battlePhase[i]-1)))
            else -> seek(i, ARENA_W / 2f, ARENA_H / 2f, def.speed * 2.5f)
        }
        w.core.think(i, rate)
    }

    /** Rings of shots with a gap to slip through; calls in help from the second phase. */
    private fun hexarch(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int) {
        val e = w.enemies
        chase(i, target, def.speed * scale * 0.6f)
        if (e.timer[i] > 0) e.timer[i]--
        e.cue[i] = if (e.timer[i] < TELL_TICKS) 1f - e.timer[i] / TELL_TICKS.toFloat() else 0f
        if (e.timer[i] <= 0) {
            val every = when (phase) {
                1 -> B.Enemies.BossPatterns.Hexarch.firstInterval
                2 -> B.Enemies.BossPatterns.Hexarch.secondInterval
                else -> B.Enemies.BossPatterns.Hexarch.lastInterval
            }
            e.timer[i] = seconds(every / rate)
            val count = B.Enemies.BossPatterns.Hexarch.ringCount
            val gap = B.Enemies.BossPatterns.Hexarch.gapSize
            val skip = w.rng.int(0, count - 1)
            val turnBy = if (phase == 3 && e.modeTicks[i] / 120 % 2 == 1) -0.4f else 0.4f
            e.aux[i] += turnBy
            val speed = if (phase == 3) B.Enemies.BossPatterns.Hexarch.lateSpeed else B.Enemies.BossPatterns.Hexarch.shotSpeed
            for (k in 0 until count) {
                if ((k - skip + count) % count < gap) continue
                shoot(e.x[i], e.y[i], e.aux[i] + k * TWO_PI / count, speed, def.radius)
            }
        }
        if (phase >= 2 && e.modeTicks[i] % seconds(B.Enemies.BossPatterns.Hexarch.reinforcementSeconds) == 0) {
            val helpers = if (phase == 3) 4 else 3
            for (k in 0 until helpers) {
                val a = w.rng.range(0f, TWO_PI)
                w.spawnEnemy(Bestiary.DOT, e.x[i] + cos(a) * def.radius, e.y[i] + sin(a) * def.radius)
            }
            if (phase == 3) w.spawnEnemy(Bestiary.SLAB, e.x[i], e.y[i] + def.radius)
        }
    }

    /** Hangs back firing fans, then aims a line and charges the length of the arena. */
    private fun lancer(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int) {
        val e = w.enemies
        when (e.mode[i]) {
            LANCE_HOVER -> {
                e.cue[i] = 0f
                if (target >= 0) {
                    val dx = w.players.x[target] - e.x[i]
                    val dy = w.players.y[target] - e.y[i]
                    val d = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
                    val speed = def.speed * scale
                    val toward = if (d > B.Enemies.BossPatterns.Lancer.hoverOuter) 1f else if (d < B.Enemies.BossPatterns.Lancer.hoverInner) -1f else 0f
                    dvx = dx / d * speed * toward - dy / d * speed * 0.5f
                    dvy = dy / d * speed * toward + dx / d * speed * 0.5f
                    e.angle[i] = turn(e.angle[i], atan2(dy, dx), TURN)
                }
                if (e.timer[i] > 0) e.timer[i]--
                if (e.timer[i] <= 0 && target >= 0) {
                    e.timer[i] = seconds(1f / rate)
                    fan(e.x[i], e.y[i], e.angle[i], if(phase==1)3 else 5, B.Enemies.BossPatterns.Lancer.fanSpread, B.Enemies.BossPatterns.Lancer.shotSpeed, def.radius)
                }
                if (e.modeTicks[i] >= seconds(B.Enemies.BossPatterns.Lancer.hoverSeconds) && target >= 0) {
                    e.angle[i] = angleTo(i, target)
                    enter(i, LANCE_WINDUP)
                }
            }
            LANCE_WINDUP -> {
                val windup = seconds((if (phase == 3) B.Enemies.BossPatterns.Lancer.lateWindup else B.Enemies.BossPatterns.Lancer.windup) * when(w.difficulty){Difficulty.IMPOSSIBLE -> .6f; Difficulty.HARD -> .75f; else -> 1f})
                e.cue[i] = e.modeTicks[i] / windup.toFloat()
                if (e.modeTicks[i] >= windup) enter(i, LANCE_CHARGE)
            }
            LANCE_CHARGE -> {
                e.cue[i] = 0f
                dvx = cos(e.angle[i]) * B.Enemies.BossPatterns.Lancer.chargeSpeed
                dvy = sin(e.angle[i]) * B.Enemies.BossPatterns.Lancer.chargeSpeed
                val r = def.radius
                val hitWall = e.x[i] <= r || e.x[i] >= ARENA_W - r || e.y[i] <= r || e.y[i] >= ARENA_H - r
                if ((hitWall && e.modeTicks[i] > 8) || e.modeTicks[i] >= seconds(B.Enemies.BossPatterns.Lancer.chargeSeconds)) {
                    dvx = 0f
                    dvy = 0f
                    keepIn(i, r)
                    if (phase >= 2) ring(e.x[i], e.y[i], 10, w.rng.range(0f, TWO_PI), B.Enemies.BossPatterns.Lancer.ringSpeed, r)
                    e.aux[i] += 1f
                    if (phase == 3 && e.aux[i] < 3f && target >= 0) {
                        e.angle[i] = angleTo(i, target)
                        enter(i, LANCE_WINDUP)
                    } else {
                        e.aux[i] = 0f
                        e.timer[i] = seconds(B.Enemies.BossPatterns.Lancer.recoverySeconds)
                        enter(i, LANCE_HOVER)
                    }
                }
            }
        }
    }

    /** Releases drones that shield it, and fires fans; rings as well at the end. */
    private fun apiary(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int) {
        val e = w.enemies
        chase(i, target, def.speed * scale)
        val wave = seconds(if (phase == 1) B.Enemies.BossPatterns.Apiary.firstWaveSeconds else B.Enemies.BossPatterns.Apiary.laterWaveSeconds)
        if (e.modeTicks[i] % wave == seconds(1f) && escorts < 10) {
            val n = minOf(3+phase,10-escorts)
            for (k in 0 until n) {
                val a = k * TWO_PI / n
                w.spawnEnemy(Bestiary.DRONE, e.x[i] + cos(a) * def.radius, e.y[i] + sin(a) * def.radius)
            }
        }
        if (e.timer[i] > 0) e.timer[i]--
        e.cue[i] = if (e.timer[i] < TELL_TICKS) 1f - e.timer[i] / TELL_TICKS.toFloat() else 0f
        if (e.timer[i] <= 0 && target >= 0) {
            e.timer[i] = seconds(B.Enemies.BossPatterns.Apiary.volleySeconds / rate)
            if (phase == 3 && e.aux[i] >= 1f) {
                ring(e.x[i], e.y[i], 14, w.rng.range(0f, TWO_PI), B.Enemies.BossPatterns.Apiary.ringSpeed, def.radius)
                e.aux[i] = 0f
            } else {
                fan(e.x[i], e.y[i], angleTo(i, target), 5, B.Enemies.BossPatterns.Apiary.fanSpread, B.Enemies.BossPatterns.Apiary.fanSpeed, def.radius)
                e.aux[i] += 1f
            }
        }
    }

    /** Sits in the middle and turns out spiral arms that reverse every few seconds. */
    private fun gyre(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int) {
        val e = w.enemies
        if (e.mode[i] == 1) {
            seek(i, ARENA_W / 2f, ARENA_H / 2f, def.speed * scale * 1.5f)
            val dx = ARENA_W / 2f - e.x[i]
            val dy = ARENA_H / 2f - e.y[i]
            if (dx * dx + dy * dy < 100f) enter(i, 2)
            return
        }
        chase(i, target, def.speed * scale)
        // Direction flips every 4.5 seconds; the spiral angle lives in aux.
        val dir = if (e.modeTicks[i] / seconds(B.Enemies.BossPatterns.Gyre.turnSeconds) % 2 == 0) 1f else -1f
        e.angle[i] = wrap(e.angle[i] + dir * 0.9f * TICK_SECONDS)
        if (e.timer[i] > 0) e.timer[i]--
        if (e.timer[i] <= 0) {
            e.timer[i] = seconds(B.Enemies.BossPatterns.Gyre.volleySeconds / rate)
            e.aux[i] += dir * B.Enemies.BossPatterns.Gyre.angularStep
            ring(e.x[i], e.y[i], phase + 2, e.aux[i], B.Enemies.BossPatterns.Gyre.ringSpeed, def.radius)
        }
        if (phase == 3 && target >= 0 && e.modeTicks[i] % seconds(B.Enemies.BossPatterns.Gyre.fanSeconds) == 0) {
            fan(e.x[i], e.y[i], angleTo(i, target), 3, 0.2f, B.Enemies.BossPatterns.Gyre.fanSpeed, def.radius)
        }
    }

    /** Walls of shots from the top, and from the left in the later phases, each with a gap to slip through. */
    private fun rampart(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int) {
        val e = w.enemies
        chase(i, target, def.speed * scale * 0.5f)
        if (e.timer[i] > 0) e.timer[i]--
        e.cue[i] = if (e.timer[i] < TELL_TICKS) 1f - e.timer[i] / TELL_TICKS.toFloat() else 0f
        if (e.timer[i] > 0) return
        e.timer[i] = seconds((if (phase == 1) B.Enemies.BossPatterns.Rampart.firstInterval else if (phase == 2) B.Enemies.BossPatterns.Rampart.secondInterval else B.Enemies.BossPatterns.Rampart.lastInterval) / rate)
        e.aux[i] += 1f
        val fromTop = phase != 2 || e.aux[i].toInt() % 2 == 0
        val fromSide = phase >= 2
        if (fromTop) {
            val slots = B.Enemies.BossPatterns.Rampart.topColumns
            val gap = w.rng.int(0, slots - B.Enemies.BossPatterns.Rampart.topGap - 1)
            for (k in 0 until slots) {
                if (k - gap in 0 until B.Enemies.BossPatterns.Rampart.topGap) continue
                w.spawnHostile((k + 0.5f) * ARENA_W / slots, 0f, HALF_PI, B.Enemies.BossPatterns.Rampart.wallSpeed, shooter)
            }
        }
        if (fromSide) {
            val slots = B.Enemies.BossPatterns.Rampart.sideRows
            val gap = w.rng.int(0, slots - B.Enemies.BossPatterns.Rampart.sideGap - 1)
            for (k in 0 until slots) {
                if (k - gap in 0 until B.Enemies.BossPatterns.Rampart.sideGap) continue
                w.spawnHostile(0f, (k + 0.5f) * ARENA_H / slots, 0f, B.Enemies.BossPatterns.Rampart.wallSpeed, shooter)
            }
        }
    }

    /** Circles the arena, firing at the player on the way past; faster and wider with each phase. */
    private fun pendulum(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int, twin: Boolean) {
        val e = w.enemies
        val turn = (if (phase == 1) 0.5f else if (phase == 2) 0.8f else 1.1f) * TICK_SECONDS
        val dir = if (e.modeTicks[i] / seconds(B.Enemies.BossPatterns.Pendulum.reverseSeconds) % 2 == 0) 1f else -1f
        e.aux[i] = wrap(e.aux[i] + dir * turn)
        seek(i, ARENA_W / 2f + cos(e.aux[i]) * 520f, ARENA_H / 2f + sin(e.aux[i]) * 230f, def.speed * scale * 1.8f)
        if (e.timer[i] > 0) e.timer[i]--
        e.cue[i] = if (e.timer[i] < TELL_TICKS) 1f - e.timer[i] / TELL_TICKS.toFloat() else 0f
        if (e.timer[i] <= 0 && target >= 0) {
            e.timer[i] = seconds(B.Enemies.BossPatterns.Pendulum.volleySeconds / rate)
            val n = if (phase == 1) 3 else if (phase == 2) 5 else 8
            fan(e.x[i], e.y[i], angleTo(i, target), n, if (phase == 3) B.Enemies.BossPatterns.Pendulum.lateSpread else B.Enemies.BossPatterns.Pendulum.fanSpread, B.Enemies.BossPatterns.Pendulum.fanSpeed, def.radius)
        }
        if (phase >= 2 && e.modeTicks[i] % seconds(if(twin)B.Enemies.BossPatterns.Pendulum.twinRingSeconds else B.Enemies.BossPatterns.Pendulum.ringSeconds) == 0) ring(e.x[i], e.y[i], if (phase == 3) 16 else 12, e.aux[i], B.Enemies.BossPatterns.Pendulum.ringSpeed, def.radius)
    }

    /** Three beats of streaming shots along a plus, then along a cross; later both together and turning. */
    private fun lattice(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int) {
        val e = w.enemies
        chase(i, target, def.speed * scale * 0.6f)
        if (e.timer[i] > 0) e.timer[i]--
        e.cue[i] = if (e.timer[i] < TELL_TICKS) 1f - e.timer[i] / TELL_TICKS.toFloat() else 0f
        if (e.timer[i] > 0) return
        e.timer[i] = seconds((if (phase == 3) B.Enemies.BossPatterns.Lattice.lateInterval else B.Enemies.BossPatterns.Lattice.interval) / rate)
        e.aux[i] += 1f
        val n = if (phase == 1) 6 else 12
        val offset = (if (e.aux[i].toInt() % 2 == 0) 0f else HALF_PI / 2f) + (if (phase == 3) e.aux[i] * B.Enemies.BossPatterns.Lattice.lateTurn else 0f)
        for (speed in LATTICE_SPEEDS) ring(e.x[i], e.y[i], n, offset, speed, def.radius)
    }

    /** Chases and leaves slow shots in its wake; bursts rings outward, and fires at the player at the end. */
    private fun sower(i: Int, def: EnemyDef, target: Int, scale: Float, rate: Float, phase: Int) {
        val e = w.enemies
        chase(i, target, def.speed * scale * 0.8f)
        if (e.timer[i] > 0) e.timer[i]--
        if (e.timer[i] <= 0) {
            e.timer[i] = seconds(B.Enemies.BossPatterns.Sower.trailInterval / rate)
            w.spawnHostile(e.x[i], e.y[i], w.rng.range(0f, TWO_PI), B.Enemies.BossPatterns.Sower.trailSpeed, shooter)
        }
        val every = seconds(if (phase == 2) B.Enemies.BossPatterns.Sower.secondRingSeconds else B.Enemies.BossPatterns.Sower.lateRingSeconds)
        e.cue[i] = if (phase >= 2 && every - e.modeTicks[i] % every < TELL_TICKS) 1f - (every - e.modeTicks[i] % every) / TELL_TICKS.toFloat() else 0f
        if (phase >= 2 && e.modeTicks[i] % every == 0) ring(e.x[i], e.y[i], if (phase == 3) 20 else 16, w.rng.range(0f, TWO_PI), B.Enemies.BossPatterns.Sower.ringSpeed, def.radius)
        if (phase == 3 && target >= 0 && e.modeTicks[i] % seconds(B.Enemies.BossPatterns.Sower.fanSeconds) == 0) {
            fan(e.x[i], e.y[i], angleTo(i, target), 5, 0.2f, B.Enemies.BossPatterns.Sower.fanSpeed, def.radius)
        }
    }

    private fun fan(x: Float, y: Float, aim: Float, n: Int, spread: Float, speed: Float, r: Float) {
        for (k in 0 until n) shoot(x, y, aim + (k - (n - 1) / 2f) * spread, speed, r)
    }

    private fun ring(x: Float, y: Float, n: Int, offset: Float, speed: Float, r: Float) {
        for (k in 0 until n) shoot(x, y, offset + k * TWO_PI / n, speed, r)
    }

    private fun shoot(x: Float, y: Float, a: Float, speed: Float, r: Float) {
        w.spawnHostile(x + cos(a) * r * 0.9f, y + sin(a) * r * 0.9f, a, speed, shooter)
    }

    private fun seek(i: Int, tx: Float, ty: Float, speed: Float) {
        val e = w.enemies
        val dx = tx - e.x[i]
        val dy = ty - e.y[i]
        val d = sqrt(dx * dx + dy * dy)
        if (d < 0.001f) return
        val s = if (d < speed * TICK_SECONDS) d / TICK_SECONDS else speed
        dvx = dx / d * s
        dvy = dy / d * s
    }

    private fun enter(i: Int, mode: Int) {
        w.enemies.mode[i] = mode
        w.enemies.modeTicks[i] = 0
    }

    /** True when the body is fully inside the arena, shrunk by [margin]. */
    private fun inside(i: Int, margin: Float): Boolean {
        val e = w.enemies
        return e.x[i] >= margin && e.x[i] <= ARENA_W - margin && e.y[i] >= margin && e.y[i] <= ARENA_H - margin
    }

    /** Stops a body that has come in from walking back out. */
    private fun keepIn(i: Int, r: Float) {
        val e = w.enemies
        e.x[i] = e.x[i].coerceIn(r, ARENA_W - r)
        e.y[i] = e.y[i].coerceIn(r, ARENA_H - r)
    }

    private fun angleTo(i: Int, p: Int): Float {
        val e = w.enemies
        val players=w.players
        val dx=players.x[p]-e.x[i];val dy=players.y[p]-e.y[i]
        if(w.difficulty!=Difficulty.IMPOSSIBLE || w.stage<5)return atan2(dy,dx)
        // Estimate a short, capped intercept using the pilot’s last accepted movement.
        val horizon=minOf(.60f,(w.stage-4)*.014f,sqrt(dx*dx+dy*dy)/370f)
        return atan2(dy+leadY[p]*horizon,dx+leadX[p]*horizon)
    }

    private fun seconds(s: Float) = max(1, (s * TICK_HZ).toInt())

    private fun turn(from: Float, to: Float, rate: Float): Float {
        var delta = to - from
        while (delta > PI) delta -= TWO_PI
        while (delta < -PI) delta += TWO_PI
        return wrap(from + delta * rate)
    }

    private fun wrap(a: Float): Float {
        var out = a
        if (out > PI) out -= TWO_PI else if (out < -PI) out += TWO_PI
        return out
    }

    private companion object {
        const val HALF_PI = (PI / 2).toFloat()
        val LATTICE_SPEEDS = B.Enemies.BossPatterns.Lattice.let { floatArrayOf(it.slowSpeed,it.mediumSpeed,it.fastSpeed,it.topSpeed) }
        private val mobileBossTypes=intArrayOf(Bestiary.HEXARCH,Bestiary.APIARY,Bestiary.PENDULUM,Bestiary.LATTICE,Bestiary.SOWER)
        const val LANCE_HOVER = 1
        const val LANCE_WINDUP = 2
        const val LANCE_CHARGE = 3
    }
}
