# TESSEL Alpha 18.32 · Build 80

## Campaign and progression

A fresh Balanced tank moves at 225 arena units per second, up from 195. Speed upgrades still scale from the base. On Easy, stages 1–3 have 18-second patrols, down from 25 seconds. The first spawn can enter at 0.6 seconds and Easy gets more enemies per second. Cleanup, shopping and boss fights add variable time.

Tank XP accrues at one point per 135 active ticks on the base frame, up from one per 180. Participation and per-stage caps still apply. The player-level XP thresholds are 20% lower. Both general and individual tank prestige now end at three. The third general prestige reaches the previous endgame critical-training cap. Existing saves with four retain the earned prestige and its benefits.

The Logbook preview anchors the hull in its frame and drops idle strafe input from ranged demonstrations. Melee demonstrations still pursue a target. Field Repair shows “Hull full” until it can heal. Downed and stunned tanks display the matching ability state. Clearing career statistics keeps player XP and level through reloads. The Workshop calls its permanent currency Gold. Coins buy upgrades during a run.

The developer menu can switch between the main profile and a separate persistent playtest profile. Each has its own ledger, settings, solo slots and hosted campaigns. The playtest profile starts with a fresh economy. Its purchases cannot initiate real-money checkout. Switching back restores the main profile.

## Training boss

At the welcome prompt or Settings → How to Play, choose Annihilator, Mothership or Prism Railgun and start a solo or nearby boss tutorial. Each borrowed frame has a preset build and an active ability. Nearby uses ordinary host and guest connections. The host chooses the game type, each seat picks its tank, and everyone readies up. The encounter ends when the boss and its remaining enemies are defeated. The tutorial does not earn permanent rewards or occupy a campaign save slot. The original guided movement, shooting and dodging lesson remains available.

## Bosses and cleanup

All nine boss types have three attack phases. Burst damage can reach the next health threshold immediately. Each phase has a 2.5-second minimum combat window and a telegraphed attack. Travel during the Gyre's setup and the Core's transformation do not consume those windows. The boss HUD takes its phase number from the host. Lancer charges, Pendulum orbits and the Core's escort fight remain distinct. The Lattice blinks in its second and third phases, checks bounds and avoids occupied landing points.

Bounce and orbit steering bring regular enemies inside the arena. After eight seconds of cleanup, the last three enemies pursue the player and stop dodging. They retain their health, drops and defeat credit.

## Measured results

The same 96 Easy seeds ran on Builds 79 and 80. Each used a fresh solo account and one of three input skill settings. Times are medians from simulation start. Shopping decisions used zero simulation time.

| Easy opening | Build 79 | Build 80 |
| --- | ---: | ---: |
| First enemy kill | 6.6 s | 5.7 s |
| First shop | 32.6 s | 26.8 s |
| First boss on screen | 137.2 s | 119.5 s |
| Cleared first boss | 96 / 96 | 96 / 96 |
| First-shop purchases across all runs | 180 | 181 |

All 18 previously stalled Impossible seeds ended in defeat. All 64 additional maxed-team Impossible runs also ended in defeat, with a median stage of 20.5 and a maximum of 43. The new seeds used 1, 2, 4 and 8 seats. A test deliberately placed a living Wisp and a Drifter far outside the arena, proved each returned alive, and advanced to the shop after the kill. The cleanup pursuit also resolved an on-map Wisp stalemate found during development.

Raw results are in opening-results.csv and impossible-results.csv. OpeningCheck.kt runs with development/HeadlessMonth.kt against either build. The Impossible samples use development/build77/CampaignCheck.kt with expert inputs. These tests measure pacing and outcomes. Human enjoyment, touchscreen feel and real-phone NFC/Bluetooth performance still require a device playtest.

## Android verification

The suite exercises the native first-run picker, the solo loan and reset, two connected game views over the frozen Build 54 relay, selection per seat, isolated profiles, XP retention, preview framing, old prestige reads, replicated boss phase, and all nine bosses under eight-seat burst damage. Matching Build 80 clients are required. No server deployment is needed.

Final Android results were 607 passed, five opt-in tests skipped, zero failures. Seven lobby tests and four balance tooling tests passed. The full balance probes, including edited-configuration checks, passed. The signed APK has package com.kreatonik.tessel.debug, version code 80, and the same verified certificate as Build 79. Its SHA-256 is 6feaa75a111de2a73048828d7ea25dd03148a4feb74950e42f82cbddab41329b.
