package dev.david.tessel.core.sim

import dev.david.tessel.core.balance.GameBalance as B
import dev.david.tessel.core.equipment.ArsenalStat
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.RamWeapon

import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.StatusEffect
import dev.david.tessel.core.content.CampaignScaling
import dev.david.tessel.core.content.CampaignEconomy
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.CoreRules
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Elite
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.Scoring
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.content.UpgradeOffers
import dev.david.tessel.core.content.UpgradeStat
import dev.david.tessel.core.rng.Rng
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

const val ARENA_W = 1920f
const val ARENA_H = 864f
const val TICK_HZ = 60
const val TICK_SECONDS = 1f / TICK_HZ
const val MAX_PLAYERS = 8
const val MAX_ENEMIES = 400
const val MAX_BULLETS = 512
const val MAX_HOSTILE = 600
const val MAX_COINS = 300

/** Enemies may stand this far outside the arena while they walk in. */
const val OUTSIDE = 96f

const val STAGE_TICKS = Balance.STAGE_SECONDS * TICK_HZ
private const val CLEAR_TICKS = Balance.CLEAR_SECONDS * TICK_HZ
private const val GRID_CELL = 48f
private const val FLASH_TICKS = 3
private const val HURT_TICKS = 8

/** Short, so a stream of shots keeps landing; long enough that one hit is not three. */
private const val DUEL_INVULN_TICKS = 24
private const val DUEL_PAUSE_TICKS = 3 * TICK_HZ
private const val SEPARATION = 0.5f
private const val MUZZLE = 1.3f
private const val BULLET_MARGIN = 24f

/** A bullet checks for hits at least this often along its path, so fast shots cannot skip a small enemy. */
private const val SUBSTEP = 8f
private const val COIN_DRAG = B.Global.Combat.coinDrag
private const val MAGNET_ACCEL = B.Global.Combat.magnetAccel
private const val MAGNET_TOP_SPEED = B.Global.Combat.magnetTopSpeed
private const val TWO_PI = (2 * PI).toFloat()


/** The boss walks in this long after a boss stage begins. */
private const val BOSS_DELAY_TICKS = B.Global.Combat.bossDelayTicks

/** While its drones fly, the Apiary takes this share of each hit. */
private const val SHIELDED_DAMAGE = B.Global.Combat.shieldedDamage
private const val SHOCKWAVE_DAMAGE = B.Global.Combat.shockwaveDamage

val INVULN_TICKS = (Balance.INVULN_SECONDS * TICK_HZ).toInt()
val HOSTILE_TICKS = (Balance.HOSTILE_SECONDS * TICK_HZ).toInt()

/** A shot has to reach this far into the player's body to count; grazes are free. */
const val GRAZE = B.Global.Combat.graze
val REVIVE_TICKS = (Balance.REVIVE_SECONDS * TICK_HZ).toInt()

enum class Phase {
    /** Enemies keep arriving until the stage clock runs out, or the boss falls. */
    FIGHT,

    /** No more arrivals; the stragglers have a few seconds. */
    CLEAR,

    /** Between stages. Nothing moves until [World.nextStage]. */
    SHOP,
    OVER,
}

class World(seed: Long = 1L) {
    val rng = Rng(seed)
    internal var sessionSeed = seed
        private set
    internal var combatTelemetry: CombatTelemetry? = null
    internal var xpAwardTelemetry: ((Int, String, Long, Int, Int) -> Unit)? = null
    private val critRng = Rng(seed xor 0x43524954L)
    val events = Events()
    val players = PlayerState()
    val bullets = BulletPool(MAX_BULLETS)
    val droneWing = DroneWing()

    /** Enemy shots. Same storage as the players' bullets, owner -1. */
    val hostile = BulletPool(MAX_HOSTILE)
    private val counterGrid=Grid(96f,-BULLET_MARGIN,-BULLET_MARGIN,ARENA_W+BULLET_MARGIN,ARENA_H+BULLET_MARGIN,MAX_BULLETS)
    private fun teamCanDeflect()=!duel.on&&(0 until playerCount).any{p->
        players.present[p] && players.evolution[p]==TankEvolution.RAMMER && players.techniqueRank(p)>0
    }
    private fun teamCounterShots()=!duel.on&&(0 until playerCount).any{players.present[it]&&players.counterShots(it)}
    val enemies = EnemyPool(MAX_ENEMIES)
    val coins = CoinPool(MAX_COINS)
    val shop = Shop()
    private val nextBarrel = IntArray(MAX_PLAYERS)
    private val director = Director()
    private val roleAi = EnemyRoleAi(this)
    private val brains = Brains(this, roleAi)

    internal var enemyAiDiagnosticsEnabled: Boolean
        get() = roleAi.diagnostics
        set(value) { roleAi.diagnostics = value }

    internal fun enemyAiSample(enemy: Int): EnemyAiSample? = roleAi.sample(enemy)
    internal fun enemyAiMetrics(): EnemyAiMetrics = roleAi.metrics()

    // Bosses stay out of the grid: they are big enough to span many cells and are checked on their own.
    internal val grid = Grid(GRID_CELL, -OUTSIDE, -OUTSIDE, ARENA_W + OUTSIDE, ARENA_H + OUTSIDE, MAX_ENEMIES)

    /** Off in tests that want an empty arena. */
    var spawning = true

    /** The tutorial's arena: nothing hurts the player and the stage never ends. */
    var showcase = false
    var practice = false

    /** Developer option: hits are felt and shown, but cost no health. */
    var invincible = false

    // Developer options for single kinds: how fast, how tough, and how many health a hit from one takes.
    val devSpeed = FloatArray(Bestiary.size) { 1f }
    val devHealth = FloatArray(Bestiary.size) { 1f }
    val devDamage = IntArray(Bestiary.size) { 1 }

    /** A boss kind that comes in every stage, or -1 for the usual order. */
    var cataclysmPrototype = false
        private set
    internal val enemyRoleProfile get() = if (cataclysmPrototype) B.Enemies.RoleAi.Difficulties.CATACLYSM
        else B.Enemies.RoleAi.Difficulties[difficulty.ordinal]

    internal fun enableCataclysmPrototype() {
        require(playerCount == 1 && difficulty == Difficulty.IMPOSSIBLE && !duel.on)
        cataclysmPrototype = true
    }

    var devBoss = -1
    var devAllBosses=false

    fun devAllow(kinds: BooleanArray?) {
        director.allow = kinds
    }

    /** Developer option: gives player 0 these upgrade levels (id to level) before the run, with the health a Max Health level adds. */
    fun devUpgrades(levels: Map<Int, Int>) {
        for ((id, level) in levels) {
            if (id !in 0 until Upgrades.count) continue
            val n = level.coerceIn(0, Upgrades.of(id).maxLevel)
            devSetUpgrade(id,n)
        }
    }

    /** Exact, reversible edits for an isolated developer world. No coins are created by these setters. */
    private fun devHull(delta:Int){
        val pl=players
        pl.maxHp[0]=(pl.maxHp[0]+delta).coerceAtLeast(1)
        if(pl.hp[0]>0)pl.hp[0]=(pl.hp[0]+delta).coerceIn(1,pl.maxHp[0])
    }
    fun devSetUpgrade(id:Int,level:Int){
        if(id !in 0 until Upgrades.count)return
        val pl=players
        val old=pl.levels[0][id];val next=level.coerceIn(0,Upgrades.of(id).maxLevel)
        pl.levels[0][id]=next
        val quality=UpgradeOffers.quality(pl.cardQuality[0],id)
        val hp=if(quality==null)Upgrades.amount(id,UpgradeStat.MAX_HP).toInt() else Upgrades.purchaseHp(id,1,quality)
        devHull((next-old)*hp)
        if(next==0)pl.cardQuality[0]=UpgradeOffers.withQuality(pl.cardQuality[0],id,null)
    }
    fun devSetPerk(id:Int,owned:Boolean){
        if(id !in Perks.bossCards)return
        val pl=players;val before=pl.has(0,id)
        if(before==owned)return
        pl.perks[0]=if(owned)pl.perks[0] or (1 shl id) else pl.perks[0] and (1 shl id).inv()
        if(id==Perks.THICK_SKIN)devHull(if(owned)2 else -2)
        if(id==Perks.SECOND_WIND)pl.windUsed[0]=false
    }
    fun devSetSkillMask(mask:Long){
        val pl=players
        val before=pl.skill(0,dev.david.tessel.core.content.SkillBonus.HEALTH)
        pl.setSkills(0,mask)
        devHull(pl.skill(0,dev.david.tessel.core.content.SkillBonus.HEALTH)-before)
    }
    fun devSetFrame(frame:TankEvolution){
        val pl=players
        devHull(frame.hullBonus-pl.evolution[0].hullBonus)
        pl.evolution[0]=frame
        pl.techniqueCooldown[0]=0
        pl.techniqueActive[0]=0
        pl.shieldCooldown[0]=0
        droneWing.clearOwner(0)
    }
    /** Jump into the real shop at the selected stage without awarding clear loot or progression. */
    fun devOpenShop(){
        require(playerCount==1&&!duel.on)
        enemies.clear();hostile.clear();bullets.clear();coins.clear();droneWing.clear()
        boss=-1;bossDue=-1;shownBossType=-1;core.reset();encounters.clear();events.clear()
        phase=Phase.SHOP
        shop.open(this)
    }

    var rehearsalBossStage = 0
        private set
    private var rehearseEveryShop = false

    /** Skip only combat. Each omitted stage still pays its estimated pickups and the real
     * clear reward, grants its hull growth, and rolls the campaign shop and boss choices. */
    fun startBossRehearsal(target: Int, everyShop: Boolean) {
        require(playerCount == 1 && stage == 1 && phase == Phase.FIGHT && !duel.on)
        Bestiary.campaignBoss(target)
        rehearsalBossStage = target
        rehearseEveryShop = everyShop
        prepareRehearsalShops()
    }

    /** Automated, budget-limited stage preparation; deliberately never used in normal runs. */
    fun startRandomBossRehearsal(target:Int) {
        players.techniquePreview[0]=false
        players.campaignAbilities=true
        val planner=BossPracticeBuild(this,target)
        startBossRehearsal(target,true)
        while(phase==Phase.SHOP && stage<target){
            planner.buyForCurrentShop()
            advanceBossRehearsal()
        }
        players.hp[0]=players.maxHp[0]
        events.clear()
    }

    private fun prepareRehearsalShops() {
        while (stage < rehearsalBossStage && phase == Phase.FIGHT) {
            val bossStage = stage % Bestiary.BOSS_EVERY == 0
            var drops = 0f
            val kills: Int
            if (bossStage) {
                val boss = Bestiary.of(Bestiary.campaignBoss(stage))
                kills = if (stage == CampaignScaling.TWIN_STAGE) 2 else 1
                drops = kills * boss.coins * boss.coinChance
                bossesDown += kills
            } else {
                // Approximate a cleared wave from its midpoint spawn mix and threat budget.
                val seconds = stageDurationTicks.toFloat()/TICK_HZ
                var weight = 0f
                var cost = 0f
                for (id in 0 until Bestiary.size) {
                    val chance = director.weight(id, stage, seconds / 2)
                    val enemy = Bestiary.of(id)
                    weight += chance
                    cost += chance * enemy.cost
                    drops += chance * enemy.coins * enemy.coinChance
                }
                val budget = director.ratePerSecond(stage, .5f) * seconds * difficulty.spawn
                kills = if (cost > 0) (budget * weight / cost).roundToInt() else 0
                drops = if (weight > 0) kills * drops / weight else 0f
            }
            players.kills[0] += kills
            creditSeat(0, (drops * coinBase * (1f + players.wealth(0)) * difficulty.coinValue).roundToInt())
            openShop()
            if (rehearseEveryShop || bossStage || stage + 1 == rehearsalBossStage) return
            nextStage()
            events.clear()
        }
    }

    fun advanceBossRehearsal() {
        if (rehearsalBossStage == 0 || phase != Phase.SHOP || shop.perkPending(0)) return
        nextStage()
        prepareRehearsalShops()
    }

    fun devFinish(won:Boolean){
        require(playerCount==1&&!duel.on)
        enemies.clear();hostile.clear();bullets.clear();coins.clear();droneWing.clear()
        boss=-1;bossDue=-1;shownBossType=-1;core.reset();encounters.clear();events.clear()
        victory=won
        if(won)stage=50 else players.hp[0]=0
        phase=Phase.OVER
    }

    /** Developer option: perks the player starts with. */
    fun devPerks(ids: Set<Int>) {
        for (k in ids) {
            if (k !in 0 until Perks.count || players.has(0, k)) continue
            players.perks[0] = players.perks[0] or (1 shl k)
            if (k == Perks.THICK_SKIN) {
                players.maxHp[0] += 2
                players.hp[0] += 2
            }
        }
    }

    /** Starts the chosen boss walking in at the start of a run. */
    fun bringDevBoss() {
        if (devBoss >= 0 || devAllBosses) bossDue = BOSS_DELAY_TICKS
    }

    var tick = 0
        private set
    var playerCount = 1
        private set
    private var standaloneSkillTree = false
    internal var progressionPromotions = true
    internal var progressionAffinities = true
    internal var progressionUtilities = true
    internal val expandedSoloSkills: Boolean
        get() = !duel.on && !practice && (standaloneSkillTree || players.soloArsenalProgress != null)

    internal fun enableExpandedSoloSkills() {
        require(playerCount == 1)
        standaloneSkillTree = true
    }

