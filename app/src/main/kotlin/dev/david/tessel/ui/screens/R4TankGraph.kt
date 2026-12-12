package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.CharacterDef
import dev.david.tessel.core.content.TankEvolution
import dev.david.tessel.core.content.TankEvolution.*
import dev.david.tessel.core.content.TankLook
import dev.david.tessel.core.content.Techniques
import dev.david.tessel.core.equipment.ArsenalLoadout
import dev.david.tessel.core.stats.CampaignBook
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.ui.theme.Theme
import java.util.Locale

internal fun classMovementBonusLabel(bonus: Float) =
    String.format(Locale.ROOT, "Class levels · +%.2f%% movement", (bonus * 100f).coerceAtLeast(0f))

// Coordinates from the approved schematic. The enum owns every connection and progression rule.
private fun position(frame: TankEvolution): Offset = when (frame) {
    BASIC -> Offset(389f,256f)
    TWIN -> Offset(324f,209f)
    MACHINE -> Offset(454f,209f)
    SNIPER -> Offset(324f,303f)
    RAMMER -> Offset(454f,303f)
    TRIPLET -> Offset(270f,156f)
    QUAD -> Offset(226f,207f)
    MINIGUN -> Offset(508f,156f)
    DESTROYER -> Offset(552f,207f)
    ASSASSIN -> Offset(226f,306f)
    OVERSEER -> Offset(270f,356f)
    SMASHER -> Offset(552f,306f)
    FORTRESS -> Offset(508f,356f)
    FOCUS -> Offset(276f,100f)
    FAN -> Offset(220f,109f)
    CROSSFIRE -> Offset(143f,152f)
    QUAD_GUARD -> Offset(168f,201f)
    GATLING -> Offset(502f,100f)
    SUPPRESSOR -> Offset(558f,109f)
    ANNIHILATOR -> Offset(635f,152f)
    ARTILLERY -> Offset(610f,201f)
    RANGER -> Offset(168f,314f)
    MARKSMAN -> Offset(143f,363f)
    OVERLORD -> Offset(215f,410f)
    SWARM -> Offset(280f,410f)
    SPIKE -> Offset(610f,314f)
    BLITZ -> Offset(635f,363f)
    LANDMINE -> Offset(563f,410f)
    GUARDIAN -> Offset(498f,410f)
    MOTHERSHIP -> Offset(665f,256f)
    PRISM -> Offset(389f,101f)
    DREADNOUGHT -> Offset(110f,421f)
    TEMPEST -> Offset(113f,256f)
}

private val tankPositions = TankEvolution.entries.associateWith { frame ->
    val point = position(frame)
    Offset((point.x - 45f) / 690f, (point.y - 64f) / 393f)
}

