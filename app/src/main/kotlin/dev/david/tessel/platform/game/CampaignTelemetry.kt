package dev.david.tessel.platform.game

import android.content.Context
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.net.Snapshot
import dev.david.tessel.core.net.Wire
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.CombatTelemetry
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.core.sim.World
import dev.david.tessel.platform.dev.GameplayTelemetry
import java.util.UUID

/** Export only the local seat. A remote host's snapshots provide counters, not a local replay. */
internal class CampaignTelemetry(context: Context) {
    private val journal = GameplayTelemetry.get(context)
    private var lastSampleTick = -1
    private var lastFrame = -1
    private var lastPhase: Phase? = null
    private var lastStage = -1
    private var lastTick = 0
    private var lastGuestSequence = -1L
    private var lastGuestPoints: Int? = null
    private var lastGuestLevel: Int? = null
    private val lastAcceptedSkill = arrayOfNulls<ByteArray>(MAX_PLAYERS)
    private var lastEarned = -1
    private var lastHp = -1
    private var lastTaken = -1
    private var lastShield = -1
    private var lastDealt = -1f
    private var statsNanos = 0L
    private var statsSamples = 0
    private var assisted = false
    private var observedWorld: World? = null
    val enabled get() = journal.enabled
    val recording get() = journal.recording

    fun begin(id: UUID?, resumed: Boolean, role: Role, world: World, test: Boolean) {
        if (!journal.enabled) return
        reset()
        val player = world.players
        assisted = test || world.cataclysmPrototype
        journal.begin(id, resumed, world.stage, world.tick, metadata(role, test || world.cataclysmPrototype) + mapOf(
            "cataclysm_prototype" to world.cataclysmPrototype,
            "seed" to world.sessionSeed.toString(), "difficulty" to world.difficulty.name,
            "frame" to player.evolution[0].name, "team_size" to world.playerCount,
            "gear" to player.arsenalLoadouts[0].items.map {
                mapOf("type" to it.archetype.id, "rarity" to it.rarity.id, "affinity" to it.skillAffinity)
            },
        ))
        if (recording) {
            observedWorld = world
            world.xpAwardTelemetry = { seat, source, amount, levelBefore, pointsBefore ->
                world.xpFor(seat)?.let { wallet ->
                    emit(world, "xp_awarded", mapOf("seat" to seat, "source" to source, "xp_milli" to amount,
                        "level" to wallet.level, "sp_before" to pointsBefore, "sp_after" to wallet.unspent))
                    if (wallet.level > levelBefore) {
                        emit(world, "level_up", mapOf("seat" to seat, "before" to levelBefore, "after" to wallet.level))
                        emit(world, "sp_awarded", mapOf("seat" to seat, "amount" to wallet.unspent - pointsBefore,
                            "sp_before" to pointsBefore, "sp_after" to wallet.unspent))
                    }
                }
            }
            world.combatTelemetry = CombatTelemetry { event, seat, source, amount, flag, kind ->
                if (seat == 0 && recording) {
                    lastTick = world.tick
                    journal.event(event.name.lowercase(), world.stage, world.tick, mapOf(
                        "source" to source, "amount" to amount, "flag" to flag, "kind" to kind,
                        "saw_speed" to world.players.sawSpeed[0].takeIf { kind == "saw" },
                    ))
                }
            }
        }
        stage(world)
    }

    fun beginGuest(id: UUID?, resumed: Boolean, host: Snapshot, seat: Int, world: World, test: Boolean) {
        if (!journal.enabled) return
        reset()
        assisted = test
        journal.begin(id, resumed, host.stage, host.tick, metadata(Role.CLIENT, test) + mapOf(
            "difficulty" to host.difficulty.name, "frame" to host.evolution[seat].name, "team_size" to host.playerCount,
            "gear" to world.players.arsenalLoadouts[seat].items.map {
                mapOf("type" to it.archetype.id, "rarity" to it.rarity.id, "affinity" to it.skillAffinity)
            },
        ))
    }

