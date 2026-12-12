package dev.david.tessel.core.net

import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.sim.Bot
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.core.sim.World
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * A host and the phones that joined it, wired together in memory with a
 * fixed delay and stepped on one fake clock. Checks what each phone would
 * see of the others. Most tests use one joining phone; a few use three. A few
 * make the link uneven, the way a real one is: messages late by different
 * amounts, or let through in bunches, but always in order.
 */
class CoopLoopTest {
    private val stepNanos = 1_000_000_000L / TICK_HZ
    private var delayNanos = 40_000_000L
    private var now = 0L

    /** [to] is the player number of the receiving phone; the host is 0. */
    private class Letter(val at: Long, val bytes: ByteArray, val from: Int, val to: Int)

    private val post = ArrayList<Letter>()

    /** Extra delay for each host message on top of [delayNanos]. */
    private var downJitter: () -> Long = { 0L }

    /** When set, joining phones' messages are let through only on this beat, in a bunch. */
    private var upBunch = 0L
    private val lastAt = HashMap<Pair<Int, Int>, Long>()
    private var players = 2
    private val world = World(seed = 21)
    private lateinit var host: HostSession
    private var clients = emptyList<ClientSession>()
    private val hostInputs = Array(MAX_PLAYERS) { PlayerInput() }
    private val sticks = Array(MAX_PLAYERS) { PlayerInput() }
    private val bot = Bot()
    private var paused = false

    /** The first phone that joined, player 1. */
    private val client get() = clients[0]
    private val clientStick get() = sticks[CLIENT]

    init {
        setUp(2)
    }

    /** With [keepWorld], the world stays as it is: a saved run being carried on. */
    private fun setUp(count: Int, keepWorld: Boolean = false) {
        players = count
        if (!keepWorld) world.reset(players = count, seed = 21)
        for (p in 1 until count) world.remote[p] = true
        host = HostSession(world) { to, bytes, _ -> mail(bytes, HOST_PLAYER, to); true }
        for (p in 1 until count) host.connect(p)
        host.onRequest = { kind ->
            when (kind) {
                Wire.PAUSE -> paused = true
                Wire.RESUME -> paused = false
            }
        }
        clients = (1 until count).map { me ->
            ClientSession(me, count) { bytes, _ -> mail(bytes, me, HOST_PLAYER); true }.also { it.reset() }
        }
    }

    private fun mail(bytes: ByteArray, from: Int, to: Int) {
        var at = now + delayNanos
        if (from == HOST_PLAYER) at += downJitter() else if (upBunch > 0) at = (at + upBunch - 1) / upBunch * upBunch
        // A link keeps its messages in order, however late they are.
        at = maxOf(at, lastAt[from to to] ?: 0L)
        lastAt[from to to] = at
        post += Letter(at, bytes, from, to)
    }

    private fun deliver() {
        val due = post.filter { it.at <= now }
        post.removeAll(due.toSet())
        for (letter in due) {
            if (letter.to == HOST_PLAYER) host.receive(letter.from, letter.bytes, now) else clients[letter.to - 1].receive(letter.bytes, now)
        }
    }

    /** One 60 Hz tick on every phone. */
    private fun tick(hostDrivesBot: Boolean = true) {
        now += stepNanos
        deliver()
        if (!paused && world.phase != Phase.SHOP && !world.over) {
            if (hostDrivesBot) bot.drive(world, HOST_PLAYER, hostInputs[HOST_PLAYER]) else hostInputs[HOST_PLAYER].clear()
            for (p in 1 until players) hostInputs[p].copyFrom(host.remoteInput(p, now))
            world.step(hostInputs)
        }
        if (world.phase == Phase.SHOP && host.allReady()) {
            host.clearReady()
            world.nextStage()
        }
        host.collect(world.events)
        world.events.clear()
        host.pump(now, paused, false)
        for (c in clients) {
            val s = c.latest
            val playing = s != null && !s.paused && s.phase != Phase.SHOP && s.phase != Phase.OVER
            if (playing) c.tick(sticks[c.me], now) else c.idlePulse(now)
            c.frame(now)
        }
    }

    private fun run(seconds: Float, hostDrivesBot: Boolean = true) = repeat((seconds * TICK_HZ).toInt()) { tick(hostDrivesBot) }

