# TESSEL — XP & Skill Table Rework

**Status:** Living design / research specification. NOT implemented in an APK. **User notes may follow; do not close or release without explicit approval.**  
**Working name:** XP / Skill Table R3 (economy audit + XP simulation; updated 2026-12-13)  
**Source baseline:** `alphasniper25/Tessel`, branch `feature/arsenal-mvp`, Build 111 (`2efc5882e8d6f657bd23f79178d4dbc01d64411d`). Co-op hotfix Build 112 is a separate change.  
**Companion interactive prototype:** `TESSEL_Skill_Table_Prototype.html`. **Simulation:** `XP_EVIDENCE_REPORT.md`, `xp_projection.py`, and `XP_Evidence/*.csv`.

## 1. Vision

Replace **run coins → shop purchases → sprawling rarity-based skill tree** with **combat XP → run levels → skill points → a compact stat tablet**, while **preserving the existing stat effects, caps, equipment bonuses and build synergies**. The player immediately understands the loop: fight, gain XP, level up, choose a permanent-for-this-run stat enhancement, repeat. No map of upgrade nodes, no upgrade rarity dice rolls, no searching around a large tree. **Equipment rarity in the Garage remains untouched** unless a separate proposal explicitly changes it.

Gameplay should start quickly, accelerate into spectacular synergies, and preserve distinct identities for rammers, shooters, cannons, snipers and drone commanders. Players should not fill/max every stat in an ordinary 50-stage campaign. The player can always make an interesting choice, and particularly strong builds should still be possible.

## 2. Scope: what changes and what stays

| System | R1 proposal |
| --- | --- |
| Enemy-dropped run coins | Replace pickups/rewards with **XP orbs**. |
| Run coin wallet and run shop prices | Remove as a purchase currency for the combat-upgrade system. |
| Run combat upgrade tree / rarity / rank promotions | Replace its **visual presentation and coin-purchase flow** with flat stat tiles bought with **Skill Points (SP)**. Preserve per-upgrade effect formulas, rank-cap rules and equipment-provided upgrade opportunities. The treatment of existing rarity/quality bonuses must be migrated deliberately, not deleted from stats. |
| XP progress | Persistent HUD XP bar, preferably bottom, with LVL and `SP` counters. Test top vs bottom for thumb/joystick occlusion. |
| Wave/stage end | Keep stage transitions, evolution choices, and bosses. Offer Skill Table access without forced long shop flow. |
| Tank evolution | Keep the 33 existing frames, their unique mechanics and evolution paths. The current frame changes the tile names/effects. |
| Garage equipment, crate rarity, forging, inventory | **Keep as-is.** Equipment rarity is NOT the rarity being removed here. |
| Account-level XP, account progression, permanent Gold/Gems, ads, rewarded continues | Distinct from **run XP**, leave unchanged for this rework except wherever explicitly integrated later. |
| Co-op and saves | Preserve live players and existing saves; introduce a versioned protocol and backward-compatible saved-run migration. |

**Important distinction:** The code already has `AccountProgress` account XP calculated from completed-run ledger rewards. **Do not** reuse that wallet for run XP. Run XP is separate, earned live and discarded or archived in a run summary at end of campaign.

## 3. Moment-to-moment loop

1. Kill an enemy (or gain a legitimate combat/objective reward) → XP orbs appear with a crisp, satisfying magnet/pickup animation.
2. XP bar fills. An earned level plays a short visual/audio pulse and awards **+1 Skill Point**; no forced interruption while fighting.
3. Unspent Skill Points are visible as a small badge beside the Skill Table control.
4. Open Skill Table any time permitted by game mode (solo pause; co-op nonblocking personal overlay, subject to fairness testing). Tap a stat square once to invest 1 SP (**baseline 1 SP = one rank**); holding a tile may show description/precise values; no buried scrolling. Existing rank effects, equipment-enabled cap increases and class conversions are retained.
5. **Every tile visibly shows `CURRENT / MAX` and `X LEFT`**, not just progress pips. The maximum is computed from the existing applicable cap + equipment opportunity modifiers; if gear adds room, the number updates. Show the real numeric stat change on purchase. Greyed-out tiles explain why unavailable; never silently discard SP.
6. Close the table and return directly to action. Evolution may dynamically reinterpret stat effects without losing points.

### HUD mock structure

`[HP ██████]   [LV 14 • XP ███████░░ 230/300]   [● 2 SP]   [Stage 12]`  
Bottom layout: slim progress track spanning center; XP label, numerical level and SP badge. Keep clear of the two thumbsticks. Top variant is a prototype option; select by device tests, not assumption.