    internal fun enableCoopCampaignSkills() {
        require(playerCount > 1)
        standaloneSkillTree = true
        for (seat in 0 until playerCount)
            players.applyArsenal(seat, ArsenalLoadout.EMPTY, newRun = false, progress = ArsenalRunProgress.EMPTY)
    }
    var difficulty = Difficulty.NORMAL
        internal set(value) {
            field = value
            players.campaignDifficulty = value
        }
    var phase = Phase.FIGHT
        private set
    var stage = 1
        private set

    /** Ticks of fighting in the current stage. */
    var stageTicks = 0
        private set
    internal val stageContracts = arrayOfNulls<StageContract>(MAX_PLAYERS)
    internal var soloContract: StageContract?
        get() = stageContracts[0]
        set(value) { stageContracts[0] = value }
    internal var coopContractsAllowed = false
    internal fun contractSpeed(seat: Int) = stageContracts[seat]?.speedFactor ?: 1f
    internal fun contractDamage(seat: Int) = stageContracts.getOrNull(seat)?.damageFactor ?: 1f

    /**
     * Players on another phone. Their phone decides what their shots hit and
     * what hits them, from what it shows, so a slow link never costs them a
     * hit they dodged or a kill they landed. Here their shots are only drawn.
     */
    val remote = BooleanArray(MAX_PLAYERS)
    private val bump = Bump()
    private val assistedInputs=Array(MAX_PLAYERS){PlayerInput()}
    val duel = Duel()
    val encounters = EncounterDirector(this)
    val core = CoreFight(this)

    /** The run was won: the Core and its eight bosses are down. */
    var victory = false
        private set

    /** Bosses beaten this run, by the whole team. */
    var bossesDown = 0
        internal set

    /** Index of the boss in [enemies], or -1. Refreshed whenever indices can move. */
    var boss = -1
        private set

    /** On a client, the host's word for the boss: its type and how much health it has left. */
    private var shownBossType = -1
    private var shownBossHealth = 0f
    private var shownBossPhase = 1

    val over get() = phase == Phase.OVER

    private val stageEarned = IntArray(MAX_PLAYERS)
    private val rawStagePickups = LongArray(MAX_PLAYERS)
    private val stageKills = IntArray(MAX_PLAYERS)
    private var cleanupStarted=0
    // The last few bodies engage immediately. Even a larger remaining crowd
    // must stop its wandering/retreat patterns once the cleanup grace expires.
    val cleanupPursuit get()=phase==Phase.CLEAR &&
        (enemies.count<=B.Enemies.Movement.cleanupPursuitCount ||
         tick-cleanupStarted>=B.Enemies.Movement.cleanupPursuitSeconds*TICK_HZ)
    private var clearTicks = 0
    val clearSecondsLeft get()=if(phase==Phase.CLEAR && clearTicks in 1 until CLEAR_TICKS)
        (CLEAR_TICKS-clearTicks+TICK_HZ-1)/TICK_HZ else 0
    internal fun showClearSeconds(seconds:Int){
        clearTicks=if(seconds in 1..Balance.CLEAR_SECONDS)(CLEAR_TICKS-seconds*TICK_HZ).coerceAtLeast(1) else 0
    }
    private var coinBase = 1f
    private var nextId = 1
    private var bossDue = -1

    private val runXp = arrayOfNulls<RunXpProgress>(MAX_PLAYERS)

    init {
        reset(seed = seed)
    }

    internal val soloXp get() = runXp[0].takeIf { playerCount == 1 }
    internal fun xpFor(seat: Int) = runXp.getOrNull(seat)
    internal val xpActionEpoch get() = sessionSeed xor 0x58505350L

    internal fun enableCampaignXp() {
        check(stage == 1)
        for (seat in 0 until playerCount) runXp[seat] = RunXpProgress()
    }

    internal fun enableSoloXp() {
        check(playerCount == 1 && stage == 1)
        enableCampaignXp()
    }

    fun reset(players: Int = 1, seed: Long = rng.nextLong(), difficulty: Difficulty = this.difficulty) {
        runXp.fill(null)
        sessionSeed = seed
        standaloneSkillTree = false
        rng.seed(seed)
        critRng.seed(seed xor 0x43524954L)
        rehearsalBossStage = 0
        showcase = false
        practice = false
        this.difficulty = difficulty
        tick = 0
        phase = Phase.FIGHT
        stage = 1
        stageTicks = 0
        stageContracts.fill(null)
        coopContractsAllowed = false
        clearTicks = 0
        coinBase = coinBaseFor(stage)
        nextId = 1
        playerCount = players.coerceIn(1, MAX_PLAYERS)
        this.players.reset(playerCount, difficulty.bonusHp)
        this.players.campaignDifficulty = difficulty
        cataclysmPrototype = false
        roleAi.reset()
        stageEarned.fill(0); stageKills.fill(0); rawStagePickups.fill(0); shareTurn=0
        shop.reset()
        bullets.clear()
        droneWing.clear()
        hostile.clear()
        enemies.clear()
        coins.clear()
        events.clear()
        boss = -1
        bossDue = -1
        bossesDown = 0
        shownBossType = -1
        remote.fill(false)
        duel.clear()
        core.reset();encounters.clear()
        victory = false
        nextBarrel.fill(0)
        director.startStage()
    }

    /** The host alone validates licenses, activation and cooldown. No free PvP or practice boost. */
    fun commandDrones(p:Int,command:Int,expectedFrame:Int):Boolean {
        if(p !in 0 until playerCount || command !in 0..2 || duel.on || !players.alive(p) || phase !in listOf(Phase.FIGHT,Phase.CLEAR))return false
        val frame=players.evolution[p]
        if(frame.ordinal!=expectedFrame)return false
        val profile = players.expansionProfiles[p]
        if (!frame.drones) {
            if (command !in 0..1 || RamGeometry.weapon(frame)?.hasControl != true) return false
            players.expansionProfiles[p] = profile.withRamCommand(frame, command)
            if (frame == TankEvolution.FORTRESS && command == 1) players.sawSpeed[p] = 0f
            return true
        }
        val next = if (command == 2 && profile.droneCommand(frame) == 2)
            dev.david.tessel.core.content.Techniques.MANUAL_COMMAND else command
        players.expansionProfiles[p] = profile.withDroneCommand(frame, next)
        return true
    }

    fun activateTechnique(p:Int):Boolean{
        val pl=players
        if(p !in 0 until playerCount||!pl.alive(p)||duel.on||practice||(phase!=Phase.FIGHT && phase!=Phase.CLEAR)||pl.stun[p]>0||pl.techniqueCooldown[p]>0||pl.techniqueActive[p]>0)return false
        val rank=pl.techniqueRank(p);if(rank<=0)return false
        val def=pl.technique(p)
        if(dev.david.tessel.core.content.techniqueBlock(def.kind,pl.hp[p],pl.maxHp[p],pl.stun[p])!=null)return false
        if(def.kind==dev.david.tessel.core.content.TechniqueKind.FIELD_REPAIR){
            pl.hp[p]=minOf(pl.maxHp[p],pl.hp[p]+def.heal(pl.maxHp[p],rank))
        }
        val cooldown = def.recovery(rank) * TICK_HZ
        val reduction = pl.arsenalBonus(p, ArsenalStat.ABILITY_COOLDOWN) * .01f
        pl.techniqueCooldown[p] = (cooldown * (1f - reduction)).roundToInt()
            .coerceAtLeast(B.Arsenal.ModifierLimits.minimumCooldownTicks)
        pl.techniqueActive[p]=def.duration(rank)*TICK_HZ
        events.add(Events.TECHNIQUE,p,pl.x[p],pl.y[p])
        if(def.kind==dev.david.tessel.core.content.TechniqueKind.PULSE || def.kind==dev.david.tessel.core.content.TechniqueKind.SHOCKWAVE){
            val e=enemies;val reach=pl.pulseReach(p)
            val impact = if (pl.evolution[p].melee) pl.ramDamage(p) else pl.damage(p)
            val hit = impact * def.pulseStrength(rank)
            if(def.deflects)reflectIncoming(p,reach,hit)
            val limit=e.count
            for(j in 0 until limit){
                if(e.hp[j]<=0f||core.docked(j))continue
                val dx=e.x[j]-pl.x[p];val dy=e.y[j]-pl.y[p];val ds=dx*dx+dy*dy
                if(ds>reach*reach)continue
                val len=sqrt(ds).coerceAtLeast(.1f)
                val boss=Bestiary.of(e.type[j]).boss
                if(boss){
                    // Normal boss invulnerability and shield checks remain in damageEnemy.
                    damageEnemy(j,hit,0f,0f,p,damageKind="ability")
                }else{
                    damageEnemy(j,hit,dx/len,dy/len,p,damageKind="ability")
                    e.kx[j]+=dx/len*def.pulsePush(rank)/Bestiary.of(e.type[j]).mass
                    e.ky[j]+=dy/len*def.pulsePush(rank)/Bestiary.of(e.type[j]).mass
                }
            }
        }
        return true
    }

    private fun reflectIncoming(p:Int,reach:Float,damage:Float){
        val h=hostile
        val x=players.x[p]; val y=players.y[p]
        repeat(B.Abilities.Curves.deflectLimit){
            var best=-1
            var nearest=reach*reach
            for(i in 0 until h.count){
                val dx=h.x[i]-x;val dy=h.y[i]-y
                val distance=dx*dx+dy*dy
                if(h.life[i]>0 && distance<=nearest && dx*h.vx[i]+dy*h.vy[i]<0f){
                    best=i;nearest=distance
                }
            }
            if(best<0)return
            val i=best
            val shot=bullets.add(nextId++,h.x[i],h.y[i],-h.vx[i],-h.vy[i],TICK_HZ,damage,h.radius[i],0,p)
            if(shot<0)return
            val speed=sqrt(h.vx[i]*h.vx[i]+h.vy[i]*h.vy[i]).coerceAtLeast(.001f)
            events.add(Events.DEFLECTION,p,h.x[i],h.y[i],-h.vx[i]/speed,-h.vy[i]/speed,ref=speed.roundToInt().coerceIn(1,65535))
            h.life[i]=0
            droneWing.markIntercepted(h.id[i],tick)
            events.add(Events.HOSTILE_GONE,h.id[i])
            events.add(Events.DRONE_BLOCK,p,h.x[i],h.y[i])
        }
    }

    /** Auto aim chooses the closest visible target; manual fire always wins.
     * Joining phones use the same helper against their interpolated view. */
    fun assistAim(p:Int,input:PlayerInput,reach:Float,replica:Boolean=false){
        if(input.fire||p !in 0 until playerCount||!players.alive(p))return
        val e=enemies;val px=players.x[p];val py=players.y[p]
        val assistRange = reach * B.Abilities.aimRangeFactor
        var best=assistRange*assistRange;var target=-1
        for(j in 0 until e.count){
            if(e.hp[j]<=0f||core.docked(j))continue
            val type=e.type[j]
            if(type==Bestiary.CORE&&(e.mode[j]==2||core.hazards.hidden>0))continue
            if(e.signal[j]==EncounterDirector.RUSH || e.signal[j]==EncounterDirector.MIRROR || (type==Bestiary.APIARY && e.signal[j]==EncounterDirector.BROOD) || encounters.field.contact(px,py,e.x[j],e.y[j],0f)>=0)continue
            if(!replica&&Bestiary.of(type).boss&&(e.mode[j]==0||(type==Bestiary.GYRE&&e.mode[j]==1&&e.elite[j]!=Elite.TETHERED)))continue
            val dx=e.x[j]-px;val dy=e.y[j]-py;val ds=dx*dx+dy*dy
            if(ds<best&&ds>.001f){best=ds;target=j}
        }
        if(target>=0){val len=sqrt(best);input.aimX=(e.x[target]-px)/len;input.aimY=(e.y[target]-py)/len;input.fire=true}
    }

    fun step(inputs: Array<PlayerInput>) {
        if (phase == Phase.SHOP || phase == Phase.OVER) return
        tick++
        if (phase == Phase.FIGHT) {
            stageTicks++
            if (stageTicks >= stageDurationTicks && !isBossStage() && !practice && !duel.on) endFight()
        }

        players.remember()
        bullets.remember()
        hostile.remember()
        enemies.remember()
        coins.remember()

        for (p in 0 until playerCount) if (players.present[p]) {
            // The active interval finishes before recharge begins. Only battle ticks advance either timer.
            if(players.defenseCooldown[p]>0)players.defenseCooldown[p]--
            if(players.techniqueActive[p]>0)players.techniqueActive[p]--
            else if(players.techniqueCooldown[p]>0)players.techniqueCooldown[p]--
            if(!players.alive(p))players.techniqueActive[p]=0
            updatePlayer(p, inputs[p])
            if(players.shieldCooldown[p] > 0) players.shieldCooldown[p]--
            if(players.poisonTicks[p] > 0 && players.alive(p)) {
                players.poisonTicks[p]--
                if(players.poisonTicks[p] % TICK_HZ == 0) poisonTick(p)
            }
            if(!duel.on&&!practice&&phase==Phase.FIGHT&&players.alive(p)&&players.hp[p]<players.maxHp[p]){
                if(++players.regenProgress[p]>=players.regenIntervalTicks(p)){
                    players.hp[p]++;players.regenProgress[p]=0
                    combatTelemetry?.record(CombatTelemetryEvent.REGENERATION, p, -1, 1f, false, "regeneration")
                }
            }else if(!players.alive(p)||players.hp[p]>=players.maxHp[p])players.regenProgress[p]=0
        }
        bumpPlayers()
        if (bossDue > 0 && --bossDue == 0) bringBoss()
        encounters.field.clear()
        brains.think()
        encounters.field.constrain(this)
        encounters.missiles.step(this)
        core.tick()
        grid.clear()
        for (i in 0 until enemies.count) if (!Bestiary.of(enemies.type[i]).boss) grid.insert(i, enemies.x[i], enemies.y[i])
        separateEnemies()
        ramAttacks()
        droneWing.step(this, inputs)
        moveBullets()
        if (duel.on) duelStep()
        moveHostile()
        touchPlayers()
        for(p in 0 until playerCount) if(!players.alive(p)) droneWing.clearOwner(p)
        revivePlayers()
        moveCoins()

        bullets.sweep()
        hostile.sweep()
        enemies.sweep()
        coins.sweep()
        findBoss()
        if (phase == Phase.OVER) return
        if (spawning && phase == Phase.FIGHT) director.update(this)

        when {
            !duel.on && nobodyStanding() -> {
                phaseAtWipe=phase
                phase = Phase.OVER
                events.add(Events.RUN_OVER, 0)
            }
            phase == Phase.CLEAR -> {
                if(enemies.count>0)clearTicks=0
                else {
                    // No enemy remains (including split children). Start the invisible cleanup delay.
                    if(clearTicks==0){for(i in 0 until hostile.count)events.add(Events.HOSTILE_GONE,hostile.id[i]);hostile.clear()}
                    if(++clearTicks>=CLEAR_TICKS){if((showcase && isBossStage()) || stage == rehearsalBossStage)win() else openShop()}
                }
            }
        }
    }