    private fun metadata(role: Role, test: Boolean) = mapOf(
        "build" to BuildConfig.VERSION_CODE, "source" to BuildConfig.TESSEL_SOURCE_REVISION,
        "balance_checksum" to GameBalance.CHECKSUM, "ruleset" to "campaign-${dev.david.tessel.core.net.Wire.VERSION}",
        "role" to role.name.lowercase(), "assisted" to test, "input_hz" to journal.samplesPerSecond,
    )

    private fun reset() {
        lastSampleTick = -1
        lastFrame = -1
        lastPhase = null
        lastStage = -1
        lastTick = 0
        lastGuestSequence = -1
        lastEarned = -1
        lastHp = -1
        lastTaken = -1
        lastShield = -1
        lastDealt = -1f
        statsSamples = 0
        statsNanos = 0
    }

    fun step(world: World, input: PlayerInput, simElapsedNs: Long, assistedNow: Boolean) {
        if (!recording) return
        lastTick = world.tick
        if (assistedNow && !assisted) {
            assisted = true
            journal.event("assisted", world.stage, world.tick)
        }
        val pl = world.players
        statsSamples++
        statsNanos += simElapsedNs
        if (lastStage != world.stage || lastPhase != world.phase || lastFrame != pl.evolution[0].ordinal) stage(world)
        val hp = pl.hp[0]
        val dealt = pl.dealt[0]
        val taken = pl.taken[0]
        val shield = pl.shieldCooldown[0]
        val changedHp = lastHp >= 0 && lastHp != hp
        val changedDamage = lastDealt >= 0f && lastDealt != dealt || lastTaken >= 0 && lastTaken != taken
        if (changedHp || changedDamage || lastShield >= 0 && (lastShield == 0) != (shield == 0)) {
            journal.event("combat_delta", world.stage, world.tick, mapOf(
                "dealt" to if (lastDealt < 0f) 0f else dealt - lastDealt,
                "taken" to if (lastTaken < 0) 0 else taken - lastTaken,
                "hp_delta" to if (lastHp < 0) 0 else hp - lastHp, "shield_ready" to (shield == 0),
            ))
        }
        lastHp = hp
        lastDealt = dealt
        lastTaken = taken
        lastShield = shield
        if (lastEarned >= 0 && pl.earned[0] != lastEarned) journal.event(
            "income", world.stage, world.tick, mapOf("amount" to pl.earned[0] - lastEarned, "coins" to pl.coins[0]),
        )
        lastEarned = pl.earned[0]
        if (world.tick - lastSampleTick >= TICK_HZ / journal.samplesPerSecond) {
            lastSampleTick = world.tick
            journal.event("input", world.stage, world.tick, inputFields(input) + mapOf(
                "x" to pl.x[0], "y" to pl.y[0],
                "vx" to ((pl.x[0] - pl.prevX[0]) * TICK_HZ), "vy" to ((pl.y[0] - pl.prevY[0]) * TICK_HZ),
                "saw_speed" to pl.sawSpeed[0], "enemy_count" to world.enemies.count,
            ))
        }
    }

    private fun inputFields(input: PlayerInput) = mapOf(
        "move_x" to input.moveX, "move_y" to input.moveY, "aim_x" to input.aimX, "aim_y" to input.aimY,
        "fire" to input.fire, "ability" to input.ability,
    )

    fun stage(world: World) {
        if (!recording) return
        val pl = world.players
        lastStage = world.stage
        lastTick = world.tick
        lastFrame = pl.evolution[0].ordinal
        lastPhase = world.phase
        journal.event("stage", world.stage, world.tick, mapOf(
            "phase" to world.phase.name, "frame" to pl.evolution[0].name, "hp" to pl.hp[0],
            "max_hp" to pl.maxHp[0], "coins" to pl.coins[0], "earned" to pl.earned[0],
            "damage" to pl.damage(0), "move_speed" to pl.moveSpeed(0), "regen_ticks" to pl.regenIntervalTicks(0),
            "fire_rate" to pl.fireRate(0), "resistance" to pl.damageResistance(0), "ram_damage" to pl.ramDamage(0),
            "mastery_rank" to pl.techniqueRank(0), "ability" to pl.expansionProfiles[0].choice(pl.evolution[0]),
            "weapon_mode" to pl.expansionProfiles[0].droneCommand(pl.evolution[0]),
            "contract" to world.stageContracts[0]?.id,
        ))
    }

