# TESSEL — XP & Skill Table Rework

**Status:** Living design / research specification. NOT implemented in an APK. **User notes may follow; do not close or release without explicit approval.**  
**Working name:** XP / Skill Table R4 (visual polish + player feedback; updated 2026-12-13)  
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
| 5 → 6 | 156 | 5 | Several early choices in first stages. |
| 10 → 11 | 293 | 10 | Emerging archetype. |
| 20 → 21 | 618 | 20 | Meaningful specialization. |
| 35 → 36 | 1,197 | 35 | Late build with unfinished tiles. |
| 50 → 51 | 1,864 | 50 | Only possible if XP accrual supports it. |

**SUPERSEDED R2 TUNING IDEA:** These were exploratory thresholds, not a balance decision. The old `WEALTH` modifier is **+15% coin value per rank**, not +4% XP; preserving its numerical effect when converting to XP is now required in §17. The old lower-magnitude XP-yield suggestion is rejected as inconsistent with the mechanic-preservation requirement. The counterfactual tests in §18 use the real +15% per rank as their working assumption. XP Yield should be exciting but not a universally dominant first purchase once survival is actually simulated.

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

Use `CODEX_XP_REWORK_PREP.md` in the package. Codex should first write an exact **34-to-12 tile mapping** and build a mechanical dependency graph (coin fields, account XP, stage shops, healing, rerolls, permanent perks, boss payouts, equipment XP, saves, wire). Then build a **standalone native Kotlin XP replay adapter** consuming the existing deterministic `World` reward stream rather than inventing enemy numbers. The game behavior is *frozen* until the user signs off. Attach human device screenshots and proposed SP cost table for effects too powerful for 1 SP. Regression tests must include all 33 frames, 4 difficulties, 50 stages and mixed-quality/fully Mythic equipment.

When later authorized, implement behind a feature flag and protect non-reworked users from corrupting existing save games. Run the existing full background lab plus XP-specific experiments including a 1,000-bot 60-day synthetic population as a *follow-up*; previous 1,000-player beta data were for the coin economy, not this new XP system.

## 21. Pending user feedback / notes queue

**OPEN — Further user notes expected.** The 2026-12-13 player profile / HUD / camera / arena / premium visual feedback has been integrated in §23–§27. Append subsequent notes verbatim where practical, record acceptance criteria, check impacted current code, and update the proposal before any release decision. Never infer that silence means approval.

## 22. Change log and decision ledger

| Date | State | Decision | Evidence / next action |
|---|---|---|---|
| 2026-12-13 | DECIDED | Keep 50 stages (not 45). | Explicit user preference. |
| 2026-12-13 | DECIDED | Replace run coins and combat-upgrade currency with XP→run levels→SP. | Do not touch permanent Gold/Gems or account XP. |
| 2026-12-13 | DECIDED | Idle-game visual skill table, visible rank counts/caps/remaining, non-scrolling. | Preserve original stat effects/equipment benefits. |
| 2026-12-13 | DECIDED | XP-focused builds and strong late Mythic synergy must be possible. | Balance by survival tradeoff, not arbitrary prohibitions. |
| 2026-12-13 | PROPOSED | Fast first level curve `35+32n+4.7n^1.55` and boss XP `100+18s+2.8s^1.4`. | Overlay simulations only; test with native Kotlin and real devices. |
| 2026-12-13 | OPEN | 34 backend upgrade IDs → 12 visual slots; exceptional rank SP costs; shop heal replacement; legacy save conversion. | Require design/QA gate. |
| 2026-12-13 | REVISED | Replaced obsolete +4% XP Yield idea with native +15%/rank; corrected old illustrative thresholds. | §17 and new evidence supersede R2 speculative values. |
| 2026-12-13 | DECIDED | Player-name input visible with keyboard, no scrolling on profile including developer options, safe HUD placement, subtle top XP indicator, slightly closer POV, visible arena edge, and premium background/UI polish. | Detailed acceptance criteria in §23–§27; device screenshots before implementation. |
| 2026-12-13 | OPEN | Further user notes. | Append to this same living MD; do not release without explicit approval. |


---

## 23. Additional user feedback — player profile, HUD, camera, environment, visual polish (2026-12-13)

**Status: DECIDED design direction / OPEN implementation details. This is additive to every previous section. No code change or release approved.** The user plans to keep testing Build 112 and may send more notes; append them here before release planning. **Campaign length stays at 50 stages.** Keep combat XP→run levels→skill points, skill tables, real equipment-driven caps, and Mythic/XP specialist builds intact.

### 23.1 Player name entry should remain above the Android keyboard

**User observation:** In Player → Account → player-name editing, the keyboard covers the field. The user wants the **active text field directly above the visible keyboard** while typing and to read the entered name continuously; no page-scrolling workaround.

**Source inspection:** `ui/screens/PlayerProfileScreen.kt` currently uses a `BasicTextField` (around lines 84–86) in a vertically scrollable left column, while the parent consumes full-screen landscape height. The profile uses two columns of `verticalScroll`.

**Required behavior:** On IME open, make the editable name row a pinned/focused keyboard-accessible strip located just above the IME; move/reflow or temporarily compact secondary profile elements so no critical input is obscured. Prefer Compose `imePadding` / `WindowInsets.ime`, focus/bring-into-view, and a keyboard-aware layout, not arbitrary screen offsets. Show entered characters, cursor, save action, and a clear confirmation state; Enter/Done and Back should not discard the typed name. Name length and normalization rules from current code must remain. Closing IME restores regular profile layout with no position jump. Test Samsung/Gboard landscape, large font, different gesture/navigation-bar configurations, rotation and split/physical keyboard cases. Never require manually swiping the profile just to see the text field.

### 23.2 No scroll needed on normal Player Profile, including Developer Options

**User observation:** Enabling Developer Options should not force scrolling to bottom of Player Profile; user explicitly prefers smaller buttons and compact rows over a long vertical page.

**Source inspection:** `PlayerProfileScreen.kt` uses two `.verticalScroll(rememberScrollState())` columns and a full set of account, friends, settings, developer and statistics controls. The `SettingsScreen.kt` also has a Developer Mode toggle and entry point: both routes must be reviewed.

