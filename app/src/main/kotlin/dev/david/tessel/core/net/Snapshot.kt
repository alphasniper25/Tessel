package dev.david.tessel.core.net

import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.MAX_COINS
import dev.david.tessel.core.sim.MAX_ENEMIES
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.SHOP_SLOTS

/** One decoded host snapshot, as the client keeps it. Reused, never reallocated. */
class Snapshot {
    var campaign:CampaignMessage?=null
    var encounters:EncounterReport?=null
    val droneLeader=IntArray(MAX_PLAYERS) { -1 }
    val droneHp=IntArray(dev.david.tessel.core.sim.DroneWing.CAPACITY)
    val liveDroneSlots=IntArray(droneHp.size)
    var liveDrones=0
    val dronePulse=IntArray(droneHp.size)
    val droneX=FloatArray(droneHp.size);val droneY=FloatArray(droneHp.size);val droneAngle=FloatArray(droneHp.size)
    var tick = 0
    var stage = 1
    var phase = Phase.FIGHT
    var stageTicks = 0
    var clearSeconds=0
    var paused = false

    /** The host is holding the game while a phone tries to reconnect. */
    var waiting = false

    /** The pause is a break reminder, from this phone or another. */
    var breaking = false
    var difficulty = Difficulty.NORMAL
    var playerCount = 2

    /** Bit p set when player p has pressed Ready in the shop. */
    var ready = 0

    /** Bit p set while player p is still in the game. */
    var present = 0

    var bossType = -1
    var bossPhase=1
    var bossHealth = 0f
    var bossesDown = 0

    // A duel: no enemies, rounds between players.
    var duel = false
    var duelRound = 1
    var duelTarget = 2

    /** Seconds left of the pause after a round. */
    var duelPause = 0
    var duelRoundWinner = -1
    var duelChampion = -1
    val duelWins = IntArray(MAX_PLAYERS)

    // The final fight: which form the Core is in and its grid strike.
    var coreForm = 0
    var coreShield=0f;var coreHidden=0;var coreWarning=0;var beamX=0f;var beamY=0f;var beamCount=0
    val beamXs=FloatArray(dev.david.tessel.core.sim.CoreHazards.CAP);val beamYs=FloatArray(dev.david.tessel.core.sim.CoreHazards.CAP)
    val poisonTicks=IntArray(MAX_PLAYERS)
    var strike = 0
    var strikeParity = 0
    var strikeShare = 0f

    /** The run was won. */
    var victory = false

    /** Ticks left of a stun, by player. */
    val stun = IntArray(MAX_PLAYERS)

    /** Local clock when it arrived. */
    var arrivalNanos = 0L

    /** Arrival order on this phone; the host's tick can repeat while it is paused. */
    var seq = 0L

    /** The host's timing, for the round trip, and the last input number it acted on. */
    val echo = Echo()

    val px = FloatArray(MAX_PLAYERS)
    val py = FloatArray(MAX_PLAYERS)
    val aimX = FloatArray(MAX_PLAYERS)
    val aimY = FloatArray(MAX_PLAYERS)
    val hp = IntArray(MAX_PLAYERS)
    val maxHp = IntArray(MAX_PLAYERS)
    val evolution = Array(MAX_PLAYERS) { dev.david.tessel.core.content.TankEvolution.BASIC }
    val shieldCooldown = IntArray(MAX_PLAYERS)
    val tankModeUnlocked=BooleanArray(MAX_PLAYERS)
    val abilityChoice=IntArray(MAX_PLAYERS)
    val cycling=BooleanArray(MAX_PLAYERS)
    val alternate=BooleanArray(MAX_PLAYERS)
    val droneCommand=IntArray(MAX_PLAYERS)
    val tankMode=IntArray(MAX_PLAYERS)
    val techniqueRank=IntArray(MAX_PLAYERS)
    val techniqueActive=IntArray(MAX_PLAYERS)
    val techniqueCooldown=IntArray(MAX_PLAYERS)
    val droneModes=IntArray(MAX_PLAYERS){1}
    val character = Array(MAX_PLAYERS) { dev.david.tessel.core.content.CharacterDef.BALANCED }
    val finishes = Array(MAX_PLAYERS) { IntArray(dev.david.tessel.core.content.FinishSlot.entries.size){-1} }
    val appearance = Array(MAX_PLAYERS) { dev.david.tessel.core.content.TankLook() }
    val hurt = BooleanArray(MAX_PLAYERS)
    val invuln = BooleanArray(MAX_PLAYERS)

    /** 0..1 progress of a revive in progress. */
    val revive = FloatArray(MAX_PLAYERS)
    val coins = IntArray(MAX_PLAYERS)
    var xpActionEpoch = 0L
    var xpPreviews = emptyList<dev.david.tessel.core.sim.XpRankPreview>()
    val xpLevel = IntArray(MAX_PLAYERS)
    val xpPoints = IntArray(MAX_PLAYERS)
    val xpProgress = IntArray(MAX_PLAYERS)
    val xpCapacity = IntArray(dev.david.tessel.core.content.Upgrades.count)
    val xpUseful = IntArray(dev.david.tessel.core.content.Upgrades.count)
    val xpFlags = IntArray(dev.david.tessel.core.content.Upgrades.count)
    val earned = IntArray(MAX_PLAYERS)
    val kills = IntArray(MAX_PLAYERS)
    val points = IntArray(MAX_PLAYERS)

    /** Perks taken, as a mask, and seconds left of a surge. */
    val perks = IntArray(MAX_PLAYERS)
    val skillNodes=LongArray(MAX_PLAYERS)
    val surge = IntArray(MAX_PLAYERS)

