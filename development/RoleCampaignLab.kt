package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.rng.Rng
import java.io.File
import kotlin.math.*

private val gearLabels = listOf("empty", "common", "mixed", "legendary", "mythic", "optimized")
private enum class Driver { STILL, RANDOM, CIRCLE, DIRECTIONAL, AGGRESSIVE, EVASIVE }

private class RoleDriver(seed: Long, private val style: Driver) {
    private val rng = Rng(seed)
    private val agent = Agent(2, 0, Rng(seed xor 0xAFF))
    private var heading = 0f

    fun drive(w: World, input: PlayerInput) {
        agent.drive(w, 0, input)
        val p = w.players
        val x = p.x[0]
        val y = p.y[0]
        val tick = w.tick
        when (style) {
            Driver.STILL -> { input.moveX = 0f; input.moveY = 0f }
            Driver.RANDOM -> {
                if (tick % 37 == 0) heading = rng.range(0f, 2f * PI.toFloat())
                input.moveX = cos(heading)
                input.moveY = sin(heading)
            }
            Driver.CIRCLE -> {
                val dx = x - ARENA_W * .5f
                val dy = y - ARENA_H * .5f
                val radius = hypot(dx, dy).coerceAtLeast(1f)
                val correction = ((280f - radius) / 160f).coerceIn(-1f, 1f)
                input.moveX = -dy / radius + dx / radius * correction
                input.moveY = dx / radius + dy / radius * correction
                if (radius < 2f) input.moveX = 1f
            }
            Driver.DIRECTIONAL -> {
                val forward = tick / (TICK_HZ * 4) % 2 == 0
                input.moveX = if (forward) 1f else -1f
                input.moveY = if (tick % (TICK_HZ * 8) < TICK_HZ * 2) .45f else -.15f
            }
            Driver.AGGRESSIVE -> { input.moveX = input.aimX; input.moveY = input.aimY }
            Driver.EVASIVE -> return
        }
        if (style != Driver.STILL) {
            if (x < 75f && input.moveX < 0f) input.moveX = -input.moveX
            if (x > ARENA_W - 75f && input.moveX > 0f) input.moveX = -input.moveX
            if (y < 75f && input.moveY < 0f) input.moveY = -input.moveY
            if (y > ARENA_H - 75f && input.moveY > 0f) input.moveY = -input.moveY
        }
        val length = hypot(input.moveX, input.moveY).coerceAtLeast(1f)
        input.moveX /= length
        input.moveY /= length
    }
}

private data class RunCase(val frame: TankEvolution, val difficulty: Difficulty, val style: Driver,
    val loadout: Int, val spending: Boolean, val capSeconds: Int, val seed: Long,
    val startStage: Int = 1, val ramBenchmark: Boolean = false)

private val ramFrames = TankEvolution.entries.filter { it.melee } +
    listOf(TankEvolution.TWIN, TankEvolution.OVERSEER)

private fun ramScenario(seed: Long, index: Int): RunCase {
    val pair = index % (ramFrames.size * Difficulty.entries.size)
    val block = index / (ramFrames.size * Difficulty.entries.size)
    val frame = ramFrames[pair % ramFrames.size]
    val difficulty = Difficulty.entries[pair / ramFrames.size]
    val late = block in 3..5
    val endurance = block >= 6
    val gear = if (endurance) 5 else listOf(0, 2, 5)[block % 3]
    return RunCase(frame, difficulty, if (frame.melee) Driver.AGGRESSIVE else Driver.EVASIVE,
        gear, true, if (endurance) 2_100 else 360, seed + 2_000_003L + pair * 7_919L,
        if (late) 28 else 1, ramBenchmark = true)
}

private fun scenario(seed: Long, index: Int, endurance: Boolean): RunCase {
    val frames = TankEvolution.entries
    val diff = Difficulty.entries
    if (endurance) {
        val style = listOf(Driver.CIRCLE, Driver.AGGRESSIVE, Driver.EVASIVE)[index / 8 % 3]
        val gear = index / 8 % gearLabels.size
        val pair = index % 4 + index / 8 * 4
        return RunCase(frames[(pair * 17) % frames.size], diff[index % 4], style, gear,
            index / 4 % 2 == 1, 2_100, seed + 1_000_003L + pair * 7919L)
    }
    val frame = index % frames.size
    val tier = index / frames.size % diff.size
    val style = index / (frames.size * diff.size) % Driver.entries.size
    val matched = index % (frames.size * diff.size * Driver.entries.size)
    val loadout = (frame + style) % gearLabels.size
    return RunCase(frames[frame], diff[tier], Driver.entries[style], loadout,
        index / (frames.size * diff.size * Driver.entries.size) % 2 == 1, 240, seed + matched * 7919L)
}

