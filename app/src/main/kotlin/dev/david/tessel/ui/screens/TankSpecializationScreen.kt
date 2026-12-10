package dev.david.tessel.ui.screens

import dev.david.tessel.ui.components.Segmented
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import dev.david.tessel.core.content.*
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.sim.ArsenalFrameStats
import dev.david.tessel.core.stats.*
import dev.david.tessel.ui.theme.Theme

internal fun tankStats(frame:TankEvolution, profile:ExpansionProfile, skills:Long):List<String> {
    return trainingStatValues(frame,ArsenalFrameStats.forFrame(frame,profile,skills))
}

private fun trainingStatValues(frame: TankEvolution, sheet: ArsenalFrameStats): List<String> {
    val stats=(sheet.primary+sheet.secondary).associate { it.label to it.value }
    val damage=when { frame.drones->"Drone impact"; frame.melee->"Ram impact"; else->"Bullet damage" }
    val reload=when { frame.drones->"Replacement"; frame.melee->"Shield recharge"; else->"Reload" }
    val signature=when(PassiveExpansion.signature(frame)) {
        SignatureEffect.RANGE->"Range"
        SignatureEffect.CALIBER->"Projectile diameter"
        SignatureEffect.CRITICAL->"Critical damage"
        SignatureEffect.DRONE_RADIUS->"Drone diameter"
        SignatureEffect.DRONE_POWER->"Drone diameter"
        SignatureEffect.RAM_POWER->"Movement"
        SignatureEffect.FIRING->"Range"
    }
    val fitting=when{frame.melee->"Pulse reach";frame.drones->"Command range";PassiveExpansion.signature(frame)==SignatureEffect.CALIBER->"Range";else->"Projectile diameter"}
    return listOf(damage,reload,signature,fitting).map(stats::getValue)
}

private data class TankTrainingContext(
    val loadouts: Map<TankEvolution, TankLoadout>,
    val character: CharacterDef,
    val equipment: ArsenalLoadout?,
    val difficulty: Difficulty,
) {
    fun profile(ledger: Ledger) = ledger.equippedProfile(loadouts, includeGeneralResearch = equipment == null)
    fun stats(frame: TankEvolution, ledger: Ledger): ArsenalFrameStats = ArsenalFrameStats.forFrame(
        frame, profile(ledger), if (equipment == null) ledger.researchSkills else 0L,
        character, equipment, difficulty,
    )
}

private data class TankQuote(
    val label: String,
    val rank: Int,
    val id: String?,
    val price: Int?,
    val current: String,
    val next: String?,
)

private fun rankLabel(frame: TankEvolution, path: Int): String =
    TankMastery.effects.getOrNull(path)?.let { MasteryPurchase(frame, it, 1, false).label }
        ?: TankFitting.label(frame)

private fun tankQuote(
    frame: TankEvolution, ledger: Ledger, context: TankTrainingContext, stats: List<String>, opened: Int,
    tier: Int, path: Int,
): TankQuote {
    val effect = TankMastery.effects.getOrNull(path)
    val rank = if (effect == null) TankFitting.rank(frame, ledger.expansions) else ledger.masteryRank(frame, effect)
    val id = when {
        tier > opened || rank !in (TankMastery.firstRank(tier) - 1) until TankMastery.lastRank(tier) -> null
        effect == null -> TankFitting.id(frame, rank + 1)
        else -> TankMastery.id(frame, effect, rank + 1)
    }
    val price = id?.let { if (effect == null) ledger.tankResearchPrice(it) else ledger.masteryPrice(frame, it) }
    val next = id?.let {
        val preview = ledger.copy(false).apply { setTestWallet(false, true) }
        val bought = if (effect == null) preview.buyTankResearch(frame, it) else preview.buyMasteryWithGate(frame, it)
        if (bought) trainingStatValues(frame, context.stats(frame, preview))[path] else null
    }
    return TankQuote(rankLabel(frame, path), rank, id, price, stats[path], next)
}

