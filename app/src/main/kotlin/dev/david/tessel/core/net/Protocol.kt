package dev.david.tessel.core.net

import dev.david.tessel.core.content.Upgrades

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Elite
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.CardCode
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.DroneWing
import dev.david.tessel.core.sim.MAX_COINS
import dev.david.tessel.core.sim.MAX_ENEMIES
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.core.sim.World
import java.nio.ByteBuffer
import kotlin.math.PI

private const val ANGLE_SCALE = (127 / PI).toFloat()

/**
 * Kills and hits beyond this many in one snapshot are dropped. They only make
 * shards, and the cap keeps the worst case under the radio's message limit.
 */
const val SNAPSHOT_EVENTS = 200

/** Enemy health travels in sixteenths; this value means "a boss, do not guess". */
private const val HP_SCALE = 16f
private const val UNKNOWN_HP = 0xFFFF

/** Enemy shots fired, or used up, that one snapshot can carry. */
const val SNAPSHOT_SHOTS = 1024

/** Largest message Nearby Connections sends as a single bytes payload. */
const val MAX_MESSAGE = 32 * 1024

/** Velocities of enemy shots travel in eighths of a unit per second, so a shot that flies seven seconds drifts less than a unit. */
private const val SPEED_SCALE = 8f

/** Encoding and decoding of the two messages that carry the game itself. */
object Protocol {
    /**
     * The world as player [forPlayer] needs it. No bullets travel at all:
     * each phone flies its own shots, makes everyone else's from their shot
     * events, and flies enemy shots from [born] (fired since the last
     * snapshot) until [gone] says one was used up.
     * Entity ids travel as their low 16 bits; they only pair up the same body
     * between two snapshots a moment apart, and ids that far apart never meet.
     */
    fun writeSnapshot(
        buf: ByteBuffer,
        w: World,
        paused: Boolean,
        waiting: Boolean,
        ready: Int,
        outbox: Events,
        born: Events,
        gone: Events,
        forPlayer: Int,
        echo: Echo,
        breaking: Boolean = false,
        campaign: CampaignMessage? = null,
        encounters: EncounterReport? = null,
    ) {
        Wire.begin(buf, Wire.SNAPSHOT)
        buf.putInt(echo.seq)
        buf.putInt(echo.stamp)
        buf.putInt(echo.echo)
        buf.putShort(echo.held.coerceIn(0, Short.MAX_VALUE.toInt()).toShort())
        buf.putInt(w.tick)
        buf.put(w.stage.coerceAtMost(255).toByte())
        buf.put(w.phase.ordinal.toByte())
        buf.putInt(w.stageTicks)
        buf.put(((if (paused) 1 else 0) or (if (waiting) 2 else 0) or (if (breaking) 4 else 0) or (if (w.victory) 8 else 0) or (w.clearSecondsLeft.coerceAtMost(15) shl 4)).toByte())
        buf.put(w.difficulty.ordinal.toByte())
        buf.put(w.playerCount.toByte())
        buf.put(ready.toByte())
        val pl = w.players
        var present = 0
        for (p in 0 until w.playerCount) if (pl.present[p]) present = present or (1 shl p)
        buf.put(present.toByte())
        // Five bits identify the boss. The next two carry its actual attack phase.
        val boss=w.bossType()
        buf.put((if(boss<0)255 else boss or ((w.bossPhase()-1) shl 5)).toByte())
        buf.put((w.bossHealth() * 255).toInt().coerceIn(0, 255).toByte())
        buf.put(w.bossesDown.coerceAtMost(255).toByte())
        val d = w.duel
        buf.put((if (d.on) 1 else 0).toByte())
        buf.put(d.round.coerceAtMost(255).toByte())
        buf.put(d.target.toByte())
        buf.put((if (d.pause == 0) 0 else (d.pause / TICK_HZ + 1).coerceAtMost(255)).toByte())
        buf.put(d.roundWinner.toByte())
        buf.put(d.champion.toByte())
        buf.put(w.core.form.toByte())
        buf.put(w.core.strike.toByte())
        buf.put(w.core.strikeParity.toByte())
        buf.put((w.core.warnShare * 255).toInt().coerceIn(0, 255).toByte())
        val hazard=w.core.hazards
        if(w.core.form!=0){
            buf.put((hazard.shieldShare*255).toInt().toByte());buf.put(hazard.hidden.coerceIn(0,255).toByte());buf.put(hazard.warning.toByte())
            Wire.putPos(buf,hazard.headX);Wire.putPos(buf,hazard.headY);buf.put(hazard.count.toByte())
            for(k in 0 until hazard.count){Wire.putPos(buf,hazard.x[k]);Wire.putPos(buf,hazard.y[k])}
        }

        for (p in 0 until w.playerCount) {
            Wire.putPos(buf, pl.x[p])
            Wire.putPos(buf, pl.y[p])
            Wire.putUnit(buf, pl.aimX[p])
            Wire.putUnit(buf, pl.aimY[p])
            buf.put(pl.hp[p].coerceIn(0,127).toByte())
            buf.put(pl.maxHp[p].coerceIn(0,127).toByte())
            buf.put(pl.character[p].ordinal.toByte())
            buf.put(pl.evolution[p].ordinal.toByte())
            buf.put(pl.shieldCooldown[p].coerceIn(0,255).toByte())
            buf.put(pl.techniqueRank(p).toByte());buf.put((pl.droneModes(p) or
                (if(pl.expansionProfiles[p].hasTank(pl.evolution[p])) 8 else 0) or
                (if(pl.expansionProfiles[p].alternate(pl.evolution[p])) 16 else 0) or
                (pl.expansionProfiles[p].choice(pl.evolution[p]) shl 5) or
                (if(pl.expansionProfiles[p].cycling(pl.evolution[p])) 128 else 0)).toByte())
            buf.putShort(pl.techniqueActive[p].coerceIn(0,6000).toShort());buf.putShort(pl.techniqueCooldown[p].coerceIn(0,6000).toShort())
            buf.putShort(pl.appearance[p].code().toShort())
            var flags = 0
            if (pl.hurt[p] > 0) flags = flags or 1
            if (pl.invuln[p] > 0) flags = flags or 2
            flags = flags or (pl.expansionProfiles[p].modeIndex(pl.evolution[p]) shl 2)
            flags=flags or (pl.expansionProfiles[p].droneCommand(pl.evolution[p]) shl 4)
            buf.put(flags.toByte())
            buf.put((pl.revive[p] * 255 / w.reviveTicks()).coerceIn(0, 255).toByte())
            buf.putInt(pl.coins[p])
            val xp = w.xpFor(p)
            buf.putShort((xp?.level ?: 0).toShort())
            buf.putShort((xp?.unspent ?: 0).toShort())
            buf.put(((xp?.progress() ?: 0f) * 255).toInt().toByte())
            buf.putInt(pl.earned[p])
            buf.putInt(pl.kills[p])
            buf.putFloat(pl.moveSpeed(p) * w.contractSpeed(p))
            buf.putFloat(pl.fireRate(p))
            buf.putFloat(pl.bulletSpeed(p))
            buf.putFloat(pl.range(p))
            buf.putFloat(pl.bulletRadius(p))
            buf.putFloat(pl.damage(p) * w.contractDamage(p))
            buf.put(pl.volley(p).toByte())
            buf.put(pl.pierce(p).toByte())
            // The run's statistics, so every phone can show everyone's.
            buf.putInt(pl.fired[p])
            buf.putInt(pl.dealt[p].toInt())
            buf.putShort(pl.taken[p].coerceAtMost(Short.MAX_VALUE.toInt()).toShort())
            buf.put(pl.downs[p].coerceAtMost(255).toByte())
            buf.put(pl.revived[p].coerceAtMost(255).toByte())
            buf.putShort(pl.bought(p).toShort())
            buf.putInt(pl.points[p])
            buf.put(pl.killedBy[p].toByte())
            buf.putInt(pl.perks[p])
            buf.putLong(pl.skillMask(p))
            buf.put((if (pl.surge[p] == 0) 0 else (pl.surge[p] / TICK_HZ + 1).coerceAtMost(255)).toByte())
            buf.put(d.wins[p].toByte())
            buf.put(pl.stun[p].coerceIn(0, 255).toByte())
            buf.put(pl.poisonTicks[p].coerceIn(0,255).toByte())
        }

        writeDrones(buf,w.droneWing,w.playerCount)
        val e = w.enemies
        buf.putShort(e.count.toShort())
        for (i in 0 until e.count) {
            buf.putShort(e.id[i].toShort())
            buf.put((e.type[i] or (e.elite[i] shl 5)).toByte())
            Wire.putPos(buf, e.x[i])
            Wire.putPos(buf, e.y[i])
            // Top bit: hit flash. The rest: how far along its next attack is.
            val cue = (e.cue[i] * 127).toInt().coerceIn(0, 127)
            buf.put((cue or if (e.flash[i] > 0) 0x80 else 0).toByte())
            buf.put((e.angle[i] * ANGLE_SCALE).toInt().coerceIn(-127, 127).toByte())
            // Health, so a joining phone can tell when its own shots finish something. Not for bosses.
            // An armored elite counts double, since each shot does half; the joining phone does not know about armor.
            val armor = if (e.elite[i] == Elite.ARMORED) 1f / Elite.ARMOR else 1f
            val hp = if (Bestiary.of(e.type[i]).boss) UNKNOWN_HP else (e.hp[i] * armor * HP_SCALE).toInt().coerceIn(1, UNKNOWN_HP - 1)
            buf.putShort(hp.toShort())
            if(Bestiary.of(e.type[i]).boss){
                buf.put(e.signal[i].toByte());buf.put(e.battlePhase[i].toByte());buf.put(e.pattern[i].toByte())
                val age=if(e.signal[i]==dev.david.tessel.core.sim.EncounterDirector.MAZE)e.timer[i] else e.phaseTicks[i]
                buf.putInt(age);Wire.putPos(buf,e.markX[i]);Wire.putPos(buf,e.markY[i])
                buf.put((if(e.signal[i]==dev.david.tessel.core.sim.EncounterDirector.PLATES)(255*w.encounters.shieldFraction(i)).toInt() else 0).toByte())
            }
            if(e.type[i]==Bestiary.SLAB || e.type[i]==Bestiary.DRONE)buf.put((if(e.signal[i]!=0 || e.pattern[i]!=0)1 else 0).toByte())
        }

        val missiles=w.encounters.missiles
        for(i in missiles.life.indices){
            buf.put(missiles.life[i].toByte())
            if(missiles.life[i]>0){Wire.putPos(buf,missiles.x[i]);Wire.putPos(buf,missiles.y[i]);buf.putFloat(missiles.heading[i])}
        }
        // Enemy shots fired since the last snapshot: where, how fast, and how many ticks ago.
        buf.putShort(born.count.toShort())
        for (i in 0 until born.count) {
            buf.putShort(born.who[i].toShort())
            Wire.putPos(buf, born.x[i])
            Wire.putPos(buf, born.y[i])
            putSpeed(buf, born.dx[i])
            putSpeed(buf, born.dy[i])
            buf.putShort((w.tick - born.angle[i].toInt()).coerceIn(0, Short.MAX_VALUE.toInt()).toShort())
        }
        buf.putShort(gone.count.toShort())
        for (i in 0 until gone.count) buf.putShort(gone.who[i].toShort())

        val c = w.coins
        buf.putShort(c.count.toShort())
        for (i in 0 until c.count) {
            buf.putShort(c.id[i].toShort())
            Wire.putPos(buf, c.x[i])
            Wire.putPos(buf, c.y[i])
        }

        val events = minOf(outbox.count, SNAPSHOT_EVENTS)
        buf.putShort(events.toShort())
        for (i in 0 until events) {
            buf.put(outbox.kind[i].toByte())
            buf.put(outbox.who[i].toByte())
            Wire.putPos(buf, outbox.x[i])
            Wire.putPos(buf, outbox.y[i])
            Wire.putUnit(buf, outbox.dx[i])
            Wire.putUnit(buf, outbox.dy[i])
            buf.put((outbox.angle[i] * ANGLE_SCALE).toInt().coerceIn(-127, 127).toByte())
            buf.putShort(outbox.ref[i].toShort())
        }

        var xpPreviews = emptyList<dev.david.tessel.core.sim.XpRankPreview>()
        val inShop = w.phase == Phase.SHOP
        buf.put((if (inShop) 1 else 0).toByte())
        if (inShop) {
            val s = w.shop
            if (w.xpFor(forPlayer) != null) buf.putLong(w.xpActionEpoch)
            if (w.xpFor(forPlayer) != null) for (id in 0 until Upgrades.count) {
                val offered = Upgrades.offeredForXp(id) && s.offered(w, forPlayer, id)
                buf.put((if (offered) s.structuralCapacity(w, forPlayer, id) else 0).toByte())
                buf.put((if (offered) s.remainingLevels(w, forPlayer, id) else 0).toByte())
                val flags = (if (s.canBuyXpRank(w,id,forPlayer)) 1 else 0) or
                    (if (!s.perkPending(forPlayer) && s.xpPromotion(w,id,forPlayer) != null) 2 else 0)
                buf.put(flags.toByte())
            }
            for (slot in 0 until SHOP_SLOTS) {
                val u = s.item(forPlayer, slot)
                buf.putShort(s.raw(forPlayer, slot).toShort())
                buf.put((if (u >= 0) pl.levels[forPlayer][u] else 0).toByte())
                buf.putInt(s.price(w, forPlayer, slot))
                buf.put((if (s.maxed(w, forPlayer, slot)) 1 else 0).toByte())
                buf.put((if (s.canBuy(w, forPlayer, slot)) 1 else 0).toByte())
                buf.put(s.levelsBought(w, forPlayer, slot).toByte())
                buf.put(if (s.locked(forPlayer, slot)) 1.toByte() else 0.toByte())
            }
            buf.putInt(s.healPrice(w,forPlayer))
            buf.put(s.healAmount(w, forPlayer).toByte())
            buf.put(s.healsLeft(forPlayer).toByte())
            buf.put((if (s.canHeal(w, forPlayer)) 1 else 0).toByte())
            buf.putInt(s.rerollPrice(w, forPlayer))
            buf.put(s.freeRefreshesLeft(w,forPlayer).toByte())
            buf.put((if (s.canReroll(w, forPlayer)) 1 else 0).toByte())
            for (k in 0 until TankEvolution.REWARD_SLOTS) buf.put(s.rewardOffer(forPlayer, k).toByte())
            val ability = s.abilityData(w, forPlayer)
            ability.write(buf)
            xpPreviews = ability.xpPreviews
            // Wire 41 readers expect run layers before any unrecognized trailing data.
            if (pl.runLayers[forPlayer].gates != 0 || xpPreviews.isNotEmpty()) pl.runLayers[forPlayer].write(buf)
        }
        // The relay transports opaque snapshots. Append optional cosmetics and wide hull values
        // after the legacy payload so recorded frames and older campaign saves remain readable.
        var extendedSeats=0
        for(p in 0 until w.playerCount)if(pl.maxHp[p]>127 || pl.finishes[p].any{it>=0})extendedSeats=extendedSeats or (1 shl p)
        if(extendedSeats!=0 || (0 until events).any{outbox.kind[it]==Events.ENEMY_KILLED && outbox.owner[it]>=0}){
            buf.putInt(APPEARANCE_DATA).put(extendedSeats.toByte())
            for(p in 0 until w.playerCount)if(extendedSeats and (1 shl p)!=0){
                buf.putShort(pl.hp[p].coerceIn(0,32767).toShort()).putShort(pl.maxHp[p].coerceIn(0,32767).toShort())
                Wire.putFinishes(buf,pl.finishes[p])
            }
            for(i in 0 until events)if(outbox.kind[i]==Events.ENEMY_KILLED)buf.put(outbox.owner[i].toByte())
        }
        if (campaign != null || encounters != null) appendCampaign(buf, campaign, encounters)
        if (xpPreviews.isNotEmpty()) {
            buf.putInt(XP_PREVIEWS)
            for (preview in xpPreviews) buf.putFloat(preview.current).putFloat(preview.nextRank).putFloat(preview.promotion)
        }
    }

