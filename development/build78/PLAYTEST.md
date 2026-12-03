# TESSEL Alpha 18.30 · Build 78

## Changes

- Impossible campaign enemies that can move survey nearby player shots. Late-stage enemies see farther, react sooner, sidestep more strongly and lead aimed fire farther. Boss patterns, dash commitments, practice, duels and lower difficulties retain their movement rules. The host resolves these decisions using the existing snapshots.
- Drones lead targets using their measured motion. Guard and Mothership can send two different escorts to intercept predicted hull hits. Assault can spare one drone while the rest keep attacking. Manual Focus stays under player control. The fleet still has 24 groups of four drones.
- From the home screen, open Settings → Developer Options → Test wallet → Reset progression. Confirm, then start a new run. This resets player XP, tank discoveries, tank XP, earned abilities, mastery, prestige and both progression trees. It preserves shop purchases and equipped finishes, actual wallet balances, reward receipts, career history and existing saved runs. Disable both infinite wallet switches to earn XP in a normal fresh run.
- Edit `enemies.impossibleAi` and `tanks.droneControl` in the packaged `balance/data.json` to tune these behaviors. Both players need Build 78 for co-op. The relay and packet layouts are unchanged.

## Paired simulation

Each executable used the same deterministic encounter driver against the Build 77 or Build 78 production Kotlin simulation. All counts below are controlled fixtures.

| Scenario | Build 77 | Build 78 |
| --- | ---: | ---: |
| Incoming shots dodged per 96 at Impossible stages 1 / 10 / 25 / 40 / 50 | 0 / 0 / 0 / 0 / 0 | 0 / 11 / 37 / 88 / 96 |
| Incoming shots dodged per 96 at the same five Normal stages | 0 at each | 0 at each |
| Mothership shots blocked across 96 two-lane attacks | 58 / 192 | 192 / 192 |
| Crossing-target trials with drone contact | 96 / 96 | 96 / 96 |
| Median ticks to contact | 33 | 32 |

The dodge fixture varies shot speed, lane offset and enemy ID. The escort fixture sends pairs of projectiles on orthogonal paths from rotated angles. All 48 seeded max-account Impossible campaigns, across 1, 2, 4 and 8 seats, ended without a clear. Forty ended in defeat and eight reached the simulation time limit. One or more bots reached stage 50. Time limits are censored observations and do not count as defeats.

A separate desktop JVM load fixture measured just enemy decisions across 3,000 ticks after warmup, with 8 player slots, 400 enemies and 512 projectiles at stage 50. Median / p95 milliseconds were 0.006 / 0.031 on Build 77 and 0.144 / 0.222 on Build 78. Device frame time and two-phone NFC latency require a hardware playtest.

## Reproduction

Compile the production core with `development/build78/Encounters.kt` or `HostCost.kt`, then run its main function. To repeat the campaign sample, compile the core with `development/HeadlessMonth.kt` and `development/build77/CampaignCheck.kt`, then run `CampaignCheckKt 48 4 endgame 881000`. The Android regression suite includes new cases for save migration and reset, developer confirmation, drone leading and selective evasion.
