package dev.david.tessel.core.net

import dev.david.tessel.core.equipment.ArsenalLoadout
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Message framing shared by every phone in a game. Every message starts with
 * 'T' 'S', a protocol version and a type byte. Bump [VERSION] whenever any
 * layout below changes; mismatched phones then refuse each other politely.
 */
object Wire {
    const val VERSION = 42 // Host-authoritative XP projectiles and shared combat growth.

    const val HELLO = 1
    const val START = 2
    const val SNAPSHOT = 3
    const val INPUT = 4
    const val ACTION = 5
    const val BYE = 6

    /** Host to everyone in the lobby: who is in it. */
    const val ROSTER = 7

    /** Host to a joining phone, through Nearby: where to reach it directly, and the token to say. */
    const val DIRECT_OFFER = 8

    /**
     * Through Nearby, both ways: from here on my messages come through the
     * direct pipe. Everything sent before it came through Nearby.
     */
    const val DIRECT_ON = 9

    /** Joining phone to host, first thing through the direct pipe. */
    const val DIRECT_HELLO = 10

    /** Host to everyone, through Nearby: the game was saved for later and this session is over. */
    const val SAVED = 11
    const val LOBBY_STATUS = 12
    const val LOBBY_CHOICE = 13
    const val LOBBY_SYNC = 14
    const val SNAPSHOT_PACKED = 15

    const val JOIN_CAMPAIGN=21
    const val SHARE_ENCOUNTERS=22
    const val REVIVE_VOTE=23
    const val SET_RUN_GATES=24
    const val SET_FINISHES=25
    const val READY_FOR_STAGE=28
    fun readyForStage(stage: Int, selection: Int): ByteArray = buffer(8).let { b ->
        begin(b, ACTION)
        b.put(READY_FOR_STAGE.toByte()).putShort(stage.toShort()).put(selection.toByte())
        finish(b)
    }
    fun finishSelection(slots:IntArray):ByteArray = buffer(5+slots.size).let{ b ->
        begin(b,ACTION);b.put(SET_FINISHES.toByte());putFinishes(b,slots);finish(b)
    }
    fun putFinishes(b:ByteBuffer,slots:IntArray){for(id in slots)b.put(dev.david.tessel.core.content.Workshop.encodeSlot(id).toByte())}
    fun getFinishes(b:ByteBuffer,slots:IntArray){
        for(i in slots.indices){
            val id=b.get().toInt() and 255
            slots[i]=dev.david.tessel.core.content.Workshop.decodeSlot(i,id)
        }
    }

    fun runGates(gates:Int):ByteArray = buffer(9).let { b ->
        begin(b,ACTION);b.put(SET_RUN_GATES.toByte()).putInt(gates);finish(b)
    }
    fun reviveVote(run:java.util.UUID,attempt:Int,earned:Boolean):ByteArray = buffer(26).let { b ->
        begin(b,ACTION);b.put(REVIVE_VOTE.toByte()).putLong(run.mostSignificantBits).putLong(run.leastSignificantBits)
        b.putInt(attempt).put(if(earned)1 else 0);finish(b)
    }
    fun campaignAction(bytes:ByteArray,seat:Int):CampaignMessage?{
        if(typeOf(bytes)!=ACTION || bytes.size<6 || seat !in 1..7)return null
        val b=open(bytes)
        return when(b.get().toInt()){
            JOIN_CAMPAIGN,SHARE_ENCOUNTERS -> {
                if(b.remaining()!=1 || b.get().toInt()!=0)return null
                val kind=if(bytes[4].toInt()==JOIN_CAMPAIGN)CampaignMessage.CAPABILITY else CampaignMessage.COMBAT_CAP
                CampaignMessage(kind,CampaignMessage.ZERO,seat=seat)
            }
            REVIVE_VOTE -> {
                if(b.remaining()!=21)return null
                val id=java.util.UUID(b.long,b.long);val attempt=b.int;val value=b.get().toInt()
                if(id==CampaignMessage.ZERO || attempt<=0 || value !in 0..1)null else CampaignMessage(CampaignMessage.ANSWER,id,attempt,seat,value)
            }
            else -> null
        }
    }
    const val BUY_RUN_TRACK = 32 // one action per GeneralTrack, argument is the expected rank
    // Actions a client asks the host for.
    const val BUY_XP_RANK = 30
    const val PROMOTE_XP_RANK = 31
    const val BUY = 1
    const val HEAL = 2
    const val REROLL = 3
    const val READY = 4
    const val PAUSE = 5
    const val RESUME = 6
    const val RESTART = 7

