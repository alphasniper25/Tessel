# One-slot campaign progression and boss verification

The baseline is the source of Experimental Build 100, `1ea82bc`. The progression probe uses native rehearsal to advance between shops without simulating combat. It uses the estimated stage-clear economy and the actual shop, quote, purchase, perk, and stat paths. Every comparison uses seed `20261211`, all 33 frames, four difficulties, and six matched profiles per frame and difficulty for 792 cases per primary variant. The set covers unequipped, Common, mixed, Legendary, Mythic, and optimized Forge loadouts. Buyer policies cover critical, defensive, economy and frame-specific gun, ram and drone purchases. The test holds its frame fixed through progression and applies the same policy in every version. Stage 50 measures the build entering the final encounter.

## Progression

| Stage | Occupied ranks in Build 100 | One-slot checkout alone | Tuned candidate | Open ranks in Build 100 | Open ranks in candidate | DPS in Build 100 | Candidate DPS |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 5 | 52.01 | 29.99 | 29.99 | 78.86 | 100.88 | 42.29 | 26.96 |
| 10 | 101.81 | 59.99 | 58.83 | 29.06 | 72.04 | 151.26 | 61.35 |
| 20 | 127.65 | 114.35 | 86.31 | 3.22 | 44.56 | 435.55 | 205.32 |
| 30 | 127.65 | 127.44 | 97.44 | 3.22 | 33.43 | 466.47 | 270.77 |
| 40 | 127.65 | 127.44 | 112.76 | 3.22 | 18.11 | 496.61 | 394.66 |
| 50 | 127.65 | 127.44 | 127.00 | 3.22 | 3.87 | 580.43 | 563.19 |

At stage 20, 734 of 792 Build 100 cases already occupied at least 90% of their slots. The tuned candidate had zero such cases through stage 40 and 712 at stage 50. Health averaged 37.29, 48.40 and 51.79 at stages 20, 40 and 50 (Build 100 41.48, 49.86 and 51.86). The mean number of affordable cards at stage 5 stayed at 3.00. At stage 20 and 40, the candidate had 0.01 and 0.60 mean affordable cards per shop before shopping, where Build 100 had none after the branches filled. The ceiling remains the same. In the solo tree, repeatable slots open gradually through stage 46, and the inspector shows the stage of the next locked slot. Existing ranks, stored strength and earlier locked quotes carry forward.

On 396 matched unequipped, Common, and mixed profiles, a lower card/reroll-cost variant changed stage-40 purchases from 106.45 to 106.45 at displayed precision. Its stage-20 DPS was 133.93 against 133.62 for the paced control. A separate stronger-rarity probe raised that cohort's stage-20 DPS to 140.15. The final candidate takes a separate, compatibility-safe approach. New solo repeatable ranks use the 110/135/170/215/250% curve from master JSON. Previously applied power and ordinal-backed special cards retain their previous values. The candidate kept the existing price and rarity-odds tables.

## Simulated campaign completions

The native combat endurance suite ran 264 matched 35-minute-capped pilots per build across all 33 frames, four difficulties, three driving styles, different equipped strengths and both shopping policies. Performance is sensitive to synthetic driving and purchase choices. New builds kept developing power later. Easy and Normal completions were lower, and no Impossible pilot finished. Impossible's deepest observed run moved from stage 33 to stage 19. Physical-phone play should check opening pressure and late Impossible progression.

| Difficulty | Runs per build | Wins old → new | Mean last stage old → new | First boss clears old → new | Median first-boss seconds old → new |
| --- | ---: | ---: | ---: | ---: | ---: |
| Easy | 66 | 11 → 6 | 22.91 → 21.06 | 55 → 57 | 11.00 → 11.17 |
| Normal | 66 | 3 → 2 | 19.32 → 14.00 | 46 → 44 | 13.00 → 12.38 |
| Hard | 66 | 3 → 3 | 13.45 → 11.45 | 38 → 38 | 17.79 → 21.39 |
| Impossible | 66 | 0 → 0 | 4.11 → 3.59 | 18 → 17 | 9.13 → 9.00 |

The medians in this table include only successful first boss clears in each cohort. They do not measure runs that ended before the boss or controlled boss HP in isolation.

## Boss HP isolation

The boss-only rehearsal paired 240 trials per version with all 33 frames, four difficulties, stages 5–50, and up to 13 equipped slots. The solo boss hull adjustment ranged from about 2% to 12.5% by identity, stage and difficulty. Clear counts went from 149 to 147. Among the 139 pairs that cleared both versions, median encounter elapsed increased from 20.23 to 21.08 seconds. The median paired delta was zero seconds, and Impossible's median paired delta was +0.37 seconds. Each rehearsal had a 45-second cap and the measured encounter includes the boss's entry. Boss attacks, phases, movement, geometry, encounter mechanics and co-op HP retain the existing rules.

Evidence directories under `Builds/Balance` are `progression-100-baseline`, `progression-101-one-slot`, `progression-101-paced`, `progression-101-alternatives`, `progression-101-tuned`, `r2-boss-hp-base` and `r2-boss-hp-proposed`. Use `tools/balance/simulate.py progression --seed 20261211` and `role-endurance --samples 264 --seed 20261211`. Add `--reference 1ea82bc` for the Build 100 comparison. The shorter alternative builds use `--config` with a copy of the authoritative master JSON. No APK compilation is needed for these runs.