    // One bitmap per occupied group of eight slots. Every packet is self-contained.
    private const val DRONE_GROUPS=254
    // Pulses last at most 12 ticks. Reserve the next nibble value for the lead triangle.
    private const val LEAD_DRONE = 13

    internal fun writeDrones(buf:ByteBuffer,wing:DroneWing,players:Int){
        val start=buf.position()
        buf.put(0)
        var groups=0
        for(group in 0 until players*DroneWing.LIMIT/8){
            val base=group*8
            var mask=0
            for(bit in 0 until 8)if(wing.hp[base+bit]>0)mask=mask or (1 shl bit)
            if(mask==0)continue
            if(groups==0){buf.put(start,DRONE_GROUPS.toByte());buf.put(0)}
            groups++
            buf.put(group.toByte()).put(mask.toByte())
            for(bit in 0 until 8){
                if(mask and (1 shl bit)==0)continue
                val i=base+bit
                val hp=wing.hp[i]
                val pulse=if (wing.manualLeader[i / DroneWing.LIMIT] == i) LEAD_DRONE else wing.visualPulse[i].coerceIn(0,12)
                buf.put(((minOf(hp,15) shl 4) or pulse).toByte())
                if(hp>=15)buf.put(hp.toByte())
                Wire.putPos(buf,wing.x[i])
                Wire.putPos(buf,wing.y[i])
                buf.put((wing.angle[i]*ANGLE_SCALE).toInt().coerceIn(-127,127).toByte())
            }
        }
        if(groups>0)buf.put(start+1,groups.toByte())
    }