    @Test
    fun theClientSeesTheHostsEnemiesALittleLate() {
        run(8f)
        val view = client.view
        assertTrue(world.enemies.count > 0)
        assertTrue(view.enemies.count > 0)
        // Every drawn enemy exists on the host and sits near where it really is.
        var matched = 0
        for (i in 0 until view.enemies.count) {
            for (j in 0 until world.enemies.count) {
                if (world.enemies.id[j] != view.enemies.id[i]) continue
                matched++
                val dx = abs(world.enemies.x[j] - view.enemies.x[i])
                val dy = abs(world.enemies.y[j] - view.enemies.y[i])
                assertTrue("enemy drawn ${dx}x$dy from the truth", dx < 40f && dy < 40f)
            }
        }
        assertTrue(matched >= view.enemies.count - 3)
    }

    @Test
    fun theClientMovesAtOnceAndTheHostFollows() {
        run(1f)
        val startX = client.view.players.x[CLIENT]
        clientStick.moveX = 1f
        tick()
        assertTrue("client moved right away", client.view.players.x[CLIENT] > startX)
        run(1f)
        clientStick.moveX = 0f
        run(0.5f)
        assertEquals(client.view.players.x[CLIENT], world.players.x[CLIENT], 1f)
        assertTrue(world.players.x[CLIENT] > startX + Balance.PLAYER_SPEED * 0.8f)
    }

    @Test
    fun localLoopbackDeliversRamModeAndOnlyTheHostAppliesWeaponDamage() {
        val p = world.players
        val frame = TankEvolution.SMASHER
        world.spawning = false
        p.evolution[CLIENT] = frame
        p.shieldCooldown[CLIENT] = TICK_HZ * 10
        run(.25f,hostDrivesBot=false)
        assertEquals(frame,client.latest!!.evolution[CLIENT])
        client.action(Wire.DRONE_COMMAND,(frame.ordinal shl 2) or 1)
        run(.45f,hostDrivesBot=false)
        assertEquals(1,p.ramCommand(CLIENT))
        assertEquals(1,client.latest!!.droneCommand[CLIENT])
        assertEquals(0,client.latest!!.droneCommand[HOST_PLAYER])
        assertTrue(p.aimY[CLIENT] > .2f)
        val radius = RamGeometry.outer(frame,p.ramRadius(CLIENT))
        val index = world.spawnEnemy(Bestiary.SLAB,p.x[CLIENT]+radius*p.aimX[CLIENT],p.y[CLIENT]+radius*p.aimY[CLIENT])
        world.enemies.hp[index] = 1000f
        world.enemies.maxHp[index] = 1000f
        run(.24f,hostDrivesBot=false)
        assertTrue(p.dealt[CLIENT] > 0f)
        assertEquals(0f,p.dealt[HOST_PLAYER],0f)
        assertTrue(p.shieldCooldown[CLIENT] > 0)
        assertEquals(0,world.bullets.count)
        client.action(Wire.DRONE_COMMAND,TankEvolution.FORTRESS.ordinal shl 2)
        run(.2f,hostDrivesBot=false)
        assertEquals(1,p.ramCommand(CLIENT))
        paused = true
        val frozen = p.aimY[CLIENT]
        run(.2f,hostDrivesBot=false)
        assertEquals(frozen,p.aimY[CLIENT],0f)
        paused = false
        client.action(Wire.DRONE_COMMAND,frame.ordinal shl 2)
        run(.4f,hostDrivesBot=false)
        assertEquals(0,p.ramCommand(CLIENT))
        assertEquals(0,client.latest!!.droneCommand[CLIENT])
    }

    @Test
    fun rammerPulseStillTakesIncomingHullDamageOnHostAndGuest(){
        val rammer=dev.david.tessel.core.content.TankEvolution.RAMMER
        val pl=world.players
        world.spawning=false
        world.devSetFrame(rammer)
        pl.expansionProfiles[0]=dev.david.tessel.core.content.ExpansionProfile.fromOwned(setOf(
            dev.david.tessel.core.content.OrganicResearch.root(rammer),
            dev.david.tessel.core.content.PassiveExpansion.root(dev.david.tessel.core.content.PassiveExpansion.familyId(rammer))))
        run(.5f,false)
        world.spawnHostile(pl.x[0]+30f,pl.y[0],kotlin.math.PI.toFloat(),200f)
        assertTrue(world.activateTechnique(0))
        assertEquals(0,world.bullets.count)
        run(.32f,false)
        assertEquals(0,client.view.bullets.count)
        assertEquals(0,world.hostile.count)
        assertTrue(pl.hp[0]<pl.maxHp[0])
        assertEquals(pl.hp[0],client.latest!!.hp[0])
    }

