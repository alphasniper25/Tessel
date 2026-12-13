package dev.david.tessel.core.net

import dev.david.tessel.core.sim.EncounterDirector
import dev.david.tessel.core.sim.MAX_PLAYERS

import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.sim.ARENA_H
import dev.david.tessel.core.sim.ARENA_W
import dev.david.tessel.core.sim.BulletPool
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.GRAZE
import dev.david.tessel.core.sim.HOSTILE_TICKS
import dev.david.tessel.core.sim.INVULN_TICKS
import dev.david.tessel.core.sim.MAX_BULLETS
import dev.david.tessel.core.sim.MAX_HOSTILE
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.DuelSpawn
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.core.sim.TICK_SECONDS
import dev.david.tessel.core.sim.World
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

private const val RING = 16
private const val STEP_NANOS = 1_000_000_000L / TICK_HZ

/**
 * Drawing runs this far behind the host so the next snapshot is nearly always
 * here already: one snapshot gap, plus how late the late ones get ([Jitter]),
 * plus a little. Never under 40 ms or over 220 ms.
 */
private const val MIN_DELAY_NANOS = 40_000_000L
private const val MAX_DELAY_NANOS = 220_000_000L
private const val FIRST_DELAY_NANOS = 80_000_000L
private const val DELAY_MARGIN_NANOS = 5_000_000L

/**
 * The delay eases toward its target by bending time: the world runs up to
 * 15% slow while it grows and 4% fast while it shrinks, instead of jumping.
 */
private const val GROW_PERCENT = 15L
private const val SHRINK_PERCENT = 4L

/** About two seconds of snapshots. */
private const val JITTER_WINDOW = 64
/**
 * This phone moves its own player and the host follows, so it never pulls the
 * player back just because the host's copy is a round trip behind. Only a gap
 * this large that lasts this long means the host really put the player
 * somewhere else.
 */
private const val FAR_DISTANCE = 300f
private const val FAR_STEPS = 45
private const val TWO_PI = (2 * PI).toFloat()
private const val HURT_TICKS = 8
private const val FLASH_STEPS = 3
private const val MY_HITS = 256
private const val UNSENT = Int.MAX_VALUE

/** How long a body this phone saw break stays hidden while waiting for the host to agree. */
private const val GUESS_STEPS = 90
private const val MARGIN = 24f

/**
 * A joining phone's side of a co-op game. It never simulates enemies: it
 * keeps the last few host snapshots and draws the world a moment in the past
 * so movement blends smoothly between them.
 *
 * Its own player lives in the present. Movement and shots are run here, and
 * so is the judgement of what those shots hit and what hits the player: this
 * phone checks against exactly what it draws and tells the host, which takes
 * its word. So nothing the player sees is overruled by the link's delay.
 * Everyone else's shots are made here from their shot events, and enemy
 * shots are flown here from the moment the host says they were fired.
 */
class ClientSession(val me: Int, private var players: Int, private val send: (ByteArray, Boolean) -> Boolean) {
    /** What gets drawn: a world filled from snapshots each frame, never stepped. */
    val view = World(seed = 0).apply { spawning = false }

    private val ring = Array(RING) { Snapshot() }
    private var newest = -1
    private var stored = 0
    private val jitter = Jitter(JITTER_WINDOW)
    private var arrivals = 0L
    private var eventsThrough = 0L
    private var gapTicks = 2f
    private var delay = FIRST_DELAY_NANOS
    private var lastFrameNanos = 0L
    private val pilot = Pilot()
    private var placedForRound = -1
    private val bump = dev.david.tessel.core.sim.Bump()
    private val buf = Wire.buffer(1024)
    private val packetDecoder = SnapshotPacket.Decoder()
    private val collisions = ShotCandidates()
    private val reports = Reports()
    private val echo = Echo()
    private var inputSeq = 0
    private var lastIdlePulseNanos=Long.MIN_VALUE
    private val idleInput=PlayerInput()
    private var hostStamp = 0
    private var hostStampAt = 0
    private var roundTrip = -1f
    private var farSteps = 0

    // This phone's hits that the host has not acted on yet: on what, how hard, and in which input.
    private val myHitId = IntArray(MY_HITS)
    private val myHitDamage = FloatArray(MY_HITS)
    private val myHitSeq = IntArray(MY_HITS)
    private var myHits = 0

