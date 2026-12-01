# TESSEL alpha.18.19 · Build 67

## Trees

From Home, open Progression and tap the central circle or the Core control. A fresh account pays 2 Gems for all six starting passives. Older accounts keep every purchased node and pay only for missing starters, rounded up to whole Gems. Connected permanent passives can then be purchased with Gold from the first stage. Completing or skipping the tutorial leads to the same account shop.

The tank tree shows each nonsecret child once its parent is owned. Secret hulls require discovery. Bullet, cannon, precision, drone and melee frames use their own four stat lanes. Personal mastery and fitting ranks now reach 69 in the third tier. Historical frame bonuses and the individual mastery ranks contribute separately. Level 10 remains the requirement to prestige. Holding a stat, ability or level purchase repeats the current quote at an accelerating rate. Lifting the finger, scrolling away, running out of funds or reaching a limit ends the purchase gesture.

## Shop and finishes

Colors, Bodywork, Attachments and Effects each have a shelf with selectable thumbnails, an enlarged tank preview and a single checkout. The six colors change at 00:00, 04:00, 08:00, 12:00, 16:00 and 20:00 UTC. Purchased stock disappears immediately and can be equipped from Garage. The separate rewarded Gold offer remains available.

Side pods, a front plow and twin fins mount against the hull. Ember afterburn, ion afterburn and tread marks use a bounded pool of world-space stamps that persist after stopping and fade over 36 simulation ticks. The reduced-effects setting suppresses the wake. Shop previews and gameplay share the same mounting and stamp geometry. Muzzle bursts use the shot position and direction.

## Run prices

Card prices now grow linearly with both purchased rank and cleared stage. Difficulty applies a separate factor, from 0.88 on Easy to 1.24 on Impossible. Locked offers retain their quote across stages and checkpoints. The increasing surcharge for the number of purchased run passives is also linear.

The same Normal-difficulty, rank-26 Uncommon Reserve Drive quote used by the build's balance regression costs 811 Coins in stage 45. Build 66 charged 64,058 Coins. A fresh stage-46 quote is 823 Coins. A locked stage-45 quote stays at 811 after saving and loading.

## Verification

The Android regression suite exercises a fresh account tapping the passive core, purchasing the six starters and buying an adjacent passive, accelerating press-and-hold and release, all four lanes on 33 frames, 69-rank save and wire round trips, expired color offers, Garage equipping and fading trail samples. The standalone balance probe checks stage prices, locked offers, account storage and edited balance bindings.

The relay, endpoint and certificate pin retain their existing configuration. The frozen alpha.18.6 server tree is 35a52c62c5f0e286441f59f40205856e9185f7b2. The Android lobby uses Build 67's gameplay rules to keep players on matching balances. Install this build on both phones for co-op. Physical two-phone play and rewarded ads were player-confirmed on Build 66.

The full local Android run registered 542 tests. 537 passed and five opt-in profiling or simulation benchmarks were skipped. The frozen TLS relay hosted the two-client rewarded-continue tests. Thirteen standalone relay tests and the independent balance, storage, golden-quote and configuration-mutation checks passed.

The signed debug package is com.kreatonik.tessel.debug, version code 67, version name 1.1.0-alpha.18.19. Android apksigner verified the permanent test identity (SHA-256 9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19). The delivered APK passed 16 KiB zip alignment validation and has SHA-256 e1e790cb458b94dbc99a9fbcd29fb316bd9ef3df589b1bddc76f5a274b7c551e.

All 40 native screenshot checks passed. The shop preview and purchase control were inspected in the 640 dp and 914 dp landscape layouts.
