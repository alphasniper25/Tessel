# TESSEL · Build 90 development guide

The game and backend are intact. The Arsenal document is a design plan. Only the two UI bugs and the audit belong in the first implementation task. The old build notes in AGENTS.md remain useful for history, but old packaging instructions are inactive.

## First working session

1. Read `AGENTS.md`, `development/TESSEL-2.0-MVP.md` and `development/CODEX-FIRST-TASK.md`. Record `git status --short --untracked-files=all`, `git branch --show-current` and `git rev-parse HEAD`. Preserve pre-existing work. The delivered files are expected to appear as pending changes in the installed checkout.
2. Run the compatibility check below. Ask **tessel_compat** for the compatibility risks and **tessel_kotlin** for the exact two UI paths. Work on the tracker while they inspect. One editor owns the patch.
3. Reproduce before editing. Keep the two bug fixes independent of progression, gameplay, network, billing, version numbers, legacy deletion or save changes. Add regression coverage. Repeat the compatibility check after edits.
4. Have **tessel_review** inspect tracked and new files. Report commands, counts, failures, outstanding phone tests and the current Git SHA. If changes are uncommitted say so. Keep the first review local. Never publish private notes or credentials. No APK.

## Verified baseline

| Area | Build 90 reference |
|---|---|
| Source | [50d98397688dccc403baebb1c4d5c1705593610e](https://github.com/alphasniper25/Tessel/commit/50d98397688dccc403baebb1c4d5c1705593610e) on `test/alpha18.43-relay-domain` |
| Tracked source before setup | 485 files, Git tree `f3a97526ac965ad0f07e86f7305fadc0779da1e6` |
| Android | `1.1.0-alpha.18.43` · code 90 · test package `com.kreatonik.tessel.debug` |
| Saved data | `core/stats/Ledger.kt` format 16 · `core/sim/Checkpoint.kt` format 8. Preserve readers, IDs, wallets, saves and earned entitlements. |
| Server | Build 54 tree `35a52c62c5f0e286441f59f40205856e9185f7b2`. Preserve server, lobbies, accounts, deploy files, routing, TLS, defaults and existing CI. |
| Default client URL | `https://tessel.keko.win/tessel` in `platform/net/DefaultRelay.kt`. Keep the empty default pin and normal trusted HTTPS verification. |
| Network | `platform/net/RelayTransport.kt` uses relay 2 and outer routing 36. `core/net/Wire.kt` uses Android game protocol 39. The two numbers serve different purposes. |
| Tests | Offline verification covers file identity and local fixtures. Only real phone sessions can verify the live experience. |

All Kotlin paths in this guide are relative to `app/src/main/kotlin/dev/david/tessel/`. The fixed server instructions apply to game work. Deployment notes in service subfolders are historical operator references. Preserve Nearby, NFC, relay, local co-op, host saves and public/private lobby behavior.

## Two regressions to reproduce

| Player action | Evidence and expected outcome |
|---|---|
| Inspect Mothership, Prism Railgun or Tempest, then tap Basic | `ui/screens/TankTechTree.kt` suppresses the parent row for secret frames in `hullLayout`. Each has Basic as parent. Follow the `go` callback in `TankSpecializationScreen.kt`. Verify `Inspect Basic` is visible, tappable and only changes selection. Check swiping to a parent, Back and the ordinary Triplet → Twin → Basic path. No unlock, payment or change to the equipped frame. |
| View a Gold price across account screens | Check the offer rows in `ui/screens/AccountMenus.kt` and the inspector in `GeneralPassiveTreeScreen.kt` first. Inventory all reachable purchase and confirmation sites. Reuse `Glyph(DepotGlyph.GOLD, …)`, `depotTint`, `DepotAction` or `DepotWallet` from `SupplyDepotScreen.kt`. Each actual Gold amount should have one appropriate glyph and an accessible currency name. Check sale, disabled, insufficient funds, owned and large values on compact landscape. Gems and temporary run coins keep their own meaning. |

## Facts that affect the MVP

- `core/balance/GameBalance.kt`, `core/content/TankEvolution.kt` and `core/sim/Shop.kt` give Basic the four standard choices at stage 5. Stay Basic at 5, 15 and 25 leads to Mothership, Prism Railgun and Tempest at stage 35. The stage-35 reward drops the Stay Basic option. Before promising a Basic-only campaign achievement, decide whether to extend the option or use “reach stage 35 as Basic.” Keep that decision outside the UI patch.
- `Ledger.tankLevelQuote` and `buyTankLevel` use current missing XP for an owned, uncapped tank. The current quote charges one gem per missing XP to finish the next level. This account progression is distinct from stage evolution.
- After approval, implement one playable slice at a time. Start with an empty preset, then one item that survives relaunch. Expand to the other presets, stars and protected fusion. Preserve old saves and establish conversion tests before deleting old systems. Keep the in-run Skills, Passives and Stats tabs landscape. The full plan and unresolved balance decisions are in the MVP document.

## Local checks

Run from the Game root in PowerShell. Use your Python 3 executable if its name differs. Use `-B` to keep generated caches out of source folders.

```powershell
python -B tools/check_tessel.py
python -B tools/balance/generate.py --check
python -B -m unittest discover -s tools/balance
python -B -m unittest discover -s lobbies
python -B -m unittest discover -s server
python -B -m unittest discover -s accounts
```

The checker compares 70 protected paths with the recorded Build 90 bytes and checks ledger and checkpoint format constants. In a Git checkout it also checks the three backend trees and working and staged changes. It reports differences without repairing anything. Leave its expectations intact. It does not guarantee save compatibility or prevent writes.

The server tests use localhost and require OpenSSL. Account tests require dependencies from `accounts/requirements.lock` in an isolated Python environment. The setup script installs no dependencies. Packaging checks here ran with Python 3.12 on Linux. The 13 server, 7 lobby, 12 account and 4 balance tests passed, as did the balance generator check and a loopback fixture startup. The Android suite, Windows desktop and live phones were not exercised during packaging.

For Android, match the source-test CI toolchain with JDK 21, SDK platform 37 and build tools 37.0.0. Use the checked-in Gradle wrapper. The targeted tests below are starting points. Add tests for each actual fix.

```powershell
.\gradlew.bat --no-daemon testDebugUnitTest --tests "*MenuPatchInteractionTest*" --tests "*DeferredEvolutionTest*" --tests "*TankLevelProgressionTest*" --tests "*DepotEconomyTest*"
```

For the full local suite from a Linux checkout with the Android SDK, Python, Git and OpenSSL, use the existing isolated relay fixture.

```bash
python3 -B tools/test_frozen_relay.py ./gradlew --no-daemon testDebugUnitTest
```

Do not run the entire baseline workflow. It includes a live probe and APK job. Skip device deployment, keystore operations and production access. Report uncovered behavior rather than substituting a live service if the fixture is unavailable.

## How to delegate

Use the main session for small work. Choose only the specialists needed for a particular task and give each a different question. These are project-level instructions that inherit the parent session's permissions. The review-only directions are procedural. They do not create an independent security boundary.

| Profile | Best request |
|---|---|
| `tessel_kotlin` | Trace an Android UI or lifecycle problem and propose a regression test. |
| `tessel_game` | Map a game state transition or identify one measurable performance experiment. |
| `tessel_qa` | Check a patch against success, failure and integration scenarios. |
| `tessel_review` | Review the actual diff and prioritize player-visible regressions. |
| `tessel_compat` | Audit protected files, progression, restore and multiplayer contracts offline. |
| `tessel_ui` | Review screenshots, compact landscape fit, shared templates and approved artwork. |

### Prompts for later sessions

**Optimization audit**  
Ask tessel_game to trace one expensive frame or menu transition. Report evidence and a reproducible baseline. Rank three low-risk optimizations by expected benefit and confidence. Keep it read-only. Do not delete resources or assemble an APK.

**Art handoff**  
Ask tessel_ui to compare the attached approved asset with the current landscape screen. Identify the existing component, final resource name, density approach, license and size cost. Show a preview plan before integration. Keep working art outside the game repository.

**Checkpoint review**  
Ask tessel_review and tessel_compat to review the patch independently. Include new files, tests, outstanding two-phone checks, changed paths and possible migration regressions. Keep the results local. Return a short summary I can paste into ChatGPT.

## Credits and configuration

The four general roles are TESSEL adaptations of VoltAgent's [Kotlin specialist](https://github.com/VoltAgent/awesome-codex-subagents/blob/main/categories/02-language-specialists/kotlin-specialist.toml), [game developer](https://github.com/VoltAgent/awesome-codex-subagents/blob/main/categories/07-specialized-domains/game-developer.toml), [QA expert](https://github.com/VoltAgent/awesome-codex-subagents/blob/main/categories/04-quality-security/qa-expert.toml) and [reviewer](https://github.com/VoltAgent/awesome-codex-subagents/blob/main/categories/04-quality-security/reviewer.toml). See `VOLTAGENT-LICENSE.txt`. The compatibility and UI profiles are original to this setup. Project roles follow the [Codex subagent guide](https://learn.chatgpt.com/docs/agent-configuration/subagents). They use the parent's settings and need no hooks, global changes, third-party executables or extra servers.