    // Enemies this phone saw its shots finish, and coins it walked into: hidden at once, until the host agrees.
    private val deadUntil = IntArray(1 shl 16)
    private val takenUntil = IntArray(1 shl 16)
    private val drift = Drift(MAX_HOSTILE)
    private val ghosts = BulletPool(MAX_BULLETS)
    private var ghostId = -1_000_000
    private var renderTick = 0f
    private var localInvuln = 0
    private var localHurt = 0

    // Enemies this phone's shots just hit flash at once, before the host has heard.
    private val flashUntil = IntArray(1 shl 16)
    private var steps = 0

    /** Most recent snapshot, for menus: phase, pause, shop, scores. */
    val latest: Snapshot? get() = if (newest < 0) null else ring[newest]

    /** Round trip to the host in milliseconds, smoothed, or -1 before it is known. */
    val roundTripMillis: Int get() = roundTrip.toInt()

    /** How far behind the host the drawing runs right now, in nanoseconds. */
    val delayNanos: Long get() = delay

    /** Where [delayNanos] is heading: one snapshot gap plus how late the late ones get. */
    val targetDelayNanos: Long
        get() = ((gapTicks * STEP_NANOS).toLong() + jitter.spreadNanos + DELAY_MARGIN_NANOS).coerceIn(MIN_DELAY_NANOS, MAX_DELAY_NANOS)

    /** How late the late snapshots get, in milliseconds. */
    val spreadMillis: Int get() = (jitter.spreadNanos / 1_000_000L).toInt()

    /** Frames drawn with no newer snapshot to blend toward, so the world stood still. Counts up. */
    var starvedFrames = 0
        private set

    fun close() = packetDecoder.close()

    fun reset() {
        newest = -1
        stored = 0
        lastIdlePulseNanos=Long.MIN_VALUE
        hostStamp=0;hostStampAt=0;roundTrip=-1f
        jitter.reset()
        eventsThrough = arrivals
        gapTicks = 2f
        pilot.reset()
        placedForRound = -1
        drift.clear()
        ghosts.clear()
        reports.clear()
        forgetGuesses()
        localInvuln = 0
        localHurt = 0
        view.reset(players = players, seed = 0)
        view.events.clear()
    }

    fun receive(bytes: ByteArray, nowNanos: Long) {
        val packet = packetDecoder.decode(bytes) ?: return
        val slot = (newest + 1) % RING
        val s = ring[slot]
        val previous = latest
        val previousTick = previous?.tick ?: -1
        Protocol.readSnapshot(packet, s)
        s.arrivalNanos = nowNanos
        s.seq = ++arrivals
        if (previous != null && s.tick < previousTick) {
            // A new run on the host: the old snapshots belong to a different game.
            stored = 0
            eventsThrough = s.seq - 1
            jitter.reset()
            pilot.reset()
        placedForRound = -1
            drift.clear()
            ghosts.clear()
            forgetGuesses()
        }
        newest = slot

        val now = HostSession.millis(nowNanos)
        val trip = s.echo.roundTrip(now)
        if (trip >= 0) roundTrip = HostSession.smooth(roundTrip, trip)
        hostStamp = s.echo.stamp
        hostStampAt = now
        // Hits the host has acted on are in its health numbers now.
        var k = 0
        while (k < myHits) {
            if (myHitSeq[k] != UNSENT && myHitSeq[k] <= s.echo.seq) {
                myHits--
                myHitId[k] = myHitId[myHits]
                myHitDamage[k] = myHitDamage[myHits]
                myHitSeq[k] = myHitSeq[myHits]
            } else {
                k++
            }
        }
        if (stored < RING) stored++
        players = s.playerCount

        for (i in 0 until s.bornCount) drift.add(s.bornId[i], s.bornX[i], s.bornY[i], s.bornVx[i], s.bornVy[i], s.bornTick[i])
        for (i in 0 until s.goneCount) drift.remove(s.goneId[i])
        // The host sweeps every enemy shot away when the shop opens.
        if (s.phase == Phase.SHOP || s.phase == Phase.OVER) drift.clear()

        // Paused simulation time is not network jitter. Rebase when combat resumes.
        val idle=s.paused||s.waiting||s.phase==Phase.SHOP||s.phase==Phase.OVER
        val wasIdle=previous?.let{it.paused||it.waiting||it.phase==Phase.SHOP||it.phase==Phase.OVER}?:false
        if(idle||wasIdle){jitter.reset();gapTicks=2f;if(!idle){stored=1;delay=FIRST_DELAY_NANOS}}
        if (!idle&&!wasIdle&&previous != null && s.tick > previousTick && stored > 1) {
            gapTicks += ((s.tick - previousTick).coerceAtMost(12) - gapTicks) / 8f
        }
        if(!idle)jitter.add(nowNanos, s.tick * STEP_NANOS)
    }