    private fun readDrones(buf:ByteBuffer,s:Snapshot){
        s.liveDrones=0
        s.droneLeader.fill(-1)
        s.droneHp.fill(0)
        s.dronePulse.fill(0)
        val header=buf.get().toInt() and 255
        if(header==DRONE_GROUPS){
            val groups=buf.get().toInt() and 255
            val limit=s.playerCount*DroneWing.LIMIT/8
            require(groups in 1..limit)
            var previous=-1
            repeat(groups){
                val group=buf.get().toInt() and 255
                val mask=buf.get().toInt() and 255
                require(group>previous && group<limit && mask!=0)
                previous=group
                for(bit in 0 until 8){
                    if(mask and (1 shl bit)==0)continue
                    val i=group*8+bit
                    s.liveDroneSlots[s.liveDrones++]=i
                    val state=buf.get().toInt() and 255
                    val hp=state ushr 4
                    s.droneHp[i]=(if(hp==15)buf.get().toInt() and 255 else hp).also{require(it in 1..150)}
                    val pulse = state and 15
                    if (pulse == LEAD_DRONE) {
                        val owner = i / DroneWing.LIMIT
                        require(s.droneLeader[owner] < 0)
                        s.droneLeader[owner] = i
                    } else s.dronePulse[i] = pulse.also { require(it <= 12) }
                    s.droneX[i]=Wire.getPos(buf)
                    s.droneY[i]=Wire.getPos(buf)
                    s.droneAngle[i]=buf.get()/ANGLE_SCALE
                }
            }
            return
        }
        val extended=header==255
        val count=if(extended)buf.short.toInt() and 65535 else header
        require(count<=s.droneHp.size)
        repeat(count){
            val raw=if(extended)buf.short.toInt() and 65535 else buf.get().toInt() and 255
            val i=if(extended)raw else raw/8*DroneWing.LIMIT+raw%8
            require(i in s.droneHp.indices && s.droneHp[i]==0)
            s.liveDroneSlots[s.liveDrones++]=i
            s.droneHp[i]=(buf.get().toInt() and 255).also{require(it in 1..150)}
            s.droneX[i]=Wire.getPos(buf);s.droneY[i]=Wire.getPos(buf)
            s.droneAngle[i]=buf.get()/ANGLE_SCALE;s.dronePulse[i]=(buf.get().toInt() and 255).coerceIn(0,12)
        }
    }