## 4. Level and XP proposal (tuning candidates, not existing code)

**Older prototype candidate (retain for comparison, not the current recommendation):** `XP_needed_to_advance(level) = round(65 + 18*(level-1) + 2.2*(level-1)^1.55)`. See §15–§18 for five tested curves and the early-reward candidate.

| Character run level | XP to next (approx.) | Total skill points earned | Notes |
| --- | ---: | ---: | --- |
| 1 → 2 | 65 | 1 after advancement | First level should feel almost immediate. |
| 5 → 6 | 169 | 5 | Several early choices in first stages. |
| 10 → 11 | 320 | 10 | Emerging archetype. |
| 20 → 21 | 695 | 20 | Meaningful specialization. |
| 35 → 36 | 1,392 | 35 | Late build with unfinished tiles. |
| 50 → 51 | 2,245 | 50 | Only possible if XP accrual supports it. |

**These values require simulation against real enemy XP production**; do not treat them as balanced. The old `WEALTH` modifier (`+coin value`) must be redesigned as `XP Yield` and capped/budgeted to avoid the obvious snowball where early XP investments yield runaway future levels. Consider +4% base combat XP per SP, max 5 ranks, and apply diminishing returns to bonus XP. XP Yield should be good but should not always be the dominant first purchase.

**Alternative with no farming advantage:** XP awarded based on enemy threat/boss progress with a stage-specific XP budget and anti-farm normalization (but still let excellent players level slightly faster). A player should never become level 90 from lingering in an easy room.

**Level-up edge cases:** Multiple levels earned from one pickup are granted in order; integer or fixed-point XP accumulation is deterministic; empty XP progress on a threshold carries excess forward; cap the number of level-up VFX per frame; death and revive don't duplicate XP; XP orbs are shared/individual per explicit co-op rule. Recommended: separate per-player XP, deterministic same enemy-reward credit for all participating co-op players (avoid last-hit XP stealing).

## 5. Skill points and caps

- **+1 SP on every level gained**; start LV 1 / 0 SP, with an optional very first tutorial point if playtests prefer immediate choice.
- **Do not introduce a universal 12-rank or 8-rank cap.** Each tile uses the **existing `Upgrades.runCap`, `ArsenalUpgradeOpportunities.capacity`, availability, and stage gating** where applicable. These are configuration-driven and can vary by stat, role, equipment and mode. The HTML demo illustrates the principle with labeled sample caps rather than claiming exact live values.
- At typical campaign completion, a competent player should fill **neither all tiles nor all signature upgrades**. Track how much of each available cap is used and how many total ranks remain; tune the **XP curve and point frequency** first before changing existing game rank capacities.
- **Preserve meaningful per-stat rank limits**, so equipment that increases upgrade capacity continues to matter. Do not invent infinite or post-cap Mastery ranks as part of this rework. If all useful ranks exhaust too early, first adjust earned SP pacing or existing equipment-opportunity growth in a separately simulated balance proposal.
- Demonstrate every effect immediately in a live stat comparison. Ranking up one tile must not accidentally undo another stat/equipment benefit. **Do not flatten Mythic-versus-Legendary equipment distinctions** just because the in-run upgrade squares have no visible rarity.
- Do not use card rarity for skill points. Each rank is reliable and explicitly purchased; no random draw, nodes or line connections.

## 6. Skill Table visual specification

**No scrolling inside the skill table.** A compact **4 × 3 tile grid** on landscape phone (12 visible stat tiles, role-dependent), or **3 × 4** if viewport shape favors it; use measured layout and uniform square cards with slight radius. Never require zoom, panning or horizontal swipe to reach combat stats. Keep screen fully usable at 16:9 / 19.5:9 and smaller Android displays.

- Header: Tank icon/name + LV/XP/SP + small X close control.
- Left accent: single tank schematic, class label, one-line identity, optional thin compact HP/DMG/ATK metrics.
- Stat tiles: distinctive Lucide-style silhouette icon or equivalent in-app vector (avoid emoji in shipping), stat name, **numeric `rank / cap` plus `N LEFT`**, tiny colored progress fill, readable bonus, big tactile `+` affordance. The numeric counters are mandatory even when the bar is empty or full.
- Hover/focus/long-press tooltip on desktop or Android explains the exact formula. Keep all common names readable without a tooltip.
- A tile must reflect **what the existing stat actually does for the equipped frame**: `Fire Rate` on a gun, `Drone Refill` on a drone tank; for melee, display the existing **Shield Recharge** stat **in the corresponding rate tile position**, rather than falsely labeling a nonexistent `FIRE_RATE` effect. Preserve the native gameplay effect unless a separate balancing change is approved.
- Tile color coding by function (offense, defense, mobility, utility); **not rarity**.
- Footer shows `SP: 3` and an optional `Reset (dev only)` while testing. Consider one free respec on evolution rather than forcing players to abandon mismatched investments.
- Prototype also offers tank selector, XP simulator, 1 SP upgrade clicks, and reset controls. This mock is not hooked to Kotlin/game saves.