private class RoleCampaignLab {
    private val world = World(1)
    private val input = Array(MAX_PLAYERS) { PlayerInput() }

    fun run(setup: RunCase): List<Any> {
        val (frame, difficulty, style, gear, spending, capSeconds, seed) = setup
        val rng = Rng(seed)
        world.reset(1, seed, difficulty)
        enableRoleCampaignFeatures(world)
        if (setup.startStage > 1) world.skipTo(setup.startStage)
        world.devSetFrame(frame)
        val p = world.players
        val equipped = roleEquip(world, gear, rng)
        if (setup.startStage > 1) presetLateSkills(world, frame)
        beginRoleMetrics(world)
        val driver = RoleDriver(seed, style)
        val timed = LongArray(capSeconds * TICK_HZ / 8 + 1)
        val sectors = IntArray(8)
        var samples = 0
        var ticks = 0
        var shops = 0
        var buys = 0
        var affordable = 0
        var firstCoins = -1
        var projectileSpawns = 0
        var projectileHits = 0
        var lostHp = 0
        var firstBossSpawn = -1
        var firstBossTicks = -1
        var formationSamples = 0
        var surrounded = 0
        var clustered = 0.0
        var shieldReady = 0
        var damageTicks = 0
        var depletedDamage = 0f
        var kickPeak = 0f
        while (!world.over && ticks < capSeconds * TICK_HZ) {
            if (world.phase == Phase.SHOP) {
                shops++
                // Quote against the current wallet before purchase or reroll. The reward pick is free.
                val reward = (0 until TankEvolution.REWARD_SLOTS).firstOrNull {
                    val id = world.shop.rewardOffer(0, it)
                    id >= 0 && (id == TankEvolution.STAY_BASIC || TankEvolution.fromReward(id) == null)
                }
                if (spending && reward != null) world.shop.pickPerk(world, 0, reward)
                val balance = p.coins[0]
                if (firstCoins < 0) firstCoins = balance
                // Use listed prices for zero-upgrade pilots even if an unclaimed free reward blocks checkout.
                affordable += (0 until SHOP_SLOTS).count { slot ->
                    world.shop.item(0, slot) >= 0 && world.shop.levelsBought(world, 0, slot) > 0 &&
                        balance >= world.shop.price(world, 0, slot)
                }
                if (spending) {
                    buys += shop(world, 0, if (style == Driver.EVASIVE) 0 else 1, 2, rng, secret = false)
                    if (roleBuyLegacySkill(world)) buys++
                }
                world.nextStage()
            }
            driver.drive(world, input[0])
            // Hold the same command in both builds. A melee pilot tracks the closest threat
            // even while its shield is recharging. Nonmelee controls use their normal weapon rules.
            if (setup.ramBenchmark && frame.melee) input[0].fire = input[0].aimX != 0f || input[0].aimY != 0f
            val shieldWasReady = frame.melee && p.shieldCooldown[0] == 0
            val dealt = p.dealt[0]
            if (spending && ticks % 120 == 0) world.activateTechnique(0)
            val hp = p.hp[0]
            if (ticks % 8 == 0) {
                val start = System.nanoTime()
                world.step(input)
                timed[samples++] = System.nanoTime() - start
            } else world.step(input)
            lostHp += (hp - p.hp[0]).coerceAtLeast(0)
            if (setup.ramBenchmark) {
                if (shieldWasReady) shieldReady++
                if (p.dealt[0] > dealt) {
                    damageTicks++
                    if (frame.melee && !shieldWasReady) depletedDamage += p.dealt[0] - dealt
                    if (frame.melee) for (j in 0 until world.enemies.count) {
                        kickPeak = max(kickPeak, hypot(world.enemies.kx[j], world.enemies.ky[j]))
                    }
                }
            }
            for (event in 0 until world.events.count) {
                when (world.events.kind[event]) {
                    Events.HOSTILE_SPAWN -> projectileSpawns++
                    Events.PLAYER_HIT -> if (world.events.ref[event] == 1) projectileHits++
                    Events.BOSS_IN -> if (firstBossSpawn < 0) firstBossSpawn = ticks
                    Events.BOSS_DOWN -> if (firstBossTicks < 0 && firstBossSpawn >= 0) firstBossTicks = ticks - firstBossSpawn
                }
            }
            if (ticks % 30 == 0) {
                sectors.fill(0)
                for (j in 0 until world.enemies.count) {
                    if (world.enemies.hp[j] <= 0f || Bestiary.of(world.enemies.type[j]).boss) continue
                    val dx = world.enemies.x[j] - p.x[0]
                    val dy = world.enemies.y[j] - p.y[0]
                    if (dx * dx + dy * dy > 450f * 450f) continue
                    val sector = ((atan2(dy, dx) + PI) / (PI / 4)).toInt().coerceIn(0, 7)
                    sectors[sector]++
                }
                val near = sectors.sum()
                if (near >= 3) {
                    formationSamples++
                    if (sectors.count { it > 0 } >= 3) surrounded++
                    clustered += sectors.max().toDouble() / near
                }
            }
            world.events.clear()
            ticks++
        }
        timed.sort(0, samples)
        val meanNs = if (samples > 0) timed.take(samples).average() else 0.0
        val p95Ns = if (samples > 0) timed[(ceil(samples * .95).toInt() - 1).coerceAtLeast(0)] else 0L
        val report = listOf(frame.name, difficulty.name, style.name, gearLabels[gear], equipped, spending, seed,
            ticks, world.stage, p.alive(0), world.victory, p.taken[0], lostHp, projectileSpawns, projectileHits,
            formationSamples, surrounded, clustered, p.earned[0], firstCoins, shops, affordable, buys,
            firstBossTicks, p.kills[0], world.bossesDown, meanNs, p95Ns) + readRoleMetrics(world)
        return if (!setup.ramBenchmark) report else report + listOf(setup.startStage,
            p.dealt[0], p.dealt[0] * TICK_HZ / max(1, ticks), damageTicks,
            shieldReady.toFloat() / max(1, ticks), depletedDamage, kickPeak)
    }

