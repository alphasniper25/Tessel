# RAM-02 paired regeneration results

This compares Build 102 (e42b782) with the RAM-02 candidate (875d3a7). The same production Kotlin fixed-step harness ran 1,008 matched cases for each build. It covered all seven melee classes, four difficulties, nine equipment profiles, and four campaign segments. The starting ram damage matched exactly in all 1,008 cases.

The early, middle, and late fixtures run for up to 180 combat seconds, starting at stages 1, 18, and 33. Middle and late fixtures start with predefined ranks. Endurance runs start at stage 1 and run for up to 2,100 combat seconds. Each endurance difficulty has 63 cases. The synthetic pilot keeps the tested class, uses the native shop and ducks away from immediate threats at low hull. No ads or continuations are used.

## Recovery and survival

Mean effective HP/s comes directly from the live regeneration interval. Realized HP/s counts native timer completions per injured fight second. Counting the timer instead of net HP avoids masking healing during simultaneous damage. Incoming HP is observed hull lost after accounting for these pulses. Shop heals occur outside the measurement. Overkill is truncated, and poison on the final clear-to-shop tick can be masked by automatic stage repair.

| Phase | Difficulty | Effective HP/s | Realized injured HP/s | Survival (s) | Mean starting ram damage | Mean incoming HP | Shield downtime | First cleared boss (s) | First boss clears |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Early | Easy | 0.174 → 0.331 | 0.169 → 0.365 | 180.0 → 180.0 | 53.2 → 53.2 | 9.6 → 9.6 | 4.0% → 4.0% | 9.3 → 9.3 | 63 → 63 |
| Early | Normal | 0.179 → 0.333 | 0.156 → 0.381 | 180.0 → 180.0 | 53.8 → 53.8 | 10.2 → 10.2 | 4.0% → 4.0% | 9.3 → 9.3 | 63 → 63 |
| Early | Hard | 0.181 → 0.359 | 0.151 → 0.395 | 180.0 → 180.0 | 54.4 → 54.4 | 10.3 → 10.3 | 4.3% → 4.3% | 9.3 → 9.3 | 63 → 63 |
| Early | Impossible | 0.184 → 0.359 | 0.175 → 0.424 | 180.0 → 180.0 | 53.5 → 53.5 | 13.7 → 13.7 | 5.9% → 5.9% | 9.3 → 9.3 | 63 → 63 |
| Middle | Easy | 0.289 → 0.655 | 0.261 → 0.613 | 180.0 → 180.0 | 89.7 → 89.7 | 16.2 → 16.4 | 6.6% → 6.5% | 12.1 → 12.3 | 63 → 63 |
| Middle | Normal | 0.288 → 0.653 | 0.267 → 0.617 | 180.0 → 180.0 | 93.0 → 93.0 | 27.1 → 26.3 | 9.3% → 9.3% | 13.6 → 13.7 | 63 → 63 |
| Middle | Hard | 0.289 → 0.688 | 0.265 → 0.659 | 180.0 → 180.0 | 91.8 → 91.8 | 35.4 → 34.9 | 12.3% → 12.2% | 15.2 → 15.3 | 63 → 63 |
| Middle | Impossible | 0.291 → 0.552 | 0.268 → 0.528 | 27.5 → 32.7 | 92.9 → 92.9 | 27.8 → 33.6 | 67.6% → 68.7% | — → — | 0 → 0 |
| Late | Easy | 0.289 → 0.991 | 0.267 → 0.961 | 172.2 → 173.5 | 116.3 → 116.3 | 46.2 → 45.9 | 15.2% → 15.0% | 18.9 → 18.4 | 59 → 60 |
| Late | Normal | 0.289 → 0.985 | 0.273 → 0.971 | 116.8 → 165.3 | 116.2 → 116.2 | 58.4 → 84.6 | 23.8% → 24.2% | 22.4 → 25.6 | 20 → 52 |
| Late | Hard | 0.286 → 0.963 | 0.270 → 0.949 | 85.4 → 137.8 | 115.7 → 115.7 | 52.3 → 97.7 | 30.6% → 33.4% | 22.8 → 32.1 | 4 → 32 |
| Late | Impossible | 0.289 → 0.968 | 0.223 → 0.915 | 11.2 → 14.4 | 118.0 → 118.0 | 26.0 → 35.7 | 61.0% → 66.2% | — → — | 0 → 0 |
| Endurance | Easy | 0.270 → 0.896 | 0.262 → 0.959 | 1631.4 → 1698.7 | 52.6 → 52.6 | 247.6 → 373.8 | 7.7% → 9.5% | 9.3 → 9.3 | 63 → 63 |
| Endurance | Normal | 0.269 → 0.883 | 0.256 → 0.940 | 1544.7 → 1655.6 | 53.3 → 53.3 | 321.2 → 411.1 | 9.0% → 10.7% | 9.3 → 9.3 | 63 → 63 |
| Endurance | Hard | 0.273 → 0.883 | 0.260 → 0.972 | 1504.0 → 1659.7 | 54.2 → 54.2 | 364.4 → 547.9 | 10.9% → 13.6% | 9.4 → 9.4 | 63 → 63 |
| Endurance | Impossible | 0.218 → 0.529 | 0.232 → 0.639 | 436.3 → 540.9 | 53.8 → 53.8 | 128.8 → 222.8 | 17.8% → 22.4% | 9.3 → 9.4 | 63 → 63 |