## 7. Twelve-tile stat template (proposal)

| Tile | Bullet/rapid/precision/cannon | Drone frames | Melee/ram frames |
| --- | --- | --- | --- |
| 1 Damage | Projectile damage | Drone impact | Ram impact |
| 2 Rate | Fire rate | Drone replacement | **Shield recharge** (reinterpreted) |
| 3 Reach | Bullet range | Drone command range | Ram reach / ram arc |
| 4 Power | Pierce or heavy payload (class-specific) | Drone penetration | Ram armor / contact protection |
| 5 Size | Bullet caliber | Drone contact radius | Ram face / impact radius |
| 6 Crit | Critical chance | Drone burst impact | Counter-impact / armor break |
| 7 Max HP | Max hull | Max hull | Max hull |
| 8 Recovery | Regeneration | Repair rate | Stronger regeneration |
| 9 Guard | Damage resistance | Drone guard / damage resist | Shield strength |
| 10 Speed | Movement speed | Movement speed | Charge/movement speed |
| 11 Collect | XP pickup radius | XP pickup radius | XP pickup radius |
| 12 XP Yield | Additional XP with diminishing returns | Same | Same |

These 12 tiles are a **visual viewport**, not a new cap on the number of underlying upgrade definitions. Upgrades can be represented as grouped tiles, context-sensitive variants or a second compact grouping during design review; never silently drop purchased ranks or abilities when converting legacy saves. Class-specialist labels should reuse real capability differences: high-precision tanks gain pierce/critical emphasis; heavy cannons gain burst/payload; multibarrels gain volley/coverage; rapid fire gains sustained pressure; drone lines gain contact/replacement; melee gets shields, regen, collision and ram impact.

## 8. All 33 current frames and tile archetype

Source: `core/content/TankEvolution.kt` baseline. **Existing mechanics are source-derived; proposed UI archetypes are design choices.**

| Tier | Frames | Stat-table archetype |
| --- | --- | --- |
| 0 | Basic | All-round weapon |
| 1 | Twin | Multibarrel |
| 1 | Machine Gun | Rapid |
| 1 | Sniper | Precision |
| 1 | Rammer | Melee + shield |
| 2 | Triplet, Quad | Multibarrel |
| 2 | Minigun | Rapid |
| 2 | Destroyer | Heavy cannon |
| 2 | Assassin | Precision |
| 2 | Overseer | Drone command |
| 2 | Smasher, Fortress | Melee + shield |
| 3 | Focus, Fan, Crossfire, Quad Guard | Multibarrel |
| 3 | Gatling, Suppressor | Rapid |
| 3 | Annihilator, Artillery | Heavy cannon |
| 3 | Ranger, Marksman | Precision |
| 3 | Overlord, Swarm | Drone command |
| 3 | Spike, Blitz, Landmine, Guardian | Melee + shield |
| 4 | Mothership (secret), Dreadnought | Drone command |
| 4 | Prism Railgun (secret) | Precision (laser specialization) |
| 4 | Tempest (secret) | Rapid / multibarrel hybrid |

The linked HTML prototype lists all 33 individually, and updates the tiles and visual tank representation when a frame is selected.

## 9. Balance targets for 50 stages

The first few minutes must never feel empty. Target 1st earned level in **~20–40 seconds** for Normal when actively fighting (tune with actual run data); ~3–5 SP in the first few stages; and steady level cadence later with rising XP thresholds and encounter intensity. Difficulty should alter **challenge and XP pace carefully**, not punish players twice by reducing rewards *and* increasing enemy strength.

**Simulate:** stage-by-stage XP income, levels per minute, unspent SP, skill-table openings, ranks filled, time until a signature rank is capped, XP Yield early-investment versus raw damage, impossible clears for skilled max-gear pilots, 1,000 synthetic 60-day beta profiles, and co-op level desync. Track win rates by frame, gear, skill profile and difficulty; ensure neither 100% wins nor systematic impossibility. Player-facing progression must remain satisfying when losing.