    /** One 60 Hz step of the local player. Sends its input every step. */
    fun tick(input: PlayerInput, nowNanos: Long) {
        val s = latest ?: return
        val hostX = s.px[me]
        val hostY = s.py[me]
        if (!pilot.placed) pilot.place(hostX, hostY)
        val dx = hostX - pilot.x
        val dy = hostY - pilot.y
        if (dx * dx + dy * dy > FAR_DISTANCE * FAR_DISTANCE) {
            if (++farSteps > FAR_STEPS) {
                pilot.place(hostX, hostY)
                farSteps = 0
            }
        } else {
            farSteps = 0
        }

        if (s.duel && s.duelRound != placedForRound) {
            // A round begins: everyone's start is a fixed spot, and each phone moves its own player there.
            placedForRound = s.duelRound
            var rank = 0
            val n = Integer.bitCount(s.present)
            for (q in 0 until me) if (s.present and (1 shl q) != 0) rank++
            pilot.place(DuelSpawn.x(rank, n), DuelSpawn.y(rank, n))
        }
        steps++
        val oldX=pilot.x;val oldY=pilot.y
        if (pilot.step(input, s, me)) view.events.add(Events.SHOT, me, pilot.x, pilot.y, pilot.aimX, pilot.aimY, ref = pilot.lastFiredBarrel + 1)
        val panel=view.encounters.field.contact(oldX,oldY,pilot.x,pilot.y,Balance.PLAYER_RADIUS)
        if(panel>=0){
            val field=view.encounters.field
            pilot.place(field.safeX(panel,oldX,pilot.x,Balance.PLAYER_RADIUS),field.safeY(panel,oldY,pilot.y,Balance.PLAYER_RADIUS))
            if(field.harmful && s.hp[me]>0 && localInvuln==0 && !s.invuln[me]){
                reports.hurt(dev.david.tessel.core.sim.EncounterField.REMOTE_LASER_CONTACT)
                hurt()
            }
        }
        bumpIntoOthers(s)
        val before = reports.hits
        collisions.rebuild(view.enemies)
        pilot.cull(view, reports, collisions)
        for (k in before until reports.hits) landed(s, reports.hitId[k], reports.hitX[k], reports.hitY[k])
        flyGhosts()
        if (localInvuln > 0) localInvuln--
        if (localHurt > 0) localHurt--
        if (s.hp[me] > 0 && !s.invuln[me] && localInvuln == 0) checkHurt()
        stayOutOfBoss()
        if (s.hp[me] > 0) checkPickups()

        sendInput(input,pilot.x,pilot.y,nowNanos)
    }

    /** Keep RTT samples and pending reports moving in menus without advancing the pilot. */
    fun idlePulse(nowNanos:Long){
        val s=latest?:return
        if(lastIdlePulseNanos!=Long.MIN_VALUE&&nowNanos-lastIdlePulseNanos<250_000_000L)return
        lastIdlePulseNanos=nowNanos
        idleInput.clear()
        sendInput(idleInput,s.px[me],s.py[me],nowNanos)
    }

    private fun sendInput(input:PlayerInput,x:Float,y:Float,nowNanos:Long){
        val now = HostSession.millis(nowNanos)
        val news = !reports.isEmpty
        inputSeq++
        echo.seq = inputSeq
        echo.stamp = now
        echo.echo = hostStamp
        echo.held = if (hostStamp == 0) 0 else now - hostStampAt
        Protocol.writeInput(buf, input, x, y, reports, echo)
        // Hits, hurts and pickups must arrive, so they skip the queue for latest-only messages.
        if (send(Wire.finish(buf), !news)) {
            for (k in 0 until myHits) if (myHitSeq[k] == UNSENT) myHitSeq[k] = inputSeq
            reports.clear()
        }
    }

    internal fun readyForStage(stage: Int, selection: Int) {
        send(Wire.readyForStage(stage, selection), false)
    }

    fun action(kind: Int, arg: Int = 0) {
        send(Wire.action(kind, arg), false)
    }

