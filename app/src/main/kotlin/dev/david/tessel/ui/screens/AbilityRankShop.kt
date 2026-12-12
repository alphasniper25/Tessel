package dev.david.tessel.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.*
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.platform.store.EffectsQuality
import dev.david.tessel.platform.game.ArsenalGearAppearance
import dev.david.tessel.platform.game.TankArt
import dev.david.tessel.ui.components.*
import dev.david.tessel.ui.theme.*
import kotlin.math.*

private fun familyColor(f:CardFamily,dark:Boolean)=Color(
    if(dark)listOf(0xFFFFAA79,0xFFF19B9B,0xFFC7A6F3,0xFF88C8FF,0xFFEAC46C)[f.ordinal]
    else listOf(0xFFAE541D,0xFFAE4B58,0xFF7750A5,0xFF2868A4,0xFF93630B)[f.ordinal])
private fun category(f:CardFamily,frame:TankEvolution)=when(f){
    CardFamily.GUN->if(frame.drones)"Drone systems" else if(frame.melee)"Impact power" else "Firepower"
    CardFamily.HEALTH->"Hull & repair";CardFamily.RAM->"Impact & defense";CardFamily.MOBILITY->"Mobility";CardFamily.ECONOMY->"Economy"
}
private fun better(k:TankMetric,a:Float,b:Float)=if(k in listOf(TankMetric.RELOAD,TankMetric.DRONE_REPLACE,TankMetric.SHIELD,TankMetric.REGEN))b<a else b>a

/** Reusable responsive, bounded-height text and grid sizing. No scrolling
 * is used by upgrade maps, their inspector, or the stats dashboard. */
@Composable
internal fun FitText(value:String,ideal:Float,color:Color,modifier:Modifier=Modifier,bold:Boolean=false,maxLines:Int=1){
    BoxWithConstraints(modifier){
        val fs=LocalDensity.current.fontScale
        val limit=(maxWidth.value/(max(1,value.length).toFloat()*.53f/maxLines)/fs).coerceAtLeast(8f)
        val height=(maxHeight.value/maxLines/1.22f/fs).coerceAtLeast(8f)
        val n=min(ideal,min(limit,height))
        Text(value,(if(bold)Type.headline else Type.caption).copy(fontSize=n.sp,lineHeight=(n*1.17f).sp),color,maxLines=maxLines)
    }
}
@Composable
internal fun SmallButton(text:String,action:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,active:Boolean=false,hold:Boolean=false){
    val c=Theme.colors
    Box(modifier.height(40.dp).clip(RoundedCornerShape(8.dp))
        .background(if(active)c.accent.copy(alpha=.20f) else c.track)
        .border(1.dp,if(active)c.accent else c.line,RoundedCornerShape(8.dp))
        .then(if(hold)Modifier.repeatPurchase(enabled,action) else Modifier.clickable(enabled=enabled,onClick=action)).padding(horizontal=6.dp),contentAlignment=Alignment.Center){
        FitText(text,14f,if(!enabled)c.ink3 else if(active)c.accent else c.ink,bold=true,maxLines=2)
    }
}
@Composable
private fun StatCell(title:String,value:String,modifier:Modifier=Modifier,tint:Color=Theme.colors.ink){
    val c=Theme.colors
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(c.raised)
        .padding(horizontal=6.dp,vertical=3.dp),
        verticalArrangement=Arrangement.Center){
        FitText(title,12f,c.ink2,Modifier.weight(.46f).fillMaxWidth())
        FitText(value,18f,tint,Modifier.weight(.54f).fillMaxWidth(),bold=true)
    }
}
/** One camera per active run, retained across tabs, stages and overlays. */
class UpgradeMapSession{
    var frame by mutableIntStateOf(-1);private set
    var camera by mutableStateOf(UpgradeMapCamera())
    var selected by mutableIntStateOf(-1)
    var selectedRank by mutableIntStateOf(0)
        private set
    fun inspect(id: Int, rank: Int = 0) { selected = id; selectedRank = rank }
    fun useFrame(f:TankEvolution){if(frame!=f.ordinal){frame=f.ordinal;camera=UpgradeMapCamera();inspect(-1)}}
    fun clear(){frame=-1;camera=UpgradeMapCamera();inspect(-1)}
    companion object{
        val StateSaver=listSaver<UpgradeMapSession,Number>(
            save={listOf(it.frame,it.camera.zoom,it.camera.x,it.camera.y,it.selected,it.selectedRank)},
            restore={v->UpgradeMapSession().apply{
                when(v.size){
                    5,6->{
                        frame=v[0].toInt()
                        camera=UpgradeMapCamera(v[1].toFloat(),v[2].toFloat(),v[3].toFloat())
                        inspect(v[4].toInt(), v.getOrNull(5)?.toInt() ?: 0)
                    }
                    // Builds 59–60 saved a frame, a family and the selected upgrade.
                    3->{frame=v[0].toInt();selected=v[2].toInt()}
                }
            }})
    }
}
@Composable
fun rememberUpgradeMapSession()=rememberSaveable(saver=UpgradeMapSession.StateSaver){UpgradeMapSession()}

