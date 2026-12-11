# RAM-01 paired combat

Build 101 (`5aaa063`) and the mounted-ram candidate were run with identical seeds using the production fixed-step simulation. Each build ran 252 cases covering seven melee classes, Twin and Overseer, four difficulties, and empty, mixed, and optimized equipment. Late-skill cases begin at stage 28 with preset skill ranks. The endurance cohort starts at stage 1 with optimized equipment. All 56 Twin and Overseer controls matched across stage, hull lost, kills, victory, simulation ticks, damage dealt, and boss time.

The pilot aims at the nearest threat and advances in melee. These synthetic runs measure that policy. The basic and late cases stop at 360 seconds, and endurance cases stop at 2,100 seconds.

| Difficulty | Cohort | Melee cases | Mean final stage | Mean survival (s) | Mean effective DPS | Mean hull lost | Boss clears | Victories |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Easy | Start | 21 | 9.48 → 12.95 | 279.6 → 360.0 | 2.49 → 4.00 | 154.4 → 19.6 | 21 → 21 | 0 → 0 |
| Easy | Late skills | 21 | 28.05 → 37.52 | 40.0 → 348.1 | 40.36 → 82.73 | 36.4 → 65.8 | 0 → 20 | 0 → 0 |
| Easy | Endurance | 7 | 16.86 → 50.00 | 610.9 → 1552.0 | 10.74 → 79.18 | 446.6 → 187.4 | 7 → 7 | 0 → 7 |
| Normal | Start | 21 | 7.48 → 12.19 | 232.7 → 360.0 | 3.03 → 6.12 | 133.8 → 19.1 | 16 → 21 | 0 → 0 |
| Normal | Late skills | 21 | 28.00 → 30.76 | 35.2 → 119.8 | 69.02 → 117.39 | 35.2 → 56.7 | 0 → 12 | 0 → 0 |
| Normal | Endurance | 7 | 9.43 → 44.29 | 321.6 → 1503.3 | 4.83 → 103.84 | 211.6 → 203.6 | 5 → 7 | 0 → 1 |
| Hard | Start | 21 | 3.57 → 12.10 | 109.8 → 360.0 | 1.75 → 8.28 | 63.4 → 23.9 | 4 → 21 | 0 → 0 |
| Hard | Late skills | 21 | 28.00 → 30.14 | 33.5 → 104.8 | 85.52 → 147.67 | 31.9 → 54.6 | 0 → 8 | 0 → 0 |
| Hard | Endurance | 7 | 4.14 → 48.57 | 127.0 → 1509.5 | 2.03 → 188.80 | 75.3 → 287.4 | 2 → 7 | 0 → 0 |
| Impossible | Start | 21 | 1.00 → 11.67 | 24.8 → 353.3 | 4.50 → 60.01 | 21.4 → 55.6 | 0 → 21 | 0 → 0 |
| Impossible | Late skills | 21 | 28.00 → 28.00 | 10.7 → 10.8 | 311.76 → 427.24 | 25.9 → 25.9 | 0 → 0 | 0 → 0 |
| Impossible | Endurance | 7 | 1.00 → 17.71 | 25.7 → 605.6 | 4.27 → 257.62 | 23.3 → 233.9 | 0 → 7 | 0 → 0 |

## Shield and knockback

In the starting melee cohort, the percentage of ticks with the shield ready changed from 62.9% to 96.5% on Easy, 62.2% to 96.4% on Normal, 60.0% to 95.6% on Hard, and 43.1% to 89.3% on Impossible. Mean damage dealt while the shield was depleted changed from 37.9 to 295.6, 25.9 to 409.2, 16.8 to 624.9, and 34.6 to 4,457.0, respectively. The shield recharge and damage reduction formulas are unchanged. The native contact regression separately checks the cap and cooldown on weapon knockback, since the battle CSV records peak kick velocity from all active sources on damage ticks.

The first cleared boss in the starting cohort averaged approximately 9.0–9.1 seconds where the baseline cleared a boss, and 9.3 seconds in the aimed build. Over all seven melee classes, late Impossible still ended at stage 28, after 10.8 seconds on average in the aimed build.

## Reproduce

```powershell
python -B tools/balance/simulate.py ram-combat --reference 5aaa063 --workers 2
python -B tools/balance/simulate.py ram-combat --workers 2
```

Raw comparison CSV and per-build reports are under Builds/Balance/prebeta-ram.
