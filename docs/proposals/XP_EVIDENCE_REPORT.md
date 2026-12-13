# TESSEL XP rework — empirical counterfactual projection report

**Generated:** 2026-12-13. **Status:** Research, not a game patch. **Source:** earlier Build 111-compatible native Kotlin lab dataset `TesselLab/evidence/wallet/metrics.csv`; 768 recorded playthroughs with 33-frame game engine mechanics, gear tiers and four difficulties. See `xp_projection.py` for the deterministic calculation and `XP_Evidence` for every individual scenario. This study projects rewards onto **unchanged recorded combat outcomes**, not native fights with new SP upgrades.

## Study design

- 768 source campaigns × 5 XP curves × 4 SP investment strategies × 3 boss reward rules = **46,080 projections**. Source campaigns contain 458 victories; difficulty, gear, bot skill/style and seed are varied but coverage is **not** an independent representative sample of real human players.
- Every source per-stage **earned-coin delta** becomes a starting XP budget. It is adjusted approximately for the native preceding Wealth ranks (using `lane_records`, +15% per rank) to avoid double-applying yield boosts. Existing observed collection/pickup bonuses may still be folded into stage earnings. Extra equipped gear `EXPERIENCE` is applied in the proposal as a run-XP multiplier, pending an actual modifier code-path audit. Baseline item caps are scenario assumptions, not per-item inspected caps.
- XP rank choices are allocated at **stage end**, not mid-fight; thresholds advance as many levels as awarded; carry-over XP persists. Investment policies: combat-only, XP first, balanced XP (spaced levels), XP after stage 20. XP Yield +15% per rank with scenario cap 6 (empty/common), 7 (Rare/mixed/Epic) and 8 (Legendary/Mythic/economy), consistent with the native Wealth solo cap and possible qualifying equipment expansions, but exact capacity requires item-level verification.
- Boss scenarios: none; boss stage XP `round(100+18s+2.8s^1.4)`; or +2 direct SP per actual cleared boss stage. Rewards only after a recorded clear. `XP_to_next(L) = round(a + b(L-1) + c(L-1)^d)`.

## Key result — proposed first-level threshold

| Candidate | a | b | c | d | Character | Early behavior |
|---|---:|---:|---:|---:|---|---|
| R2 original | 65 | 18 | 2.2 | 1.55 | Old design baseline | Low early cost; can over-produce late levels. |
| A fast start | 45 | 30 | 3.8 | 1.55 | Faster overall progression | Worth comparing for exciting runs. |
| B moderate | 55 | 32 | 4.7 | 1.55 | Slower first point | Normal/Rare stage-end median first point ~60 s. |
| **B early reward** | **35** | **32** | **4.7** | **1.55** | **Recommended device-test candidate** | Easy/empty ~22 s; Normal/Rare ~29 s stage-end median first point. |
| C late friction | 45 | 35 | 5.5 | 1.55 | Lower late SP totals | Control if XP builds dominate. |

First-level times are only observed at **stage-end snapshot resolution** and can be later than the real moment that XP would be collected during combat. For Impossible, early defeat biases samples heavily; do not interpret surviving players as the average Impossible player.

## Stage-by-stage median levels — B early reward, boss XP, no XP-focused purchases

The table is **conditional on the player reaching the stage**; equipment and bot behaviors are those of the original coin game. 24 native trajectories per cohort are represented at stage 1; later rows can have fewer survivors.

| Native difficulty / gear | Stage 1 | Stage 5 | Stage 10 | Stage 20 | Stage 30 | Stage 40 | Stage 50 | Actual native victories |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Easy, empty | 2 | 5 | 9 | 18 | 26 | 34 | 44 | 24/24 |
| Normal, Rare | 2 | 6 | 10 | 20 | 28 | 36 | 47 | 24/24 |
| Normal, Legendary | 2 | 6 | 11 | 21 | 30 | 37 | 49 | 14/24 |
| Hard, Mythic | 2 | 6.5 | 11 | 23 | 31 | 37 | 48.5 | 20/24 |
| Impossible, Mythic | 3 | 8 | 14 | 29 (9 survivors) | 42 (1 survivor) | — | — | 0/24 |

**Important:** high stage levels do not establish balance for Impossible. Most trajectories died before stage 20 and there were no wins in this sampled cohort. These figures are *not* predicted new win rates.

## XP-maxing option — intentional broken build and risk

Matched reward projections with the fast first-level curve and boss XP:

| Native cohort | Combat-only final LV | XP-first final LV | Combat-only combat SP | XP-first combat SP after XP ranks | Actual XP ranks invested |
|---|---:|---:|---:|---:|---:|
| Easy / Empty | 44 | 57 | 43 | 50 | 6 |
| Normal / Rare | 47 | 62 | 46 | 54 | 7 |
| Normal / Legendary | 49 | 67 | 48 | 58 | 8 |
| Hard / Mythic | 48.5 | 66 | 47.5 | 57 | 8 |
| Impossible / Mythic | 18.5 | 25 | 17.5 | 16 | 8 |

This is a **counterfactual maximum**, not evidence that XP-first is the best real build. The model preserves the same enemy kill rate, fights, wins and survival after diverting up to 8 early points away from offense/HP. That assumption especially overstates XP-first on Hard/Impossible. An appropriate goal is XP builds that *can* become spectacular when skillful players survive a vulnerable ramp-up, not a mathematically mandatory first purchase.

## Boss choice comparison

On the exact same **458 winning native trajectories** with the B moderate curve and no XP investment:

| Boss policy | Median LV | Median total earned SP | Notes |
|---|---:|---:|---|
| No extra | 43 | 42 | Control |
| Stage-scaled boss XP | 46 | 45 | Adds ~3 late levels on median; uses one progression currency |
| Direct +2 SP per boss | 43 | 62 | +20 SP across ten bosses; can overwhelm caps without changing LV |

Recommendation: start with stage-scaled **boss XP** and display `BOSS CLEAR +XP` as a satisfying reward; expose +2 SP only as a **developer experimental toggle** and test effect on max-out timing. The XP amount is a hypothesis; another approach is boss award as a fraction of stage threat XP, capped and adjusted by expected kill duration.

## What the simulation *cannot* show yet

- New rank purchases changing DPS, HP, regen, shields, pickup efficiency and boss clear probability; XP builds are **not combat backtested**.
- Actual live XP orb collection times and VFX, stopping the XP bar mid-stage, stage-end/shop scheduling, or co-op credit fairness.
- Real per-item Mythic loadout capacity and experience/coin-income interaction; the experiment uses coarse equipment category assumptions.
- Human engagement, whether 12 tiles are readable on phones, and whether current heavy-hit ranks need multi-SP prices.
- XP behavior after death, reload, out-of-bounds, reconnect and boss replay.

**Required follow-up:** native Kotlin stage stream integration; 33 tank frames × 4 difficulty × 7/8 equipment tiers × 4 point-allocation policies × stage 1–50, paired seeds. Track first level time; level/SP by stage; rare/economy/Mythic rank use and exhaustion; old/new win-rate delta; session length; deaths; fair co-op accrual; exploit farming. Then run targeted Android/two-device human playtests. No release without approval.

## Reproduction

Run `python xp_projection.py` in the package folder. Source data is included under `TesselLab/evidence/wallet/metrics.csv` for reproducibility. This computation is CPU-only, deterministic and uses **no model/API tokens**. Results are in `XP_Evidence/all_projections.csv` (46,080 rows), `cohort_summary.csv`, `headline.txt`.