    @Test fun collarDamageIsHostAuthoritativeAndReplicatesOnlyOnce() {
        val p=world.players
        world.spawning=false
        p.evolution[CLIENT]=TankEvolution.FORTRESS
        run(.3f,hostDrivesBot=false)
        val hp=p.hp[CLIENT]
        assertTrue(hp>1)
        val x=p.x[CLIENT]
        val y=p.y[CLIENT]
        world.spawnHostile(x+65f,y,Math.PI.toFloat(),260f,Bestiary.PIP)
        var cues=0
        repeat(40){
            client.view.events.clear()
            tick(hostDrivesBot=false)
            cues+=(0 until client.view.events.count).count { i ->
                client.view.events.kind[i]==Events.PLAYER_HIT && client.view.events.who[i]==CLIENT &&
                    client.view.events.ref[i]==1
            }
        }
        assertEquals(1,p.taken[CLIENT])
        assertTrue(p.hp[CLIENT]<hp)
        assertEquals(p.hp[CLIENT],client.latest!!.hp[CLIENT])
        assertEquals(1,cues)
    }

    @Test
    fun guestCanDrawBothEndsOfLocalAndRemoteShots() {
        world.spawning = false
        run(0.5f, hostDrivesBot = false)
        val players = world.players
        host.collect(Events().apply {
            add(Events.SHOT, HOST_PLAYER, players.x[0], players.y[0], 1f, 0f)
        })
        clientStick.aimX = 1f
        clientStick.fire = true
        run(0.2f, hostDrivesBot = false)

        val shots = client.view.bullets
        for (owner in listOf(HOST_PLAYER, CLIENT)) {
            val i = (0 until shots.count).first { shots.owner[it] == owner }
            assertTrue(shots.vx[i] > 0f)
            assertEquals(shots.vx[i] / TICK_HZ, shots.x[i] - shots.prevX[i], .01f)
            assertEquals(shots.vy[i] / TICK_HZ, shots.y[i] - shots.prevY[i], .01f)
        }
    }

    @Test
    fun theClientsShotsCountWhereItsScreenSawThemLand() {
        world.spawning = false
        run(0.5f)
        val px = world.players.x[CLIENT]
        val py = world.players.y[CLIENT]
        val slab = world.spawnEnemy(dev.david.tessel.core.content.Bestiary.SLAB, px, py - 200f)
        val id = world.enemies.id[slab]
        run(0.3f, hostDrivesBot = false)
        clientStick.aimX = 0f
        clientStick.aimY = -1f
        clientStick.fire = true
        run(3f, hostDrivesBot = false)
        var alive = false
        for (i in 0 until world.enemies.count) if (world.enemies.id[i] == id) alive = true
        assertTrue("the slab should have broken", !alive)
        assertEquals(1, world.players.kills[CLIENT])
        // The host draws the client's shots too, but they do no damage there.
        var ghosts = 0
        for (i in 0 until world.bullets.count) if (world.bullets.owner[i] == CLIENT) {
            ghosts++
            assertEquals(0f, world.bullets.damage[i], 0f)
        }
        assertTrue(ghosts > 0)
    }

    @Test
    fun anEnemyShotTheClientSeesHurtsItOnce() {
        world.spawning = false
        run(0.5f)
        val before = world.players.hp[CLIENT]
        world.spawnHostile(world.players.x[CLIENT] - 150f, world.players.y[CLIENT], 0f, 200f)
        run(1.5f, hostDrivesBot = false)
        assertEquals(before - 1, world.players.hp[CLIENT])
        // Used up: gone on the host and on the client.
        assertEquals(0, world.hostile.count)
        assertEquals(0, client.view.hostile.count)
    }

    @Test
    fun theHostLeavesAJoinedPlayersDamageToTheirPhone() {
        world.spawning = false
        run(0.5f)
        // The host sees a shot pass right through the client, but the client's phone never saw it.
        val before = world.players.hp[CLIENT]
        world.hostile.add(9, world.players.x[CLIENT] - 30f, world.players.y[CLIENT], 300f, 0f, 20, 1f, 5f, 0, -1)
        repeat(10) { world.step(hostInputs) }
        assertEquals(before, world.players.hp[CLIENT])
    }

