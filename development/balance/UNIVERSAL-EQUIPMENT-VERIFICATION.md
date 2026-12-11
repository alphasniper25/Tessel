# Universal equipment verification

The paired native campaign runs used exact Build 98 source `aaafe2c` and the expanded catalog at `a3e4c2f`. Each source ran 1,584 cases with seed 20261211. The matrix crossed 33 tank frames, four difficulties, six body capacities, and two roll policies. The ordinary policy used generated equipment. The specialized policy filled every slot at maximum roll strength and repeated a compatible preferred stat where available. It represents a defined set of strong duplicate builds. Each pilot used native purchasing and combat until the first boss clear, defeat, or 180 simulated seconds.

| Body | Slots | First-boss clears, all difficulties | First-boss clears, Impossible | Mean opening DPS change | Mean movement change |
|---|---:|---:|---:|---:|---:|
| Common | 6 | 92 → 92 | 8 → 8 | 0.00% | 0.00% |
| Uncommon | 7 | 96 → 96 | 9 → 8 | 0.00% | +0.78% |
| Rare | 8 | 91 → 95 | 7 → 9 | +1.11% | +1.02% |
| Epic | 10 | 99 → 97 | 9 → 9 | +5.23% | +3.59% |
| Legendary | 12 | 104 → 106 | 12 → 13 | +8.04% | +6.99% |
| Mythic | 13 | 106 → 107 | 13 → 14 | +9.56% | +7.38% |
| Common, specialized | 6 | 99 → 99 | 9 → 9 | 0.00% | 0.00% |
| Uncommon, specialized | 7 | 99 → 98 | 10 → 11 | 0.00% | +3.98% |
| Rare, specialized | 8 | 92 → 99 | 10 → 9 | +4.74% | +5.74% |
| Epic, specialized | 10 | 98 → 98 | 8 → 8 | +1.61% | 0.00% |
| Legendary, specialized | 12 | 96 → 96 | 9 → 9 | +0.71% | 0.00% |
| Mythic, specialized | 13 | 104 → 104 | 12 → 12 | +0.22% | 0.00% |

Each row covers 132 cases per source, with 33 on Impossible. Arrows run from Build 98 to the expanded catalog. The optimized Mythic cohort retained the same first-boss counts and fire rate. Ordinary Mythic equipment increased mean starting damage from 3.25 to 3.38, firing rate from 3.93 to 4.10, critical chance from 6.35% to 7.56%, and critical multiplier from 1.392× to 1.427×. Starting HP stayed at 16.44, resistance rose from 8.50% to 9.90%, and regeneration shortened from 879 to 808 ticks. The mean per-build drone speed modifier went from 4.29% to 8.02%. Native drone impact averaged 0.720 to 0.758 across the full group, including frames with zero drone damage.

Ordinary Mythic mean earned campaign coins rose from 547.58 to 607.04 over the observed runs, while mean first-shop wallet fell from 81.54 to 79.78. Specialized Mythic pilot income was 568.80 and 568.52. Runs can end at different times, so total income is an observed run result. Existing duplicate contributions, weapon rate caps, and other stat caps were retained. No enemy tuning coefficients changed. The results characterize opening balance and leave late Impossible and physical-phone performance for playtesting.

The Build 98 run took 219.05 seconds and the expanded run took 165.73 seconds. These were desktop JVM runs with shared test workloads, and their wall times are unsuitable for comparing engine speed.

~~~powershell
python -B tools/balance/simulate.py capacity-combat --reference aaafe2c --workers 2 --seed 20261211 --out ../Builds/Balance/visual-capacity-baseline
python -B tools/balance/simulate.py capacity-combat --workers 2 --seed 20261211 --out ../Builds/Balance/visual-capacity-candidate
~~~

Raw CSV and JSON reports are in the output directories ending `cfee7b541d97-capacity-combat` and `c51617f29a18-capacity-combat`.
