# Garage Master balance report

The selected master puts 49% of standard-crate rolls into Common and 15% into Rare. Uncommon, Epic, Legendary and Mythic stay at 27%, 6%, 2% and 1%. The body unlock schedule is 6, 7, 8, 10, 12 and 13 slots. An empty Body slot gives six slots. No other combat or price values changed during balancing.

## Experiment

Each native run used seed `20261210` and four parallel workers. The original six-slot control, a Garage run with the original odds, and a Garage run with the selected odds used matching builds and encounter seeds. Each run completed 110,000 equipment cases, including 100,833 nonempty randomized builds, 10,032 combat samples across all 132 tank and difficulty pairs, 240 boss rehearsals, 16 timed campaigns, 2,000 pickup tests, and 20,000 economy fixtures. The economy run rolled 110,000 purchased crate rewards and completed 20,000 two-item fusions. Each fixture checked favorite, equipped and duplicate-input rejection as well as insufficient-funds rejection.

The Monte Carlo sweep reused 200,000 random rolls across 12 configurations and retained two candidates under the mean-grade guardrail of 0.88. The shortlist raised the modeled Rare-or-better rate from 22.98% to 24.02% with Legendary and Mythic odds held fixed. The native candidate reproduced the direction and magnitude through the actual crate generator. Native reports use the master checksum and CSV from the same execution.

| Metric | Six-slot control | Garage, original odds | Garage, selected odds |
|---|---:|---:|---:|
| Rare-or-better crate rewards | 23.158% | 23.158% | 24.143% |
| Mean damage dealt per wave sample | 155.74 | 155.96 | 156.28 |
| Alive at the end of the wave sample | 9,759 | 9,760 | 9,760 |
| Native boss clears | 175 | 175 | 175 |
| Largest sampled direct damage modifier | 18% | 18% | 18% |
| Largest sampled starting-health modifier | 27% | 36% | 36% |
| Largest sampled recovery modifier | 9% | 18% | 18% |
| Successful pickup fixtures | 1,305 | 1,305 | 1,305 |

Extra modules moved the health and recovery extremes without shifting the measured damage tail. The three Garage and control conditions gave 2,508, 2,507 and 2,497 surviving cases in Easy, Normal and Hard, respectively. Impossible survival was 2,247 in the six-slot control and 2,248 in both Garage runs, out of 2,508 cases each. Each boss stage was exercised across all four difficulties. No synthetic pilot completed all 50 stages in the timed 16-run sample. The deepest observed stage was 27. The campaign sample tests progression paths and provides limited evidence about long-run win rates.

## Runtime and evidence

On the Windows workstation the selected standalone Kotlin compile took 64.80 s. Its simulation phases took 46.58 s, including 5.38 s for the equipment cases and 26.48 s for wave combat. Replaying all 47 completed shards took 3.19 s, including CSV and report generation. The original six-slot control used 57.38 s of compiler preparation and 51.88 s of simulation. These timings describe JVM processing on this PC.

| Evidence | Path beneath `Builds/Balance` |
|---|---|
| Six-slot control, CSV and per-boss counts | `base-20261210-2e86e4d6f5bc-full` |
| Garage with the original rarity odds | `garage-20261210-2e86e4d6f5bc-full` |
| Selected master, paired comparison, cold and cached reports | `garage-20261210-3a3fe7820244-full` |
| Monte Carlo sweep and exact candidate configuration | `optimization-20261210-1024a8722c34` |

The combat and economy calculations run the production Kotlin core. The pilot and time caps are fixtures. Boss preparations estimate earlier earnings using the game's rehearsal planner. A phone is still needed for frame-time, accessibility, installation and live-session checks.
