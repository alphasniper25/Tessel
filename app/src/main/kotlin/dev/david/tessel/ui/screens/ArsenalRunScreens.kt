package dev.david.tessel.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.equipment.ArsenalPassive
import dev.david.tessel.core.equipment.ArsenalPassiveBranch
import dev.david.tessel.core.equipment.ArsenalRunQuote
import dev.david.tessel.core.equipment.ArsenalRunShop
import dev.david.tessel.ui.components.CoinAmount
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type

@Composable
internal fun ArsenalTraining(arsenal: ArsenalRunShop, canSpend: Boolean, onSpend: (Int) -> Unit) {
    val colors = Theme.colors
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(
            Modifier.weight(.64f).fillMaxHeight().depotPanel()
                .verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FitText("Base skills", 16f, colors.ink, Modifier.fillMaxWidth(), true)
            for (quote in arsenal.ranks) ArsenalTrainingRow(quote, canSpend, onSpend, inlineRank=true)
        }
        Column(
            Modifier.weight(.36f).fillMaxHeight().depotPanel()
                .verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FitText("Equipment skills", 16f, colors.ink, Modifier.fillMaxWidth(), true)
            if (arsenal.equipment.isEmpty()) {
                FitText("Equip items before starting a campaign to unlock their skills.",
                    14f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            } else {
                for (quote in arsenal.equipment) ArsenalTrainingRow(quote, canSpend, onSpend)
            }
        }
    }
}

@Composable
private fun ArsenalTrainingRow(quote: ArsenalRunQuote, canSpend: Boolean, onSpend: (Int) -> Unit, inlineRank:Boolean=false) {
    val colors = Theme.colors
    Row(
        Modifier.fillMaxWidth().depotPanel(colors.raised).padding(horizontal=5.dp,vertical=3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if(inlineRank) FitText(quote.title,14f,colors.ink,Modifier.fillMaxWidth(),true)
            else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                FitText(quote.title,14f,colors.ink,Modifier.weight(1f),true)
                RankSegments(quote,Modifier.width(49.dp))
            }
            FitText(quote.effect,12f,colors.ink2,Modifier.fillMaxWidth(),maxLines=2)
        }
        if(inlineRank) RankSegments(quote,Modifier.weight(.85f))
        ArsenalPurchaseButton(quote, canSpend, onSpend, Modifier.width(76.dp),height=34)
    }
}

@Composable
private fun RankSegments(quote:ArsenalRunQuote,modifier:Modifier) {
    val colors=Theme.colors
    Row(
        modifier.progressSemantics(quote.rank.toFloat(),0f..quote.cap.toFloat(),(quote.cap-1).coerceAtLeast(0)),
        horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically,
    ) {
        repeat(quote.cap) { segment ->
            Spacer(Modifier.weight(1f).height(5.dp)
                .background(if(segment<quote.rank) colors.accent else colors.track,CircleShape))
        }
        FitText("${quote.rank}/${quote.cap}",11f,colors.ink2,Modifier.width(27.dp))
    }
}

@Composable
private fun ArsenalPurchaseButton(
    quote: ArsenalRunQuote,
    canSpend: Boolean,
    onSpend: (Int) -> Unit,
    modifier: Modifier,
    height: Int = 40,
) {
    val blocked = quote.blocked
    val button=modifier.height(height.dp).testTag("arsenal-buy-${quote.action}")
    if(canSpend && blocked==null) {
        val colors=Theme.colors
        val shape=RoundedCornerShape(8.dp)
        Box(
            button.clip(shape).background(colors.accent.copy(alpha=.14f)).border(1.dp,colors.accent,shape)
                .clickable(role=Role.Button,onClickLabel="Buy ${quote.title}") { onSpend(quote.action) },
            contentAlignment=Alignment.Center,
        ) { CoinAmount(quote.price,color=colors.accent,style=Type.subhead) }
        return
    }
    val label = when {
        quote.acquired || blocked == "Max rank" -> blocked ?: "Owned"
        !canSpend -> "Stage shop only"
        else -> blocked ?: "Buy · ${quote.price} coins"
    }
    DepotAction(label, { onSpend(quote.action) }, button,enabled=false)
}