**Required behavior:** The principal player/profile/account controls and the Developer Options entry point are all visible simultaneously on the supported landscape viewport under normal font settings, with no vertical or horizontal scrolling. Compress paddings, icon size, row height and whitespace responsively; use a constrained grid/two-column composition or grouped compact actions, not unreadably tiny text. Maintain minimum accessible tap targets, contrast and focus navigation. If larger accessibility text makes an all-visible layout impossible, provide a deliberate alternative (e.g. a compact focused page/modal) rather than clipped buttons. Developer Mode ON/OFF must not shift important controls out of view. If the **Developer Options screen itself** is long, group tools into non-scrolling compact categories or tabs; investigate actual controls before promising every tool can fit on one phone screen.

### 23.3 Game HUD: subtle top XP meter, eliminate Pause/readout collision

**User observation:** Pause appears to overlap numbers near the upper-right; the in-game screen feels poorly scaled. The new XP system should reduce visual clutter. The user prefers a **subtle level/XP bar at the TOP** (supersedes earlier undecided top-vs-bottom preference), not a large persistent panel. Coins are removed **only for in-run combat progression**, not account Gold/Gems.

**Source inspection:** `platform/game/Hud.kt` presently draws a coin counter near the upper left (`coinRow`), stage bar/clock, and a connection readout near top right (`drawLink()` around lines 170–206). Its code comments explicitly place a Wi-Fi/Bluetooth RTT numeric readout beside Pause. `GameSurfaceView.kt` draws the renderer and HUD together. **The reported numbers are likely network RTT, but confirm with screenshots/device capture; do not assert this as proven without seeing the screen.**

**Required behavior:** Replace the combat coin HUD area with `LV <n>` and a slim, low-contrast but legible XP progress track, e.g. `LV 14 ▰▰▰▱ 230/300`, with a compact unspent-SP badge; do not cover gameplay. Place Pause in its own protected rectangular hitbox. Stage, timers, boss bar, ping/link label and optional performance indicators must respect inset/cutout/safe rectangles and never collide with Pause or the new XP bar—even on a narrower 16:9 phone, large text, co-op player count changes, active boss HP and status overlays. Prefer a single HUD layout calculation shared by visual draw calls and touch targets. Connection information can collapse to icon+RTT or move to settings under space pressure; never hide a real connection warning. Keep HP and essential combat alerts readable. Avoid a giant yellow XP bar or confetti constantly covering targets; small pulse only at level-up.

### 23.4 Camera: slightly zoomed-in default without losing battlefield readability

**User observation:** Tank seems too small because POV shows too much arena; wants a **moderately closer camera**, not a dramatic crop, to see tank details.

**Source inspection:** `SettingsScreen.kt` already offers **Full arena = 1.0**, **Closer = 1.60**, **Close = 1.85**; `GameSurfaceView.kt` passes `settings.cameraZoom` to the renderer and viewport (`renderer.zoom`, `viewport.followLocal`). Do NOT stack an extra multiplier on these values invisibly. Use the existing camera/setting pipeline and evaluate camera following, co-op split positions, aiming anticipation, boss projectile warning range, enemies spawning just beyond the screen, performance and touch targets.

**Candidate default to TEST, not approve blindly:** `Closer = 1.60` or an interpolated ~1.35–1.5 if source allows a new preset. Preserve the player's saved zoom preference; new default only for profiles without a saved preference. In fights, give the player sufficient forward visibility and telegraphing; use modest dynamic zoom-out for giant bosses if playtesting shows unfair offscreen hits. Record screenshots/video at 1.0/1.35/1.5/1.6/1.85 and evaluate tank visibility vs threat awareness before selection.

### 23.5 Arena edges must be unmistakable without a minimap

**User observation:** Cannot easily tell where the map ends; wants boundary visuals, not a minimap.

**Required behavior:** Build an explicit perimeter treatment **at the actual collision/world bounds**, not at the current camera viewport edges. Candidate: crisp low-profile illuminated barrier segments, beveled floor trim, restrained boundary markers and a faint outer falloff beyond the arena. The user should never mistake a wall for a movement obstacle that isn't there; synchronize visual location with the exact real collision coordinates and co-op shared arena. Test with camera zoom, pause, weapon glow, low/high effects settings, all backgrounds and a player moving into each corner. No minimap, no obscuring neon frame drawn over enemies. Provide an early edge-awareness cue where the camera crop would otherwise hide the perimeter.

### 23.6 More stylish floor/background and premium, game-like UI

**User observation:** The current gameplay background and UI feel too much like standard buttons. Wants something visually pleasing and more premium, as a substantial visual-polish pass bundled with the future rework.

**Visual proposal (not fixed artwork yet):** Distinctive TESSEL arena language: restrained radial/hex/technical floor pattern, subtle center-to-edge contrast, ambient depth lighting and parallax-like shader detail where affordable; arena perimeter visually integrated. Maintain strong contrast with enemy bullets, loot/XP orbs, tank chassis silhouettes, telegraph warnings and color-blind considerations. Dark tactical/sci-fi direction with high-fidelity but lightweight particles; avoid noisy floor textures or a glaring grid. Use native vector/shader/asset resources and a fallback graphics quality preset. Non-game menus should use consistent type hierarchy, concise labels, tactile affordance, considered transitions, clear selection states, accessible actions and coordinated visual language. Avoid unnecessary animations slowing purchases or gameplay. Request 2–3 visual concepts in an **offline/HTML/mock preview** and choose one after screenshot review.

**Performance/accessibility:** Run on lower-end Android devices as well as premium phones, 60fps target where supported; record GPU/frame time, particle count, overdraw and memory before/after. Respect reduced motion, contrast/text scale and all current effect-quality settings. Screen-safe layouts for both controller sticks and Android navigation/cutout insets.

## 24. Acceptance tests and Codex instructions for added changes