    fun spendXp(id: Int, promote: Boolean, stage: Int, unspent: Int) {
        val frame = latest ?: return
        if (!frame.hasShop || frame.stage != stage || frame.xpPoints[me] != unspent) return
        send(Wire.xpAction(if (promote) Wire.PROMOTE_XP_RANK else Wire.BUY_XP_RANK, id, stage, unspent, frame.xpActionEpoch), false)
    }

    /** Fills [view] for drawing at [nowNanos]. */
    fun frame(nowNanos: Long) {
        val top = latest ?: return
        val target = targetDelayNanos
        val dt = if (lastFrameNanos == 0L) 0L else (nowNanos - lastFrameNanos).coerceIn(0L, 100_000_000L)
        lastFrameNanos = nowNanos
        delay = if (target > delay) minOf(target, delay + dt * GROW_PERCENT / 100) else maxOf(target, delay - dt * SHRINK_PERCENT / 100)
        val offset = jitter.offsetNanos
        renderTick = if (offset == Long.MAX_VALUE) top.tick.toFloat()
        else (nowNanos - delay - offset).toFloat() / STEP_NANOS

        // a: newest snapshot at or before the render time. b: the one after it, if any.
        var a: Snapshot? = null
        var b: Snapshot? = null
        for (k in 0 until stored) {
            val s = ring[(newest - k + RING) % RING]
            if (s.tick <= renderTick) {
                a = s
                break
            }
            b = s
        }
        if (a == null) {
            a = b ?: top
            b = null
        }
        if (b == null && !top.paused && (top.phase == Phase.FIGHT || top.phase == Phase.CLEAR)) starvedFrames++
        val t = if (b == null || b.tick == a.tick) 0f else ((renderTick - a.tick) / (b.tick - a.tick)).coerceIn(0f, 1f)
        val from = a
        val to = b ?: a

        val v = view
        val stageTicks = from.stageTicks + (to.stageTicks - from.stageTicks) * t
        v.adopt(floor(renderTick).toInt().coerceAtLeast(0), top.stage, top.phase, stageTicks.toInt(), top.playerCount, top.difficulty, top.bossType, top.bossHealth,top.bossPhase)

        v.showClearSeconds(top.clearSeconds)
        val dv = v.duel
        dv.on = top.duel
        dv.round = top.duelRound
        dv.target = top.duelTarget
        dv.pause = top.duelPause * TICK_HZ
        dv.roundWinner = top.duelRoundWinner
        dv.champion = top.duelChampion
        for (p in 0 until top.playerCount) dv.wins[p] = top.duelWins[p]
        v.core.show(top.coreForm, top.strike, top.strikeParity, top.strikeShare)
        v.core.hazards.show(top.coreShield,top.coreHidden,top.coreWarning,top.beamX,top.beamY,top.beamCount,top.beamXs,top.beamYs)

        val pl = v.players
        for (p in 0 until top.playerCount) {
            pl.present[p] = top.present and (1 shl p) != 0
            if (p == me) {
                pl.x[p] = if (pilot.placed) pilot.x else top.px[p]
                pl.y[p] = if (pilot.placed) pilot.y else top.py[p]
                pl.aimX[p] = pilot.aimX
                pl.aimY[p] = pilot.aimY
            } else {
                pl.x[p] = from.px[p] + (to.px[p] - from.px[p]) * t
                pl.y[p] = from.py[p] + (to.py[p] - from.py[p]) * t
                pl.aimX[p] = to.aimX[p]
                pl.aimY[p] = to.aimY[p]
            }
            pl.prevX[p] = pl.x[p]
            pl.prevY[p] = pl.y[p]
            // Scores and health come from the newest snapshot: menus and pips should not lag.
            pl.hp[p] = top.hp[p]
            pl.maxHp[p] = top.maxHp[p]
            pl.character[p] = top.character[p]
            pl.evolution[p]=top.evolution[p];pl.replicatedChoice[p]=top.abilityChoice[p];pl.replicatedRank[p]=top.techniqueRank[p]; pl.shieldCooldown[p]=top.shieldCooldown[p];pl.techniqueActive[p]=top.techniqueActive[p];pl.techniqueCooldown[p]=top.techniqueCooldown[p];pl.poisonTicks[p]=top.poisonTicks[p];pl.stun[p]=top.stun[p]
            pl.appearance[p] = top.appearance[p]
            top.finishes[p].copyInto(pl.finishes[p])
            pl.remoteVisualRadius[p]=top.bulletRadius[p]
            // Legacy basic multishot uses the actual host volley in the renderer.
            pl.levels[p][dev.david.tessel.core.content.Upgrades.MULTISHOT]=if(pl.evolution[p]==dev.david.tessel.core.content.TankEvolution.BASIC)(top.volley[p]-1).coerceIn(0,8) else 0
            pl.hurt[p] = if (top.hurt[p]) 1 else 0
            pl.invuln[p] = if (top.invuln[p]) 1 else 0
            pl.revive[p] = (top.revive[p] * v.reviveTicks()).toInt()
            if(pl.skillMask(p)!=top.skillNodes[p])pl.setSkills(p,top.skillNodes[p])
            pl.coins[p] = top.coins[p]
            pl.earned[p] = top.earned[p]
            pl.kills[p] = top.kills[p]
        }
        // This phone knew about its own hits first; show them now rather than when the host agrees.
        if (localHurt > 0) pl.hurt[me] = localHurt
        if (localInvuln > 0) pl.invuln[me] = localInvuln

        val e = v.enemies
        e.clear()
        for (i in 0 until to.enemyCount) {
            if (deadUntil[to.enemyId[i]] > steps) continue
            var x = to.enemyX[i]
            var y = to.enemyY[i]
            var angle = to.enemyAngle[i]
            val j = from.enemyIndex[to.enemyId[i]]
            if (j >= 0 && from !== to) {
                val dx=x-from.enemyX[j]
                val dy=y-from.enemyY[j]
                val blink=(to.enemyType[i]==Bestiary.LATTICE || to.enemyType[i]==Bestiary.GYRE) && dx*dx+dy*dy>120f*120f
                if(!blink){
                    x=from.enemyX[j]+dx*t
                    y=from.enemyY[j]+dy*t
                }
                var turn = angle - from.enemyAngle[j]
                if (turn > PI) turn -= TWO_PI else if (turn < -PI) turn += TWO_PI
                angle = from.enemyAngle[j] + turn * t
            }
            val k = e.add(to.enemyId[i], to.enemyType[i], x, y, to.enemyHp[i])
            if (k >= 0) {
                e.flash[k] = if (to.enemyFlash[i] || justHit(to.enemyId[i])) 1 else 0
                e.angle[k] = angle
                e.cue[k] = to.enemyCue[i]
                e.elite[k] = to.enemyElite[i]
                e.signal[k]=to.bossSignal[i];e.battlePhase[k]=to.encounterPhase[i];e.pattern[k]=to.encounterSeed[i];e.phaseTicks[k]=to.encounterAge[i]
                e.markX[k]=to.markX[i];e.markY[k]=to.markY[i];e.reserve[k]=to.shieldAmount[i]
            }
        }

        v.encounters.field.clear()
        for(i in 0 until e.count){
            val s=e.signal[i]
            if(s==EncounterDirector.PLATES) v.encounters.field.fortify(e.x[i],e.y[i],e.battlePhase[i],e.phaseTicks[i])
            if(s==EncounterDirector.GATES || s==EncounterDirector.MAZE)
                v.encounters.field.configure(e.type[i],e.battlePhase[i],e.pattern[i],e.phaseTicks[i])
        }
        val missiles=v.encounters.missiles
        to.missiles.life.copyInto(missiles.life);to.missiles.x.copyInto(missiles.x);to.missiles.y.copyInto(missiles.y);to.missiles.heading.copyInto(missiles.heading)
        val wing=v.droneWing
        to.droneHp.copyInto(wing.hp)
        to.droneLeader.copyInto(wing.manualLeader)
        for(slot in 0 until to.liveDrones){
            val i=to.liveDroneSlots[slot]
            val tracked=from.droneHp[i]>0
            val x=if(tracked) from.droneX[i]+(to.droneX[i]-from.droneX[i])*t else to.droneX[i]
            val y=if(tracked) from.droneY[i]+(to.droneY[i]-from.droneY[i])*t else to.droneY[i]
            wing.prevX[i]=x;wing.x[i]=x
            wing.prevY[i]=y;wing.y[i]=y
            wing.angle[i]=to.droneAngle[i]
            wing.visualPulse[i]=to.dronePulse[i]
        }
        val bullets = v.bullets
        bullets.clear()
        appendVisibleShots(ghosts, bullets)
        appendVisibleShots(pilot.shots, bullets)

        val h = v.hostile
        h.clear()
        var i = 0
        while (i < drift.count) {
            val age = renderTick - drift.born[i]
            val x = drift.x(i, renderTick)
            val y = drift.y(i, renderTick)
            if (age > HOSTILE_TICKS || x < -MARGIN || x > ARENA_W + MARGIN || y < -MARGIN || y > ARENA_H + MARGIN) {
                drift.removeAt(i)
                continue
            }
            if (age >= 0f) h.add(drift.id[i], x, y, drift.vx[i], drift.vy[i], 1, 0f, Balance.HOSTILE_RADIUS, 0, -1)
            i++
        }

        val c = v.coins
        c.clear()
        for (k in 0 until to.coinCount) {
            if (takenUntil[to.coinId[k]] > steps) continue
            var x = to.coinX[k]
            var y = to.coinY[k]
            val j = from.coinIndex[to.coinId[k]]
            if (j >= 0 && from !== to) {
                x = from.coinX[j] + (x - from.coinX[j]) * t
                y = from.coinY[j] + (y - from.coinY[j]) * t
            }
            c.add(to.coinId[k], x, y, 0f, 0f, 1)
        }

        // Kills and hits are shown when the drawing reaches the moment they happened,
        // or once they have waited a full delay (the host clock stands still while paused).
        for (k in stored - 1 downTo 0) {
            val s = ring[(newest - k + RING) % RING]
            if (s.seq <= eventsThrough) continue
            if (s.tick > renderTick && nowNanos - s.arrivalNanos < delayNanos + STEP_NANOS * 3) break
            val ev = s.events
            for (n in 0 until ev.count) {
                when {
                    // Another player fired: fly a copy of their volley here.
                    ev.kind[n] == Events.SHOT -> ghostVolley(top, ev.who[n], ev.x[n], ev.y[n], ev.dx[n], ev.dy[n], ev.ref[n] - 1)
                    ev.kind[n] == Events.DEFLECTION -> ghosts.add(ghostId--,ev.x[n],ev.y[n],ev.dx[n]*ev.ref[n],ev.dy[n]*ev.ref[n],TICK_HZ,0f,Balance.HOSTILE_RADIUS,0,ev.who[n])
                    // This phone already knew it was hit, and buzzed then.
                    ev.kind[n] == Events.PLAYER_HIT && ev.who[n] == me && !(hostDecidesShots(top) && ev.ref[n]==1) -> Unit
                    // Already shown breaking here, the moment this phone's shot finished it.
                    (ev.kind[n] == Events.ENEMY_KILLED || ev.kind[n] == Events.ENEMY_GONE) && settle(ev.ref[n]) -> Unit
                    else -> v.events.add(ev.kind[n], ev.who[n], ev.x[n], ev.y[n], ev.dx[n], ev.dy[n], ev.angle[n], ev.ref[n],ev.owner[n])
                }
            }
            eventsThrough = s.seq
        }
    }