    fun events(world: World) {
        if (!recording) return
        val events = world.events
        for (i in 0 until events.count) {
            val who = events.who[i]
            val ref = events.ref[i]
            val key = when (events.kind[i]) {
                Events.ENEMY_HIT -> if (ref == 1) "enemy_hit" else continue
                Events.ENEMY_KILLED -> if (events.owner[i] == 0) "enemy_killed" else continue
                Events.PLAYER_HIT -> if (who == 0) "player_hit" else continue
                Events.PLAYER_DOWN -> if (who == 0) "player_down" else continue
                Events.TECHNIQUE -> if (who == 0) "ability" else continue
                Events.REVIVED -> if (who == 0) "revived" else continue
                Events.BOSS_IN -> "boss_in"
                Events.BOSS_DOWN -> "boss_down"
                Events.STAGE_CLEAR -> "stage_clear"
                else -> continue
            }
            journal.event(key, world.stage, world.tick, mapOf(
                "type_id" to who, "ref" to ref, "critical" to (key == "enemy_hit" && events.angle[i] != 0f),
            ))
        }
    }

    fun guest(snapshot: Snapshot, seat: Int, input: PlayerInput) {
        if (!recording || lastGuestSequence == snapshot.seq) return
        lastEarned = snapshot.earned[seat]
        lastTaken = snapshot.taken[seat]
        lastDealt = snapshot.dealt[seat].toFloat()
        lastGuestSequence = snapshot.seq
        val points = snapshot.xpPoints[seat]
        val level = snapshot.xpLevel[seat]
        if (level > 0) {
            if (lastGuestPoints != null && (points != lastGuestPoints || level != lastGuestLevel)) {
                journal.event("xp_snapshot_received", snapshot.stage, snapshot.tick, mapOf(
                    "seat" to seat, "sp_before" to lastGuestPoints, "sp_after" to points,
                    "level_before" to lastGuestLevel, "level_after" to level))
            }
            lastGuestPoints = points
            lastGuestLevel = level
        }
        lastTick = snapshot.tick
        val phaseChanged = lastPhase != snapshot.phase || lastStage != snapshot.stage ||
            lastFrame != snapshot.evolution[seat].ordinal
        if (phaseChanged) {
            lastPhase = snapshot.phase
            lastStage = snapshot.stage
            lastFrame = snapshot.evolution[seat].ordinal
            journal.event("stage", snapshot.stage, snapshot.tick, mapOf(
                "phase" to snapshot.phase.name, "frame" to snapshot.evolution[seat].name,
                "hp" to snapshot.hp[seat], "max_hp" to snapshot.maxHp[seat], "coins" to snapshot.coins[seat],
                "earned" to snapshot.earned[seat], "damage" to snapshot.damage[seat],
                "move_speed" to snapshot.moveSpeed[seat], "fire_rate" to snapshot.fireRate[seat],
                "mastery_rank" to snapshot.techniqueRank[seat], "ability" to snapshot.abilityChoice[seat],
                "weapon_mode" to snapshot.droneCommand[seat],
            ))
        }
        if (lastSampleTick < 0 || snapshot.tick - lastSampleTick >= TICK_HZ / journal.samplesPerSecond) {
            lastSampleTick = snapshot.tick
            journal.event("input", snapshot.stage, snapshot.tick, inputFields(input) + mapOf(
                "x" to snapshot.px[seat], "y" to snapshot.py[seat], "hp" to snapshot.hp[seat],
                "dealt_total" to snapshot.dealt[seat], "taken_total" to snapshot.taken[seat],
                "earned" to snapshot.earned[seat], "kills" to snapshot.kills[seat],
            ))
        }
    }

