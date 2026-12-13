package dev.david.tessel.platform.game
import dev.david.tessel.core.net.EncounterReport
import dev.david.tessel.core.net.EncounterCounter
import dev.david.tessel.core.stats.CampaignBook
import dev.david.tessel.core.stats.freeUpgradeText
import dev.david.tessel.core.net.CampaignMessage
import dev.david.tessel.core.sim.CampaignProgress
import dev.david.tessel.core.content.Balance
import dev.david.tessel.core.content.CardRarity
import dev.david.tessel.core.content.RamGeometry
import dev.david.tessel.core.content.TankWeaponGeometry
import dev.david.tessel.core.balance.GameBalance.Playtest.Continues
import dev.david.tessel.core.content.FinishSlot
import java.util.UUID

import android.annotation.SuppressLint
import dev.david.tessel.BuildConfig
import dev.david.tessel.core.content.PassiveExpansion
import dev.david.tessel.core.content.TankLoadout
import dev.david.tessel.core.content.RunLayers
import dev.david.tessel.core.content.ArsenalUpgradeOpportunities
import dev.david.tessel.core.content.ExpansionProfile
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.equipment.ArsenalRunProgress
import dev.david.tessel.core.content.Techniques
import dev.david.tessel.core.content.TechniqueKind
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.Bestiary
import dev.david.tessel.core.content.Shape
import dev.david.tessel.core.content.UpgradeOffers
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.net.LobbyChoice
import dev.david.tessel.core.content.Difficulty
import dev.david.tessel.core.content.Perks
import dev.david.tessel.core.content.SkillTree
import dev.david.tessel.core.content.Scoring
import dev.david.tessel.core.content.Upgrades
import dev.david.tessel.core.net.ClientSession
import dev.david.tessel.core.net.HOST_PLAYER
import dev.david.tessel.core.net.HostSession
import dev.david.tessel.core.net.Snapshot
import dev.david.tessel.core.net.Wire
import dev.david.tessel.core.sim.Bot
import dev.david.tessel.core.sim.Cause
import dev.david.tessel.core.sim.Checkpoint
import dev.david.tessel.core.sim.DuelSetup
import dev.david.tessel.core.sim.Events
import dev.david.tessel.core.sim.MAX_PLAYERS
import dev.david.tessel.core.sim.Phase
import dev.david.tessel.core.sim.PlayerInput
import dev.david.tessel.core.sim.SHOP_SLOTS
import dev.david.tessel.core.sim.StageContract
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.core.sim.CurrentOfferQuote
import dev.david.tessel.core.sim.xpHealsLeft
import dev.david.tessel.core.sim.World
import dev.david.tessel.core.stats.RunEntry
import dev.david.tessel.core.stats.Tally
import dev.david.tessel.core.tutorial.Showcase
import dev.david.tessel.core.content.techniqueBlock
import dev.david.tessel.core.tutorial.Tutorial
import dev.david.tessel.design.Palette
import dev.david.tessel.core.audio.Synth
import dev.david.tessel.core.audio.Synth.Sound
import dev.david.tessel.core.sim.CoreFight
import dev.david.tessel.platform.audio.Haptics
import dev.david.tessel.platform.audio.Sfx
import dev.david.tessel.platform.dev.Trace
import dev.david.tessel.platform.input.Gamepad
import dev.david.tessel.platform.input.StickView
import dev.david.tessel.platform.input.TwinStickController
import dev.david.tessel.platform.net.HostLink
import dev.david.tessel.platform.net.Link
import dev.david.tessel.platform.store.Dev
import dev.david.tessel.core.dev.DevScenario
import dev.david.tessel.core.dev.DevReward
import dev.david.tessel.core.content.SkillGraph
import dev.david.tessel.platform.store.LedgerStore
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.platform.store.SoloSaves
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Alone, running the game for a team, or drawing what the host runs. */
enum class Role { SOLO, HOST, CLIENT }

/**
 * Owns the game thread and the run. The sim advances in fixed 60 Hz steps no
 * matter how fast the screen refreshes; drawing blends between the last two.
 *
 * Menus talk to it through the commands below, which hop onto the game
 * thread, and read back through the state flows. In co-op the host phone
 * runs the only simulation; the phones that joined follow its snapshots.
 */
@SuppressLint("ViewConstructor")
class GameSurfaceView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback {

    private val density = resources.displayMetrics.density
    private val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private val controller = TwinStickController(density)

    /** A game controller, if one is connected. MainActivity hands it the axis events. */
    val gamepad = Gamepad()
    private val world = World(seed = SystemClock.elapsedRealtimeNanos())
    private val telemetry = CampaignTelemetry(context)
    private val viewport = Viewport()
    private val renderer = Renderer(density, paletteFor(resources.configuration)).apply {
        stickRadius = controller.stickRadius
    }
    private val hud = Hud(density, resources.configuration.fontScale)
    private val shards = Shards()
    private val haptics = Haptics(context)
    private val sfx = Sfx(context)
    private var lastSurgeSound = 0
    private var lastWarning = false
    private var lowHull = false
    private var motionFeedback = true
    private var impactUntil = 0L
    private var lastDroneCount = 0
    private var lastDroneHits = 0
    private var lastRamDamage = 0f
    private var shopSoundPending: Sound? = null
    private var shopSoundAt = 0L
    private val stats = FrameStats()
    private val enemyAiOverlay = EnemyAiOverlay()
    private val enemyTrialFlow = MutableStateFlow(false)
    internal val enemyAiTrial: StateFlow<Boolean> = enemyTrialFlow
    private val enemyTrialReadout = MutableStateFlow<String?>(null)
    internal val enemyAiReadout: StateFlow<String?> = enemyTrialReadout
    private val inEnemyTrial get() = devRun && playingAs == Role.SOLO && lastDevScenario.enemyTrial != null
    private val zeroUpgradeTrial get() = inEnemyTrial && lastDevScenario.enemyTrial?.zeroUpgrades == true

    internal fun devSpawnTrialEnemy(type: Int) = onGameThread {
        if (BuildConfig.DEBUG && devUnlocked && inEnemyTrial && current == Mode.PAUSED) world.devSpawnEnemy(type)
    }
    private val renderPacer=RenderPacer()
    private var renderTarget=60
    private var lastDrawMode:Mode?=null
    private val inputs = Array(MAX_PLAYERS) { PlayerInput() }
    private val moveView = StickView()
    private val aimView = StickView()

    /** Set before the first frame; only honoured in debug builds. */
    var stress: StressRig? = null
        set(value) {
            field = if (debuggable) value else null
        }

    /** Debug builds: a bot plays this phone's player, so a two-phone test can run hands-free. */
    var autopilot: Bot? = null
        set(value) {
            field = if (debuggable) value else null
        }

    private val modeFlow = MutableStateFlow(Mode.HOME)
    val mode: StateFlow<Mode> = modeFlow
    private val shopFlow = MutableStateFlow<ShopView?>(null)
    private val battleFrameFlow=MutableStateFlow(TankEvolution.BASIC)
    val battleFrame:StateFlow<TankEvolution> = battleFrameFlow
    data class TechniqueView(val rank:Int=0,val active:Int=0,val cooldown:Int=0,val choice:Int=0,val blocked:String?=null,val droneCommand:Int=0)
    private val techniqueFlow=MutableStateFlow(TechniqueView())
    val technique:StateFlow<TechniqueView> = techniqueFlow
    fun commandWeapon(command:Int)=onGameThread{
        val frame=battleFrameFlow.value
        val valid = if (frame.drones) command in 0..2 else
            RamGeometry.weapon(frame)?.hasControl == true && command in 0..1
        if(current!=Mode.PLAYING || heldFlow.value || duelFlow.value || !valid)return@onGameThread
        if(playingAs==Role.CLIENT)client?.action(Wire.DRONE_COMMAND,(frame.ordinal shl 2) or command)
        else world.commandDrones(HOST_PLAYER,command,frame.ordinal)
    }
    fun activateTechnique()=onGameThread{
        if(current!=Mode.PLAYING||duelFlow.value||heldFlow.value)return@onGameThread
        if(playingAs==Role.CLIENT)client?.action(Wire.ACTIVATE_TECHNIQUE,battleFrameFlow.value.ordinal)
        else world.activateTechnique(HOST_PLAYER)
    }
    val shop: StateFlow<ShopView?> = shopFlow
    private val summaryFlow = MutableStateFlow<RunSummary?>(null)
    val summary: StateFlow<RunSummary?> = summaryFlow

    /** The run so far, refreshed each time the game pauses. */
    private val statsFlow = MutableStateFlow<RunSummary?>(null)
    val runStats: StateFlow<RunSummary?> = statsFlow

    /** Co-op names by player number, for the statistics. Set by the lobby before a run. */
    @Volatile var names: List<String> = emptyList()

    /**
     * Host of a co-op run: called on the game thread with each fresh
     * [Checkpoint] (when the shop opens, when it closes, when a run starts),
     * or with null when the run is over and there is nothing left to keep.
     */
    var onCampaignRematch: (() -> Boolean)? = null
    private val unrankedCheckpoint=UUID(0,57)
    private fun trackedCheckpoint()=world.capture().also{it.campaignId=if(excludedCampaign)unrankedCheckpoint else campaignId}
    private fun checkpointId(cp:Checkpoint)=cp.campaignId?:UUID.nameUUIDFromBytes(cp.write())
    fun canResume(cp:Checkpoint):Boolean {
        if(cp.campaignId==unrankedCheckpoint)return true
        val book=ledger?.state?.value?.campaign?:return true
        val id=checkpointId(cp)
        if(cp.campaignId==null&&!book.open(id)&&!book.completed(id))return true
        return book.resumable(id,cp.stage,cp.inShop)
    }
    private fun trackRestored(cp:Checkpoint){
        val id=checkpointId(cp)
        beginTracked(id,cp.campaignId!=null||ledger?.state?.value?.campaign?.open(id)==true)
        if(id==unrankedCheckpoint)excludedCampaign=true
    }
    var onCheckpoint: ((Checkpoint?) -> Boolean)? = null

    /** Host: the run was saved for later at [Checkpoint]. Everyone stops here. Game thread. */
    var onSaved: ((Checkpoint) -> Unit)? = null

    /** Where runs are written down and enemies logged. Set before the first run. */
    @Volatile var ledger: LedgerStore? = null

    @Volatile var preferredCharacter: CharacterDef = CharacterDef.BALANCED
    @Volatile private var loadouts:Map<TankEvolution,TankLoadout> = emptyMap()
    @Volatile var preferredLook = TankLook()
    @Volatile internal var coopEquipment: () -> ArsenalLoadout = { ArsenalLoadout.EMPTY }

    private fun localRunGates() = if(trainingFlow.value) 0 else ledger?.state?.value?.runGates ?: 0
    private fun includeLocalGates() {
        if(trainingFlow.value || world.players.soloArsenalProgress != null)return
        world.players.runLayers[0] = world.players.runLayers[0].withAccount(localRunGates())
    }
    fun researchMask():Long=ledger?.state?.value?.researchSkills?:0L
    fun expansionProfile():ExpansionProfile=ledger?.state?.value?.equippedProfile(loadouts)?:ExpansionProfile.EMPTY
    fun legacyOfferMask(): Int = UpgradeOffers.LEGACY_MASK

    /** Solo runs kept for later. Set before the first run. */
    @Volatile var saves: SoloSaves? = null
    private val roleFlow = MutableStateFlow(Role.SOLO)
    private val duelFlow = MutableStateFlow(false)

    /** True while the game on screen is a duel: no saving, no enemies. */
    val duel: StateFlow<Boolean> = duelFlow
    private var duelSetup: DuelSetup? = null
    val role: StateFlow<Role> = roleFlow

    // What carries each link, from Nearby: 0 unknown, 1 Bluetooth LE, 2 Bluetooth, 3 Wi-Fi. Written on the main thread.
    private val linkQuality = IntArray(MAX_PLAYERS)

    // Links that skip Nearby and go straight over the local network. Written on the main thread.
    private val direct = BooleanArray(MAX_PLAYERS)

    /** True while the host holds the game for a phone that dropped out. */
    private val heldFlow = MutableStateFlow(false)
    val held: StateFlow<Boolean> = heldFlow

    private val rematchFlow = MutableStateFlow(RematchView())
    val rematch: StateFlow<RematchView> = rematchFlow

    /** A break reminder is the reason for the pause: the card asks to keep playing or to save. */
    private val breakFlow = MutableStateFlow(false)
    val breakDue: StateFlow<Boolean> = breakFlow

    /** The guided practice, while one is on. */
    private val tutorialFlow = MutableStateFlow<TutorialView?>(null)
    val tutorial: StateFlow<TutorialView?> = tutorialFlow

    private val thread = HandlerThread("game").apply { start() }
    private val handler = Handler(thread.looper)
    private lateinit var choreographer: Choreographer

    // Guards the surface and everything draw() reads that the main thread can change.
    private val surfaceLock = Any()
    private var surfaceLive = false
    private var resumed = false
    @Volatile private var running = false

    // Game thread only.
    private var current = Mode.HOME
    private var playingAs = Role.SOLO
    private var host: HostSession? = null
    private var client: ClientSession? = null
    private var loopback: LoopbackHost? = null
    private var me = HOST_PLAYER
    private var checkpoint: Checkpoint? = null

    // Break reminders: minutes between them (0 for off), and how long this phone has played since the last one.
    @Volatile private var breakEvery = 0
    private var playedNanos = 0L
    private var lastPlayAt = 0L
    private var breaking = false

    private val trainingFlow=MutableStateFlow(false)
    val training:StateFlow<Boolean> = trainingFlow
    private var tutorialPresets=emptyList<Int>()
    private fun configureTraining(presets:List<Int>) {
        trainingFlow.value=true
        tutorialPresets=presets
        world.showcase=true
        soloSlot=-1
        for(p in 0 until world.playerCount) Showcase.entries[presets[p]].equip(world,p)
        world.skipTo(5)
        beginTracked(unrankedCheckpoint)
    }
    fun startShowcase(preset:Int)=onGameThread {
        if(preset !in Showcase.entries.indices)return@onGameThread
        dropCoop()
        world.reset(1,SystemClock.elapsedRealtimeNanos(),Difficulty.EASY)
        world.players.appearance[0]=preferredLook
        configureTraining(listOf(preset))
        freshRun()
    }

    private var practice: Tutorial? = null
    private var tutorialKey = -1

    // Developer options for solo runs, and whether this run used any, which keeps it out of the records.
    @Volatile private var dev = Dev()
    private var devUnlocked=false
    private var cheating = false
    private val sandboxFlow=MutableStateFlow(false)
    val sandbox:StateFlow<Boolean> = sandboxFlow
    private var lastDevScenario=DevScenario()

    /** The run in progress was started from the developer page; only then do the options reach it. */
    private var devRun = false
    private var gameSpeed = 1f