    private fun hostDecidesShots(s:Snapshot)=s.evolution[me].drones || !s.duel &&
        (s.evolution[me].melee || (0 until MAX_PLAYERS).any{p->
        s.present and (1 shl p)!=0 && (s.tankModeUnlocked[p] || s.perks[p] and (1 shl Perks.POINT_DEFENSE)!=0 ||
            s.evolution[p]==TankEvolution.RAMMER && s.techniqueRank[p]>0)
    })

    /** Touching a drawn enemy, or a drawn enemy shot reaching the player, costs a pip. Told to the host. */
    private fun checkHurt() {
        val px = pilot.x
        val py = pilot.y
        val shotReach = Balance.HOSTILE_RADIUS + Balance.PLAYER_RADIUS * GRAZE
        // A drone pilot's projectile damage is host-authoritative so delayed
        // drone snapshots cannot produce a false local hit before interception.
        val snap=latest
        if(snap!=null && (snap.duel || !snap.evolution[me].melee) && !hostDecidesShots(snap)) for (i in 0 until drift.count) {
            if (renderTick < drift.born[i]) continue
            val dx = drift.x(i, renderTick) - px
            val dy = drift.y(i, renderTick) - py
            if (dx * dx + dy * dy >= shotReach * shotReach) continue
            reports.hurt(drift.id[i])
            drift.removeAt(i)
            hurt()
            return
        }
        val e = view.enemies
        for (j in 0 until e.count) {
            if(inBubble(j) || (e.type[j]==Bestiary.CORE && view.core.hazards.hidden>0)) continue
            val reach = Balance.PLAYER_RADIUS + Bestiary.of(e.type[j]).radius
            val dx = e.x[j] - px
            val dy = e.y[j] - py
            if (dx * dx + dy * dy >= reach * reach) continue
            reports.hurt(-((e.id[j] and 0xFFFF)+2))
            val s=latest
            if(s!=null && s.evolution[me].melee && s.shieldCooldown[me]==0) localInvuln=(.25f*TICK_HZ).toInt() else hurt()
            return
        }
    }

