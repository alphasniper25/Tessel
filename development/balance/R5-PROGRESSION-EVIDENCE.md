# R5 progression study

The initial paired study compiled production commit `0742bd1` with the R5 headless harness. The configuration checksum begins `2286df6fab5f`. It used seed `20261212`, 132 native sessions per variant and 1,000 fast trajectories per variant. Each of the 33 target classes appears on each difficulty in the native sample. Every native pilot starts as Basic. Actual class and target class are recorded separately. Native sessions stop at victory, defeat or 2,100 simulated seconds.

The fast cases use real shop, purchase and promotion code and generate zero combat ticks. The shared income file came from the initial 132 native baseline sessions. On average, 43 of 49 shop budgets per trajectory were resampled from that file by difficulty and stage. Other shop budgets used the rehearsal estimate.

## Initial fast screen

| Variant | Stage 6–40 visits with an eligible action | Visits with an affordable offer | Mean purchases | Mean promotions | Batch wall seconds | Complete trajectories/s with report exports |
|---|---:|---:|---:|---:|---:|---:|
| Baseline | 20,533 / 35,000 | 20,533 / 35,000 | 102.62 | 0 | 8.80 | 101.58 |
| Promotion | 35,000 / 35,000 | 35,000 / 35,000 | 98.58 | 141.04 | 18.31 | 51.66 |
| Affinity | 27,238 / 35,000 | 27,238 / 35,000 | 127.78 | 0 | 37.67 | 25.84 |
| Combined | 35,000 / 35,000 | 35,000 / 35,000 | 123.33 | 116.84 | 40.70 | 23.63 |

All four variants had zero early caps through stage 20 in the 1,000 modeled trajectories. Promotion and Combined tied the screen across the three progression criteria. Combined consumed 170.36 worker CPU seconds. Its largest worker measured 152.2 MiB in summed JVM heap-pool peaks. The AMD Ryzen 5 4600H machine ran four parallel workers. Initial compilation took 83.84 seconds. At the observed Combined rate, one million fast cases would take about 11.8 hours before accounting for larger exports. The measured batch size was 1,000.

## Initial native outcomes

| Variant | Wins | Defeats | Timeouts | Reached stage 20 | Eligible visits, stages 6–40 | Engine ticks | Batch wall seconds |
|---|---:|---:|---:|---:|---:|---:|---:|
| Baseline | 15 | 79 | 38 | 88 / 132 | 1,570 / 2,667 | 9,352,157 | 50.73 |
| Promotion | 16 | 83 | 33 | 72 / 132 | 2,383 / 2,383 | 8,655,144 | 47.45 |
| Affinity | 19 | 78 | 35 | 86 / 132 | 2,130 / 2,667 | 9,227,350 | 36.41 |
| Combined | 19 | 81 | 32 | 66 / 132 | 2,321 / 2,321 | 8,452,993 | 33.09 |

Every eligible visit in this sample had at least one affordable offer. Among runs reaching stage 20, the first-pass trace observed zero caps by that stage. Ordinary pilots accounted for 9, 9, 9 and 7 such runs respectively. Combined had six baseline-winning seeds become losses or timeouts and ten new winning seeds. Its 95% Wilson win interval was 9.4–21.4% versus 7.0–17.9% baseline. These intervals describe the pilot sample.

Promotion and Combined spent means of 5,108 and 5,568 across all shop actions. They made 58.2 and 69.0 new purchases plus 66.2 and 51.8 promotions per case. Among stage-20 shop visitors, promotion averaged 9,278 coins after the shop and Combined averaged 10,318. Both averaged three affordable offers on entry. The first-pass pilot valued a promotion at the full destination-rarity strength. Its spending mix and survival results are sensitive to that preference, and the original CSV groups promotion, rank, heal and reroll spending into one total. These runs give no evidence that players were blocked by promotion affordability. A price change requires a separate controlled candidate.

The original pilot's seed `20261213` holdout had 18 wins, 77 defeats, 37 timeouts and 82 stage-20 arrivals in Baseline. Combined had 20 wins, 88 defeats, 24 timeouts and 66 stage-20 arrivals. Sixteen short two-seat engine samples each completed their 180-second tick budget and recorded 172,800 total ticks.

## Reproduce the study

Use the [simulation guide](../SIMULATION_GUIDE.md) for seed, variant, income-profile and comparison switches. Run `progression-validate` before using its `income-profile.csv` in `progression-optimize`. Original local CSV, JSON and Markdown exports are under `Builds/Balance/R5-Matched`. Kotlin and Python reports use per-visit denominators and separate modeled trajectories, ended campaigns and timeouts. The alternate-seed stage-six fixture ran 132 cases with the combined rules. The numeric 50/98 tester state in the report was unavailable, so the fixture creates the stage-six empty-shelf shape and sets the observed 263 coins.

Current results apply to synthetic pilots. Mastery is seeded for selected cohorts. Native pilots model local play using the selected simulation policy. Actual device timing, player judgment, network conditions and longitudinal achievement unlocks require separate evidence.
