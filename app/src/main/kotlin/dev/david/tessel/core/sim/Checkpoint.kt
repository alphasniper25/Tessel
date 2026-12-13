package dev.david.tessel.core.sim

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.UpgradeOffers
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.SkillTree
import dev.david.tessel.core.content.Scoring
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.ExpansionProfile
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.equipment.ArsenalForgeCodec
import dev.david.tessel.core.equipment.ArsenalSlot
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A run between stages, kept so a game can stop and carry on another day.
 * Only what lasts from one stage to the next is in it: who plays, their
 * health, coins, upgrades and statistics, and what the shop has on offer.
 * Enemies and shots are not; a run picks up in the shop before the stage it
 * stopped in. One taken at the very start of a run ([inShop] false) starts
 * that run over with the same players.
 */
class Checkpoint(
    val difficulty: Difficulty,
    val stage: Int,
    val tick: Int,
    val players: Int,
    val inShop: Boolean,
    val bossesDown: Int,
) {
    val present = BooleanArray(MAX_PLAYERS)
    val hp = IntArray(MAX_PLAYERS)
    val maxHp = IntArray(MAX_PLAYERS)
    val coins = IntArray(MAX_PLAYERS)
    val earned = IntArray(MAX_PLAYERS)
    val kills = IntArray(MAX_PLAYERS)
    val points = IntArray(MAX_PLAYERS)
    val fired = IntArray(MAX_PLAYERS)
    val dealt = FloatArray(MAX_PLAYERS)
    val taken = IntArray(MAX_PLAYERS)
    val downs = IntArray(MAX_PLAYERS)
    val revived = IntArray(MAX_PLAYERS)
    val levels = Array(MAX_PLAYERS) { IntArray(Upgrades.count) }
    val stock = Array(MAX_PLAYERS) { IntArray(SHOP_SLOTS) { -1 } }
    val locked = Array(MAX_PLAYERS) { BooleanArray(SHOP_SLOTS) }
    val quotes = Array(MAX_PLAYERS) { IntArray(SHOP_SLOTS) }
    val stockSaved = BooleanArray(MAX_PLAYERS)
    internal var loadedUpgradeCount = Upgrades.COOP_UPGRADE_COUNT
    internal var expandedSoloSkills = false
    val lastEvolutionStage = IntArray(MAX_PLAYERS)
    val upgradeSpent = Array(MAX_PLAYERS) { IntArray(Upgrades.count) }
    val evolution = Array(MAX_PLAYERS) { dev.david.tessel.core.content.TankEvolution.BASIC }
    val character = Array(MAX_PLAYERS) { CharacterDef.BALANCED }
    val appearance = Array(MAX_PLAYERS) { dev.david.tessel.core.content.TankLook() }
    val missionMask = IntArray(MAX_PLAYERS)
    val rerolls = IntArray(MAX_PLAYERS)
    val freeRerollsUsed=IntArray(MAX_PLAYERS)
    val skillNodes=LongArray(MAX_PLAYERS)
    val startingSkillNodes=LongArray(MAX_PLAYERS)
    val expansionProfiles=Array(MAX_PLAYERS){ExpansionProfile.EMPTY}
    val rankPowerBonus=Array(MAX_PLAYERS){IntArray(Upgrades.count)}
    val cardQuality=IntArray(MAX_PLAYERS)
    internal var utilityShop = false
    internal val rankOrder = arrayOfNulls<List<dev.david.tessel.core.content.CardRarity>>(Upgrades.count)
    internal val rankTiers = Array(MAX_PLAYERS) { ByteArray(Upgrades.count * dev.david.tessel.core.content.CardRarity.entries.size) }
    val runLayers = Array(MAX_PLAYERS) { dev.david.tessel.core.content.RunLayers.EMPTY }
    val techniqueCooldown=IntArray(MAX_PLAYERS)
    val heals = IntArray(MAX_PLAYERS)
    val perks = IntArray(MAX_PLAYERS)
    val perkOffer = Array(MAX_PLAYERS) { IntArray(Perks.OFFERED) { -1 } }

    /** Seconds of play so far. */
    val seconds: Int get() = tick / TICK_HZ

    /** Player [p]'s score as the run stood when it was saved. */
    fun score(p: Int = 0) = Scoring.total(
        difficulty, seconds, if (inShop) stage else 0, bossesDown, points[p],
        levels[p].sum() + (if (p == 0 && players == 1) soloArsenalProgress?.purchaseCount ?: 0 else 0), revived[p],
    )

    /** The stage played next when this run carries on. */
    val nextStage: Int get() = when {
        inShop -> stage + 1
        soloContract != null || coopContracts.any { it != null } -> stage
        else -> 1
    }

    /** Who sat in each seat: an id that stays with the phone, and the name it showed. The lobby fills these in. */
    val ids = LongArray(MAX_PLAYERS)
    val names = Array(MAX_PLAYERS) { "" }

    var campaignId:java.util.UUID?=null

    internal var soloArsenal = ArsenalLoadout.EMPTY
    internal var soloArsenalProgress: ArsenalRunProgress? = null
    internal var soloContract: StageContract? = null
    internal val coopLoadouts = Array(MAX_PLAYERS) { ArsenalLoadout.EMPTY }
    internal val coopContracts = arrayOfNulls<StageContract>(MAX_PLAYERS)

    internal val runXp = arrayOfNulls<RunXpProgress>(MAX_PLAYERS)

    fun write(): ByteArray {
        if (runXp.all { it == null }) return writeBody()
        val payloads = (0 until players).map { checkNotNull(runXp[it]).encode() }
        val body = writeBody()
        return ByteBuffer.allocate(4 + payloads.sumOf { it.size } + body.size).apply {
            put(88).put(80)
            if (players == 1) put(1).put(payloads.single().size.toByte())
            else put(2).put(players.toByte())
            payloads.forEach { put(it) }
            put(body)
        }.array()
    }

    private fun writeBody(): ByteArray {
        val raw = writeWithLoadout()
        val contract = soloContract
        val payload = if (contract == null) raw else {
            require(players == 1 && !inShop && StageContract.offered(stage))
            byteArrayOf('T'.code.toByte(), 'D'.code.toByte(), 1, contract.id.toByte()) + raw
        }
        if (!utilityShop && (0 until players).none { seat -> rankTiers[seat].any { it != 0.toByte() } }) return payload
        val tiers = dev.david.tessel.core.content.CardRarity.entries.size
        val mythic = (0 until players).any { seat ->
            (0 until Upgrades.count).any { id -> rankTiers[seat][id * tiers + tiers - 1] > 0 }
        }
        val ordered = players == 1 && rankOrder.any { ranks -> ranks != null && ranks != ranks.sorted() }
        val extended = mythic || ordered
        val storedTiers = if (extended) tiers else tiers - 1
        val orderBytes = if (extended) Upgrades.count + rankOrder.sumOf { it?.size ?: 0 } else 0
        return ByteBuffer.allocate(4 + players * Upgrades.count * storedTiers + orderBytes + payload.size).apply {
            put(84).put(80).put(if (extended) 3 else if (utilityShop) 2 else 1).put(players.toByte())
            for (p in 0 until players) for (id in 0 until Upgrades.count)
                put(rankTiers[p], id * tiers, storedTiers)
            if (extended) for (ranks in rankOrder) {
                put((ranks?.size ?: 0).toByte())
                ranks?.forEach { put(it.ordinal.toByte()) }
            }
            put(payload)
        }.array()
    }

    private fun writeWithLoadout(): ByteArray {
        val raw = writeCampaign()
        val progress = soloArsenalProgress
        val hasCoopContract = coopContracts.any { it != null }
        if (players > 1 && expandedSoloSkills && (hasCoopContract || coopLoadouts.any { it.items.isNotEmpty() })) {
            require(!hasCoopContract || !inShop && StageContract.offered(stage))
            return ByteBuffer.allocate(4 + players + (0 until players).sumOf { coopLoadouts[it].coopBytes() } + raw.size)
                .order(ByteOrder.LITTLE_ENDIAN).apply {
                    put(84).put(77).put(2).put(players.toByte())
                    for (seat in 0 until players) coopLoadouts[seat].writeCoop(this)
                    for (seat in 0 until players) put((coopContracts[seat]?.id ?: 0).toByte())
                    put(raw)
                }.array()
        }
        if (soloArsenal.items.isEmpty() && progress == null) return raw
        require(players == 1)
        val universal = soloArsenal.items.any(ArsenalForgeCodec::requiresUniversalFormat)
        val withForge = universal || soloArsenal.items.any(ArsenalForgeCodec::requiresExtension)
        val withPalette = withForge || soloArsenal.items.any { it.paletteId != null }
        val expanded = withPalette || soloArsenal.items.any { it.slot !in ArsenalSlot.base }
        val version = when {
            universal -> 6
            withForge -> 5
            withPalette -> 4
            expanded -> 3
            progress != null -> 2
            else -> 1
        }
        val headerBytes = if (expanded) 4 else 3
        val progressBytes = if (progress == null) 0 else if (expanded) ArsenalRunProgress.EXPANDED_BYTES else ArsenalRunProgress.BYTES
        return ByteBuffer.allocate(headerBytes + soloArsenal.bytes(withPalette, withForge, universal) + progressBytes + raw.size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('T'.code.toByte()).put('A'.code.toByte()).put(version.toByte())
            if (expanded) put(if (progress != null) 1 else 0)
            soloArsenal.write(this, withPalette, withForge, universal)
            progress?.write(this, expanded)
            put(raw)
        }.array()
    }

    private fun writeCampaign(): ByteArray {
        val raw=writeLegacy()
        val id=campaignId?:return raw
        return ByteBuffer.allocate(raw.size+19).order(ByteOrder.LITTLE_ENDIAN)
            .put(84).put(82).put(1).putLong(id.mostSignificantBits).putLong(id.leastSignificantBits).put(raw).array()
    }
    private fun writeLegacy(): ByteArray {
        val upgradeCount = if (expandedSoloSkills) Upgrades.count else Upgrades.COOP_UPGRADE_COUNT
        val buf = ByteBuffer.allocate(88 + players * (190 + upgradeCount * 8 + SHOP_SLOTS * 6 + ExpansionProfile.BYTES + 18)).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('T'.code.toByte())
        buf.put('C'.code.toByte())
        val commands=(0 until players).any { expansionProfiles[it].hasDroneCommands() }
        val finished=commands || (0 until players).any{p->
            (0 until upgradeCount).any { rankPowerBonus[p][it] > 0 } || runLayers[p].extraRanks!=0
        }
        val fitted=finished || (0 until players).any{expansionProfiles[it].hasFittings()}
        val graded=fitted || (0 until players).any{cardQuality[it]!=0}
        val layered=graded || (0 until players).any { runLayers[it].gates != 0 }
        val expanded=layered || expansionProfiles.take(players).any{!it.isEmpty()}
        buf.put((if(commands)COMMAND_FORMAT else if(finished)POWER_FORMAT else if(fitted)FITTING_FORMAT else if(graded)QUALITY_FORMAT else if(layered)LAYER_FORMAT else if(expanded)EXPANDED_FORMAT else FORMAT).toByte())
        buf.put(difficulty.ordinal.toByte())
        buf.putShort(stage.toShort())
        buf.putInt(tick)
        buf.put(players.toByte())
        buf.put((if (inShop) 1 else 0).toByte())
        buf.putShort(bossesDown.toShort())
        buf.put(upgradeCount.toByte())
        buf.put(SHOP_SLOTS.toByte())
        for (p in 0 until players) {
            buf.put((if (present[p]) 1 else 0).toByte())
            buf.putLong(ids[p])
            val name = names[p].encodeToByteArray().let { it.copyOf(minOf(it.size, 60)) }
            buf.put(name.size.toByte())
            buf.put(name)
            buf.putShort(hp[p].toShort())
            buf.putShort(maxHp[p].toShort())
            buf.putInt(coins[p])
            buf.putInt(earned[p])
            buf.putInt(kills[p])
            buf.putInt(points[p])
            buf.putInt(fired[p])
            buf.putFloat(dealt[p])
            buf.putInt(taken[p])
            buf.putInt(downs[p])
            buf.putInt(revived[p])
            for (u in 0 until upgradeCount) buf.put(levels[p][u].toByte())
            for (slot in 0 until SHOP_SLOTS) buf.putShort(stock[p][slot].toShort())
            buf.putInt(rerolls[p])
            buf.put(heals[p].toByte())
            buf.putInt(perks[p])
            for (k in 0 until Perks.OFFERED) buf.put(perkOffer[p][k].toByte())
            buf.put(character[p].ordinal.toByte())
            buf.putInt(missionMask[p])
            buf.putShort(appearance[p].code().toShort())
            buf.put(evolution[p].ordinal.toByte())
            buf.putShort(lastEvolutionStage[p].toShort())
            for(u in 0 until upgradeCount) buf.putInt(upgradeSpent[p][u])
            buf.put(if (stockSaved[p]) 1.toByte() else 0.toByte())
            for (slot in 0 until SHOP_SLOTS) {
                buf.put(if (locked[p][slot]) 1.toByte() else 0.toByte())
                buf.putInt(quotes[p][slot])
            }
            buf.putLong(skillNodes[p] or SkillGraph.fromLegacy(perks[p]))
            buf.put(freeRerollsUsed[p].coerceIn(0,3).toByte())
        }
        // Optional backward-readable tail; unchanged old saves have no tail.
        if(startingSkillNodes.any{it!=0L}||expanded){buf.putInt(0x52534348);for(p in 0 until players)buf.putLong(startingSkillNodes[p])}
        if(expanded){buf.putInt(0x4558504E);for(p in 0 until players){expansionProfiles[p].write(buf,fitted,commands);buf.putShort(techniqueCooldown[p].coerceIn(0,6000).toShort())}}
        if(layered)for(p in 0 until players)runLayers[p].write(buf,finished)
        if(graded)for(p in 0 until players)buf.putInt(cardQuality[p])
        if(finished)for(p in 0 until players)for (u in 0 until upgradeCount)buf.putShort(rankPowerBonus[p][u].toShort())
        val out = ByteArray(buf.position())
        buf.flip()
        buf.get(out)
        return out
    }

    companion object {
        /** Bump when the layout changes. Saves from a version before [OLDEST] are dropped rather than misread. */
        const val FORMAT = 8
        const val EXPANDED_FORMAT=11 // v10 used the profile without techniques; v9 was the discarded rework.
        const val LAYER_FORMAT=12
        const val QUALITY_FORMAT=13
        const val FITTING_FORMAT=14
        const val FINISH_FORMAT=15
        const val POWER_FORMAT=16
        const val COMMAND_FORMAT=17
        private const val OLDEST = 1

        /** Null when [bytes] are not a save this version can read. */
        fun read(bytes: ByteArray): Checkpoint? {
            if(bytes.size>32768)return null
            if (bytes.size >= 4 && bytes[0] == 88.toByte() && bytes[1] == 80.toByte()) {
                val marker = bytes[3].toInt() and 255
                val count = when (bytes[2].toInt()) {
                    1 -> if (marker == 32) 1 else return null
                    2 -> if (marker in 2..MAX_PLAYERS) marker else return null
                    else -> return null
                }
                val end = 4 + 32 * count
                if (end + 2 > bytes.size) return null
                if (bytes[end] == 88.toByte() && bytes[end + 1] == 80.toByte()) return null
                val wallets = List(count) { seat ->
                    RunXpProgress.decode(bytes.copyOfRange(4 + seat * 32, 36 + seat * 32)) ?: return null
                }
                val checkpoint = read(bytes.copyOfRange(end, bytes.size)) ?: return null
                if (checkpoint.players != count || checkpoint.runXp.any { it != null }) return null
                for ((seat, wallet) in wallets.withIndex()) checkpoint.runXp[seat] = wallet
                return checkpoint
            }
            if (bytes.size >= 7 && bytes[0].toInt() == 84 && bytes[1].toInt() == 80) {
                val count = bytes[3].toInt()
                val tiers = dev.david.tessel.core.content.CardRarity.entries.size
                val version = bytes[2].toInt()
                val storedTiers = if (version == 3) tiers else tiers - 1
                val stride = Upgrades.count * storedTiers
                var end = 4 + count * stride
                if (version !in 1..3 || count !in 1..MAX_PLAYERS || end > bytes.size || version == 3 && count != 1)
                    return null
                val order = arrayOfNulls<List<dev.david.tessel.core.content.CardRarity>>(Upgrades.count)
                if (version == 3) for (id in 0 until Upgrades.count) {
                    if (end >= bytes.size) return null
                    val length = bytes[end++].toInt()
                    if (length !in 0..127 || end + length > bytes.size) return null
                    if (length > 0) {
                        val ranks = List(length) { index ->
                            dev.david.tessel.core.content.CardRarity.entries.getOrNull(bytes[end + index].toInt()) ?: return null
                        }
                        if ((0 until tiers).any { tier -> ranks.count { it.ordinal == tier } != bytes[4 + id * tiers + tier].toInt() })
                            return null
                        order[id] = ranks
                        end += length
                    }
                }
                if (end + 3 > bytes.size ||
                    bytes[end].toInt() != 84 || bytes[end + 1].toInt().toChar() !in "ACDMR") return null
                val cp = read(bytes.copyOfRange(end, bytes.size))?.takeIf { it.players == count && it.expandedSoloSkills }
                    ?: return null
                cp.utilityShop = version >= 2
                order.copyInto(cp.rankOrder)
                for (p in 0 until count) {
                    for (id in 0 until Upgrades.count) {
                        val offset = 4 + p * stride + id * storedTiers
                        bytes.copyInto(cp.rankTiers[p], id * tiers, offset, offset + storedTiers)
                        val ranks = (0 until tiers).map { cp.rankTiers[p][id * tiers + it].toInt() }
                        val cap = if (cp.utilityShop && Upgrades.isUtility(id)) Upgrades.utilityCapacity(id) else cp.levels[p][id]
                        if (ranks.any { it < 0 } || ranks.sum() > cap) return null
                    }
                }
                return cp
            }
            if (bytes.size >= 4 && bytes[0].toInt() == 84 && bytes[1].toInt() == 77) {
                return runCatching {
                    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    buffer.position(2)
                    val version = buffer.get().toInt()
                    require(version in 1..2)
                    val count = buffer.get().toInt()
                    require(count in 2..MAX_PLAYERS)
                    val loadouts = List(count) { ArsenalLoadout.readCoop(buffer) }
                    val contracts = if (version == 2) List(count) {
                        val id = buffer.get().toInt()
                        if (id == 0) null else requireNotNull(StageContract.fromId(id))
                    } else List(count) { null }
                    require(buffer.remaining() >= 3 && buffer.get(buffer.position()).toInt() == 84 &&
                        buffer.get(buffer.position() + 1).toInt().toChar() in "CR")
                    val checkpoint = checkNotNull(read(bytes.copyOfRange(buffer.position(), bytes.size)))
                    require(checkpoint.players == count && checkpoint.expandedSoloSkills)
                    require(contracts.all { it == null } || !checkpoint.inShop && StageContract.offered(checkpoint.stage))
                    for (seat in 0 until count) {
                        checkpoint.coopLoadouts[seat] = loadouts[seat]
                        checkpoint.coopContracts[seat] = contracts[seat]
                    }
                    checkpoint
                }.getOrNull()
            }
            if (bytes.size >= 7 && bytes[0] == 'T'.code.toByte() && bytes[1] == 'D'.code.toByte()) {
                if (bytes[2].toInt() != 1 || bytes[4] != 'T'.code.toByte() ||
                    bytes[5].toInt().toChar() !in "ACR") return null
                val contract = StageContract.fromId(bytes[3].toInt()) ?: return null
                return read(bytes.copyOfRange(4, bytes.size))?.takeIf {
                    it.players == 1 && !it.inShop && StageContract.offered(it.stage)
                }?.also { it.soloContract = contract }
            }
            if (bytes.size >= 3 && bytes[0] == 'T'.code.toByte() && bytes[1] == 'A'.code.toByte()) {
                return try {
                    val version = bytes[2].toInt()
                    if (version !in 1..6) return null
                    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    buffer.position(3)
                    val expanded = version >= 3
                    val hasProgress = if (expanded) when (buffer.get().toInt()) {
                        0 -> false
                        1 -> true
                        else -> return null
                    } else version == 2
                    val loadout = ArsenalLoadout.read(buffer, allowEmpty = hasProgress, allowExtras = expanded, withPalette = version >= 4, withForge = version >= 5, universal = version >= 6)
                    val progress = if (hasProgress) ArsenalRunProgress.read(buffer, loadout, expanded) else null
                    val offset = buffer.position()
                    if (buffer.remaining() < 3 || bytes[offset] != 'T'.code.toByte() ||
                        bytes[offset+1] !in byteArrayOf('C'.code.toByte(), 'R'.code.toByte())) return null
                    read(bytes.copyOfRange(offset, bytes.size))?.takeIf { it.players == 1 }?.also {
                        it.soloArsenal = loadout
                        it.soloArsenalProgress = progress
                    }
                } catch (_: IllegalArgumentException) {
                    null
                } catch (_: BufferUnderflowException) {
                    null
                }
            }
            if(bytes.size>=22&&bytes[0].toInt()==84&&bytes[1].toInt()==82){
                if(bytes[2].toInt()!=1||bytes[19].toInt()!=84||bytes[20].toInt()!=67)return null
                val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);b.position(3)
                val id=java.util.UUID(b.long,b.long);if(id==java.util.UUID(0,0))return null
                return read(bytes.copyOfRange(19,bytes.size))?.also{it.campaignId=id}
            }
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return try {
                if (buf.get() != 'T'.code.toByte() || buf.get() != 'C'.code.toByte()) return null
                val format = buf.get().toInt()
                if (format !in OLDEST..COMMAND_FORMAT) return null // Read the discarded rework's format 9; write original format 8.
                val difficulty = Difficulty.entries.getOrNull(buf.get().toInt()) ?: return null
                val stage = buf.short.toInt()
                val tick = buf.int
                val players = buf.get().toInt()
                if (players !in 1..MAX_PLAYERS || stage < 1) return null
                val inShop = buf.get().toInt() != 0
                val bosses = buf.short.toInt()
                val upgrades = buf.get().toInt() and 0xFF
                val slots = buf.get().toInt() and 0xFF
                val cp = Checkpoint(difficulty, stage, tick, players, inShop, bosses)
                cp.loadedUpgradeCount = upgrades
                cp.expandedSoloSkills = upgrades == Upgrades.count
                for (p in 0 until players) {
                    cp.present[p] = buf.get().toInt() != 0
                    cp.ids[p] = buf.long
                    val name = ByteArray(buf.get().toInt() and 0xFF)
                    buf.get(name)
                    cp.names[p] = name.decodeToString()
                    cp.hp[p] = buf.short.toInt()
                    cp.maxHp[p] = buf.short.toInt()
                    cp.coins[p] = buf.int
                    cp.earned[p] = buf.int
                    cp.kills[p] = buf.int
                    // Saves from before the score existed start counting kill points from here.
                    if (format >= 2) cp.points[p] = buf.int
                    cp.fired[p] = buf.int
                    cp.dealt[p] = buf.float
                    cp.taken[p] = buf.int
                    cp.downs[p] = buf.int
                    cp.revived[p] = buf.int
                    // A save from a version with more or fewer kinds of upgrade keeps the ones both know.
                    for (u in 0 until upgrades) {
                        val level = buf.get().toInt()
                        if (u < Upgrades.count) cp.levels[p][u] = level.coerceIn(0, if (cp.expandedSoloSkills) 127 else Upgrades.of(u).maxLevel)
                    }
                    for (slot in 0 until slots) {
                        val item = if (format >= 4) buf.short.toInt() else buf.get().toInt()
                        if (slot < SHOP_SLOTS) cp.stock[p][slot] = if (format < 4) CardCode.migrateLegacy(item) else if (CardCode.valid(item)) item else -1
                    }
                    cp.rerolls[p] = if (format >= 4) buf.int.coerceAtLeast(0) else buf.get().toInt() and 0xFF
                    cp.heals[p] = (buf.get().toInt() and 0xFF).coerceIn(0, Upgrades.HEALS_PER_SHOP)
                    if (format >= 3) {
                        cp.perks[p] = buf.int
                        if(format==9){
                            // New-only Vital Core (bit 24) no longer exists in alpha.16.
                            if(cp.perks[p] and (1 shl 24)!=0){cp.maxHp[p]=(cp.maxHp[p]-2).coerceAtLeast(1);cp.hp[p]=cp.hp[p].coerceIn(0,cp.maxHp[p])}
                            cp.perks[p]=cp.perks[p] and ((1 shl Perks.count)-1)
                        }
                        for (k in 0 until Perks.OFFERED) {
                            val id = buf.get().toInt()
                            cp.perkOffer[p][k] = if (id in 0 until Perks.count) id else -1
                        }
                    }
                    if (format >= 4) {
                        cp.character[p] = CharacterDef.fromId(buf.get().toInt())
                        if (format >= 5) cp.missionMask[p] = buf.int and UpgradeOffers.LEGACY_MASK
                        if (format >= 6) cp.appearance[p] = dev.david.tessel.core.content.TankLook.fromCode(buf.short.toInt() and 0xFFFF)
                        if(format >= 7) {
                            cp.evolution[p] = dev.david.tessel.core.content.TankEvolution.fromId(buf.get().toInt())
                            cp.lastEvolutionStage[p] = buf.short.toInt().coerceAtLeast(0)
                            for(u in 0 until upgrades) { val spent=buf.int.coerceAtLeast(0); if(u<Upgrades.count) cp.upgradeSpent[p][u]=spent }
                        } else for(u in 0 until Upgrades.count) cp.upgradeSpent[p][u]=Upgrades.of(u).basePrice*cp.levels[p][u]
                        cp.stockSaved[p] = buf.get().toInt() != 0
                        for (slot in 0 until slots) {
                            val locked = buf.get().toInt() != 0
                            val quote = buf.int
                            if (slot < SHOP_SLOTS && locked && quote > 0 && CardCode.valid(cp.stock[p][slot])) {
                                cp.locked[p][slot] = true; cp.quotes[p][slot] = quote
                            }
                        }
                    } else cp.stockSaved[p] = cp.stock[p].any { it >= 0 }
                    if(format>=8){
                        cp.skillNodes[p]=(buf.long and SkillGraph.MASK) or SkillGraph.fromLegacy(cp.perks[p])
                        cp.freeRerollsUsed[p]=(buf.get().toInt() and 255).coerceIn(0,3)
                        if(format==9)repeat(9){buf.get()} // Discard incompatible reward-round history, per seat.
                    }else{
                        cp.skillNodes[p]=SkillGraph.fromLegacy(cp.perks[p])
                        val free=minOf(cp.rerolls[p],SkillTree.freeRefreshes(cp.perks[p]))
                        cp.freeRerollsUsed[p]=free
                        cp.rerolls[p]-=free
                    }
                    // Old unclaimed milestone offers must never become mandatory on upgrade.
                    for(k in cp.perkOffer[p].indices)if(SkillTree.isNode(cp.perkOffer[p][k]))cp.perkOffer[p][k]=-1
                }
                if(format in 10..COMMAND_FORMAT){
                    val legacy=format==10
                    val bytes=if(legacy)ExpansionProfile.BASE_BYTES else if(format>=COMMAND_FORMAT)ExpansionProfile.BYTES+2 else if(format>=FITTING_FORMAT)ExpansionProfile.FITTING_BYTES+2 else ExpansionProfile.PRE_FITTING_BYTES+2
                    if(buf.remaining()!=8+players*(8+bytes+(when(format){ COMMAND_FORMAT, POWER_FORMAT -> upgrades*2+4; FINISH_FORMAT -> upgrades; else -> 0 })+(if(format>=QUALITY_FORMAT)16 else if(format==LAYER_FORMAT)12 else 0))||buf.int!=0x52534348)return null
                    for(p in 0 until players)cp.startingSkillNodes[p]=dev.david.tessel.core.content.ResearchProgress.connectedMask(buf.long and cp.skillNodes[p])
                    if(buf.int!=0x4558504E)return null
                    for(p in 0 until players){cp.expansionProfiles[p]=ExpansionProfile.read(buf,legacy,format>=FITTING_FORMAT,format>=COMMAND_FORMAT);if(!legacy)cp.techniqueCooldown[p]=(buf.short.toInt() and 65535).coerceAtMost(6000)}
                    if(format>=LAYER_FORMAT)for(p in 0 until players)cp.runLayers[p]=dev.david.tessel.core.content.RunLayers.read(buf)
                    if(format>=QUALITY_FORMAT)for(p in 0 until players)cp.cardQuality[p]=buf.int.also{require(dev.david.tessel.core.content.UpgradeOffers.validQuality(it))}
                    if (format >= FINISH_FORMAT) for (p in 0 until players) for (id in 0 until upgrades) {
                        val bonus = if (format == FINISH_FORMAT) {
                            val code = buf.get().toInt()
                            require(code in 0..5)
                            if (code == 0) 0 else dev.david.tessel.core.content.CardRarity.entries[code-1].strengthPercent - 100
                        } else buf.short.toInt()
                        require(bonus >= 0)
                        if (id < Upgrades.count) {
                            val maxPerRank = if (players == 1 && format > FINISH_FORMAT)
                                Upgrades.rankPower(id, 1, dev.david.tessel.core.content.CardRarity.MYTHIC, true)
                                    .coerceAtLeast(150) else 150
                            require(bonus <= cp.levels[p][id] * maxPerRank)
                            cp.rankPowerBonus[p][id] = bonus
                        }
                    }
                    require(!buf.hasRemaining())
                }else if(format==8&&buf.remaining()==4+players*8){
                    if(buf.int!=0x52534348)return null
                    for(p in 0 until players)cp.startingSkillNodes[p]=dev.david.tessel.core.content.ResearchProgress.connectedMask(buf.long and cp.skillNodes[p])
                }
                cp
            } catch (_: BufferUnderflowException) {
                null
            } catch (_: IllegalArgumentException){
                null
            }
        }
    }
}