@Composable
private fun UpgradeCanvas(
    shop: ShopView, map: UpgradeNetwork, camera: UpgradeMapCamera, selected: Int, selectedRank: Int,
    onCamera: (UpgradeMapCamera) -> Unit, onInspect: (Int, Int) -> Unit, modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    val data = shop.ability ?: return
    val palette = upgradeRarityPalette()
    val art = remember { TankArt() }
    val gearAppearance = remember(shop.classPreviewEquipment) { ArsenalGearAppearance.of(shop.classPreviewEquipment) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER } }
    val liveCam by rememberUpdatedState(camera)
    val liveMap by rememberUpdatedState(map)
    val liveInspect by rememberUpdatedState(onInspect)
    val moveCamera by rememberUpdatedState(onCamera)
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    fun zoomFromCenter(factor: Float): Boolean {
        val w = viewport.width.toFloat()
        val h = viewport.height.toFloat()
        if (w <= 0f || h <= 0f) return false
        moveCamera(liveCam.gesture(w, h, liveMap, w / 2f, h / 2f, 0f, 0f, factor))
        return true
    }
    val offers = remember(shop.offers) { currentUpgradeOffers(shop) }
    val byLane = remember(offers) { offers.groupBy { it.upgradeId } }
    val pulse = remember { Animatable(0f) }
    val rarityHistory = data.ownedRarities
    var previous by remember(shop.frame) { mutableStateOf(data.ranks.copyOf()) }
    var previousRarity by remember(shop.frame) { mutableStateOf(rarityHistory) }
    var acquired by remember(shop.frame) { mutableStateOf(emptySet<Pair<Int, Int>>()) }
    LaunchedEffect(data.ranks.toList(), rarityHistory) {
        acquired = buildSet {
            for (id in data.ranks.indices) {
                for (rank in (previous[id] + 1)..data.ranks[id]) add(id to rank)
                for ((i, rarity) in rarityHistory.getOrNull(id).orEmpty().withIndex()) {
                    if (rarity.ordinal > (previousRarity.getOrNull(id)?.getOrNull(i)?.ordinal ?: rarity.ordinal)) add(id to i + 1)
                }
            }
        }
        previous = data.ranks.copyOf()
        previousRarity = rarityHistory
        if (acquired.isNotEmpty()) { pulse.snapTo(1f); pulse.animateTo(0f, tween(650)) }
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FitText("${(camera.zoom * 100).roundToInt()}% · ${shop.frame.label}", 12f, c.ink2,
                Modifier.weight(1f).testTag("upgrade-map-scale").semantics(mergeDescendants = true) {})
            val availability = "${offers.count { it.affordable }} Affordable · ${offers.size}/$SHOP_SLOTS"
            FitText(availability, 12f, c.accent, Modifier.widthIn(max = 146.dp))
        }
        Canvas(Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { next ->
            if (viewport != next && next.width > 0 && next.height > 0)
                moveCamera(liveCam.resized(viewport.width.toFloat(), viewport.height.toFloat(),
                    next.width.toFloat(), next.height.toFloat(), liveMap).bounded(next.width.toFloat(), next.height.toFloat(), liveMap))
            viewport = next
        }.testTag("upgrade-map")
            .semantics {
                contentDescription = "Upgrade map for ${shop.frame.label}. ${map.nodes.size} ranks. Drag and pinch to zoom."
                customActions = listOf(
                    CustomAccessibilityAction("Zoom in") { zoomFromCenter(1.33f) },
                    CustomAccessibilityAction("Zoom out") { zoomFromCenter(.75f) },
                    CustomAccessibilityAction("Reset map view") { moveCamera(UpgradeMapCamera()); true },
                ) + map.lanes.map { lane ->
                    CustomAccessibilityAction("Inspect " + Upgrades.cardName(lane.id, shop.frame, utility = data.utilityEnabled)) {
                        liveInspect(lane.id, 0); true
                    }
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, z, _ ->
                    moveCamera(liveCam.gesture(size.width.toFloat(), size.height.toFloat(), liveMap,
                        centroid.x, centroid.y, pan.x, pan.y, z))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { at ->
                    val node = liveCam.hitNode(liveMap, size.width.toFloat(), size.height.toFloat(), at.x, at.y, 10.dp.toPx())
                    liveInspect(node?.id ?: -1, node?.rank ?: 0)
                }
            }) {
            val w = size.width
            val h = size.height
            val scale = camera.scale(w, h, map)
            fun pos(x: Float, y: Float) = Offset(camera.sx(x, w, h, map), camera.sy(y, w, h, map))
            fun text(v: String, at: Offset, sz: Float, tint: Color) {
                paint.color = tint.toArgb(); paint.textSize = sz
                drawContext.canvas.nativeCanvas.drawText(v, at.x, at.y + sz * .34f, paint)
            }
            val r = UpgradeNetwork.NODE_RADIUS * scale
            val hub = pos(0f, 0f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))
            fun link(parts: List<UpgradeMapEdge>, tint: Color, width: Float, dashed: Boolean = false) {
                val first = parts.first().a
                val point = pos(first.x, first.y)
                val path = Path().apply { moveTo(point.x, point.y) }
                for (part in parts) {
                    val to = pos(part.b.x, part.b.y)
                    path.lineTo(to.x, to.y)
                }
                drawPath(path, tint, style = Stroke(width, pathEffect = if (dashed) dash else null))
            }
            for (branch in map.branches) {
                val tint = familyColor(branch.family, c.dark)
                val joint = pos(branch.x, branch.y)
                link(listOf(branch.trunk.first()), tint.copy(alpha = .64f), 1.15.dp.toPx())
                if (branch.trunk.size > 1) link(branch.trunk.drop(1), tint.copy(alpha = .74f), 1.35.dp.toPx())
                drawCircle(tint, 3.8f * scale, joint)
                for (lane in branch.lanes) {
                    val id = lane.id
                    val owned = data.ranks[id]
                    val live = byLane[id].orEmpty()
                    fun matching(rank: Int) = live.firstOrNull { it.matchesUpgradeRank(rank, owned) }
                    val active = owned > 0 || live.isNotEmpty() || id == selected
                    link(listOf(lane.entrance), tint.copy(alpha = if (active) .75f else .38f), 1.dp.toPx())
                    for ((index, path) in lane.rankPaths.withIndex()) {
                        val rank = lane.nodes[index + 1].rank
                        val activeEdge = rank <= owned || matching(rank) != null
                        val extension = rank > lane.baselineCapacity
                        link(path, tint.copy(alpha = if (activeEdge || extension) .78f else .39f),
                            (if (activeEdge || extension) 1.2.dp else .85.dp).toPx(), extension)
                    }
                    for (n in lane.nodes) {
                        val at = pos(n.x, n.y)
                        val own = n.rank <= owned
                        val offer = matching(n.rank)
                        val ready = offer?.affordable == true && !shop.selfReady && shop.perkOffers.isEmpty()
                        val currentTint = palette.forRank(data, id, n.rank, c.ink2)
                        val offeredTint = offer?.let { palette[it.rarity.ordinal] }
                        drawCircle(if (own) currentTint else c.ground, r, at)
                        drawCircle(if (own) currentTint else c.ink2.copy(alpha = .46f), r, at, style = Stroke(.8.dp.toPx()))
                        if (n.rank > lane.baselineCapacity && offeredTint == null)
                            drawCircle(tint.copy(alpha = .72f), r * 1.21f, at, style = Stroke(.8.dp.toPx(), pathEffect = dash))
                        if (offeredTint != null) {
                            if (ready) drawCircle(offeredTint.copy(alpha = .17f), r * 1.47f, at)
                            drawCircle(offeredTint.copy(alpha = if (ready) 1f else .67f), r * 1.16f, at,
                                style = Stroke((if (ready) 1.8.dp else 1.15.dp).toPx(),
                                    pathEffect = if (own || !ready) dash else null))
                        }
                        val focusRank = if (selectedRank > 0) selectedRank else (live.firstOrNull()?.upgradeRank(owned) ?: owned.coerceAtLeast(1))
                        if (id == selected && n.rank == focusRank)
                            drawCircle(c.ink, r * 1.47f, at, style = Stroke(1.05.dp.toPx()))
                        if (r >= 2.6.dp.toPx()) upgradeGlyph(id, at, r * .61f,
                            if (own) c.ground else offeredTint ?: tint.copy(alpha = .72f), utility = data.utilityEnabled)
                        if (own && (id to n.rank) in acquired && pulse.value > 0f)
                            drawCircle(currentTint.copy(alpha = pulse.value * .75f), r * (1.15f + (1f - pulse.value) * .85f),
                                at, style = Stroke(2.dp.toPx()))
                    }
                }
            }
            val hr = max(11.dp.toPx(), 28f * scale)
            val hubClearance = hr + 1.dp.toPx()
            val occupied = mutableListOf<androidx.compose.ui.geometry.Rect>()
            for (branch in map.branches) {
                val at = pos(branch.labelX, branch.labelY)
                val title = category(branch.family, shop.frame).uppercase()
                val sz = max(8.dp.toPx(), 12f * scale)
                paint.textSize = sz
                val half = paint.measureText(title) * .5f + 3.dp.toPx()
                val halfH = sz * .72f
                val labelX = if (abs(at.y - hub.y) < hubClearance + halfH) {
                    if (at.x >= hub.x) max(at.x, hub.x + hubClearance + half)
                    else min(at.x, hub.x - hubClearance - half)
                } else at.x
                var y = at.y
                var box = androidx.compose.ui.geometry.Rect(labelX - half, y - halfH, labelX + half, y + halfH)
                val direction = if (at.y >= hub.y) 1f else -1f
                repeat(6) {
                    if (occupied.any { it.overlaps(box) }) {
                        y += direction * (halfH * 2f + 2.dp.toPx())
                        box = androidx.compose.ui.geometry.Rect(labelX - half, y - halfH, labelX + half, y + halfH)
                    }
                }
                if (occupied.any { it.overlaps(box) }) continue
                occupied += box
                paint.color = c.ground.toArgb()
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.8.dp.toPx()
                drawContext.canvas.nativeCanvas.drawText(title, labelX, y + sz * .34f, paint)
                paint.style = Paint.Style.FILL
                text(title, Offset(labelX, y), sz, familyColor(branch.family, c.dark))
            }
            drawCircle(c.ground, hr, hub)
            drawCircle(c.accent, hr, hub, style = Stroke(1.6.dp.toPx()))
            art.draw(drawContext.canvas.nativeCanvas, hub.x, hub.y, hr * .42f, .8f, -.6f, shop.character,
                shop.look, c.ink.toArgb(), c.accentFacet.toArgb(), c.ground.toArgb(), evolution = shop.frame,
                projectileRadius = data.metrics[TankMetric.SIZE.ordinal].takeIf { it.isFinite() }?.div(2f) ?:
                    TankWeaponGeometry.baseRadius(shop.frame), gear = gearAppearance)
        }
        val gearRanks = map.lanes.sumOf { (it.nodes.size - it.baselineCapacity).coerceAtLeast(0) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val gear = if (gearRanks > 0) " (+$gearRanks gear)" else ""
            FitText("${map.ids.sumOf { data.ranks[it] }} owned · ${map.nodes.size} ranks$gear", 11f, c.ink2, Modifier.weight(1f))
            FitText("Filled: owned · Ring: offer", 11f, c.ink2)
        }
    }
}

