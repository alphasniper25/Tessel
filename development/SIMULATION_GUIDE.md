# TESSEL headless balance checks

Use Python 3 and JDK 17+. The launcher reads the master balance JSON, checks it against the project schema, generates matching bindings and verifies their checksum against the JVM. It compiles the production Kotlin core with a local Kotlin CLI or the Kotlin compiler already cached by Gradle. No Android tasks run. The default output is `../Builds/Balance`.

| Check | Command from the repository root |
|---|---|
| Quick | `python -B tools/balance/simulate.py quick` |
| Equipment and modifier stacking | `python -B tools/balance/simulate.py equipment` |
| All tank and difficulty pairs | `python -B tools/balance/simulate.py combat` |
| Forge goals, repair costs and salvage | `python -B tools/balance/simulate.py forge --seed 20261210` |
| Released Forge baseline | `python -B tools/balance/simulate.py forge --reference a72adfa --seed 20261210` |
| Forge specialist builds and actual card rarity | `python -B tools/balance/simulate.py forge-combat --seed 20261210` |
| All six body capacities with ordinary and duplicate-specialized builds | `python -B tools/balance/simulate.py capacity-combat --seed 20261211` |
| Matching Build 98 capacity baseline | `python -B tools/balance/simulate.py capacity-combat --reference aaafe2c --seed 20261211` |
| Rammer recovery, nine equipment profiles and four campaign segments | `python -B tools/balance/simulate.py ram-regeneration --seed 20261212` |
| Matching Build 102 recovery baseline | `python -B tools/balance/simulate.py ram-regeneration --reference e42b782 --seed 20261212` |
| Every boss | `python -B tools/balance/simulate.py boss` |
| Pickups, crates and fusion | `python -B tools/balance/simulate.py economy` |
| Selective full campaigns | `python -B tools/balance/simulate.py campaign` |
| Automated rarity sweep | `python -B tools/balance/simulate.py optimize` |
| Complete baseline | `python -B tools/balance/simulate.py full --mode base` |
| Native candidate and comparison | `python -B tools/balance/simulate.py full --config <candidate.json> --against <baseline-report.json>` |
| Complete release validation | `./tools/tessel.ps1 Validate -Screenshots -Python <accounts-venv-python>` |

Use the same `--seed` for comparisons. `--workers` controls independent JVM processes. The launcher writes stable CSV rows, a JSON report, and Markdown. It resumes completed chunks when repeated with the same configuration, code, seed and sample range. Compile and failed-shard logs stay beside the cache and chunks. The driver alters the master only when the coordinator applies a validated candidate and runs `python -B tools/balance/generate.py`.

Baseline mode builds with the original six slots. Garage mode uses the shared native capacity resolver. Equipment generation, mod rolls, training, mastery, evolutions, damage, penetration, AI, pickup movement, crate rewards, wallet debits and fusion quotes reuse native Kotlin. The account economy probes apply the native prices, rolls, fusion guards and wallet debits to disposable accounts. Android persistence and transaction atomicity are covered by the focused store regressions.

The optimizer screens changes to rarity weights using matched Monte Carlo rolls and holds Legendary and Mythic odds fixed. Candidate data under the output directory is temporary. Compare it in the JVM before promoting it. Each wave is a timed combat sample. Boss rehearsals use native pre-fight preparation with estimated skipped-stage earnings, and campaign pilots are synthetic. Survival at the time limit differs from completion. Device frame timing and player behavior require separate playtests.

## R5 progression studies

```powershell
python -B tools/balance/simulate.py progression-regression --variant combined --seed 20261212
python -B tools/balance/simulate.py progression-validate --variant baseline --seed 20261212 --samples 132
python -B tools/balance/simulate.py progression-fast --variant combined --seed 20261212 --samples 1000 --income-profile <native-output>/income-profile.csv
python -B tools/balance/simulate.py progression-optimize --seed 20261212 --samples 132
```

The fast run samples all class and difficulty pairs and uses the real production shop, including purchases, rerolls and promotions. It visits shops using the native boss rehearsal and runs zero combat ticks. Supply measured per-stage earnings from a native engine run to bootstrap shop budgets by difficulty and stage. Stages without income observations use the rehearsal estimate. Native full runs start in Basic, try to evolve toward the recorded target class and run actual combat from stage one. A target class differs from a reached class. `--cohort empty` combines zero gear and zero upgrade buying as a negative control. `--cohort team` uses two local engine seats in native runs. This measures neither relay nor Nearby.