## Equipment and campaign completion

| Starting equipment | Stage 1 starting HP/s | Stage 33 starting HP/s | Stage 33 realized injured HP/s | Easy wins / 7 | Normal wins / 7 | Hard wins / 7 | Impossible wins / 7 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Empty | 0.111 → 0.127 | 0.250 → 0.744 | 0.217 → 0.708 | 5 → 3 | 0 → 6 | 0 → 3 | 0 → 0 |
| Low | 0.112 → 0.129 | 0.254 → 0.771 | 0.217 → 0.737 | 4 → 7 | 0 → 2 | 0 → 4 | 0 → 0 |
| Mixed | 0.117 → 0.143 | 0.264 → 0.840 | 0.233 → 0.855 | 6 → 7 | 0 → 3 | 0 → 3 | 0 → 0 |
| Legendary | 0.131 → 0.184 | 0.294 → 1.031 | 0.274 → 1.021 | 4 → 3 | 0 → 4 | 0 → 4 | 0 → 0 |
| Mythic | 0.134 → 0.192 | 0.304 → 1.080 | 0.276 → 1.057 | 5 → 6 | 0 → 4 | 2 → 5 | 0 → 0 |
| Regen | 0.144 → 0.219 | 0.326 → 1.111 | 0.296 → 1.090 | 4 → 5 | 0 → 4 | 0 → 3 | 0 → 0 |
| Resistance | 0.128 → 0.174 | 0.284 → 0.967 | 0.254 → 0.972 | 5 → 6 | 1 → 4 | 2 → 7 | 0 → 0 |
| Ram Damage | 0.131 → 0.182 | 0.293 → 1.017 | 0.262 → 1.014 | 4 → 2 | 0 → 5 | 0 → 5 | 0 → 0 |
| Regen Resistance | 0.144 → 0.219 | 0.326 → 1.111 | 0.299 → 1.085 | 4 → 5 | 5 → 5 | 6 → 6 | 0 → 0 |

| Endurance total | Build 102 wins / 63 | RAM-02 wins / 63 | Mean final stage |
| --- | ---: | ---: | ---: |
| Easy | 41 | 44 | 44.68 → 44.05 |
| Normal | 6 | 37 | 44.52 → 44.40 |
| Hard | 10 | 40 | 45.14 → 48.54 |
| Impossible | 0 | 0 | 13.59 → 16.08 |

The healing ceiling is 1.11 HP/s from one pip per 54 simulation ticks. The existing hit grace remained in place. Continuous one-pip damage can still drain a fully optimized hull. Native tests exercise the ceiling, depleted shields, directional impact, shop forecasts, and checkpoint restore. Device playtesting is outside the headless benchmark.

## Reproduce

```powershell
python -B tools/balance/simulate.py ram-regeneration --reference e42b782 --seed 20261212
python -B tools/balance/simulate.py ram-regeneration --seed 20261212
```

Raw paired CSVs and per-build reports are under `Builds/Balance/ram-regeneration`.
