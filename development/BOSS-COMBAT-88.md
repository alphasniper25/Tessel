# Boss combat rework — source candidate, reserved Build 88

Baseline: Build 87, c18b0f8c295489e6c3961751379e7028dc588726. Owner feedback: bosses are slow, unintelligent, HP too low on Easy and excessive on Impossible. No APK, no signing, no release, no server deployment.

## Hull policy
Easy .3335 -> .58; Normal .756 unchanged; Hard 1.188 -> .98; Impossible 12.8 -> 1.2.
Final-stage additive hull ramp: Easy .08 -> .14; Normal .37 unchanged; Hard .55 -> .42; Impossible 11.1 -> .55.
Impossible large-team extra per-seat bonus .72 -> .12. Existing common campaign/stage/team scaling remains.
Boss-only shot speed multiplier capped at 1.75; damage rules, normal waves, player weapons and rewards unchanged.
Artillery shield share .035 -> .02 per layer; Hive final brood 14 -> 8 and escort HP capped; six-second maximum guard shield window; Core shield .1 -> .05, echo share .3 -> .18.

## Mechanical changes
- Hexarch: faster flank/reposition including wall escape, predictive aim, bracketed follow-ups, clear punish windows.
- Lancer: short readable aim lock, wall-stopped charge, phase-one reflection preserved only while charging (windup vulnerable), later impact pulses and side bursts, repositions out of corners.
- Apiary: active flanking, finite capped guards, bounded shield and predictive volleys; no indefinite immunity.
- Maze Runner: repeated warned relocations and legal movement through live panels, rather than one teleport and camping.
- Rampart: predictive mortar mark, relocating artillery, finite lighter plates, guided missiles in later phases.
- Pendulum Twins: independent staggered telegraphs, opposite starting sides, alternating safe-lane recovery pulses; each twin can be eliminated, no extra shots from a dead twin.
- Slipstream: readable vulnerable landing tell; bounded later-phase sidesteps, no mirror immunity.
- Controller: moving gaps, tactical panel-aware movement and angled shots.
- Crown Battery: same shooter core, simultaneous front/rear spreads with sweeping follow-ups.
- Core: quicker first-form pursuit, higher-difficulty grid warnings select occupied parity and lock it, beam anticipates movement; three spread-out capped-hull guards and difficulty-dependent extras. Keep perk theft, beam, guard objective and relay echoes but reduce echo/shield hull.

Difficulty controls timing via BossCombatTempo: warning 56/48/38/32 ticks; recovery 58/46/36/28 ticks. Timings are initial tuning, not measured player win rates. Existing three-phase HP gates preserved.

## Verification
- JSON and checked-in generated balance checksum must agree.
- Historical campaign fingerprint compares with the four old hull factors restored in the probe, while printing the actual new fingerprint; all unchanged fields and other digest sections remain strict.
- BossCombat88Test covers bounded health ratios, monotonic timing, movement/shot production, repeated maze relocation and vulnerable teleport warning.
- Existing Android unit tests, snapshot compatibility, balance checks and frozen-relay validation should run via the source-only workflow. No APK job.
- Playtest all ten bosses on all four difficulties, especially melee/drone access, co-op wall synchronization and the late Core. Headless checks do not prove phone combat feel. No claim of passing tests until actual results are recorded.

## Owner-authorized Build 88 packaging follow-up
Owner has now explicitly requested the test APK; retain the ten described encounters, versionCode 88, debug package. Prior source run 48122507139: balance, screenshots and frozen relay passed; Android 643 tests, three failures, five skipped. Fix Maze Runner's target selection to prefer a useful clear firing lane, correct the opening test to observe actual hostile-spawn events even when shots disappear in the same tick, and update stale expected late-hull anchors. No new damage or boss gimmick changes. Assemble debug only after all four validation jobs pass. Apply and verify the existing pinned permanent signer outside the public workflow; do not deliver the temporary-key artifact. No release publish or server deployment.