    fun shop(world: World) {
        if (!recording) return
        val pl = world.players
        val s = world.shop
        val ranks = (0 until Upgrades.count).filter { s.offered(world, 0, it) }.map {
            listOf(it, s.ownedRanks(world, 0, it), s.structuralCapacity(world, 0, it), s.remainingLevels(world, 0, it))
        }
        val offers = (0 until SHOP_SLOTS).map { slot -> card(world, slot) }
        val future = s.futureProgression(world, 0)
        val eligible = s.eligibleOfferCount(world, 0)
        val promotionQuotes = if (s.directPromotions(world)) ranks.flatMap { row ->
            val id = row.first()
            s.ownedRarities(world, 0, id).mapIndexedNotNull { i, tier -> s.promotionPrice(world, 0, id, i + 1, tier) }
        } else emptyList()
        val reason = when {
            s.perkPending(0) -> "reward_pending"
            !future -> "effective_cap"
            s.directPromotions(world) && eligible == 0 -> "no_eligible_new_nodes"
            (0 until SHOP_SLOTS).any { s.canBuy(world, 0, it) } -> "affordable"
            offers.any { (it["upgrade"] as Int) >= 0 } -> "offers_unavailable_or_unaffordable"
            s.directPromotions(world) && !s.canReroll(world, 0) -> "cannot_afford_reroll"
            ranks.any { it[3] > 0 } -> "empty_shelf"
            else -> "stage_or_promotion_gate"
        }
        journal.event("shop", world.stage, world.tick, mapOf(
            "frame" to pl.evolution[0].name, "coins" to pl.coins[0], "earned" to pl.earned[0],
            "ranks" to ranks, "offers" to offers, "future" to future, "availability" to reason,
            "reroll_price" to s.rerollPrice(world, 0), "free_rerolls" to s.freeRefreshesLeft(world, 0),
            "can_reroll" to s.canReroll(world, 0), "eligible_new_lanes" to eligible,
            "promotable_ranks" to promotionQuotes.size,
            "affordable_promotions" to promotionQuotes.count { it <= pl.coins[0] },
        ))
    }

    fun card(world: World, slot: Int): Map<String, Any?> {
        val s = world.shop
        return mapOf("slot" to slot, "upgrade" to s.item(0, slot), "rarity" to s.rarity(0, slot).name,
            "cost" to s.price(world, 0, slot), "ranks" to s.levelsBought(world, 0, slot),
            "promotion" to s.isPromotion(0, slot), "affordable" to s.canBuy(world, 0, slot))
    }

    fun guestShop(snapshot: Snapshot, seat: Int) {
        if (!recording) return
        val ability = snapshot.ability
        journal.event("shop", snapshot.stage, snapshot.tick, mapOf(
            "frame" to snapshot.evolution[seat].name, "coins" to snapshot.coins[seat], "earned" to snapshot.earned[seat],
            "offers" to (0 until SHOP_SLOTS).map { slot -> mapOf(
                "slot" to slot, "upgrade" to snapshot.shopItem[slot], "rarity" to snapshot.shopRarity[slot].name,
                "cost" to snapshot.shopPrice[slot], "ranks" to snapshot.shopLevels[slot],
                "affordable" to snapshot.shopAffordable[slot],
            ) },
            "xp_ranks" to snapshot.xpCapacity.indices.filter { snapshot.xpCapacity[it] > 0 }.map { id ->
                listOf(id, ability?.ranks?.getOrNull(id) ?: 0, snapshot.xpCapacity[id], snapshot.xpUseful[id])
            },
            "ranks" to ability?.let { a -> a.ranks.indices.filter { a.caps[it] >= 0 }.map { listOf(it, a.ranks[it], a.caps[it]) } },
            "reroll_price" to snapshot.rerollPrice, "free_rerolls" to snapshot.freeRefreshesLeft,
        ))
    }

    fun guestIntent(snapshot: Snapshot?, type: String, data: Map<String, Any?> = emptyMap()) {
        if (recording && snapshot != null) journal.event("shop_intent", snapshot.stage, snapshot.tick, data + ("action" to type))
    }

    fun guestSkillAttempt(snapshot: Snapshot?, seat: Int, id: Int, promote: Boolean) {
        if (!recording || snapshot == null || id !in 0 until Upgrades.count) return
        val owned = snapshot.ability?.ranks?.getOrNull(id)
        journal.event("skill_attempt", snapshot.stage, snapshot.tick, mapOf(
            "seat" to seat, "source" to "client_send", "upgrade" to id, "promotion" to promote,
            "rank_current" to owned,
            "true_cap" to owned?.plus(snapshot.xpUseful[id]), "structural_cap" to snapshot.xpCapacity[id], "available_now" to snapshot.xpUseful[id],
            "sp_before" to snapshot.xpPoints[seat]))
    }