    /**
     * A shot of ours reached enemy [id16]. It flashes at once, and if what it
     * has taken from us since the host last counted finishes it, it breaks
     * now rather than a round trip from now.
     */
    private fun landed(s: Snapshot, id16: Int, ux: Float, uy: Float) {
        flashUntil[id16 and 65535] = steps + FLASH_STEPS
        if (myHits < MY_HITS) {
            myHitId[myHits] = id16
            myHitDamage[myHits] = s.damage[me]
            myHitSeq[myHits] = UNSENT
            myHits++
        }
        val at = s.enemyIndex[id16]
        if (at < 0) return
        var hp = s.enemyHp[at]
        if (hp == Float.POSITIVE_INFINITY) return
        for (k in 0 until myHits) if (myHitId[k] == id16) hp -= myHitDamage[k]
        if (hp > 0.001f) {
            val e=view.enemies
            for(j in 0 until e.count) if(e.id[j]==id16) {
                view.events.add(Events.ENEMY_HIT,e.type[j],e.x[j],e.y[j],ux,uy,ref=me+1)
                break
            }
            return
        }
        val e = view.enemies
        for (j in 0 until e.count) {
            if (e.id[j] != id16) continue
            // Out of the way for the rest of this step's shots too.
            e.hp[j] = 0f
            view.events.add(Events.ENEMY_HIT,e.type[j],e.x[j],e.y[j],ux,uy,ref=me+1)
            view.events.add(Events.ENEMY_KILLED, e.type[j], e.x[j], e.y[j], ux, uy, e.angle[j], id16,me)
            break
        }
        deadUntil[id16 and 65535] = steps + GUESS_STEPS
    }

