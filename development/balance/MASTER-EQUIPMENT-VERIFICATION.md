# Master equipment verification

The Forge simulation used the native store rules, item codec and seeded generation. Build 96 and the new Forge each ran 24,000 scenarios with seed 20261210. Each pilot attempted up to 60 rerolls, seeking one copy of its target stat on Common and Uncommon items and two copies on Rare through Mythic items. The pilot locks matching rolls and repairs broken gear as needed. Build 96 bought vacant slots separately. The new Forge fills them during regular rerolls.

| Rarity | Goal rate, 96 → 97 | Gold at goal, 96 → 97 | Gems at goal, 96 → 97 | Repairs per pilot, 96 → 97 |
|---|---:|---:|---:|---:|
| Common | 80.1% → 80.3% | 363.65 → 360.93 | 3.76 → 1.92 | 3.01 → 1.61 |
| Uncommon | 93.9% → 93.8% | 328.19 → 333.79 | 3.60 → 1.36 | 1.28 → 0.65 |
| Rare | 87.3% → 88.3% | 744.86 → 750.20 | 17.02 → 12.75 | 1.76 → 0.85 |
| Epic | 95.5% → 95.3% | 837.72 → 867.80 | 22.14 → 17.57 | 0.94 → 0.41 |
| Legendary | 98.6% → 98.6% | 905.48 → 923.50 | 18.26 → 13.30 | 0.49 → 0.15 |
| Mythic | 99.8% → 99.4% | 946.29 → 960.94 | 19.29 → 14.89 | 0.26 → 0.05 |

Spending averages cover successful runs. Repairs cover every pilot. Every resulting item passed the inventory codec round trip. A Mythic item's combined salvage returned at most 94.4% of one unit of the cheapest paid crate, counting both currencies at their best bundle rates. Test-funded mutations remain marked as test gear and have no salvage payout.

## Campaign

The paired matrices used the actual Build 90 and Build 96 source and the candidate combat configuration. Each ran 1,584 opening cases across 33 tanks, all four difficulties, six pilot styles and two purchase policies. Equipment tiers rotate through the matrix where the source supports equipment. Prior role AI calibrations established the live tactical behavior. Build 97 keeps the same role weights, geometry constraints and AI timing.

Mean observed survival in seconds and first-boss clears out of 198 are shown for each cohort.

| Difficulty and policy | Build 90 | Build 96 | Build 97 |
|---|---:|---:|---:|
| Easy, zero upgrades | 215.75 / 152 | 218.58 / 153 | 220.24 / 159 |
| Easy, purchasing | 226.65 / 163 | 227.13 / 163 | 226.92 / 165 |
| Normal, zero upgrades | 202.64 / 128 | 208.32 / 134 | 208.14 / 135 |
| Normal, purchasing | 220.26 / 152 | 223.51 / 159 | 222.71 / 160 |
| Hard, zero upgrades | 187.94 / 109 | 194.76 / 119 | 194.97 / 115 |
| Hard, purchasing | 205.13 / 134 | 211.59 / 144 | 211.20 / 140 |
| Impossible, zero upgrades | 89.76 / 28 | 95.36 / 29 | 94.97 / 32 |
| Impossible, purchasing | 114.01 / 52 | 122.88 / 56 | 123.00 / 59 |

Impossible pilots reaching the first shop held 101.67 coins on Build 90, 127.70 on Build 96 and 132.73 on Build 97. Without purchases, Impossible survival fell by 0.39 seconds versus Build 96 while first-boss clears rose from 29 to 32. Purchasing gave roughly 28 additional seconds and 27 more first-boss clears on Build 97. The tuning increases available coins while reducing projectile, firing-rate and critical scaling. The opening runs show little change in overall Impossible survival. Mean per-run p95 for sampled Impossible steps ranged from 39.52 to 41.65 microseconds across Build 96 and 97 purchase groups in this concurrent desktop JVM run. Phone frame timing still needs a device.

The longer experiment ran 48 cases per source. Build 97 reached stages 50, 40, 43 and 9 on Easy through Impossible, with one Easy victory. Build 96 reached 50, 40, 42 and 8, also with one Easy victory. Build 90 recorded an Easy and a Normal victory. None of the 36 Impossible endurance runs across the three builds ended in a victory. Late-campaign Impossible balance remains open for player testing.

## Reproduce

~~~powershell
python -B tools/balance/simulate.py forge --reference a72adfa --out ../Builds/Balance/master-build96 --workers 2
python -B tools/balance/simulate.py forge --out ../Builds/Balance/master-candidate --workers 2
python -B tools/balance/simulate.py role-ai --reference a72adfa --out ../Builds/Balance/master-build96 --workers 2
python -B tools/balance/simulate.py role-ai --out ../Builds/Balance/master-candidate --workers 2
python -B tools/balance/simulate.py role-endurance --reference a72adfa --out ../Builds/Balance/master-build96 --workers 1
python -B tools/balance/simulate.py role-endurance --out ../Builds/Balance/master-candidate --workers 1
~~~

Raw CSV and JSON reports are in the corresponding balance output folders. The candidate Forge run was completed before the campaign-only coefficient changes.