    /** Save the game for later and stop, for everyone. */
    const val SAVE = 8

    /** Pause for everyone with a break reminder. */
    const val BREAK = 9

    /** Take the perk in this slot of the offer. */
    const val PERK = 10
    const val LOCK_CARD = 11
    const val UNLOCK_CARD = 12
    const val BUY_SKILL = 13
    const val DRONE_COMMAND = 27
    const val ACTIVATE_TECHNIQUE = 14
    // Reserved for the retired Build 68 in-combat mode-switch message.
    const val SET_TANK_MODE = 15
    // Reserved for the retired Build 74 in-combat mode-switch message.
    const val BATTLE_MODE = 26

    /** Positions travel as 16-bit integers in eighths of an arena unit. */
    const val POS_SCALE = 8f

    fun buffer(capacity: Int): ByteBuffer = ByteBuffer.allocate(capacity).order(ByteOrder.LITTLE_ENDIAN)

    fun begin(buf: ByteBuffer, type: Int) {
        buf.clear()
        buf.put('T'.code.toByte())
        buf.put('S'.code.toByte())
        buf.put(VERSION.toByte())
        buf.put(type.toByte())
    }

    /** Copies what was written into a fresh array the radio can own while it sends. */
    fun finish(buf: ByteBuffer): ByteArray {
        val out = ByteArray(buf.position())
        buf.flip()
        buf.get(out)
        return out
    }

    /** Message type, or -1 when the bytes are not ours or come from another version. */
    fun typeOf(bytes: ByteArray): Int {
        if (bytes.size < 4 || bytes[0] != 'T'.code.toByte() || bytes[1] != 'S'.code.toByte()) return -1
        if (bytes[2].toInt() != VERSION) return VERSION_MISMATCH
        return bytes[3].toInt()
    }

    const val VERSION_MISMATCH = -2

    fun open(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).also { it.position(4) }

