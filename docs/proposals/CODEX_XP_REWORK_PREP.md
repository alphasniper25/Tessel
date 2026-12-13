# TESSEL — Codex local preparation handoff, XP/Skill Table R3

**Status: PREPARATION ONLY. DO NOT BUILD AN APK, MERGE, CHANGE LIVE CODE, PUBLISH, SIGN, OR RELEASE THE REWORK.** Owner has more notes to add. Protect Build 112 multiplayer hotfix, signed releases, saved games, permanent currency, multiplayer protocol, keys and account data.

## Files to use

- `TESSEL_XP_SKILL_TABLE_REWORK.md` — **living canonical requirements**. All new owner notes go here, with date, decision state, and acceptance tests. Maintain this exact filename. Do not start a parallel contradictory spec.
- `XP_EVIDENCE_REPORT.md` — real dataset interpretation and initial projection findings.
- `xp_projection.py` — deterministic Python XP overlay. `XP_Evidence/*.csv` — 46,080 reward projections from 768 earlier native Kotlin playthroughs. **Do not label these as new native battles.**
- `TESSEL_Skill_Table_Prototype.html` — last 33-tank UI prototype; a concept, not complete 34-lane rules.
- `TesselLab/evidence/wallet/metrics.csv` — native evidence source. 768 campaigns; may be replaced by a newer *validated* local dataset in a versioned analysis.

## Prepare a safe worktree

1. Inspect `AGENTS.md`, `CURRENT.md`, `PROJECT-MAP.md`, `.agents/skills/tessel-balance/SKILL.md`, `.agents/skills/tessel-validation/SKILL.md`.
2. Fetch latest GitHub, verify source/release drift and integrate the essential **Build 112 co-op lobby hotfix** in the design plan. Do not revert it. Keep existing experiments and rollback archives.
3. Create a separate branch `design/xp-skill-table` from an appropriate verified base. Do not push implementation or merge to production until the owner explicitly approves.
4. Copy the full canonical spec into `docs/proposals/TESSEL_XP_SKILL_TABLE_REWORK.md` and the evidence report into `docs/proposals/XP_EVIDENCE_REPORT.md`. Treat these as design documents. Record exact baseline SHA in them.
5. Store test artifacts under a clearly marked `development/xp_rework/` folder without modifying release manifests.

## First deliverables: audit and exact map, no gameplay edits

- `INTEGRATION-AUDIT.md`: all reads and writes for run `coins`, `earned`, `upgradeSpent`, `WEALTH`, `PICKUP_EFFICIENCY`, `SCAVENGER`, `HEAL_POWER`, `FIELD_MEDIC`, shop heals, rerolls, promotion/quality bits, account Gold/Gems/XP, equipment experience/coin income, stage clear rewards, boss rewards, stage checkpoint, solo/co-op persistence and wire packet fields.
- `UPGRADE-TILE-MAP.csv`: **each of the 34 actual Upgrades IDs** mapped to one of at most 12 visible cards for each class family; include underlying source stat, cap, firstStage, class applicability, gear affinity, stat delta, SP cost rationale, evolution conversion and migration strategy. Do not assume one uniform cost for +80% single-rank Core Breaker and +15% ordinary Damage.
- `XP-MODEL.md`: stage-level XP budget normalized from **actual engine reward events**; proposed threshold `round(35 + 32*(L-1) + 4.7*(L-1)^1.55)`; boss XP `round(100 + 18*s + 2.8*s^1.4)`, on boss clear only; comparison against direct boss +2SP. Test 1st XP level between 20–40 seconds for ordinary surviving runs; force selection only after human device review.
- `PERSISTENCE-COMPATIBILITY.md`: versioned snapshot/wire migration and deduplication; old saves, unranked states, reward protection and stage 50.
- `UI-MEASUREMENTS.md`: 33 frames, 4x3 cards no-scroll, landscape small-screen pixel budgets, bottom/top bar thumb-occlusion testing, readability and talkback accessibility.

## Add a native Kotlin simulator extension only after audit

