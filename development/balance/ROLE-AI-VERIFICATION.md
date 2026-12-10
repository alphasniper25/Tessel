# Enemy roles and Impossible campaign verification

The paired pilots exposed a movement-specific pacing problem. Before the role change, a zero-upgrade circular pilot survived 172.3 seconds on Impossible, compared with 68.2 seconds stationary, 44.4 seconds aggressive and 125.6 seconds with the evasive pilot. Exact Build 90 results for those same drivers were 157.9, 57.3, 42.3 and 107.2 seconds. Equipment and old wave behavior made several avoidance patterns more forgiving than they were in Build 90.

The proposed tuning combines role-specific steering, staggered observable-motion prediction, local ally and projectile grids, and role-weighted spawn composition. Bosses retain their authored encounter rules. In solo Arsenal Impossible, projectile damage and firing rate are 96% and 98% of their previous values. The native clear payout uses 113% of its previous guaranteed base and 118% of its previous per-kill contribution. The performance bonus ceiling rises 8% and card quotes use 94% of their previous values before rounding. Global enemy hull and damage factors retain the same values. Other campaign difficulties keep their existing player and reward coefficients.

## Paired opening benchmarks

The headless runner compiled exact Build 90 (`50d98397688dccc403baebb1c4d5c1705593610e`), Forge checkpoint (`889471b`), and the combined role and balance source. Each source ran 1,584 production Kotlin cases at 60 Hz with seed 20261210. All 33 starting frames and four difficulties were crossed with stationary, random, circular, directional, aggressive and evasive movement. Empty, Common, mixed, Legendary, full-capacity Mythic and optimized Forge loadouts rotate evenly across each difficulty. Build 90 uses the paired inputs without equipment. Each scenario repeats with purchases and with zero purchases or free perk picks. Difficulty and equipment remain paired across sources.

The simulation stops at death, victory or 240 seconds. It starts with the selected frame available. The table shows mean observed survival time, followed by first-boss clears out of 198 in each cell.

| Difficulty and policy | Build 90 | Forge checkpoint | Role AI |
|---|---:|---:|---:|
| Easy, zero upgrades | 215.75 s / 152 | 218.70 s / 157 | 218.58 s / 153 |
| Easy, purchasing | 226.65 s / 163 | 228.21 s / 165 | 227.13 s / 163 |
| Normal, zero upgrades | 202.64 s / 128 | 207.72 s / 134 | 208.32 s / 134 |
| Normal, purchasing | 220.26 s / 152 | 221.55 s / 156 | 223.51 s / 159 |
| Hard, zero upgrades | 187.94 s / 109 | 193.60 s / 117 | 194.76 s / 119 |
| Hard, purchasing | 205.13 s / 134 | 212.30 s / 145 | 211.59 s / 144 |
| Impossible, zero upgrades | 89.76 s / 28 | 103.47 s / 36 | 95.36 s / 29 |
| Impossible, purchasing | 114.01 s / 52 | 135.25 s / 70 | 122.88 s / 56 |

In the proposed Impossible cohort, purchasing added 27.52 seconds of observed survival and raised first-boss clears from 29 to 56. Buying pilots cleared 5 of 33 with empty gear, 6 with Common, 7 with mixed, 10 with Legendary, 12 with Mythic and 16 with optimized Forge equipment. These figures describe opening viability. The evasive, optimized purchasing subgroup cleared 3 of 6.

Impossible pilots reaching the first shop had 101.67 coins in Build 90, 116.59 at the Forge checkpoint and 127.70 in the proposal. Across reached shops, the mean number of affordable listed cards remained 3.00 of 3. Proposed pilots bought 7.22 upgrades per purchasing run, versus 8.27 at Forge. Mean observed HP loss was 14.13 with zero upgrades and 20.31 with purchasing, versus 14.56 and 20.47 at Forge. HP loss here is the sum of step-to-step HP drops. Among successful first-boss fights, mean time from entry to defeat was 10.91 seconds with zero upgrades and 13.58 seconds with purchasing, versus 12.81 and 14.42 at Forge. The two policies produced different sets of surviving pilots.

## Enemy behavior and cost

With at least three non-boss enemies within 450 units, three or more occupied octants occurred on 60.2% of Impossible zero-upgrade samples, up from 57.3% at Forge. The mean share in the largest octant fell from 62.1% to 59.5%. Among purchasing pilots, the occupied-octant rate rose from 60.8% to 63.4%. The comparable projectile-event hit proxy fell from 4.46% to 4.07% for zero-upgrade runs and rose from 3.24% to 3.37% with purchases. That proxy uses hostile spawn and ranged-hit event tags and can include a ranged hazard. The proposed native hit counter separately recorded 695 accepted projectile hits from 19,346 hostile shots in Impossible, or 3.59%.

| Difficulty | Tactical decisions | Checked projectiles | Dodge attempts / confirmed dodges | Interception plans / contacts | Instrumented AI time per step |
|---|---:|---:|---:|---:|---:|
| Easy | 425,059 | 0 | 0 / 0 | 0 / 0 | 0.26 µs |
| Normal | 624,426 | 38,073 | 1,168 / 479 | 186,228 / 900 | 0.51 µs |
| Hard | 928,345 | 167,225 | 6,312 / 3,124 | 286,293 / 1,013 | 0.44 µs |
| Impossible | 1,657,207 | 602,251 | 17,000 / 10,427 | 536,756 / 1,709 | 0.93 µs |

A confirmed dodge requires the tracked projectile to still be observable after the maneuver, without a recorded hit on that enemy. Interception plans include repeated updates for the same approach, so plans and confirmed contacts have different denominators. Historical sources use event and geometry observations because these direct counters were added with the role system.

Using one sampled native World.step per eight ticks, the mean of per-run p95 timings was 21.58 µs for Build 90, 22.66 µs for Forge, and 26.26 µs for the proposal. These were desktop JVM timings with diagnostics enabled and shared worker load. Sustained Android frame time remains to be measured on device.

## Longer campaigns

A 48-case cohort per source covered the four difficulties, six loadout tiers and the circular, aggressive and evasive drivers. It ran until death, victory or 2,100 seconds. Build 90 recorded an Easy and a Normal victory. The Forge and proposed sources recorded one Easy victory each. In the proposal, pilots reached stage 50 on Easy and Normal, 42 on Hard, and 8 on Impossible. All three sources had zero Impossible wins in their 12 samples, with max stage 8. Mean Impossible survival was 97.8 seconds in Build 90, 126.0 at Forge and 94.1 in the proposal. Full-campaign Impossible viability for skilled players remains to be established through playtesting.

## Reproduce

```powershell
python -B tools/balance/simulate.py role-ai --reference 50d98397688dccc403baebb1c4d5c1705593610e --out ../Builds/Balance/role-build90 --workers 2
python -B tools/balance/simulate.py role-ai --reference 889471b --out ../Builds/Balance/role-forge --workers 2
python -B tools/balance/simulate.py role-ai --out ../Builds/Balance/role-proposed --workers 2
python -B tools/balance/simulate.py role-endurance --out ../Builds/Balance/role-proposed --workers 1
```

Measured raw results are under `Builds/Balance`, in the run directories ending `b58b6dcd83f6-role-ai`, `b33ceea1ca70-role-ai` and `c9392aae1d6a-role-ai`. Supplemental `role-endurance.csv` files sit directly under `role-build90`, `role-forge` and `role-proposed`. The combined benchmark source used `83ad0f3`; its role engine and economy matched the integrated source at the role validation checkpoint.