Suggested outcomes to evaluate (not promises): <5% fully maxed 12-tile tables by stage 50; fewer than 20% reporting no appealing SP upgrades in late stages; 15–40% Impossible success for skilled, well-geared players; early XP investments worthwhile but not universal optimal strategy. These require tuning and actual human playtests.

## 10. Legacy migration and multiplayer compatibility (must-have)

The existing `Shop.kt` manages coins, upgrade levels, refund/evolution state, and the original co-op upgrade payload has **31 fixed lanes** (`Upgrades.COOP_UPGRADE_COUNT`). Replacing those fields directly risks old saves and online compatibility. Treat this as a new versioned progression system, **not** a rename of `coins` to `xp` in-place.

1. Add run-local XP, level, earned SP, unspent SP, and rank table to new versioned snapshot/wire representations; validate limits and overflow.
2. Keep decoders for legacy run saves; **migrate once** with explicit policy and before/after regression fixtures. Option: existing rank investments convert to equivalent SP allocations, with remaining old coins converted at a deterministic capped exchange rate; do not erase active campaigns.
3. Version/network-gate older clients rather than silently mixing incompatible upgrade and XP protocols. Host owns authoritative simulation and verifies purchase affordability; clients issue actions, not authoritative state writes.
4. Keep permanent currencies, account XP and inventory data independent; do not accidentally redirect platform billing or Garage forge fees.
5. Separate XP pickup data from existing coin pickup payloads; update HUD, end-of-run summaries, replays, tutorials, sound and localization. Ensure every co-op player sees correct XP/SP/ranks.
6. Ensure existing developer gear works in co-op (the Build 112 hotfix addresses a separate lobby issue). Don't undo that fix while changing progression.
7. Introduce a config flag and migration plan; ship after simulations, Android regression, two-device co-op checks and rollback verification.

## 11. Recommended implementation order

**Phase A – Prototype review:** Lock HUD position, 4×3 tile footprint, tile naming and frame mapping on actual phone sizes. Get feedback before changing game code.

**Phase B – Data model:** Add run XP/SP independent of account XP, reliable progression math and class-specific stat meaning. Build migration fixtures, co-op version negotiation and transaction/rollback tests.

**Phase C – Core conversion:** Convert enemy coin drops → XP, stage coin purchase logic → SP, and **remove rarity from the presentation of run stat upgrades while preserving all numerical effects** (including any quality/promotion bonuses in migrated data). Preserve equipment rarity and gear-driven capacity. Implement the HUD and stat table.

**Phase D – Balance lab:** Run full 33-frame × 4-difficulty × gear × 50-stage tests, XP yield exploitation, skill point capacity, health/ram/shield conversions, and co-op correctness. Tune without gutting strong late builds.

**Phase E – Release:** Signed test APK with new version code, staged playtests, screenshots and safe rollback. Do not publish, merge or modify the live game until approved.

## 12. Open design decisions to settle during mockup testing

- Bottom HUD XP bar vs top HUD XP bar (prototype toggle).
- Level up gives one point always vs a rare milestone bonus at certain levels.
- Skill Table opening while fighting: slow-motion in solo versus full pause; in co-op, show an overlay without pausing everyone.
- Respec rules when evolving into a different weapon family, especially shooter → rammer/drone.
- Whether boss rewards are a fixed XP grant or extra SP; prefer XP to preserve one clear progression currency.
- **Keep the current rank-cap and equipment-opportunity rules** as the default. Tune XP curve/skill-point supply against them; modify limits only as a separate proposed change with test evidence.

## 13. Explicit mechanic-preservation contract (added after feedback)

**This is primarily a progression-currency and interface rework, not a hidden stat rebalance.** The player buys the same underlying combat stat ranks the game already supports. The existing upgrade-effect formulas, frame-specific stat application, inventory/gear rarity, caps, and equipment-enabled rank opportunities all remain authoritative. If a rank currently improves damage by +15%, it continues improving damage by that amount; its tile just shows `3 / 7` and `4 LEFT` rather than a node in a radial tree. Values such as `3 / 7` are examples, not current live caps.

**Mandatory tile information:** `ICON`, `STAT`, `CURRENT / MAX`, `N LEFT`, `effect of next rank`, and `+` purchase interaction. Example: `RAM IMPACT 4 / 9 · 5 LEFT · NEXT +15% IMPACT`. If gear changes cap from 9 to 11, the existing rank remains 4, the tile changes to `4 / 11 · 7 LEFT`, and the player gains two additional legitimate purchase opportunities. On cap reached: `9 / 9 · MAXED` with the purchase disabled. If at zero SP: keep the current counts readable, but disable plus until another level.