@Composable
private fun UpgradeInspector(
    shop: ShopView, lane: UpgradeLane, rank: Int, onClose: () -> Unit, onBuy: (Int) -> Unit, modifier: Modifier = Modifier,
    onPromote: (Int, Int, CardRarity) -> Unit,
    onSelectRank: (Int) -> Unit,
) {
    val c = Theme.colors
    val data = shop.ability ?: return
    val id = lane.id
    val owned = data.ranks[id]
    val offers = currentUpgradeOffers(shop).filter { it.upgradeId == id }
    val shownRank = if (rank > 0) rank.coerceIn(1, lane.nodes.size) else
        (offers.firstOrNull()?.upgradeRank(owned) ?: owned.coerceAtLeast(1)).coerceAtMost(lane.nodes.size)
    val offer = offers.firstOrNull { it.matchesUpgradeRank(shownRank, owned) }
    val cap = lane.nodes.size
    val extra = (cap - lane.baselineCapacity).coerceAtLeast(0)
    val utility = data.utilityEnabled && Upgrades.isUtility(id)
    val nextRankStage = when {
        utility -> Upgrades.utilityStage(shownRank)
        data.expandedSolo -> Upgrades.soloRankStage(shownRank, cap)
        else -> Upgrades.firstStage(id)
    }
    val buyable = offer?.affordable == true && !shop.selfReady && shop.perkOffers.isEmpty()
    val palette = upgradeRarityPalette()
    val currentRarity = data.ownedRarities.getOrNull(id)?.getOrNull(shownRank - 1) ?: offer?.promotionFrom
    val promotionPrice = currentRarity?.let { data.promotionPrices.getOrNull(id)?.get(it) }
    val tint = offer?.let { palette[it.rarity.ordinal] } ?: c.ink2
    val changed = if (offer != null) data.forecasts.getOrNull(offer.slot)?.let { after ->
        TankMetric.entries.filter { metric ->
            val a = data.metrics.getOrElse(metric.ordinal) { Float.NaN }
            val b = after.getOrElse(metric.ordinal) { Float.NaN }
            b.isFinite() && (!a.isFinite() || abs(a - b) > .0001f)
        }
    }.orEmpty() else emptyList()
    BoxWithConstraints(modifier.r4Panel().padding(7.dp).testTag("upgrade-inspector").semantics {
        customActions = buildList {
            if (shownRank > 1) add(CustomAccessibilityAction("Previous node") { onSelectRank(shownRank - 1); true })
            if (shownRank < cap) add(CustomAccessibilityAction("Next node") { onSelectRank(shownRank + 1); true })
        }
    }) {
        val compact = maxHeight < 220.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FitText(Upgrades.cardName(id, shop.frame, utility = data.utilityEnabled), 18f, c.ink, Modifier.fillMaxWidth(), true)
                    val gear = if (shownRank > lane.baselineCapacity) " · Gear" else ""
                    val capacityGear = if (extra > 0) " (+$extra gear)" else ""
                    FitText("Node $shownRank of $cap$capacityGear$gear", 12f, c.ink2, Modifier.fillMaxWidth())
                }
                SmallButton("×", onClose, Modifier.width(38.dp).testTag("close-upgrade-inspector")
                    .semantics { contentDescription = "Close upgrade details" })
            }
            val status = when {
                shownRank <= owned && currentRarity != null -> "${currentRarity.label} · owned"
                shownRank <= owned -> "Owned · rarity unavailable"
                else -> "Unowned"
            }
            if (offer == null || shownRank <= owned) {
                FitText(status, 13f, currentRarity?.let { palette[it.ordinal] } ?: c.ink2,
                    Modifier.fillMaxWidth().testTag("upgrade-owned-rarity"), true)
            }
            if (data.directPromotions && currentRarity != null && !utility) {
                val currentBonus = Upgrades.offerBlurb(id, 1, shop.frame, currentRarity, data.expandedSolo)
                FitText(currentBonus, 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
                if (promotionPrice != null) {
                    val next = CardRarity.entries[currentRarity.ordinal + 1]
                    FitText("${next.label} · $promotionPrice coins", 13f, palette[next.ordinal], Modifier.fillMaxWidth(), true)
                    FitText(Upgrades.offerBlurb(id, 1, shop.frame, next, data.expandedSolo), 12f, c.ink2,
                        Modifier.fillMaxWidth(), maxLines = 2)
                    Spacer(Modifier.weight(1f))
                    val affordable = shop.coins >= promotionPrice && !shop.selfReady && shop.perkOffers.isEmpty()
                    if (shop.coins < promotionPrice) FitText("Insufficient campaign coins", 12f, c.ink2)
                    SmallButton("Upgrade · $promotionPrice", { onPromote(id, shownRank, currentRarity) },
                        Modifier.fillMaxWidth().testTag("upgrade-promote"), enabled = affordable, active = affordable)
                } else if (currentRarity.ordinal >= CardRarity.LEGENDARY.ordinal) {
                    FitText("Maximum rarity reached", 12f, c.ink2, Modifier.fillMaxWidth())
                }
                return@Column
            }
            if (offer != null) {
                val label = when {
                    offer.promotionFrom != null -> "Promote to ${offer.rarity.label}"
                    !utility && (data.expandedSolo || UpgradeOffers.hasQuality(id)) ->
                        "${offer.rarity.label} · ${Upgrades.offerStrengthPercent(id, offer.rarity, data.expandedSolo)}% strength"
                    else -> "Purchase ${offer.rarity.label}"
                }
                FitText("$label · ${offer.price} coins", 13f, tint,
                    Modifier.fillMaxWidth().testTag("upgrade-offered-rarity"), true)
            }
            val description = when {
                utility -> Upgrades.utilityBlurb(id)
                offer?.promotionFrom != null -> "Improves this rank without using another slot."
                offer != null -> Upgrades.offerBlurb(id, offer.levels, shop.frame, offer.rarity, data.expandedSolo)
                currentRarity != null && UpgradeOffers.hasQuality(id) ->
                    "Current strength · ${Upgrades.offerStrengthPercent(id, currentRarity, data.expandedSolo)}%"
                else -> Upgrades.cardBlurb(id, 1, shop.frame)
            }
            FitText(description, 12f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            if (utility && id == Upgrades.UPGRADE_LUCK) {
                FitText("Luck ${data.luckPoints}" + offerOdds(data.rarityWeights), 11f, c.ink2, Modifier.fillMaxWidth(), maxLines = 2)
            }
            if (offer != null) {
                val slotStatus = if (offer.promotionFrom != null && !utility) {
                    val previous = Upgrades.offerStrengthPercent(id, offer.promotionFrom, data.expandedSolo)
                    val next = Upgrades.offerStrengthPercent(id, offer.rarity, data.expandedSolo)
                    "$previous% → $next% strength · $owned / $cap owned"
                } else "Rank $owned → ${owned + offer.levels} / $cap"
                FitText(slotStatus, 12f, c.ink2, Modifier.fillMaxWidth())
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    if (changed.isNotEmpty()) {
                        val cols = if (changed.size > 2 || maxHeight < 66.dp) 2 else 1
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (row in changed.chunked(cols)) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (metric in row) {
                                    val before = data.metrics[metric.ordinal]
                                    val after = data.forecasts[offer.slot][metric.ordinal]
                                    StatCell(tankStatLabel(metric, shop.frame),
                                        "${formatTankMetric(metric, before)} → ${formatTankMetric(metric, after)}",
                                        Modifier.weight(1f).fillMaxHeight(), if (!before.isFinite() || better(metric, before, after)) c.accent else c.ink)
                                }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                if (!buyable) FitText(if (shop.selfReady) "Waiting for team" else "Requires ${offer.price} coins",
                    12f, c.ink2, Modifier.fillMaxWidth())
                SmallButton("${if (offer.promotionFrom != null) "Promote" else "Buy"} ${offer.price}", { onBuy(offer.slot) },
                    Modifier.fillMaxWidth().testTag("upgrade-buy-${offer.slot}"), enabled = buyable, active = buyable)
            } else {
                val note = when {
                    shownRank > owned && nextRankStage > shop.stage -> "Next rank at stage $nextRankStage"
                    offers.isNotEmpty() -> "There is an offer for another node in this branch."
                    else -> "No current offer for this node."
                }
                FitText(note, 13f, c.ink2, Modifier.weight(1f).fillMaxWidth(), maxLines = 2)
                if (extra > 0) FitText("$extra equipment ranks", 11f, c.ink2, Modifier.fillMaxWidth())
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun AbilityRankShop(shop: ShopView, onBuy: (Int) -> Unit, onLock: (Int, Boolean) -> Unit, session: UpgradeMapSession = rememberUpgradeMapSession(),
    onPromote: (Int, Int, CardRarity) -> Unit = { _, _, _ -> },
) {
    val data = shop.ability ?: return
    val map = remember(shop.frame, data.opportunityGrades, data.expandedSolo, data.revisedProgression, data.utilityEnabled,
        shop.classPreviewEquipment, data.ranks.contentHashCode()) {
        if (data.revisedProgression) UpgradeNetwork.createWithAffinities(shop.frame, data.utilityEnabled) { id ->
            maxOf(ArsenalUpgradeOpportunities.extraRanks(shop.classPreviewEquipment, shop.frame, id),
                data.ranks[id] - Upgrades.runCap(id, true))
        } else UpgradeNetwork.createWithEquipment(shop.frame, data.opportunityGrades, data.expandedSolo, data.utilityEnabled)
    }
    LaunchedEffect(shop.frame) { session.useFrame(shop.frame) }
    val camera = if (session.frame == shop.frame.ordinal) session.camera else UpgradeMapCamera()
    val selected = if (session.frame == shop.frame.ordinal) session.selected else -1
    val lane = map.lanes.firstOrNull { it.id == selected }
    fun choose(id: Int, rank: Int) { session.useFrame(shop.frame); session.inspect(id, rank) }
    fun move(cam: UpgradeMapCamera) { session.useFrame(shop.frame); session.camera = cam }
    BackHandler(enabled = lane != null) { session.inspect(-1) }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("upgrade-network")) {
        val canvas: @Composable (Modifier) -> Unit = {
            UpgradeCanvas(shop, map, camera, selected, session.selectedRank, ::move, ::choose, it)
        }
        val panel: @Composable (Modifier) -> Unit = { modifier ->
            if (lane != null) UpgradeInspector(shop, lane, session.selectedRank, { session.inspect(-1) }, onBuy, modifier, onPromote) { choose(lane.id, it) }
            else CurrentUpgradeOffers(shop, ::choose, modifier)
        }
        if (maxWidth >= maxHeight * 1.35f) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val details = .28f
                canvas(Modifier.weight(1f - details).fillMaxHeight())
                panel(Modifier.weight(details).fillMaxHeight())
            }
        } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            canvas(Modifier.weight(.53f).fillMaxWidth())
            panel(Modifier.weight(.47f).fillMaxWidth())
        }
    }
}