| Test | Pass criteria |
| --- | --- |
| Profile keyboard | Name field, cursor and save/Done action clearly above the on-screen IME; no swipe required; value persisted. |
| Profile Developer Mode | Main account/profile buttons including Developer Options visible in supported landscape screen without scroll/clipping at standard font scale, ON and OFF. |
| Compact accessibility | Text legible and taps safe; font scaling triggers a sensible alternative instead of overlapping/clipping. |
| HUD collision | Pause target never overlaps XP, stage, clock, RTT, boss HP, status, score or performance readouts at representative screen resolutions and safe insets. |
| XP top bar | Slim progress and LV/SP easy to read, not attention-dominating; correct numerical values under level-up bursts and co-op. |
| Zoom | Tank noticeably larger than baseline while off-screen threat hit/death rate does not become unfair; saved user preference honored. |
| Arena bounds | Border geometry aligns with actual world limits at every zoom and graphics quality. No minimap. |
| Visual quality | Gameplay clarity, bullets/XP visibility and framerate not materially worsened; quality fallbacks work. |
| 50 stages | No change to total stage count or existing boss cadence without separate explicit approval. |
| Progression integrity | XP curve, gear Mythic bonuses, XP economy builds, save/reconnect, 34 underlying stats remain intact from §1–§22. |

**Coding boundaries:** Since these are design requests and user will add more feedback, Codex should **audit, prototype and prepare tests first**, not merge into the live branch or publish another APK. Source files to inspect first: `PlayerProfileScreen.kt`, `SettingsScreen.kt`, `Hud.kt`, `GameSurfaceView.kt`, viewport/renderer and arena bounds/world collision definitions; plus `CoopLobby.kt` only for regression compatibility. Build screenshot/device QA matrix for profile, IME, HUD and camera, and propose the exact visual assets and their performance budgets. If previous XP prototype still shows a bottom preference, mark **top subtle bar as new selected direction** and update it in the next prototype pass. Maintain an editable single master MD and change ledger.

## 25. Visual work plan, staged for later approval

- **UX audit and static concepts:** capture existing 16:9 and tall landscape layouts, identify safe areas, prototype compact Player Profile with keyboard open, slim top XP meter, Pause placement, three arena floor/border styles, and moderate camera zoom examples.
- **Mechanical / balance preservation:** leave XP projection and native combat studies intact; revisit only if a new visual feature changes combat visibility, XP pickup collection, player controls or win-rate distributions. A camera change can affect human survival but does not by itself change game-state combat stats in the deterministic simulator.
- **Device regression:** test two actual phones in co-op with different fonts/notches, Android IME, network RTT, DEV enabled, boss and level-up HUD overlap, low graphics quality and rotated/keyboard-interrupted flows.
- **Implementation and release gating:** prepare behind a separate design branch; wait for additional notes and the user's explicit implementation/release instruction. Do not silently include this proposal in Build 112.

## 26. Status of user notes and unresolved decisions

**DECIDED:** Full 50 stages; slim **top** XP bar; no in-run coin counter; name field above keyboard; profile fits without scroll when Developer Mode enabled under supported normal landscape sizes; Pause/readout non-overlap; moderately closer camera; clear actual arena perimeter without a minimap; more polished environment and controls; XP/skill/table/equipment constraints unchanged.

**OPEN:** Exact camera zoom default after on-device proof; choice of floor/border art; behavior for extremely large accessibility fonts; detailed compact layout of every Developer Options tool; whether boss +XP curve is sufficient once native XP drop tests run; safe legacy migration details and UX mapping of 34 upgrade definitions into visible table cards.

## 27. Addendum change log

| Date | State | New requirement | Next action |
| --- | --- | --- | --- |
| 2026-12-13 | DECIDED | Player name editor must rise above/with keyboard; no scroll workaround. | Android Compose IME design and device QA. |
| 2026-12-13 | DECIDED | Profile main actions visible without scroll even when Developer Mode enabled. | Compact responsive two-column or grid mock. |
| 2026-12-13 | DECIDED | Slim top XP meter, safe Pause area, connection/readout collision fix. | Unified HUD hitbox/layout audit and screenshots. |
| 2026-12-13 | DECIDED | Slight zoom-in using current settings system; respect existing user choice. | Compare presets with measured battlefield visibility. |
| 2026-12-13 | DECIDED | Visible map bounds, no minimap, upgraded floor and premium menus. | 2–3 concepts with combat readability/performance test. |
| 2026-12-13 | OPEN | Exact designs and additional player notes before release. | Append to canonical MD, keep game unchanged. |

---

## 28. R5 — Completed PC Balance Lab 2: evidence intake, cross-reference, and next XP test (2026-12-13)

**Status: COMPLETE RUN REPORTED / RAW RESULTS NOT YET INGESTED / XP NATIVE TEST PENDING.** User supplied a screenshot of the PC status page at `file:///C:/Users/grega/AppData/Local/TesselLab2/study-161cae4ad136/STATUS.html`. It explicitly shows **80,163 / 80,163 native runs**, **120 / 120 scenario days for 1,000 simulated players** (two 60-day price scenarios), and **12 / 12 scheduled studies complete**, with state **Complete**. These numbers establish queue completion only. The screenshot does **not** show victory rates, XP, medians, economy distributions, errors, checksums, or conclusions. Do not invent those results or label the 120 scenario days as 120 calendar days of real beta users.

**Canonical PC evidence:** `%LOCALAPPDATA%\TesselLab2\current.json` references the study directory. Expected screenshot path: `%LOCALAPPDATA%\TesselLab2\study-161cae4ad136\STATUS.html`. Codex must locate the actual current run, verify the `12/12` completed job manifests and checksums, review `STATUS.html`, feedback, the paired baseline/stretch economy comparisons, all CSV and machine-readable native records, and reconcile with the original 80,163 trial plan. **Preserve all of it read-only**; do not rerun or overwrite the 80,163 completed baselines.

### 28.1 Mandatory cross-reference matrix