    /** Leaves the shop and starts the next, harder stage. */
    private var phaseAtWipe=Phase.FIGHT
    fun canResumeAfterWipe(seats:Int):Boolean {
        if(phase!=Phase.OVER || victory || practice || duel.on || seats==0)return false
        var team=0
        for(p in 0 until playerCount)if(players.present[p]){
            if(players.hp[p]>0)return false
            team=team or (1 shl p)
        }
        return seats==team
    }
    fun resumeAfterWipe(earnedSeats:Int):Boolean{
        if(!canResumeAfterWipe(earnedSeats))return false
        var resumed=false
        for(seat in 0 until playerCount)if(earnedSeats and (1 shl seat)!=0)resumed=reviveSeat(seat)||resumed
        return resumed
    }
    private fun reviveSeat(seat:Int):Boolean{
        if(duel.on||practice||victory||seat !in 0 until playerCount||!players.present[seat]||players.hp[seat]>0)return false
        players.hp[seat]=maxOf(1,players.maxHp[seat]*dev.david.tessel.core.balance.GameBalance.Playtest.Continues.hpPercent/100)
        players.invuln[seat]=dev.david.tessel.core.balance.GameBalance.Playtest.Continues.graceTicks
        players.revive[seat]=0;players.killedBy[seat]=Cause.NONE
        phase=phaseAtWipe
        return true
    }

    fun nextStage() {
        if (phase != Phase.SHOP) return
        stage++
        stageContracts.fill(null)
        players.earned.copyInto(stageEarned); players.kills.copyInto(stageKills); rawStagePickups.fill(0)
        stageTicks = 0
        coinBase = coinBaseFor(stage)
        phase = Phase.FIGHT
        // Anyone who went down comes back for the new stage at half health.
        for (p in 0 until playerCount) {
            if(players.alive(p) && players.has(p,Perks.PIT_STOP))
                players.hp[p]=min(players.maxHp[p],players.hp[p]+B.Tanks.Perks.pitStopHeal)
            players.defenseCooldown[p]=0
            if (players.present[p] && players.hp[p] == 0) {
                players.hp[p] = max(1, players.maxHp[p] / 2)
                players.killedBy[p] = Cause.NONE
            }
        }
        for (p in 0 until playerCount) { players.windUsed[p] = false; players.shieldCooldown[p] = 0; players.ramMoveX[p]=0f;players.ramMoveY[p]=0f;players.ramEngaged[p]=false; players.poisonTicks[p] = 0; players.poisonSource[p]=-1; players.stun[p]=0;players.ramBudgetUntil[p]=0 }
        players.remember()
        nextBarrel.fill(0)
        director.startStage()
        bossDue = if (isBossStage()) BOSS_DELAY_TICKS else -1
        events.add(Events.STAGE_START, stage)
    }

    /**
     * What a [Checkpoint] keeps of this run. Taken while the shop is open, or at
     * the very start of a run; at any other moment the fight in progress is lost.
     */
    fun capture(): Checkpoint {
        val cp = Checkpoint(difficulty, stage, tick, playerCount, phase == Phase.SHOP, bossesDown)
        for (seat in 0 until playerCount) cp.runXp[seat] = xpFor(seat)?.let { RunXpProgress.restore(it.snapshot()) }
        cp.expandedSoloSkills = expandedSoloSkills
        val pl = players
        if (playerCount == 1) {
            cp.soloArsenal = pl.soloArsenal
            cp.soloArsenalProgress = pl.soloArsenalProgress
            cp.soloContract = soloContract.takeIf { phase == Phase.FIGHT }
        } else if (expandedSoloSkills) {
            pl.arsenalLoadouts.copyInto(cp.coopLoadouts)
            if (phase == Phase.FIGHT) stageContracts.copyInto(cp.coopContracts)
        }
        for (p in 0 until playerCount) {
            cp.present[p] = pl.present[p]
            cp.hp[p] = pl.hp[p]
            cp.maxHp[p] = pl.maxHp[p]
            cp.coins[p] = pl.coins[p]
            cp.earned[p] = pl.earned[p]
            cp.kills[p] = pl.kills[p]
            cp.points[p] = pl.points[p]
            cp.fired[p] = pl.fired[p]
            cp.dealt[p] = pl.dealt[p]
            cp.taken[p] = pl.taken[p]
            cp.downs[p] = pl.downs[p]
            cp.revived[p] = pl.revived[p]
            pl.levels[p].copyInto(cp.levels[p])
            cp.perks[p] = pl.perks[p]
            cp.skillNodes[p]=pl.skillMask(p)
            cp.startingSkillNodes[p]=pl.startingSkillNodes[p]
            cp.expansionProfiles[p]=pl.expansionProfiles[p]
            pl.rankPowerBonus[p].copyInto(cp.rankPowerBonus[p]);cp.cardQuality[p]=pl.cardQuality[p]
            cp.runLayers[p]=pl.runLayers[p]
            cp.techniqueCooldown[p]=pl.techniqueCooldown[p]
            cp.character[p] = pl.character[p]
            cp.evolution[p] = pl.evolution[p]
            cp.lastEvolutionStage[p] = pl.lastEvolutionStage[p]
            pl.upgradeSpent[p].copyInto(cp.upgradeSpent[p])
            cp.appearance[p] = pl.appearance[p]
            cp.missionMask[p] = pl.missionMask[p]
        }
        if (cp.inShop) shop.keep(cp)
        return cp
    }

