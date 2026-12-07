# TESSEL patch notes

## Alpha 18.39 · Build 87 boss playtest

All ten campaign encounters have a three-phase playtest card. Stage 20 introduces a connected seed-based maze with projectile-blocking walls, stage 35 shows its blink destination, and stage 45 now fields the Crown Battery. Lancer reflects shots during its opening rush, Apiary opens when its brood falls, and Rampart has breakable shield plates, targeted bombardments and guided missiles. Core guards shorten its hidden sequence. See the [living boss tracker](development/BOSS-PLAYTEST.md) for all ten fights, controls and phone checks. Build 87 uses game wire 39 and all co-op phones must update together.

## Alpha 18.38 · Build 86 playtest

- Developer Options → Boss practice offers encounters 1–10 at their actual campaign stages 5–50. Milestone shops stop at each prior boss reward and the last pre-fight shop. Every shop lets you build one stage at a time. Both use the campaign shop, growth and reward rules plus estimated pickup income. Practice ends when the selected encounter is won and never writes ranked rewards or saves.
- Overseer fields eight scouts. Overlord fields 16 heavy drones, Swarm fields 24 lighter drones with faster replacement, and Dreadnought fields 16 reinforced drones. Swarm Hatch temporarily doubles its wing. Mothership retains 24 bays of four. Friendly drones use smaller equilateral triangles.
- Tap Guard once to defend and again for Lead. Hold the aim stick to steer the bright lead triangle and its formation. Release the stick to regroup, or tap Guard, Attack or Focus to change orders.
- Ordinary enemies, elite enemies, summons and all boss forms have 50% more health on every campaign difficulty. Direct damage uses its existing curve and the five-HP cap on Impossible.
- Co-op peers must both run Build 86 (game wire 38). Existing campaign checkpoints remain readable.

### Build 86 playtest checks

The standalone suite passed 461 tests, including all ten encounters on all four difficulties in both preparation modes. A comparison against Build 85 checked 19,800 enemy and Core-form health values across stages 1–50 with one, three and eight players. All were 1.5 times their prior values. The test key and package verification are performed on the final APK.

A paired simulation ran 56 campaigns per build using the same seeds and policies. In the 48 solo trials, Build 85 completed 19 and Build 86 completed 18. In eight maxed three-player Impossible trials (seeds 77900–77907), Build 85 had six wins and two defeats. Build 86 had five wins, two defeats and one run still fighting at the one-hour cutoff. Physical phone testing is needed to judge steering comfort and boss pacing.

## Alpha 18.37 · Build 85 test candidate

- Impossible hits top out at 5 HP. The smaller-hull protection still applies. Impossible bosses gain 100% base health. Easy gains 15%, Normal 35% and Hard 65%.
- Stage-shop prices fall 50% at stage 1 and 75% by stage 42. Base movement rises from 225 to 250 units per second, with smaller movement upgrades. Campaigns pay more stage Gold and award tank XP faster.
- Attack, Focus and Guard can be placed separately in the HUD editor and changed during combat. Focus splits the fleet. Drones ignore Rampart while its shield is up. Drone cruising speed benefits from bullet speed and keeps pace with the pilot.
- Mothership is a Basic special at stage 35. Dreadnought follows Overlord. Playing a frame in a ranked campaign unlocks its research for free. The tank tree displays the current branch.
- All existing bosses have phase-specific openings. Lancer telegraphs charges, Lattice leaves a crossfire when it blinks, and Rampart shields itself while four floor marks count down to outward volleys. Pendulum projects a two-arc shove with open lanes on both sides. The Core's tracking beam telegraphs on Impossible and deals at most one HP per second. Later Impossible enemies lead moving targets, and mobile bosses can dodge shots. Rammer-family tanks phase through enemy bullets, leaving them in play for teammates. A charged ram shield halves contact damage. Late Impossible bosses also fire paired shots across the other pilots’ approach lanes.
- Co-op requires a separate Ready tap from everyone after all rewarded continues finish. Nearby teammate revives take 2–5 seconds, depending on difficulty and stage. Ranked stage entry spends the previous checkpoint. Use Save & Exit in the shop.
- Stage 45 unlocks a final specialization for each terminal hull. Broadside gains piercing and firing speed, Cyclone gains firing and movement speed, Longbow gains projectile speed and damage, Siege Engine fires heavier piercing shells, Fleet Admiral gains drone impact and cruising speed, and Juggernaut gains impact and movement speed. The choice stays with the current hull for that run.
- Premium support is gated on a configured Google Play monthly listing and a subscription verification service. A verified lease doubles earned campaign Gold and grants two Dusk liveries. The default test install has no paid subscription checkout.
- The workshop adds 230 Dusk color editions. New finishes share their source geometry, retain their colors in multiplayer, and use the same one-byte-per-slot network budget. Co-op requires wire 37 on every phone. Existing inventories and saves have readers for previous formats.