| Study / data source | Exact questions to answer | Potential action after evidence review |
| --- | --- | --- |
| `profiles` (mixed pilots, all gear) | Survival by stage/difficulty, kills/min, actual XP opportunity per stage, player skill interactions | Set stage XP budgets and honest early-level timing, including defeat runs. |
| `wallet` / skill economy | When ranks, useful options and promotions exhaust; money carried over and stage timing; role/equipment caps | Compare XP-granted SP against *available* valuable ranks, not merely total points. |
| `beta` vs `beta_stretch` / `comparison` | 1,000 synthetic profiles, 60-day retention/spending assumptions, slots 6→13, Mythic rates, matched payers | Separate the permanent account economy from in-run XP; audit progression and acquisition of XP-positive gear. |
| `challenge` (Impossible gear) | Win/loss by empty, Legendary, Mythic and optimized Mythic; pilot-specific end stage | Preserve skill/gear rewards without guaranteed victories. |
| `edge`, `hunter`, `adapt` | Counterplay, AI intelligence and failure modes at higher difficulties | Do not confuse an AI buff with XP tuning. |
| `crates` and gear studies | XP/Experience item rolls, affinities, attainable 13 slots, Mythic value | Keep rarity meaningful and quantify chance to build a truly strong XP loadout. |
| `calendar` / daily crate | Day-seed effects, stage of first Mythic | Avoid single calendar-day distortion in a synthetic cohort. |
| `replay` / first-minute | Time to first encounter, kill and pickup, downtime | XP UI should reward first fights quickly, not immediately on an idle stage timer. |
| actual 50-stage shop/boss records | Boss clear timing, stage-5/10/.../50 payouts, stage clear rewards | Compare boss XP grants vs +2 direct SP; enforce once-only credit. |

**Do not change price curves in the shipped game** based on these old-money studies: XP replaces the run-shop coin purchase decision, so price-curve results are *mechanistic evidence for saturation*, not transferable XP-balance proof. Cross-reference item acquisition from 60-day beta separately. Preserve permanent Gold/Gems/Forge/crates.

### 28.2 Next native XP test: engineering requirement

Extend **the existing local PC lab** with a separate, opt-in XP/SP adapter using the true Kotlin `World`, PlayerState and shop/reward event logic, instead of treating the old-money wallet as an XP-ready combat engine. The earlier **46,080 Python projections** are useful initial candidate screens only; they freeze battle outcomes and must not be presented as native XP gameplay results. The **80,163 completed** batch also used pre-XP combat mechanics. Newly simulated XP investments must change *real enemy kills, boss timeouts, HP, stage, survival and win rates* in the engine.

**Candidate configurable equations (not final):**

- `xpToNext(L) = round(35 + 32*(L - 1) + 4.7*(L - 1)^1.55)`; run starts `LV=1 / XP=0 / SP=0`; grant **one SP per gained level**.
- `bossXp(stage) = round(100 + 18*stage + 2.8*stage^1.4)` only when a genuine boss is defeated. Compare with no bonus, a smaller/larger XP scalar, and the proposed `+2 SP` boss alternative. Ten scheduled bosses remain at stages 5, 10, …, 50.
- Preserve source `WEALTH` +15% per effective run rank as XP yield in the initial mapping, source `SCAVENGER` +10% yield and pickup bonus, and inspect `EXPERIENCE`, `PICKUP_EFFICIENCY`, `COIN_INCOME` gear paths **before** combining; do not double-count native wallet rewards.
- **XP-specialist builds must remain possible**, even extremely powerful high-end ones. Test `combat_first`, `xp_first`, `xp_balanced`, `xp_late`, `regen_rammer`, `drone_xp` and deliberately optimized 13-slot Mythic-XP loadouts. Compare paired runs, both when a build survives to 50 and when it dies before the XP investment pays off.
- Keep evolving from Basic, gear slot unlocks and equipment stat-cap increases. Include empty, Common, Rare, Epic, Legendary, naturally rolled Mythic, and optimized Mythic gear, all 33 frames, 4 difficulties, 50 stages and mixed skill profiles.

**Phase gating:** Phase 0 snapshot and verify PC run; Phase 1 offline, static source/rank/gear dependency audit and 80k-record reward reconstruction; Phase 2 experimental native adapter with deterministic smoke pairs; Phase 3 targeted multi-seed XP tuning plus holdout seeds; Phase 4 1,000 synthetic-player 60-day XP scenarios using only newly generated *native XP* careers. Never overwrite the earlier beta; keep baseline/stretches and XP arms identified independently. When samples are too small or survival conditioning is severe, report uncertainty instead of a promised win rate.

### 28.3 Required generated feedback

For each candidate, auto-generate `XP-DECISION-REPORT.md`, `XP-BALANCE.csv`, `XP-ISSUES.csv`, `XP-PLAYERS.csv`, `XP-VALIDATION.md` and an offline `XP-Results.html`. Every issue row must include **priority, exact symptom, affected cohort, observed statistic/sample size, evidence file/seed, proposed fix with bounded parameter interval, predicted side effect, and repeat test needed**. Separate `OBSERVED`, `INFERRED`, `PROPOSED` and `UNTESTED`. Include specific feedback for first level timing, upgrade click cadence, skipped/overflow XP, rank exhaustion, Mythic XP power, boss rewards, co-op equitable XP and endgame game-feel. Use statistical confidence intervals and paired-seed comparisons where sensible. A feedback generator is heuristic; it is **not 1,000 real human reviews**.

### 28.4 Safety and release gate

**No user approval to publish this XP rework yet.** Codex may prepare tests, an isolated simulation worktree and experimental native simulator code, but must not modify the live game, release artifacts, server, signing key, paid account systems or canonical saves. Owner will continue supplying notes. Always append user notes and evidence to this same `docs/proposals/TESSEL_XP_SKILL_TABLE_REWORK.md` before proposing an implementation release. R5 is a research/design handoff, NOT a Build 113 APK.

## 29. R5 decision / evidence ledger

