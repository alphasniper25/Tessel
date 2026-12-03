# TESSEL Alpha 18.31 · Build 79

## Evolution

Staying Basic at stage 5 saves the first evolution. At stage 15, choosing Rammer immediately opens Smasher and Fortress. At stage 25 Smasher can choose Spike or Blitz, and Fortress can choose Landmine or Guardian. A player who skips both early milestones can take three consecutive choices at stage 25. Staying Basic through stage 25 preserves the stage-35 secret choices.

The authoritative shop derives remaining choices from the frame and earned stage tier. A saved stage-15 Rammer from Build 78 can resume its outstanding choice. An older run that has already left the affected shop can recover at the next eligible boss shop. Stay Basic still dismisses the specific milestone. Each co-op seat submits the displayed reward ID, so a delayed repeat tap cannot select a different item occupying the same slot. Ready waits for the seat to finish. Both phones need Build 79.

## Pause button

Two upright bars scale with the button's short dimension. A bent button positions them on the center of the curved stroke at all eight rotations. The editor and live HUD draw the same icon. A native Android rendering test measured the two separate bars, their centers and heights at 85% and 180% for circle, rectangle, pill and all rotated bent shapes, then verified the pause action.

## Impossible campaign

This update changes enemy pressure on Impossible. The enemy firing-rate multiplier rises from 1.83 to 2.24, projectile speed from 1.42 to 1.61 and movement from 1.26 to 1.38. The late-game pressure ramp reaches its maximum at stage 24, four stages earlier. Large-team scaling starts with the fourth seat. Enemies predict incoming shots and moving targets earlier. Upgrade prices, player stats and the Easy, Normal and Hard tuning tables carry over from Build 78.

The same expert-input rules and maxed accounts played 48 matched seeds at each of 1, 2, 4 and 8 seats per build. Another 64 final-build runs used separate seeds. A timeout means the run was still in progress at the simulation limit.

| Sample | Wins / defeats / timeouts | Median stage reached | Reached stage 50 |
| --- | ---: | ---: | ---: |
| Build 78, 192 matched | 0 / 161 / 31 | 24 | 14 |
| Build 79, 192 matched | 0 / 179 / 13 | 18 | 4 |
| Build 79, 64 additional | 0 / 59 / 5 | 18 | 0 |

Median simulated time per matched run changed from 16.8 to 11.5 minutes. An earlier Build 79 candidate won with a four-seat Mothership team on seed 881130. The final build on that seed recorded **timeout at stage 11**. The late-stage enemy dodge fixture avoided 53 of 96 shots at stage 25, 90 at stage 40 and 96 at stage 50. Build 78 avoided 37, 88 and 96 respectively. These fixtures measure bot behavior. Physical phone play and two-device latency were not measured.

## Reproduction and Android validation

Compile the production core with `development/HeadlessMonth.kt` and `development/build77/CampaignCheck.kt`. Run `CampaignCheckKt` with `48 3 endgame 881000`, `144 4 endgame 881048` and `64 3 endgame 789000`. The output is stored alongside this report. For the individual projectile trials, compile and run `development/build78/Encounters.kt` against each build.

The Android regression suite covered the solo chain, a checkpoint between tiers, secret unlocks, co-op reconnects, replicated guest offers, stale taps, readiness and actual pause-icon pixels. The verified Android package is `com.kreatonik.tessel.debug`, version code 79. Its signing certificate matches Build 78. APK SHA-256 is `ac3517ab1a300b35d832c68b0a6f9ae81f137a207b53946bc85cdcd7f789202b`.