### Campaign testing

The full-campaign simulator ran 96 seeded sessions and 9,329,441 game ticks. Fresh pilots won 5/5 Easy, 3/5 Normal, 2/5 Hard and 0/5 Impossible runs. Maxed three-pilot crews won 11/12 tuning runs and 21/24 independent Impossible runs. The five-HP cap prevents the former large hits, but fully upgraded coordinated crews still clear the campaign frequently in this model. [Campaign outcomes and seeds](development/balance/campaign/build85-campaigns.csv)

## Alpha 18.36 · Build 84

- Tap the Gold or Gem wallet to open its matching shop tab. When Play has no prices, that tab explains how to earn currency and opens Rewards.
- Cosmetic cards show the finish name, price and discount. The purchase panel shows the amount missing. A completed purchase shows a receipt and opens the new finish in its Garage category.
- Shop checkout saves off the UI thread, rejects duplicate purchases and keeps the existing shelf usable after a backward clock adjustment. A new rotation invalidates old quotes.
- Settings displays the installed version. The disabled updater no longer requests permission to install packages. Public release builds require their own signing identity.

### Verification

The Android suite passed 616 tests, with five optional checks skipped. Store tests exercised 1,024 rotations, 16 competing taps on one purchase, a backward clock change, old quote rejection and reopening the saved wallet. Native graphics tests covered compact and wide landscape menus. The campaign simulator finished 68 runs and 5,195,582 game ticks across all four difficulties and teams of one, two, four and eight.