@Composable
internal fun R4TankGraph(
    ledger: Ledger,
    frame: TankEvolution,
    character: CharacterDef,
    look: TankLook,
    onInspect: (TankEvolution) -> Unit,
    modifier: Modifier = Modifier,
    loadout: ArsenalLoadout = ArsenalLoadout.EMPTY,
) {
    val colors = Theme.colors
    BoxWithConstraints(modifier.depotPanel().testTag("r4-tank-graph")) {
        val cell = (maxWidth * .089f).coerceIn(34.dp, 72.dp)
        val icon = (maxHeight * .095f).coerceIn(19.dp, 47.dp)
        Canvas(Modifier.matchParentSize()) {
            for ((hull, point) in tankPositions) {
                val parent = TankEvolution.entries.getOrNull(hull.parent) ?: continue
                val from = tankPositions.getValue(parent)
                val selected = hull == frame || parent == frame
                drawLine(
                    when {
                        hull.secret -> colors.coin.copy(alpha = .68f)
                        selected -> colors.accent.copy(alpha = .73f)
                        else -> colors.ink2.copy(alpha = .44f)
                    },
                    Offset(from.x * size.width, from.y * size.height),
                    Offset(point.x * size.width,point.y * size.height),
                    if (selected) 1.4.dp.toPx() else 1.dp.toPx(),
                    pathEffect=if(hull.secret) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),3.dp.toPx())) else null,
                )
            }
        }
        for ((hull, point) in tankPositions) {
            val selected = hull == frame
            val prominent = hull == BASIC || hull.secret
            val accent=when {
                selected || hull==BASIC -> colors.accent
                hull.secret -> colors.coin
                ledger.ownsTank(hull) -> colors.ink
                else -> colors.ink2
            }
            val diameter = if(prominent) icon * 1.17f else icon
            Column(
                Modifier.offset(maxWidth * point.x - cell / 2, maxHeight * point.y - diameter / 2)
                    .width(cell).testTag("r4-tank-${hull.name}")
                    .clickable(role=Role.Button, onClickLabel="Inspect class") { onInspect(hull) }
                    .semantics { contentDescription = hull.label; this.selected = selected },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(diameter).background(colors.raised,CircleShape)
                        .border(if(selected) 2.dp else 1.dp,accent,CircleShape).padding(2.dp),
                ) {
                    R4TankPreview(hull, loadout, Modifier.fillMaxSize(), character, look, ledger,
                        animated = false, thumbnail = true)
                }
                Box(Modifier.background(colors.surface).padding(horizontal=1.dp)) {
                    FitText(hull.label,if(prominent) 11f else 10f,accent,Modifier.widthIn(max=cell),bold=selected)
                }
            }
        }
    }
}

@Composable
internal fun R4TankInspector(
    frame: TankEvolution,
    ledger: Ledger,
    character: CharacterDef,
    look: TankLook,
    loadout: ArsenalLoadout,
    onTraining: () -> Unit,
    onBasic: () -> Unit,
    modifier: Modifier = Modifier,
    ability: Int? = null,
) {
    val colors=Theme.colors
    val xp=ledger.campaign.experience(frame)
    val progress=CampaignBook.levelProgress(xp)
    val fraction=if(progress.full) 1f else progress.earned.toFloat()/progress.required
    val stage=(5..35 step 5).firstOrNull {
        TankEvolution.targetTier(it)>frame.tier && TankEvolution.options(frame,it).isNotEmpty()
    }
    Column(modifier.depotPanel().padding(8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
        R4TankPreview(frame,loadout,Modifier.fillMaxWidth().weight(.47f).testTag("selected-tank-preview"),
            character,look,ledger,combatPreview=true)
        Column(Modifier.fillMaxWidth().weight(.53f).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            FitText("${frame.label} · Level ${progress.level}",17f,colors.ink,Modifier.fillMaxWidth(),true)
            FitText(if(progress.full) "$xp XP · Max level" else "${progress.earned} / ${progress.required} XP",
                12f,colors.ink2,Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth().height(5.dp).background(colors.track,CircleShape).progressSemantics(fraction)) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.accent,CircleShape))
            }
            FitText(classMovementBonusLabel(remember(ledger, frame) { ledger.classLevelMovementBonus(frame) }),
                12f, colors.ink2, Modifier.fillMaxWidth())
            if (ability != null) {
                val technique = Techniques.of(frame, ability)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    AbilityIcon(technique, colors.accent, Modifier.size(19.dp))
                    FitText(technique.name, 12f, colors.ink, Modifier.weight(1f))
                }
            } else FitText("No ability equipped", 12f, colors.ink2, Modifier.fillMaxWidth())
            if(stage!=null) {
                val classes = TankEvolution.options(frame,stage).size
                FitText("Stage $stage · $classes classes",12f,colors.ink2,Modifier.fillMaxWidth())
            }
            if(frame==BASIC) FitText("Stay Basic through stage 35",12f,colors.ink2,Modifier.fillMaxWidth())
            else FitText(frame.detail,12f,colors.ink2,Modifier.fillMaxWidth(),maxLines=3)
        }
        DepotAction("Class training",onTraining,Modifier.fillMaxWidth().height(38.dp))
        DepotAction("Back to Basic",onBasic,Modifier.fillMaxWidth().height(38.dp).testTag("r4-tank-basic"))
    }
}