    private fun presetLateSkills(world: World, frame: TankEvolution) {
        for ((id, ranks) in listOf(Upgrades.DAMAGE to 5, Upgrades.MAX_HEALTH to 5,
            Upgrades.REGEN to 2, Upgrades.SPEED to 3, Upgrades.CALIBER to 4,
            Upgrades.RAM_DAMAGE to 4, Upgrades.SHIELD_RECHARGE to 3,
            Upgrades.FIRE_RATE to 4, Upgrades.RANGE to 4, Upgrades.PIERCE to 3)) {
            if (Upgrades.offered(id, frame) || frame.melee && id == Upgrades.CALIBER)
                world.devSetUpgrade(id, ranks)
        }
    }
}

fun main(args: Array<String>) {
    if (args[0] == "checksum") {
        println(GameBalance.CHECKSUM)
        return
    }
    val seed = args[2].toLong()
    val endurance = args[0] == "role-endurance"
    val ram = args[0] == "ram-combat"
    val lab = RoleCampaignLab()
    File(args[5]).bufferedWriter().use { writer ->
        writer.appendLine("case,frame,difficulty,style,loadout,slots,spending,seed,ticks,stage,alive,victory,hits,hp_lost," +
            "hostile_spawns,hostile_hit_events,formation_samples,surrounded,cluster_total,income,first_coins,shops,affordable,buys," +
            "boss_ticks,kills,bosses,step_mean_ns,step_p95_ns,decisions,projectile_checks,dodge_attempts,dodges," +
            "interception_attempts,interceptions,native_hostile_shots,native_hostile_hits,tactical_ns" +
            if (ram) ",start_stage,damage_dealt,effective_dps,damage_ticks,shield_uptime,damage_without_shield,contested_kick_peak" else "")
        for (index in args[3].toInt() until args[4].toInt()) {
            val setup = if (ram) ramScenario(seed, index) else scenario(seed, index, endurance)
            // A paired campaign must be independent of earlier cases in its shard.
            val runner = if (ram) RoleCampaignLab() else lab
            writer.appendLine((listOf(index) + runner.run(setup)).joinToString(","))
        }
    }
}