**Economy separation:** the old combat coin pickup reward is transformed into run XP. Existing drops/pickup radius/threat rewards serve as the starting tuning baseline; XP thresholds turn earnings into levels, each level grants 1 SP. Existing wealth-type stats become an XP-yield modifier only after a deliberate conversion audit (not a free extra upgrade slot). **Permanent Gold/Gems, item crates, equipment forging and account XP remain separate.** A raw rename of the old `coins` field would corrupt save/network semantics and is forbidden.

**Visibility contract:** the player sees all upgrade types relevant to their currently equipped frame on one screen (no scroll on the actual skill table). Because there are 34 native upgrade definitions and a 12-tile view, the implementation must map, group or consolidate them **without deleting their contributions**. For each merged tile, show sub-effects in a compact detail tooltip, preserve independently tracked legacy ranks and enforce existing purchase gates. The HTML preview deliberately shows 12 representative tile positions; it is **not** a one-to-one implementation of all 34 original upgrade IDs.

**Progress model:** stage-end reviews may remain, but the SP purchase is not randomly rolled or priced with coins. Levels and skill points should be easy to balance centrally through an XP threshold function, XP values per kill, and any XP-yield investment. Keep a single authoritative source for SP counts and purchases in co-op; do not allow duplicate purchases after reconnect.

## 14. Source notes

Directly inspected: `TankEvolution.kt` (all 33 frames, drone/melee/secret flags, evolution tiers); `Upgrades.kt` (existing 34 upgrade definitions, class-specific effects, FIRE_RATE versus SHIELD_RECHARGE); `Shop.kt` (run coins/shop/evolution refunds); `UpgradeNetwork.kt` (existing radial graph to replace); `UpgradeOffers.kt` (`AccountProgress`, existing rarity offers). HTML is **a design prototype**, not a working Android patch.


---

## 15. Living-rework control and release policy — 2026-12-13

**This exact Markdown file is the canonical living proposal.** Add each new user note in this file, preserving earlier decisions, before editing implementation code. Append changes to §22 Change Log, record the date and rationale, and keep an explicit **Open / Decided / Rejected / Implemented** decision state. At the user's instruction to prepare an actual release, create a release-specific freeze/candidate; until then do **not** close, merge or publish the rework. The separately published Build 112 co-op hotfix is not authorization to release this rework. Keep stages at **50** (the user explicitly considered 45 then chose 50).

**Source of truth and reproducibility:** inspected actual `TankEvolution.kt`, `Upgrades.kt`, `UpgradeOffers.kt`, `Shop.kt`, `CampaignEconomy.kt`, `ArsenalUpgradeOpportunities.kt`, balance `data.json`, and native combat-lab results. Game source baseline is the Build 111 game core; a separately maintained Build 112 co-op fix exists. Before Codex changes the game, compare GitHub and PC head to this source baseline and port the co-op hotfix without regression.

## 16. Actual upgrade-cap and class constraints discovered in code

The game has **34 upgrade definitions**, not 12. Several are retired or unavailable by class; existing rank capacities are heterogeneous. For example, from `app/src/main/assets/balance/data.json`: `DAMAGE` base run cap **12**, `FIRE_RATE` **10**, `WEALTH` **5**, `SHIELD_RECHARGE` **4**, `DRONE_POWER` **5**, `PICKUP_EFFICIENCY` **3**, `CORE_BREAKER` **1** (and maxLevel 1). Expanded solo permits its own rank-cap bonus; gear via `ArsenalUpgradeOpportunities` can grant **+1 rank from qualifying Rare gear, +2 from qualifying Legendary-or-better gear**, subject to the affected item slot, direct-damage restriction and upgrade `maxLevel`. Natural stat caps may change as the tank evolves. Do not copy illustrative prototype caps into production.

A **12-card screen with 34 backend upgrade types is not a one-to-one mapping**. Codex must produce a reviewed table assigning *every currently active underlying upgrade ID* to one visible card, nested compatible sub-action, or explicitly retired/migrated legacy effect. If a group has multiple independently spendable lanes, show the next rank and cost for each without hidden scrolling or invalidating the stat. Do **not** collapse the `+80% Core Breaker` effect and ordinary `+15% Damage` into two equally priced one-SP buttons without evaluating power. Single-rank major effects need appropriate unlock timing or SP cost; no random rarity offers are needed. No stat or equipment affinity may silently disappear.

