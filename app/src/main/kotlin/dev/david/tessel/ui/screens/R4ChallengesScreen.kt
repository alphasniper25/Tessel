package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.david.tessel.core.content.DepotCurrency
import dev.david.tessel.core.equipment.ArsenalChallenge
import dev.david.tessel.core.equipment.ArsenalChallengeProgress
import dev.david.tessel.core.stats.CampaignBook
import dev.david.tessel.core.stats.Ledger
import dev.david.tessel.core.stats.TaskMetric
import dev.david.tessel.platform.store.ArsenalStore
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.theme.Theme

private enum class ChallengeCategory(val label: String) {
    Campaign("Campaign"), Combat("Combat"), Mastery("Mastery"), Daily("Daily"),
}

private fun ArsenalChallenge.category() = when (this) {
    ArsenalChallenge.FIRST_BOSS, ArsenalChallenge.HUNDRED_ENEMIES,
    ArsenalChallenge.THOUSAND_ENEMIES, ArsenalChallenge.BOSS_HUNTER -> ChallengeCategory.Combat
    ArsenalChallenge.VETERAN, ArsenalChallenge.FIELD_ENGINEER -> ChallengeCategory.Mastery
    else -> ChallengeCategory.Campaign
}

@Composable
internal fun R4ChallengesScreen(
    store: ArsenalStore, ledger: Ledger, day: Long, onBack: () -> Unit,
    canEarnRewards: Boolean = true, onClaimDailyTask: ((TaskMetric) -> Boolean)? = null,
) {
    val c = Theme.colors
    val inventory by store.state.collectAsState()
    val progress = remember(ledger) { ArsenalChallengeProgress.fromLedger(ledger) }
    val txn = rememberR4Transactions()
    var category by rememberSaveable { mutableStateOf(ChallengeCategory.Campaign) }
    val enabled = canEarnRewards && !ledger.infiniteGems && !ledger.infiniteGold
    R4Account("Challenges", ledger, onBack, "r4-challenges", txn.busy) {
        Segmented(ChallengeCategory.entries.map { it.label }, category.ordinal, {
            txn.message = ""
            category = ChallengeCategory.entries[it]
        })
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().testTag("r4-challenge-list"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (category == ChallengeCategory.Daily) {
                val daily = ledger.campaign.featuredTasks(day)
                items(daily, key = { it.name }) { metric ->
                    val target = CampaignBook.target(metric, milestone = false)
                    val current = ledger.campaign.progress(metric, false, day)
                    val claimed = ledger.campaign.claimed(metric, day)
                    val prize = CampaignBook.prize(metric, false)
                    ChallengeRow(
                        metric.title, "Daily task", current, target, claimed,
                        enabled && !txn.busy && onClaimDailyTask != null, "r4-daily-${metric.name}",
                        claim = {
                            onClaimDailyTask?.let { callback ->
                                txn.run({ callback(metric) }) { saved ->
                                    txn.message = if (saved) "Daily reward claimed." else "Could not claim this reward."
                                }
                            }
                        },
                    ) {
                        if (prize.gold > 0) R4Price(prize.gold, DepotCurrency.GOLD)
                        if (prize.gems > 0) R4Price(prize.gems, DepotCurrency.GEMS)
                    }
                }
            } else {
                val challenges = ArsenalChallenge.entries.filter { it.category() == category }
                items(challenges, key = { it.id }) { challenge ->
                    val claimed = challenge in inventory.claimedChallenges
                    ChallengeRow(
                        challenge.title, "Permanent challenge", progress[challenge].toLong(), challenge.target.toLong(), claimed,
                        enabled && !txn.busy && inventory.canClaimChallenge(challenge, progress), "r4-challenge-${challenge.id}",
                        claim = {
                            txn.run({ store.claimChallenge(challenge, progress) }) { item ->
                                txn.message = if (item == null) "Could not claim this reward."
                                    else "Received ${item.rarity.title} ${item.title}."
                            }
                        },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Glyph(DepotGlyph.ARSENAL, arsenalRarityTint(challenge.reward), Modifier.size(18.dp))
                            FitText("${challenge.reward.title} equipment", 13f, arsenalRarityTint(challenge.reward), Modifier.weight(1f),
                                maxLines = 2)
                        }
                    }
                }
            }
        }
        FitText(if (category == ChallengeCategory.Daily) "Daily tasks reset at 00:00 UTC." else "Permanent challenges never expire.",
            13f, c.ink2, Modifier.fillMaxWidth())
        R4Message(txn.message)
    }
}

@Composable
private fun ChallengeRow(
    title: String, subtitle: String, current: Long, target: Long, claimed: Boolean, canClaim: Boolean,
    tag: String, claim: () -> Unit, reward: @Composable ColumnScope.() -> Unit,
) {
    val c = Theme.colors
    val count = current.coerceIn(0, target)
    val fraction = (count.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 70.dp).r4Panel().padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.track), contentAlignment = Alignment.Center) {
            FitText("★", 23f, c.coin, bold = true)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            FitText(title, 18f, c.ink, Modifier.fillMaxWidth(), true, maxLines = 2)
            FitText(subtitle, 12f, c.ink2)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(c.track)
                        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
                ) {
                    if (fraction > 0f) Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(c.accent))
                }
                FitText("$count / $target", 13f, c.ink2)
            }
        }
        Column(Modifier.width(137.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            reward()
            val label = when {
                claimed -> "Claimed"
                count < target -> "In progress"
                !canClaim -> "Claim unavailable"
                else -> "Claim"
            }
            DepotAction(label, claim, Modifier.fillMaxWidth().height(38.dp).testTag(tag),
                enabled = !claimed && count >= target && canClaim, primary = count >= target && !claimed)
        }
    }
}