    /**
     * Carries on the run in [cp]: in its shop, or from its start. [seated]
     * says which seats have a player this time; one who sat out last time,
     * or went down, comes back at half health.
     */
    fun restore(cp: Checkpoint, seed: Long, allowArsenal: Boolean = false, seated: (Int) -> Boolean) {
        reset(players = cp.players, seed = seed, difficulty = cp.difficulty)
        for (seat in 0 until cp.players) runXp[seat] = cp.runXp[seat]?.let { RunXpProgress.restore(it.snapshot()) }
        if (allowArsenal && cp.players == 1) enableExpandedSoloSkills()
        if (cp.players > 1 && cp.expandedSoloSkills) enableCoopCampaignSkills()
        val pl = players
        for (p in 0 until cp.players) {
            pl.maxHp[p] = cp.maxHp[p].coerceAtLeast(1)
            pl.hp[p] = cp.hp[p].coerceAtMost(pl.maxHp[p])
            pl.coins[p] = cp.coins[p]
            pl.earned[p] = cp.earned[p]
            pl.kills[p] = cp.kills[p]
            pl.points[p] = cp.points[p]
            pl.fired[p] = cp.fired[p]
            pl.dealt[p] = cp.dealt[p]
            pl.taken[p] = cp.taken[p]
            pl.downs[p] = cp.downs[p]
            pl.revived[p] = cp.revived[p]
            cp.levels[p].copyInto(pl.levels[p])
            pl.perks[p] = cp.perks[p]
            pl.startingSkillNodes[p]=cp.startingSkillNodes[p]
            pl.setSkills(p,cp.skillNodes[p] or SkillGraph.fromLegacy(cp.perks[p]))
            pl.expansionProfiles[p]=cp.expansionProfiles[p]
            cp.rankPowerBonus[p].copyInto(pl.rankPowerBonus[p]);pl.cardQuality[p]=cp.cardQuality[p]
            pl.runLayers[p]=cp.runLayers[p]
            pl.techniqueCooldown[p]=cp.techniqueCooldown[p];pl.techniqueActive[p]=0
            pl.character[p] = cp.character[p]
            pl.evolution[p] = cp.evolution[p]
            pl.lastEvolutionStage[p] = cp.lastEvolutionStage[p]
            cp.upgradeSpent[p].copyInto(pl.upgradeSpent[p])
            // Migrate incompatible old ranks once. Preserve all universal
            // and converted drone ranks, mixed hull health, and legacy gun
            // multishot/velocity on Basic for save compatibility.
            for(u in 0 until Upgrades.count){
                if(pl.levels[p][u]<=0||Upgrades.retainsPurchased(u,pl.evolution[p],expandedSoloSkills))continue
                val refund=if(u==Upgrades.RAM_DAMAGE)pl.upgradeSpent[p][u] else (pl.upgradeSpent[p][u]*.7).toInt()
                pl.coins[p]=(pl.coins[p].toLong()+refund.coerceAtLeast(0)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                pl.upgradeSpent[p][u]=0;pl.levels[p][u]=0
                pl.rankPowerBonus[p][u]=0;pl.cardQuality[p]=UpgradeOffers.withQuality(pl.cardQuality[p],u,null)
            }
            pl.appearance[p] = cp.appearance[p]
            pl.missionMask[p] = cp.missionMask[p]
            pl.present[p] = seated(p)
            if (!pl.present[p]) pl.hp[p] = 0 else if (pl.hp[p] <= 0) pl.hp[p] = max(1, pl.maxHp[p] / 2)
        }
        if (allowArsenal && cp.players == 1) {
            pl.applySoloArsenal(cp.soloArsenal, newRun = false, progress = cp.soloArsenalProgress)
        } else if (cp.players > 1 && cp.expandedSoloSkills) {
            for (p in 0 until cp.players)
                pl.applyArsenal(p, cp.coopLoadouts[p], newRun = false, progress = ArsenalRunProgress.EMPTY)
        }
        if (allowArsenal && cp.players == 1) soloContract = cp.soloContract
        if (cp.players > 1 && cp.expandedSoloSkills) cp.coopContracts.copyInto(stageContracts)
        if (!cp.inShop && stageContracts.all { it == null }) return
        stage = cp.stage
        tick = cp.tick
        bossesDown = cp.bossesDown
        coinBase = coinBaseFor(stage)
        if (!cp.inShop) {
            pl.kills.copyInto(stageKills)
            pl.earned.copyInto(stageEarned)
            director.startStage()
            return
        }
        phase = Phase.SHOP
        shop.bringBack(this, cp)
    }

    internal fun clearedContract(seat: Int = 0): StageContract? = stageContracts[seat]?.takeIf {
        it.cleared(players.hp[seat], players.maxHp[seat], players.kills[seat] - stageKills[seat], difficulty)
    }

    /** Skips straight to the start of [stage]. For tests and the debug stress rig. */
    internal fun skipTo(stage: Int) {
        if (stage <= this.stage) return
        enemies.clear()
        hostile.clear()
        bullets.clear()
        droneWing.clear()
        coins.clear()
        boss = -1
        this.stage = stage - 1
        phase = Phase.SHOP
        nextStage()
    }

    /** A player whose phone left for good. Their body goes, the rest play on. */
    fun removePlayer(p: Int) {
        if (p !in 0 until playerCount || !players.present[p]) return
        players.present[p] = false
        droneWing.clearOwner(p)
        players.hp[p] = 0
        for (i in 0 until coins.count) if (coins.target[i] == p) coins.target[i] = -1
        if (phase != Phase.SHOP && phase != Phase.OVER && nobodyStanding()) {
            phase = Phase.OVER
            events.add(Events.RUN_OVER, 0)
        }
    }

    /**
     * For a client's copy of the world: takes the host's clock and phase
     * instead of running its own. Nothing else about the copy is simulated.
     */
    fun adopt(tick: Int, stage: Int, phase: Phase, stageTicks: Int, players: Int, difficulty: Difficulty, bossType: Int, bossHealth: Float, bossPhase:Int=1) {
        this.tick = tick
        this.stage = stage
        this.phase = phase
        this.stageTicks = stageTicks
        this.playerCount = players.coerceIn(1, MAX_PLAYERS)
        this.difficulty = difficulty
        shownBossType = bossType
        shownBossHealth = bossHealth
        shownBossPhase = bossPhase
    }

    fun isBossStage() = devAllBosses || devBoss >= 0 || stage % Bestiary.BOSS_EVERY == 0

    /** Type of the boss on the field, or -1. */
    fun bossPhase()=if(boss>=0)enemies.battlePhase[boss] else shownBossPhase

    fun bossType(): Int = if (boss >= 0) enemies.type[boss] else shownBossType

    /** 0..1 health of the boss on the field. */
    fun bossHealth(): Float = if (boss >= 0) (enemies.hp[boss] / enemies.maxHp[boss]).coerceIn(0f, 1f) else shownBossHealth

    /** Developer option: every enemy that turns up is elite. */
    var devElites = false

    internal fun tacticalElitesEnabled(): Boolean =
        !duel.on && (cataclysmPrototype || players.calibratedArsenal(0) || playerCount == 1 && devElites)

    /** Makes enemy [i] elite with some chance for this stage, or always with the developer option. */
    fun maybeElite(i: Int) {
        if (i < 0) return
        val type = enemies.type[i]
        val def = Bestiary.of(type)
        if (def.boss || def.from == 0 || def.cost < 1f) return
        val tactical = tacticalElitesEnabled()
        val roleProfile = enemyRoleProfile
        val frequency = (if (tactical) .90f + .22f * roleProfile.coordination else 1f) *
            (if (cataclysmPrototype) B.Enemies.RoleAi.cataclysmEliteScale else 1f)
        if (!devElites && rng.nextFloat() >= Elite.chance(stage) * frequency) return
        val base = rng.int(1, Elite.COUNT - 1)
        val trait = if (tactical && rng.nextFloat() < roleProfile.coordination * .37f) {
            when (EnemyRoleCatalog.role(type)) {
                EnemyRole.SUPPORT, EnemyRole.MARKSMAN -> Elite.SUPPORT
                EnemyRole.PURSUER, EnemyRole.HEAVY_ASSAULT, EnemyRole.EVASIVE -> Elite.REGENERATOR
                EnemyRole.DEFENDER, EnemyRole.SUPPRESSOR, EnemyRole.FLANKER, EnemyRole.INTERCEPTOR -> Elite.COMMANDER
            }
        } else base
        makeElite(i, trait)
    }

    fun makeElite(i: Int, trait: Int) {
        if (Elite.isTactical(trait) && (!tacticalElitesEnabled() || Bestiary.of(enemies.type[i]).boss)) return
        enemies.elite[i] = trait
        if (Elite.isTactical(trait)) {
            val support = if (trait == Elite.SUPPORT) .32f else .24f
            enemies.eliteAidBudget[i] = enemies.maxHp[i] * support
            enemies.eliteAidAt[i] = tick
        } else {
            enemies.hp[i] *= Elite.HEALTH
            enemies.maxHp[i] *= Elite.HEALTH
        }
    }

    var onEncounter: ((Int,Int)->Unit)? = null
    var onDefeat: ((Int,Int)->Unit)? = null

    fun spawnEnemy(type: Int, x: Float, y: Float, scriptedEscort: Boolean = false): Int {
        val def = Bestiary.of(type)
        val lancerHull=if(type==Bestiary.LANCER && stage==10 && difficulty==Difficulty.IMPOSSIBLE) .85f else 1f
        val hull = if (def.boss) bossHpScale() * (if (scriptedEscort) 1f else soloBossHull(type))
            else enemyHpScale()
        val hp = def.hp * hull * devHealth[type] * lancerHull
        val i = enemies.add(nextId++, type, x, y, hp)
        if (i >= 0) { brains.prepare(i);onEncounter?.invoke(type,stage) }
        return i
    }

    /** One enemy in an isolated tester's arena, returning its stable runtime ID. */
    internal fun devSpawnEnemy(type: Int): Int {
        if (type !in 0 until Bestiary.size || playerCount != 1 || duel.on || !players.alive(0) ||
            phase != Phase.FIGHT && phase != Phase.CLEAR) return -1
        val def = Bestiary.of(type)
        if (def.boss && (0 until enemies.count).any { enemies.hp[it] > 0f && Bestiary.of(enemies.type[it]).boss }) return -1
        val x = if (players.x[0] < ARENA_W / 2f) ARENA_W - 150f else 150f
        val y = if (def.boss) -def.radius - 8f else if (players.y[0] < ARENA_H / 2f) ARENA_H - 120f else 120f
        val i = spawnEnemy(type, x, y)
        if (i < 0) return -1
        if (def.boss) {
            if (type == Bestiary.CORE) core.begin()
            findBoss()
            events.add(Events.BOSS_IN, type, x, 0f)
        }
        return enemies.id[i]
    }

    /** An enemy shot leaving [x], [y] at [angle], fired by an enemy of type [source]. */
    internal fun spawnHostile(x: Float, y: Float, angle: Float, speed: Float, source: Int = -1) {
        val s = speed * (if(source>=0 && source<Bestiary.size && Bestiary.of(source).boss) hostileSpeedScale().coerceAtMost(1.75f) else hostileSpeedScale())
        val id = nextId++
        val vx = cos(angle) * s
        val vy = sin(angle) * s
        val i = hostile.add(id, x, y, vx, vy, HOSTILE_TICKS, 1f, Balance.HOSTILE_RADIUS, 0, -1)
        if (i < 0) return
        hostile.source[i] = source
        roleAi.onShot()
        // Shots fly straight, so other phones only need to hear about them once. The tick rides in angle.
        events.add(Events.HOSTILE_SPAWN, id, x, y, vx, vy, tick.toFloat())
    }

    /**
     * A shot from player [p]'s phone hit the enemy whose id ends in [id16].
     * The phone already saw it land; this applies it.
     */
    fun remoteHit(p: Int, id16: Int, ux: Float, uy: Float) {
        if(xpFor(p) != null || players.evolution[p].drones || players.evolution[p].melee) return
        if (phase != Phase.FIGHT && phase != Phase.CLEAR) return
        val e = enemies
        for (j in 0 until e.count) {
            if (e.id[j] and 0xFFFF != id16 || e.hp[j] <= 0f) continue
            if(encounters.field.contact(players.x[p],players.y[p],e.x[j],e.y[j],0f)>=0)return
            damageEnemy(j, players.damage(p), ux, uy, p,projectile=true)
            return
        }
    }

    /** Player [p]'s phone saw them touch the coin whose id ends in [id16]. */
    fun remotePickup(p: Int, id16: Int) {
        if (!players.alive(p)) return
        val c = coins
        for (i in 0 until c.count) {
            if (c.id[i] and 0xFFFF != id16 || c.value[i] <= 0) continue
            credit(p, c.value[i])
            events.add(Events.COIN, p, c.x[i], c.y[i])
            c.value[i] = 0
            return
        }
    }

    /** Player [p]'s phone saw them get hit, by the enemy shot whose id ends in [shot16], or by touch when it is -1. */
    fun remoteHurt(p: Int, shot16: Int) {
        if (phase != Phase.FIGHT && phase != Phase.CLEAR) return
        if(shot16==EncounterField.REMOTE_LASER_CONTACT){
            val field=encounters.field
            val x=players.x[p];val y=players.y[p]
            if(players.alive(p) && players.invuln[p]==0 && field.harmful && field.contact(x,y,x,y,Balance.PLAYER_RADIUS+10f)>=0)
                hurtPlayer(p,Cause.shot(Bestiary.GYRE),1,allowRam=false,fixedDamage=true)
            return
        }
        var cause = Cause.NONE
        if (shot16 >= 0) {
            // Drone pilots' hostile-shot collisions are decided by the same host as the wing.
            if(players.evolution[p].melee || players.evolution[p].drones || teamCounterShots() || teamCanDeflect() || droneWing.interceptedRecently(shot16,tick)) return
            val h = hostile
            for (i in 0 until h.count) {
                if (h.id[i] and 0xFFFF != shot16 || h.life[i] <= 0) continue
                h.life[i] = 0
                events.add(Events.HOSTILE_GONE, h.id[i])
                cause = Cause.shot(h.source[i])
                break
            }
        }
        if(shot16<=-2){
            val id=-shot16-2
            for(j in 0 until enemies.count)if(enemies.id[j] and 0xFFFF==id && enemies.hp[j]>0f){cause=Cause.touch(enemies.type[j]);break}
        }
        // Their phone saw the hit, the host may already have lost the shot or the body: blame what is nearest.
        if (cause == Cause.NONE) { val near=nearestEnemyType(players.x[p], players.y[p]); cause=if(shot16<0) Cause.touch(near) else Cause.shot(near) }
        if (players.alive(p) && players.invuln[p] == 0) hurtPlayer(p, cause, allowRam = shot16 < 0)
    }

    private val stageDurationTicks get()=if(difficulty==Difficulty.EASY && stage<=B.Global.Spawning.easyOpeningStages)
        B.Global.Spawning.easyOpeningSeconds*TICK_HZ else STAGE_TICKS
    fun stageProgress() = min(stageTicks / stageDurationTicks.toFloat(), 1f)

    /** Stages finished so far: the one in the shop counts, the one being fought does not. */
    val stagesCleared get() = if (phase == Phase.SHOP) stage else stage - 1

    /** Player [p]'s score as the run stands. */
    fun score(p: Int) = Scoring.total(
        difficulty, tick / TICK_HZ, stagesCleared, bossesDown, players.points[p], players.bought(p), players.revived[p],
    )

    /** Type of the enemy closest to a point, or -1 with none about. */
    private fun nearestEnemyType(x: Float, y: Float): Int {
        val e = enemies
        var best = -1
        var bestD = Float.MAX_VALUE
        for (j in 0 until e.count) {
            if (e.hp[j] <= 0f) continue
            val dx = e.x[j] - x
            val dy = e.y[j] - y
            val d = dx * dx + dy * dy
            if (d < bestD) {
                bestD = d
                best = e.type[j]
            }
        }
        return best
    }

    fun enemySpeedScale(): Float {
        val byStage = min(Balance.ENEMY_SPEED_START + Balance.ENEMY_SPEED_PER_STAGE * (stage - 1), Balance.ENEMY_SPEED_MAX)
        return difficulty.speed * byStage * (1f + Balance.ENEMY_SPEED_IN_STAGE * stageProgress())
    }

    fun enemyHpScale() = B.Global.Campaign.enemyHealthMultiplier * difficulty.toughness *
        (1f + Balance.ENEMY_HP_PER_STAGE * max(0, stage - Balance.ENEMY_HP_FROM_STAGE + 1)) * (1f + B.Global.Campaign.enemyHullPerLateStage * max(0,stage-B.Global.Campaign.lateHullStart)) *
        (1f + Balance.HP_PER_PLAYER * (presentCount() - 1)) * CampaignScaling.enemyHullFactor(stage) * CampaignScaling.enemyPressure(stage,difficulty) *
        CampaignScaling.largeTeamHull(stage,difficulty,presentCount(),boss=false) *
        (if (players.calibratedArsenal(0)) B.Arsenal.Campaign.enemyHull else 1f)

    fun bossHpScale(): Float {
        val round = (stage / Bestiary.BOSS_EVERY - 1).coerceAtLeast(0) / Bestiary.bossOrder.size
        return B.Global.Campaign.enemyHealthMultiplier * difficulty.bossToughness * (if(stage==Bestiary.BOSS_EVERY && (difficulty==Difficulty.EASY || difficulty==Difficulty.NORMAL)) B.Global.Campaign.introBossEasyNormal else if(stage==Bestiary.BOSS_EVERY) B.Global.Campaign.introBossHardImpossible else 1f) *
            (1f + Balance.BOSS_HP_PER_PLAYER * (presentCount() - 1)) *
            (if(stage==CoreRules.STAGE) CoreRules.FINAL_ROUND_SCALE else 1f + Balance.BOSS_HP_PER_ROUND * round) * (1f + B.Global.Campaign.bossHullPerLateStage * max(0,stage-B.Global.Campaign.lateHullStart)) * CampaignScaling.bossHullFactor(stage) * CampaignScaling.lateBossHealth(stage, difficulty) *
            CampaignScaling.largeTeamHull(stage,difficulty,presentCount(),boss=true) *
            (if (players.calibratedArsenal(0)) B.Arsenal.Campaign.bossHull else 1f)
    }

    internal fun soloBossHull(type: Int): Float {
        if (playerCount != 1 || duel.on || practice) return 1f
        val tuning = B.Global.Campaign.SoloBossHull
        val identity = when (type) {
            Bestiary.HEXARCH -> tuning.hexarch
            Bestiary.LANCER -> tuning.lancer
            Bestiary.APIARY -> tuning.apiary
            Bestiary.GYRE -> tuning.gyre
            Bestiary.RAMPART -> tuning.rampart
            Bestiary.PENDULUM -> tuning.pendulum
            Bestiary.LATTICE -> tuning.lattice
            Bestiary.SOWER -> tuning.sower
            Bestiary.CORE -> tuning.core
            else -> return 1f
        }
        val pressure = when (difficulty) {
            Difficulty.EASY -> tuning.easy
            Difficulty.NORMAL -> tuning.normal
            Difficulty.HARD -> tuning.hard
            Difficulty.IMPOSSIBLE -> tuning.impossible
        }
        // Later campaign shops provide stronger expected builds. Keep this independent of an
        // individual player's gear so upgrades always improve their time to kill.
        val expectedPower = ((stage - tuning.lateStart).toFloat() /
            (tuning.lateEnd - tuning.lateStart).coerceAtLeast(1)).coerceIn(0f, 1f)
        return 1f + (identity + expectedPower * tuning.lateIncrease) * pressure
    }

    /** Enemies attack more often as stages go by. */
    fun attackRate() = difficulty.attackRate * min(1f + Balance.ATTACK_RATE_PER_STAGE * (stage - 1), Balance.ATTACK_RATE_MAX)

    fun hostileSpeedScale() = difficulty.shotSpeed * min(1f + Balance.HOSTILE_SPEED_PER_STAGE * (stage - 1), Balance.HOSTILE_SPEED_MAX)

    /** More players bring more enemies. */
    fun crowd() = 1f + Balance.CROWD_PER_PLAYER * (presentCount() - 1)

    fun presentCount(): Int {
        var n = 0
        for (p in 0 until playerCount) if (players.present[p]) n++
        return max(n, 1)
    }

    fun nearestPlayer(x: Float, y: Float, within: Float = Float.MAX_VALUE, visibleOnly:Boolean=false): Int {
        var best = -1
        var bestD2 = within * within
        for (p in 0 until playerCount) {
            if (!players.alive(p) || visibleOnly && players.activeKind(p,dev.david.tessel.core.content.TechniqueKind.STEALTH)) continue
            val dx = players.x[p] - x
            val dy = players.y[p] - y
            val d2 = dx * dx + dy * dy
            if (d2 < bestD2) {
                bestD2 = d2
                best = p
            }
        }
        return best
    }

    private fun coinBaseFor(stage: Int) = CampaignEconomy.pickupBase(stage)

    private fun endFight() {
        cleanupStarted=tick
        phase = Phase.CLEAR
        clearTicks = 0
        events.add(Events.STAGE_CLEAR, stage)
    }

    private fun bringBoss() {
        if(devAllBosses){
            val kinds=Bestiary.bossOrder.toList()+Bestiary.CORE
            for((n,type) in kinds.withIndex()){
                val r=Bestiary.of(type).radius
                val x=(n+1)*ARENA_W/(kinds.size+1f)
                val i=spawnEnemy(type,x,-r-8f)
                if(i>=0){if(type==Bestiary.CORE)core.begin();events.add(Events.BOSS_IN,type,x,0f)}
            }
            findBoss();return
        }
        val type = if (devBoss >= 0) devBoss else Bestiary.campaignBoss(stage)
        val r = Bestiary.of(type).radius
        val twin = devBoss<0 && stage==CampaignScaling.TWIN_STAGE
        val i = spawnEnemy(type, ARENA_W / 2f - if(twin) 235f else 0f, -r - 8f)
        if (i >= 0) {
            boss = i
            if(twin) {
                val other=spawnEnemy(type,ARENA_W/2f+235f,-r-8f)
                enemies.hp[i]*=CampaignScaling.TWIN_HP_SHARE;enemies.maxHp[i]=enemies.hp[i]
                if(other>=0){enemies.hp[other]*=CampaignScaling.TWIN_HP_SHARE;enemies.maxHp[other]=enemies.hp[other];enemies.aux[other]=3.14f}
            }
            if (type == Bestiary.CORE) core.begin()
            events.add(Events.BOSS_IN, type, ARENA_W / 2f, 0f)
        }
    }

    /** Indices of every boss on the field, the Core's borrowed ones too. */
    private val bigs = IntArray(16)
    private var bigCount = 0

    private fun findBoss() {
        boss = -1
        bigCount = 0
        for (i in 0 until enemies.count) {
            if (!Bestiary.of(enemies.type[i]).boss) continue
            if (bigCount < bigs.size) bigs[bigCount++] = i
            if (boss < 0 || enemies.type[i] == Bestiary.CORE) boss = i
        }
    }

    /** The run is won. */
    internal fun win() {
        if (phase == Phase.OVER) return
        victory = true
        phase = Phase.OVER
        events.add(Events.RUN_OVER, 1)
    }

    private fun updatePlayer(p: Int, input: PlayerInput) {
        val pl = players
        val standing = pl.alive(p)
        val startX=pl.x[p];val startY=pl.y[p]
        pl.ramMoveX[p]=0f;pl.ramMoveY[p]=0f
        // Alone, falling ends the run. In a team, a downed player can still crawl toward help.
        if (!standing && playerCount == 1) return
        if (pl.invuln[p] > 0) pl.invuln[p]--
        if (pl.hurt[p] > 0) pl.hurt[p]--
        if (pl.sinceHit[p] < OVERCLOCK_TICKS) pl.sinceHit[p]++
        if (pl.surge[p] > 0) pl.surge[p]--
        val stunned = pl.stun[p] > 0
        if (stunned) pl.stun[p]--

        val travel = pl.moveSpeed(p) * (if (standing) 1f else Balance.DOWNED_SPEED) * TICK_SECONDS * contractSpeed(p)
        val r = Balance.PLAYER_RADIUS
        if (stunned) {
            // Held in place by a strike.
        } else if (input.hasPosition) {
            val dx = input.posX - pl.x[p]
            val dy = input.posY - pl.y[p]
            val d = sqrt(dx * dx + dy * dy)
            val limit = travel * Balance.REMOTE_SLACK
            if (d > limit) {
                pl.x[p] += dx / d * limit
                pl.y[p] += dy / d * limit
            } else {
                pl.x[p] = input.posX
                pl.y[p] = input.posY
            }
        } else {
            var mx = input.moveX
            var my = input.moveY
            val len = sqrt(mx * mx + my * my)
            if (len > 1f) {
                mx /= len
                my /= len
            }
            pl.x[p] += mx * travel
            pl.y[p] += my * travel
        }
        pl.x[p] = pl.x[p].coerceIn(r, ARENA_W - r)
        pl.y[p] = pl.y[p].coerceIn(r, ARENA_H - r)
        if(standing&&!stunned&&pl.evolution[p].melee&&input.moveX*input.moveX+input.moveY*input.moveY>=.04f){
            val dx=pl.x[p]-startX;val dy=pl.y[p]-startY
            // Only voluntary, accepted travel before collision pushes.
            if(dx*dx+dy*dy>=travel*travel*.0225f){pl.ramMoveX[p]=dx;pl.ramMoveY[p]=dy}
        }

        val shotInput=if(!remote[p]&&!stunned&&pl.techniqueActive[p]>0&&pl.technique(p).kind==dev.david.tessel.core.content.TechniqueKind.AUTO_AIM){
            assistedInputs[p].also{it.copyFrom(input);assistAim(p,it,pl.range(p))}
        }else input
        val ax=shotInput.aimX; val ay=shotInput.aimY; val firing=shotInput.fire
        val aimLen = sqrt(ax*ax+ay*ay)
        val aiming = aimLen > 0.0001f
        val ram = RamGeometry.weapon(pl.evolution[p])
        val command = if (ram != null) pl.ramCommand(p) else 0
        val rotates = ram != null && if (ram == RamWeapon.SAW) command == 0 else ram.centered || command == 1
        if (rotates && standing && !stunned && !duel.on && !practice) {
            val rotation = RamGeometry.profile(pl.evolution[p])!!.rotationDegrees
            val speed = if (ram == RamWeapon.SAW) pl.sawSpeed[p] else 1f
            val step = (PI.toFloat() / 180f) * rotation * speed * TICK_SECONDS
            val oldX = pl.aimX[p]
            val oldY = pl.aimY[p]
            val cosStep = cos(step)
            val sinStep = sin(step)
            pl.aimX[p] = oldX*cosStep - oldY*sinStep
            pl.aimY[p] = oldY*cosStep + oldX*sinStep
        } else if (aiming && (ram == null || !ram.centered && command == 0)) {
            pl.aimX[p] = ax / aimLen
            pl.aimY[p] = ay / aimLen
        }
        pl.ramEngaged[p] = standing && !stunned && ram != null && (rotates || !ram.centered && firing && aiming)

        if (!standing) {
            pl.reload[p] = 0f
            return
        }
        pl.reload[p] -= TICK_SECONDS
        if (firing && aiming && !stunned && !pl.evolution[p].melee && !pl.evolution[p].drones) {
            if (pl.reload[p] <= 0f) {
                pl.reload[p] += shoot(p)
            }
        } else if (pl.reload[p] < 0f) {
            pl.reload[p] = 0f
        }
    }

    /** Starts a duel for [count] players: no enemies, everyone alike, shots hurt. */
    fun startDuel(count: Int, seed: Long, setup: DuelSetup) {
        reset(players = count, seed = seed, difficulty = Difficulty.NORMAL)
        duel.on = true
        duel.target = setup.target
        spawning = false
        val pl = players
        val p = setup.power
        for (i in 0 until playerCount) {
            pl.maxHp[i] = setup.hp
            pl.hp[i] = setup.hp
            if (p == 0) continue
            val lv = pl.levels[i]
            lv[Upgrades.FIRE_RATE] = p * 3
            lv[Upgrades.VELOCITY] = p * 2
            lv[Upgrades.RANGE] = p * 2
            lv[Upgrades.SPEED] = p * 2
            lv[Upgrades.CALIBER] = p * 2
            lv[Upgrades.MULTISHOT] = p
        }
        layoutDuel()
    }

    /** Everyone on a ring facing the middle. */
    private fun layoutDuel() {
        val pl = players
        val n = max(1, presentCount())
        var k = 0
        for (i in 0 until playerCount) {
            if (!pl.present[i]) continue
            pl.x[i] = DuelSpawn.x(k, n)
            pl.y[i] = DuelSpawn.y(k, n)
            pl.prevX[i] = pl.x[i]
            pl.prevY[i] = pl.y[i]
            pl.aimX[i] = DuelSpawn.aimX(k, n)
            pl.aimY[i] = DuelSpawn.aimY(k, n)
            k++
        }
    }

    /** A shot that reaches another standing player takes a health pip off them. True when it was used up. */
    private fun duelHit(i: Int): Boolean {
        if (duel.pause > 0) return false
        val b = bullets
        val owner = b.owner[i]
        if (owner !in 0 until playerCount) return false
        val pl = players
        for (q in 0 until playerCount) {
            if (q == owner || !pl.present[q] || !pl.alive(q) || pl.invuln[q] > 0) continue
            val reach = b.radius[i] + Balance.PLAYER_RADIUS * 0.85f
            val dx = b.x[i] - pl.x[q]
            val dy = b.y[i] - pl.y[q]
            if (dx * dx + dy * dy >= reach * reach) continue
            pl.hp[q]--
            pl.taken[q]++
            pl.invuln[q] = DUEL_INVULN_TICKS
            pl.hurt[q] = HURT_TICKS
            pl.dealt[owner] += 1f
            events.add(Events.PLAYER_HIT, q, pl.x[q], pl.y[q])
            if (pl.hp[q] <= 0) {
                pl.hp[q] = 0
                pl.downs[q]++
                pl.kills[owner]++
                events.add(Events.PLAYER_DOWN, q, pl.x[q], pl.y[q])
            }
            return true
        }
        return false
    }

    /** Ends a round when one player is left, starts the next after a short pause, ends the match at the target. */
    private fun duelStep() {
        val d = duel
        val pl = players
        if (d.pause > 0) {
            if (--d.pause > 0) return
            if (d.champion >= 0) {
                phase = Phase.OVER
                events.add(Events.RUN_OVER, 0)
            } else {
                newRound()
            }
            return
        }
        var alive = 0
        var last = -1
        for (p in 0 until playerCount) if (pl.present[p] && pl.alive(p)) {
            alive++
            last = p
        }
        val here = presentCount()
        if (here < 2) {
            // Everyone else left: the one still here takes it.
            d.champion = firstStanding()
            d.roundWinner = d.champion
            d.pause = DUEL_PAUSE_TICKS
            return
        }
        if (alive > 1) return
        d.roundWinner = if (alive == 1) last else -1
        if (alive == 1) {
            d.wins[last]++
            if (d.wins[last] >= d.target) d.champion = last
        }
        d.pause = DUEL_PAUSE_TICKS
    }

    private fun firstStanding(): Int {
        for (p in 0 until playerCount) if (players.present[p]) return p
        return -1
    }

    private fun newRound() {
        val pl = players
        duel.round++
        duel.roundWinner = -1
        bullets.clear()
        droneWing.clear()
        for (p in 0 until playerCount) {
            if (!pl.present[p]) continue
            pl.hp[p] = pl.maxHp[p]
            pl.invuln[p] = DUEL_INVULN_TICKS
            pl.hurt[p] = 0
            pl.reload[p] = 0f
            pl.killedBy[p] = Cause.NONE
        }
        layoutDuel()
    }

    /** Players on this phone give way to anyone standing too close. Joined phones do the same for themselves. */
    private fun bumpPlayers() {
        if (playerCount < 2) return
        val pl = players
        val r = Balance.PLAYER_RADIUS
        for (p in 0 until playerCount) {
            if (remote[p] || !pl.present[p] || !pl.alive(p)) continue
            for (q in 0 until playerCount) {
                if (q == p || !pl.present[q] || !pl.alive(q)) continue
                if (!bump.from(pl.x[p], pl.y[p], pl.x[q], pl.y[q])) continue
                pl.x[p] = (pl.x[p] + bump.dx).coerceIn(r, ARENA_W - r)
                pl.y[p] = (pl.y[p] + bump.dy).coerceIn(r, ARENA_H - r)
            }
        }
    }

    private fun shoot(p: Int): Float {
        val pl = players
        val speed = pl.bulletSpeed(p)
        val life = (pl.range(p) / speed * TICK_HZ).toInt()
        // XP campaigns resolve every projectile on the host, including its remaining penetration.
        val xpProjectile = xpFor(p) != null && !duel.on
        val damage = if (remote[p] && !xpProjectile) 0f else pl.damage(p)
        val radius = pl.bulletRadius(p)
        val pierce = pl.pierce(p)
        val frame = pl.evolution[p]
        val mounts=dev.david.tessel.core.content.TankWeaponGeometry.projectileMounts(frame,pl.volley(p),radius)
        val ax=pl.aimX[p];val ay=pl.aimY[p]
        val r=Balance.PLAYER_RADIUS
        val barrel = if(pl.expansionProfiles[p].cycling(frame) && mounts.size>1) nextBarrel[p]%mounts.size else -1
        val cycle = barrel >= 0
        for(k in mounts.indices){
            if (cycle && k != barrel) continue
            val m=mounts[k]
            val ox=pl.x[p]+m.muzzleX(ax,ay)*r;val oy=pl.y[p]+m.muzzleY(ax,ay)*r
            val i=bullets.add(nextId++,ox,oy,m.directionX(ax,ay)*speed,m.directionY(ax,ay)*speed,life,damage,radius,pierce,p)
            if (i >= 0 && xpProjectile && pierce > 0) bullets.penetration[i] = penetrationBudget(damage, pierce)
            if(i>=0&&!duel.on&&pl.counterShots(p))bullets.counterPower[i]=pl.damage(p)
        }
        pl.fired[p] += if (cycle) 1 else mounts.size
        if (cycle) nextBarrel[p] = (barrel + 1) % mounts.size
        events.add(Events.SHOT, p, pl.x[p], pl.y[p], pl.aimX[p], pl.aimY[p], ref = barrel + 1)
        return 1f / (pl.fireRate(p) * if (cycle) mounts.size else 1)
    }

    /** Pushes overlapping enemies apart, the lighter one moving more. The boss shoulders everyone aside. */
    private fun separateEnemies() {
        val e = enemies
        for (i in 0 until e.count) {
            val di = Bestiary.of(e.type[i])
            if (di.boss) continue
            forEnemiesNear(e.x[i], e.y[i], di.radius + Bestiary.maxRegularRadius) { j ->
                if (j > i) {
                    val dj = Bestiary.of(e.type[j])
                    var dx = e.x[j] - e.x[i]
                    var dy = e.y[j] - e.y[i]
                    val reach = di.radius + dj.radius
                    val d2 = dx * dx + dy * dy
                    if (d2 < reach * reach) {
                        var d = sqrt(d2)
                        if (d < 0.001f) {
                            dx = 1f
                            dy = 0f
                            d = 1f
                        }
                        val push = (reach - d) * SEPARATION / d
                        val share = dj.mass / (di.mass + dj.mass)
                        e.x[i] -= dx * push * share
                        e.y[i] -= dy * push * share
                        e.x[j] += dx * push * (1f - share)
                        e.y[j] += dy * push * (1f - share)
                    }
                }
            }
        }
        for (k in 0 until bigCount) {
            val b = bigs[k]
            if (core.docked(b) || (e.type[b]==Bestiary.CORE && core.hazards.hidden>0)) continue
            val br = Bestiary.of(e.type[b]).radius
            forEnemiesNear(e.x[b], e.y[b], br + Bestiary.maxRegularRadius) { j ->
                val reach = br + Bestiary.of(e.type[j]).radius
                val dx = e.x[j] - e.x[b]
                val dy = e.y[j] - e.y[b]
                val d2 = dx * dx + dy * dy
                if (d2 < reach * reach && d2 > 0.0001f) {
                    val d = sqrt(d2)
                    e.x[j] = e.x[b] + dx / d * reach
                    e.y[j] = e.y[b] + dy / d * reach
                }
            }
        }
    }

    private fun moveBullets() {
        val b = bullets
        for (i in 0 until b.count) {
            b.life[i] -= 1
            if (b.life[i] <= 0) continue
            val stepX = b.vx[i] * TICK_SECONDS
            val stepY = b.vy[i] * TICK_SECONDS
            val parts = max(1, ceil(sqrt(stepX * stepX + stepY * stepY) / SUBSTEP).toInt())
            val sx = stepX / parts
            val sy = stepY / parts
            for (s in 0 until parts) {
                if(encounters.field.contact(b.x[i],b.y[i],b.x[i]+sx,b.y[i]+sy,b.radius[i])>=0){
                    b.life[i]=0; break
                }
                b.x[i] += sx
                b.y[i] += sy
                if (b.x[i] < -BULLET_MARGIN || b.x[i] > ARENA_W + BULLET_MARGIN ||
                    b.y[i] < -BULLET_MARGIN || b.y[i] > ARENA_H + BULLET_MARGIN
                ) {
                    b.life[i] = 0
                    break
                }
                if (duel.on && duelHit(i)) {
                    b.life[i] = 0
                    break
                }
                val j = enemyTouching(b.x[i], b.y[i], b.radius[i], i)
                if (j < 0) continue
                b.recordHit(i,enemies.id[j])
                val hp = enemies.hp[j]
                val dealt = if (b.damage[i] > 0f) hitEnemy(j, i) else 0f
                if(enemies.signal[j]==EncounterDirector.RUSH || enemies.signal[j]==EncounterDirector.MIRROR){b.life[i]=0;break}
                if (xpFor(b.owner[i]) != null && !duel.on) {
                    val remaining = if (enemies.hp[j] <= 0f) {
                        remainingPenetration(b.penetration[i], b.damage[i], hp, dealt)
                    } else 0f
                    if (remaining <= 0f) {
                        b.life[i] = 0
                        break
                    }
                    b.penetration[i] = remaining
                    b.damage[i] = min(b.damage[i], remaining)
                } else if (b.pierce[i] > 0) {
                    b.pierce[i]--
                } else {
                    b.life[i] = 0
                    break
                }
            }
        }
    }

    private fun hitEnemy(j: Int, bullet: Int): Float {
        val b = bullets
        roleAi.onProjectileHit(j, b.id[bullet])
        val speed = sqrt(b.vx[bullet] * b.vx[bullet] + b.vy[bullet] * b.vy[bullet])
        return damageEnemy(j,b.damage[bullet],b.vx[bullet]/speed,b.vy[bullet]/speed,b.owner[bullet],projectile=true)
    }

    internal fun canDamageEnemy(j:Int):Boolean {
        val e=enemies
        val def=Bestiary.of(e.type[j])
        // A boss cannot be hurt while it walks in, or while the Gyre takes its place, until it starts attacking.
        if (def.boss && (e.mode[j] == 0 || (e.type[j] == Bestiary.GYRE && e.mode[j] == 1 && e.elite[j] != Elite.TETHERED))) return false
        // The Core cannot be hurt while it changes form, and the bosses in its bubbles are out of reach.
        if (e.type[j] == Bestiary.CORE && e.mode[j] == 2) return false
        if (core.docked(j)) return false
        if(e.signal[j]==EncounterDirector.RUSH || e.signal[j]==EncounterDirector.MIRROR) return false
        if(e.type[j]==Bestiary.APIARY && e.signal[j]==EncounterDirector.BROOD && encounters.guards(j)>0) return false
        if(e.signal[j]==0 && e.type[j]==Bestiary.RAMPART && RampartCast.beat(e.phaseTicks[j],e.battlePhase[j]) in 1..RampartCast.WARNING)return false
        return true
    }

    internal fun damageEnemy(j: Int, damage: Float, ux: Float, uy: Float, owner: Int,
                             projectile:Boolean=false,drone:Boolean=false,applyKnockback:Boolean=true, damageKind:String?=null): Float {
        val e = enemies
        val def = Bestiary.of(e.type[j])
        if(!canDamageEnemy(j)){
            if(projectile && (e.signal[j]==EncounterDirector.RUSH && e.battlePhase[j]==1 || e.signal[j]==EncounterDirector.MIRROR) && tick>=e.reflectAt[j]){
                val angle=atan2(-uy,-ux)
                val r=def.radius+Balance.HOSTILE_RADIUS
                spawnHostile(e.x[j]+cos(angle)*r,e.y[j]+sin(angle)*r,angle,200f,e.type[j])
                e.reflectAt[j]=tick+B.Enemies.Encounters.reflectionInterval
            }
            return 0f
        }
        val shielded = e.signal[j]==0 && e.type[j] == Bestiary.APIARY && brains.escorts > 0
        val armored = e.elite[j] == Elite.ARMORED
        val chance=if((projectile||drone)&&owner in 0 until playerCount)players.criticalChance(owner) else 0f
        val crit=if(chance>0f&&critRng.nextFloat()<chance)players.criticalMultiplier(owner) else 1f
        val contractDamage = contractDamage(owner)
        val raw = damage * contractDamage * crit * (if (shielded) SHIELDED_DAMAGE else 1f) * (if (armored) Elite.ARMOR else 1f)
        val incoming=if(e.type[j]==Bestiary.CORE) core.hazards.absorb(raw) else if(e.signal[j]==EncounterDirector.PLATES) encounters.absorbPlate(j,raw) else raw
        val dealt=if(def.boss) bossPhaseDamage(j,incoming) else incoming
        if(dealt<=0f)return 0f
        // Overkill does not count: a huge shot into a nearly dead enemy dealt what it had left.
        if (owner in 0 until playerCount) {
            val credited = min(dealt, max(e.hp[j], 0f))
            players.dealt[owner] += credited
            combatTelemetry?.record(CombatTelemetryEvent.DAMAGE_OUT, owner, e.type[j], credited, crit > 1f,
                damageKind ?: if (drone) "drone" else if (projectile) "projectile" else "contact")
        }
        e.hp[j] -= dealt
        e.flash[j] = FLASH_TICKS
        // Heavy cannon shells do damage and pierce without shoving targets.
        // Leave the player's defensive hit-shove and all other weapons intact.
        if(applyKnockback&&(!projectile||owner !in 0 until playerCount||!players.evolution[owner].heavyCannon)){
            e.kx[j] += ux * Balance.KNOCKBACK / def.mass
            e.ky[j] += uy * Balance.KNOCKBACK / def.mass
        }
        val localCritical = crit > 1f && playerCount == 1
        if(e.hp[j]>0f || localCritical || owner in 0 until playerCount &&
            (players.finishes[owner][5]>=0 || players.evolution[owner].melee)) {
            val cue = (if(localCritical)1f else 0f) + (if(projectile)0f else Events.CONTACT_HIT_CUE)
            events.add(Events.ENEMY_HIT,e.type[j],e.x[j],e.y[j],ux,uy,angle=cue,ref=owner+1)
        }
        if (e.hp[j] <= 0f && !(e.type[j] == Bestiary.CORE && core.intercept(j))) kill(j, owner, ux, uy)
        return dealt
    }

    /** Limit burst at each boundary. A fresh phase can lose HP immediately, but it gets an opening attack. */
    private fun bossPhaseDamage(i:Int, incoming:Float):Float {
        val e=enemies
        val phase=e.battlePhase[i]
        val coreBoss=e.type[i]==Bestiary.CORE
        val share=when(phase){
            1 -> if(coreBoss) .5f else B.Enemies.Phases.upperHealthShare
            2 -> if(coreBoss) 0f else B.Enemies.Phases.lowerHealthShare
            else -> 0f
        }
        val floor=e.maxHp[i]*share
        val open=e.phaseTicks[i]>=B.Enemies.Phases.actionTicks
        val available=(e.hp[i]-if(open)floor else maxOf(floor,1f)).coerceAtLeast(0f)
        if(open && incoming>=available && phase<3 && incoming>0f) {
            e.battlePhase[i]++
            e.phaseTicks[i]=0
        }
        return minOf(incoming,available)
    }

    private fun kill(j: Int, owner: Int, ux: Float, uy: Float) {
        val e = enemies
        val def = Bestiary.of(e.type[j])
        events.add(Events.ENEMY_KILLED, e.type[j], e.x[j], e.y[j], ux, uy, e.angle[j], e.id[j],owner)
        players.kills[owner]++
        onDefeat?.invoke(e.type[j],stage)
        val elite = Elite.isElite(e.elite[j])
        if (xpFor(owner) != null) {
            if (!def.boss) shareCombatXp((10_000L + 2_500L * stage) * if (elite) 2 else 1)
            else if (isBossStage() && e.elite[j] != Elite.TETHERED && (0 until e.count).none {
                it != j && e.hp[it] > 0f && Bestiary.of(e.type[it]).boss && e.elite[it] != Elite.TETHERED
            }) shareCombatXp(1000L * (100 + 18 * stage), boss = true)
        }
        players.points[owner] += Scoring.kill(e.type[j]) * (if (elite) 3 else 1)
        if (elite && rng.nextFloat() < Elite.SURGE_CHANCE) players.surge[owner] = Elite.SURGE_SECONDS * TICK_HZ
        val broodBonus=if(e.type[j]==Bestiary.DRONE && e.pattern[j]!=0) 2 else 0
        val drops = broodBonus + (if (def.coinChance >= 1f || rng.nextFloat() < def.coinChance) def.coins else 0) * (if (elite) 2 else 1)
        val fling = if (def.boss) 260f else 150f
        repeat(drops) {
            val a = rng.range(0f, TWO_PI)
            val s = rng.range(60f, fling)
            coins.add(nextId++, e.x[j], e.y[j], cos(a) * s, sin(a) * s, coinValueFor(owner, def.boss))
        }
        brains.died(j)
        if (def.boss) {
            bossesDown++
            events.add(Events.BOSS_DOWN, e.type[j], e.x[j], e.y[j])
            if (e.type[j] == Bestiary.CORE || e.elite[j] == Elite.TETHERED) {
                core.died(j)
            }
            if ((devAllBosses||e.type[j]!=Bestiary.CORE&&e.elite[j]!=Elite.TETHERED) && phase == Phase.FIGHT && (0 until e.count).none { it!=j && e.hp[it]>0f && Bestiary.of(e.type[it]).boss }) {
                // All remaining ordinary enemies must still be defeated.
                endFight()
            }
        }
    }

    /** Wealth adds a fraction; the fraction becomes an extra coin that often. */
    private fun coinValueFor(p: Int, boss: Boolean): Int {
        val scale = if (players.calibratedArsenal(p)) {
            if (boss) B.Arsenal.Campaign.bossCoinPickup else B.Arsenal.Campaign.coinPickup
        } else 1f
        val exact = coinBase * (1f + players.wealth(p)) * difficulty.coinValue * scale
        val whole = exact.toInt()
        return if (rng.nextFloat() < exact - whole) whole + 1 else whole
    }

    private fun moveHostile() {
        val h = hostile
        val pl = players
        val counter=teamCounterShots()
        val hostDecidesHits=counter || teamCanDeflect()
        val b=bullets
        var padding=0f
        var hasCounter=false
        if(counter){
            counterGrid.clear()
            for(j in 0 until b.count)if(b.life[j]>0&&b.counterPower[j]>0f){
                counterGrid.insert(j,b.prevX[j],b.prevY[j])
                val travel=sqrt((b.x[j]-b.prevX[j])*(b.x[j]-b.prevX[j])+(b.y[j]-b.prevY[j])*(b.y[j]-b.prevY[j]))
                padding=max(padding,travel+b.radius[j]);hasCounter=true
            }
        }
        for (i in 0 until h.count) {
            h.life[i] -= 1
            if (h.life[i] <= 0) continue
            if(encounters.field.contact(h.x[i],h.y[i],h.x[i]+h.vx[i]*TICK_SECONDS,h.y[i]+h.vy[i]*TICK_SECONDS,h.radius[i])>=0){
                h.life[i]=0;events.add(Events.HOSTILE_GONE,h.id[i]);continue
            }
            h.x[i] += h.vx[i] * TICK_SECONDS
            h.y[i] += h.vy[i] * TICK_SECONDS
            if (h.x[i] < -BULLET_MARGIN || h.x[i] > ARENA_W + BULLET_MARGIN ||
                h.y[i] < -BULLET_MARGIN || h.y[i] > ARENA_H + BULLET_MARGIN
            ) {
                h.life[i] = 0
                continue
            }
            // Compare first contacts so a drone behind a tank cannot block a shot that
            // already hit that tank. Ordinary remote pilots keep their existing local hit reports.
            var player=-1;var first=Float.POSITIVE_INFINITY
            var collarHit = false
            val ax=h.prevX[i];val ay=h.prevY[i];val bx=h.x[i];val by=h.y[i]
            for(p in 0 until playerCount){
                val frame = pl.evolution[p]
                val catches = !duel.on && RamGeometry.catchesIncoming(frame)
                if(!pl.alive(p)||pl.invuln[p]>0 ||
                    remote[p] && !frame.drones && !frame.melee && !hostDecidesHits)continue
                val reach=h.radius[i]+Balance.PLAYER_RADIUS*GRAZE
                val hull=contactTime(ax,ay,bx,by,pl.prevX[p],pl.prevY[p],pl.x[p],pl.y[p],reach)
                val collar=if(catches){
                    val size=pl.ramRadius(p)
                    RamGeometry.incoming(RamGeometry.weapon(frame)!!,RamGeometry.outer(frame,size),size,pl.aimX[p],pl.aimY[p],
                        ax-pl.prevX[p],ay-pl.prevY[p],bx-pl.x[p],by-pl.y[p],h.radius[i])
                }else Float.POSITIVE_INFINITY
                val t=min(hull,collar)
                if(t<first){first=t;player=p;collarHit=collar<hull}
            }
            // The strongest eligible friendly shot can destroy one hostile
            // projectile, without consuming its normal enemy-hit damage.
            // Compare swept first contact against the tank before interception.
            if(hasCounter){
                val margin=padding+h.radius[i]
                val x0=counterGrid.col(min(ax,bx)-margin);val x1=counterGrid.col(max(ax,bx)+margin)
                val y0=counterGrid.row(min(ay,by)-margin);val y1=counterGrid.row(max(ay,by)+margin)
                var best=-1;var at=first
                for(gy in y0..y1)for(gx in x0..x1){
                    var j=counterGrid.head[gy*counterGrid.cols+gx]
                    while(j>=0){
                        if(b.life[j]>0&&b.counterPower[j]>h.damage[i]){
                            val t=contactTime(ax,ay,bx,by,b.prevX[j],b.prevY[j],b.x[j],b.y[j],h.radius[i]+b.radius[j])
                            if(t<at){at=t;best=j}
                        }
                        j=counterGrid.next[j]
                    }
                }
                if(best>=0){
                    b.counterPower[best]=0f
                    h.life[i]=0
                    droneWing.markIntercepted(h.id[i],tick)
                    events.add(Events.HOSTILE_GONE,h.id[i])
                    continue
                }
            }
            val drone=droneWing.interceptSwept(ax,ay,bx,by,h.radius[i],first)
            if(drone>=0){
                droneWing.markIntercepted(h.id[i],tick)
                h.life[i]=0
                events.add(Events.HOSTILE_GONE,h.id[i])
                events.add(Events.DRONE_BLOCK,drone/DroneWing.LIMIT,droneWing.x[drone],droneWing.y[drone])
                continue
            }
            if(player>=0){
                h.life[i]=0
                events.add(Events.HOSTILE_GONE,h.id[i])
                if(!duel.on && pl.counterShots(player) && pl.evolution[player].drones && pl.defenseCooldown[player]==0){
                    pl.defenseCooldown[player]=B.Tanks.Perks.pointDefenseSeconds*TICK_HZ
                    droneWing.markIntercepted(h.id[i],tick)
                    events.add(Events.DRONE_BLOCK,player,h.x[i],h.y[i])
                } else {
                    val before = pl.taken[player]
                    if (collarHit) hurtPlayer(player,Cause.shot(h.source[i]),allowRam=false,
                        hitX=ax+(bx-ax)*first,hitY=ay+(by-ay)*first)
                    else hurtPlayer(player,Cause.shot(h.source[i]),allowRam=false)
                    if (pl.taken[player] > before) roleAi.onShotHit()
                }
            }
        }
    }

    private fun ramAttacks() {
        if (practice || duel.on) return
        val pl = players
        for (p in 0 until playerCount) {
            if (!pl.alive(p) || !pl.ramEngaged[p]) continue
            val frame = pl.evolution[p]
            val weapon = RamGeometry.weapon(frame) ?: continue
            val profile = RamGeometry.profile(frame)!!
            val size = pl.ramRadius(p)
            val outer = RamGeometry.outer(frame,size)
            val x = pl.x[p]
            val y = pl.y[p]
            val reach = hypot(x-pl.prevX[p],y-pl.prevY[p]) + outer + Bestiary.maxRegularRadius + GRID_CELL
            if (tick >= pl.ramBudgetUntil[p]) {
                pl.ramBudgetUntil[p] = tick + profile.contactTicks
                pl.ramBudget[p] = profile.targets
            }
            val spinning = weapon == RamWeapon.SAW
            val stalled = B.Tanks.Ram.sawStalledImpact
            val damage = pl.ramStrikeDamage(p) * (if (spinning) stalled+(1f-stalled)*pl.sawSpeed[p] else 1f)
            val kick = pl.ramKnockback(p)
            var load = 0f
            forEnemiesNear(x,y,reach) { target ->
                load += ramContact(p,target,weapon,outer,size,damage,kick)
            }
            for (k in 0 until bigCount) load += ramContact(p,bigs[k],weapon,outer,size,damage,kick)
            if (spinning) {
                val goal = (1f-load/B.Tanks.Ram.sawStallMass).coerceIn(0f,1f)
                val speed = pl.sawSpeed[p]
                pl.sawSpeed[p] = if (goal < speed) max(goal, speed - 1f/B.Tanks.Ram.sawStallTicks)
                    else min(goal, speed + 1f/B.Tanks.Ram.sawSpinUpTicks)
            }
        }
    }

    private fun ramContact(p:Int,j:Int,weapon:RamWeapon,outer:Float,size:Float,damage:Float,kick:Float):Float {
        val e = enemies
        val pl = players
        if (e.hp[j] <= 0f || !canDamageEnemy(j)) return 0f
        if (e.type[j] == Bestiary.CORE && core.hazards.hidden > 0) return 0f
        val def = Bestiary.of(e.type[j])
        val x = e.x[j]-pl.x[p]
        val y = e.y[j]-pl.y[p]
        val beforeX = e.prevX[j]-pl.prevX[p]
        val beforeY = e.prevY[j]-pl.prevY[p]
        val ax = pl.aimX[p]
        val ay = pl.aimY[p]
        val hit = RamGeometry.hits(weapon,outer,size,ax,ay,x,y,def.radius) ||
            RamGeometry.hits(weapon,outer,size,ax,ay,(x+beforeX)*.5f,(y+beforeY)*.5f,def.radius) ||
            RamGeometry.hits(weapon,outer,size,ax,ay,beforeX,beforeY,def.radius)
        if (!hit || encounters.field.contact(pl.x[p],pl.y[p],e.x[j],e.y[j],0f)>=0) return 0f
        val hitAt = e.ramHitAt[p]
        val load = min(def.mass,B.Tanks.Ram.sawSingleContactLoad)
        if (hitAt[j] > tick || pl.ramBudget[p] <= 0) return load
        hitAt[j] = tick + pl.ramContactTicks(p)
        val length = hypot(x,y).coerceAtLeast(.01f)
        val ux = x/length
        val uy = y/length
        val before = pl.dealt[p]
        val targetType = e.type[j]
        val kind = if (weapon == RamWeapon.SAW) "saw" else "ram"
        damageEnemy(j,damage,ux,uy,p,applyKnockback=false,damageKind=kind)
        if (pl.dealt[p] <= before) return load
        combatTelemetry?.record(CombatTelemetryEvent.RAM_CONTACT, p, targetType, pl.dealt[p] - before,
            weapon == RamWeapon.SAW, kind)
        pl.ramBudget[p]--
        if (e.hp[j] <= 0f || def.boss || e.ramKnockbackAt[j] > tick) return load
        val remaining = (B.Tanks.Ram.maximumKnockback - hypot(e.kx[j],e.ky[j])).coerceAtLeast(0f)
        val impulse = min(kick/def.mass,remaining)
        e.kx[j] += ux*impulse
        e.ky[j] += uy*impulse
        e.ramKnockbackAt[j] = tick+B.Tanks.Ram.knockbackLockoutTicks
        return load
    }

    private fun touchPlayers() {
        val e = enemies
        val pl = players
        val r = Balance.PLAYER_RADIUS
        for (p in 0 until playerCount) {
            if (!pl.alive(p)) continue
            val px = pl.x[p]
            val py = pl.y[p]
            var touched = false
            var touchType = -1
            var touchEnemy = -1
            forEnemiesNear(px, py, r + Bestiary.maxRegularRadius) { j ->
                if (e.hp[j] > 0f && pushOff(j, px, py, r)) {
                    touched = true
                    touchType = e.type[j]
                    touchEnemy = j
                }
            }
            for (k in 0 until bigCount) {
                val b = bigs[k]
                if (e.hp[b] <= 0f || core.docked(b) || (e.type[b]==Bestiary.CORE && core.hazards.hidden>0)) continue
                val reach = r + Bestiary.of(e.type[b]).radius
                val dx = e.x[b] - px
                val dy = e.y[b] - py
                if (dx * dx + dy * dy < reach * reach) {
                    touched = true
                    touchType = e.type[b]
                    touchEnemy = b
                    if(e.signal[b]==EncounterDirector.RUSH)continue
                    // A boss does not budge; the player is pushed out instead.
                    val d = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
                    pl.x[p] = (e.x[b] - dx / d * reach).coerceIn(r, ARENA_W - r)
                    pl.y[p] = (e.y[b] - dy / d * reach).coerceIn(r, ARENA_H - r)
                }
            }
            // Enemies still make way for a remote player, but only their own phone says when it hurts.
            if (touched && pl.invuln[p] == 0 && !remote[p]) {
                val before = pl.taken[p]
                hurtPlayer(p, Cause.touch(touchType))
                if (pl.taken[p] > before) roleAi.onContact(touchEnemy, p)
            }
        }
    }

    /** Moves enemy [j] out of the player at [px], [py]; true if they were touching. */
    private fun pushOff(j: Int, px: Float, py: Float, r: Float): Boolean {
        val e = enemies
        val reach = r + Bestiary.of(e.type[j]).radius
        val dx = e.x[j] - px
        val dy = e.y[j] - py
        val d2 = dx * dx + dy * dy
        if (d2 >= reach * reach) return false
        val d = sqrt(d2)
        if (d > 0.001f) {
            e.x[j] = px + dx / d * reach
            e.y[j] = py + dy / d * reach
        }
        return true
    }

    internal fun hurtPlayer(p: Int, cause: Int, loss: Int = -1, allowRam: Boolean = !Cause.isShot(cause),
        fixedDamage:Boolean=false, hitX:Float=players.x[p], hitY:Float=players.y[p]) {
        val e = enemies
        val pl = players
        val px = pl.x[p]
        val py = pl.y[p]
        pl.sinceHit[p] = 0
        if(!duel.on && pl.selectedMode(p)==dev.david.tessel.core.content.TankMode.BULWARK && pl.defenseCooldown[p]==0){
            pl.defenseCooldown[p]=B.Abilities.Curves.bulwarkSeconds*TICK_HZ
            pl.invuln[p]=INVULN_TICKS
            return
        }
        val protected = allowRam && !Cause.isShot(cause) && Cause.type(cause)>=0 && !duel.on && pl.evolution[p].melee && pl.shieldCooldown[p] == 0
        if(protected) pl.shieldCooldown[p]=pl.shieldTicks(p)
        if (!practice && !invincible) {
            val by = Cause.type(cause)
            val base = when {
                by !in 0 until Bestiary.size -> 1
                devDamage[by] != 1 -> devDamage[by]
                Cause.isShot(cause) -> Bestiary.of(by).projectileDamage
                else -> Bestiary.of(by).contactDamage
            }
            val late=CampaignScaling.damage(stage,difficulty,by in 0 until Bestiary.size && Bestiary.of(by).boss)
            val ordinaryDamage = if(loss>0) loss else (base+late-if(Cause.isShot(cause)) pl.evolution[p].projectileArmor else 0).coerceAtLeast(1)
            val incoming = if (duel.on || fixedDamage) ordinaryDamage else CampaignScaling.incomingHit(stage,difficulty,pl.maxHp[p],ordinaryDamage)
            val resistance = if (duel.on || fixedDamage) 0f else pl.damageResistance(p)
            val reduced = (incoming * (1f - resistance)).roundToInt().coerceAtLeast(1)
            val adjustment = if (!fixedDamage) stageContracts[p]?.damageShift ?: 0 else 0
            val adjusted = (reduced + adjustment).coerceAtLeast(1)
            val amount = if (protected) (adjusted + 1) / 2 else adjusted
            if(by in 0 until Bestiary.size && !duel.on) when(Bestiary.of(by).status) {
                StatusEffect.BURN, StatusEffect.POISON -> if(pl.poisonTicks[p]==0) {pl.poisonTicks[p]=(if(Bestiary.of(by).status==StatusEffect.BURN)B.Enemies.Status.burnSeconds else B.Enemies.Status.poisonSeconds)*TICK_HZ;pl.poisonSource[p]=by}
                StatusEffect.FREEZE -> pl.stun[p]=max(pl.stun[p], (TICK_HZ*B.Enemies.Status.freezeSeconds).toInt())
                else -> Unit
            }
            val before = pl.hp[p]
            if (pl.hp[p] - amount <= 0 && pl.has(p, Perks.SECOND_WIND) && !pl.windUsed[p]) {
                // A hit that would down the player leaves them on one health, once a stage.
                pl.hp[p] = 1
                pl.windUsed[p] = true
            } else {
                pl.hp[p] -= amount
            }
            combatTelemetry?.record(CombatTelemetryEvent.DAMAGE_IN, p, cause,
                (before - pl.hp[p].coerceAtLeast(0)).coerceAtLeast(0).toFloat(), protected, "enemy")
        }
        pl.taken[p]++
        pl.invuln[p]=INVULN_TICKS
        pl.hurt[p]=HURT_TICKS
        events.add(Events.PLAYER_HIT,p,hitX,hitY,ref=if(!allowRam)1 else 0)

        val radius = if(protected) Balance.PLAYER_RADIUS*2f else Balance.HIT_SHOVE_RADIUS
        for (j in 0 until e.count) {
            if (j == boss) continue
            val dx = e.x[j] - px
            val dy = e.y[j] - py
            val d2 = dx * dx + dy * dy
            if (d2 >= radius * radius || d2 < 0.0001f) continue
            val d = sqrt(d2)
            if (pl.has(p, Perks.SHOCKWAVE) && e.hp[j] > 0f && (!pl.evolution[p].melee||pl.ramMoving(p))) damageEnemy(j, SHOCKWAVE_DAMAGE, dx / d, dy / d, p, damageKind = "shockwave")
            val force = Balance.HIT_SHOVE * (1f - d / radius) / Bestiary.of(e.type[j]).mass
            e.kx[j] += dx / d * force
            e.ky[j] += dy / d * force
        }

        if (pl.hp[p] <= 0) {
            pl.hp[p] = 0
            pl.poisonTicks[p]=0
            pl.killedBy[p] = cause
            pl.downs[p]++
            events.add(Events.PLAYER_DOWN, p, px, py)
        }
    }

    /** A status tick is damage, not a new collision: no knockback, extra hit grace or reapplication. */
    private fun poisonTick(p:Int) {
        val pl=players
        if(practice || invincible || duel.on || !pl.alive(p)) return
        if(pl.hp[p]==1 && pl.has(p,Perks.SECOND_WIND) && !pl.windUsed[p]) pl.windUsed[p]=true
        else pl.hp[p]--
        pl.taken[p]++;pl.hurt[p]=HURT_TICKS
        events.add(Events.PLAYER_HIT,p,pl.x[p],pl.y[p])
        if(pl.hp[p]<=0){pl.hp[p]=0;pl.poisonTicks[p]=0;pl.killedBy[p]=Cause.shot(pl.poisonSource[p]);pl.downs[p]++;events.add(Events.PLAYER_DOWN,p,pl.x[p],pl.y[p])}
    }

    /** A downed player comes back once a standing teammate has stayed close long enough. */
    fun reviveTicks() = (CampaignScaling.reviveSeconds(stage,difficulty) * TICK_HZ).toInt().coerceAtLeast(1)

    private fun revivePlayers() {
        if (duel.on) return
        if (playerCount < 2) return
        val pl = players
        val reach = Balance.REVIVE_REACH
        for (p in 0 until playerCount) {
            if (!pl.present[p]) continue
            if (pl.alive(p)) {
                pl.revive[p] = 0
                continue
            }
            var helped = false
            for (q in 0 until playerCount) {
                if (q == p || !pl.alive(q)) continue
                val dx = pl.x[q] - pl.x[p]
                val dy = pl.y[q] - pl.y[p]
                if (dx * dx + dy * dy < reach * reach) helped = true
            }
            if (!helped) {
                // Stepping away loses progress, but not all at once.
                pl.revive[p] = max(0, pl.revive[p] - 2)
                continue
            }
            pl.revive[p]++
            if (pl.revive[p] >= reviveTicks()) {
                pl.revive[p] = 0
                pl.hp[p] = max(1, pl.maxHp[p] / 2)
                pl.killedBy[p] = Cause.NONE
                pl.invuln[p] = INVULN_TICKS * 2
                // Everyone who stood close shares the credit.
                for (q in 0 until playerCount) {
                    if (q == p || !pl.alive(q)) continue
                    val dx = pl.x[q] - pl.x[p]
                    val dy = pl.y[q] - pl.y[p]
                    if (dx * dx + dy * dy < reach * reach) pl.revived[q]++
                }
                events.add(Events.REVIVED, p, pl.x[p], pl.y[p])
            }
        }
    }

    private fun moveCoins() {
        val c = coins
        val pl = players
        val pickup = Balance.PLAYER_RADIUS + Balance.COIN_RADIUS + 2f
        for (i in 0 until c.count) {
            var t = c.target[i]
            if (t >= 0 && !pl.alive(t)) t = -1
            if (t < 0) t = magnetFor(c.x[i], c.y[i])
            c.target[i] = t

            if (t >= 0) {
                val dx = pl.x[t] - c.x[i]
                val dy = pl.y[t] - c.y[i]
                val d = sqrt(dx * dx + dy * dy)
                if (d < pickup) {
                    credit(t, c.value[i])
                    events.add(Events.COIN, t, c.x[i], c.y[i])
                    c.value[i] = 0
                    continue
                }
                val speed = min(sqrt(c.vx[i] * c.vx[i] + c.vy[i] * c.vy[i]) + MAGNET_ACCEL * TICK_SECONDS, MAGNET_TOP_SPEED)
                c.vx[i] = dx / d * speed
                c.vy[i] = dy / d * speed
            } else {
                c.vx[i] *= COIN_DRAG
                c.vy[i] *= COIN_DRAG
            }
            val cr = Balance.COIN_RADIUS
            c.x[i] = (c.x[i] + c.vx[i] * TICK_SECONDS).coerceIn(cr, ARENA_W - cr)
            c.y[i] = (c.y[i] + c.vy[i] * TICK_SECONDS).coerceIn(cr, ARENA_H - cr)
        }
    }

    /** Where the odd coin goes next when a pickup does not divide evenly. */
    private var shareTurn = 0

    /**
     * Coins picked up in a team are shared out evenly between everyone still in
     * the game, whoever walked into them. What does not divide goes round the
     * team one coin at a time, so over a stage nobody falls behind.
     */
    private fun creditSeat(p:Int,value:Int){
        if(value<=0)return
        val paid=if(practice||duel.on)value else {
            val before=rawStagePickups[p]
            val after=before.coerceAtMost(Long.MAX_VALUE - value) + value
            rawStagePickups[p]=after
            val previous = CampaignEconomy.pickupPayout(stage, before)
            val current = CampaignEconomy.pickupPayout(stage, after)
            val efficiency = players.pickupEfficiency(p)
            // Fractional bonuses accrue over the stage instead of rounding every coin up.
            val bonus = (current / 100 - previous / 100) * efficiency +
                ((current % 100) * efficiency / 100 - (previous % 100) * efficiency / 100)
            (current - previous + bonus).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        val wallet = xpFor(p)
        if (wallet == null) players.coins[p] = CampaignEconomy.addCoins(players.coins[p], paid)

        players.earned[p] = CampaignEconomy.addCoins(players.earned[p], paid)
    }
    private fun credit(p: Int, value: Int) {
        val pl = players
        if (xpFor(p) != null && value > 0) {
            val growth = teamGrowth()
            for (seat in 0 until playerCount) if (pl.present[seat]) {
                awardCampaignXp(seat, pickupXp(pl, seat, growth), "pickup")
            }
        }
        val n = presentCount()
        if (n <= 1) {
            creditSeat(p,value)
            return
        }
        val each = value / n
        var rest = value - each * n
        for (q in 0 until playerCount) {
            if (!pl.present[q]) continue
            creditSeat(q,each)
        }
        while (rest > 0) {
            val q = shareTurn % playerCount
            shareTurn++
            if (!pl.present[q]) continue
            creditSeat(q,1)
            rest--
        }
    }

    /** The nearest standing player whose magnet reaches this point, or -1. */
    private fun magnetFor(x: Float, y: Float): Int {
        var best = -1
        var bestD2 = Float.MAX_VALUE
        for (p in 0 until playerCount) {
            if (!players.alive(p)) continue
            val dx = players.x[p] - x
            val dy = players.y[p] - y
            val d2 = dx * dx + dy * dy
            val reach = players.magnet(p)
            if (d2 < reach * reach && d2 < bestD2) {
                bestD2 = d2
                best = p
            }
        }
        return best
    }

    private fun teamGrowth(): Float = (0 until playerCount).maxOf { seat ->
        if (players.present[seat]) growth(players, seat) else 0f
    }

    private fun shareCombatXp(base: Long, boss: Boolean = false) {
        val growth = teamGrowth()
        for (seat in 0 until playerCount) if (players.present[seat]) {
            if (xpFor(seat) == null) continue
            awardCampaignXp(seat, combatXp(players, seat, base, growth), if (boss) "boss" else "enemy", boss)
        }
    }

    private fun awardCampaignXp(seat: Int, reward: Long, source: String, boss: Boolean = false) {
        val wallet = xpFor(seat) ?: return
        val levelBefore = wallet.level
        val pointsBefore = wallet.unspent
        if (boss) {
            if (!wallet.settleBoss(stage, reward)) return
        } else wallet.award(reward)
        xpAwardTelemetry?.invoke(seat, source, reward, levelBefore, pointsBefore)
    }

    /** Opens the shop only after the arena is empty and the quiet delay has elapsed. */
    private fun openShop() {
        val e = enemies
        for (i in 0 until e.count) events.add(Events.ENEMY_GONE, e.type[i], e.x[i], e.y[i], 0f, 0f, e.angle[i], e.id[i])
        e.clear()
        boss = -1
        shownBossType = -1
        coins.clear()
        bullets.clear()
        droneWing.clear()
        hostile.clear()
        phase = Phase.SHOP
        players.techniqueActive.fill(0)
        if (!practice && !duel.on) for (p in 0 until playerCount) if (players.present[p]) {
            val bonus = CampaignEconomy.clearReward(stage, players.earned[p] - stageEarned[p],
                players.kills[p] - stageKills[p], difficulty, arsenal = players.calibratedArsenal(p),
                boss = isBossStage())
            val wallet = xpFor(p)
            if (wallet == null) players.coins[p] = CampaignEconomy.addCoins(players.coins[p], bonus)
            players.earned[p] = CampaignEconomy.addCoins(players.earned[p], bonus)
            val growth=CampaignScaling.hullGrowth(stage)
            players.maxHp[p]+=growth
            if(players.hp[p]>0)players.hp[p]=min(players.maxHp[p],players.hp[p]+growth+CampaignScaling.repair(stage,difficulty))
        }
        shop.open(this)
        events.add(Events.SHOP_OPEN, stage)
    }

    private fun nobodyStanding(): Boolean {
        for (p in 0 until playerCount) if (players.alive(p)) return false
        return true
    }

    private fun enemyTouching(x: Float, y: Float, r: Float, bullet: Int): Int {
        val e = enemies
        val reach = r + Bestiary.maxRegularRadius
        for (row in grid.row(y - reach)..grid.row(y + reach)) {
            for (col in grid.col(x - reach)..grid.col(x + reach)) {
                var j = grid.head[row * grid.cols + col]
                while (j >= 0) {
                    if (e.hp[j] > 0f && !bullets.hasHit(bullet,e.id[j])) {
                        val rr = r + Bestiary.of(e.type[j]).radius
                        val dx = e.x[j] - x
                        val dy = e.y[j] - y
                        if (dx * dx + dy * dy < rr * rr) return j
                    }
                    j = grid.next[j]
                }
            }
        }
        for (k in 0 until bigCount) {
            val b = bigs[k]
            if (e.hp[b] <= 0f || bullets.hasHit(bullet,e.id[b]) || core.docked(b) || (e.type[b]==Bestiary.CORE && core.hazards.hidden>0)) continue
            val rr = r + Bestiary.of(e.type[b]).radius
            val dx = e.x[b] - x
            val dy = e.y[b] - y
            if (dx * dx + dy * dy < rr * rr) return b
        }
        return -1
    }

    internal inline fun forEnemiesNear(x: Float, y: Float, reach: Float, action: (Int) -> Unit) {
        for (row in grid.row(y - reach)..grid.row(y + reach)) {
            for (col in grid.col(x - reach)..grid.col(x + reach)) {
                var j = grid.head[row * grid.cols + col]
                while (j >= 0) {
                    action(j)
                    j = grid.next[j]
                }
            }
        }
    }
}