    /** A [dev.david.tessel.core.sim.Cause] code, or -1 while standing. */
    val killedBy = IntArray(MAX_PLAYERS)

    // The run's statistics.
    val fired = IntArray(MAX_PLAYERS)
    val dealt = IntArray(MAX_PLAYERS)
    val taken = IntArray(MAX_PLAYERS)
    val downs = IntArray(MAX_PLAYERS)
    val revived = IntArray(MAX_PLAYERS)
    val bought = IntArray(MAX_PLAYERS)

    // What a client needs to predict its own player's movement and shots.
    val moveSpeed = FloatArray(MAX_PLAYERS)
    val fireRate = FloatArray(MAX_PLAYERS)
    val bulletSpeed = FloatArray(MAX_PLAYERS)
    val range = FloatArray(MAX_PLAYERS)
    val bulletRadius = FloatArray(MAX_PLAYERS)
    val damage = FloatArray(MAX_PLAYERS)
    val volley = IntArray(MAX_PLAYERS)
    val pierce = IntArray(MAX_PLAYERS)

    var enemyCount = 0
    val enemyId = IntArray(MAX_ENEMIES)
    val enemyType = IntArray(MAX_ENEMIES)
    val enemyElite = IntArray(MAX_ENEMIES)
    val enemyX = FloatArray(MAX_ENEMIES)
    val enemyY = FloatArray(MAX_ENEMIES)
    val enemyFlash = BooleanArray(MAX_ENEMIES)
    val bossSignal=IntArray(MAX_ENEMIES)
    val encounterPhase=IntArray(MAX_ENEMIES)
    val encounterSeed=IntArray(MAX_ENEMIES)
    val encounterAge=IntArray(MAX_ENEMIES)
    val shieldAmount=FloatArray(MAX_ENEMIES)
    val markX=FloatArray(MAX_ENEMIES)
    val markY=FloatArray(MAX_ENEMIES)
    val missiles=dev.david.tessel.core.sim.SiegeMissiles()
    val enemyCue = FloatArray(MAX_ENEMIES)
    val enemyAngle = FloatArray(MAX_ENEMIES)

    /** Health left; infinite for a boss, whose fall this phone never guesses. */
    val enemyHp = FloatArray(MAX_ENEMIES)
    val enemyIndex = IdMap(1024)

    // Enemy shots fired since the snapshot before, and ones used up.
    var bornCount = 0
    val bornId = IntArray(SNAPSHOT_SHOTS)
    val bornX = FloatArray(SNAPSHOT_SHOTS)
    val bornY = FloatArray(SNAPSHOT_SHOTS)
    val bornVx = FloatArray(SNAPSHOT_SHOTS)
    val bornVy = FloatArray(SNAPSHOT_SHOTS)
    val bornTick = IntArray(SNAPSHOT_SHOTS)
    var goneCount = 0
    val goneId = IntArray(SNAPSHOT_SHOTS)

    var coinCount = 0
    val coinId = IntArray(MAX_COINS)
    val coinX = FloatArray(MAX_COINS)
    val coinY = FloatArray(MAX_COINS)
    val coinIndex = IdMap(1024)

    val events = Events(1024)

    // The receiving player's shop, present only while the phase is SHOP.
    var hasShop = false
    var ability:dev.david.tessel.core.sim.AbilityShopData?=null
    val shopItem = IntArray(SHOP_SLOTS)
    val shopLevel = IntArray(SHOP_SLOTS)
    val shopPrice = IntArray(SHOP_SLOTS)
    val shopMaxed = BooleanArray(SHOP_SLOTS)
    val shopAffordable = BooleanArray(SHOP_SLOTS)
    val shopRarity = Array(SHOP_SLOTS) { dev.david.tessel.core.content.CardRarity.COMMON }
    val shopLevels = IntArray(SHOP_SLOTS)
    val shopLocked = BooleanArray(SHOP_SLOTS)
    var healAmount = 2

    /** Perk ids on offer to the receiving player, -1 for none. */
    val perkOffer = IntArray(dev.david.tessel.core.content.TankEvolution.REWARD_SLOTS) { -1 }
    var healPrice = 0
    var healsLeft = 0
    var canHeal = false
    var rerollPrice = 0
    var runLayers = dev.david.tessel.core.content.RunLayers.EMPTY
    var freeRefreshesLeft=0
    var canReroll = false
}

/**
 * Int-to-int map with open addressing. Cleared by bumping a generation
 * number rather than wiping the arrays, so it can be rebuilt every snapshot
 * without allocating.
 */
class IdMap(capacity: Int) {
    private val mask = capacity - 1
    private val shift = 32 - Integer.numberOfTrailingZeros(capacity)
    private val keys = IntArray(capacity)
    private val values = IntArray(capacity)
    private val stamp = IntArray(capacity)
    private var generation = 1

    init {
        require(capacity and mask == 0) { "capacity must be a power of two" }
    }

    fun clear() {
        generation++
    }

    fun put(key: Int, value: Int) {
        var i = hash(key)
        while (stamp[i] == generation && keys[i] != key) i = (i + 1) and mask
        stamp[i] = generation
        keys[i] = key
        values[i] = value
    }

    /** Value for [key], or -1. */
    operator fun get(key: Int): Int {
        var i = hash(key)
        while (stamp[i] == generation) {
            if (keys[i] == key) return values[i]
            i = (i + 1) and mask
        }
        return -1
    }

    /** Fibonacci hashing: multiply by 2^32 / golden ratio and keep the top bits. */
    private fun hash(key: Int) = (key * -0x61c88647) ushr shift
}