    fun hostSkillPacket(world: World, seat: Int, bytes: ByteArray, receive: () -> Unit) {
        if (!recording || seat !in 1 until world.playerCount || bytes.size != 17 || Wire.typeOf(bytes) != Wire.ACTION) {
            receive()
            return
        }
        val payload = Wire.open(bytes)
        val kind = payload.get().toInt()
        if (kind != Wire.BUY_XP_RANK && kind != Wire.PROMOTE_XP_RANK) {
            receive()
            return
        }
        val id = payload.get().toInt()
        val stage = payload.get().toInt()
        val points = payload.short.toInt()
        val epoch = payload.long
        val walletBefore = world.xpFor(seat)?.unspent
        val rejected = when {
            lastAcceptedSkill[seat]?.contentEquals(bytes) == true -> "duplicate"
            stage != world.stage -> "stage_mismatch"
            epoch != world.xpActionEpoch -> "epoch_mismatch"
            points != walletBefore -> "stale_sp"
            else -> null
        }
        observeSkill(world, seat, id, kind == Wire.PROMOTE_XP_RANK, "host_receive", rejected) { receive() }
        if (walletBefore != world.xpFor(seat)?.unspent) lastAcceptedSkill[seat] = bytes.copyOf()
    }

    fun observeSkill(world: World, seat: Int, id: Int, promote: Boolean, source: String,
        packetRejection: String? = null, action: () -> Unit) {
        if (!recording) {
            action()
            return
        }
        val shop = world.shop
        val valid = id in 0 until Upgrades.count && Upgrades.offeredForXp(id) && shop.offered(world, seat, id)
        val before = world.xpFor(seat)?.unspent
        val rank = if (valid) shop.ownedRanks(world, seat, id) else null
        val structural = if (valid) shop.structuralCapacity(world, seat, id) else null
        val available = if (valid) shop.remainingLevels(world, seat, id) else 0
        val cap = rank?.plus(available)
        val cost = if (promote) 1 else shop.xpRankCost(id)
        fun damage(): Float = with(world.players) {
            when {
                evolution[seat].melee -> ramStrikeDamage(seat)
                evolution[seat].drones -> droneImpact(seat)
                else -> damage(seat)
            }
        }
        val damageBefore = damage()
        val fields = mapOf("seat" to seat, "source" to source, "upgrade" to id, "promotion" to promote,
            "rank_current" to rank, "true_cap" to cap, "structural_cap" to structural, "available_now" to available,
            "sp_before" to before, "sp_cost" to cost, "effective_damage_before" to damageBefore)
        emit(world, "skill_attempt", fields)
        val reason = packetRejection ?: when {
            world.phase != Phase.SHOP -> "not_in_shop"
            before == null -> "no_xp_wallet"
            !valid -> "unavailable_skill"
            shop.perkPending(seat) -> "reward_pending"
            before < cost -> "insufficient_sp"
            !promote && available == 0 -> "rank_cap"
            promote && shop.xpPromotion(world, id, seat) == null -> "promotion_cap"
            else -> "action_unavailable"
        }
        action()
        val after = world.xpFor(seat)?.unspent
        val result = fields + mapOf("sp_after" to after, "rank_after" to if (valid) shop.ownedRanks(world, seat, id) else null,
            "effective_damage_after" to damage())
        if (after != before) emit(world, "skill_applied", result)
        else emit(world, "skill_rejected", result + ("reason" to reason))
    }

    fun emit(world: World, type: String, data: Map<String, Any?> = emptyMap()) {
        if (recording) journal.event(type, world.stage, world.tick, data)
    }

    fun finish(outcome: String) {
        observedWorld?.combatTelemetry = null
        observedWorld?.xpAwardTelemetry = null
        observedWorld = null
        if (!recording) return
        if (lastStage > 0) journal.event("summary", lastStage, lastTick, mapOf(
            "sim_steps" to statsSamples, "sim_ns" to statsNanos, "assisted" to assisted,
            "earned" to lastEarned, "taken" to lastTaken, "dealt" to lastDealt,
        ))
        journal.finish(outcome)
    }
}