The default cohort stratifies reaction and spending policies, plus zero gear, all six body rarities and optimized Mythic gear. Current affinity builds search stable legal item identities for stacked Regeneration affinity. High-tier cases seed the existing production mastery profile. The trace reports actual technique activations. The pilots approximate player decisions, including independent ram aim and movement when the shield is depleted.

`--variant baseline|promotion|affinity|combined` controls the production switches. Reuse the same seed and income profile for matched comparisons with `--against`. A historical `--reference 507d6f3` uses that commit's balance and production code with the current pilot. The optimizer returns non-dominated variants for offer availability, affordability and early cap rates. It neither tunes nor modifies the master JSON. Use a separate seed for a holdout and run screened finalists through `progression-validate`.

The output includes per-case CSV, per-shop CSV, engine income samples, JSON and Markdown. Shop denominators are conditioned on reaching the shop. Engine outcomes separate victory, defeat and timeout. Rehearsal cases are labeled modeled. CLI seconds cap native simulation time. The study wall budget includes compiler preparation, and completed shards can resume. JVM heap pool peaks are a memory-pressure indicator and do not measure total process RSS. Multi-million-case runs need a measured time and storage budget. The focused regression also stages a representative Easy Rammer shop at stage six with 263 coins and an empty shelf. It verifies that the production rules still report useful future progression. Its state is synthetic.

## Synthetic beta harness

Run with JDK 17+ and Kotlin CLI from the repository root. No Android APK is needed; production `World.step` runs at 60 ticks/second. No invincibility, developer stats, forced wins, or skipped stages in the campaign harness. The separate smoke test uses fixtures to exercise otherwise rare states.

```sh
kotlinc $(find app/src/main/kotlin/dev/david/tessel/core -name '*.kt') development/HeadlessMonth.kt development/EvolutionHazardsSmoke.kt -include-runtime -d sim.jar
java -cp sim.jar dev.david.tessel.core.sim.EvolutionHazardsSmokeKt
java -Xmx2g -cp sim.jar dev.david.tessel.core.sim.HeadlessMonthKt 1000 1 4 sim-day1 2100
java -Xmx2g -cp sim.jar dev.david.tessel.core.sim.HeadlessMonthKt 12 30 4 sim-month-pilot 2100 83 7
# Full requested 1,000-profile 30-day model (30,000 engine sessions; computationally expensive):
java -Xmx2g -cp sim.jar dev.david.tessel.core.sim.HeadlessMonthKt 1000 30 4 sim-full-month 2100
```

Arguments: profile count, simulated days, worker threads, output directory, maximum in-game combat seconds per run, optional profile-ID stride and offset. A fresh output directory avoids mixing versions. The harness writes one CSV per profile plus `sessions.csv`. Each focal profile has a deterministic seed, skill, branch preference, passive, difficulty and solo/team mix; mission totals persist across its days. Co-op is two local seats in the same engine, not real NFC, Wi-Fi, or latency testing. Time caps are recorded separately from defeats. Bot behavior is a proxy only: the experiment cannot measure subjective player enjoyment or real player retention. Use actual playtesting for both.

## Alpha.8 matched 30-day deployment experiment
`HeadlessCohort.kt` runs ten motivations × five preferred branches (50 archetypes), 20 profiles per archetype for a full 1,000-player deployment. Labels are 500 female / 500 male, independent of skill, preferences and behavior. Skill improvement, session attendance, time-budgeted exits, solo/team decisions, adaptive difficulty and purchases are deterministic synthetic assumptions, not human observations. The same profile IDs and seed schedule are used across independently initialized alpha.7 and alpha.8 deployments. Prior session results can change later difficulty; comparisons are cohort-level, not a pure fixed-difficulty randomized trial. Partner seats are simulated separately within a focal player's run; they are not counted as additional profiles. Account mission totals persist within each version for 30 modeled days. No model simulates real satisfaction, retention or live-device/network performance.

```sh
kotlinc $(find app/src/main/kotlin/dev/david/tessel/core -name '*.kt') development/HeadlessCohort.kt -include-runtime -d cohort.jar
java -Xmx1g -cp cohort.jar dev.david.tessel.core.sim.HeadlessCohortKt 50 30 4 cohort-alpha8-0 2100 1 0 4
```
Last argument limits sessions/day (1–4). Full cohort, with this deterministic attendance schedule, plans 60,077 sessions per version, 120,154 for two independent deployments. The cloud workflow on `sim/alpha8` uses 20 shards of 50 profiles per version and stores real CSVs. Only count actual completed output rows, not scheduled rows. `summarize_cohort.py` merges shard summaries and reports incomplete profiles, duplicates and per-archetype metrics. Further deployments should use actual balance revisions rather than inflate the session count. Physical beta tests remain required.
