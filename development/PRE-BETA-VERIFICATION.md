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