    @Test
    fun everyoneElsesShotsAreDrawnOnEachPhone() {
        setUp(3)
        world.spawning = false
        sticks[2].aimX = 1f
        sticks[2].fire = true
        run(1f)
        var fromTwo = 0
        for (i in 0 until clients[0].view.bullets.count) if (clients[0].view.bullets.owner[i] == 2) fromTwo++
        assertTrue("player 1 sees player 2 shooting", fromTwo > 0)
    }

    @Test
    fun pausingFromTheClientPausesTheHost() {
        run(1f)
        client.action(Wire.PAUSE)
        run(0.3f)
        assertTrue(paused)
        val frozen = world.tick
        run(0.5f)
        assertEquals(frozen, world.tick)
        assertTrue(client.latest!!.paused)
        client.action(Wire.RESUME)
        run(0.3f)
        assertTrue(world.tick > frozen)
    }

    @Test
    fun bothPlayersShopForThemselvesAndTheStageWaitsForBoth() {
        world.spawning = false
        while (world.phase != Phase.SHOP) tick(hostDrivesBot = false)
        world.players.coins[CLIENT] = 500
        run(0.3f)
        val s = client.latest!!
        assertTrue(s.hasShop)
        val upgrade = s.shopItem[0]
        val before = world.players.levels[CLIENT][upgrade]
        val cost = s.shopPrice[0]
        val amount = s.shopLevels[0]
        client.action(Wire.LOCK_CARD, 1)
        run(0.3f)
        assertTrue(client.latest!!.shopLocked[1])
        client.action(Wire.BUY, 0)
        run(0.3f)
        assertEquals(before + amount, world.players.levels[CLIENT][upgrade])
        assertEquals(500 - cost, world.players.coins[CLIENT])
        assertEquals(-1, client.latest!!.shopItem[0])
        assertTrue(client.latest!!.shopLocked[1])

        client.action(Wire.READY)
        run(0.3f)
        assertEquals(Phase.SHOP, world.phase)
        client.action(Wire.READY,1)
        run(0.3f)
        assertEquals(0,host.ready and (1 shl CLIENT))
        client.action(Wire.READY,1) // Duplicate unready is harmless.
        run(0.3f)
        assertEquals(0,host.ready and (1 shl CLIENT))
        run(35f,hostDrivesBot=false)
        assertEquals(Phase.SHOP,world.phase)
        assertTrue(client.roundTripMillis in 0..250)
        assertTrue(host.roundTripMillis(CLIENT) in 0..250)
        assertTrue(client.spreadMillis in 0..250)
        client.action(Wire.READY)
        run(0.3f)
        host.markReady(HOST_PLAYER)
        run(0.3f)
        assertEquals(2, world.stage)
        assertEquals(Phase.FIGHT, world.phase)
    }

    @Test
    fun killsReachTheClientAsShatterEvents() {
        var kills = 0
        repeat(TICK_HZ * 10) {
            tick()
            for (i in 0 until client.view.events.count) if (client.view.events.kind[i] == Events.ENEMY_KILLED) kills++
            client.view.events.clear()
        }
        assertTrue(world.players.kills[HOST_PLAYER] > 0)
        assertTrue(kills > 0)
    }

    @Test
    fun aDownedPlayerIsRevivedByStandingClose() {
        world.spawning = false
        run(0.5f)
        world.players.hp[HOST_PLAYER] = 0
        world.players.x[HOST_PLAYER] = 400f
        world.players.y[HOST_PLAYER] = dev.david.tessel.core.sim.ARENA_H / 2f
        // The client walks over and waits.
        while (abs(client.view.players.x[CLIENT] - 400f) > 30f) {
            clientStick.moveX = if (client.view.players.x[CLIENT] > 400f) -1f else 1f
            tick(hostDrivesBot = false)
        }
        clientStick.moveX = 0f
        run(Balance.REVIVE_SECONDS + 0.5f, hostDrivesBot = false)
        assertTrue(world.players.alive(HOST_PLAYER))
        assertEquals(world.players.maxHp[HOST_PLAYER] / 2, world.players.hp[HOST_PLAYER])
    }

    @Test
    fun aQuietClientStopsMovingOnTheHost() {
        world.spawning = false
        clientStick.moveX = 1f
        run(0.5f)
        val stale = host.remoteInput(CLIENT, now + HostSession.STALE_NANOS * 2)
        assertEquals(0f, stale.moveX, 0f)
        assertTrue(!stale.hasPosition)
    }