@Composable
internal fun TankSpecializationScreen(
    ledger: Ledger,
    onUnlock: (TankEvolution) -> Boolean,
    onBuy: (TankEvolution, String) -> Boolean,
    onBack: () -> Unit,
    onPrestige: ((TankEvolution, Int) -> Boolean)? = null,
    backLabel: String = "Home",
    onPassives: (() -> Unit)? = null,
    loadouts: Map<TankEvolution, TankLoadout> = emptyMap(),
    onLoadout: ((TankEvolution, TankLoadout) -> Unit)? = null,
    onMastery: ((TankEvolution, String) -> Boolean)? = null,
    onUpgradeAll: ((TankBulkResult) -> Boolean)? = null,
    onMaxTree: (() -> Int)? = null,
    tankClass: CharacterDef = CharacterDef.BALANCED,
    tankLook: TankLook = TankLook(),
    onBuyAbility: ((TankEvolution, Int) -> Boolean)? = null,
    onLevelUp: ((TankLevelQuote) -> Boolean)? = null,
    onTrain: ((TankEvolution, String) -> Boolean)? = null,
    equipment: ArsenalLoadout? = null,
    difficulty: Difficulty = Difficulty.NORMAL,
) {
    var focus by rememberSaveable { mutableIntStateOf(TankEvolution.BASIC.ordinal) }
    var training by rememberSaveable { mutableStateOf(false) }
    var finding by rememberSaveable { mutableStateOf(false) }
    var bulk by rememberSaveable(focus) { mutableStateOf(false) }
    var prestige by rememberSaveable(focus) { mutableStateOf(false) }
    val f = TankEvolution.fromId(focus)
    val opened = if (ledger.ownsTank(f)) ledger.tankRings(f) else 0
    val loadout = equipment ?: ArsenalLoadout.EMPTY
    val context = TankTrainingContext(loadouts, tankClass, equipment, difficulty)
    val c = Theme.colors
    val back: () -> Unit = { if (training) training = false else onBack() }
    BackHandler(onBack = back)
    AdaptiveMenu {
        Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(8.dp)) {
            Row(
                Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DepotAction(if (training) "Tanks" else backLabel, back, Modifier.width(80.dp).fillMaxHeight())
                FitText(if (training) "Tank training" else "Tanks", 21f, c.ink, Modifier.weight(1f), true)
                if (onMaxTree != null) {
                    DeveloperTankUnlock(onMaxTree, "active profile", Modifier.width(100.dp).fillMaxHeight(), compact = true)
                }
                if (!training) DepotWallet(DepotCurrency.GOLD, ledger)
                DepotWallet(DepotCurrency.GEMS, ledger)
                if (!training) DepotAction("Find tank", { finding = true }, Modifier.width(78.dp).fillMaxHeight())
                if (onPassives != null && backLabel != "Passives") {
                    DepotAction("Passives", onPassives, Modifier.width(80.dp).fillMaxHeight())
                }
            }
            Row(Modifier.fillMaxSize().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!training) {
                    R4TankGraph(ledger, f, tankClass, tankLook, { focus = it.ordinal },
                        Modifier.weight(.74f).fillMaxHeight())
                    R4TankInspector(f, ledger, tankClass, tankLook, loadout, { training = true },
                        { focus = TankEvolution.BASIC.ordinal }, Modifier.weight(.26f).fillMaxHeight())
                } else key(f) {
                    val sheet = remember(f, ledger, context) { context.stats(f, ledger) }
                    TankTrainingStats(
                        f, ledger, opened, sheet, tankClass, tankLook, loadout,
                        if (onUpgradeAll != null) ({ bulk = true }) else null, onLevelUp,
                        if (onPrestige != null) ({ prestige = true }) else null,
                        Modifier.weight(.43f).fillMaxHeight(),
                    )
                    TankTrainingActions(
                        f, ledger, opened, context, sheet, onUnlock, onBuy, onLoadout,
                        onBuyAbility, onTrain, onMastery, Modifier.weight(.57f).fillMaxHeight(),
                    )
                }
            }
        }
    }
    if (finding) Dialog(onDismissRequest = { finding = false }) {
        Column(
            Modifier.widthIn(max = 360.dp).fillMaxWidth().fillMaxHeight(.82f).depotPanel().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FitText("Find tank", 20f, c.ink, Modifier.weight(1f), true)
                SmallButton("Close", { finding = false })
            }
            LazyColumn(Modifier.testTag("tank-find-list"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(TankEvolution.entries, key = { it.ordinal }) { hull ->
                    DepotAction(hull.label, { focus = hull.ordinal; finding = false }, Modifier.fillMaxWidth().height(40.dp))
                }
            }
        }
    }
    if(bulk && onUpgradeAll!=null){
        val quote by produceState<TankBulkResult?>(null,ledger,f){
            value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){ledger.copy(false).upgradeTankStats(f)}
        }
        Dialog(onDismissRequest={bulk=false}){
            Column(Modifier.widthIn(max=340.dp).depotPanel().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                FitText("Upgrade all · ${f.label}",19f,c.ink,bold=true)
                val q=quote
                FitText(when{
                    q==null->"Checking available ranks…"
                    q.ranks==0->"No affordable stat ranks in the open tiers."
                    else->"${q.ranks} stat ranks · ${q.free} earned upgrades · ${q.gems} Gems"
                },15f,c.ink2,Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    SmallButton("Close",{bulk=false},Modifier.weight(1f))
                    SmallButton("Buy ranks",{if(q!=null && q.ranks>0){onUpgradeAll(q);bulk=false}},Modifier.weight(1f),enabled=q!=null && q.ranks>0,active=q!=null && q.ranks>0)
                }
            }
        }
    }
    if (prestige && onPrestige != null) PrestigeDialog(ledger, f, { onPrestige(f, it) }) { prestige = false }
}