    fun putPos(buf: ByteBuffer, v: Float) {
        buf.putShort((v * POS_SCALE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
    }

    fun getPos(buf: ByteBuffer): Float = buf.short / POS_SCALE

    /** A value in -1..1 as a signed byte. */
    fun putUnit(buf: ByteBuffer, v: Float) {
        buf.put((v.coerceIn(-1f, 1f) * 127f).toInt().toByte())
    }

    fun getUnit(buf: ByteBuffer): Float = buf.get() / 127f

    fun putString(buf: ByteBuffer, s: String) {
        val bytes = s.encodeToByteArray()
        val n = minOf(bytes.size, 60)
        buf.put(n.toByte())
        buf.put(bytes, 0, n)
    }

    fun getString(buf: ByteBuffer): String {
        val n = buf.get().toInt() and 0xFF
        val bytes = ByteArray(n)
        buf.get(bytes)
        return bytes.decodeToString()
    }

    fun hello(name: String): ByteArray {
        val buf = buffer(80)
        begin(buf, HELLO)
        putString(buf, name)
        return finish(buf)
    }

    /** A run begins. Tells each phone which player it is and how many there are. */
    fun start(difficulty: Int, you: Int, players: Int, equipment: List<ArsenalLoadout> = List(players) { ArsenalLoadout.EMPTY }): ByteArray {
        require(equipment.size == players)
        val buf = buffer(7 + equipment.sumOf(ArsenalLoadout::coopBytes))
        begin(buf, START)
        buf.put(difficulty.toByte())
        buf.put(you.toByte())
        buf.put(players.toByte())
        for (loadout in equipment) loadout.writeCoop(buf)
        return finish(buf)
    }

    class Start(val difficulty: Int, val you: Int, val players: Int, val equipment: List<ArsenalLoadout>)

    fun readStart(bytes: ByteArray): Start {
        require(typeOf(bytes) == START)
        val buf = open(bytes)
        val difficulty = buf.get().toInt()
        val you = buf.get().toInt()
        val players = buf.get().toInt()
        require(difficulty in dev.david.tessel.core.content.Difficulty.entries.indices)
        require(players in 2..dev.david.tessel.core.sim.MAX_PLAYERS && you in 1 until players)
        val equipment = List(players) { ArsenalLoadout.readCoop(buf) }
        require(!buf.hasRemaining())
        return Start(difficulty, you, players, equipment)
    }

    fun roster(names: List<String>): ByteArray {
        val buf = buffer(8 + names.size * 64)
        begin(buf, ROSTER)
        buf.put(names.size.toByte())
        for (n in names) putString(buf, n)
        return finish(buf)
    }

    fun readRoster(bytes: ByteArray): List<String> {
        val buf = open(bytes)
        val n = buf.get().toInt().coerceIn(0, 16)
        return List(n) { getString(buf) }
    }

    private fun putChoice(buf: ByteBuffer, choice: LobbyChoice) {
        buf.put(choice.character.ordinal.toByte())
        buf.putInt(choice.missionMask)
        buf.put(((choice.preset shl 1) or if(choice.ready) 1 else 0).toByte())
        buf.putShort(choice.appearance.code().toShort())
        buf.putLong(choice.researchSkills and dev.david.tessel.core.content.SkillGraph.MASK)
        choice.expansion.write(buf)
        choice.equipment.writeCoop(buf)
    }
    private fun getChoice(buf: ByteBuffer): LobbyChoice {
        val c = dev.david.tessel.core.content.CharacterDef.entries.getOrNull(buf.get().toInt()) ?: error("Invalid character")
        val mask = buf.int
        require(mask and dev.david.tessel.core.content.UpgradeOffers.LEGACY_MASK.inv() == 0)
        val flags=buf.get().toInt() and 255; val preset=flags ushr 1
        require(preset in dev.david.tessel.core.tutorial.Showcase.entries.indices)
        val ready=flags and 1
        val look=dev.david.tessel.core.content.TankLook.fromCode(buf.short.toInt() and 0xFFFF)
        val research=dev.david.tessel.core.content.ResearchProgress.connectedMask(buf.long)
        val expansion=dev.david.tessel.core.content.ExpansionProfile.read(buf)
        require(research!=0L||!expansion.requiresCore())
        val equipment = ArsenalLoadout.readCoop(buf)
        return LobbyChoice(c,mask,ready==1,look,research,expansion,preset,equipment)
    }
    fun lobbySync(): ByteArray { val b = buffer(8); begin(b, LOBBY_SYNC); b.putInt(LOBBY_RULES); return finish(b) }
    private const val LOBBY_RULES=0x54534031
    fun currentLobbyRules(bytes:ByteArray)=bytes.size>=8 && open(bytes).getInt(bytes.size-4)==LOBBY_RULES
    fun lobbyChoice(epoch: Int, choice: LobbyChoice): ByteArray {
        val buf = buffer(28+dev.david.tessel.core.content.ExpansionProfile.BYTES+choice.equipment.coopBytes()); begin(buf, LOBBY_CHOICE); buf.putInt(epoch); putChoice(buf, choice);buf.putInt(LOBBY_RULES); return finish(buf)
    }
    fun readLobbyChoice(bytes: ByteArray): Pair<Int, LobbyChoice>? = runCatching {
        require(typeOf(bytes) == LOBBY_CHOICE && currentLobbyRules(bytes))
        val b = open(bytes); val epoch = b.int
        val choice = getChoice(b)
        require(b.remaining() == Int.SIZE_BYTES)
        epoch to choice
    }.getOrNull()
    fun lobbyStatus(status: LobbyStatus): ByteArray {
        val buf = buffer(14 + status.choices.sumOf { 16+dev.david.tessel.core.content.ExpansionProfile.BYTES+it.equipment.coopBytes() }); begin(buf, LOBBY_STATUS)
        buf.putInt(status.revision); buf.put((status.self or (status.difficulty.ordinal shl 4) or (if(status.training) 64 else 0)).toByte()); buf.put(status.choices.size.toByte())
        for (c in status.choices) putChoice(buf, c)
        buf.putInt(LOBBY_RULES)
        return finish(buf)
    }
    fun readLobbyStatus(bytes: ByteArray): LobbyStatus? = runCatching {
        require(typeOf(bytes) == LOBBY_STATUS && currentLobbyRules(bytes) && bytes.size >= 14)
        val b = open(bytes); val epoch = b.int; val room = b.get().toInt() and 255; val self = room and 15
        val difficulty = dev.david.tessel.core.content.Difficulty.entries[(room and 191) ushr 4]; val n = b.get().toInt()
        require(n in 1..dev.david.tessel.core.sim.MAX_PLAYERS && self in 0 until n)
        val choices = List(n) { getChoice(b) }
        require(b.remaining() == Int.SIZE_BYTES)
        LobbyStatus(epoch, self, choices, difficulty,room and 64 != 0)
    }.getOrNull()

    fun action(kind: Int, arg: Int = 0): ByteArray {
        val buf = buffer(8)
        begin(buf, ACTION)
        buf.put(kind.toByte())
        buf.put(arg.toByte())
        return finish(buf)
    }

    fun xpAction(kind: Int, id: Int, stage: Int, unspent: Int, epoch: Long): ByteArray {
        require(kind == BUY_XP_RANK || kind == PROMOTE_XP_RANK)
        require(id in 0 until dev.david.tessel.core.content.Upgrades.count && stage in 1..50 && unspent in 1..511)
        val buf = buffer(17)
        begin(buf, ACTION)
        buf.put(kind.toByte()).put(id.toByte()).put(stage.toByte()).putShort(unspent.toShort()).putLong(epoch)
        return finish(buf)
    }

    class Offer(val token: Long, val port: Int, val addresses: List<java.net.Inet4Address>)

    fun directOffer(token: Long, port: Int, addresses: List<java.net.Inet4Address>): ByteArray {
        val list = addresses.take(MAX_OFFERED)
        val buf = buffer(16 + list.size * 4)
        begin(buf, DIRECT_OFFER)
        buf.putLong(token)
        buf.putShort(port.toShort())
        buf.put(list.size.toByte())
        for (a in list) buf.put(a.address)
        return finish(buf)
    }

    fun readDirectOffer(bytes: ByteArray): Offer {
        val buf = open(bytes)
        val token = buf.long
        val port = buf.short.toInt() and 0xFFFF
        val n = buf.get().toInt().coerceIn(0, MAX_OFFERED)
        val addresses = List(n) {
            val raw = ByteArray(4)
            buf.get(raw)
            java.net.InetAddress.getByAddress(raw) as java.net.Inet4Address
        }
        return Offer(token, port, addresses)
    }

    fun directOn(token: Long): ByteArray {
        val buf = buffer(12)
        begin(buf, DIRECT_ON)
        buf.putLong(token)
        return finish(buf)
    }

    fun readDirectOn(bytes: ByteArray): Long = open(bytes).long

    class Hello(val token: Long, val seat: Int)

    fun directHello(token: Long, seat: Int): ByteArray {
        val buf = buffer(13)
        begin(buf, DIRECT_HELLO)
        buf.putLong(token)
        buf.put(seat.toByte())
        return finish(buf)
    }

    fun readDirectHello(bytes: ByteArray): Hello {
        val buf = open(bytes)
        return Hello(buf.long, buf.get().toInt())
    }

    private const val MAX_OFFERED = 8

    fun saved(stage: Int): ByteArray {
        val buf = buffer(6)
        begin(buf, SAVED)
        buf.putShort(stage.toShort())
        return finish(buf)
    }

    fun readSaved(bytes: ByteArray): Int = open(bytes).short.toInt()

    fun bye(): ByteArray {
        val buf = buffer(4)
        begin(buf, BYE)
        return finish(buf)
    }
}