@Composable
internal fun ArsenalPassivesScreen(
    arsenal: ArsenalRunShop,
    coins: Int,
    canSpend: Boolean,
    onSpend: (Int) -> Unit,
    onBack: () -> Unit,
    backLabel: String,
) {
    val colors = Theme.colors
    BackHandler(onBack = onBack)
    AdaptiveMenu {
        Column(Modifier.fillMaxSize().background(colors.ground).menuBackGesture(onBack).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().height(40.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DepotAction(backLabel, onBack, Modifier.width(70.dp).fillMaxHeight())
                FitText("Campaign passives", 19f, colors.ink, Modifier.weight(1f), true)
                CoinAmount(coins)
            }
            ArsenalPassives(arsenal, canSpend, onSpend)
        }
    }
}

private val passivePositions = listOf(
    Offset(.50f,.28f),Offset(.38f,.12f),Offset(.63f,.12f),
    Offset(.72f,.50f),Offset(.87f,.34f),Offset(.87f,.65f),
    Offset(.50f,.72f),Offset(.38f,.88f),Offset(.63f,.88f),
    Offset(.28f,.50f),Offset(.13f,.34f),Offset(.13f,.65f),
)

@Composable
internal fun ArsenalPassives(arsenal: ArsenalRunShop, canSpend: Boolean, onSpend: (Int) -> Unit) {
    val colors = Theme.colors
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val choice = arsenal.passives[selected]
    val passive = ArsenalPassive.entries[selected]
    Row(Modifier.fillMaxSize().testTag("arsenal-passives"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.weight(.68f).fillMaxHeight().depotPanel().padding(horizontal = 4.dp)) {
            val diameter = (maxHeight * .19f).coerceIn(31.dp,55.dp)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Free passive hub" }) {
                val hub = center
                fun anchor(pos: Offset) = Offset(pos.x * size.width, pos.y * size.height)
                drawCircle(colors.accent, 7.dp.toPx(), hub)
                for (node in ArsenalPassive.entries) {
                    val start = node.previous?.let { anchor(passivePositions[it.ordinal]) } ?: hub
                    val end = anchor(passivePositions[node.ordinal])
                    drawLine(if (arsenal.passives[node.ordinal].acquired) colors.accent else colors.ink2.copy(alpha=.52f),
                        start, end, 2.dp.toPx())
                }
            }
            Box(Modifier.align(Alignment.Center).size(diameter).background(colors.raised,CircleShape)
                .border(1.dp,colors.accent,CircleShape),contentAlignment=Alignment.Center) {
                FitText("Core",12f,colors.accent,bold=true)
            }
            for (node in ArsenalPassive.entries) {
                val pos = passivePositions[node.ordinal]
                val quote = arsenal.passives[node.ordinal]
                val color=when(node.branch) {
                    ArsenalPassiveBranch.OFFENSE -> colors.danger
                    ArsenalPassiveBranch.FIRING -> colors.rare
                    ArsenalPassiveBranch.SURVIVAL -> colors.accent
                    ArsenalPassiveBranch.MOBILITY -> colors.coin
                }
                val focused=selected==node.ordinal
                Box(
                    Modifier.offset(maxWidth*pos.x-diameter/2,maxHeight*pos.y-diameter/2)
                        .size(diameter).testTag("arsenal-passive-${node.ordinal}").clip(CircleShape)
                        .background(if(focused || quote.acquired) color.copy(alpha=.20f).compositeOver(colors.raised) else colors.raised)
                        .border(if(focused) 2.dp else 1.dp,if(focused || quote.acquired || node.depth==0) color else colors.line,CircleShape)
                        .clickable(role=Role.Button) { selected=node.ordinal }.padding(3.dp),
                    contentAlignment=Alignment.Center,
                ) {
                    FitText(node.title,11f,if(focused) colors.ink else colors.ink2,maxLines=2)
                }
            }
        }
        Column(
            Modifier.weight(.32f).fillMaxHeight().depotPanel().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                val branch = passive.branch.name.lowercase().replaceFirstChar { it.uppercase() }
                FitText("$branch · ${arsenal.passives.count { it.acquired }} / ${ArsenalPassive.entries.size} owned",
                    14f, colors.accent, Modifier.fillMaxWidth())
                FitText(choice.title, 21f, colors.ink, Modifier.fillMaxWidth(), true)
                FitText(choice.effect, 15f, colors.ink2, Modifier.fillMaxWidth(), maxLines = 4)
                val prerequisite=passive.previous
                if(prerequisite==null) FitText("Connected to the core",12f,colors.ink2,Modifier.fillMaxWidth())
                else FitText("Follows ${prerequisite.title}",12f,colors.ink2,Modifier.fillMaxWidth())
            }
            ArsenalPurchaseButton(choice, canSpend, onSpend, Modifier.fillMaxWidth())
        }
    }
}