    /** Coins the player walks into vanish here at once and go to the host as pickups. */
    private fun checkPickups() {
        val c = view.coins
        val reach = Balance.PLAYER_RADIUS + Balance.COIN_RADIUS + 2f
        for (i in 0 until c.count) {
            if (c.value[i] <= 0) continue
            val dx = c.x[i] - pilot.x
            val dy = c.y[i] - pilot.y
            if (dx * dx + dy * dy >= reach * reach) continue
            c.value[i] = 0
            reports.pickup(c.id[i])
            view.events.add(Events.COIN,me,c.x[i],c.y[i])
            takenUntil[c.id[i] and 65535] = steps + GUESS_STEPS
        }
    }

    /** Other standing players are solid: back out of any that overlap, as the host does for its own player. */
    private fun bumpIntoOthers(s: Snapshot) {
        if (s.hp[me] <= 0) return
        val r = Balance.PLAYER_RADIUS
        for (q in 0 until s.playerCount) {
            if (q == me || s.present and (1 shl q) == 0 || s.hp[q] <= 0) continue
            if (!bump.from(pilot.x, pilot.y, s.px[q], s.py[q])) continue
            pilot.place((pilot.x + bump.dx).coerceIn(r, ARENA_W - r), (pilot.y + bump.dy).coerceIn(r, ARENA_H - r))
        }
    }