Both the playtest and optimized release variant launched on an Android 15 emulator, handled two batches of 1,000 randomized inputs each, and relaunched after force-stop with app data retained. The test recorded no app crash or ANR. Physical NFC play and real-money transactions were outside this emulator check. The distributed playtest APK matches the Build 81 package and certificate and verifies with Android APK signatures v2 and v3. [Build 84 validation](https://github.com/alphasniper25/Tessel/actions/runs/47386208907)

## Alpha 18.35 · Build 83 source update

- Caliber widens a barrel sleeve by up to 30%. Its muzzle stays at its authored distance, including fanned, cycling and converging weapons. The host, guest prediction, combat renderer and tank previews use the same mounts.
- Friendly shots have a compact bright core and one short trail. Muzzle flashes fade in five simulation ticks and rail pulses show the segment they travel on the host and joining phones. Caliber still grants the full collision radius.
- Impossible direct hits start at 75% of base damage, rounded down with a one-HP minimum. After stage 10 they gradually gain up to nine damage by stage 50. Each hit is capped at 22% of maximum hull, rounded down, with a minimum of one HP. Armored frames get their projectile reduction before this calculation. Burn and poison still tick for one HP.
- At the end of Impossible, ordinary enemies have roughly 16% more health and bosses have roughly 6% more than in Build 82. Mobile enemies can reconsider a dodge every three ticks and anticipate shots up to 0.56 seconds ahead.

### Three-player playtest

A maxed three-player bot crew played both builds on 36 matching Impossible seeds. The median stage reached rose from 23.5 to 48. One crew reached stage 50 in Build 82 and none won. In Build 83, 15 reached stage 50 and two won. Twelve seeds informed tuning. The other 24 tested the chosen settings and produced one win. The results describe these bots and starting loadouts. [Paired campaign results](development/balance/campaign/build83-three-player-impossible.csv)

The Android renderer draws three max-Caliber tanks firing 136 projectiles in a stage 16 test scene. The shots and flashes together change less than 8% of its pixels. A simulated host and guest check that locally fired shots and the other player's shots both retain their travel direction and segment length. All 613 executed Android regression tests passed, with five skipped. The balance, relay and native graphics checks also passed. Physical three-phone testing is still pending. [Stage 16 firing preview](docs/progression/build83-three-player-volley.png) · [Build 83 validation](https://github.com/alphasniper25/Tessel/actions/runs/47375149633)

## Alpha 18.34 · Build 82 source update

- [x] Remove permanent player-color circles in co-op. Shields, status effects and downed-player indicators still show when needed.
- [x] Show the selected starting tank with its equipped appearance, HP, per-shot damage, movement speed and firing rate in solo and co-op setup. Values use the campaign difficulty and the player's research.
- [x] Put **Saved co-op runs** and the hosted save count at the top of **Play together**. The host can save from pause or between stages and find the **Continue** action in that list.
- [x] Make developer **Buy all** complete the final research cycle after prestige 3 for the passive tree and all 33 tanks, including levels, specialist abilities and shop ownership.
- [x] Speed up permanent upgrades. On Normal, each cleared stage earns 3 Gold, each defeated boss earns 5 Gold, and victory adds 50 Gold before bonuses. A full Normal clear with ten bosses and no Fortune pays 250 Gold and 7 Gems solo, or 312 Gold and 12 Gems per co-op player. Each eligible stage earns tank XP faster, and victory awards 16 finishing tank XP solo or 20 in co-op. Partial runs also pay boss Gems at settlement, one per two bosses solo or one per boss in co-op.

### Verification

The Android regression suite passed 612 tests, with five optional checks skipped. A simulated host and guest each received 312 Gold, 12 Gems and 20 finishing tank XP after a Normal victory. Both balances survived reopening the local ledgers. The short-landscape solo test selected Rapid, read its live stats and launched the run. The compact lobby test covered host and guest previews, the saved-runs button and an eight-player roster. Balance validation, relay tests and native graphics checks also passed. Physical two-phone playtesting is still pending. [Build 82 validation](https://github.com/alphasniper25/Tessel/actions/runs/47362991099)

## Alpha 18.33 · Build 81

- Hulls, stripes, trim and fittings now rotate around the same chassis center. The turret tracks aim separately. The hangar, garage and shop use a single preview drawing path.
- Inventory thumbnails show a representative frame. Open a finish to see the shot leave the muzzle, travel and hit. The preview keeps the tank fixed through the cycle.
- Muzzle flashes are 30% shorter. Impacts start at a 13-unit drawing radius and expand to 23 units. The former drone-launch finish appears as a projectile trail, a short launch stroke for drone carriers, or a tint on the existing rail segment.
- Fittings dim with a stealth or invulnerability effect. Fleet drones inherit Workshop hull paint. Existing finish IDs and owned items carry forward.

### Verification

All 53 native Android graphics and menu checks passed. The cosmetic sweep renders each of the 230 Workshop finishes in wide, square and narrow cards. It exercises five chassis headings, shot direction, impact visibility, effect expiry and fittings during stealth. The Android regression suite passed 607 tests, with five optional profiling or extended simulation tests skipped. The lobby, balance schema and relay suites passed 24 additional tests. The device check is to equip a striped hull, segmented trim and a shot trail, strafe while aiming, then compare the garage and combat on the same handset.

## Build history

Each link opens the original report at its archived revision. Earlier behavior is described as it shipped.

| Build | Changes and original report |
| ---: | --- |
| 80 | [Faster opening, three prestiges, training and boss phases](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build80/PLAYTEST.md) |
| 79 | [Deferred evolutions, pause scaling and Impossible tuning](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build79/PLAYTEST.md) |
| 78 | [Impossible dodging, drone escorts and developer reset](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build78/PLAYTEST.md) |
| 77 | [Difficulty curve and run economy](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build77/PLAYTEST.md) |
| 76 | [Nearby pairing and smaller fleet updates](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build76/PLAYTEST.md) |
| 75 | [Manual ability activation and pre-match tank modes](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build75/PLAYTEST.md) |
| 74 | [96-drone fleet and tank abilities](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build74/PLAYTEST.md) |
| 73 | [Run passives and HUD layouts](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build73/PLAYTEST.md) |
| 72 | [Searchable public and private lobbies](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/lobbies/README.md) |
| 71 | [Stage 35 secret tanks and shared cosmetics](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build71/PLAYTEST.md) |
| 70 | [Run rank caps and rarity](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build70/PLAYTEST.md) |
| 69 | [Workshop shelves, paint and tank controls](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build69/PLAYTEST.md) |
| 68 | [Tank modes, abilities, co-op and rotating shop](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build68/PLAYTEST.md) |
| 67 | [Radial tank and passive trees](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build67/PLAYTEST.md) |
| 66 | [Basic evolution paths on fresh saves](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build66/PLAYTEST.md) |
| 65 | [Level and mastery inspector](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build65/PLAYTEST.md) |
| 64 | [Tank levels, discoveries and prestige](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build64/PLAYTEST.md) |
| 63 | [Tank XP and research layout](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build63/PLAYTEST.md) |
| 62 | [Extra Machine Gun upgrade choices](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build62/PLAYTEST.md) |
| 61 | [Continuous between-stage upgrade map](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build61/PLAYTEST.md) |
| 60 | [Permanent passive tree restored](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build60/PLAYTEST.md) |
| 59 | [Hangar, progression menus and battle HUD](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build59/PLAYTEST.md) |
| 58 | [Shop, recovery and account work](https://github.com/alphasniper25/Tessel/tree/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build58) |
| 57 | [Rewards, progression and garage](https://github.com/alphasniper25/Tessel/tree/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build57) |

## Earlier checkpoints

| Version | Original release note |
| --- | --- |
| Alpha 18.10 | [TESSEL Alpha.18.10 · Build 58](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.10.md) |
| Alpha 18.9 | [Alpha.18.9 · Build 57](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.9.md) |
| Alpha 18.8 | [1.1.0-alpha.18.8 · Organic account research](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.8.md) |
| Alpha 18.7 | [Alpha.18.7 / reserved Build 55 — per-tank tech tree](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.7.md) |
| Alpha 18.6 | [Alpha.18.6 / reserved Build 54 — Phase 1](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.6.md) |
| Alpha 18.5 | [Alpha.18.5 — Build 53](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.5.md) |
| Alpha 18.4 | [Alpha.18.4 / Build 52 — Self-signed HTTPS](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.4.md) |
| Alpha 18.3 | [Alpha.18.3 / Build 51](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.3.md) |
| Alpha 18.2 | [Alpha.18.2 — Build 50 reserved / source only](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.2.md) |
| Alpha 18.1 | [Alpha.18.1 / Build 49 — H11 + S13 source candidate](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18.1.md) |
| Alpha 18-phase-zero | [Alpha.18 phase zero — Build 48 test candidate](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.18-phase-zero.md) |
| Alpha 17.3 | [TESSEL Alpha.17.3 / Build 47](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.17.3.md) |
| Alpha 17.2 | [TESSEL Alpha.17.2 — Build 46](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.17.2.md) |
| Alpha 17.1 | [TESSEL Alpha.17.1 — Build 45](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.17.1.md) |
| Alpha 17 | [TESSEL Alpha.17 / Build 44](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.17.md) |
| Alpha 16.3 | [Alpha.16.3 / build 43 candidate — tank-aware card balance](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.16.3.md) |
| Alpha 16.2 | [Alpha.16.2 — original card shop rollback](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.16.2.md) |
| Alpha 16 | [TESSEL alpha.16 — full-screen discovery and portrait Arsenal](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.16.md) |
| Alpha 15 | [TESSEL alpha.15 — economy and engine audit, profile, garage](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.15.md) |
| Alpha 14 | [TESSEL alpha.14 — presentation, defensive drones, missions](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.14.md) |
| Alpha 13 | [TESSEL alpha.13 — constellation skill map (source-only candidate)](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.13.md) |
| Alpha 12 | [TESSEL alpha.12 — polish, progression and codex](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.12.md) |
| Alpha 11 | [Alpha.11 candidate (versionCode 32)](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.11.md) |
| Alpha 10 | [Alpha.10 — Physical drone combat (source candidate)](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.10.md) |
| Alpha 9 | [TESSEL alpha.9 — Arsenal beta candidate](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.9.md) |
| Alpha 8 | [TESSEL alpha.8 — branch refinement, Prism Railgun, synthetic cohort](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.8.md) |
| Alpha 7 | [TESSEL 1.1.0-alpha.7 — evolution & ascension (source candidate)](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.7.md) |
| Alpha 6 | [TESSEL 1.1.0-alpha.6](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.6.md) |
| Alpha 5 | [TESSEL 1.1.0-alpha.5 — compact landscape UI](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.5.md) |
| Alpha 4 | [TESSEL 1.1.0-alpha.4 — UI and Garage](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.4.md) |
| Alpha 3 | [TESSEL 1.1.0-alpha.3 — reusable content and network efficiency](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.3.md) |
| Alpha 2 | [TESSEL V1.1.0-alpha.2 (source only)](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.2.md) |
| Alpha 1 | [TESSEL 1.1.0-alpha.1 — source-only development checkpoint](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.1.md) |

Historical screenshots, release checklists, CSVs and service bundles are available in the [original development tree](https://github.com/alphasniper25/Tessel/tree/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development). The reusable campaign probes and comparison data live in [development/balance/campaign](development/balance/campaign).