| Date | State | Detail |
| --- | --- | --- |
| 2026-12-13 | OBSERVED (screenshot) | PC status reports 80,163 native simulations complete, 120/120 synthetic scenario-days and 12/12 studies. |
| 2026-12-13 | NOT YET VERIFIED | Completed PC raw data, all 12 job hashes, economic findings, battle reports and 1,000 profile findings have not been uploaded in this chat. |
| 2026-12-13 | DECIDED | Cross-reference entire PC lab before deciding XP tuning or changing production balance. |
| 2026-12-13 | DECIDED | Next experiment uses native combat with in-run XP/SP applied, paired seeds and gear-aware economies. |
| 2026-12-13 | OPEN | XP coefficients, boss XP or direct SP, elite gear XP stacking, slot progression and 34-to-12 mapping pending evidence. |
| 2026-12-13 | DECIDED | Preserve 50 stages and all prior R4 usability / premium visual polish notes; no release authorization. |

## 30. R5 native XP pilot and decision evidence (2026-12-13)

| Status | Evidence and decision |
| --- | --- |
| VERIFIED | Lab 2 completed 80,163 native trials in ten native jobs plus two 60-day synthetic account scenarios. All 12 completion manifests and listed hashes passed. Standard and Stretch each drew 23,988 careers. Path Impossible specialist won 105 of 264. |
| VERIFIED | Isolated native research branch `research/xp-r5-native` at `3a9bda7` used Build 111 source `2efc588`. Three coin controls matched the bundled original output field for field and nine smoke cases replayed byte-for-byte. The 822 experiment fights used 78 paired seeds. |
| KEEP AS TARGET | Base XP first level was a median 26.63 s for eight Normal holdout cases. Keep collecting early failure and timing data. |
| HOLD | In the 33-seed holdout, base XP reached 2.42 fewer stages than coins on average, with a 95% paired bootstrap interval from −3.18 to −1.64. In 12 deep pairs, base XP won zero and the coin control won four. Hold gameplay adoption while isolating Common-rank quality, shop repair and SP price effects. |
| HOLD | No deep Impossible win appeared among six seeds per arm. The older specialist archetype has a verified winning bracket and needs a matched replay under XP. |
| OPEN | Compare fractional XP accumulation, boss payout variants, exact 13-slot builds and real policy pairs. Verify repeat credits across saved stage and reconnect. Gate the revised account model on deeper, usable career evidence. |
| PRESERVED | R1–R5, the table design, 34 effects and R4 visual notes remain the design baseline. The new tile map records historical native capacities and proposes placements. No migration or playable integration occurred. |

Research files on the PC include `R5-CROSS-REFERENCE.md`, `UPGRADE-TILE-MAP.csv`, `XP-MODEL.md`, `XP-NATIVE-TESTS.md`, `XP-RESULTS.html`, `XP-BALANCE.csv`, `XP-ISSUES.csv`, `XP-PLAYERS.csv`, `XP-DECISION-REPORT.md` and `XP-VALIDATION.md` in the R5 research folder. The earlier 46,080 static projections preserve the original combat trajectories. The 822 native fights above measure live allocation effects.

## 31. R6 native balance correction (2026-12-13)

| Status | Evidence and decision |
| --- | --- |
| REPRODUCED | All 33 R5 holdout pairs matched their recorded native combat. R5 base XP was -2.42 stages (95% paired bootstrap -3.18 to -1.64) versus coins. |
| DIAGNOSED | Fixed Legendary rank power recovered +0.67 stages (95% paired bootstrap +0.15 to +1.24) versus R5. The native shop funded by a diagnostic XP exchange recovered +1.67 stages (95% paired bootstrap +1.00 to +2.33). Healing and timing alone explained little of the short-panel deficit. Keep effective rank strength, healing, promotions, prices and policy separable. |
| TESTED | R6 used 2,327 native fights and 529 unique matched cases. It covered all 33 actual frames and four difficulties in stage-1, stage-11 and stage-31 windows across seven rotating gear bands. The natural-progression full-career panel used 28 cases. Fixed-frame windows start without earlier purchases. |
| RETAIN TARGET | The combined standard curve observed a median first level at 26.63 s in the Normal short panel. That remains an opening target. Keep the stronger early and slower late curves, stage-scaled boss XP and direct boss SP as experiments. The independent 24-case Wealth test toggled only gear EXPERIENCE. |
| IMPOSSIBLE | Lab 2 Path specialist was 105/264. Exact replay of the preselected 48 coin controls yielded 18/48 wins. Combined XP yielded 0/48 and XP Yield with gear yielded 0/48. On 24 reused benchmark cases the native-shop XP proxy yielded 0/24 and generous ordinary XP yielded 0/24. Keep skilled Mythic success possible without a universal target. |
| VALIDATED IN LAB | The JVM duplicate-boss guard passed in memory and through a fixture-restored wallet. All 41 existing legacy checkpoint/co-op tests passed. The research adapter has no production XP save, reconnect or co-op authority integration. Validate those and twin-boss completion before adoption. |
| OPEN | A legal 13-slot XP profile and native gear-dependent capacity are measured. Maintain every current effect and all 34 ID mappings. Run separate effect checks for each class and resolve native purchase-quality, luck, reroll, paid healing, refunds and other coin-linked benefits before selecting a shipping model. |
| PRESERVED | R1–R5 and the agreed visual decisions stand. The original study, playable branch, server, saves, account currencies and published APKs were untouched. |

See the R6 decision report, interactive dashboard, stage CSV and trace-grounded feedback in the local R6 research package. The R6 results support further calibration, with no release decision.

## 32. R7 progression-power parity research (2026-12-13)

