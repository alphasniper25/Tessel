package dev.david.tessel.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.balance.GameBalance
import dev.david.tessel.core.content.*
import dev.david.tessel.core.sim.OVERCLOCK_TICKS
import dev.david.tessel.core.sim.PlayerState
import dev.david.tessel.core.sim.TICK_HZ
import dev.david.tessel.platform.game.PerkOffer
import dev.david.tessel.platform.game.ShopView
import dev.david.tessel.ui.theme.Theme
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private const val REWARD_RETRY_MS = 1800L

@Composable
internal fun RunRewardChoices(shop: ShopView, onReward: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Theme.colors
    val offers = shop.perkOffers
    val stay = offers.firstOrNull { it.id == TankEvolution.STAY_BASIC }
    val cards = offers.filterNot { it.id == TankEvolution.STAY_BASIC }
    var pending by remember(shop.stage, offers.map { it.id }) { mutableStateOf<Int?>(null) }
    var canRetry by remember(shop.stage, offers.map { it.id }) { mutableStateOf(false) }
    LaunchedEffect(pending, canRetry) {
        if (pending != null && !canRetry) {
            delay(REWARD_RETRY_MS)
            canRetry = true
        }
    }

    fun enabled(id: Int) = !shop.selfReady && (pending == null || pending == id && canRetry)
    fun choose(id: Int) {
        if (!enabled(id)) return
        canRetry = false
        pending = id
        onReward(id)
    }

    BoxWithConstraints(modifier.testTag("run-reward-choices")) {
        val columns = minOf(cards.size.coerceAtLeast(1), if (maxWidth < 510.dp) 2 else 4)
        val wideHeading = maxWidth >= 660.dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth().height(if (stay == null) 23.dp else 34.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val heading = when {
                    cards.any { it.evolution != null } -> "Choose your class"
                    cards.singleOrNull()?.id == Perks.FINAL_FORM -> "Final form"
                    else -> "Choose your boss reward"
                }
                FitText(heading, 17f, c.ink, Modifier.weight(1f), bold = true)
                val status = when {
                    canRetry -> "Choice unconfirmed"
                    pending != null -> if (shop.coop) "Waiting for confirmation" else "Applying choice"
                    cards.any { it.evolution != null } -> "Base frame stats"
                    else -> "Choose one"
                }
                FitText(status, 11f, c.ink2)
                if (stay != null) {
                    val label = when {
                        pending != stay.id -> "Stay Basic"
                        canRetry -> "Retry Stay Basic"
                        else -> "Stay Basic · Pending"
                    }
                    FitText(if (wideHeading) stay.blurb else "Keep your current frame.",
                        10f, c.ink2, Modifier.weight(.9f), maxLines = 2)
                    DepotAction(label, { choose(stay.id) }, Modifier.width(125.dp).fillMaxHeight().testTag("stay-basic"),
                        enabled = enabled(stay.id))
                }
            }
            if (cards.isEmpty()) Spacer(Modifier.weight(1f))
            for (row in cards.chunked(columns)) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (offer in row) {
                        RunRewardCard(shop, offer, pending == offer.id, canRetry, enabled(offer.id), { choose(offer.id) },
                            Modifier.weight(1f).fillMaxHeight())
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun RunRewardCard(
    shop: ShopView, offer: PerkOffer, selected: Boolean, canRetry: Boolean,
    enabled: Boolean, choose: () -> Unit, modifier: Modifier,
) {
    val c = Theme.colors
    val frame = offer.evolution
    val finalForm = offer.id == Perks.FINAL_FORM
    val tank = frame ?: shop.frame.takeIf { finalForm }
    val shape = RoundedCornerShape(8.dp)
    val tint = if (selected) c.accent else c.perk
    Column(modifier.clip(shape).background(if (selected) c.track else c.surface)
        .border(1.dp, tint.copy(alpha = if (selected) 1f else .62f), shape)
        .padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FitText(offer.name, 16f, c.ink, Modifier.fillMaxWidth().height(21.dp), bold = true)
        if (tank != null) {
            FitText("${PassiveExpansion.family(tank).title} · ${TankWeaponGeometry.pattern(tank)}",
                11f, tint, Modifier.fillMaxWidth().height(15.dp), bold = true)
            R4TankPreview(tank, shop.classPreviewEquipment,
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(c.ground)
                    .testTag("evolution-preview-${tank.ordinal}"),
                shop.character, shop.look, animated = false, runFinishes = shop.classPreviewFinishes,
                accessibilityLabel = "${tank.label}, ${TankWeaponGeometry.pattern(tank)}")
            if (frame != null) {
                val values = remember(frame) { frameValues(frame) }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    for (line in values) FitText(line, 11f, c.ink, Modifier.fillMaxWidth(), bold = true)
                }
            }
            FitText(if (finalForm) finalFormEffect(tank) else offer.blurb, 11f, c.ink2,
                Modifier.fillMaxWidth().height(if (finalForm) 23.dp else 29.dp), maxLines = 3)
        } else {
            val details = perkDetails(offer, shop)
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(c.ground),
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(41.dp)) {
                    skillGlyph(details.icon, center, size.minDimension * .38f, tint)
                }
            }
            Column(Modifier.fillMaxWidth().height(78.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FitText(details.category, 11f, tint, Modifier.fillMaxWidth(), bold = true)
                FitText(details.effect, 13f, c.ink, Modifier.fillMaxWidth().heightIn(max = 38.dp), bold = true, maxLines = 3)
                if (details.condition.isNotEmpty())
                    FitText(details.condition, 11f, c.ink2, Modifier.fillMaxWidth().heightIn(max = 24.dp), maxLines = 2)
            }
        }
        val action = when {
            selected && canRetry -> "Retry choice"
            selected -> "Choice pending"
            frame != null -> "Choose class"
            finalForm -> "Unlock final form"
            else -> "Take perk"
        }
        DepotAction(action, choose, Modifier.height(34.dp).fillMaxWidth().testTag("run-reward-${offer.id}"),
            enabled = enabled, primary = selected)
    }
}

private fun frameValues(frame: TankEvolution): List<String> {
    // Unmodified chassis baseline. Equipment and the current run's ranks are separate.
    val pilot = PlayerState().apply { reset(1); evolution[0] = frame }
    fun stat(value: Float) = String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    val hit = when {
        frame.melee -> "Ram ${stat(pilot.ramStrikeDamage(0))}"
        frame.drones -> "Drone hit ${stat(pilot.droneImpact(0))}"
        else -> "Projectile ${stat(pilot.damage(0))}"
    }
    val pace = when {
        frame.melee -> "Shield ${stat(pilot.shieldTicks(0).toFloat() / TICK_HZ)} s"
        frame.drones -> "${pilot.droneCapacity(0)} drones · ${stat(pilot.droneReplacementTicks(0).toFloat() / TICK_HZ)} s refill"
        else -> "${stat(1f / pilot.fireRate(0))} s reload · ${stat(pilot.range(0) / WORLD_UNITS_PER_METER)} m"
    }
    return listOf(hit, pace, "${pilot.maxHp[0] + frame.hullBonus} HP · ${stat(pilot.moveSpeed(0) / WORLD_UNITS_PER_METER)} m/s")
}

private data class RewardPerk(val icon: SkillBonus, val category: String, val effect: String, val condition: String = "")

private fun perkDetails(offer: PerkOffer, shop: ShopView): RewardPerk = with(GameBalance.Tanks.Perks) {
    val xp = shop.runLevel != null
    val melee = shop.frame.melee
    fun legacy(effect: String, icon: SkillBonus) = RewardPerk(icon, "Legacy coin shop", effect,
        if (xp) "Applies to coin shops only. SP costs stay the same." else "")
    when (offer.id) {
        Perks.SECOND_WIND -> RewardPerk(SkillBonus.HEALTH, "Survival", "Survive a lethal hit with 1 HP.", "Once per stage.")
        Perks.THICK_SKIN -> RewardPerk(SkillBonus.HEALTH, "Survival", "+2 max HP, immediately filled.")
        Perks.SIPHON -> RewardPerk(SkillBonus.PICKUP, if (xp) "Growth" else "Economy",
            if (xp) "+${(siphonShare * 100).roundToInt()} percentage points to Growth." else offer.blurb,
            if (xp && shop.coop) "The team uses its highest Growth value." else "")
        Perks.OVERCLOCK -> RewardPerk(SkillBonus.FIRE_RATE, "Weapon tempo",
            "+${bonus(overclockRate)}% ${if (shop.frame.drones) "drone replacement rate" else "fire rate"}.",
            "After ${OVERCLOCK_TICKS / TICK_HZ}s without taking a hit." + if (melee) " Projectile effect." else "")
        Perks.HEAVY_ROUNDS -> RewardPerk(SkillBonus.DAMAGE, "Weapon power", when {
            shop.frame.drones -> "+${bonus(heavyRoundsDamage)}% drone impact and +1 target per strike."
            else -> "+${bonus(heavyRoundsDamage)}% projectile damage and +1 pierce."
        }, if (melee) "Applies to projectiles." else if (shop.frame.drones) "Drone target limit still applies." else "")
        Perks.QUICK_FEET -> RewardPerk(SkillBonus.SPEED, "Mobility", "+${bonus(quickFeetMove)}% movement speed.")
        Perks.MAGNET_CORE -> RewardPerk(SkillBonus.PICKUP, "Pickups", "×${magnetFactor.toInt()} pickup reach for ${if (xp) "XP orbs" else "coins"}.")
        Perks.LAST_STAND -> RewardPerk(SkillBonus.DAMAGE, "Weapon power", "+${bonus(lastStandDamage)}% damage.", "Active at 2 HP or less.")
        Perks.SHOCKWAVE -> RewardPerk(SkillBonus.DAMAGE, "Counterattack",
            "${GameBalance.Global.Combat.shockwaveDamage.toInt()} base damage to nearby enemies after taking a hit.",
            if (melee) "Requires movement. Bosses are excluded." else "Bosses are excluded.")
        Perks.HAGGLER -> legacy(offer.blurb, SkillBonus.CARD_DISCOUNT)
        in Perks.REFRESH_I..Perks.REFRESH_III -> legacy(offer.blurb, SkillBonus.FREE_REFRESH)
        in Perks.FORTUNE_I..Perks.FORTUNE_III -> legacy(offer.blurb, SkillBonus.LUCK)
        in Perks.TRADE_I..Perks.TRADE_III -> legacy(offer.blurb, SkillBonus.CARD_DISCOUNT)
        Perks.POINT_DEFENSE -> RewardPerk(SkillBonus.HEALTH, "Defense", offer.blurb)
        Perks.PIT_STOP -> RewardPerk(SkillBonus.HEAL_POWER, "Repair", offer.blurb)
        Perks.SECOND_LOOK -> legacy(offer.blurb, SkillBonus.REROLL_DISCOUNT)
        else -> RewardPerk(SkillBonus.LUCK, "Campaign perk", offer.blurb)
    }
}

private fun finalFormEffect(frame: TankEvolution): String = with(GameBalance.Global.Evolution) {
    val power = bonus(finalFormPower)
    val handling = bonus(finalFormHandling)
    when (PassiveExpansion.family(frame)) {
        SpecializationFamily.BASIC -> "+$power% damage · +$handling% movement"
        SpecializationFamily.MULTIBARREL -> "+$power% fire rate · +1 pierce"
        SpecializationFamily.RAPID -> "+$power% fire rate · +$handling% movement"
        SpecializationFamily.PRECISION -> "+$power% damage · +$handling% projectile speed"
        SpecializationFamily.CANNON -> "+$power% damage · +1 pierce"
        SpecializationFamily.DRONE -> "+$power% drone impact · +$handling% drone cruise speed"
        SpecializationFamily.MELEE -> "+$power% ram damage · +$handling% movement"
    }
}

private fun bonus(factor: Float) = ((factor - 1f) * 100).roundToInt()