    /** Reads a snapshot written by [writeSnapshot]; [buf] must sit just past the header. */
    private const val APPEARANCE_DATA = 0x4C4F4F4B
    private const val CAMPAIGN_DATA = 0x43414D50
    private const val XP_PREVIEWS = 0x58505052

    fun appendCampaign(buf:ByteBuffer, campaign:CampaignMessage?, encounters:EncounterReport?) {
        require((campaign==null)!=(encounters==null))
        buf.putInt(CAMPAIGN_DATA)
        if(campaign!=null){buf.put(1);campaign.writeFields(buf)}
        else {buf.put(2);encounters!!.writeFields(buf)}
    }

    fun readSnapshot(buf: ByteBuffer, s: Snapshot) {
        // Inflated packets start at the body. Raw and archived packets retain their four-byte header.
        val encounterWire=buf.position()==0 || (buf.get(2).toInt() and 255)>=39
        s.campaign=null
        s.encounters=null
        s.echo.seq = buf.int
        s.echo.stamp = buf.int
        s.echo.echo = buf.int
        s.echo.held = buf.short.toInt()
        s.tick = buf.int
        s.stage = buf.get().toInt() and 0xFF
        s.phase = Phase.entries[buf.get().toInt()]
        s.stageTicks = buf.int
        val flags = buf.get().toInt()
        s.clearSeconds=(flags ushr 4) and 15
        s.paused = flags and 1 != 0
        s.waiting = flags and 2 != 0
        s.breaking = flags and 4 != 0
        s.victory = flags and 8 != 0
        s.difficulty = Difficulty.entries[buf.get().toInt()]
        s.playerCount = buf.get().toInt().coerceIn(1, MAX_PLAYERS)
        s.ready = buf.get().toInt() and 0xFF
        s.present = buf.get().toInt() and 0xFF
        val bossBits=buf.get().toInt() and 255
        s.bossType=if(bossBits==255)-1 else bossBits and 31
        s.bossPhase=if(bossBits==255)1 else 1+(bossBits ushr 5)
        require(s.bossPhase in 1..3)
        s.bossHealth = (buf.get().toInt() and 0xFF) / 255f
        s.bossesDown = buf.get().toInt() and 0xFF
        s.duel = buf.get().toInt() != 0
        s.duelRound = buf.get().toInt() and 0xFF
        s.duelTarget = buf.get().toInt()
        s.duelPause = buf.get().toInt() and 0xFF
        s.duelRoundWinner = buf.get().toInt()
        s.duelChampion = buf.get().toInt()
        s.coreForm = buf.get().toInt()
        s.strike = buf.get().toInt()
        s.strikeParity = buf.get().toInt()
        s.strikeShare = (buf.get().toInt() and 0xFF) / 255f
        s.beamCount=0;s.coreShield=0f;s.coreHidden=0;s.coreWarning=0
        if(s.coreForm!=0){s.coreShield=(buf.get().toInt() and 255)/255f;s.coreHidden=buf.get().toInt() and 255;s.coreWarning=buf.get().toInt() and 255;s.beamX=Wire.getPos(buf);s.beamY=Wire.getPos(buf);s.beamCount=buf.get().toInt() and 255;require(s.beamCount<=s.beamXs.size);for(k in 0 until s.beamCount){s.beamXs[k]=Wire.getPos(buf);s.beamYs[k]=Wire.getPos(buf)}}

        for (p in 0 until s.playerCount) {
            s.px[p] = Wire.getPos(buf)
            s.py[p] = Wire.getPos(buf)
            s.aimX[p] = Wire.getUnit(buf)
            s.aimY[p] = Wire.getUnit(buf)
            s.hp[p] = buf.get().toInt() and 255
            s.maxHp[p] = buf.get().toInt() and 255
            s.character[p] = dev.david.tessel.core.content.CharacterDef.fromId(buf.get().toInt())
            s.evolution[p]=TankEvolution.fromId(buf.get().toInt())
            s.shieldCooldown[p]=buf.get().toInt() and 255
            s.techniqueRank[p]=(buf.get().toInt() and 255).coerceIn(0,dev.david.tessel.core.content.Techniques.MAX_RANK)
            val flags=buf.get().toInt(); s.droneModes[p]=(flags and 7) or 1
            s.tankModeUnlocked[p]=flags and 8 != 0; s.alternate[p]=s.tankModeUnlocked[p] && flags and 16 != 0
            s.abilityChoice[p]=(flags ushr 5) and 3
            s.cycling[p]=flags and 128 != 0
            s.techniqueActive[p]=(buf.short.toInt() and 65535).coerceAtMost(6000);s.techniqueCooldown[p]=(buf.short.toInt() and 65535).coerceAtMost(6000)
            val lookCode = buf.short.toInt() and 0xFFFF
            s.finishes[p].fill(-1)
            if (s.appearance[p].code() != lookCode) s.appearance[p] = dev.david.tessel.core.content.TankLook.fromCode(lookCode)
            val f = buf.get().toInt()
            s.hurt[p] = f and 1 != 0
            s.invuln[p] = f and 2 != 0
            s.droneCommand[p]=f ushr 4 and 3
            s.tankMode[p]=(f ushr 2 and 3).also{require(it<=2)}
            s.revive[p] = (buf.get().toInt() and 0xFF) / 255f
            s.coins[p] = buf.int
            s.xpLevel[p] = buf.short.toInt().also { require(it in 0..512) }
            s.xpPoints[p] = buf.short.toInt().also { require(it in 0..(s.xpLevel[p]-1).coerceAtLeast(0)) }
            s.xpProgress[p] = buf.get().toInt() and 255
            s.earned[p] = buf.int
            s.kills[p] = buf.int
            s.moveSpeed[p] = buf.float
            s.fireRate[p] = buf.float
            s.bulletSpeed[p] = buf.float
            s.range[p] = buf.float
            s.bulletRadius[p] = buf.float
            s.damage[p] = buf.float
            s.volley[p] = buf.get().toInt()
            s.pierce[p] = buf.get().toInt()
            s.fired[p] = buf.int
            s.dealt[p] = buf.int
            s.taken[p] = buf.short.toInt()
            s.downs[p] = buf.get().toInt() and 0xFF
            s.revived[p] = buf.get().toInt() and 0xFF
            s.bought[p] = buf.short.toInt()
            s.points[p] = buf.int
            s.killedBy[p] = buf.get().toInt()
            s.perks[p] = buf.int
            s.skillNodes[p]=buf.long and dev.david.tessel.core.content.SkillGraph.MASK
            s.surge[p] = buf.get().toInt() and 0xFF
            s.duelWins[p] = buf.get().toInt()
            s.stun[p] = buf.get().toInt() and 0xFF
            s.poisonTicks[p]=buf.get().toInt() and 255
        }

        readDrones(buf,s)
        s.enemyCount = buf.short.toInt().coerceIn(0, MAX_ENEMIES)
        s.enemyIndex.clear()
        for (i in 0 until s.enemyCount) {
            s.enemyId[i] = buf.short.toInt() and 0xFFFF
            val typeByte = buf.get().toInt() and 0xFF
            s.enemyType[i] = typeByte and 0x1F
            s.enemyElite[i] = typeByte shr 5
            s.enemyX[i] = Wire.getPos(buf)
            s.enemyY[i] = Wire.getPos(buf)
            val packed = buf.get().toInt()
            s.enemyFlash[i] = packed and 0x80 != 0
            s.enemyCue[i] = (packed and 0x7F) / 127f
            s.enemyAngle[i] = buf.get() / ANGLE_SCALE
            val hp = buf.short.toInt() and 0xFFFF
            s.enemyHp[i] = if (hp == UNKNOWN_HP) Float.POSITIVE_INFINITY else hp / HP_SCALE
            val type=s.enemyType[i]
            s.bossSignal[i]=0
            if(encounterWire && Bestiary.of(type).boss){
                s.bossSignal[i]=buf.get().toInt();s.encounterPhase[i]=buf.get().toInt();s.encounterSeed[i]=buf.get().toInt() and 255
                s.encounterAge[i]=buf.int;s.markX[i]=Wire.getPos(buf);s.markY[i]=Wire.getPos(buf)
                s.shieldAmount[i]=(buf.get().toInt() and 255)/255f
            }
            if(encounterWire && (type==Bestiary.SLAB || type==Bestiary.DRONE) && buf.get().toInt()!=0)s.bossSignal[i]=dev.david.tessel.core.sim.EncounterDirector.BROOD
            s.enemyIndex.put(s.enemyId[i], i)
        }

        s.missiles.life.fill(0)
        if(encounterWire)for(i in s.missiles.life.indices){
            s.missiles.life[i]=buf.get().toInt() and 255
            if(s.missiles.life[i]>0){s.missiles.x[i]=Wire.getPos(buf);s.missiles.y[i]=Wire.getPos(buf);s.missiles.heading[i]=buf.float}
        }
        s.bornCount = buf.short.toInt().coerceIn(0, SNAPSHOT_SHOTS)
        for (i in 0 until s.bornCount) {
            s.bornId[i] = buf.short.toInt() and 0xFFFF
            s.bornX[i] = Wire.getPos(buf)
            s.bornY[i] = Wire.getPos(buf)
            s.bornVx[i] = getSpeed(buf)
            s.bornVy[i] = getSpeed(buf)
            s.bornTick[i] = s.tick - buf.short.toInt()
        }
        s.goneCount = buf.short.toInt().coerceIn(0, SNAPSHOT_SHOTS)
        for (i in 0 until s.goneCount) s.goneId[i] = buf.short.toInt() and 0xFFFF

        s.coinCount = buf.short.toInt().coerceIn(0, MAX_COINS)
        s.coinIndex.clear()
        for (i in 0 until s.coinCount) {
            s.coinId[i] = buf.short.toInt() and 0xFFFF
            s.coinX[i] = Wire.getPos(buf)
            s.coinY[i] = Wire.getPos(buf)
            s.coinIndex.put(s.coinId[i], i)
        }

        s.events.clear()
        val events = buf.short.toInt()
        for (i in 0 until events) {
            val kind = buf.get().toInt()
            val who = buf.get().toInt()
            val x = Wire.getPos(buf)
            val y = Wire.getPos(buf)
            val dx = Wire.getUnit(buf)
            val dy = Wire.getUnit(buf)
            val angle = buf.get() / ANGLE_SCALE
            val ref = buf.short.toInt() and 0xFFFF
            s.events.add(kind, who, x, y, dx, dy, angle, ref)
        }

        s.hasShop = buf.get().toInt() != 0
        s.runLayers = dev.david.tessel.core.content.RunLayers.EMPTY
        s.xpCapacity.fill(0)
        s.xpUseful.fill(0)
        s.xpFlags.fill(0)
        s.xpActionEpoch = 0L
        if (s.hasShop) {
            if ((0 until s.playerCount).any { s.xpLevel[it] > 0 }) s.xpActionEpoch = buf.long
            if ((0 until s.playerCount).any { s.xpLevel[it] > 0 }) for (id in 0 until Upgrades.count) {
                s.xpCapacity[id] = buf.get().toInt().also { require(it in 0..127) }
                s.xpUseful[id] = buf.get().toInt().also { require(it in 0..s.xpCapacity[id]) }
                s.xpFlags[id] = buf.get().toInt().also { require(it in 0..3) }
            }
            for (slot in 0 until SHOP_SLOTS) {
                val raw = buf.short.toInt()
                s.shopItem[slot] = CardCode.item(raw)
                s.shopRarity[slot] = CardCode.tier(raw)
                s.shopLevel[slot] = buf.get().toInt()
                s.shopPrice[slot] = buf.int
                s.shopMaxed[slot] = buf.get().toInt() != 0
                s.shopAffordable[slot] = buf.get().toInt() != 0
                s.shopLevels[slot] = buf.get().toInt()
                s.shopLocked[slot] = buf.get().toInt() != 0
            }
            s.healPrice = buf.int
            s.healAmount = buf.get().toInt()
            s.healsLeft = buf.get().toInt()
            s.canHeal = buf.get().toInt() != 0
            s.rerollPrice = buf.int
            s.freeRefreshesLeft=buf.get().toInt() and 255
            s.canReroll = buf.get().toInt() != 0
            for (k in 0 until TankEvolution.REWARD_SLOTS) {
                val id = buf.get().toInt()
                s.perkOffer[k] = if (TankEvolution.validReward(id)) id else -1
            }
            s.ability=dev.david.tessel.core.sim.AbilityShopData.read(buf)
            if(buf.remaining()>=12 && buf.getInt(buf.position())!=CAMPAIGN_DATA && buf.getInt(buf.position())!=APPEARANCE_DATA)s.runLayers=dev.david.tessel.core.content.RunLayers.read(buf)
        }else s.ability=null
        if(buf.remaining()>=5 && buf.getInt(buf.position())==APPEARANCE_DATA){
            buf.int
            val seats=buf.get().toInt() and 255
            require(seats ushr s.playerCount==0)
            for(p in 0 until s.playerCount)if(seats and (1 shl p)!=0){
                s.hp[p]=buf.short.toInt();s.maxHp[p]=buf.short.toInt()
                Wire.getFinishes(buf,s.finishes[p])
            }
            for(i in 0 until s.events.count)if(s.events.kind[i]==Events.ENEMY_KILLED)s.events.owner[i]=buf.get().toInt()
        }
        if(buf.remaining()>=5 && buf.getInt(buf.position())==CAMPAIGN_DATA){
            buf.int
            when(buf.get().toInt()){
                1 -> s.campaign=CampaignMessage.readFields(buf)
                2 -> s.encounters=EncounterReport.readFields(buf)
            }
        }
        s.xpPreviews = if (s.hasShop && buf.remaining() >= 4 + Upgrades.count * 12 &&
            buf.getInt(buf.position()) == XP_PREVIEWS) {
            buf.int
            List(Upgrades.count) { dev.david.tessel.core.sim.XpRankPreview(buf.float, buf.float, buf.float) }
        } else emptyList()
    }