| Status | Evidence and decision |
| --- | --- |
| VERIFIED | The bundled and local R6 archives match SHA-256 and all entry digests. Source lineage is Build 111 at `2efc588`, R5 research at `3a9bda7`, R6 research at `214f2a2`, R7 simulator at `97fb41f` with gear and replay fixtures at `094ccbb`, and the local R6 design at `72c5926`. The original 80,163 Lab 2 results and 12 completion manifests were independently rechecked. |
| EXECUTED | R7 ran 1,204 native research fights on 208 unique case profiles, including a 16-case repeat panel for threshold and price sensitivities. The 132-case career panel covered 33 target frames and four difficulties from stage 1, rotating seven legal gear profiles and pilot policies. The 12-case gear panel measured legal 13-slot Rare- and Legendary-mixed profiles with a Mythic Body, and the optimized Mythic EXP profile. A two-seed deterministic smoke and four-case pilot passed before the queue. |
| CAREER | Coins won 62/132. The native shop funded with the higher XP exchange won 54/132. The direct-SP milestone and hybrid candidates won 17/132 and 20/132. Native shop credits remain a diagnostic and carry no approval for visible combat currency or rarity. |
| IMPOSSIBLE | All 48 coin controls matched their original combat and equipment fields exactly at 18/48 wins (the source bracket remains 105/264). Native budget won 4/48, milestone 0/48, and hybrid 0/48. Keep measuring skilled Mythic wins and the power gap before deciding parity. |
| PRESERVE | Keep combat XP → run level → SP, the separate Gold/Gems/missions/crates/Forge economy, the 50 stages and all existing visual decisions. The crosswalk retains all 34 backend IDs and documents the trial two-SP milestones. Native rank caps and gear extensions remain authoritative. |
| VERIFIED IN FIXTURE | Delayed boss settlement, duplicate clear/boss suppression, and restoration of pending or settled wallet snapshots passed across all ten stages. A saved fixture resumed and settled once in a fresh JVM. All 41 existing co-op and save regression tests passed. Real XP saves, reconnects and per-seat co-op payout are open. Direct boss SP is an experimental comparator. |
| OPEN | Resolve shop utility effects, actual promotion equivalence, exact evolution refund policy and buyer priorities. Gear and skill were rotated, so per-combination win rates remain uncertain. The separate legacy audit finds no permanent XP/currency changes; first Rare and Legendary acquisition dates are unobserved. |

See the R7 interactive dashboard, stage and input data, decision report, player feedback, upgrade crosswalk, and economy audit in the checksummed R7 research package. No playable integration or release was made.


---

## 33. R6 verified evidence received — R7 research authorization (2026-12-13)

**Status: RESEARCH IN PROGRESS; no XP release approval.** The owner has explicitly reaffirmed that the XP system stays. The between-run economy must continue to reward repeated play: permanent Gold/Gems, missions, crates, Forge and equipment progression remain separate from in-run XP. Endgame Mythic and specialized XP-yield items must be useful, but a full 50-stage in-run build should not immediately max every eligible stat.

The owner uploaded the actual `R6-RESULTS-PACKAGE.zip` and asked Codex/PC to proceed with R7. The source `R6-DECISION-REPORT.md` records **2,327 experimental fights** on **529 unique matched cases**, 28 new full-career seeds, and an isolated 48-case Impossible Path subset. Its full-career coin control won **20/28**, XP proxy shop won **11/28**, and XP yield+gear won **11/28**. Impossible Path subset: **18/48 coin** victories, **0/48 XP**. R5 held a −2.42-stage deficit; the fixed-Legendary quality diagnostic recovered +0.67 stages; XP-to-shop-credit proxy recovered +1.67 stages in short 600-second tests. These are separate comparisons, **not additive** and not proof of a final XP economy. Median first level on sampled Normal cases: 26.63 seconds. Coin shop, rank quality, promotions, healing/refunds and selection policy remain the major causal disentanglement tasks.

The uploaded R6 reproducibility notes warn that the proxy shop uses an arbitrary 100 coins per redeemed SP; deep fixed-frame windows start without earlier purchases; a boss fixture validates isolated duplicate awards but **not** production co-op or save semantics; and the 34-to-12 mapping remains proposed, not fully effect-validated. The screenshot and summaries of previous 80,163 Lab 2 trials do not replace these caveats.

### R7 priorities — owner approved research only

1. Restore **mechanical power parity**, not simply larger XP payouts: every underlying upgrade ID, rarity-strength effect, promotion, healing, reroll, discounts and evolution refunds must have an explicit SP-based counterpart or a flagged design decision.
2. Test stage-1–50 native full careers in paired seeded difficulty/frame/gear/skill cohorts. Validate class-specific damage, effective HP, useful remaining capacities, early level timing, boss rewards and XP-specialist survival risk, including real 13-slot equipment.
3. Guard against permanent-currency leakage: in-run XP must not accelerate Gold, Gems, missions or crates without an explicit separately approved economy change. Keep between-run earning deliberately longer-term.
4. Generate trace-grounded simulated feedback, local dashboard, per-stage CSVs, independent reproducibility/hashes and a full results ZIP. Prior 80,163-run outputs must remain read-only.
5. Continue **the same living master document**; do not revert the owner's additional R4 UX notes or overwrite the locally newer R6 appendix. The user's local `design/xp-skill-table` commit `72c5926` reportedly contains R6; the GitHub version at this writing did not include that appendix. Codex must carefully reconcile branches without force pushing or dropping R6 content.
6. **No APK, public build, server write or playable branch merge** until the owner explicitly requests a release. Keep 50 stages and the approved idle-game style skill table with visible rank counters.

**Full technical task:** `MASTER_CODEX_R7.md` in the TESSEL R7 handoff package; use the actual provided R6 input ZIP, not reconstructed numbers.


## 34. Release decision: FULL XP UPDATE, not optional preview (2026-12-13)

**APPROVED SCOPE:** The owner explicitly requests replacing the entire existing Experimental game implementation with the XP/Level/SP/Skill Table rework, not distributing a separate optional preview. This instruction supersedes earlier preview-only release suggestions. Codex is authorized to implement, verify, sign, and publish the replacement onto the existing `tessel-test-experimental` GitHub release channel **once critical quality gates pass**. Preserve independent Stable/production builds; the automatic updater on existing Experimental installs should detect the newer properly signed APK and request Android installation confirmation.

**Nonnegotiable gameplay design:** 50 stages; all 33 tank frames and relevant original stat effects; new XP/level/SP flow replaces in-run coin purchases and rarity-based skill tree; compact no-scroll stat table with numeric rank/cap/remaining; premium HUD, IME-visible player-name entry, compact dev profile, clear arena borders, modest camera zoom and polished graphics. Keep long-term Gold/Gems/missions/crates/Forge/equipment economy intact and meaningful; fully Mythic gear and strong XP-specialist builds must remain possible.