    /** The boss does not budge for anyone; walking into it pushes the player back out, here as on the host. */
    private fun stayOutOfBoss() {
        val e = view.enemies
        val r = Balance.PLAYER_RADIUS
        for (j in 0 until e.count) {
            val def = Bestiary.of(e.type[j])
            if (!def.boss || inBubble(j) || (e.type[j]==Bestiary.CORE && view.core.hazards.hidden>0)) continue
            if((e.type[j]==Bestiary.PENDULUM && e.signal[j]==0 || e.signal[j]==EncounterDirector.IMPACT) && e.cue[j]>=.79f){
                val dx=pilot.x-e.x[j];val dy=pilot.y-e.y[j]
                val push=dev.david.tessel.core.sim.PendulumWave.displacement(e.cue[j],dx,dy)
                if(push>0f)pilot.place((pilot.x+dx*push).coerceIn(r,ARENA_W-r),(pilot.y+dy*push).coerceIn(r,ARENA_H-r))
            }
            if(e.signal[j]==EncounterDirector.RUSH)continue
            val reach = def.radius + r
            val dx = pilot.x - e.x[j]
            val dy = pilot.y - e.y[j]
            val d2 = dx * dx + dy * dy
            if (d2 >= reach * reach || d2 < 0.0001f) continue
            val d = sqrt(d2)
            pilot.place((e.x[j] + dx / d * reach).coerceIn(r, ARENA_W - r), (e.y[j] + dy / d * reach).coerceIn(r, ARENA_H - r))
        }
    }

    /** A boss the Core keeps in a bubble is out of the fight, so it does not push anyone. */
    private fun inBubble(j: Int): Boolean {
        val e = view.enemies
        if (e.elite[j] != dev.david.tessel.core.content.Elite.TETHERED) return false
        for (k in 0 until dev.david.tessel.core.sim.CoreFight.SLOTS) {
            val dx = e.x[j] - view.core.slotX(k)
            val dy = e.y[j] - view.core.slotY(k)
            if (dx * dx + dy * dy < 16f) return true
        }
        return false
    }

    /** The host's own word on a kill this phone already showed; true if it was ours to show. */
    private fun settle(id16: Int): Boolean {
        if(deadUntil[id16 and 65535]>steps){deadUntil[id16 and 65535]=0;return true}
        return false
    }

    private fun forgetGuesses() {
        myHits = 0
        deadUntil.fill(0)
        takenUntil.fill(0);flashUntil.fill(0)
    }

    private fun justHit(id16: Int): Boolean {
        return flashUntil[id16 and 65535]>steps
    }

    private fun hurt() {
        localInvuln = INVULN_TICKS
        localHurt = HURT_TICKS
        view.events.add(Events.PLAYER_HIT, me, pilot.x, pilot.y)
    }

    private fun ghostVolley(s: Snapshot, who: Int, x: Float, y: Float, aimX: Float, aimY: Float, barrel: Int) {
        if (who == me || who !in 0 until s.playerCount || s.evolution[who].drones) return
        view.events.add(Events.SHOT,who,x,y,aimX,aimY,ref=barrel+1)
        val speed = s.bulletSpeed[who]
        if (speed <= 0f) return
        val life = (s.range[who] / speed * TICK_HZ).toInt()
        val frame=s.evolution[who]
        val mounts=dev.david.tessel.core.content.TankWeaponGeometry.projectileMounts(frame,s.volley[who],s.bulletRadius[who])
        val len=sqrt(aimX*aimX+aimY*aimY)
        val ax=if(len>.0001f)aimX/len else 1f;val ay=if(len>.0001f)aimY/len else 0f
        val r=Balance.PLAYER_RADIUS
        for(k in mounts.indices){
            if (barrel >= 0 && k != barrel) continue
            val m=mounts[k]
            val ox=x+m.muzzleX(ax,ay)*r;val oy=y+m.muzzleY(ax,ay)*r
            ghosts.add(ghostId--,ox,oy,m.directionX(ax,ay)*speed,m.directionY(ax,ay)*speed,life,0f,s.bulletRadius[who],s.pierce[who],who)
        }
    }

    private fun appendVisibleShots(source: BulletPool, target: BulletPool) {
        for (i in 0 until source.count) {
            val slot = target.add(source.id[i], source.x[i], source.y[i], source.vx[i], source.vy[i],
                1, 0f, source.radius[i], 0, source.owner[i])
            if (slot < 0) return
            target.prevX[slot] = source.prevX[i]
            target.prevY[slot] = source.prevY[i]
        }
    }

    private fun flyGhosts() {
        val g = ghosts
        g.remember()
        for (i in 0 until g.count) {
            g.x[i] += g.vx[i] * TICK_SECONDS
            g.y[i] += g.vy[i] * TICK_SECONDS
            g.life[i] -= 1
            if (g.x[i] < -MARGIN || g.x[i] > ARENA_W + MARGIN || g.y[i] < -MARGIN || g.y[i] > ARENA_H + MARGIN) g.life[i] = 0
        }
        Pilot.cullShots(g, view, null, collisions)
    }
}
