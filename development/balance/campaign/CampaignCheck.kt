package dev.david.tessel.core.sim

import dev.david.tessel.core.content.*
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.rng.Rng
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Paired deterministic 60 Hz runs, shared permanent profiles and real combat/shop actions. */
private data class Account(val skills: Long, val gates: Int, val kits: List<ExpansionProfile>)

private fun account(level: String): Account {
    val ledger = Ledger()
    if (level == "partial") {
        ledger.grantTestCurrency(12000, 160)
        ledger.unlockPassiveCore()
        for (start in listOf(27,36,45)) {
            for (offset in listOf(1,3,6,8)) ledger.buyResearch(start + offset)
        }
        for (track in listOf(GeneralTrack.DAMAGE,GeneralTrack.REPAIR,GeneralTrack.MOVEMENT)) {
            check(ledger.buyLayer(track))
        }
        ledger.buyTankCore()
        for (frame in TankEvolution.entries.filter { it.tier <= 1 }) {
            ledger.unlockTank(frame)
            for (effect in TankMastery.effects) {
                ledger.buyTankResearch(frame,TankMastery.id(frame,effect,1,true))
                for (rank in 1..3) ledger.buyTankResearch(frame,TankMastery.id(frame,effect,rank))
            }
        }
        check(java.lang.Long.bitCount(ledger.researchSkills) in 10..25)
        check(ledger.ownsTank(TankEvolution.TWIN))
    } else if (level == "max") {
        ledger.buyEverything()
        repeat(ledger.prestigeLimit(null)) { cycle ->
            check(ledger.prestige(null,cycle))
            ledger.buyEverything()
        }
        ledger.maxTankTree()
    }
    return Account(ledger.researchSkills, ledger.runGates, (0..3).map { ability ->
        ledger.equippedProfile(TankEvolution.entries.associateWith {
            TankLoadout(ability=ability,droneMode=ability % 3).withMode(ability % 3)
        })
    })
}

fun main(args: Array<String>) {
    val seeds = args.getOrNull(0)?.toInt() ?: 8
    val pool = Executors.newFixedThreadPool(args.getOrNull(1)?.toInt() ?: 3)
    val stress = args.getOrNull(2) == "endgame"
    val firstSeed = args.getOrNull(3)?.toLong() ?: if (stress) 77900L else 77500L
    val jobs = mutableListOf<java.util.concurrent.Future<*>>()
    println("difficulty,account,seed,seats,skill,stage,outcome,ticks,frame,purchases,firstBuys,wallet,lastTenBuys,passives,complete39,complete49,earned")
    for (level in if (stress) listOf("max") else listOf("fresh","partial","max")) {
        val account = account(level)
        for (d in if (stress) listOf(Difficulty.IMPOSSIBLE) else Difficulty.entries) for (i in 0 until seeds) jobs.add(pool.submit {
            val seed = firstSeed + i
            val n = if (stress) listOf(1,2,4,8)[i%4] else if (level == "max" && d == Difficulty.IMPOSSIBLE && i % 8 == 7) 4 else 1 + i % 2
            val skill = if (stress) 2 else i % 3
            val rng = Rng(seed)
            val w = World(seed)
            w.reset(n,seed,d)
            val agents = Array(n) { p ->
                w.players.chooseCharacter(p,CharacterDef.entries[(i + p) % 4],d.bonusHp)
                w.players.seedResearch(p,account.skills)
                w.players.expansionProfiles[p] = account.kits[(i / 2 + p) % 4]
                w.players.runLayers[p] = RunLayers(account.gates)
                Agent(skill,(i + p) % 4,rng)
            }
            val inputs = Array(MAX_PLAYERS) { PlayerInput() }
            var purchases = 0
            var late = 0
            var first = -1
            var passives = 0
            var done39 = -1
            var done49 = -1
            while (!w.over && w.tick < 60*60*60) {
                if (w.phase == Phase.SHOP) {
                    for (p in 0 until n) {
                        val bought = shop(w,p,(i+p)%4,skill,rng,i%5==4)
                        // Spend surplus through ordinary checkout, including the tree unlocked by Buy All.
                        val pl = w.players
                        for (node in SkillGraph.nodes) {
                            if (w.shop.buySkill(w,p,node.id) && p == 0) passives++
                        }
                        do {
                            var changed = false
                            val actions = GeneralTrack.entries.map { RunLayers.action(it,pl.runLayers[p].rank(it)) } +
                                RunLayers.sideParents.indices.map { RunLayers.sideAction(it,pl.runLayers[p].sideRank(it)) }
                            for (action in actions) if (w.shop.buySkill(w,p,action)) {
                                changed = true
                                if (p == 0) passives++
                            }
                        } while (changed)
                        if (p == 0 && w.stage in listOf(39,49)) {
                            val frame = pl.evolution[p]
                            val allCards = (0 until Upgrades.count).none { id ->
                                Upgrades.offered(id,frame) && Upgrades.availableAt(id,w.stage) &&
                                    pl.usefulCardLevels(p,id,Upgrades.runCap(id)-pl.levels[p][id]) > 0
                            }
                            val layers = pl.runLayers[p]
                            val complete = allCards && GeneralTrack.entries.all { layers.rank(it) == layers.limit(it) } &&
                                RunLayers.sideParents.indices.all { layers.sideRank(it) == layers.sideLimit(it) } &&
                                SkillGraph.nodes.all { pl.skillMask(p) and SkillGraph.bit(it.id) != 0L }
                            if (w.stage == 39) done39 = if (complete) 1 else 0
                            else done49 = if (complete) 1 else 0
                        }
                        if (p == 0) {
                            purchases += bought
                            if (w.stage == 1) first = bought
                            if (w.stage >= 40) late += bought
                        }
                    }
                    w.nextStage()
                }
                for (p in 0 until n) {
                    agents[p].drive(w,p,inputs[p])
                    // Seek lingering targets when the wave has finished spawning.
                    if (w.phase == Phase.CLEAR && w.players.alive(p) && w.tick % 300 < 180) {
                        val e = w.enemies
                        val nearest = (0 until e.count).filter { e.hp[it] > 0 && !w.core.docked(it) }.minByOrNull {
                            val dx = e.x[it]-w.players.x[p]; val dy = e.y[it]-w.players.y[p]; dx*dx+dy*dy
                        }
                        if (nearest != null) {
                            val dx=e.x[nearest]-w.players.x[p]; val dy=e.y[nearest]-w.players.y[p]
                            val dist=kotlin.math.sqrt(dx*dx+dy*dy).coerceAtLeast(.001f)
                            inputs[p].aimX=dx/dist; inputs[p].aimY=dy/dist; inputs[p].fire=true
                            if (dist > 100f || w.players.evolution[p].melee) {
                                inputs[p].moveX=dx/dist; inputs[p].moveY=dy/dist
                            }
                        }
                    }
                    if (w.tick % 60 == 0 && w.enemies.count > 0) w.activateTechnique(p)
                }
                w.step(inputs)
                w.events.clear()
            }
            val result = if (w.victory) "win" else if (w.over) "loss" else "timeout"
            println(listOf(d,level,seed,n,skill,w.stage,result,w.tick,w.players.evolution[0],
                purchases,first,w.players.coins[0],late,passives,done39,done49,w.players.earned[0]).joinToString(","))
        })
    }
    pool.shutdown()
    for (job in jobs) job.get()
    check(pool.awaitTermination(1,TimeUnit.MINUTES))
}