**Critical balance gate:** R7 direct-SP milestone/hybrid arms won 17/132 and 20/132 full careers vs 62/132 coins; these configurations cannot be shipped unchanged. Preserve effective strength from old rank grade, promotions, special purchases, healing, evolution refunds, and equipment-affinity caps. Validate full native career survival and Android behavior before publishing; never conceal missing combat power by merely increasing XP rewards. Include exact legacy save/co-op migration, once-only boss XP awards, two-phone sync and correct signing/updater manifest. Backup current release and allow a safe recovery path without clearing player data. If blockers remain, do not claim the update is published.

**Canonical Codex handoff:** `TESSEL_XP_FULL_UPDATE_CODEX_HANDOFF.md` (the owner-approved full-update variant) alongside this proposal. Reconcile this GitHub design branch with the local R6/R7 appendix; append future notes rather than overwriting them.

## 35. Full-update integration checkpoint and equipment clarification (2026-12-13)

| Status | Evidence and decision |
| --- | --- |
| RECONCILED | The local R5–R7 appendices and the remote full-release authorization were joined in `9fa1148`. Preserve the 50 stages, separate long-term economy, visual decisions and in-place Experimental update scope. |
| DECIDED | Developer crate commands are shortcuts to the normal crate generator. Gear is source-neutral in solo, co-op and Forge, with the same rarity, bonuses, handling and eligibility. Historical item flags retain their serialized value for compatibility only. Wallet integrity, item ID uniqueness, atomic writes and protected-preset checks remain required. |
| IMPLEMENTED ON FEATURE | `b89c89c` removes source-only gear restrictions and labels. It restores the two co-op admission behaviors observed in the installed Build 112 binary. Persistent gear and Forge transactions reject virtual test-currency substitution. Existing item IDs, modifier payloads, forge state and loadout codecs are preserved. |
| FOUNDATION | The same feature checkpoint adds run-local fixed-point XP, SP, duplicate boss-credit prevention and a validated standalone versioned payload. The payload does not replace the live Checkpoint or co-op wire format yet. |
| RELEASE HELD | The full match integration, premium UI, integrated power parity, real save migration and two-phone mixed-equipment verification remain open. No signed XP update was published. Archived public Build 111 and installed Build 112 share the original signing certificate. |

Local validation at feature commit `ba51cc4` assembled the debug APK and completed 873 Android unit cases with zero failures and four skipped. The normal-plus-shortcut equipment wire/checkpoint regression passed. Only one physical phone was available during preflight. The installed Build 112 backup, original signing certificate and public Build 111 recovery are verified. No update was installed or published.

## 36. Build 113 solo integration and release gate (2026-12-13)

| Status | Evidence and decision |
| --- | --- |
| IMPLEMENTED ON FEATURE | `274fa07` connects run-local XP to new solo campaigns, the top HUD, a 12-group skill workspace, native rank/equipment caps, SP purchases and promotions, stage repair and the versioned solo checkpoint envelope. The profile name field requests visibility above the IME. |
| DIAGNOSTIC TUNING | `dfea80f` increases later stage-clear XP and applies Legendary-equivalent rank power from stage 5. The 16-case paired native sample had four coin victories, three initial XP victories and two tuned XP victories. Mean stage deficit changed from 6.75 to 5.75. This sample does not establish combat parity. |
| PRESERVED | Original coin checkpoints still restore their original ranks and wallet. Source-neutral equipment and the Build 112 co-op admission repair remain part of the feature branch. Permanent account, crate, mission and Forge rules receive no XP reward writes. |
| RELEASE HELD | Co-op still uses the original progression protocol. Full co-op XP, compatibility checks for migrating existing coin campaigns, remaining premium UX, physical two-phone and installed updater validation are open. Build 111 remains public and 111/112 recovery files are private. |

Build 113 private validation must retain the original TESSEL test certificate. No public Experimental replacement is authorized by test success alone while critical release gates remain incomplete.

## 37. Build 113 co-op integration and Experimental verification gate (2026-12-13)

| Status | Evidence and decision |
| --- | --- |
| IMPLEMENTED ON FEATURE | Candidate source commit `802bfc5` extends the native run wallet, 12-group skill workspace, XP HUD, rank purchases and promotion to new non-training co-op runs. The host validates the seat, stage, SP balance and run epoch. The checkpoint envelope preserves wallets per seat and duplicate boss settlement protection. |
| COMPATIBILITY | Legacy coin saves retain their progression and show a notice. Wire 41 separates the XP packet layout from old clients, which receive an update-required path. Source-neutral equipment and the unchanged item payload stay in place. |
| VISUALS | The arena marks its actual boundary. Profile actions are pinned when the name field is not being edited with the keyboard open. Physical layout and boss-telegraph signoff remain open. |
| LOCAL QA | Android compilation and regression passed with 872 passes, zero failures and four existing skips. Core fixtures cover seat-scoped spend, duplicate and stale packets, shop readiness separation, version mismatch, checkpoint restore and boss replay. The native smoke passed. The paired solo sample reached 2/16 XP versus 4/16 coin wins, with a mean XP deficit of 5.75 stages. Co-op balance parity remains open. |
| PRIVATE CANDIDATE | VersionCode 113 uses the original TESSEL Test certificate and verifies with APK signature schemes v2 and v3. APK SHA-256 `7913804011035e9c75be4b5155782f4f5f4db3ac978c01bbb6d64c7a78710ffb`. Build 111 and 112 recovery APKs verified with the same signer. |
| RELEASE HELD | No physical phones were attached. In-place updates over 111 and 112, installed profile and old checkpoints, mixed-source gear, reconnect and the live updater remain unverified. The local emulator could not boot because hardware acceleration was unavailable. The protection check still reports intentional differences from its Wire 40 source pins. Experimental continues to serve Build 111. |

## 38. Build 113 device QA and Experimental release (2026-12-13)