/** All reward cards remain mandatory and use the original reward transaction. */
@Composable
private fun RewardChoices(shop: ShopView, effectsQuality: EffectsQuality, onPerk: (Int) -> Unit) {
    val c=Theme.colors;val choices=shop.perkOffers.filter{it.id!=TankEvolution.STAY_BASIC&&it.name!="Stay Basic"}
    BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(c.surface).padding(8.dp)){
        val landscape=maxWidth>=maxHeight*1.4f
        val columns=if(landscape)choices.size.coerceAtLeast(1) else min(2,choices.size.coerceAtLeast(1))
        val portraitWeight = if (maxHeight < 250.dp) .74f else .64f
        Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
            FitText(if(choices.any{it.evolution!=null})"Choose your class" else "Choose your boss reward",18f,c.ink,Modifier.fillMaxWidth(),true)
            for(row in choices.chunked(columns))Row(Modifier.weight(1f).fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                for(offer in row)Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.raised).border(1.dp,c.perk,RoundedCornerShape(10.dp)).padding(7.dp)){
                    FitText(offer.name,16f,c.ink,Modifier.fillMaxWidth(),true,maxLines=2)
                    if (offer.evolution != null) R4TankPreview(
                        offer.evolution, shop.classPreviewEquipment,
                        Modifier.weight(portraitWeight).fillMaxWidth().padding(vertical = 3.dp)
                            .testTag("evolution-preview-${offer.evolution.ordinal}"),
                        shop.character, shop.look, effectsQuality = effectsQuality, combatPreview = true,
                        runFinishes = shop.classPreviewFinishes,
                        accessibilityLabel = "${offer.evolution.label}, ${TankWeaponGeometry.pattern(offer.evolution)}",
                    )
                    FitText(offer.blurb,13f,c.ink2,Modifier.weight(if(offer.evolution==null)1f else 1f - portraitWeight).fillMaxWidth(),maxLines=5)
                    SmallButton(if(offer.evolution!=null)"Choose class" else "Take",{onPerk(offer.id)},Modifier.fillMaxWidth(),enabled=!shop.selfReady,active=true)
                }
                repeat(columns-row.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}