    // Solo: the slot this run keeps itself in (-1 for none), and what this phone has met and beaten since the last flush.
    private var soloSlot = -1
    private val tally = Tally()
    private val encounters=EncounterCounter()
    private var hostSendsEncounters=false
    init {
        world.onEncounter={type,stage->encounters.observe(type,stage);tally.see(type,stage)}
        world.onDefeat={type,stage->
            encounters.observe(type,stage,true)
            if(campaignId==null)tally.defeat(type,stage)
        }
    }
    private fun commitEncounters(){
        if(playingAs==Role.CLIENT||excludedCampaign||cheating||devRun||practice!=null||world.duel.on||world.practice)return
        val report=campaignId?.let(encounters::report)?:return
        if(report.stage!=world.stage)return
        ledger?.grantEncounters(report)
        if(playingAs==Role.HOST){
            for(p in 1 until world.playerCount)if(combatSeats and (1 shl p)!=0&&unreachable and (1 shl p)==0)
                host?.publishCampaign(p,System.nanoTime(),current==Mode.PAUSED,unreachable!=0,encounters=report)
        }
    }
    private var sandboxBook:dev.david.tessel.core.stats.CampaignBook?=null
    private val eligibilityFlow=MutableStateFlow("Campaign has not started")
    val eligibility:StateFlow<String> = eligibilityFlow
    private fun unavailable(reason:String):Boolean{
        eligibilityFlow.value=reason
        android.util.Log.d("TesselContinue",reason)
        return false
    }

    /** This run is in the ledger already; it must not be written twice. */
    data class DefeatChoice(val run:UUID,val attempt:Int,val canWatch:Boolean,val waiting:Boolean=false,val kills:Int=0,val bosses:Int=0,val teammates:Int=1,val readyPhase:Boolean=false)
    private val decisionFlow=MutableStateFlow<DefeatChoice?>(null)
    val decision:StateFlow<DefeatChoice?> = decisionFlow
    private var attempt=0
    private var decisionTeam=0
    private var pendingSeats=0
    private var earnedSeats=0
    private val decisionPulse=object:Runnable {
        override fun run(){
            if(decisionFlow.value==null || playingAs==Role.SOLO)return
            if(!running){
                val now=System.nanoTime()
                host?.pump(now,false,unreachable!=0,false)
                client?.idlePulse(now)
            }
            handler.postDelayed(this,250)
        }
    }
    private fun keepDecisionLink(){handler.removeCallbacks(decisionPulse);handler.post(decisionPulse)}
    private var terminalPending=false
    private var nextCapabilityAt=0L
    private var guestAwaitTerminal=false
    private fun resetDecision(){terminalPending=false;decisionFlow.value=null;decisionTeam=0;pendingSeats=0;earnedSeats=0;guestAwaitTerminal=false}
    private fun beginDecision():Boolean{
        val id=campaignId?:return unavailable("No eligible campaign journal")
        if(world.victory)return unavailable("Campaign completed")
        if(!BuildConfig.DEBUG||world.duel.on||world.practice||autopilot!=null||stress!=null||cheating&&sandboxBook==null)
            return unavailable("Continue unavailable in this mode")
        var team=0
        for(p in 0 until world.playerCount)if(world.players.present[p])team=team or (1 shl p)
        if(team and unreachable!=0)return unavailable("A teammate is disconnected")
        if(playingAs==Role.HOST&&team and (capableSeats or 1)!=team)return unavailable("All teammates need campaign continue support")
        val book=sandboxBook?:ledger?.state?.value?.campaign?:return unavailable("Campaign storage unavailable")
        var eligible=0
        for(p in 0 until world.playerCount)if(team and (1 shl p)!=0&&!book.consumed(id,p))eligible=eligible or (1 shl p)
        if(team==0 || eligible!=team)return unavailable("The continue for this run has already been used")
        if(!(sandboxBook?.freeze(id,world.stage) ?: (ledger?.freezeCampaign(id,world.stage)==true)))return unavailable("Could not save the defeat checkpoint")
        eligibilityFlow.value=if(sandboxBook!=null)"Unranked test run · no XP or rewards" else if(playingAs==Role.HOST)"Everyone must earn the ad reward" else "One continue available"
        attempt=maxOf(attempt+1,world.stage*16);decisionTeam=team;pendingSeats=team;earnedSeats=0
        val token=attempt
        decisionFlow.value=DefeatChoice(id,attempt,eligible and 1!=0,kills=world.players.kills[0],bosses=world.bossesDown,teammates=Integer.bitCount(team))
        keepDecisionLink()
        for(p in 1 until world.playerCount)if(team and (1 shl p)!=0)sendCampaign(p,CampaignMessage(CampaignMessage.DECIDE,id,attempt,p,1,stage=Integer.bitCount(team)))
        handler.postDelayed({if(campaignId==id&&decisionFlow.value?.attempt==token)resolveDefeat()},Continues.decisionSeconds*1000L)
        enter(Mode.OVER)
        return true
    }
    fun decideContinue(choice:DefeatChoice,earned:Boolean)=onGameThread{
        if(decisionFlow.value!=choice||choice.waiting||earned&&!choice.canWatch&&!choice.readyPhase)return@onGameThread
        if(playingAs==Role.CLIENT){
            val sent=campaignClient?.send(Wire.reviveVote(choice.run,choice.attempt,earned),false)==true
            if(sent)decisionFlow.value=choice.copy(waiting=true)
        }else answerDefeat(0,choice.attempt,earned)
    }
    private fun answerDefeat(seat:Int,nonce:Int,earned:Boolean){
        val choice=decisionFlow.value?:return
        if(nonce!=choice.attempt||seat !in 0 until world.playerCount||pendingSeats and (1 shl seat)==0)return
        pendingSeats=pendingSeats and (1 shl seat).inv()
        if(!earned){earnedSeats=earnedSeats and (1 shl seat).inv();resolveDefeat();return}
        earnedSeats=earnedSeats or (1 shl seat)
        if(seat==0)decisionFlow.value=choice.copy(waiting=true)
        if(pendingSeats!=0)return
        if(choice.readyPhase || Integer.bitCount(decisionTeam)==1){resolveDefeat();return}
        // A new nonce prevents a late or duplicate ad callback from counting as Ready.
        val readyToken=++attempt
        pendingSeats=decisionTeam
        decisionFlow.value=choice.copy(attempt=readyToken,canWatch=false,waiting=false,readyPhase=true)
        for(p in 1 until world.playerCount)if(decisionTeam and (1 shl p)!=0)
            sendCampaign(p,CampaignMessage(CampaignMessage.DECIDE,choice.run,readyToken,p,CampaignMessage.READY_PROMPT,stage=choice.teammates))
        handler.postDelayed({if(decisionFlow.value?.run==choice.run && decisionFlow.value?.attempt==readyToken)resolveDefeat()},Continues.decisionSeconds*1000L)
    }
    private fun resolveDefeat(){
        val choice=decisionFlow.value?:return
        val team=decisionTeam
        val unanimous=team!=0 && pendingSeats==0 && earnedSeats==team && unreachable and team==0
        val revived=unanimous && world.canResumeAfterWipe(team) &&
            (sandboxBook?.consumeTeam(choice.run,team) ?: (ledger?.consumeTeamContinue(choice.run,team,playingAs==Role.HOST)==true)) &&
            world.resumeAfterWipe(team)
        val kind=if(revived)CampaignMessage.RESUME else CampaignMessage.END
        for(p in 1 until world.playerCount)if(world.players.present[p])sendCampaign(p,CampaignMessage(kind,choice.run,choice.attempt,p))
        resetDecision()
        if(revived){restartClock();enter(Mode.PLAYING)}else finalizeDefeat()
    }
    private fun guestDefeatMessage(m:CampaignMessage){
        when(m.kind){
            CampaignMessage.DECIDE->{if(m.attempt<=attempt)return;attempt=m.attempt;guestAwaitTerminal=true;decisionFlow.value=DefeatChoice(m.id,m.attempt,m.value==1,kills=client?.latest?.kills?.get(me)?:0,bosses=client?.latest?.bossesDown?:0,teammates=m.stage.coerceIn(1,8),readyPhase=m.value==CampaignMessage.READY_PROMPT);keepDecisionLink();enter(Mode.OVER)}
            CampaignMessage.RESUME->{if(m.attempt!=attempt)return;if(!excludedCampaign)ledger?.consumeTeamContinue(m.id,1 shl me,true);resetDecision();guestAwaitTerminal=true;restartClock();enter(Mode.PLAYING)}
            CampaignMessage.END->{if(m.attempt<attempt)return;resetDecision();terminalPending=true;client?.let(::followHost)}
        }
    }
    private fun finalizeDefeat(){
        summarize()?.let(::finishRun)
        if(playingAs==Role.SOLO&&soloSlot>0){saves?.delete(soloSlot);soloSlot=-1}
        if(playingAs==Role.HOST&&!world.duel.on&&!trainingFlow.value){checkpoint=null;onCheckpoint?.invoke(null)}
        host?.clearReady();enter(Mode.OVER)
    }
    private var campaignId:UUID?=null
    private var excludedCampaign=false
    private var campaignRestored=false
    private fun sendCampaign(seat:Int,message:CampaignMessage){
        host?.publishCampaign(seat,System.nanoTime(),current==Mode.PAUSED,unreachable!=0,campaign=message)
    }
    private var campaignClient:Link?=null
    private var combatSeats=0
    private var capableSeats=0
    private val participation=CampaignProgress()
    private val xpNoticeFlow = MutableStateFlow("")
    val xpNotice:StateFlow<String> = xpNoticeFlow
    private fun grantReceipt(r:dev.david.tessel.core.stats.StageReceipt, contract: StageContract? = null,
        contractWon: Boolean = false, contractDifficulty: Difficulty = world.difficulty) {
        localReceipt=r
        val before=ledger?.state?.value?.campaign?.experience(r.frame) ?: return
        val won = contract != null && contractWon && r.cleared
        val reward = if (won) contract?.gold(contractDifficulty) ?: 0 else 0
        if(ledger?.grantStage(r,System.currentTimeMillis()/86400000L,contractGold=reward)!=true || !r.cleared)return
        val after=ledger?.state?.value?.campaign?.experience(r.frame) ?: return
        val level=CampaignBook.level(after)
        val gained=level-CampaignBook.level(before)
        xpNoticeFlow.value=when{
            gained>0 -> "${r.frame.label} +${after-before} XP · Level $level · "+freeUpgradeText(gained)
            after>before -> "${r.frame.label} +${after-before} XP · Lv $level"
            level==CampaignBook.levels.size -> "${r.frame.label} · Level $level · XP full"
            else -> "${r.frame.label} · +0 XP"
        } + when {
            won -> " · Contract +$reward Gold"
            contract != null -> " · Contract failed"
            else -> ""
        }
    }
    private var lockedCombatStage=0
    private var localReceipt:dev.david.tessel.core.stats.StageReceipt?=null
    private var pendingGuestTelemetry: CampaignMessage? = null
    private var lastGuestLog:EncounterReport?=null
    private fun beginTracked(id:UUID?=UUID.randomUUID(),restore:Boolean=false){
        resetDecision();attempt=0;lockedCombatStage=0;localReceipt=null;lastGuestLog=null;participation.reset();encounters.reset()
        world.coopContractsAllowed = false
        excludedCampaign=ledger?.state?.value?.let{it.infiniteGold||it.infiniteGems}==true
        excludedCampaign=excludedCampaign||devRun||id==unrankedCheckpoint
        sandboxBook=if(!trainingFlow.value && BuildConfig.DEBUG && excludedCampaign && playingAs!=Role.CLIENT && !world.duel.on)CampaignBook() else null
        if(sandboxBook!=null){
            campaignId=UUID.randomUUID().also{sandboxBook!!.begin(it)}
            eligibilityFlow.value="Unranked test run · no XP or rewards"
            telemetry.begin(null, restore, playingAs, world, test = true)
            return
        }
        eligibilityFlow.value=if(excludedCampaign)"Unranked test run · no XP or rewards" else "Ranked campaign"
        campaignRestored=restore
        campaignId=id?.takeIf{!excludedCampaign&&!cheating&&!devRun&&practice==null&&!world.duel.on&&
            (if(restore)ledger?.state?.value?.campaign?.open(it)==true else ledger?.beginCampaign(it)==true)}
        world.coopContractsAllowed = playingAs == Role.HOST && campaignId != null && !trainingFlow.value
        if (!trainingFlow.value && practice == null && !world.duel.on)
            telemetry.begin(id?.takeUnless { it == unrankedCheckpoint }, restore, playingAs, world,
                test = excludedCampaign || cheating || devRun || autopilot != null || stress != null)
    }
    private fun announceCampaign(p:Int){
        val id=campaignId ?: if(excludedCampaign)unrankedCheckpoint else return
        sendCampaign(p,CampaignMessage(CampaignMessage.BEGIN,id,seat=p,value=if(excludedCampaign)2 else if(campaignRestored)1 else 0))
    }
    private fun awardClear(cleared:Boolean=true){
        val id=campaignId?:return
        if(excludedCampaign||cheating||devRun||practice!=null||world.duel.on||autopilot!=null||stress!=null||ledger?.state?.value?.campaign?.unranked(id)==true)return
        for(p in 0 until world.playerCount){
            if(unreachable and (1 shl p)!=0)continue
            val r=participation.receipt(world,id,p,cleared)?:continue
            val contract = world.stageContracts[p].takeIf { cleared }
            val won = contract != null && world.clearedContract(p) == contract
            if(p==0){grantReceipt(r, contract, won)}
            else if(capableSeats and (1 shl p)!=0 && (cleared&&r.xp>0 || combatSeats and (1 shl p)!=0))sendCampaign(p,CampaignMessage(
                if(!cleared)CampaignMessage.PARTIAL else if(r.xp==0)CampaignMessage.SHORT_CLEAR else CampaignMessage.RECEIPT,id,
                seat=p,value=r.xp,stage=r.stage,frame=r.frame.ordinal,kills=r.kills,bosses=r.bosses,
                contractOutcome=CampaignMessage.contractResult(contract,won)))
        }
    }
    private fun campaignPacket(from:Int,msg:CampaignMessage){
        if(playingAs==Role.HOST){
            if(from !in 1 until world.playerCount||!world.players.present[from])return
            if(msg.kind==CampaignMessage.COMBAT_CAP){
                combatSeats=combatSeats or (1 shl from)
                sendCampaign(from,CampaignMessage(CampaignMessage.COMBAT_CAP,CampaignMessage.ZERO,seat=from))
            }
            else if(msg.kind==CampaignMessage.CAPABILITY){capableSeats=capableSeats or (1 shl from);announceCampaign(from)}
            else if(msg.kind==CampaignMessage.ANSWER&&msg.id==campaignId&&msg.seat==from)answerDefeat(from,msg.attempt,msg.value==1)
        }else if(playingAs==Role.CLIENT&&from==0&&msg.seat==me){
            when(msg.kind){
                CampaignMessage.COMBAT_CAP->hostSendsEncounters=true
                CampaignMessage.BEGIN->{
                    if(campaignId==msg.id)return
                    val wallet=ledger?.state?.value
                    excludedCampaign=trainingFlow.value || msg.value==2 || msg.id==unrankedCheckpoint || wallet?.let{it.infiniteGold||it.infiniteGems}==true
                    eligibilityFlow.value=if(excludedCampaign)"Unranked test run · no XP or rewards" else "Host-confirmed campaign"
                    val book=wallet?.campaign
                    if(!excludedCampaign&&msg.value==0&&book?.open(msg.id)!=true)ledger?.beginCampaign(msg.id)
                    campaignId=msg.id;attempt=0;guestAwaitTerminal=!trainingFlow.value
                    pendingGuestTelemetry = msg.takeUnless { trainingFlow.value || !telemetry.enabled }
                }
                CampaignMessage.RECEIPT,CampaignMessage.SHORT_CLEAR,CampaignMessage.PARTIAL->if(msg.id==campaignId){
                    val receipt=msg.receipt()
                    if(localReceipt==null||receipt.stage>=localReceipt!!.stage)
                        grantReceipt(receipt,msg.receiptContract(),msg.receiptContractWon(),client?.latest?.difficulty ?: Difficulty.NORMAL)
                }
                else->if(msg.id==campaignId)guestDefeatMessage(msg)
            }
        }
    }

