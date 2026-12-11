# Pre-beta verification and purge manifest

## Baseline and rollback

Work started at `5aaa063` on `feature/arsenal-mvp`. Build 100 was the active Experimental updater release at source `1ea82bc`, 19,316,738 bytes, with SHA-256 `82f685caaf1aa63e5a86f121d8762433e66b77436fa30122dfb9f4119bdb7b13`. The same-package local Build 101 from `a211434` is 19,382,274 bytes. Build 101 passed 801 Android regression tests, 77 native screenshot tests and 36 Python tests. The next candidate is version code 102 so either installed build has a forward update path. Source and updater rollback tags are `tessel-prebeta-source-rollback` and `tessel-prebeta-build100-rollback`.

## Reset boundary

- The marker and new gameplay files live under `files/prebeta-1`. Its live and developer settings use new preference names. Fresh installs enter immediately. Legacy gameplay files or preferences cause a blocking Reset and continue / Exit notice.
- The migration writes a clean purchase ledger, if needed, then records accepted consent, removes only named legacy gameplay files and preferences, and commits the completed epoch. An accepted but incomplete reset resumes before any game service starts. A declined reset does not touch the previous gameplay files. Legacy backups restored later cannot enter the new namespace.
- The reset clears old Arsenal and test inventories, validation overrides, presets, local currencies, skills, tank ownership/ranks, profile/gameplay history, hosted runs, solo checkpoints, and legacy cosmetic selections. The updater settings, encrypted Accounts session, server identities and multiplayer peer ID are outside the reset. The original verified billing wallet and lifetime receipt counters are retained. The old combined balance lacks paid-versus-earned spend attribution, so carryover is limited to the lesser of the current balance and verified lifetime credits in each currency to protect potentially unspent purchases.
- Android backup rules exclude named pre-beta files and preferences while leaving the new epoch eligible for normal backup. A binary rollback cannot restore removed gameplay. The manual Android app-storage clear fallback also erases this device's local data. An authenticated player can recover online identity by signing in again.

## Obsolete features

| Area | Finding | Action and compatibility evidence |
| --- | --- | --- |
| Legacy Garage, Shop and Rewards | Production always supplied an ArsenalStore. The legacy callers were conditional on its absence. | Removed the fallback navigation and moved the legacy panels into native test fixtures. Preserved shared artwork, paid entitlement restoration, current R4 screens and historical decoder fixtures. |
| Fusion | Production had no caller for Fusion or its transaction after Forge replaced it. | Removed the transaction, quote, calculation and obsolete tester UI. Retained the active crate, wallet, inventory, preset and Forge tests. |
| Proposed rankings fixture | The old v0.2 preview parser had no remaining runtime reader after Hermes v1. | Removed it and its private preview tests. Actual Arena fixture coverage and unverified payout gates remain. |
| Legacy paint and techniques | Old checkpoints and retained board rendering still carry historical IDs. | Kept compatibility readers. Equipped paint wins in the native renderer. Resuming an eligible solo checkpoint applies an explicit, currently unlocked Training choice without reimporting other profile changes. |
| Legacy Reserve, Tank Mode IDs, checkpoint and account data | Still read by historical serialized formats and older recovery tests. | Preserved ID tables and compatibility paths. No renumbering of the class registry. |
| Dependencies and platform resources | Current network, Billing, OAuth, updater and ads diagnostics have active code or recovery roles. | Preserved dependencies and kept all gameplay content in the APK. Measure code/resource composition on an equivalent built candidate. |

## Acceptance evidence

| Work item | Evidence |
| --- | --- |
| DEV-01 | Developer Options opens production-RNG crates in 32-reward commits, up to 1,000 per request, in the separate playtest profile. The matching infinite test wallet is required. The summary counts actual rewards and stops after the current batch on cancellation. Regression verifies the generated items match the production pool and odds, invalid requests are rejected and balances stay intact. |
| ABILITY-01 / CLASS-01 | Training, class previews and battle controls share the ability symbol renderer. Native selection and input-layout tests exercise the accessible labels. Visible class wording changed while stored IDs and all 33 class branches were preserved. |
| TREE-01 | Native class previews use the active preset's equipment and palettes with each class's own geometry. All 33 nodes remain accessible. |
| GARAGE-01 / GARAGE-02 | Body appears at the top left. All six body capacities were captured at 740 × 320 dp and 1,024 × 473 dp. The Mythic layout exposes all 13 cards, with a large Choose slot control for short screens or large type. Presets, picker, and body-downgrade ownership passed native checks. |
| SAVE-01 | Four epoch tests cover fresh install, decline from the native notice, interrupted accepted reset, paid-wallet continuity, old saves injected after reset, and preservation of new-epoch data. No connected phone was available for an actual Android OS restore or in-place installation. |
| SAVE-02 | Native pixels proved the older Workshop paint overrode equipped paint. The equipped Body now controls its palette. A checkpoint that held Aim retained it even after Training chose Field Repair. The fixed resume applies an explicit valid choice, and the fixture verifies Field Repair heals and persists after checkpoint round-trip. |
| CLEAN-01 | The purge manifest above records removed runtime routes and logic, the test-only historical panels, and preserved migrations and services. |
| RAM-01 | The sustained directional ram uses actual head geometry and separate shield state. Tests cover two handedness layouts, host snapshots, depleted shields, purchase and gear scaling, bounded strikes and knockback. The paired headless sweep covered 252 cases per build and all seven melee classes. [Rammer results](balance/PRE-BETA-RAM.md) |
| MP-01 | Tests cover current tree and equipment by seat, stage-bound personal contracts, receipt replay, explicit version checks, and existing pinned TLS loopback transport. Android Wire 40 rides the unchanged relay envelope. No phones were attached for Nearby, a physical upgrade, or live two-phone use. [Multiplayer matrix](PRE-BETA-MULTIPLAYER.md) |
| QA-01 | The integrated Android regression ran against the frozen relay fixture with 813 passes and three opt-in tests skipped. All 36 Python unit tests passed. The protected release gate continues to flag exactly seven Android multiplayer files, and the owner chose to preserve the existing pins and hold publication. |

## Final local evidence and hold

Candidate source is `da99b0f89abd112d781820efefa0d265e84057ef`. The integrated suite passed 813 Android tests and skipped three opt-in balance tests. All 75 native screenshot tests passed, with 331 PNGs under `Builds/Previews/prebeta-102-integration`. Regression XML and first-failure diagnostics are under `Builds/Validation/prebeta-102-integration` and `Builds/Logs`. The packaged manifest reports version code 102 and the existing Experimental ID `com.kreatonik.tessel.debug`.

Under standard debug packaging, Build 100 measured 19,257,384 bytes and the Build 102 measurement APK was 19,308,690 bytes, up 51,306 bytes (0.27%). Compressed DEX rose from 18,041,380 to 18,090,260 bytes, game assets from 17,361 to 17,796, and resources from 218,424 to 219,664. These measurements cover the full patch, including additions and removal of obsolete code. The debug APK and ZIP breakdown are under `Builds/Size-PreBeta` for measurement only.

The original signing key was not used for Build 102 and the GitHub updater continues to serve Build 100. The held release gate output is `Builds/Logs/PreBeta-protected-release-gate.log`. No physical Android device was attached for upgrade, backup restore, Nearby or real two-phone play.