**Important distinction:** The existing Fire Rate stat applies to bullets or drone refill, while melee frames have a separate `SHIELD_RECHARGE` upgrade ID. The melee tile may occupy the same screen location, but it MUST affect shield recharge and not secretly spend the Fire Rate rank.

## 17. XP conversion: baseline principles and tuning math

Replace only **in-run** coin earnings with **in-run XP**. Permanent Gold/Gems, account XP, Garage crate pricing, Forge, and inventory remain separate. Existing coin-drop/pickup and stage-clear *quantity and pacing* are the empirical baseline; map their rewards to XP without also multiplying gear bonuses that were already included in recorded coin earnings.

**Current recommended experimental threshold** (not implemented):

`XP_to_next(level L) = round(35 + 32*(L - 1) + 4.7*(L - 1)^1.55)` for integer L≥1.

`xp_progress += earned_xp; while xp_progress >= XP_to_next(level) { xp_progress -= XP_to_next(level); level += 1; SP += 1 }`

This produces the first level sooner than the older 55-XP opener while retaining a similarly rising late curve. **Starting state** `LV=1`, `XP=0`, `SP=0`; *earned SP from levels* equals `level - 1`. Bosses can add XP rather than independent SP. Use integers or bounded fixed-point, overflow checks, replay determinism, controlled VFX and server-authoritative co-op allocation.

**Yield conversion preserving native effect:** `WEALTH` currently adds **+15% coin value per rank**; change the label/effect to **+15% XP yield per rank** (do not quietly nerf it to +4% or +8%). Old `SCAVENGER` adds pickup reach plus **+10% coin value**; map its economic component to XP yield while preserving reach. `MAGNET`, `PICKUP_EFFICIENCY` and gear pickup/coin-income stats require explicit mapping. `XP`-affecting equipment should exist at Common through Mythic, with more room/synergy at high rarities, **without guaranteeing that a Mythic item always wins**. Keep XP specialist builds strong and viable; also compare failure risk from delaying damage/HP upgrades.

Possible XP yield equation, consistent with the native Wealth increment, for one player at time t:

`XP_awarded = round(XP_base(stage, enemy, threat, objective) × (1 + 0.15 × wealth_ranks + other_approved_xp_bonuses) × pickup_collection_factor)`.

Do **not** use additive stacking as a universal implementation rule until all gear bonuses have been audited; the displayed formula is a tuning sketch, not a verified native implementation. `EXPERIENCE` and `COIN_INCOME` gear modifiers may serve different original systems: audit the exact effect paths before converting either, and choose a deterministic capped composition. Equipment must not multiply a bonus twice because an earned-coin number already includes it. XP should reward enemies with meaningful threat, not passive afk farming; configure stage-level award ceilings or diminishing farming payout **without eliminating spectacular intentional XP builds**.

### Boss award alternatives

**Preferred candidate:** predictable XP award on cleared boss stages `s ∈ {5, 10, …, 50}`:

`BossXP(s) = round(100 + 18*s + 2.8*s^1.4)`.

This stacks with ordinary enemy/stage XP **only after the boss dies**. It preserves one clean progression currency and naturally converts to more SP early than late according to threshold. A direct `+2 SP` per boss is a *separate comparison*, **not approved for implementation**: over 10 bosses it can create 20 extra SP and bypasses level threshold scaling. Never grant boss SP permanently to the player's cross-run account by accident.

## 18. Results from counterfactual XP projection (2026-12-13)

**A total of 46,080 deterministic reward-progression projections**, across 768 recorded native combat campaigns, five XP curves, four spending policies and three boss-reward modes (768 × 5 × 4 × 3). The existing fights were performed by the earlier native Kotlin simulator; these **new XP calculations are a counterfactual overlay**, NOT 46,080 new native fights. They hold enemy kills, survival and equipment fixed as recorded, so they cannot prove win rates, survivability after respec, or how often players open the panel. See `XP_EVIDENCE_REPORT.md` for exact cohorts, data/runner and limitations. The source recorded **458 victories of 768** among mixed pilots/difficulties; do not attribute any victory changes to the rework.

The `B_early_reward` curve with boss XP produced the following *median* projected **run levels** conditional on reaching each stage (24 baseline native records in each shown difficulty × gear cohort, across observed source shop policies and pilots):

