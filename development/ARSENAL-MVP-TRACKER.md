# Arsenal MVP tracker

## Build 90 baseline

- Local branch `feature/arsenal-mvp` at `50d98397688dccc403baebb1c4d5c1705593610e`. HEAD has 485 files and tree `f3a97526ac965ad0f07e86f7305fadc0779da1e6`. The installer left the project instructions and local tools pending in the working tree.
- Android `1.1.0-alpha.18.43`, version code 90, debug package `com.kreatonik.tessel.debug`.
- Frozen Git trees: server `35a52c62c5f0e286441f59f40205856e9185f7b2`, accounts `10f1dd237eba68e9e6ce6a3bc358a77d81afea5e`, lobbies `6fe66d596d2a41f42520b09f683f675e95b0edc6`.

## Dependencies and migration risks

| Area | Build 90 source and follow-on work |
|---|---|
| Evolution | `GameBalance.Global.Evolution`, `TankEvolution.options` and `Shop.offerEvolution` place ordinary choices at stages 5, 15, 25 and 35. Basic offers Twin, Machine Gun, Rammer and Sniper at stage 5. Staying Basic at 5, 15 and 25 leads to Mothership, Prism Railgun and Tempest at 35. The stage-35 reward has no Stay Basic entry. Decide whether a Basic-only challenge ends at reaching stage 35 or requires a separate evolution-choice change. |
| Tank mastery | `Ledger.ownsTank` derives from organic research root ownership. `tankLevelQuote` and `buyTankLevel` require an owned uncapped frame and charge one Gem per missing XP. Visibility in the tree confers no ownership. `TankSpecializationScreen` owns inspection focus and passes its selection-only callback to `TankTechTree`. |
| Account UI and wallets | `TesselApp` routes Workshop and General Passive screens. `Workshop.offers` quotes from a window snapshot and filters owned items. Workshop and passives use the shared Depot currency components. Existing account purchase, reward, and cosmetic data belong to `Ledger` and `CampaignBook`. In-run skill purchases use the seat's run coins. |
| Persistence | `Ledger` reads formats 1–16 and selects an output version from 9–16 based on state. `Checkpoint` format 8 is the basic write branch. Optional extensions reach format 17. `SoloSaves` and `CoopSave` depend on these readers. Test old ledgers and active solo and co-op runs before retiring fields or namespaces. Preserve cosmetics, research value, wallets and entitlements during compensation. |
| Inventory and transactions | `LedgerStore.confirmed` copies state, persists atomically and then publishes it. Use stable IDs and revalidate wallet, items, favorites and all preset references in the transaction. Add retry and duplicate-claim coverage before enabling fusion or compensation. Freeze the equipment snapshot at campaign start and test restore. |
| Combat and shop | `Shop.pickReward` validates the offered reward in SHOP. `Shop.pickPerk` applies frame stats and refunds incompatible upgrade ranks at evolution. Equipment effects need a single deterministic stat path and normal evolution with or without equipment. Preserve practice-mode isolation and existing heal and perk choices. |
| Co-op and transport | `HostSession` validates linked seat, phase and readiness before applying shop actions. `Wire` game protocol 39 is distinct from relay transport 2 and outer routing 36. Freeze the existing transport and relay trees. Coordinate any future wire change across clients and verify equip, evolve and resume with host and guest. `DefaultRelay` is HTTPS with an empty default pin. |

## Local checks

| Command | Result |
|---|---|
| `python -B tools/check_tessel.py` | Passed before and after the patch. All 70 protected files matched. |
| `python -B tools/balance/generate.py --check` | Passed. |
| `python -B -m unittest discover -s tools/balance` | 4 passed. |
| `python -B -m unittest discover -s lobbies` | 7 passed. |
| `python -B -m unittest discover -s server` | 13 passed with Git for Windows OpenSSL on PATH. The first run could not start OpenSSL. Gateway tests emitted shutdown warnings on the successful run. |
| `python -B -m unittest discover -s accounts` | 12 passed under a temporary virtual environment with `accounts/requirements.lock`. The system Python first failed on missing `google.auth`. |
| `python -B tools/test_frozen_relay.py python -B -c <fixture environment check>` | Started a localhost TLS gateway and supplied a loopback URL and a 64-digit certificate pin. |
| `.\gradlew.bat --no-daemon testDebugUnitTest` | Initial attempt stopped at SDK discovery. Installed SDK 37.0 and set `ANDROID_HOME` for the retry. |
| `python -B tools/test_frozen_relay.py cmd.exe /d /c gradlew.bat --no-daemon testDebugUnitTest` | First run had 650 passes, two failures and five skips. The account fixture expected a `python3.exe` on PATH. Retried with that name in the temporary Python virtual environment. Final result: 651 passed, one failed and five skipped. All 20 menu interaction tests passed. `Build57CrewsTest.importOnceFullSlotsRenameAndContinueExactSeat` fails at line 29. The unchanged `CoopSave.persist` uses `File.renameTo` over an existing file, which returned false in a standalone Windows Java probe. The loopback relay produced Windows socket-close warnings. |
| `git diff --check` | Passed. |

## Phased checklist

- [x] Audit Build 90 source, persistence and multiplayer boundaries.
- [x] Restore Basic inspection from all three special frames. Add Depot glyphs to Workshop sale and offer prices and the General Passive inspector. Add focused regression cases.
- [ ] Verify on a phone in compact landscape. Tap and swipe back to Basic, exercise system Back, and verify an ordinary Triplet → Twin → Basic path. Check Gold prices on sale cards and default offers, insufficient funds, disabled and owned states, and large amounts. Confirm TalkBack announces each currency.
- [ ] Build an empty preset, then persist one equipment item and loadout across relaunch. Expand to three presets, favorites and protected fusion.
- [ ] Integrate deterministic generation, rewards, and campaign Skills / Passives / Stats. Verify evolution and combat with empty and equipped builds.
- [ ] Add shop, daily crate and challenges. Test idempotent wallet and reward transactions.
- [ ] Agree compensation and active-run rules. Cover legacy fixtures and retry before retiring superseded systems.
- [ ] Verify solo restore, local and relay co-op with two phones, host and guest purchases, and compatibility. Review with the owner before packaging.