    @Test
    fun fourPhonesEachSeeTheGameAndMoveThemselves() {
        setUp(4)
        sticks[2].moveY = 1f
        sticks[3].moveX = -1f
        run(3f)
        for (c in clients) {
            assertTrue("player ${c.me} sees enemies", c.view.enemies.count > 0)
            assertEquals(4, c.view.playerCount)
        }
        assertTrue(world.players.y[2] > world.players.y[1] + 100f)
        assertTrue(world.players.x[3] < world.players.x[1] - 100f)
        // Once they stand still, each phone draws itself where the host has it.
        sticks.forEach { it.clear() }
        run(0.5f)
        for (c in clients) assertEquals(world.players.x[c.me], c.view.players.x[c.me], 1f)
    }

    @Test
    fun theStageWaitsForEveryoneButNotForSomeoneWhoLeft() {
        setUp(4)
        world.spawning = false
        while (world.phase != Phase.SHOP) tick(hostDrivesBot = false)
        host.markReady(HOST_PLAYER)
        clients[0].action(Wire.READY)
        clients[1].action(Wire.READY)
        run(0.3f)
        assertEquals(Phase.SHOP, world.phase)
        // Player 3's phone is gone for good: the others go on without them.
        host.disconnect(3)
        world.removePlayer(3)
        run(0.3f)
        assertEquals(Phase.FIGHT, world.phase)
        assertEquals(2, world.stage)
        assertTrue(!world.players.present[3])
    }

    @Test
    fun bothSidesMeasureTheRoundTrip() {
        run(2f)
        // 40 ms each way, give or take a frame for when things are read.
        assertEquals(80f, client.roundTripMillis.toFloat(), 20f)
        assertEquals(80f, host.roundTripMillis(CLIENT).toFloat(), 20f)
        // A healthy link keeps every snapshot.
        assertTrue(!host.isThrottled(CLIENT))
    }

    @Test
    fun aKillShowsOnTheJoiningPhoneBeforeTheHostHasHeard() {
        world.spawning = false
        run(0.5f)
        val dot = world.spawnEnemy(dev.david.tessel.core.content.Bestiary.DOT, world.players.x[CLIENT], world.players.y[CLIENT] - 150f)
        val id16 = world.enemies.id[dot] and 0xFFFF
        run(0.4f, hostDrivesBot = false)
        clientStick.aimY = -1f
        clientStick.fire = true
        var shownAt = -1L
        var hostAt = -1L
        var shown = 0
        repeat(TICK_HZ * 2) {
            tick(hostDrivesBot = false)
            val ev = client.view.events
            for (i in 0 until ev.count) if (ev.kind[i] == Events.ENEMY_KILLED && ev.ref[i] == id16) {
                shown++
                if (shownAt < 0) shownAt = now
            }
            ev.clear()
            var alive = false
            for (i in 0 until world.enemies.count) if (world.enemies.id[i] and 0xFFFF == id16) alive = true
            if (!alive && hostAt < 0) hostAt = now
        }
        assertTrue("the phone showed the kill", shownAt > 0)
        assertTrue("the host agreed", hostAt > 0)
        assertTrue("shown first", shownAt < hostAt)
        assertEquals("shown once, not again when the host agreed", 1, shown)
    }

    @Test
    fun aSlowLinkNeverPullsThePlayerBack() {
        delayNanos = 300_000_000L
        setUp(2)
        world.spawning = false
        run(1f)
        clientStick.moveX = 1f
        var last = client.view.players.x[CLIENT]
        repeat(TICK_HZ * 3) {
            tick(hostDrivesBot = false)
            val x = client.view.players.x[CLIENT]
            assertTrue("pulled back from $last to $x", x >= last - 0.01f)
            last = x
        }
        assertTrue(last > 700f)
    }

    @Test
    fun theHostSendsOnAnEvenBeatWhenFramesWobble() {
        var sent = 0
        val h = HostSession(world) { _, _, _ -> sent++; true }
        h.connect(CLIENT)
        val rng = java.util.Random(9)
        for (frame in 0 until 180) {
            val wobble = (rng.nextDouble() * 6_000_000 - 3_000_000).toLong()
            h.pump(1_000_000_000L + frame * stepNanos + wobble, paused = false, waiting = false)
        }
        // Three seconds at 30 a second, not 25 because some gaps came out three frames long.
        assertEquals(90f, sent.toFloat(), 1f)
    }