    /**
     * What a joining phone sends 30 times a second: its stick, its trigger
     * and where it is, plus whatever it saw its shots hit and what hit it.
     */
    fun writeInput(buf: ByteBuffer, input: PlayerInput, x: Float, y: Float, reports: Reports, echo: Echo) {
        Wire.begin(buf, Wire.INPUT)
        buf.putInt(echo.seq)
        buf.putInt(echo.stamp)
        buf.putInt(echo.echo)
        buf.putShort(echo.held.coerceIn(0, Short.MAX_VALUE.toInt()).toShort())
        Wire.putUnit(buf, input.moveX)
        Wire.putUnit(buf, input.moveY)
        Wire.putUnit(buf, input.aimX)
        Wire.putUnit(buf, input.aimY)
        buf.put((if (input.fire) 1 else 0).toByte())
        buf.put(0.toByte()) // Reserved former live drone command.
        Wire.putPos(buf, x)
        Wire.putPos(buf, y)
        buf.put(reports.hits.toByte())
        for (k in 0 until reports.hits) {
            buf.putShort(reports.hitId[k].toShort())
            Wire.putUnit(buf, reports.hitX[k])
            Wire.putUnit(buf, reports.hitY[k])
        }
        buf.put(reports.hurts.toByte())
        for (k in 0 until reports.hurts) buf.putInt(reports.hurtBy[k])
        buf.put(reports.pickups.toByte())
        for (k in 0 until reports.pickups) buf.putShort(reports.pickupId[k].toShort())
    }