| Campaign/cohort | Stage 1 | Stage 5 | Stage 10 | Stage 20 | Stage 30 | Stage 40 | Stage 50 | Native wins / 24 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Easy, empty gear | 2 | 5 | 9 | 18 | 26 | 34 | 44 | 24 |
| Normal, Rare gear | 2 | 6 | 10 | 20 | 28 | 36 | 47 | 24 |
| Normal, Legendary gear | 2 | 6 | 11 | 21 | 30 | 37 | 49 | 14 |
| Hard, Mythic gear | 2 | 6.5 | 11 | 23 | 31 | 37 | 48.5 | 20 |
| Impossible, Mythic gear | 3 | 8 | 14 | 29 | 42 (1 run) | — | — | 0 |

**Survivorship warning:** By stage 20 only 9/24 Impossible+Mythic records remain; the single stage-30 observation is not representative. Impossible win rate **0/24** in this source cohort is a pre-rework native combat result and should be addressed by separate enemy-AI and combat tuning. The XP-overlay does not change it.

**First level:** in the Easy/empty cohort the B curve's stage-end first-level median is ~22.2 s rather than ~45.4 s for the 55-XP curve; Normal/Rare ~29.2 s. Stage-end timing is a coarse upper bound because this overlay cannot observe XP within stages. A **fast first upgrade** is the recommended design aim, not yet validated in Android.

**XP specialization:** Under matched recorded stage trajectories, investing early in WEALTH→XP Yield (modeled **+15% XP per rank**, six baseline/7 rare/8 Legendary-or-better hypothetical rank slots) increases median stage-50 level for Easy/empty **44→57**, Normal/Rare **47→62**, Normal/Legendary **49→67**, Hard/Mythic **48.5→66**. However, the XP-build spends **6–8 of those SP on XP Yield**, leaving a modeled ~6–10 more points for combat *if it survives as long*. **This is a warning as well as an appealing build archetype**: the model does not penalize the early XP player for weaker damage/HP. Native combat AB tests and effective kill-rate measurements are mandatory before selecting XP returns or giving extra gear XP.

**Boss reward comparison** on the exact same 458 native victorious trajectories, using `B_moderate` and no XP investment: no extra boss reward gives median **level 43 / 42 earned SP**, boss XP gives **level 46 / 45 earned SP**, while +2 SP per boss gives **level 43 / 62 earned SP**. Recommend starting with **boss XP**, leaving the direct-SP mode as a developer toggle only.

**Design target, not a measured result:** avoid rank exhaustion before stage 50, while preserving strong specialization. Target ~40–60 available SP for ordinary full campaigns and ~60–80 in optimized XP-yield/Mythic campaigns *before actual re-simulation*; this intentionally makes gear rank-cap extensions meaningful. If Mythic builds are maxing every useful stat by stage 30, steepen late-level cost or slow XP yield—not arbitrary reductions to equipment power. Do not use overall win rate as an XP tuning objective: maintain per-difficulty combat tuning and player agency.

## 19. Full systems audit: missing or risky edges