/** The campaign rank map, current offers and stats share one stage-shop workspace. */
@Composable
fun UpgradeWorkspace(shop:ShopView,vibrate:Boolean,onBuy:(Int)->Unit,onHeal:()->Unit,onReroll:()->Unit,onNext:()->Unit,
    onPerk:(Int)->Unit,onLock:(Int,Boolean)->Unit,onSave:()->Unit,onDev:(()->Unit)?=null,session:UpgradeMapSession=rememberUpgradeMapSession(),xpNotice:String="",
    onContract: ((dev.david.tessel.core.sim.StageContract) -> Unit)? = null,
    effectsQuality: EffectsQuality = EffectsQuality.MEDIUM,
    onPromote: (Int, Int, CardRarity) -> Unit = { _, _, _ -> },
) {
    val c=Theme.colors;val view=LocalView.current
    fun feedback(){if(vibrate)view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)}
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var exit by rememberSaveable{mutableStateOf(false)}
    var contractOpen by rememberSaveable { mutableStateOf(false) }
    val pending=shop.perkOffers.isNotEmpty()
    val arsenal=shop.arsenal!=null
    val tabs = listOf(if (pending) "Boss reward" else "Upgrade Tree", "Stats")
    BackHandler{if(contractOpen)contractOpen=false else if(exit)exit=false else if(tab!=0)tab=0 else if(session.selected>=0)session.inspect(-1) else exit=true}
    Column(Modifier.fillMaxSize().background(c.ground).windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal=8.dp,vertical=5.dp).testTag("upgrade-workspace"),verticalArrangement=Arrangement.spacedBy(5.dp)){
        BoxWithConstraints(Modifier.fillMaxWidth()){
            val wide=maxWidth>=610.dp
            val summary:@Composable RowScope.()->Unit={
                if (shop.coop && !shop.devPreview) SmallButton("Save co-op run",{exit=true},Modifier.width(100.dp))
                else SmallButton(if(arsenal) "Pause" else "Exit",{exit=true},Modifier.width(if(arsenal) 62.dp else 51.dp))
                Column(Modifier.weight(1f)){
                    FitText(if(shop.rehearsalBossStage>0)"Prep ${shop.stage} · Boss ${shop.rehearsalBossStage}" else if(shop.devPreview)"TEST · Stage ${shop.stage}" else "Stage ${shop.stage} cleared",16f,c.ink,Modifier.fillMaxWidth(),true)
                    if(xpNotice.isNotEmpty())FitText(xpNotice,11f,c.accent,Modifier.fillMaxWidth())
                    FitText("${shop.hp}/${shop.maxHp} HP"+if(shop.coop)" · ${shop.readyCount}/${shop.teamSize} ready" else "",12f,c.ink2,Modifier.fillMaxWidth())
                }
                CoinAmount(shop.coins,style=Type.headline)
                if(onDev!=null)SmallButton("Dev",onDev,Modifier.width(42.dp))
            }
            if(wide)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp),content=summary)
                Segmented(tabs,tab,{tab=it;feedback()},Modifier.weight(1.2f))
            }else Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp),content=summary)
                Segmented(tabs,tab,{tab=it;feedback()})
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()){
            when{
                exit->Column(Modifier.fillMaxSize().background(c.surface,RoundedCornerShape(10.dp)).padding(12.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                    Text(if(shop.devPreview)"Leave this test run?" else if(shop.coop)"Save and stop for everyone?" else "Save this shop and return home?",Type.headline,c.ink)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        SecondaryButton("Cancel",{exit=false})
                        PrimaryButton(if(shop.devPreview)"Exit trial" else if(shop.coop)"Save co-op run" else "Save & Exit",onSave)
                    }
                }
                pending && tab==0->RewardChoices(shop,effectsQuality){feedback();onPerk(it)}
                tab==1->TankShopStats(shop)
                else->AbilityRankShop(shop,{feedback();onBuy(it)},{slot,v->feedback();onLock(slot,v)},session) { id, rank, from ->
                    feedback()
                    onPromote(id, rank, from)
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.CenterVertically){
            if(pending){
                val skip=shop.perkOffers.firstOrNull{it.id==TankEvolution.STAY_BASIC||it.name=="Stay Basic"}
                if(skip!=null)SmallButton("Stay Basic",{feedback();onPerk(skip.id)},Modifier.weight(1f),enabled=!shop.selfReady)
                else FitText("Choose one reward",15f,c.perk,Modifier.weight(1f))
            }else{
                SmallButton("Heal +${shop.healAmount} · ${shop.healPrice} · ${shop.healsLeft} left",{feedback();onHeal()},Modifier.weight(1.25f),shop.canHeal&&!shop.selfReady&&!exit)
                val noStock = currentUpgradeOffers(shop).isEmpty()
                val rerollText = when {
                    noStock && upgradeProgressionComplete(shop) -> "All ranks complete"
                    noStock && shop.ability?.eligibleOfferCount == 0 -> "No offers this stage"
                    !shop.canReroll && shop.coins < shop.rerollPrice -> "Reroll needs ${shop.rerollPrice} coins"
                    shop.freeRefreshesLeft > 0 -> "Reroll · FREE (${shop.freeRefreshesLeft})"
                    else -> "Reroll · ${shop.rerollPrice}"
                }
                SmallButton(rerollText,{feedback();onReroll()},Modifier.weight(1f),shop.canReroll&&!shop.selfReady&&!exit)
            }
            if (!pending && shop.contractDifficulty != null && onContract != null)
                SmallButton("Contracts", { contractOpen = true }, Modifier.weight(.72f), enabled = !exit)
            SmallButton(if(shop.selfReady)"Not Ready" else if(shop.coop)"Ready" else if(shop.rehearsalBossStage==shop.stage+1)"Fight boss" else if(shop.rehearsalBossStage>0)"Next shop" else if(arsenal)"Continue · Stage ${shop.stage+1}" else "Next Stage",{feedback();onNext()},Modifier.weight(.95f),(!pending||shop.selfReady)&&!exit,active=true)
        }
    }
    if (contractOpen && shop.contractDifficulty != null && onContract != null) {
        ContractPanel(shop.contractDifficulty, shop.stage + 1, { contractOpen = false }) {
            contractOpen = false
            feedback()
            onContract(it)
        }
    }
}