    fun readInput(buf: ByteBuffer, into: PlayerInput, reports: Reports, echo: Echo) {
        echo.seq = buf.int
        echo.stamp = buf.int
        echo.echo = buf.int
        echo.held = buf.short.toInt()
        into.moveX = Wire.getUnit(buf)
        into.moveY = Wire.getUnit(buf)
        into.aimX = Wire.getUnit(buf)
        into.aimY = Wire.getUnit(buf)
        into.fire = buf.get().toInt() != 0
        buf.get() // Ignore legacy live drone commands.
        into.hasPosition = true
        into.posX = Wire.getPos(buf)
        into.posY = Wire.getPos(buf)
        reports.clear()
        val hits = buf.get().toInt() and 0xFF
        repeat(hits) { reports.hit(buf.short.toInt() and 0xFFFF, Wire.getUnit(buf), Wire.getUnit(buf)) }
        val hurts = buf.get().toInt() and 0xFF
        // Distinguish the -1 touch sentinel from every possible unsigned 16-bit shot id.
        repeat(hurts) { reports.hurt(buf.int) }
        val pickups = buf.get().toInt() and 0xFF
        repeat(pickups) { reports.pickup(buf.short.toInt() and 0xFFFF) }
    }

    private fun putSpeed(buf: ByteBuffer, v: Float) {
        buf.putShort((v * SPEED_SCALE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
    }

    private fun getSpeed(buf: ByteBuffer): Float = buf.short / SPEED_SCALE
}
