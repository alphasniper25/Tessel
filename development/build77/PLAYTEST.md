# TESSEL Alpha 18.29 · Build 77
## Campaign and economy

The [single tuning file](../../app/src/main/assets/balance/data.json) drives Android, the host and the offline combat model. Schema version 2 removes unused copies of the cosmetic rotation and reward settings. The generator validates the asset before producing the Kotlin bindings. The signed APK packages the same asset byte for byte.

| Change | Where to tune it |
| --- | --- |
| Enemy density, speed, armor, shot rate and starting hull per difficulty | `global.difficulties` |
| Clear repairs, late boss health, Impossible damage, large-party health and revive times | `global.campaign` |
| Enemy and boss stats, spawn groups, threat distances and boss patterns | `enemies`, `global.spawning`, `global.spawnCurve` |
| Frame and fleet stats, replacement rate and guard timing | `tanks` |
| Ability timings, unlocks, research prices, fitted modes and specialist effects | `abilities` |
| Card and temporary passive rank prices | `shop` |
| Stage clear coins, pickups and permanent rewards | `economy` |
| Account XP, tank XP, daily rewards and catalog pricing | `playtest`, `organic`, `permanent` |

Easy restores six hull after a cleared stage. Normal restores four and Hard restores three. In the previous build two new enemies and the first ordinary damage increase all arrived at stage 16. Sentinel now arrives at 16, Ember at 19 and the ordinary damage increase at 23. On Impossible, successful hits grow to a minimum of 58% of maximum hull, rounded down, by stage 28. Blocking, invulnerability windows, Second Wind and evasion still work. At full pressure, reviving a teammate takes 7.5 seconds. Teams above four scale enemy and boss hull without adding entities. The boss can still be defeated through normal combat.

Previously card prices grew linearly with stage, clear payouts compounded and temporary tree ranks cost the same everywhere. The first six price increases retain the original card curve. After stage 7, card and passive quotes compound 6.9% per stage. Late pickup denominations grow 4.8% per stage and the portion above the wave allowance tapers. Account Gold uses its own difficulty multipliers. Existing card locks preserve the original quoted price through a save.

## Actual game simulation

The same policies, seeds and production `World.step`, shop, passive purchases, revive logic and ability activations ran in both builds. A run starts at stage 1. No forced wins, forced evolutions, infinite match coins, invincibility, stage skips or rewarded continues. Each cell below contains 48 runs, spanning solo and co-op, four ordinary character choices and three input policies. The max-account Impossible group also includes four-player runs.

| Difficulty | Fresh, Build 76 → 77 | Partial, Build 76 → 77 | Maxed, Build 76 → 77 |
| --- | ---: | ---: | ---: |
| Easy | 36 → 41 | 36 → 41 | 46 → 45 |
| Normal | 17 → 19 | 19 → 26 | 45 → 45 |
| Hard | 9 → 19 | 7 → 19 | 41 → 42 |
| Impossible | 0 → 0 | 0 → 0 | 38 → 0 |

Partial uses the starting nodes plus combat routes in Firepower, Hull and Mobility, one layer in each of Damage, Repair and Movement, and early frame research bought through Ledger checkout. Maxed uses Buy All, all general prestiges and max tank research. Its match wallet and temporary ranks start empty. The expert input policy won 12 of its 16 partial-account Hard runs. The intermediate policy won 6/16 and the novice policy won 1/16.

Build 77 also faced 192 expert runs on maxed accounts with 48 runs per team size (1, 2, 4 and 8). The first 96 included a previously winning eight-player seed. The second 96 used seeds withheld during tuning. Neither set produced a clear. Across all **240 maxed Impossible runs**, there were **205 defeats and 35 timeouts**. All timeouts count as unfinished even if the player was still alive after 216,000 ticks (one simulated hour). These are deterministic bot results. Phone performance, human win rates and best possible play require player data.

## Coins and late upgrades

“Fully upgraded” means all applicable card ranks for the current frame, every starting or purchased skill node, and all open main and side run-passive ranks. Measurements are taken after shopping. Runs that failed earlier are excluded from that shop's denominator.

| Max-account result | Build 76 | Build 77 |
| --- | ---: | ---: |
| Fully bought before the last ten stages, after shop 39 | 12 / 171 | 0 / 139 |
| Fully bought before the final boss, after shop 49 | 89 / 170 | 0 / 133 |
| Median cards bought in shops 40–49, Normal winners | 1 | 10 |
| Median spare run coins at victory, max-account Normal | 8,699 | 2,769 |

The [economy sweep](EconomySweep.kt) used **6,422,528 price and reward cases per build** over all 49 shops, four difficulties, four party sizes, four levels of wealth and 2,048 raw pickup counts. It checked nonnegative, monotonic payouts, first-card affordability and buying power against actual price functions. Every one of the 131,072 stage-one cases could pay for a base damage card. Actual offers also depend on rarity. Of the 559 Build 77 runs that reached their first shop, 558 bought a card.

In a Normal solo stage-49 example with 100 base-value pickups and 40 kills, Build 76 paid 2,416 pickup coins and 1,251 clear coins. A rank-6 damage card cost 75 before discounts. Build 77 paid 1,120 plus 1,067 and the same rank cost 498. The number of economy cases counts stage calculations. The separate campaign comparison and stress tests above cover 1,344 actual runs.

## Reproduction

Run from the repository root with Kotlin CLI 2.2.10 and JDK 21. For the Build 76 comparison use its core from commit `625e945b7025e64f4d8c2f4a11f3088a1ee2d00e`, compiled with this build's two simulation drivers and shared bot policy. Sorted results are in [campaign-results.csv](campaign-results.csv).

```sh
python3 -B tools/balance/generate.py --check
kotlinc app/src/main/kotlin/dev/david/tessel/core development/HeadlessMonth.kt development/build77/*.kt -include-runtime -d /tmp/tessel77.jar
java -cp /tmp/tessel77.jar dev.david.tessel.core.sim.EconomySweepKt
java -Xmx1500m -cp /tmp/tessel77.jar dev.david.tessel.core.sim.CampaignCheckKt 48 4
java -Xmx1500m -cp /tmp/tessel77.jar dev.david.tessel.core.sim.CampaignCheckKt 96 4 endgame 77900
java -Xmx1500m -cp /tmp/tessel77.jar dev.david.tessel.core.sim.CampaignCheckKt 96 4 endgame 881000
```

Android regression ran 588 tests successfully with five optional screenshot tests skipped in the regular lane. Dedicated CI runs native previews. The standalone audit exercises 17 altered fields against production callers. The encoded compatibility fixtures for the ledger, checkpoint and game wire match Build 76. The original signed package is `com.kreatonik.tessel.debug` version 77. APK SHA-256 is `e6ae07408565a097ac3a2e384ede027bb651b159361b70dcccff25e258858e9f`.

Scripted encounter sequences, collision geometry, protocol limits, development overrides and some enemy steering and effect constants are still implemented in Kotlin. The table above identifies the controls to edit for campaign balancing.