1. **Shop-only healing currently uses run coins.** `HEAL_POWER` and `FIELD_MEDIC`, Guardian Kit healing, heal caps and health-shop purchases need a replacement that does not make those upgrades meaningless. Suggested candidate: stage-end **free/limited healing charges**, possibly improved by these stats, or a costly SP heal as explicit separate choice. Audit all heal-affecting mechanics before choosing.
2. **Old rarity/promotions create numerical strength, not just visuals.** Removing card rarity and promotions entirely may remove the `quality` / `finish` effect contributions in `Upgrades.delta` and powerful one-time upgrades. Migration must preserve old effective stats and intentionally rebalance new SP prices for exceptional effects.
3. **Economy dependencies:** `UPGRADE_LUCK`, `FREE_REROLL`, `Haggler`/discounts, shop-price skills, rewards, pickup allowances, reroll UX and high-stage coin refunds currently depend on coin/shop rules. Define how each is repurposed or deprecated **without silently nerfing owned permanent progression**.
4. **Stage-end shop is also a checkpoint/coop synchronization state.** Do not remove the `SHOP` phase simply because the graphical shop disappears. Use a short stage review / skill allocation / healing overlay with existing save-and-resume behavior.
5. **13 equipment slots and stat-cap extensions:** actual access varies by equipment item archetype and slot. The `WEALTH` grade expansion, Mythic modifiers, experience boosts, and broken-item handling must all be checked in real saved profiles. Test progression for empty, Common, Rare, Epic, Legendary, Mythic and optimized economy sets.
6. **Frame switching can invalidate purchased upgrades.** Currently the shop may refund incompatible ranks in coins. Design **SP refunds or stat reassignment** for shooter→melee/drone evolution, including saved games and co-op, and preserve the original paid power from migrated rarity ranks.
7. **Co-op protocol:** current 31-lane co-op upgrade payload, extra solo lanes, personal XP awards, boss last-hit credit, simultaneous purchases, reconnect and host migration need versioned wire handling. A player should never lose their XP/SP on reconnect.
8. **Difficulty-dependent reward incentive:** higher difficulty generates more threats but can end runs earlier. Don't blanket-boost XP by difficulty in a way that rewards intentionally farming an impossible stage. Evaluate XP per risk and milestone across all four modes. Boss XP only on legitimate clear.
9. **Level/XP abuse:** XP overflow, duplicate orb pickup, death/revive, item duping, idle farming, boss retry loops, run reloads, overflow after huge XP boost and 32-bit/64-bit limits. Use authoritative XP awards and check deterministic replay equality.
10. **UI completeness:** 34 upgrade definitions cannot all be individual fully readable squares on a small landscape phone. Group by meaningful outcome with a tested 12-card viewport, maintain accessible sub-stats, avoid tiny text and thumbstick occlusion; test actual 16:9, 18:9, 19.5:9 layouts and large system font accessibility.
11. **XP source distinction:** permanent `AccountProgress.xp()` derives from completed-ledger data. Do not accidentally award permanent account XP on a level-up or make gear EXPERIENCE double its effect on account and run progress.
12. **Telemetry:** add XP earned by source (kill, pickup, boss, stage), per-frame XP/SP, XP talent investments, skill-card openings, rank use and blocked/maxed feedback, first level time, level-ups per minute and stage reached. Compare *paired seeded native fights* after implementation.
13. **Visual/audio satisfaction:** small XP orbs, magnet pull, escalating sound and pulse, SP count increase, tile tactile fill, capped state, and enemy-vs-boss XP feedback. Avoid force-pausing or blocking co-op at every level.
14. **Cross-release preservation:** do not overwrite Builds 111/112, release keys, Google account, signed package, GitHub experimental updater, Android app data, solo/co-op saved campaigns or the pending balance-lab simulation. Use a new design branch until approval.

## 20. Codex implementation preparation — not authorization to release

Use `CODEX_XP_REWORK_PREP.md` in the package. Codex should first write an exact **34-to-12 tile mapping** and build a mechanical dependency graph (coin fields, account XP, stage shops, heel/heal, rerolls, permanent perks, boss payouts, equipment XP, saves, wire). Then build a **standalone native Kotlin XP replay adapter** consuming the existing deterministic `World` reward stream rather than inventing enemy numbers. The game behavior is *frozen* until the user signs off. Attach human device screenshots and proposed SP cost table for effects too powerful for 1 SP. Regression tests must include all 33 frames, 4 difficulties, 50 stages and mixed-quality/fully Mythic equipment.

When later authorized, implement behind a feature flag and protect non-reworked users from corrupting existing save games. Run the existing full background lab plus XP-specific experiments including a 1,000-bot 60-day synthetic population as a *follow-up*; previous 1,000-player beta data were for the coin economy, not this new XP system.

## 21. Pending user feedback / notes queue

**OPEN — User will supply additional disliked behaviors and requested changes.** Append each note verbatim where practical, record acceptance criteria, check impacted current code and update all affected prototypes/simulations before any release decision. Never infer that silence means approval.

## 22. Change log and decision ledger

| Date | State | Decision | Evidence / next action |
|---|---|---|---|
| 2026-12-13 | DECIDED | Keep 50 stages (not 45). | Explicit user preference. |
| 2026-12-13 | DECIDED | Replace run coins and combat-upgrade currency with XP→run levels→SP. | Do not touch permanent Gold/Gems or account XP. |
| 2026-12-13 | DECIDED | Idle-game visual skill table, visible rank counts/caps/remaining, non-scrolling. | Preserve original stat effects/equipment benefits. |
| 2026-12-13 | DECIDED | XP-focused builds and strong late Mythic synergy must be possible. | Balance by survival tradeoff, not arbitrary prohibitions. |
| 2026-12-13 | PROPOSED | Fast first level curve `35+32n+4.7n^1.55` and boss XP `100+18s+2.8s^1.4`. | Overlay simulations only; test with native Kotlin and real devices. |
| 2026-12-13 | OPEN | 34 backend upgrade IDs → 12 visual slots; exceptional rank SP costs; shop heal replacement; legacy save conversion. | Require design/QA gate. |
| 2026-12-13 | OPEN | Additional user notes. | Append before implementation or release. |