    private var recorded = false
    private var scanFrames = 0

    /** Host: bit p set while player p's phone is out of reach. Client: bit 0 while the host is. */
    private var unreachable = 0
    private var publishedReady = 0
    private var clientShopKey = 0
    private var lastFrameNanos = 0L
    private var pendingNanos = 0L
    private var statWindows = 0
    private var nextNetLog = 0L
    @Volatile private var cutout = Insets.NONE

    init {
        holder.addCallback(this)
        keepScreenOn = true
        // Choreographer is per thread; asking for it here would hand back the main one.
        handler.post { choreographer = Choreographer.getInstance() }
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            cutout = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.displayCutout())
            fit()
            insets
        }
    }

    // Commands from the menus and the lobby. Each one runs on the game thread, in order.

    /** A normal run: developer options stay out of it. */
    fun startRun(difficulty: Difficulty, character: CharacterDef = CharacterDef.BALANCED, arsenal: ArsenalLoadout = ArsenalLoadout.EMPTY) =
        onGameThread { beginSolo(difficulty, character = character, arsenal = arsenal) }

    /** A trial run from the developer page, with its options on. */
    fun startDevRun(difficulty: Difficulty,scenario:DevScenario=DevScenario()) = onGameThread {
        if(devUnlocked&&(current==Mode.HOME||canEditDev()))beginSolo(difficulty,withDev=true,character=scenario.character,scenario=scenario)
    }
    fun startDevShop(difficulty:Difficulty,scenario:DevScenario=DevScenario(),arsenalPreview:ArsenalLoadout?=null)=onGameThread{
        if(devUnlocked&&(current==Mode.HOME||canEditDev()))beginSolo(difficulty,withDev=true,character=scenario.character,
            scenario=scenario,shopPreview=true,arsenalPreview=arsenalPreview)
    }
    fun startDevResult(difficulty:Difficulty,scenario:DevScenario,won:Boolean)=onGameThread{
        if(devUnlocked&&(current==Mode.HOME||canEditDev())){
            beginSolo(difficulty,withDev=true,character=scenario.character,scenario=scenario)
            world.devFinish(won);if(won || !beginDecision()){summarize()?.let(::finishRun);enter(Mode.OVER)}
        }
    }
    fun devSound(sound:Sound)=onGameThread{if(devUnlocked)sfx.play(sound,SystemClock.uptimeMillis())}
    fun devHaptic(kind:Int)=onGameThread{if(devUnlocked)when(kind){0->haptics.shot(SystemClock.uptimeMillis());1->haptics.hurt();2->haptics.down()}}
    private fun canEditDev()=devUnlocked&&devRun&&cheating&&playingAs==Role.SOLO&&practice==null
    fun devRank(id:Int,level:Int)=onGameThread{
        if(canEditDev()&&current==Mode.SHOP){world.devSetUpgrade(id,level);publishShop()}
    }
    fun devPerk(id:Int,owned:Boolean)=onGameThread{
        if(canEditDev()&&current==Mode.SHOP){world.devSetPerk(id,owned);publishShop()}
    }
    fun devSkill(id:Int,owned:Boolean)=onGameThread{
        if(canEditDev()&&current==Mode.SHOP&&id in 0 until SkillGraph.COUNT){
            val mask=world.players.skillMask(0)
            world.devSetSkillMask(if(owned)mask or SkillGraph.bit(id) else mask and SkillGraph.bit(id).inv())
            publishShop()
        }
    }
    fun devWallet(coins:Int,hp:Int)=onGameThread{
        if(canEditDev()&&current==Mode.SHOP){
            world.players.coins[0]=coins.coerceIn(0,100_000_000)
            world.players.hp[0]=hp.coerceIn(1,world.players.maxHp[0]);publishShop()
        }
    }

    /** A new solo run in a free slot. With every slot taken it does not start; the menus ask for one to be freed first. */
    private fun beginSolo(difficulty: Difficulty, withDev: Boolean = false, character: CharacterDef = CharacterDef.BALANCED,
        scenario:DevScenario=DevScenario(),shopPreview:Boolean=false,arsenal:ArsenalLoadout=ArsenalLoadout.EMPTY,
        arsenalPreview:ArsenalLoadout?=null) {
        // A run that uses developer options goes into no save slot and no record.
        if(withDev&&!BuildConfig.DEBUG)return
        val cheat = withDev // Every sandbox session is isolated, even with default settings.
        val slot = if (cheat) -1 else saves?.free() ?: 0
        if (!cheat && slot < 0) return
        dropCoop()
        devRun = withDev
        if (withDev) lastDevScenario = scenario
        applyDev()
        world.reset(players = 1, seed = SystemClock.elapsedRealtimeNanos(), difficulty = difficulty)
        world.enableExpandedSoloSkills()
        if (!withDev) world.enableSoloXp()
        if (cheat && scenario.cataclysm && difficulty == Difficulty.IMPOSSIBLE) world.enableCataclysmPrototype()
        val enemyTrial = scenario.enemyTrial.takeIf { withDev }
        world.enemyAiDiagnosticsEnabled = enemyTrial?.showDiagnostics == true
        enemyTrialFlow.value = enemyTrial != null
        enemyTrialReadout.value = null
        world.players.chooseCharacter(0, character, difficulty.bonusHp)
        world.players.appearance[0] = preferredLook
        world.players.missionMask[0] = legacyOfferMask()
        if (!cheat) {
            val account = ledger?.state?.value
            if (account == null || account.arsenalInventory != null) {
                world.players.expansionProfiles[0] = account?.equippedProfile(loadouts, includeGeneralResearch = false)
                    ?: ExpansionProfile.EMPTY
                world.players.applySoloArsenal(arsenal, newRun = true, progress = ArsenalRunProgress.EMPTY)
            } else {
                includeLocalGates()
                world.players.seedResearch(0,researchMask())
                world.players.expansionProfiles[0]=expansionProfile()
            }
        }
        beginTracked()
        if (cheat) {
            world.players.techniquePreview[0]=true
            if (enemyTrial != null) {
                world.devSetFrame(scenario.frame)
                world.spawning = enemyTrial.enemyType == null
                enemyTrial.enemyType?.let { world.devSpawnEnemy(it) }
            } else if (scenario.bossStage > 0) {
                if(scenario.randomBossBuild)world.startRandomBossRehearsal(scenario.bossStage)
                else world.startBossRehearsal(scenario.bossStage, scenario.everyShop)
            } else {
                if (dev.startStage > 1) world.skipTo(dev.startStage.coerceIn(1,50))
                world.players.coins[0] = dev.startCoins
                world.bringDevBoss()
                world.devUpgrades(dev.upgrades)
                world.devPerks(dev.perks.filter{it in Perks.bossCards}.toSet())
                world.devSetFrame(scenario.frame)
                world.devSetSkillMask(scenario.skillMask)
                if(scenario.hp>=0)world.players.hp[0]=scenario.hp.coerceIn(1,world.players.maxHp[0])
            }
        }
        soloSlot = slot
        markCheating(cheat)
        freshRun()
        if (cheat && scenario.bossStage > 0 && world.phase==Phase.SHOP) {
            publishShop()
            enter(Mode.SHOP)
        } else if(cheat&&shopPreview){
            arsenalPreview?.let { world.players.applySoloArsenal(it, newRun = true, progress = ArsenalRunProgress.EMPTY) }
            world.devOpenShop();world.shop.devStock(world,scenario.stock);world.shop.devReward(world,scenario.reward)
            publishShop();enter(Mode.SHOP)
        }
        if (!cheat) keep()
    }

    private fun markCheating(on: Boolean) {
        cheating = on
        sandboxFlow.value=on
        hud.tag = if (on) "Developer run, not counted" else null
    }

    /** Practice for a new player: walking, then shooting, then dodging. Counts for nothing. */
    fun startTutorial() = onGameThread {
        dropCoop()
        world.reset(players = 1, seed = SystemClock.elapsedRealtimeNanos(), difficulty = Difficulty.EASY)
        world.practice = true
        world.spawning = false
        practice = Tutorial().also { it.begin(world) }
        hud.practice = true
        soloSlot = -1
        markCheating(false)
        freshRun()
        recorded = true
        tutorialKey = -1
        publishTutorial()
        Trace.log("tutorial started")
    }

    private fun publishTutorial() {
        val t = practice ?: return
        val q = (t.progress * 20f).toInt()
        val key = (t.step.ordinal * 100 + q) * 4 + (if (t.hit) 2 else 0) + (if (t.passed) 1 else 0)
        if (key == tutorialKey) return
        tutorialKey = key
        tutorialFlow.value = TutorialView(t.step, q, t.hit, t.passed)
    }

    /** Developer page: the break reminder, now. */
    fun breakNow() = onGameThread {
        // From the developer page the run is paused already; the card replaces the pause menu.
        if (current == Mode.PLAYING || (current == Mode.PAUSED && playingAs != Role.CLIENT)) callBreak()
    }

    private fun callBreak() {
        playedNanos = 0L
        Trace.log("break reminder, role=$playingAs")
        if (playingAs == Role.CLIENT) {
            // The host pauses everyone, this phone too, and says why.
            client?.action(Wire.BREAK)
        } else {
            breaking = true
            enter(Mode.PAUSED)
        }
    }

    /** Counts the time spent playing. Time in the shop counts; five minutes away from the game counts as a break. */
    private fun trackUsage(usable: Long) {
        if (practice != null) return
        if (current != Mode.PLAYING && current != Mode.SHOP) return
        val t = SystemClock.elapsedRealtime()
        if (t - lastPlayAt > BREAK_RESET_MS) playedNanos = 0L
        lastPlayAt = t
        playedNanos += usable
        val every = breakEvery
        if (current == Mode.PLAYING && every > 0 && playedNanos >= every * 60_000_000_000L) callBreak()
    }

    /**
     * Puts the developer options on the world. A team never gets any: the
     * options only reach a solo run, and a run they touched is marked.
     */
    private fun applyDev(live: Boolean = false) {
        val solo = playingAs == Role.SOLO && practice == null && devRun
        val d = if (solo && lastDevScenario.bossStage == 0 && lastDevScenario.enemyTrial == null) dev else Dev()
        world.invincible = d.invincible
        if (practice == null) world.spawning = !d.noSpawns && (!solo || lastDevScenario.enemyTrial?.enemyType == null)
        gameSpeed = d.speed
        for (k in 0 until Bestiary.size) {
            val t = d.tweak(k)
            world.devSpeed[k] = t.speed
            world.devHealth[k] = t.health
            world.devDamage[k] = t.damage
        }
        world.devBoss = d.boss
        world.devAllBosses = d.allBosses
        world.devElites = d.elites
        world.devAllow(if (d.off.isEmpty()) null else BooleanArray(Bestiary.size) { it !in d.off })
        if (!solo) return
        if (live && current != Mode.HOME && d.changesTheRun && !cheating) markCheating(true)
    }

    /** Carries on the solo run kept in [slot]: in the shop it stopped at, or from the start. */
    fun continueRun(slot: Int) = onGameThread {
        val saved = saves?.get(slot) ?: return@onGameThread
        if(!canResume(saved.checkpoint)){
            android.os.Handler(android.os.Looper.getMainLooper()).post{
                android.widget.Toast.makeText(context,"This encounter ended. Discard this checkpoint to free its slot.",android.widget.Toast.LENGTH_LONG).show()
            }
            return@onGameThread
        }
        dropCoop()
        world.restore(saved.checkpoint, SystemClock.elapsedRealtimeNanos(),allowArsenal=true) { it == HOST_PLAYER }
        if (world.soloXp == null) hud.notice("Legacy saved campaign · coins retained", SystemClock.uptimeMillis())
        val pilot = world.players
        val frame = pilot.evolution[0]
        if (frame in loadouts) ledger?.state?.value?.let { account ->
            val selected = account.equippedProfile(loadouts, includeGeneralResearch = false)
            pilot.expansionProfiles[0] = pilot.expansionProfiles[0].withSelectedTechnique(frame, selected)
        }
        includeLocalGates()
        world.players.appearance[0] = preferredLook
        soloSlot = slot
        applyDev()
        trackRestored(saved.checkpoint)
        if(saved.checkpoint.campaignId==null&&campaignId!=null){saved.checkpoint.campaignId=campaignId;saves?.write(slot,saved.checkpoint)}
        freshRun()
        if (world.phase == Phase.SHOP) {
            publishShop()
            enter(Mode.SHOP)
        }
    }

    /** Throws away the solo run kept in [slot], from the menu. */
    fun discardSave(slot: Int) {
        saves?.delete(slot)
    }

    fun startCoopHost(link: HostLink, difficulty: Difficulty, players: Int, duel: DuelSetup? = null, choices: List<LobbyChoice> = emptyList(),trainingRoom:Boolean=false) = onGameThread {
        dropCoop()
        becomeRole(Role.HOST)
        duelSetup = duel
        duelFlow.value = duel != null
        if (duel != null) {
            world.startDuel(players, SystemClock.elapsedRealtimeNanos(), duel)
        } else {
            world.reset(players = players, seed = SystemClock.elapsedRealtimeNanos(), difficulty = difficulty)
            if (!trainingRoom) {
                world.enableCoopCampaignSkills()
                world.enableCampaignXp()
            }
            for (p in 0 until players) {
                val choice = choices.getOrNull(p) ?: LobbyChoice()
                world.players.chooseCharacter(p, choice.character, difficulty.bonusHp)
                world.players.missionMask[p] = choice.missionMask and UpgradeOffers.LEGACY_MASK
                if(trainingRoom)continue
                world.players.seedResearch(p,choice.researchSkills)
                world.players.expansionProfiles[p]=choice.expansion
                world.players.applyArsenal(p, choice.equipment, newRun = true, progress = ArsenalRunProgress.EMPTY)
            }
        }
        if(trainingRoom && duel==null) configureTraining(List(players){choices.getOrNull(it)?.preset ?: 0})
        else if(duel==null) includeLocalGates()
        for (p in 0 until players) world.players.appearance[p] = choices.getOrNull(p)?.appearance ?: TankLook()
        for (p in 1 until players) world.remote[p] = true
        host = HostSession(world, link::send).also {
            it.canSendSnapshot=link::canSendSnapshot
            it.lowBandwidth=link::lowBandwidth
            for (p in 1 until players) it.connect(p)
            it.onRequest = ::onPartnerAsk
            it.allowTechnique={current==Mode.PLAYING&&!heldFlow.value&&!duelFlow.value}
            it.onShopChanged = { publishShop(); keep() }
            it.announceStart()
        }
        if(duel==null && !trainingRoom){beginTracked();keep()}
        freshRun()
    }

    /** Host: carries on a saved co-op run. [seated] marks the seats with a phone in them this time. */
    fun continueCoopHost(link: HostLink, saved: Checkpoint, seated: BooleanArray) = onGameThread {
        dropCoop()
        becomeRole(Role.HOST)
        world.restore(saved, SystemClock.elapsedRealtimeNanos()) { it == HOST_PLAYER || seated.getOrElse(it) { false } }
        if (world.xpFor(HOST_PLAYER) == null) hud.notice("Legacy saved campaign · coins retained", SystemClock.uptimeMillis())
        includeLocalGates()
        for (p in 1 until world.playerCount) world.remote[p] = true
        host = HostSession(world, link::send).also {
            it.canSendSnapshot=link::canSendSnapshot
            it.lowBandwidth=link::lowBandwidth
            for (p in 1 until world.playerCount) if (world.players.present[p]) it.connect(p)
            it.onRequest = ::onPartnerAsk
            it.allowTechnique={current==Mode.PLAYING&&!heldFlow.value&&!duelFlow.value}
            it.onShopChanged = { publishShop(); keep() }
            it.announceStart()
        }
        trackRestored(saved)
        keep()
        freshRun()
        if (world.phase == Phase.SHOP) {
            publishShop()
            enter(Mode.SHOP)
        }
    }

    /**
     * Co-op: saves the run for later and ends it for everyone. A joining
     * phone asks the host, who does the saving.
     */
    fun saveForLater() = onGameThread {
        // A duel has nothing to keep.
        if (duelFlow.value || trainingFlow.value || current!=Mode.SHOP) return@onGameThread
        when (playingAs) {
            Role.CLIENT -> client?.action(Wire.SAVE)
            Role.HOST -> saveAndStop()
            Role.SOLO -> saveSolo()
        }
    }

    fun startCoopClient(link: Link, you: Int, players: Int, trainingRoom:Boolean=false, equipment: List<ArsenalLoadout> = emptyList()) = onGameThread {
        dropCoop()
        becomeRole(Role.CLIENT)
        trainingFlow.value=trainingRoom
        if(trainingRoom)excludedCampaign=true
        me = you
        client = ClientSession(you, players, link::send).also { session ->
            session.reset()
            equipment.forEachIndexed { seat, loadout -> session.view.players.arsenalLoadouts[seat] = loadout }
        }
        campaignClient=link
        if(localRunGates()!=0)link.send(Wire.runGates(localRunGates()),false)
        link.send(Wire.action(Wire.JOIN_CAMPAIGN),false)
        link.send(Wire.action(Wire.SHARE_ENCOUNTERS),false)
        freshRun()
    }

    /** Debug builds: plays the joining side against a bot host inside this phone. */
    fun startLoopback() = onGameThread {
        if (!debuggable) return@onGameThread
        dropCoop()
        becomeRole(Role.CLIENT)
        val fake = LoopbackHost(handler, LOOPBACK_DELAY_MS) { bytes -> fromHost(bytes, System.nanoTime()) }
        me = LoopbackHost.YOU
        client = ClientSession(LoopbackHost.YOU, LoopbackHost.PLAYERS, fake.clientLink::send).also { it.reset() }
        loopback = fake
        fake.begin()
        freshRun()
    }

    /** A message from another phone, from any thread. [from] is its player number; the host is 0. */
    fun deliver(from: Int, bytes: ByteArray) {
        val arrived = System.nanoTime()
        handler.post {
            if(playingAs==Role.HOST && Wire.typeOf(bytes)==Wire.ACTION){
                Wire.campaignAction(bytes,from)?.let{campaignPacket(from,it);return@post}
            }
            when (playingAs) {
                Role.HOST -> telemetry.hostSkillPacket(world, from, bytes) { host?.receive(from, bytes, arrived) }
                Role.CLIENT -> fromHost(bytes, arrived)
                Role.SOLO -> Unit
            }
        }
    }

    fun pause() = onGameThread {
        when (playingAs) {
            Role.CLIENT -> if (current == Mode.PLAYING) client?.action(Wire.PAUSE)
            else -> if (current == Mode.PLAYING) enter(Mode.PAUSED)
        }
    }

    fun resume() = onGameThread {
        when (playingAs) {
            Role.CLIENT -> client?.action(Wire.RESUME)
            else -> if (current == Mode.PAUSED && unreachable == 0) {
                restartClock()
                enter(Mode.PLAYING)
            }
        }
    }

    fun playAgain(difficulty: Difficulty) = onGameThread {
        when (playingAs) {
            Role.SOLO -> if(trainingFlow.value)startShowcase(tutorialPresets.first()) else if(devRun){if(devUnlocked)beginSolo(difficulty,withDev=true,character=lastDevScenario.character,scenario=lastDevScenario) else {dropCoop();enter(Mode.HOME)}} else beginSolo(difficulty, character = world.players.character[0], arsenal = world.players.soloArsenal)
            Role.HOST -> if (current == Mode.OVER) host?.markRematchReady(0, legacyOfferMask())
            Role.CLIENT -> if (current == Mode.OVER) client?.action(Wire.RESTART, legacyOfferMask())
        }
    }

    fun leaveRun() = onGameThread {
        dropCoop()
        shards.clear()
        shopFlow.value = null
        enter(Mode.HOME)
    }

    /** Solo: leaves the run on purpose. It goes in the history as left, and its save is thrown away. */
    fun abandonRun() = onGameThread {
        if (playingAs == Role.SOLO && !recorded && !cheating && !excludedCampaign && practice == null) {
            val run = summarize()
            if (run != null && run.seconds >= MIN_RECORDED_SECONDS) {
                recorded = true
                val entry=entryOf(run,left=true)
                campaignId?.let{ledger?.finishCampaign(it,entry)} ?: ledger?.record(entry)
            }
            if (soloSlot > 0) saves?.delete(soloSlot)
            soloSlot = -1
        }
        dropCoop()
        shards.clear()
        shopFlow.value = null
        enter(Mode.HOME)
    }

    fun buy(slot: Int) = onGameThread { buyOffer(slot) }

    fun buyCurrentOffer(quote: CurrentOfferQuote) = onGameThread { buyOffer(quote.slot, quote) }

    private fun buyOffer(slot: Int, quote: CurrentOfferQuote? = null) {
        if (zeroUpgradeTrial || current != Mode.SHOP || (host?.ready ?: 0) and (1 shl HOST_PLAYER) != 0) return
        if (playingAs == Role.CLIENT) {
            // The existing guest protocol carries a slot only. The host cannot
            // validate a guest's displayed quote without a wire revision.
            if (quote != null) return
            if (telemetry.recording) telemetry.guestIntent(client?.latest, "buy", mapOf("slot" to slot))
            pendingShopSound(Sound.BUY);client?.action(Wire.BUY, slot)
        } else {
            val details = if (telemetry.recording && slot in 0 until SHOP_SLOTS) telemetry.card(world, slot) else null
            val bought = if (quote == null) world.shop.buy(world, HOST_PLAYER, slot)
                else world.shop.buyCurrent(world, HOST_PLAYER, quote)
            if (bought) {
                if (details != null) telemetry.emit(world, "purchase", details + ("coins" to world.players.coins[0]))
                shopSound(Sound.BUY);publishShop(); keep()
            }
        }
    }

    fun promoteRank(id: Int, rank: Int, from: CardRarity) = onGameThread {
        if (zeroUpgradeTrial || current != Mode.SHOP || playingAs != Role.SOLO) return@onGameThread
        val cost = if (telemetry.recording) world.shop.promotionPrice(world, HOST_PLAYER, id, rank, from) else null
        if (!world.shop.promote(world, HOST_PLAYER, id, rank, from)) return@onGameThread
        if (cost != null) telemetry.emit(world, "purchase", mapOf(
            "upgrade" to id, "rank" to rank, "promotion" to true, "promotion_from" to from.name, "price" to cost,
            "rarity" to CardRarity.entries[from.ordinal + 1].name,
            "coins" to world.players.coins[HOST_PLAYER]))
        shopSound(Sound.BUY)
        publishShop()
        keep()
    }

    fun buySkill(id:Int) = onGameThread {
        if (zeroUpgradeTrial) return@onGameThread
        if(current!=Mode.SHOP || shopFlow.value?.selfReady==true || (host?.ready ?: 0) and (1 shl HOST_PLAYER)!=0) return@onGameThread
        if (id < 0) return@onGameThread
        if(playingAs==Role.CLIENT) { pendingShopSound(Sound.SKILL)
            if(id>=RunLayers.SIDE_ACTION)client?.action(Wire.BUY_RUN_TRACK+7+(id-RunLayers.SIDE_ACTION)%RunLayers.sideParents.size,(id-RunLayers.SIDE_ACTION)/RunLayers.sideParents.size)
            else if(id>=SkillGraph.COUNT)client?.action(Wire.BUY_RUN_TRACK+RunLayers.track(id).ordinal,RunLayers.expectedRank(id))
            else client?.action(Wire.BUY_SKILL,id) }
        else if(world.shop.buySkill(world,HOST_PLAYER,id)) {
            if (telemetry.recording) telemetry.emit(world, "skill_purchase", mapOf("upgrade" to id, "coins" to world.players.coins[0]))
            shopSound(Sound.SKILL);publishShop();keep()
        }
    }

    fun setCardLocked(slot: Int, locked: Boolean) = onGameThread {
        if (zeroUpgradeTrial) return@onGameThread
        if (current != Mode.SHOP || (host?.ready ?: 0) and (1 shl HOST_PLAYER) != 0) return@onGameThread
        if (playingAs == Role.CLIENT) { pendingShopSound(if(locked)Sound.LOCK else Sound.UNLOCK);client?.action(if (locked) Wire.LOCK_CARD else Wire.UNLOCK_CARD, slot) }
        else if (world.shop.setLocked(world, HOST_PLAYER, slot, locked)) { shopSound(if(locked)Sound.LOCK else Sound.UNLOCK);publishShop(); keep() }
    }

    fun spendRunSkill(id: Int, promote: Boolean) = onGameThread {
        if (current != Mode.SHOP || id !in 0 until Upgrades.count) return@onGameThread
        val shop = shopFlow.value ?: return@onGameThread
        if (shop.runLevel == null) return@onGameThread
        if (playingAs == Role.CLIENT) {
            telemetry.guestSkillAttempt(client?.latest, me, id, promote)
            if (!shop.selfReady && shop.skillPoints > 0) client?.spendXp(id, promote, shop.stage, shop.skillPoints)
            return@onGameThread
        }
        var changed = false
        telemetry.observeSkill(world, HOST_PLAYER, id, promote, "local",
            packetRejection = "ready".takeIf { shop.selfReady }) {
            if (!shop.selfReady) {
                changed = if (promote) world.shop.promoteXpRank(world, id) else world.shop.buyXpRank(world, id)
            }
        }
        if (changed) {
            keep()
            publishShop()
        }
    }

    fun pickPerk(reward: Int) = onGameThread {
        if (zeroUpgradeTrial) return@onGameThread
        if (current != Mode.SHOP) return@onGameThread
        val offer=shopFlow.value?.perkOffers?.firstOrNull { it.id==reward } ?: return@onGameThread
        val sound=if(offer.evolution!=null)Sound.EVOLVE else Sound.SKILL
        if (playingAs == Role.CLIENT) { pendingShopSound(sound);client?.action(Wire.PERK, reward) }
        else if (world.shop.pickReward(world, HOST_PLAYER, reward)) {
            if (telemetry.recording) telemetry.emit(world, "reward_selected", mapOf("reward" to reward, "frame" to world.players.evolution[0].name))
            shopSound(sound);publishShop(); keep()
        }
    }

    fun heal() = onGameThread {
        if (zeroUpgradeTrial) return@onGameThread
        if (current != Mode.SHOP || (host?.ready ?: 0) and (1 shl HOST_PLAYER) != 0) return@onGameThread
        if (playingAs == Role.CLIENT) { pendingShopSound(Sound.HEAL);client?.action(Wire.HEAL) }
        else {
            val oldHp = world.players.hp[0]
            val oldCoins = world.players.coins[0]
            if (world.shop.heal(world, HOST_PLAYER)) {
                if (telemetry.recording) telemetry.emit(world, "heal", mapOf(
                    "amount" to world.players.hp[0] - oldHp, "cost" to oldCoins - world.players.coins[0],
                ))
                shopSound(Sound.HEAL);publishShop(); keep()
            }
        }
    }

    fun reroll() = onGameThread {
        if (zeroUpgradeTrial) return@onGameThread
        if (current != Mode.SHOP || (host?.ready ?: 0) and (1 shl HOST_PLAYER) != 0) return@onGameThread
        if (playingAs == Role.CLIENT) {
            telemetry.guestIntent(client?.latest, "reroll")
            pendingShopSound(Sound.REROLL);client?.action(Wire.REROLL)
        } else {
            val coins = world.players.coins[0]
            if (world.shop.reroll(world, HOST_PLAYER)) {
                if (telemetry.recording) telemetry.emit(world, "reroll", mapOf("cost" to coins - world.players.coins[0]))
                shopSound(Sound.REROLL);publishShop(); keep()
            }
        }
    }

    /** Alone this starts the next stage; in co-op it marks this player ready. */
    fun nextStage() = startStageWithContract(null)

    fun startStageWithContract(contract: StageContract?) = onGameThread {
        if (current != Mode.SHOP) return@onGameThread
        if (contract != null && when (playingAs) {
                Role.SOLO -> !contractAvailable()
                Role.HOST -> !world.coopContractsAllowed || !contractAvailable()
                Role.CLIENT -> shopFlow.value?.contractDifficulty == null
            }) return@onGameThread
        when (playingAs) {
            Role.SOLO -> {
                if (world.shop.perkPending(HOST_PLAYER)) return@onGameThread
                if (world.rehearsalBossStage > 0) {
                    world.advanceBossRehearsal()
                    if (world.phase == Phase.SHOP) {
                        publishShop()
                        return@onGameThread
                    }
                } else {
                    world.nextStage()
                    world.soloContract = contract
                    if (contract != null) keep()
                }
                restartClock()
                enter(Mode.PLAYING)
            }
            Role.HOST -> {
                host?.let {
                    val selection = contract?.id ?: if (it.ready and (1 shl HOST_PLAYER) != 0) -1 else 0
                    it.setReadyForStage(HOST_PLAYER, world.stage, selection)
                }
                publishShop()
            }
            Role.CLIENT -> shopFlow.value?.let { shop ->
                val selection = contract?.id ?: if (shop.selfReady) -1 else 0
                client?.readyForStage(shop.stage, selection)
            }
        }
    }

    private fun contractAvailable(): Boolean = campaignId != null && !excludedCampaign && !cheating &&
        !devRun && practice == null && !world.duel.on && world.rehearsalBossStage == 0 &&
        StageContract.offered(world.stage + 1)

    /** A phone dropped out mid-game ([player] 0 on a joining phone means the host). */
    fun linkLost(player: Int) = onGameThread {
        unreachable = unreachable or (1 shl player)
        if(playingAs==Role.HOST && decisionTeam and (1 shl player)!=0)resolveDefeat()
        host?.disconnect(player)
        if (playingAs == Role.HOST && current == Mode.PLAYING) enter(Mode.PAUSED)
        heldFlow.value = playingAs == Role.HOST
    }

    fun linkRestored(player: Int) = onGameThread {
        unreachable = unreachable and (1 shl player).inv()
        host?.connect(player)
        if (playingAs == Role.HOST) heldFlow.value = unreachable != 0
    }

    /** Host: a phone that is not coming back. Its player leaves the run; the rest go on. */
    fun dropPlayer(player: Int) = onGameThread {
        if(playingAs==Role.HOST && decisionTeam and (1 shl player)!=0){unreachable=unreachable or (1 shl player);resolveDefeat()}
        unreachable = unreachable and (1 shl player).inv()
        host?.disconnect(player)
        world.removePlayer(player)
        heldFlow.value = unreachable != 0
        if (current == Mode.SHOP) publishShop()
    }

    /** The host left, or this phone is the last one in the game. */
    fun partnerGone() = onGameThread {
        if (playingAs == Role.SOLO) return@onGameThread
        dropCoop()
        shards.clear()
        shopFlow.value = null
        enter(Mode.HOME)
    }

    /** The link to [player] (0 on a joining phone means the host) got faster or was just made. */
    fun setLinkQuality(player: Int, quality: Int) {
        if (player in 0 until MAX_PLAYERS) linkQuality[player] = quality
    }

    /** The link to [player] now goes straight over the local network, or no longer does. */
    fun setDirect(player: Int, on: Boolean) {
        if (player in 0 until MAX_PLAYERS) direct[player] = on
    }

    /** For the readout: 4 for a direct link, otherwise what Nearby reported. */
    private fun qualityOf(player: Int) = if (direct[player]) 4 else linkQuality[player]

    fun menuSound() = onGameThread { if(sfx.uiEnabled) sfx.play(Sound.MENU,SystemClock.uptimeMillis(),55L,.75f) }

    private fun shopSound(sound: Sound) { if(sfx.uiEnabled) sfx.play(sound,SystemClock.uptimeMillis(),60L,.9f) }
    private fun pendingShopSound(sound: Sound) { shopSoundPending=sound;shopSoundAt=SystemClock.uptimeMillis();shopSound(Sound.MENU) }

    fun applySettings(s: Settings) {
        preferredCharacter = s.tankClass
        preferredLook = s.tankLook
        loadouts = s.tankLoadouts
        controller.leftHanded = s.leftHanded
        controller.setFollow(s.followStick)
        controller.stickRadiusDp = s.stickSize.radiusDp
        haptics.enabled = s.vibration
        haptics.shots = s.shotVibration
        sfx.enabled = s.sound
        sfx.master = s.soundVolume / 100f
        sfx.uiEnabled = s.menuSounds
        handler.post {
            renderer.stickRadius = controller.stickRadius
            renderer.showStats = s.showStats
            renderer.zoom = s.cameraZoom
            renderTarget=s.fpsLimit.fps
            renderer.reducedFinishes=s.effectsQuality.label=="Low"
            renderer.effectsQuality=s.effectsQuality
            renderer.cosmeticParticles=s.cosmeticParticles
            motionFeedback = s.screenShake && !renderer.reducedFinishes
            renderer.gridStep=s.effectsQuality.gridStep
            shards.limit=s.effectsQuality.particles
            renderPacer.reset()
            requestSurfaceRate()
            hud.showLink = s.showLink
            breakEvery = s.breakEvery
            devUnlocked=BuildConfig.DEBUG && s.devUnlocked
            dev = if(devUnlocked)s.dev else Dev()
            applyDev(live = true)
            if(current==Mode.SHOP&&devRun&&playingAs==Role.SOLO)publishShop()
        }
    }

    fun setResumed(value: Boolean) {
        resumed = value
        if (!value) handler.post { flushLog() }
        updateRunning()
    }

    private fun requestSurfaceRate(){
        if(Build.VERSION.SDK_INT>=30) synchronized(surfaceLock){
            if(surfaceLive && holder.surface.isValid)runCatching{
                // 0 lets the display choose; native mode explicitly requests its highest advertised mode.
                val rate=if(renderTarget==0)display?.supportedModes?.maxOfOrNull{it.refreshRate} ?: 0f else renderTarget.toFloat()
                holder.surface.setFrameRate(rate,android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        synchronized(surfaceLock) { surfaceLive = true }
        handler.post { requestSurfaceRate() }
        updateRunning()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        fit()
        // A new surface needs its blank home frame drawn again.
        handler.post { wake(redraw = true) }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // Taking the lock waits out a frame that is still drawing.
        synchronized(surfaceLock) { surfaceLive = false }
        updateRunning()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
        onGameThread { telemetry.finish("exit") }
        thread.quitSafely()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        synchronized(surfaceLock) { renderer.palette = paletteFor(newConfig) }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (Build.VERSION.SDK_INT >= 29) {
            // Keeps a thumb that starts at the screen edge from triggering Back.
            // The system honours at most 200 dp of height per edge.
            val strip = (EDGE_STRIP_DP * density).toInt()
            val tall = (200 * density).toInt()
            systemGestureExclusionRects = listOf(
                Rect(0, height - tall, strip, height),
                Rect(width - strip, height - tall, width, height),
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        controller.onTouch(event)
        return true
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        // At home nothing moves: draw the blank ground once and stop asking for frames until a run starts.
        if (current == Mode.HOME && homeDrawn) {
            idle = true
            return
        }
        choreographer.postFrameCallback(this)
        val now = SystemClock.uptimeMillis()
        val nowNanos = System.nanoTime()

        val elapsed = if (lastFrameNanos == 0L) STEP_NANOS else frameTimeNanos - lastFrameNanos
        lastFrameNanos = frameTimeNanos
        // After a stall, catching up on every missed step would only stall again.
        val usable = elapsed.coerceAtMost(MAX_CATCH_UP_NANOS)
        trackUsage(usable)

        controller.read(inputs[0], moveView, aimView, now)
        gamepad.apply(inputs[0])
        val manualActivity=kotlin.math.abs(inputs[0].moveX)+kotlin.math.abs(inputs[0].moveY)>.08f || inputs[0].fire || inputs[0].ability
        val c = client
        autopilot?.drive(if (playingAs == Role.CLIENT && c != null) c.view else world, me, inputs[0])
        val localView=if(playingAs==Role.CLIENT&&c!=null)c.view else world
        val frame=if(playingAs==Role.CLIENT)c?.latest?.evolution?.get(me)?:localView.players.evolution[me] else localView.players.evolution[me]
        if(battleFrameFlow.value!=frame){battleFrameFlow.value=frame}
        val top=if(playingAs==Role.CLIENT)c?.latest else null
        val pl=localView.players
        val rank=top?.techniqueRank?.get(me)?:pl.techniqueRank(me)
        val active=top?.techniqueActive?.get(me)?:pl.techniqueActive[me]
        val cooldown=top?.techniqueCooldown?.get(me)?:pl.techniqueCooldown[me]
        val choice=top?.abilityChoice?.get(me) ?: pl.expansionProfiles[me].choice(frame)
        val blocked=techniqueBlock(
            Techniques.of(frame,choice).kind, top?.hp?.get(me) ?: pl.hp[me],
            top?.maxHp?.get(me) ?: pl.maxHp[me], top?.stun?.get(me) ?: pl.stun[me])
        techniqueFlow.value=TechniqueView(rank,(active+TICK_HZ-1)/TICK_HZ,(cooldown+TICK_HZ-1)/TICK_HZ,choice,blocked,top?.droneCommand?.get(me) ?: pl.expansionProfiles[me].droneCommand(frame))
        if(current==Mode.PLAYING&&playingAs==Role.CLIENT&&rank>0&&active>0&&!inputs[0].fire&&
            Techniques.of(frame,choice).kind==TechniqueKind.AUTO_AIM)
            localView.assistAim(me,inputs[0],top?.range?.get(me)?:pl.range(me),replica=true)
        val localBook=ledger?.state?.value?.campaign
        if(playingAs!=Role.CLIENT){
            for(slot in world.players.finishes[0].indices)world.players.finishes[0][slot]=localBook?.selected(slot)?:-1
        }else if(top!=null && nowNanos>=lastFinishSync){
            lastFinishSync=nowNanos+1_000_000_000L
            val ids=top.finishes[me]
            if(ids.indices.any{ids[it]!=(localBook?.selected(it)?:-1)})
                campaignClient?.send(Wire.finishSelection(IntArray(ids.size){localBook?.selected(it)?:-1}),false)
        }
        val simStart = System.nanoTime()
        val shown: World
        if (playingAs == Role.CLIENT && c != null) {
            loopback?.frame(usable, nowNanos)
            if(campaignId==null && current==Mode.PLAYING && nowNanos>=nextCapabilityAt && !duelFlow.value){
                nextCapabilityAt=nowNanos+3_000_000_000L
                campaignClient?.send(Wire.action(Wire.JOIN_CAMPAIGN),false)
                campaignClient?.send(Wire.action(Wire.SHARE_ENCOUNTERS),false)
            }
            val snapshot = c.latest
            if (snapshot != null) {
                pendingGuestTelemetry?.let { msg ->
                    pendingGuestTelemetry = null
                    if (!snapshot.duel) telemetry.beginGuest(msg.id.takeUnless { it == unrankedCheckpoint },
                        msg.value == 1, snapshot, me, c.view, excludedCampaign)
                }
                if (telemetry.recording) telemetry.guest(snapshot, me, inputs[0])
            }
            followHost(c)
            if (current == Mode.PLAYING) {
                pendingNanos += usable
                while (pendingNanos >= STEP_NANOS) {
                    c.tick(inputs[0], nowNanos)
                    pendingNanos -= STEP_NANOS
                }
            } else {
                pendingNanos = 0
                c.idlePulse(nowNanos)
            }
            c.frame(nowNanos)
            react(c.view.events, now)
            hud.link(c.roundTripMillis, qualityOf(0))
            hud.score(c.latest?.let { clientScore(it, me) } ?: 0)
            hud.surge(c.latest?.surge?.get(me) ?: 0)
            shown = c.view
        } else {
            val h = host
            if (current == Mode.PLAYING) {
                // A ranked checkpoint is spent when the wave starts. A completed shop is still resumable.
                val id=campaignId
                if(id!=null && !excludedCampaign && world.phase==Phase.FIGHT && world.stage!=lockedCombatStage){
                    if(ledger?.freezeCampaign(id,world.stage)==true)lockedCombatStage=world.stage
                }
                stress?.apply(world, inputs[0])
                pendingNanos += if (gameSpeed == 1f) usable else (usable * gameSpeed).toLong()
                while (pendingNanos >= STEP_NANOS) {
                    if (h != null) for (p in 1 until world.playerCount) inputs[p].copyFrom(h.remoteInput(p, nowNanos))
                    if(campaignId!=null)participation.step(world,inputs,manualActivity,unreachable)
                    if (telemetry.recording) {
                        val before = System.nanoTime()
                        world.step(inputs)
                        telemetry.step(world, inputs[0], System.nanoTime() - before,
                            excludedCampaign || devRun || cheating || autopilot != null || stress != null)
                    } else world.step(inputs)
                    practice?.update(world, inputs[0])
                    pendingNanos -= STEP_NANOS
                }
                if (practice != null) publishTutorial()
            }
            if (h != null) {
                if (current == Mode.SHOP && h.allReady()) {
                    // What everyone bought is in now; this is where a saved run picks up.
                    keep()
                    h.advanceReadyStage()
                    if (world.stageContracts.any { it != null }) keep()
                    restartClock()
                    enter(Mode.PLAYING)
                } else if (current == Mode.SHOP && h.ready != publishedReady) {
                    publishShop()
                } else if (current == Mode.OVER) {
                    if (decisionFlow.value==null && unreachable == 0 && h.allRematchReady()) restartHost()
                    else {
                        var present = 0
                        for (p in 0 until world.playerCount) if (world.players.present[p]) present = present or (1 shl p)
                        publishRematch(h.ready, present)
                    }
                }
                h.collect(world.events)
            }
            telemetry.events(world)
            react(world.events, now)
            if(current==Mode.PLAYING && practice==null){
                if(world.phase==Phase.OVER)handleTerminal()
                else if(world.phase==Phase.SHOP)handleShop()
            }
            h?.pump(nowNanos, current == Mode.PAUSED, unreachable != 0, breaking)
            if (h == null) hud.link(-1, -1) else showWorstLink(h)
            hud.score(world.score(me))
            hud.surge((world.players.surge[me] + TICK_HZ - 1) / TICK_HZ)
            shown = world
        }
        // A few times a second is plenty to notice what has come into the arena.
        if (current == Mode.PLAYING && practice == null && !cheating && ++scanFrames % SCAN_EVERY_FRAMES == 0) {
            val en = shown.enemies
            for (i in 0 until en.count) tally.see(en.type[i], shown.stage)
            if(!(if(playingAs==Role.CLIENT)client?.latest?.duel==true else shown.duel.on)){
                val snap=if(playingAs==Role.CLIENT)client?.latest else null
                tally.discover(snap?.evolution?.get(me)?:shown.players.evolution[me],if(snap==null)shown.players.levels[me] else null,snap?.perks?.get(me)?:shown.players.perks[me])
            }
        }
        if(current==Mode.PLAYING) combatAudio(shown,now)
        shards.update(usable / 1e9f)
        val blend = if (playingAs != Role.CLIENT && current == Mode.PLAYING) pendingNanos.toFloat() / STEP_NANOS else 1f
        val drawStart = System.nanoTime()
        // Menus do not need a continuously redrawn world. Network and sim work above
        // still run on every callback, regardless of the presentation rate.
        val drawTarget=if(current==Mode.PLAYING)renderTarget else 20
        val drawNow=renderPacer.due(frameTimeNanos,drawTarget,lastDrawMode!=current || (current==Mode.HOME&&!homeDrawn))
        if(drawNow) synchronized(surfaceLock) {
            if (!surfaceLive) return
            val canvas = holder.lockHardwareCanvas() ?: return
            try {
                if (current == Mode.HOME) {
                    canvas.drawColor(renderer.palette.ground)
                    homeDrawn = true
                } else {
                    homeDrawn = false
                    val pl = shown.players
                    viewport.followLocal(canvas.width, canvas.height, if (practice != null) 1f else renderer.zoom,
                        pl.prevX[me] + (pl.x[me]-pl.prevX[me])*blend, pl.prevY[me] + (pl.y[me]-pl.prevY[me])*blend, shown.playerCount > 1)
                    // A player's chosen zoom is stable even when the team separates.
                    // Off-screen teammates get colored edge markers in Renderer.
                    renderer.names = names
                    val aiming = current == Mode.PLAYING &&
                        (inputs[0].aimX * inputs[0].aimX + inputs[0].aimY * inputs[0].aimY > .0001f)
                    val remainingImpact = if (motionFeedback && current == Mode.PLAYING) (impactUntil - now).coerceIn(0L, 160L) else 0L
                    canvas.save()
                    if (remainingImpact > 0) {
                        val shift = remainingImpact * .018f
                        canvas.translate(if (remainingImpact / 18 % 2 == 0L) shift else -shift, shift * .45f)
                    }
                    renderer.draw(canvas, shown, blend, viewport, shards, moveView, aimView, me,
                        frameTimeNanos = frameTimeNanos, localAiming = aiming,
                        weaponSnapshot = if (playingAs == Role.CLIENT) c?.latest else null)
                    canvas.restore()
                    if (inEnemyTrial && shown.enemyAiDiagnosticsEnabled) enemyAiOverlay.draw(canvas, shown, viewport)
                    val inset = cutout
                    hud.names = names
                    hud.draw(canvas, shown, renderer.palette, inset.left, inset.top, inset.right, me, now, if (playingAs == Role.CLIENT) c?.latest else null)
                }
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
            lastDrawMode=current
        }

        if (playingAs != Role.SOLO && nowNanos >= nextNetLog) {
            nextNetLog = nowNanos + NET_LOG_NANOS
            logNet()
        }

        if (drawNow && stats.record(renderPacer.drawnIntervalNanos, drawStart - simStart, System.nanoTime() - drawStart)) {
            renderer.setStats(stats, shown.enemies.count, shown.bullets.count)
            if (inEnemyTrial && shown.enemyAiDiagnosticsEnabled) {
                val ai = shown.enemyAiMetrics()
                enemyTrialReadout.value = "Decisions ${ai.decisions} · Checks ${ai.projectileChecks} · " +
                    "Dodges ${ai.dodges}/${ai.dodgeAttempts} · Interceptions ${ai.interceptions}/${ai.interceptionAttempts}\n" +
                    "Hits ${ai.hostileHits}/${ai.hostileShots} · Tactical CPU ${ai.tacticalNanos / 1_000_000} ms " +
                    "· Frame ${stats.frameMs.toInt()} ms"
            }
            if (debuggable && ++statWindows % LOG_EVERY_WINDOWS == 0) {
                Log.d(TAG, "fps=${stats.fps} frame=${stats.frameMs} worst=${stats.worstMs} sim=${stats.simMs} draw=${stats.drawMs} enemies=${shown.enemies.count} stage=${shown.stage} mode=$current role=$playingAs")
            }
        }
    }

    /** Host: takes a checkpoint of the run as it is now and hands it on to be stored. */
    private fun keep() {
        if(trainingFlow.value)return
        when (playingAs) {
            Role.HOST -> {
                val cp = trackedCheckpoint()
                checkpoint = cp
                if (onCheckpoint?.invoke(cp) == true) telemetry.emit(world, "checkpoint")
            }
            // Alone the run keeps itself in its slot, so it outlives the app being closed.
            Role.SOLO -> if (soloSlot > 0) saves?.let {
                it.write(soloSlot, trackedCheckpoint())
                telemetry.emit(world, "checkpoint_queued")
            }
            Role.CLIENT -> Unit
        }
    }

    /** Solo: stops here and goes home; the run waits in its slot at the shop it last passed. */
    private fun saveSolo() {
        if (world.phase == Phase.SHOP) keep()
        telemetry.finish("save_exit")
        soloSlot = -1
        shards.clear()
        shopFlow.value = null
        statsFlow.value = null
        enter(Mode.HOME)
    }

    private fun flushLog() {
        commitEncounters()
        // Practice and developer runs leave no trace in the logbook.
        if (practice != null || cheating || devRun || excludedCampaign || ledger?.state?.value?.let{it.infiniteGold||it.infiniteGems}==true || campaignId?.let{ledger?.state?.value?.campaign?.unranked(it)}==true) tally.clear() else ledger?.merge(tally)
    }

    /** Writes a finished run into the ledger once, and hands the end screen its summary. */
    private fun finishRun(run: RunSummary) {
        val duel = run.duel
        if (duel != null) {
            // A duel is a match, not a run: it counts for the achievements and nothing else.
            if (!recorded) {
                recorded = true
                ledger?.recordDuel(duel.won)
            }
            summaryFlow.value = run
            return
        }
        if (recorded) return
        if (cheating || devRun || excludedCampaign || ledger?.state?.value?.let{it.infiniteGold||it.infiniteGems}==true) {
            summaryFlow.value = run
            return
        }
        val id=campaignId
        if(id!=null && ledger?.state?.value?.campaign?.let{it.unranked(id)||it.completed(id)}==true){
            if(ledger?.state?.value?.campaign?.open(id)==true)ledger?.finishCampaign(id,entryOf(run,left=false))
            recorded=true;tally.clear();if(summaryFlow.value==null)summaryFlow.value=run;return
        }
        val by = Cause.type(run.killedBy)
        val entry=entryOf(run,left=false)
        val research=ledger?.state?.value?.campaignGold(entry) ?: 0
        val gems=ledger?.state?.value?.campaignGems(entry) ?: 0
        val frame=if(playingAs==Role.CLIENT)client?.latest?.evolution?.get(me) else world.players.evolution[me]
        val resultStore=ledger
        val best=if(id!=null && resultStore!=null){
            resultStore.finishCampaign(id,entry,tally,by,localReceipt,
                if(playingAs==Role.CLIENT)lastGuestLog else encounters.report(id), finalFrame=frame,
                equipmentXpPercent=if(run.players == 1) world.players.equipmentExperience(me) else 0){isBest,xp->
                // The callback also runs if the disk write succeeds on a later retry.
                handler.post{if(campaignId==id)summaryFlow.value=run.withBest(isBest,research,gems,xp)}
            }
        } else ledger?.record(entry) ?: false
        if(id!=null&&ledger?.state?.value?.campaign?.completed(id)!=true){
            eligibilityFlow.value="Could not write result · retrying storage"
            handler.postDelayed({if(campaignId==id)eligibilityFlow.value=
                if(ledger?.state?.value?.campaign?.completed(id)==true)"Result saved" else "Result could not be saved"},8500L)
            summaryFlow.value=run;return
        }
        recorded=true
        if(id==null){if(by>=0)tally.slain(by,run.stage);flushLog()}else tally.clear()
        if(id==null)summaryFlow.value=run.withBest(best,research,gems)
    }

    private fun entryOf(run: RunSummary, left: Boolean): RunEntry {
        val you = run.you
        return RunEntry(
            endedAt = System.currentTimeMillis(),
            difficulty = run.difficulty,
            stage = run.stage,
            seconds = run.seconds,
            score = run.score,
            kills = run.kills,
            coins = run.coins,
            bosses = run.bosses,
            players = run.players,
            killedBy = run.killedBy,
            left = left,
            damage = you?.damage ?: 0,
            shots = you?.shots ?: 0,
            hitsTaken = you?.hitsTaken ?: 0,
            downed = you?.downed ?: 0,
            revives = you?.revives ?: 0,
            upgrades = you?.upgrades ?: 0,
            won = run.won,
        )
    }

    private val stageNow get() = if (playingAs == Role.CLIENT) client?.view?.stage ?: 1 else world.stage

    /** Host: in the shop the run is kept as it is; mid-stage, as it was when that stage's shop closed. */
    private fun saveAndStop() {
        if(trainingFlow.value)return
        if (playingAs != Role.HOST || world.phase!=Phase.SHOP || current!=Mode.SHOP) return
        keep()
        val cp = checkpoint ?: trackedCheckpoint()
        if(onCheckpoint?.invoke(cp)==false){return}
        telemetry.finish("save_exit")
        onSaved?.invoke(cp)
        dropCoop()
        shards.clear()
        shopFlow.value = null
        statsFlow.value = null
        enter(Mode.HOME)
    }

    /** Everyone's statistics so far, from the host's world or, on a joining phone, its newest snapshot. */
    private fun summarize(): RunSummary? {
        val c = client
        val known = names
        if (playingAs == Role.CLIENT) {
            val s = c?.latest ?: return null
            if (s.duel) {
                val rows = (0 until s.playerCount).filter { s.present and (1 shl it) != 0 }
                return duelSummary(s.duelChampion, s.duelRound, rows, { s.duelWins[it] }, known, s.tick / TICK_HZ)
            }
            val team = (0 until s.playerCount).map { p ->
                PlayerStats(
                    score = clientScore(s, p),
                    name = known.getOrNull(p) ?: "Player ${p + 1}",
                    you = p == me,
                    present = s.present and (1 shl p) != 0,
                    kills = s.kills[p],
                    damage = s.dealt[p],
                    shots = s.fired[p],
                    coins = s.earned[p],
                    hitsTaken = s.taken[p],
                    downed = s.downs[p],
                    revives = s.revived[p],
                    upgrades = s.bought[p],
                )
            }
            val cleared = if (s.phase == Phase.SHOP) s.stage else s.stage - 1
            val breakdown = Scoring.breakdown(s.difficulty, s.tick / TICK_HZ, cleared, s.bossesDown, s.points[me], s.bought[me], s.revived[me])
            return RunSummary(
                s.tick / TICK_HZ, s.stage, s.kills[me], s.earned[me], s.difficulty, Integer.bitCount(s.present), s.bossesDown, team,
                score = breakdown.total, breakdown = breakdown, killedBy = s.killedBy[me],
                perks = perkNames(s.perks[me]), won = s.victory, skillNodes=s.skillNodes[me], coinsInHand=s.coins[me],
            )
        }
        val pl = world.players
        if (world.duel.on) {
            val rows = (0 until world.playerCount).filter { pl.present[it] }
            return duelSummary(world.duel.champion, world.duel.round, rows, { world.duel.wins[it] }, known, world.tick / TICK_HZ)
        }
        val team = (0 until world.playerCount).map { p ->
            PlayerStats(
                score = world.score(p),
                name = if (world.playerCount == 1) "You" else known.getOrNull(p) ?: "Player ${p + 1}",
                you = p == me,
                present = pl.present[p],
                kills = pl.kills[p],
                damage = pl.dealt[p].toInt(),
                shots = pl.fired[p],
                coins = pl.earned[p],
                hitsTaken = pl.taken[p],
                downed = pl.downs[p],
                revives = pl.revived[p],
                upgrades = pl.bought(p),
            )
        }
        val breakdown = Scoring.breakdown(
            world.difficulty, world.tick / TICK_HZ, world.stagesCleared, world.bossesDown, pl.points[me], pl.bought(me), pl.revived[me],
        )
        return RunSummary(
            world.tick / TICK_HZ, world.stage, pl.kills[me], pl.earned[me], world.difficulty, world.presentCount(), world.bossesDown, team,
            score = breakdown.total, breakdown = breakdown, killedBy = pl.killedBy[me],
            perks = perkNames(pl.perks[me]), won = world.victory, skillNodes=pl.skillMask(me), coinsInHand=pl.coins[me],
            arsenal = world.shop.arsenalRunSummary(world, me),
        )
    }

    /** The end card for a duel: who took it and the rounds each player won. */
    private fun duelSummary(champion: Int, rounds: Int, rows: List<Int>, winsOf: (Int) -> Int, known: List<String>, seconds: Int): RunSummary {
        val nameOf = { p: Int -> if (p == me) "You" else known.getOrNull(p) ?: "Player ${p + 1}" }
        val duel = DuelResult(
            won = champion == me,
            champion = if (champion < 0) "" else nameOf(champion),
            rounds = rounds,
            wins = rows.map { nameOf(it) to winsOf(it) },
        )
        return RunSummary(seconds, 1, 0, 0, Difficulty.NORMAL, rows.size, duel = duel)
    }

    private fun perkNames(mask: Int) = (0 until Perks.count).filter { mask shr it and 1 != 0 }.map { Perks.of(it).name }

    /** Player [p]'s score from the newest snapshot; the host works it out from its own world. */
    private fun clientScore(s: Snapshot, p: Int): Int {
        val cleared = if (s.phase == Phase.SHOP) s.stage else s.stage - 1
        return Scoring.total(s.difficulty, s.tick / TICK_HZ, cleared, s.bossesDown, s.points[p], s.bought[p], s.revived[p])
    }

    private fun combatAudio(shown: World,now: Long) {
        val snap=if(playingAs==Role.CLIENT) client?.latest else null
        val surge=snap?.surge?.get(me) ?: shown.players.surge[me]
        if(surge>0 && lastSurgeSound==0) sfx.play(Sound.SURGE,now,400L,.9f)
        lastSurgeSound=surge
        val warn=shown.core.strike==CoreFight.STRIKE_WARN || shown.core.hazards.warning>0
        if(warn && !lastWarning) sfx.play(Sound.WARNING,now,300L,.85f)
        lastWarning=warn
        val hp = shown.players.hp[me]
        val criticalHull = hp > 0 && hp * 4 <= shown.players.maxHp[me]
        if (criticalHull && !lowHull) sfx.play(Sound.LOW_HULL, now, 1200L, .64f)
        lowHull = criticalHull
        val drones=shown.droneWing.count(me)
        if(drones>lastDroneCount) sfx.play(Sound.DRONE,now,250L,.45f)
        lastDroneCount=drones
        val hits=snap?.fired?.get(me) ?: shown.players.fired[me]
        val damage=snap?.dealt?.get(me)?.toFloat() ?: shown.players.dealt[me]
        if(shown.players.evolution[me].drones && hits>lastDroneHits) sfx.play(Sound.DRONE,now,120L,.8f)
        if(shown.players.evolution[me].melee && damage>lastRamDamage) sfx.play(Sound.RAM,now,150L,.85f)
        lastDroneHits=hits;lastRamDamage=damage
    }

    /** Turns what happened this frame into shards, haptics and menu changes, then forgets it. */
    private fun react(ev: Events, now: Long) {
        val shown = if (playingAs == Role.CLIENT) client?.view ?: world else world
        renderer.bindArsenal(shown)
        for (i in 0 until ev.count) {
            if (ev.kind[i]==Events.PLAYER_HIT && ev.ref[i]==1 && ev.who[i] in 0 until shown.playerCount)
                renderer.incomingContact(ev.who[i],ev.x[i],ev.y[i],shown.tick)
            val visual=when(ev.kind[i]){
                Events.SHOT->FinishSlot.MUZZLE
                Events.ENEMY_HIT->FinishSlot.HIT
                Events.DRONE_LAUNCH->FinishSlot.DRONE
                Events.ENEMY_KILLED->FinishSlot.BREAK
                else->null
            }
            if(visual!=null){
                val owner=when(visual){FinishSlot.HIT->ev.ref[i]-1;FinishSlot.BREAK->ev.owner[i];else->ev.who[i]}
                if(owner in 0 until shown.playerCount){
                val id=shown.players.finishes[owner][visual.ordinal]
                if (visual == FinishSlot.DRONE) {
                    renderer.noteLaunch(owner, shown.tick, shown.players.aimX[owner], shown.players.aimY[owner])
                }
                if(visual==FinishSlot.MUZZLE){
                    renderer.noteLaunch(owner, shown.tick, ev.dx[i], ev.dy[i])
                    val remote=if(playingAs==Role.CLIENT)client?.latest else null
                    val frame=remote?.evolution?.get(owner)?:shown.players.evolution[owner]
                    val barrels=remote?.volley?.get(owner)?:shown.players.volley(owner)
                    val radius=remote?.bulletRadius?.get(owner)?:shown.players.bulletRadius(owner)
                    val mounts=TankWeaponGeometry.projectileMounts(frame,barrels,radius)
                    for(k in mounts.indices){
                        if (ev.ref[i] != 0 && ev.ref[i] != k + 1) continue
                        val m = mounts[k]
                        renderer.muzzle(m,shown.tick,owner,id,frame)
                    }
                }else if(visual==FinishSlot.DRONE){
                    val dx=ev.x[i]-shown.players.x[owner]
                    val dy=ev.y[i]-shown.players.y[owner]
                    val direction=Math.toDegrees(kotlin.math.atan2(dy,dx).toDouble()).toFloat()
                    renderer.cosmeticEvent(visual,ev.x[i],ev.y[i],shown.tick,owner,id,direction,
                        frame=shown.players.evolution[owner])
                }else renderer.cosmeticEvent(visual,ev.x[i],ev.y[i],shown.tick,owner,id,
                    frame=shown.players.evolution[owner],projectile=ev.angle[i]<1.5f)
                }
            }
            when (ev.kind[i]) {
                Events.SHOT -> if (ev.who[i] == me) {
                    haptics.shot(now)
                    val frame=if(playingAs==Role.CLIENT) client?.latest?.evolution?.get(me) ?: TankEvolution.BASIC else world.players.evolution[me]
                    sfx.play(Synth.weapon(frame), now, 65L, .72f)
                }
                Events.ENEMY_HIT -> if (playingAs == Role.SOLO &&
                    (ev.angle[i] == 1f || ev.angle[i] == Events.CONTACT_HIT_CUE + 1f) && ev.ref[i] == me + 1) {
                    sfx.play(Sound.CRITICAL, now, 95L, .75f)
                    if (motionFeedback) impactUntil = maxOf(impactUntil, now + 65)
                } else sfx.play(Sound.HIT, now, 60L, .50f)
                Events.COIN -> if (ev.who[i] == me) sfx.play(Sound.COIN, now, 35L, 0.8f)
                Events.STAGE_CLEAR -> sfx.play(Sound.CLEAR, now)
                Events.ENEMY_KILLED, Events.ENEMY_GONE -> {
                    val type = ev.who[i]
                    if (type !in 0 until Bestiary.size) continue
                    val def = Bestiary.of(type)
                    if(ev.kind[i]==Events.ENEMY_KILLED && !def.boss) sfx.play(Sound.KILL, now, 65L, .65f)
                    if(playingAs==Role.CLIENT && !hostSendsEncounters && ev.kind[i]==Events.ENEMY_KILLED)tally.defeat(type, stageNow)
                    shards.burst(
                        def.shape, ev.x[i], ev.y[i], def.radius, ev.angle[i], ev.dx[i], ev.dy[i],
                        renderer.bodyOf(type), renderer.facetOf(type),
                    )
                }
                Events.DRONE_LAUNCH -> shards.burst(Shape.CIRCLE,ev.x[i],ev.y[i],5f,0f,0f,0f,renderer.palette.ink,renderer.palette.raised)
                Events.DRONE_STRIKE -> shards.burst(Shape.CIRCLE,ev.x[i],ev.y[i],5f,ev.dx[i],ev.dy[i],0f,renderer.palette.ink,renderer.palette.coin)
                Events.TECHNIQUE -> {
                    if(ev.who[i]==me){sfx.play(Sound.SKILL,now,120L);hud.notice(Techniques.of(battleFrameFlow.value,techniqueFlow.value.choice).name,now)}
                    shards.burst(Shape.CIRCLE,ev.x[i],ev.y[i],16f,0f,0f,0f,renderer.palette.ink,renderer.palette.coin)
                }
                Events.DRONE_BLOCK -> {
                    if(ev.who[i]==me)sfx.play(Sound.DRONE,now,90L,.55f)
                    shards.burst(Shape.CIRCLE,ev.x[i],ev.y[i],7f,0f,0f,0f,renderer.palette.ink,renderer.palette.coin)
                }
                Events.BOSS_IN -> {
                    sfx.play(Sound.BOSS, now)
                    tally.see(ev.who[i], stageNow)
                    hud.announce(ev.who[i], now)
                    haptics.down()
                }
                Events.BOSS_DOWN -> {
                    haptics.down()
                    sfx.play(Sound.BOSS_DOWN,now,250L)
                    if (motionFeedback) impactUntil = now + 160
                }
                Events.PERK_STOLEN -> if (ev.who[i] == me) {
                    sfx.play(Sound.PERK_LOST,now,200L)
                    hud.notice("Core stole ${Perks.of(ev.ref[i].coerceIn(0, Perks.count - 1)).name}", now)
                    haptics.hurt()
                }
                Events.PERK_BACK -> if (ev.who[i] == me) {
                    sfx.play(Sound.SKILL,now,200L)
                    hud.notice("Got back ${Perks.of(ev.ref[i].coerceIn(0, Perks.count - 1)).name}", now)
                }
                Events.CORE_CHANGE -> {
                    hud.notice("The Core calls the other bosses", now)
                    sfx.play(Sound.CORE_CHANGE, now)
                    haptics.down()
                }
                Events.PLAYER_HIT -> if (ev.who[i] == me) {
                    haptics.hurt()
                    sfx.play(Sound.HURT, now, 80L)
                    if (motionFeedback) impactUntil = maxOf(impactUntil, now + 90)
                }
                Events.PLAYER_DOWN -> if (ev.who[i] == me) {
                    haptics.down()
                    sfx.play(Sound.DOWN, now)
                }
                Events.REVIVED -> if (ev.who[i] == me) { haptics.hurt();sfx.play(Sound.REVIVE,now) }
                Events.STAGE_START -> sfx.play(Sound.START,now,250L,.65f)
                Events.SHOP_OPEN -> if (playingAs != Role.CLIENT) {
                    handleShop()
                }
                Events.RUN_OVER -> {
                    haptics.down()
                    if (playingAs != Role.CLIENT) {
                        handleTerminal()
                    }
                }
            }
        }
        ev.clear()
    }

    private fun handleShop(){
        xpNoticeFlow.value=""
        awardClear()
        host?.clearReady()
        keep()
        publishShop()
        enter(Mode.SHOP)
    }

    private fun handleTerminal(){
        commitEncounters()
        awardClear(world.victory)
        if(beginDecision())return
        campaignId?.let{id->
            for(p in 1 until world.playerCount)if(capableSeats and (1 shl p)!=0)
                sendCampaign(p,CampaignMessage(CampaignMessage.END,id,attempt,p))
        }
        finalizeDefeat()
    }

    private fun fromHost(bytes: ByteArray, arrived: Long) {
        val c = client ?: return
        if (Wire.typeOf(bytes) == Wire.START) {
            // The host began a fresh run (Play Again). Same session, new game.
            val start = runCatching { Wire.readStart(bytes) }.getOrNull() ?: return
            if (start.you != me) return
            c.reset()
            start.equipment.forEachIndexed { seat, loadout -> c.view.players.arsenalLoadouts[seat] = loadout }
            if(localRunGates()!=0)campaignClient?.send(Wire.runGates(localRunGates()),false)
            freshRun()
            return
        }
        val previous=c.latest
        c.receive(bytes, arrived)
        val s = c.latest ?: return
        if(s===previous)return
        s.campaign?.takeIf{it.seat==me}?.let{campaignPacket(0,it)}
        s.encounters?.takeIf{hostSendsEncounters && it.run==campaignId}?.let{
            if(lastGuestLog==null || it.stage>=lastGuestLog!!.stage)lastGuestLog=it
            ledger?.grantEncounters(it)
        }
        heldFlow.value = s.waiting
    }

    /** On the joining phone the menus follow the host: its pause, its shop, its end of run. */
    private fun followHost(c: ClientSession) {
        val s = c.latest ?: return
        breakFlow.value = s.paused && s.breaking
        duelFlow.value = s.duel
        if(decisionFlow.value!=null || guestAwaitTerminal&&s.phase==Phase.OVER)return
        if(terminalPending && s.phase!=Phase.OVER)return
        val wanted = when {
            s.paused -> Mode.PAUSED
            s.phase == Phase.SHOP -> Mode.SHOP
            s.phase == Phase.OVER -> Mode.OVER
            else -> Mode.PLAYING
        }
        if (wanted == Mode.SHOP) publishClientShop(s)
        if (wanted == Mode.OVER) {
            if (current != Mode.OVER || terminalPending){terminalPending=false;summarize()?.let(::finishRun)}
            publishRematch(s.ready, s.present)
        }
        if (wanted != current) {
            if (wanted == Mode.PLAYING) restartClock()
            enter(wanted)
        }
    }

    /**
     * Every two seconds in co-op, one line on how the link is doing, so a
     * slow game can be looked into afterwards with logcat.
     */
    private fun logNet() {
        val c = client
        val h = host
        if (playingAs == Role.CLIENT && c != null) {
            Log.d(TAG, "net client via=${if (direct[0]) "direct" else "nearby"} rtt=${c.roundTripMillis} spread=${c.spreadMillis} " +
                "delay=${c.delayNanos / 1_000_000} target=${c.targetDelayNanos / 1_000_000} starved=${c.starvedFrames} mode=$current")
        } else if (h != null) {
            for (p in 1 until world.playerCount) {
                if (h.linked and (1 shl p) == 0) continue
                Log.d(TAG, "net host p=$p via=${if (direct[p]) "direct" else "nearby"} rtt=${h.roundTripMillis(p)} " +
                    "spread=${h.spreadMillis(p)} playback=${h.playbackMillis(p)} mode=$current")
            }
        }
    }

    /** The host shows its slowest link: that is the player who will feel it. */
    private fun showWorstLink(h: HostSession) {
        var trip = -1
        var quality = 0
        for (p in 1 until world.playerCount) {
            if (h.linked and (1 shl p) == 0) continue
            trip = maxOf(trip, h.roundTripMillis(p))
            val q = qualityOf(p)
            if (q != 0 && (quality == 0 || q < quality)) quality = q
        }
        hud.link(trip, quality)
    }

    private fun onPartnerAsk(kind: Int) {
        when (kind) {
            Wire.PAUSE -> if (current == Mode.PLAYING) enter(Mode.PAUSED)
            Wire.BREAK -> if (current == Mode.PLAYING) {
                Trace.log("break reminder from a joined phone")
                breaking = true
                enter(Mode.PAUSED)
            }
            Wire.SAVE -> saveAndStop()
            Wire.RESUME -> if (current == Mode.PAUSED && unreachable == 0) {
                restartClock()
                enter(Mode.PLAYING)
            }
            Wire.RESTART -> Unit // A peer cannot restart the party unilaterally.
        }
    }

    private fun publishRematch(mask: Int, present: Int) {
        rematchFlow.value = RematchView(Integer.bitCount(mask and present), Integer.bitCount(present), mask and (1 shl me) != 0)
    }

    private fun restartHost() {
        val h = host ?: return
        if (!h.allRematchReady() || unreachable != 0 || !trainingFlow.value && duelSetup==null && onCampaignRematch?.invoke()==false) return
        val characters = world.players.character.copyOf()
        val appearances = world.players.appearance.copyOf()
        val masks = h.rematchMasks.copyOf()
        val research=world.players.startingSkillNodes.copyOf()
        val expansions=world.players.expansionProfiles.copyOf()
        val equipment=world.players.arsenalLoadouts.copyOf()
        // Players who left stay out of the new run too.
        val gone = BooleanArray(world.playerCount) { !world.players.present[it] }
        val setup = duelSetup
        if (setup != null) {
            world.startDuel(world.playerCount, SystemClock.elapsedRealtimeNanos(), setup)
        } else {
            world.reset(players = world.playerCount, seed = SystemClock.elapsedRealtimeNanos(), difficulty = world.difficulty)
            if (!trainingFlow.value) {
                world.enableCoopCampaignSkills()
                world.enableCampaignXp()
            }
            for (p in 0 until world.playerCount) {
                world.players.chooseCharacter(p, characters[p], world.difficulty.bonusHp)
                world.players.missionMask[p] = masks[p]
                if(trainingFlow.value)continue
                world.players.seedResearch(p,if(p==0)researchMask() else research[p])
                world.players.expansionProfiles[p]=if(p==0)expansionProfile() else expansions[p]
                world.players.applyArsenal(p, equipment[p], newRun = true, progress = ArsenalRunProgress.EMPTY)
            }
        }
        for (p in 1 until world.playerCount) world.remote[p] = true
        for (p in appearances.indices) world.players.appearance[p] = appearances[p]
        for (p in gone.indices) if (gone[p]) world.removePlayer(p)
        if(trainingFlow.value)configureTraining(tutorialPresets)
        host?.announceStart()
        if(setup==null){if(!trainingFlow.value)beginTracked();for(p in 1 until world.playerCount)if(capableSeats and (1 shl p)!=0)announceCampaign(p);keep()}
        freshRun()
    }

    private fun freshRun() {
        world.players.campaignAbilities=!world.practice && !world.duel.on
        flushLog()
        xpNoticeFlow.value=""
        recorded = false
        if(trainingFlow.value)hud.notice("Training boss · loaned loadout",SystemClock.uptimeMillis())
        else if(excludedCampaign)hud.notice("Unranked test run · no XP or rewards",SystemClock.uptimeMillis())
        battleFrameFlow.value=world.players.evolution[0];techniqueFlow.value=TechniqueView()
        rematchFlow.value = RematchView()
        shards.clear()
        shopFlow.value = null
        summaryFlow.value = null
        clientShopKey = 0
        lastSurgeSound=0;lastWarning=false;lowHull=false;impactUntil=0L;lastDroneCount=0;lastDroneHits=0;lastRamDamage=0f;shopSoundPending=null
        restartClock()
        enter(Mode.PLAYING)
    }

    private fun becomeRole(role: Role) {
        playingAs = role
        roleFlow.value = role
        applyDev()
    }

    private fun dropCoop() {
        pendingGuestTelemetry = null
        telemetry.finish("exit")
        if(excludedCampaign||sandboxBook!=null||campaignId?.let{ledger?.state?.value?.campaign?.unranked(it)}==true)tally.clear()
        localReceipt=null;lastGuestLog=null;hostSendsEncounters=false;encounters.reset();sandboxBook=null;combatSeats=0;excludedCampaign=false;campaignId=null;campaignClient=null;capableSeats=0;participation.reset();resetDecision()
        // Clear sandbox/practice discoveries before resetting the isolation flags.
        if(cheating||practice!=null)tally.clear()
        trainingFlow.value=false
        tutorialPresets=emptyList()
        checkpoint = null
        duelSetup = null
        duelFlow.value = false
        host?.close()
        client?.close()
        loopback?.close()
        host = null
        client = null
        loopback = null
        unreachable = 0
        me = HOST_PLAYER
        heldFlow.value = false
        if (practice != null) {
            practice = null
            tutorialFlow.value = null
            hud.practice = false
            world.practice = false
            world.spawning = true
        }
        markCheating(false)
        devRun = false
        world.enemyAiDiagnosticsEnabled = false
        enemyTrialFlow.value = false
        enemyTrialReadout.value = null
        becomeRole(Role.SOLO)
    }

    private fun publishShop() {
        if (!world.duel.on && !cheating && practice == null) includeLocalGates()
        telemetry.shop(world)
        val s = world.shop
        if (zeroUpgradeTrial && world.phase == Phase.SHOP) s.devReward(world, DevReward.NONE)
        val pl = world.players
        val me = HOST_PLAYER
        if(practice==null&&!cheating&&!world.duel.on){tally.discoverFinalBasic(pl.evolution[me],world.stage);tally.discover(pl.evolution[me],pl.levels[me],pl.perks[me]);flushLog()}
        val offers = ArrayList<ShopOffer>(SHOP_SLOTS)
        for (slot in 0 until SHOP_SLOTS) {
            val u = s.item(me, slot)
            if (u < 0) { offers += ShopOffer(slot, "Empty", "Refresh or continue", 0, 0, 0, true, false, empty = true); continue }
            offers += ShopOffer(
                slot = slot,
                name = Upgrades.cardName(u,pl.evolution[me],s.utilityEnabled(world)),
                blurb = if (s.utilityEnabled(world) && Upgrades.isUtility(u)) Upgrades.utilityBlurb(u) else Upgrades.offerBlurb(u,s.levelsBought(world,me,slot),pl.evolution[me],s.rarity(me,slot),world.expandedSoloSkills),
                level = s.ownedRanks(world, me, u),
                maxLevel = s.rankCapacity(world, me, u),
                price = s.price(world, me, slot),
                maxed = s.maxed(world, me, slot),
                affordable = !zeroUpgradeTrial && s.canBuy(world, me, slot),
                rare = s.isRare(me, slot),
                levels = s.levelsBought(world, me, slot),
                promotionFrom = s.promotionFrom(world, me, slot),
                targetRank = s.targetRank(world, me, slot),
                quickQuote = s.currentOffer(world, me, slot),
                rarity = s.rarity(me, slot),
                locked = s.locked(me, slot),
                upgradeId=u,
            )
        }
        val perkOffers = (0 until TankEvolution.REWARD_SLOTS).mapNotNull { k ->
            s.rewardOffer(me, k).takeIf { it >= 0 }?.let { PerkOffer(k, if(it==Perks.FINAL_FORM)pl.evolution[me].finalFormName else TankEvolution.rewardName(it), if(it==Perks.FINAL_FORM)pl.evolution[me].finalFormDescription else TankEvolution.rewardDetail(it), TankEvolution.fromReward(it), SkillTree.isNode(it), it) }
        }
        val ready = host?.ready ?: 0
        publishedReady = ready
        val ability = s.abilityData(world, me)
        shopFlow.value = ShopView(
            stage = world.stage,
            coins = pl.coins[me],
            hp = pl.hp[me],
            maxHp = pl.maxHp[me],
            offers = offers,
            healPrice = s.healPrice(world,me),
            healAmount = s.healAmount(world, me),
            healsLeft = s.healsLeft(world, me),
            canHeal = !zeroUpgradeTrial && s.canHeal(world, me),
            rerollPrice = s.rerollPrice(world, me),
            canReroll = !zeroUpgradeTrial && s.canReroll(world, me),
            coop = playingAs == Role.HOST,
            selfReady = ready and (1 shl HOST_PLAYER) != 0,
            readyCount = Integer.bitCount(ready),
            teamSize = world.presentCount(),
            perkOffers = perkOffers,
            perkMask = pl.perks[me],
            skillNodes = pl.skillMask(me),
            runLayers = pl.runLayers[me],
            freeRefreshesLeft = s.freeRefreshesLeft(world,me),
            rehearsalBossStage=world.rehearsalBossStage,devPreview=canEditDev(),debugLevels=if(canEditDev())pl.levels[me].toList() else emptyList(),frame=pl.evolution[me],
            ability=ability,character=pl.character[me],look=pl.appearance[me],
            arsenal = s.arsenalRunSummary(world, me),
            classPreviewEquipment = pl.arsenalLoadouts[me],
            classPreviewFinishes = pl.finishes[me].toList(),
            runLevel = world.xpFor(me)?.level,
            skillPoints = world.xpFor(me)?.unspent ?: 0,
            skillRanks = if (world.xpFor(me) == null) emptyList() else (0 until Upgrades.count).filter {
                Upgrades.offeredForXp(it) && s.offered(world, me, it)
            }.map { id ->
                val frame = pl.evolution[me]
                val owned = s.ownedRanks(world, me, id)
                val remaining = s.remainingLevels(world, me, id)
                SkillRankView(id, Upgrades.xpName(id, frame),
                    Upgrades.offerBlurb(id, 1, frame, s.xpRankGrade(world), true),
                    owned, owned + remaining,
                    remaining, s.xpRankCost(id), s.canBuyXpRank(world, id),
                    s.xpPromotion(world, id) != null && !s.perkPending(me) && (world.xpFor(me)?.unspent ?: 0) > 0,
                    ability.xpPreviews.getOrNull(id),
                    ArsenalUpgradeOpportunities.extraRanks(pl.arsenalLoadouts[me], frame, id))
            },
            contractDifficulty = world.difficulty.takeIf {
                (playingAs == Role.SOLO || world.coopContractsAllowed) && contractAvailable()
            },
        )
    }

    /** Rebuilds the joining phone's shop view, but only when something in it changed. */
    private var lastFinishSync = 0L
    private var lastGateSync = 0L
    private fun publishClientShop(s: Snapshot) {
        if (!s.hasShop) return
        val gates = localRunGates()
        val now = android.os.SystemClock.elapsedRealtime()
        if (gates != s.runLayers.gates && now - lastGateSync >= 1000 && s.runLayers.withAccount(gates).gates != s.runLayers.gates) {
            campaignClient?.send(Wire.runGates(gates), false)
            lastGateSync = now
        }
        var key = s.coins[me] * 31 + s.hp[me]
        key = 31 * key + s.xpLevel[me]
        key = 31 * key + s.xpPoints[me]
        key = 31 * key + s.xpPreviews.hashCode()
        for (i in s.xpCapacity.indices) {
            key = 31 * key + s.xpCapacity[i] * 17 + s.xpUseful[i] * 7 + s.xpFlags[i]
        }
        key = key * 31 + s.ready
        key = key * 31 + s.healsLeft
        key = key * 31 + s.healAmount
        key = key * 31 + s.rerollPrice
        key = key * 31 + s.stage
        key = key * 31 + s.evolution[me].ordinal
        key = key * 31 + s.appearance[me].code()
        key = key * 31 + s.finishes[me].contentHashCode()
        key = key * 31 + (s.ability?.ranks?.contentHashCode()?:0)
        key = key * 31 + (s.ability?.caps?.contentHashCode()?:0)
        key = key * 31 + (s.ability?.opportunityGrades?.hashCode()?:0)
        key = key * 31 + if (s.ability?.contractsOffered == true && campaignId != null) 1 else 0
        key = key * 31 + (s.ability?.metrics?.contentHashCode()?:0)
        key = key * 31 + s.perks[me]
        key = key * 31 + s.skillNodes[me].hashCode()
        key = key * 31 + s.runLayers.hashCode()
        key = key * 31 + s.freeRefreshesLeft
        key = key * 31 + s.healPrice
        for (slot in 0 until SHOP_SLOTS) {
            key = key * 31 + s.shopItem[slot]
            key = key * 31 + s.shopLevel[slot]
            key = key * 31 + s.shopPrice[slot]
            key = key * 31 + s.shopRarity[slot].ordinal
            key = key * 31 + s.shopLevels[slot]
            key = key * 31 + (if (s.shopLocked[slot]) 1 else 0)
        }
        for (k in 0 until TankEvolution.REWARD_SLOTS) key = key * 31 + s.perkOffer[k]
        if (key == clientShopKey && shopFlow.value != null) return
        telemetry.guestShop(s, me)
        clientShopKey = key
        if(practice==null&&!cheating&&!s.duel){tally.discoverFinalBasic(s.evolution[me],s.stage);tally.discover(s.evolution[me],s.ability?.ranks,s.perks[me]);flushLog()}
        val prior=shopFlow.value
        shopSoundPending?.let { sound ->
            val changed=prior!=null && prior.stage==s.stage && when(sound) {
                Sound.BUY -> s.coins[me]<prior.coins && prior.offers.any{!it.empty && s.shopItem[it.slot]<0}
                Sound.HEAL -> s.healsLeft<prior.healsLeft
                Sound.REROLL -> s.freeRefreshesLeft!=prior.freeRefreshesLeft || s.rerollPrice!=prior.rerollPrice || prior.offers.any{ s.shopItem[it.slot]>=0 && (Upgrades.cardName(s.shopItem[it.slot],s.evolution[me])!=it.name || s.shopRarity[it.slot]!=it.rarity) }
                Sound.LOCK,Sound.UNLOCK -> prior.offers.any{it.locked!=s.shopLocked[it.slot]}
                Sound.SKILL,Sound.EVOLVE -> s.runLayers!=prior.runLayers || s.skillNodes[me]!=prior.skillNodes || s.perks[me]!=prior.perkMask || prior.perkOffers.any{it.id !in s.perkOffer}
                else -> false
            }
            if(changed && SystemClock.uptimeMillis()-shopSoundAt<2000L) shopSound(sound)
            if(changed || SystemClock.uptimeMillis()-shopSoundAt>=2000L) shopSoundPending=null
        }

        val offers = ArrayList<ShopOffer>(SHOP_SLOTS)
        for (slot in 0 until SHOP_SLOTS) {
            val u = s.shopItem[slot]
            if (u < 0) { offers += ShopOffer(slot, "Empty", "Refresh or continue", 0, 0, 0, true, false, empty = true); continue }
            offers += ShopOffer(
                slot = slot,
                name = Upgrades.cardName(u,s.evolution[me],s.ability?.utilityEnabled == true),
                blurb = if (s.ability?.utilityEnabled == true && Upgrades.isUtility(u)) Upgrades.utilityBlurb(u) else Upgrades.offerBlurb(u,s.shopLevels[slot],s.evolution[me],s.shopRarity[slot],s.ability?.expandedSolo == true),
                level = s.ability?.ranks?.getOrNull(u) ?: s.shopLevel[slot],
                maxLevel = ArsenalUpgradeOpportunities.capacity(
                    u, s.ability?.opportunityGrades?.getOrElse(u) { 0 } ?: 0, s.ability?.expandedSolo == true,
                ),
                price = s.shopPrice[slot],
                maxed = s.shopMaxed[slot],
                affordable = s.shopAffordable[slot],
                rarity = s.shopRarity[slot],
                locked = s.shopLocked[slot],
                upgradeId=u,
                levels = s.shopLevels[slot],
                promotionFrom = if (s.ability?.revisedProgression == true && s.shopLevels[slot] == 0 && !s.shopMaxed[slot])
                    CardRarity.entries.getOrNull(s.shopRarity[slot].ordinal - 1) else null,
            )
        }
        val perkOffers = (0 until TankEvolution.REWARD_SLOTS).mapNotNull { k ->
            s.perkOffer[k].takeIf { it >= 0 }?.let { PerkOffer(k, if(it==Perks.FINAL_FORM)s.evolution[me].finalFormName else TankEvolution.rewardName(it), if(it==Perks.FINAL_FORM)s.evolution[me].finalFormDescription else TankEvolution.rewardDetail(it), TankEvolution.fromReward(it), SkillTree.isNode(it), it) }
        }
        shopFlow.value = ShopView(
            stage = s.stage,
            coins = s.coins[me],
            hp = s.hp[me],
            maxHp = s.maxHp[me],
            offers = offers,
            healPrice = s.healPrice,
            healAmount = s.healAmount,
            healsLeft = if (s.xpLevel[me] > 0) xpHealsLeft(s.healsLeft) else s.healsLeft,
            canHeal = s.canHeal,
            rerollPrice = s.rerollPrice,
            canReroll = s.canReroll,
            coop = true,
            selfReady = s.ready and (1 shl me) != 0,
            readyCount = Integer.bitCount(s.ready),
            teamSize = Integer.bitCount(s.present),
            perkOffers = perkOffers,
            perkMask = s.perks[me],
            skillNodes = s.skillNodes[me],
            runLayers = s.runLayers,
            freeRefreshesLeft = s.freeRefreshesLeft,
            frame=s.evolution[me],ability=s.ability,character=s.character[me],look=s.appearance[me],
            classPreviewEquipment = client?.view?.players?.arsenalLoadouts?.get(me) ?: ArsenalLoadout.EMPTY,
            classPreviewFinishes = s.finishes[me].toList(),
            runLevel = s.xpLevel[me].takeIf { it > 0 },
            skillPoints = s.xpPoints[me],
            skillRanks = if (s.xpLevel[me] == 0) emptyList() else (0 until Upgrades.count).filter {
                Upgrades.offeredForXp(it) && s.xpCapacity[it] > 0
            }.map { id ->
                val frame = s.evolution[me]
                val tier = if (s.stage >= 5) CardRarity.LEGENDARY else CardRarity.EPIC
                val owned = s.ability?.ranks?.getOrNull(id)
                SkillRankView(id, Upgrades.xpName(id, frame),
                    Upgrades.offerBlurb(id, 1, frame, tier, true),
                    owned ?: 0, owned?.plus(s.xpUseful[id]) ?: s.xpCapacity[id], s.xpUseful[id],
                    world.shop.xpRankCost(id), s.xpFlags[id] and 1 != 0, s.xpFlags[id] and 2 != 0 && s.xpPoints[me] > 0,
                    s.xpPreviews.getOrNull(id),
                    client?.view?.players?.arsenalLoadouts?.get(me)?.let {
                        ArsenalUpgradeOpportunities.extraRanks(it, frame, id)
                    })
            },
            contractDifficulty = s.difficulty.takeIf {
                s.ability?.contractsOffered == true && campaignId != null && !excludedCampaign && !trainingFlow.value
            },
        )
    }

    private fun onGameThread(block: () -> Unit) {
        handler.post(block)
    }

    private fun enter(mode: Mode) {
        if (mode == Mode.OVER && mode != current) {
            val won = if (playingAs == Role.CLIENT) client?.latest?.victory == true else world.victory
            telemetry.finish(if (won) "victory" else "death")
        }
        if (mode == Mode.PAUSED) statsFlow.value = summarize()
        // Anything but playing is a safe moment to put what was met and beaten on record.
        if (mode != Mode.PLAYING) flushLog()
        if (mode != Mode.PAUSED) breaking = false
        if (mode != current) {
            if(mode==Mode.SHOP) shopSound(Sound.SHOP)
            if(mode==Mode.OVER) {
                val won=if(playingAs==Role.CLIENT) {
                    val snap=client?.latest
                    if(snap?.duel==true) snap.duelChampion==me else snap?.victory==true
                } else if(world.duel.on) world.duel.champion==me else world.victory
                sfx.play(if(won)Sound.WIN else Sound.LOSS,SystemClock.uptimeMillis(),500L)
            }
            if(mode!=Mode.SHOP) shopSoundPending=null
        }
        if (mode != current) Trace.log("mode $current to $mode, role=$playingAs")
        current = mode
        if (mode != Mode.HOME) wake()
        // Before the mode, so a menu that sees the pause also sees why.
        if (playingAs != Role.CLIENT || mode != Mode.PAUSED) breakFlow.value = breaking && mode == Mode.PAUSED
        modeFlow.value = mode
    }

    private fun restartClock() {
        lastFrameNanos = 0L
        pendingNanos = 0L
        renderPacer.reset()
        lastDrawMode=null
    }

    /** The blank home frame is on the screen, so no more frames are needed there. */
    private var homeDrawn = false
    private var idle = false

    /** Starts the frame loop again after it stopped at home, or after the surface changed. */
    private fun wake(redraw: Boolean = false) {
        if (redraw) homeDrawn = false
        if (!running || !idle && !redraw) return
        idle = false
        restartClock()
        choreographer.removeFrameCallback(this)
        choreographer.postFrameCallback(this)
    }

    private fun updateRunning() {
        val shouldRun = resumed && synchronized(surfaceLock) { surfaceLive }
        if (shouldRun == running) return
        running = shouldRun
        if (shouldRun) {
            handler.post {
                homeDrawn = false
                idle = false
                restartClock()
                // A quick pause and resume can leave the old callback queued; two would double the game speed.
                choreographer.removeFrameCallback(this)
                choreographer.postFrameCallback(this)
            }
        }
    }

    private fun fit() {
        if (width == 0 || height == 0) return
        synchronized(surfaceLock) { viewport.fit(width, height) }
        val c = cutout
        controller.layout(width, height, c.left, c.top, c.right, c.bottom)
        handler.post { renderer.stickRadius=controller.stickRadius }
    }

    private fun paletteFor(config: Configuration): Palette {
        val night = config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return if (night) Palette.Dark else Palette.Light
    }

    private companion object {
        const val TAG = "Tessel"
        const val STEP_NANOS = 1_000_000_000L / TICK_HZ
        const val MAX_CATCH_UP_NANOS = 100_000_000L
        const val EDGE_STRIP_DP = 48f
        const val LOG_EVERY_WINDOWS = 10
        const val NET_LOG_NANOS = 2_000_000_000L
        const val LOOPBACK_DELAY_MS = 35L

        /** A run left this soon after it began is not worth a line in the history. */
        const val MIN_RECORDED_SECONDS = 20
        const val SCAN_EVERY_FRAMES = 15

        /** Time away from play, in milliseconds, that counts as a break for the reminder. */
        const val BREAK_RESET_MS = 5 * 60 * 1000L
    }
}