Build 113 source `e5ee8a9` was published through the existing Experimental tag. The original signer, version code 113 and SHA-256 `a46c09616ed3d50250a5e9da6b3083f87bd9a499ac4e5822f37ef12f7ca23780` were confirmed on an anonymous public download. The release API lists a single matching APK. Build 111 and 112 recovery files were preserved.

A physical Build 112 in-place upgrade retained all 39 backed-up files. The original two solo saves, hosted checkpoint, and two ledgers remained byte-identical after testing the final build. An Easy solo test reached level 2, bought one Damage rank and restored it after relaunch. The phone verified the repaired HUD and readable Skills and Stats tabs. The existing live tank panel is reused. Android regression ended with 872 passes and four pre-existing skips.

One phone was available. Two-phone equipment, reconnect, XP synchronization and hosted continuation remain unverified, as does the in-app prompt on a device still running 111 or 112. The live release API and public APK satisfy the updater metadata checks.

[Experimental APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-113.apk)

## 39. Combined live stats and one-tap skill purchases (2026-12-13)

Build 114 combined live combat values with the XP skill table. Rank and promotion forecasts use the simulation's normal upgrade math and the co-op host can provide the same per-seat data. Physical QA verified that a Damage rank preview of 2.47 to 3.27 matched the purchased result. Build 114 was published, verified and retained as a private recovery artifact.

Build 115 replaces the group and detail views with direct skill purchase buttons carrying their SP costs and stat previews. The Android regression suite and the targeted one-tap purchase test passed. The published Build 115 asset uses the original signing certificate and SHA-256 `3f61b5847caee14713c5778ca6f60805b746ece65c8119efad1613f7c4dfa21d` at feature commit `ac37d8d`. Build 114 detected and downloaded the new version on startup. Android recommended a Play Protect scan. The verified public APK was installed with ADB and the existing checkpoint and ledger files remained byte-identical. Two-phone co-op was not exercised.

[Experimental APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-115.apk)

## 40. Compact core skills and combat XP (2026-12-13)

Experimental Build 116 (`044f03b`) fits core skills into an adaptive one-screen layout. New XP campaigns award blue XP from enemies and pickups with no stage-clear XP award. The team's highest Growth benefits every present co-op seat. Projectiles use a capped damage budget for overpenetration. The co-op host resolves XP campaign hits using Wire 42. The retired run skill IDs and owned ranks remain readable in old saves. They are unavailable for new XP purchases.

Android regression recorded 876 passes and four existing skips. A physical update retained 48 backed-up files, opened the saved shop and displayed all 14 Basic skills without scrolling. The playtest profile opened a 1,000-crate Standard batch through the normal equipment generator. Automated tests verified that tank and ability unlocks persist with a 1,000-item inventory. The deterministic native sample had one win in each arm across four matched careers. XP averaged 2.5 fewer stages and the XP win left 66 SP unused. Two-phone verification remains open.

The public APK and original signer were verified. SHA-256 `b326c3334e1b31da966d74f61fdc90b775753d844b5533a9c3822af0e7cc55e4`. Build 115 was archived before replacing the Experimental asset.

[Experimental APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-116.apk)

## 41. Build 116 skill correction and Build 117 validation (2026-12-13)

The Build 116 source was recovered from the local feature checkpoint `044f03b519c941d5ed091527dc3eb3b14c6b7df0`. The QA appendices from the newer local proposal were retained. No older GitHub branch was applied over this source.

The four original archives matched their manifest SHA-256. They contained 6,044 Impossible client events, 6 Easy solo-resume events, 2,365 Impossible client events, and 25,995 Impossible host events. All are assisted captures. Their relationships are unknown, and none contains XP/SP purchase or award events. The host logged 5,272 outgoing damage events and three boss defeats. Its four-element rank tuple contains skill ID, invested rank, structural capacity and currently useful ranks. The clients used three-element tuples with the legacy display caps. The Stage 16 decimal damage field is a combat value. The original reports and saves remain private.

Build 116's XP co-op path called the legacy rank stage ceiling. A regression expected 19 useful Damage ranks but reproduced 10, and the same-stage purchase beyond rank 10 failed despite funds. Build 117 corrects the native rule, leaves effective stat ceilings and the original coin rules in place, and routes the existing Wire 42 projection through the corrected rank model. A separate reserve-catalog regression keeps all three retired IDs out of XP. The 34-ID crosswalk documents preserved effects and applies only display grouping to retained IDs.

The Build 117 table distinguishes invested ranks, structural cap, remaining ranks, SP cost and a real stat ceiling. Related independent ranks share 8 to 11 visible categories across the 33 frames, without scroll. The XP event schema adds award, level, point and transaction events. Host diagnostic outcomes and client snapshot receipts use the existing connection rather than altering the packet layout.

The same update restores native perk cards and tank evolution previews through the existing reward resolver. The XP shop shows one free heal per stage, with the host retaining authority in co-op. The first heal spends neither SP nor coins. Equipment bulk dismantle now supports the test wallet and remains confirmation-gated, preserving favorites and all preset assignments. The earlier 4,096-item gameplay quota is removed. Saves above that count use a wider Arsenal payload while the ledger envelope, checkpoint and Wire 42 retain their formats. Earlier apps cannot read wide inventory saves.

The Garage picker displays the exact skill affinity with its added rank count, and affinity grouping sorts by the same label. The right pane switches between starting stats and a grid of all applicable equipped affinities without scrolling. New offensive slots roll offensive affinities 75% of the time. Existing items preserve their old affinity. The post-affinity native audit ran 528 frame/difficulty/loadout combinations, 10,560 impact rows and five complete 50-stage synthetic campaigns. Raw damage increased in all 800 controlled Impossible rank increments. The older Build 116 loadout decoder accepted a new weapon loadout using the unchanged record size.

The developer wallet now lets real local purchases and paid Forge actions use the appropriate infinite currency. The displayed infinity reads from the same Ledger rule as atomic spending; the stored balance for each enabled toggle is unchanged. Normal costs for the other currency and the account reward gates remain in effect.