    @Test
    fun theHostPlaysABunchedPartnerBackEvenly() {
        world.spawning = false
        // The joining phone's reports reach the host four at a time, as through Nearby.
        upBunch = 4 * stepNanos
        run(1f)
        clientStick.moveX = 1f
        run(1f)
        val step = Balance.PLAYER_SPEED / TICK_HZ
        var last = world.players.x[CLIENT]
        var biggest = 0f
        var still = 0
        repeat(TICK_HZ / 2) {
            tick(hostDrivesBot = false)
            val x = world.players.x[CLIENT]
            biggest = maxOf(biggest, x - last)
            if (x - last < step * 0.25f) still++
            last = x
        }
        assertTrue("moved ${biggest / step} steps in one tick", biggest < step * 1.6f)
        assertTrue("stood still in $still ticks", still <= 1)
    }

    @Test
    fun anUnevenLinkDoesNotFreezeTheJoiningPhonesWorld() {
        val rng = java.util.Random(5)
        downJitter = { (rng.nextDouble() * 70_000_000).toLong() }
        run(4f)
        val before = client.starvedFrames
        run(3f)
        val starved = client.starvedFrames - before
        assertTrue("stood still in $starved of ${3 * TICK_HZ} frames", starved < 3 * TICK_HZ / 20)
        assertTrue("the delay grew to cover it: ${client.delayNanos / 1_000_000} ms", client.delayNanos > 70_000_000L)
    }

    @Test
    fun anEvenLinkKeepsTheDelayShort() {
        delayNanos = 10_000_000L
        setUp(2)
        run(4f)
        assertTrue("${client.delayNanos / 1_000_000} ms behind", client.delayNanos <= 45_000_000L)
        val before = client.starvedFrames
        run(2f)
        assertEquals(0, client.starvedFrames - before)
    }

    @Test
    fun everyPhoneSeesEveryonesStatistics() {
        run(6f)
        val s = client.latest!!
        assertTrue(s.fired[HOST_PLAYER] > 0)
        for (p in 0 until 2) {
            assertEquals(world.players.kills[p], s.kills[p])
            // Up to a snapshot behind the host.
            assertEquals(world.players.fired[p].toFloat(), s.fired[p].toFloat(), 40f)
            assertEquals(world.players.bought(p), s.bought[p])
            assertEquals(world.players.points[p], s.points[p])
        }
    }

    @Test
    fun whatDownedAPlayerReachesTheirPhone() {
        world.spawning = false
        run(0.5f)
        world.players.hp[CLIENT] = 1
        world.players.invuln[CLIENT] = 0
        world.spawnEnemy(dev.david.tessel.core.content.Bestiary.SLAB, world.players.x[CLIENT], world.players.y[CLIENT])
        world.remoteHurt(CLIENT, -1)
        run(0.5f)
        val s = client.latest!!
        val cause = s.killedBy[CLIENT]
        assertEquals(dev.david.tessel.core.content.Bestiary.SLAB, dev.david.tessel.core.sim.Cause.type(cause))
        assertEquals(-1, s.killedBy[HOST_PLAYER])
    }

    @Test
    fun aJoiningPhoneCanAskTheHostToSave() {
        var asked = -1
        host.onRequest = { asked = it }
        run(0.2f)
        client.action(Wire.SAVE)
        run(0.2f)
        assertEquals(Wire.SAVE, asked)
    }

    @Test
    fun aSavedRunCarriesOnInTheShopOnEveryPhone() {
        world.spawning = false
        while (world.phase != Phase.SHOP) tick()
        world.players.coins[CLIENT] = 321
        val saved = dev.david.tessel.core.sim.Checkpoint.read(world.capture().write())!!

        // Another day: the host's world comes back from the save and the phones link up again.
        world.restore(saved, seed = 5) { true }
        world.spawning = false
        setUp(2, keepWorld = true)
        host.announceStart()
        run(0.5f)
        val s = client.latest!!
        assertEquals(Phase.SHOP, s.phase)
        assertEquals(saved.stage, s.stage)
        assertEquals(321, s.coins[CLIENT])
        assertTrue(s.hasShop)
    }

    private companion object {
        const val CLIENT = 1
    }
}