@Composable
private fun TankTrainingStats(
    frame: TankEvolution, ledger: Ledger, opened: Int, sheet: ArsenalFrameStats, character: CharacterDef,
    look: TankLook, equipment: ArsenalLoadout, onBulk: (() -> Unit)?, onLevelUp: ((TankLevelQuote) -> Boolean)?,
    onPrestige: (() -> Unit)?, modifier: Modifier,
) {
    val c = Theme.colors
    Column(modifier.depotPanel().padding(8.dp)) {
        TankLevelHeader(frame, ledger, opened, onBulk, onLevelUp, onPrestige)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.dp)
                .testTag("tank-training-stats"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                R4TankPreview(frame, equipment, Modifier.weight(.48f).height(112.dp).testTag("selected-tank-preview"),
                    character, look, ledger)
                Column(Modifier.weight(.52f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FitText("Tank stats", 16f, c.accent, Modifier.fillMaxWidth(), true)
                    for (stat in sheet.primary) TankTrainingStat(if (stat.label == "Base HP") "Maximum HP" else stat.label, stat.value)
                }
            }
            for (stat in sheet.secondary) {
                if (stat.label != "Unlock") TankTrainingStat(stat.label, stat.value)
            }
            FitText(sheet.limitation, 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            if (ledger.infiniteGems || ledger.infiniteGold) {
                FitText("Turn off the unlimited wallet to earn XP in runs.", 12f, c.ink2, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TankTrainingStat(label: String, value: String) {
    FitText("$label  $value", 12f, Theme.colors.ink, Modifier.fillMaxWidth(), maxLines = 2)
}

@Composable
private fun TankTrainingActions(
    frame: TankEvolution, ledger: Ledger, opened: Int, context: TankTrainingContext, sheet: ArsenalFrameStats,
    onUnlock: (TankEvolution) -> Boolean, onBuy: (TankEvolution, String) -> Boolean,
    onLoadout: ((TankEvolution, TankLoadout) -> Unit)?, onBuyAbility: ((TankEvolution, Int) -> Boolean)?,
    onTrain: ((TankEvolution, String) -> Boolean)?, onMastery: ((TankEvolution, String) -> Boolean)?, modifier: Modifier,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var tier by rememberSaveable { mutableIntStateOf(1) }
    val canTrain = onTrain != null && ledger.freeTankUpgrades(frame) > 0
    Column(modifier.depotPanel().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (opened > 0) Segmented(listOf("Abilities", "Stat ranks"), page, { page = it })
        key(page) {
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top = 3.dp)
                    .testTag("tank-training-actions"),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                when {
                    opened == 0 -> LockedTank(frame, ledger, onUnlock)
                    page == 0 -> TankAbilities(frame, ledger, context, canTrain, onBuy, onLoadout, onBuyAbility, onTrain)
                    else -> TankRankRows(frame, ledger, context, sheet, opened, tier, { tier = it }, canTrain,
                        onBuy, onTrain, onMastery)
                }
            }
        }
    }
}

@Composable
private fun LockedTank(frame: TankEvolution, ledger: Ledger, onUnlock: (TankEvolution) -> Boolean) {
    val c = Theme.colors
    val ability = Techniques.of(frame)
    FitText(ability.name, 17f, c.accent, Modifier.fillMaxWidth(), true)
    FitText(ability.description(1), 14f, c.ink, Modifier.fillMaxWidth(), maxLines = 4)
    FitText("Includes passive bullet interception.", 12f, c.ink2, Modifier.fillMaxWidth())
    val required = OrganicResearch.parent(frame)
    if (required != null && !ledger.ownsTank(required)) {
        FitText("Unlock ${required.label} first", 14f, c.ink2, Modifier.fillMaxWidth())
    }
    val cost = ledger.tankCheckoutPrice(frame)
    val available = ledger.canCheckoutTank(frame)
    if (cost == 0) {
        DepotAction("Unlock ${frame.label} · earned", { onUnlock(frame) }, Modifier.fillMaxWidth().height(42.dp),
            enabled = available, primary = true)
    } else {
        GemAction("Unlock ${frame.label}", cost, available) { onUnlock(frame) }
        FitText("Play ${frame.label} to level 2 for a free unlock.", 12f, c.ink2, Modifier.fillMaxWidth())
    }
}

@Composable
private fun TankAbilities(
    f: TankEvolution, ledger: Ledger, context: TankTrainingContext, canTrain: Boolean,
    onBuy: (TankEvolution, String) -> Boolean, onLoadout: ((TankEvolution, TankLoadout) -> Unit)?,
    onBuyAbility: ((TankEvolution, Int) -> Boolean)?, onTrain: ((TankEvolution, String) -> Boolean)?,
) {
    val c = Theme.colors
    val kit = context.loadouts[f] ?: TankLoadout.DEFAULT
    val selected = kit.ability.takeIf { ledger.abilityUnlocked(f, it) } ?: 0
    val rank=Techniques.rank(f,ledger.expansions)
    FitText("Active ability · Rank $rank",17f,c.accent,Modifier.fillMaxWidth(),true)
    FitText("Tap your ability in battle when ready · Point Defense is passive",12f,c.ink2,Modifier.fillMaxWidth())
    var inspected by rememberSaveable{mutableIntStateOf(selected)}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        for((index,level) in Techniques.unlockLevels.withIndex()){
            val unlocked=ledger.abilityUnlocked(f,index)
            val equipped=unlocked && selected==index && kit.equipped(TankLoadout.ABILITY)
            Column(Modifier.weight(1f).depotPanel(if(inspected==index)c.accent.copy(alpha=.15f) else c.raised)
                .clickable{
                    inspected=index
                    if(unlocked && !equipped){
                        onLoadout?.invoke(f,kit.equipAbility(index))
                    }
                }.padding(5.dp)){
                FitText(Techniques.of(f,index).name,13f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                FitText(if(!unlocked)"Level $level" else if(equipped)"Equipped" else "Available",12f,if(equipped)c.accent else c.ink2,Modifier.fillMaxWidth())
            }
        }
    }
    val option=Techniques.of(f,inspected)
    val reach=option.pulseReach(rank)*remember(ledger,context){context.profile(ledger).fittingFactor(f)}
    FitText(option.description(rank,reach),13f,c.ink,Modifier.fillMaxWidth(),maxLines=4)
    if(!ledger.abilityUnlocked(f,inspected)){
        val played=ledger.campaign.stagesWith(f)
        val hint=if(inspected==3)"Level ${Techniques.unlockLevels[inspected]} · Clear ${Techniques.taskStages[inspected]} stages with this tank, or spend ${Techniques.unlockGems[inspected]} gems after ${dev.david.tessel.core.balance.GameBalance.Abilities.specialistGemStages} clears."
            else "Free at level ${Techniques.unlockLevels[inspected]}. At level ${Techniques.earlyLevels[inspected]}, clear ${Techniques.taskStages[inspected]} stages or use gems."
        FitText("$hint  Stages: $played/${Techniques.taskStages[inspected]}",12f,c.ink2,Modifier.fillMaxWidth(),maxLines=3)
        if(onBuyAbility!=null)GemAction("Unlock ${option.name}",Techniques.unlockGems[inspected],ledger.canBuyAbility(f,inspected)){
            if(onBuyAbility(f,inspected))onLoadout?.invoke(f,kit.equipAbility(inspected))
        }
    }
    if (rank < Techniques.MAX_RANK) {
        val id = Techniques.rankId(f, rank + 1)
        val free = canTrain && ledger.canTrainTankAbility(f, id)
        SmallButton(
            if (free) "Use free upgrade" else "Upgrade · ${ledger.tankResearchPrice(id)} Gems",
            { if (free) onTrain?.invoke(f, id) else onBuy(f, id) },
            Modifier.fillMaxWidth().testTag("upgrade-tank-ability"),
            enabled = free || ledger.canBuyTankResearch(f, id), active = true, hold = true,
        )
    }
    if(onLoadout!=null){
        if(inspected==selected)SmallButton(if(kit.equipped(TankLoadout.ABILITY))"Unequip ability" else "Equip ability",
            {onLoadout(f,kit.toggle(TankLoadout.ABILITY))},Modifier.fillMaxWidth())
        FitText("Tank mode · Choose one for your next run",13f,c.ink2,Modifier.fillMaxWidth())
        val modes=(0..2).map{Techniques.mode(f,it)}
        val index=kit.modeIndex(f)
        Segmented(modes.map{it.title},index,{onLoadout(f,kit.withMode(it))})
        FitText(modes[index].description,12f,c.ink2,Modifier.fillMaxWidth(),maxLines=2)
    }
    if(f.drones && onLoadout!=null){
        FitText("Starting drone order · change it during combat",13f,c.ink2,Modifier.fillMaxWidth())
        Segmented(listOf("Attack","Focus","Guard"),kit.droneMode,{onLoadout(f,kit.copy(droneMode=it))})
        FitText("Attack targets the closest enemy. Guard surrounds your tank. Focus sends half to attack.",12f,c.ink2,Modifier.fillMaxWidth())
    }
}

@Composable
private fun TankRankRows(
    frame: TankEvolution, ledger: Ledger, context: TankTrainingContext, sheet: ArsenalFrameStats, opened: Int,
    tier: Int, onTier: (Int) -> Unit, canTrain: Boolean, onBuy: (TankEvolution, String) -> Boolean,
    onTrain: ((TankEvolution, String) -> Boolean)?, onMastery: ((TankEvolution, String) -> Boolean)?,
) {
    val c = Theme.colors
    Segmented((1..TankMastery.RINGS).map { "Tier $it" }, tier - 1, { onTier(it + 1) })
    if (tier > opened) {
        val requirement = "Tier $tier opens at prestige ${tier - 1}."
        val hint = if (ledger.prestigeEligible(frame)) requirement
            else "Reach level 10 with ${frame.label} to prestige. $requirement"
        FitText(hint, 14f, c.accent, Modifier.fillMaxWidth(), maxLines = 3)
    }
    val quotes = remember(frame, ledger, context, sheet, opened, tier) {
        val stats = trainingStatValues(frame, sheet)
        (0..TankMastery.effects.size).map { path -> tankQuote(frame, ledger, context, stats, opened, tier, path) }
    }
    for ((path, quote) in quotes.withIndex()) {
        val fitting = path == TankMastery.effects.size
        val id = quote.id
        val price = quote.price
        val after = quote.next
        Row(
            Modifier.fillMaxWidth().depotPanel(c.raised).padding(6.dp).testTag("tank-rank-$path"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                FitText(quote.label, 14f, c.ink, Modifier.fillMaxWidth(), true)
                val value = if (after != null && after != quote.current) "${quote.current} → $after" else quote.current
                FitText("Rank ${quote.rank} · $value", 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            }
            if (id != null && price != null && after != null) {
                SmallButton(
                    if (canTrain) "Use free upgrade" else "$price Gems",
                    {
                        if (canTrain) onTrain?.invoke(frame, id)
                        else if (fitting) onBuy(frame, id)
                        else onMastery?.invoke(frame, id)
                    },
                    Modifier.width(if (canTrain) 100.dp else 82.dp).testTag("buy-tank-stat-$path"),
                    enabled = canTrain || (fitting || onMastery != null) && ledger.canSpendAccount(DepotCurrency.GEMS, price),
                    active = true, hold = true,
                )
            } else {
                val status = when {
                    quote.rank >= TankMastery.lastRank(tier) -> "Tier complete"
                    tier > opened -> "Locked"
                    quote.rank < TankMastery.firstRank(tier) - 1 -> "Finish tier ${tier - 1}"
                    else -> "Unavailable"
                }
                FitText(status, 12f, c.ink2, Modifier.width(82.dp), maxLines = 2)
            }
        }
    }
}

@Composable
private fun TankLevelHeader(frame:TankEvolution,ledger:Ledger,opened:Int,bulk:(()->Unit)?,onLevelUp:((TankLevelQuote)->Boolean)?,onPrestige:(()->Unit)?){
    val c=Theme.colors
    val xp=ledger.campaign.experience(frame)
    val progress=CampaignBook.levelProgress(xp)
    val prestige=ledger.level(frame)
    val quote=ledger.tankLevelQuote(frame)
    val free=ledger.freeTankUpgrades(frame)
    Column(Modifier.fillMaxWidth().testTag("tank-level-header"),verticalArrangement=Arrangement.spacedBy(3.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            Column(Modifier.weight(1f)){
                FitText(frame.label,20f,c.ink,Modifier.fillMaxWidth(),true)
                FitText("Level ${progress.level}",15f,c.accent,bold=true)
            }
            if(bulk!=null)SmallButton("Upgrade all",bulk,Modifier.width(84.dp).testTag("upgrade-all"),enabled=opened>0)
        }
        val fraction=if(progress.full)1f else progress.earned.toFloat()/progress.required
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.track).progressSemantics(fraction)){
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(c.accent))
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Column(Modifier.weight(1f)){
                val xpLabel=if(progress.full)"$xp XP · Max level" else "${progress.earned} / ${progress.required} XP"
                FitText("$xpLabel · Prestige $prestige",13f,c.ink,Modifier.fillMaxWidth())
                if(opened>0 && (free>0 || !progress.full)){
                    val hint=if(free>0)freeUpgradeText(free) else "Next level earns a free upgrade"
                    FitText(hint,12f,if(free>0)c.accent else c.ink2,Modifier.fillMaxWidth())
                }
            }
            if(quote!=null && onLevelUp!=null){
                val unit=if(quote.gems==1)"Gem" else "Gems"
                val affordable=ledger.canSpendAccount(DepotCurrency.GEMS,quote.gems)
                SmallButton("Level up · ${quote.gems} $unit",{onLevelUp(quote)},
                    Modifier.width(134.dp).testTag("tank-level-up"),enabled=affordable,active=affordable,hold=true)
            }else if(onPrestige!=null && ledger.prestigeEligible(frame))
                SmallButton(if(opened<TankMastery.RINGS)"Prestige · opens tier ${opened+1}" else "Prestige",onPrestige,Modifier.width(116.dp))
        }
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}

@Composable
private fun GemAction(label:String,price:Int,enabled:Boolean,onClick:()->Unit){
    DepotAction("$label · $price Gems",onClick,Modifier.fillMaxWidth().height(42.dp),
        enabled=enabled,primary=true,currency=DepotCurrency.GEMS)
}