The Python overlay does not adjust kills or deaths after XP investment. Create an opt-in experimental run-progression adapter using real Kotlin `World`, `Shop`, `PlayerState`, `CampaignEconomy` and equipment computations, with separate XP/level/SP state. Do not change production app at first. Test points purchased during or after combat, class evolution/refunds, XP pickup events, boss/stage rewards and high gear budgets. Preserve real coin runs as the A arm. Use paired seeds, clear data labels and tests; never silently synthesize a combat victory.

Test matrix: all 33 frames, all 4 difficulties, 50 stages, empty/Common/Rare/Epic/Legendary/Mythic/economy gear, and at least combat-only/XP-first/XP-balanced/late-XP policies. Include 13-slot equipment and tier-dependent caps, early/mid/late XP. Track first level time, level-ups per minute, points allocated, leftover SP, maxed useful ranks, deaths, actual win rate, phase transitions, co-op sync, and BossXP sources. Expand to 1,000 simulated users × 60 simulated days only when native tests are validated; distinguish synthetic players from live beta testers.

## Owner's design constraints (non-negotiable until changed explicitly)

- Exactly **50** campaign stages.
- Coins **earned within the run** become combat XP; levels award SP. **Account XP and permanent Gold/Gems stay separate**.
- The skill tree presentation and random upgrade card rarity are retired, but combat effects, meaningful max rank caps and gear benefits are preserved unless the owner explicitly requests a balancing change.
- Rammers see ram/shield/regen appropriately; drones see replacement and fleet stats; shooters show their actual fire rate. Do not spend one ID while improving a different ID.
- XP specialist builds must remain possible and potentially spectacular, at a genuine early combat opportunity cost. Mythic gear gives strong synergies and more headroom; Impossible remains challenging but not mathematically hopeless with good gear/pilot skill.
- Twelve readable, touch-friendly cards on one landscape screen, no map panning/scrolling. Clearly show `CURRENT / MAX`, `LEFT`, `NEXT +...`, `MAXED` and SP affordability. All 34 backend IDs get explicit treatment.
- No premature releases. More user notes are pending; keep the canonical MD file editable and append changes to the decision log.

## Existing report reproducibility

From the package root, run `python xp_projection.py`. Requires Python stdlib only. The source metrics CSV must be at `TesselLab/evidence/wallet/metrics.csv`. Results rewrite `XP_Evidence` deterministically. Compare SHA256 and all rows against bundled evidence before any refinements. Do not run original 80,163-trial native queue over/inside this evidence folder.

## What to report after preparation

Give the owner a concise preparation summary, any critical blockers, the mapping audit, and explicit evidence naming what was tested versus merely projected. Do not claim an XP APK exists or start the full overnight lab without authorization. Wait for more notes in the canonical MD.

## R4 — additional UX and environment preparation (2026-12-13)

The canonical MD now includes §23–§27 for keyboard-safe player-name editing, non-scrolling compact profile with dev options, Pause/RTT safe-area conflict, slim **top** XP display, modest existing zoom adjustment, real arena-boundary visualization, premium floor/background and game-like menus. Read and preserve those sections before proposing implementation. Continue to hold the XP gameplay overhaul and original 50 stages until the user explicitly authorizes a release.

**Source audit starting points:**
- `ui/screens/PlayerProfileScreen.kt` — two `verticalScroll` columns; `BasicTextField` for username at ~84; plan IME-pinned input and a scroll-free standard landscape profile, preserve all account functions.
- `ui/screens/SettingsScreen.kt` — existing zoom choices 1.0 / 1.60 / 1.85 and Developer Mode controls. Do not silently override an existing saved camera preference.
- `platform/game/Hud.kt` — coin counter, stage/clock, and top-right link RTT drawn just left of Pause; calculate safe areas and touch hitboxes jointly with the XP bar and current controls.
- `platform/game/GameSurfaceView.kt` — passes `settings.cameraZoom` into renderer/viewport, draws HUD, and contains pause control. Inspect actual arena bounds and renderer floor before drawing border art.

**Deliverables before coding a new release:** (1) exact source dependency/change list; (2) profile keyboard-open and dev-mode-on screenshots at 16:9 plus tall landscape; (3) safe HUD layout diagram; (4) three zoom screenshots with enemy telegraph safety comparison; (5) 2–3 environment/border visual concepts and perf fallback; (6) regressions for co-op, saved equipment and native XP/skill models; (7) append future user notes to same canonical master markdown, never overwrite or replace it.
