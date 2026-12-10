# Solo campaign combat calibration

Build 90 and the pre-change solo campaign had the same baseline weapon and opening reward constants. The paired empty-loadout pilots both started at 12.71 mean DPS and reached their first shop with about 66 coins. Pre-change Mythic equipment raised mean starting DPS to 15.10. The extra campaign rank shop also competed for the ordinary coin balance. Pilots made 0.98 purchases there per run, versus 1.50 purchases via Build 90’s old skill commands. These results isolate equipment stacking and the extra purchase lane more clearly than a comparison of enemy health alone.

The proposal reduces projectile damage, firing and drone replacement rates, and excess critical damage. An item with the strongest effect for a stat still contributes in full. Additional equipment contributing to that stat provides 55% of its listed bonus, and ram uses one additive damage/impact factor. Enemy and boss hull are each scaled to 97%, so survivability tuning does not hide excessive burst behind a larger health pool. Pickup value rises by 15% for regular enemies and 20% for bosses. Wave clears pay a higher guaranteed base and a larger per-kill contribution. Boss clears add a guaranteed scaled payout. Equipment-aware card prices and paid refreshes use 93% and 83% of their previous quotes before rounding. The first opening refresh still rounds to 2 coins. Existing reward, drop, quote and combat paths read these values from the master JSON. The new calibration applies to solo campaigns with the Arsenal snapshot marker.

## Paired opening runs

Each source ran 528 native scenarios at 60 Hz. The matrix covers 33 starting frames, four difficulties, and empty, mixed, Legendary and full-capacity Mythic loadouts for every frame and difficulty. Build 90 has no account equipment, so its four matched loadout positions repeat the same unmodified run. Each comparison uses seed 20261210, the same deterministic pilots and a reroll attempt every third shop when the pilot can reserve the cheapest eligible card price. The pilot starts in the chosen frame to cover the full roster without waiting for account or run evolution, uses real projectiles and checkouts, and stops at the first boss shop, death, or 180 simulated seconds. Starting DPS is the game's projectile estimate. Actual damaged enemies and boss timings additionally exercise melee, drones, movement and hit resolution.

| Metric | Build 90 | Pre-change | Proposed |
|---|---:|---:|---:|
| Starting damage per projectile | 3.22 | 3.54 | 3.27 |
| Starting fire rate per second | 3.66 | 3.69 | 3.55 |
| Starting projectile DPS | 12.71 | 14.07 | 12.40 |
| Starting critical multiplier | 1.42 | 1.42 | 1.37 |
| First-shop coins | 66.23 | 67.18 | 76.63 |
| Eligible affordable cards at first shop | 2.96 | 2.95 | 2.99 |
| Total coins earned in sampled opening | 387.36 | 415.65 | 481.62 |
| Coins earned from first boss spawn through its shop | 92.39 | 97.10 | 133.26 |
| Cards bought per run | 10.14 | 10.35 | 10.34 |
| Separate skill purchases per run | 1.50 | 0.98 | 0.00 |
| Rerolls per run | 1.16 | 1.19 | 1.16 |
| End stage | 4.49 | 4.58 | 4.49 |
| Damage taken per run | 11.94 | 12.61 | 12.57 |
| Alive at cutoff | 428/528 | 447/528 | 436/528 |
| First boss defeated | 372/528 | 399/528 | 388/528 |
| Boss kill time, among successful fights | 13.73 s | 13.70 s | 14.09 s |

First-shop and boss-income means omit runs that did not reach those checkpoints. Build 90, pre-change and proposed reached the first shop 496, 511 and 498 times, respectively. All pilots who bought an upgrade started doing so in stage 1. Boss kill time starts at spawn. Boss-stage income also includes ordinary enemies and the stage-clear reward.

| Loadout | Pre-change DPS | Proposed DPS | Pre-change first boss kills | Proposed first boss kills |
|---|---:|---:|---:|---:|
| Empty | 12.71 | 11.43 | 93/132 | 91/132 |
| Mixed | 13.86 | 12.27 | 101/132 | 94/132 |
| Legendary | 14.60 | 12.78 | 101/132 | 102/132 |
| Full-capacity Mythic | 15.10 | 13.11 | 104/132 | 101/132 |

The full-capacity Mythic starting DPS gap over empty gear fell from 18.8% to 14.7%. The largest difficulty-level shift was Impossible, with 39/132 boss clears versus 52/132 pre-change and 40/132 in Build 90. Easy reached 130/132, and Normal and Hard held at 118/132 and 101/132. These synthetic runs measure opening progression. A proposed-only sweep additionally ran 1,188 native 9-second wave probes across all frame and difficulty combinations at stages 1, 4, 9, 14, 21, 29, 34, 41 and 46. Sixteen longer pilot runs ended between stages 1 and 28 without clearing the full campaign. The later samples validate simulation paths and give a limited picture of endgame pacing.

## Reproduce

Run from the Game repository. The Python entry point compiles the historical Git trees and current core with the standalone Kotlin compiler. It writes raw CSV, report JSON and rendered Markdown into the chosen output directory.

```powershell
python -B tools/balance/simulate.py calibration --reference 50d98397688dccc403baebb1c4d5c1705593610e --out ../Builds/Balance/combat-calibration-baseline
python -B tools/balance/simulate.py calibration --reference 2120eb1 --out ../Builds/Balance/combat-calibration-current
python -B tools/balance/simulate.py calibration --out ../Builds/Balance/combat-calibration-proposed
python -B tools/balance/simulate.py combat --samples 1188 --out ../Builds/Balance/combat-calibration-suites-smoke
python -B tools/balance/simulate.py campaign --out ../Builds/Balance/combat-calibration-suites-smoke
```

Measured raw results are under `Builds/Balance`, in the paired run directories ending `7d51c8fc1158-calibration`, `fc96819398b7-calibration` and `3dc4014f6663-calibration`. The two validation runs use fingerprint `32c809cb88ca` with `combat` and `campaign` suffixes. The proposed data came from the combined combat and tree commits. Comparing their core sources to the integrated checkout showed only additional visual-motion config constants.
