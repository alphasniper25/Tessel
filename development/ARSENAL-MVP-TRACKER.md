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
| Persistence | `Ledger` reads formats 1â€“16 and selects an output version from 9â€“16 based on state. `Checkpoint` format 8 is the basic write branch. Optional extensions reach format 17. `SoloSaves` and `CoopSave` depend on these readers. Test old ledgers and active solo and co-op runs before retiring fields or namespaces. Preserve cosmetics, research value, wallets and entitlements during compensation. |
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
- [ ] Verify on a phone in compact landscape. Tap and swipe back to Basic, exercise system Back, and verify an ordinary Triplet â†’ Twin â†’ Basic path. Check Gold prices on sale cards and default offers, insufficient funds, disabled and owned states, and large amounts. Confirm TalkBack announces each currency.
- [x] Add three presets, six optional slots, inventory filters, favorites and protected mixed fusion.
- [x] Add deterministic equipment generation, new solo campaign bonuses and frozen loadout snapshots. Keep the existing Skills, Passives and Stats purchase paths.
- [x] Add a daily equipment crate and three lifetime challenge claims.
- [x] Add daily direct equipment offers, Supply and Elite crates, and atomic Gold checkout with stale quote rejection.
- [x] Expand to 12 account challenges. Add six repeatable base skills, equipment training and 12 connected passives to fresh solo runs. Keep Skills, Passives and Stats in the top navigation.
- [x] Migrate old inventories and compensate recorded general Gold research with a conservative one-time credit. Retire general research purchases and the cosmetic storefront. Keep owned looks, tank mastery, legacy co-op benefits and ongoing legacy campaigns readable.
- [ ] Verify solo restore, local and relay co-op with two phones, host and guest purchases, and compatibility. Review with the owner before packaging.

## Windows validation and release preparation

- Experimental Build 91 is authorized on `feature/arsenal-mvp`. The original `tessel-test` private-key entry matches the signed Build 90 APK, package `com.kreatonik.tessel.debug` and certificate SHA-256 `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`.
- `tools/tessel.ps1` provides `Fast`, `Validate`, `Debug`, `Deploy`, `Profile`, `SigningCheck`, and `Release` entry points. Run `Validate -Screenshots` for the frozen localhost relay, account fixture and native previews. Use a Python environment with `accounts/requirements.lock` installed. Output previews go under the workspace `Builds/Previews` directory.
- `SigningCheck -PreviousApk <signed APK>` checks the pinned signer and verifies the private-key alias without assembling or signing. The default private directory sits outside the Git checkout. An explicitly invoked future `Release` requires the previous signed APK, a higher approved version code, and changelog notes. It validates source, assembles one debug variant, signs locally and verifies identity before exporting the APK, hash and release metadata. The Play package uses its separate application ID.
- The updater defaults to Experimental in permanently signed test builds. It checks GitHub once at startup and on demand in Settings or Developer Options. Stable and Experimental use `tessel-test-stable` and `tessel-test-experimental` release tags in `alphasniper25/Tessel`. The corresponding regular release or prerelease must expose one `TESSEL-test-<channel>-<versionCode>.apk` and GitHub's SHA-256 asset digest. Changelog text comes from the release body.
- The downloader validates the trusted URL, length, digest, integer version code, package name and pinned certificate. It prompts only outside active runs and lobbies and delegates installation and permission prompts to Android. Test permissions, interrupted downloads and an in-place install on a phone after the owner authorizes two signed test builds.
- The launcher uses the existing persistent Gradle daemon, incremental Kotlin and build cache. Historical CI workflows, billing, backend files and multiplayer wire formats remain protected. Runtime frame-time signoff requires representative hardware.

| Validation or timing | Result on this Windows workstation |
|---|---|
| Current `Validate -Screenshots` | 151.05 s total. Offline Python suites passed 36 tests. Frozen-relay Android suite had 669 passes and 5 skips, including successful Windows co-op save replacement. Native screenshot suite passed 23 tests and produced 109 images. |
| Initial Build 90 Android run | Gradle reported 9 m 24 s on the first attempt with SDK and dependency setup, compilation and testing. This is a startup baseline, with a different workload from the targeted benchmark. |
| Warm targeted test | Two Arsenal campaign tests ran in 9.02 s with previously compiled outputs. Repeating the same task with every action up to date took 5.01 s. |
| Opt-in configuration cache | First run took 6.26 s with test outputs up to date and stored the configuration. Reuse took 3.22 s, 1.79 s less than the no-cache up-to-date repeat. Use `Fast -ConfigurationCache` for repeated targeted checks. |
| Signed Build 90 APK size | 18,706,375 bytes. Installed size and frame time require device measurements. |

## Equipment save and balancing decisions

- Existing gear sidecars are imported into a ledger envelope that retains the original ledger payload and commits Gold, gear and receipts together. The original ledger backup and gear sidecar remain on disk. A successful checkout clears only its matching direct offer for the UTC day. Paid crates may be purchased again using a fresh quote.
- Inventory grants and claims store the resulting item and receipt together. Mixed fusion advances one grade above the lowest input, capped at Mythic, and protects favorites and every preset reference. Fusion currently costs materials only. Supply and Elite crates use Gold and disclose their exact drop odds before checkout.
- Existing active campaigns retain their old graphs and progression. New solo runs start with a free hub and zero purchased passives. Each such run freezes its loadout and stores its own run ranks, trained equipment slots and passive ownership. Legacy and co-op checkpoints retain their existing format. Build 90 cannot read the upgraded account envelope or newly started Arsenal checkpoints. Equipment stays solo-only.
- Existing owned cosmetics remain wearable. Earned tank mastery stays active. Historical general research remains available to old saves and unmodified multiplayer. The one-time Gold credit uses conservative current equivalents for recorded non-root nodes and repeat ranks because historical prices are absent. Developer previews are disposable and grant no real rewards.

## Testing the Experimental updater

Install the verified Experimental APK over the existing same-signed TESSEL Test installation and keep the app data. In Settings open Updates, select Experimental and choose Check for Updates. The release corresponding to the installed version should report up to date. A later owner-signed Experimental version with a higher code should show an available update on the next launch or manual check. At Home, choose Update and follow Android's prompts. Relaunch and verify the build number, Gold, gear, saved campaigns and tank progress. On the first updater-enabled release, the upgrade from Build 90 is manual.

## Experimental Build 91 release

- Source checkpoint `c0fff31acc9bc7e0a3d29e7b01fa2ea58cedc711` on `feature/arsenal-mvp`. Published as the [Experimental prerelease](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental).
- The [signed APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-91.apk) is 18,919,426 bytes. The local verification checked package, version code 91 and the original certificate. GitHub's published asset digest is `b8fd59990da98891308e99f594b9ec4e0f1dea65e3d07e27968877f2bd3669b7`. The release also includes `SHA256SUMS`, `release.json` and the changelog.
- The release workflow passed 680 Android tests with 5 skipped, all 25 native screenshot tests, and all 36 offline Python checks. The compatibility checker matched all 70 protected files. The solo and marketplace tests cover old-save import, failed writes, replayed quotes, restored gear and purchase state, and compact landscape navigation.
- Physical installation and two-phone runs remain unverified. A live newer-build update requires a subsequent Experimental APK. Do not downgrade an account or solo save after it adopts the Arsenal format.

## Development workflow measurements

The workflow keeps global Codex settings, project security controls and Build 91 unchanged. Historic root instructions are in Git history. CURRENT and PROJECT-MAP route tasks to focused specs, six project roles and five repository skills. Two isolated write worktrees were used for this change, with Gradle scheduled separately from the writing work.

| Representative check | Before | After |
|---|---:|---:|
| Root instructions | 30,909 bytes | 2,321 bytes, plus 838 bytes for CURRENT |
| Six agent profiles | 7,514 bytes | 2,926 bytes |
| Desktop tool-only lookup median, 3 runs | 1.526 s with three sequential shell calls | 0.639 s with one batched shell call |
| Ephemeral read-only CLI lookup | 18.68 s, 60,119 input tokens, 14,807 uncached | 17.64 s, 73,489 input tokens, 9,361 uncached |
| Warm targeted Windows launcher, paired on integrated source | 2.85 s and 44 console records | 2.44 s and 4 console records. Gradle subprocess 1.91 s |

The tool and CLI probes both located Gold checkout and run-skill purchase. Desktop timings cover shell and tool round-trips only. CLI timings include app startup, model, tools and response. The second CLI run used a fallback search and different cache coverage, so these runs do not establish that one client is faster or that overall token use fell. Logs are retained under `Builds/Benchmarks`.

The existing balance validator and checksum check completed in 0.16 s, and all four balance tests passed. Keep the validated generator and incremental Kotlin compile. An in-process reload would need a separate configuration model because the engine uses compiled constants. The deployment investigation identified the missing v4 sidecar and device benchmark for explicit incremental install. Keep verified normal ADB install.

The focused Arsenal screenshot run took 15.02 s, including the stale-binding check. The full screenshot run took 31.38 s. Use the filtered mode for local iteration and the full suite at milestones. The new Fast launcher preserves full subprocess output under `Builds/Logs` and prints a short tail on failure. In the isolated preview worktree, all 21 preview and Developer Options tests passed. The seven debug routes offer single-command navigation into disposable state on a compatible installed build. Device startup time remains unmeasured.

The integrated `Validate -Screenshots` run took 103.74 s, including 61.97 s for the frozen-relay Android regression and 31.38 s for native screenshots. It passed 684 Android tests with 5 skipped, 25 screenshot tests, 36 offline Python checks and all 70 protected files. The unchanged Build 91 APK checksum was verified again. Reports for this run are under `Builds/Validation/20261210-175829-54755f1504ca405bbc56969cc7c4dc7d` and full command logs are under the corresponding Validate directory in `Builds/Logs`.

## R4 native Arsenal MVP

The source started at `238bec6` on `feature/arsenal-mvp`. The coordinator integrated native account UI, commerce, and mounting from three isolated worktrees. Design references are in `Documents/Tessel/Design/UI-R4`. R4 uses TESSEL's native canvas tank art, controls and theme. The PNG and SVG files serve as visual references outside the checkout.

| Checkpoint | Work |
|---|---|
| `1eb48e5`, `dd0805a` | Native equipment mounts, 33-frame geometry coverage, turret/hull rotation and live evolution and restore fixtures. |
| `affbada` | Two-item Gold fusion, eight rotating gear offers, Gem refresh, single-pool crate bundles and legacy inventory migration. |
| `8d4cfa3`, `48850b9` | Garage, slot picker, Equipment, Fusion, Shop and Challenges panels. Added the five direct shop tabs and deterministic account fixtures. |
| `03e9854` | Home and debug navigation, 33-frame Tanks graph, preserved tank training access, and top Skills, Passives and Stats panels. |
| `d98d63c`, `a494758` | Saved hull finishes are visible with equipment. The Garage picker keeps Equip and Favorite visible below the scrollable inspector. |

### Economy and compatibility

- The four-hour shelf has eight shared offers. A 5-Gem refresh replaces the entire shelf. The rotation and sold state use the monotonic device clock and persist with successful transactions. The clock resumes from its stored remainder when the device elapsed clock resets.
- Provisional tuning uses 150 Gold or 8 Gems per standard crate. Ten cost 1,350 Gold or 72 Gems, a 10% discount. Both currencies use the same generator and odds. Fusion costs 100 Gold plus 50 per result rarity step. Favorites and items in any preset stay protected. The Gold and Gems tabs show pending ad and store cards until amounts and billing are approved.
- R4 keeps legacy inventory formats readable. Current writes include the new market rotation. Existing solo runs retain their frozen builds, ranks and passives. Earned finishes and tank mastery retain their original data paths. Older builds cannot read all newly written Arsenal state.
- Equipment remains solo-only. The Android package and updater retain the existing test identity. Local `SigningCheck` matched the original alias to the existing signed Build 91 APK. This checkpoint is source only.

### Native comparison

- The wide and compact renders used Android's native graphics in Robolectric at approximately 1536 Ã— 710 and 960 Ã— 540. The six side-by-side sheets under `Builds/Previews/20261210-191733-f121c3b91cc94bfcaef35c3f1bb71825/comparison` pair the approved R4 shots with both native sizes. The underlying `r4-account`, `r4-navigation` and `r4-gear` directories contain the original captures. The Garage sheet includes the final picker captures from `Builds/Previews/20261210-192205-3652ee7c2bb145bdab4d7d0a65865c1e/r4-account`.
- The comparison covered Home with Dev on and off, boss rehearsal and developer previews, Garage with the native dialog window, Equipment, both Fusion states, five Shop tabs, permanent and daily Challenges, all 33 Tanks, and the three campaign tabs. The gear evidence includes bare and equipped tanks, all mount families, incompatible visual suppression, separate hull and turret headings, and live evolution and checkpoint restore.

### Regression and remaining device checks

- The initial integrated filter ran 52 tests. The one failure was a preview assertion that tried to scroll a fixed crate inspector. After correcting it, full validation passed 693 Android tests with 5 existing opt-in checks skipped, all 36 offline checks and all 70 protected files. Native validation passed 46 tests, including 21 R4 tests, and generated 158 PNG captures. Full logs are in `Builds/Logs/Validate-20261210-191733-f121c3b91cc94bfcaef35c3f1bb71825`.
- The full frozen-relay regression repeated the same result after the saved-finish change. XML reports are in `Builds/Validation/20261210-192031-89f6908c74e542c5942ebf0509758003`. The final picker change then passed five focused tests, including both viewport renders and a compact assertion that Equip is visible without scrolling. Logs are in `Builds/Logs/Preview-20261210-192205-3652ee7c2bb145bdab4d7d0a65865c1e`.
- Physical device checks remain for cutouts, TalkBack, stress and boss frame times, two-phone behavior and a later authorized in-place install and updater confirmation. ADB listed zero connected devices. Build 91 is the available release.

## Garage Master

- Continued from `2e8e9ed` on `feature/arsenal-mvp`. Garage Master keeps the three presets, retains Armor item IDs under Body, and resolves 6 to 13 direct slots from body rarity. One tap previews the entire draft, and a second tap on the same item equips. Keyboard and accessibility actions use the same validated transaction. Body downgrades prune incompatible references from the edited preset. Owned items and other presets stay readable.
- The native renderer uses independent body geometry, ammo color, muzzle, impact, track and exhaust effects for solo equipment. The developer generator rolls one disposable item per base category or a selected subtype and rarity. Account test currency switches apply to the account wallet.
- All 50 targeted checks passed, including compatibility, randomized and explicit lab previews, repeated gesture guards, and native wide and compact comparisons for all rarities and the empty Body. See `Builds/Previews/20261210-202926-532d7d2b0a1a4e4d84247fab45ffde1d/garage-comparisons` for the reviewed sheets and `garage-master-gear` for the 33-frame and combat captures from the same run.
- The [Garage balance report](GARAGE-BALANCE-REPORT.md) records the six-slot and original-odds controls, the 1-point Common-to-Rare change, the seeded coverage and the checkpoint replay benchmark. The supported commands are in the [simulation guide](SIMULATION_GUIDE.md). The master JSON remains authoritative.
- Experimental 92 is the authorized release candidate. Build 91 was the highest version published on the owner updater channel when inspected. ADB had no connected device, so the verification compared the known Build 91 package and signing certificate.

### Experimental Build 92 release

- Source `e499e13a5b41b5c9301d1d287555412cacd87b51` on `feature/arsenal-mvp`. Published to the [Experimental channel](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental). The [Build 91 rollback release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-91) retains the prior APK and release metadata at its original source commit.
- The [signed Build 92 APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-92.apk) is 19,263,490 bytes. Package `com.kreatonik.tessel.debug`, version `1.1.0-arsenal.test.92`, version code 92, certificate SHA-256 `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`, APK SHA-256 `07a2645799ef7c8062798e4fe573e6505799fa16b6cd2c8cbea617e3911325ed`.
- The shipped update parser discovered Build 92 for installed Build 91 from the public GitHub channel endpoint. The public download passed the expected length, SHA-256, package, version and original signer checks. GitHub's companion asset digests matched local `release.json`, `SHA256SUMS`, and `CHANGELOG.md`. Evidence is in `Builds/Releases/experimental-92/Updater verification`.
- Release validation passed 702 Android regressions, 52 native screenshot tests, 36 offline tests and all 70 protected files. The five opt-in skips were three `TESSEL_BALANCE_AUDIT` tests and two `TESSEL_LOGBOOK_PROFILE` tests. The release generated 182 native PNGs. Logs, regression XML and images are in their corresponding `Builds` directories under run `20261210-203128-af9d5d1c01a940a5bd825ff5e0e24399`. The actual phone install, cutouts, TalkBack, combat frame time and two-phone play remain pending.

## Experimental Build 93 hotfix

- Started from the synchronized Build 92 checkpoint `cba5386`. The Home DEV ON/OFF button now opens Developer Options in either state. Mode changes and the existing developer controls are inside the page. Home keeps its existing navigation and panels.
- Account checkout validates and spends Gold and Gems independently. An infinite balance displays âˆž and skips that currencyâ€™s debit. Purchases still use the existing inventory, quote and progression checks. Test-wallet reward eligibility remains separate. Prices, campaign coins, ad and billing availability, and save formats retain their previous rules.
- The focused run passed 120 tests. Wide and compact native Home and Shop comparisons are under `Builds/Previews/20261210-210235-42040742f7f3448b98cddfeef16e3a4e/build-93-comparison`. Release validation passed 708 Android tests, 54 native screenshot tests, 36 offline checks, and all 70 protected sources. Five opt-in balance and logbook profiling tests were skipped. Release logs, XML and 188 screenshot PNGs are under their corresponding `Builds` directories for `20261210-210438-16b2cb02655648b78c51e39ccb9b74fc`. The headless economy harness passed four pickup and four loot smoke cases using the renamed debit helper. The large balancing runs were retained from Build 92.
- The [Experimental Build 93 rollback release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-93) preserves source `42876f0b5ba3b19b51dd714d343b92adc079cb70` on `feature/arsenal-mvp`. The [signed APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-rollback-93/TESSEL-test-experimental-93.apk) is 19,263,490 bytes. Package `com.kreatonik.tessel.debug`, version `1.1.0-arsenal.test.93`, version code 93, original signer SHA-256 `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`, APK SHA-256 `7399cfa44a1dc285651989f89d224fe70e020b5d38e6d2445f5d8b5e49236089`.
- The shipped update parser discovered Build 93 for installed Build 92 using the public channel endpoint. The public download passed size, SHA-256, package, version and signer verification. Its companion assets match the local `release.json`, `SHA256SUMS`, and `CHANGELOG.md`. Evidence is in `Builds/Releases/experimental-93/Updater verification`. The [Build 92 rollback release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-92) retains the prior APK and release metadata at its original source commit. Physical installation and device checks remain pending.

## Experimental Build 94

- Tank Training opens the selected frame with a tank preview, combat stats, abilities first and tiered stat rows. Back restores the same selection in Progression. Developer Options can max all 33 tanks and their abilities after an explicit confirmation for the active profile.
- Play previews the three Garage presets and freezes the chosen equipment into the new solo run. Resumed runs use their saved builds. Co-op displays the campaign tank and keeps equipment solo-only. Home retires News and Logbook, with compatible save readers retained.
- The Garage animates track, exhaust, muzzle, projectile and impact effects at their native mounts. Garage and Equipment start unranked, then cycle highest, lowest and shuffle. Effect grouping sorts by effect first and applies any chosen rarity ordering within each group.
- Release validation passed 709 Android regressions, 58 native screenshot tests, 36 offline tests and all 70 protected sources. Three opt-in balance audits were skipped. The wide and compact views and both motion phase captures are among 192 PNGs under `Builds/Previews/20261210-213736-910c42e08d154c458ea651661b86e82a`. Regression XML and full logs use the same run ID under `Builds/Validation` and `Builds/Logs/Release-20261210-213736-910c42e08d154c458ea651661b86e82a`.
- Source `33f2be9fc8fdb959b2a05c501e8adf1b8a9f59b3` produced `Builds/Releases/experimental-94/TESSEL-test-experimental-94.apk`. Package `com.kreatonik.tessel.debug`, version `1.1.0-arsenal.test.94`, version code 94, 19,165,186 bytes. The original Build 93 signer matches. APK SHA-256 `b6d30c3385599df08584024a30b994e7ee3d3182ea26d12d3512d1ab7f5a1fb7` matches `release.json` and `SHA256SUMS`.
- Published the validated APK on the [GitHub Experimental channel](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) and preserved [Build 93 for rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-93). The shipped updater discovered Build 94 for installed Build 93. The public APK matched the expected package, version, signer, length and SHA-256. Published `release.json`, `SHA256SUMS`, and `CHANGELOG.md` matched the local files. Evidence is under `Builds/Releases/experimental-94/Updater verification`. Physical installation and device checks remain pending.

## UI, equipment and progression polish

- Source checkpoint `6734809` on `feature/arsenal-mvp`. The Shop uses one confirmation with the item, cost, effects and a side-by-side equipped comparison. Purchases return to the shelf with a Purchased state. Four Featured offers share a palette per rotation. The eight Gear offers retain independent colors and existing rotation and price rules.
- Tank Training fits the key panels in compact and wide landscape. New tank-specific mission requirements and alternative Gem unlocks use the master balance configuration and existing entitlement masks. Existing purchased abilities and saved choices are retained. The 33-frame graph is intact.
- Developer Options uses Combat, Account, Equipment lab and Diagnostics tabs. Account opens a separate unrestricted playtest profile with both infinite wallet flags and all tank progression available. Its temporary generator previews and sandbox rewards remain separate from normal equipment and progression.
- Seven persistent themes are under Settings â†’ Appearance. The centralized equipment palette preserves rarity and semantic colors. Flush rear vents were checked across 33 tank frames, six hull contours and three headings.
- Full validation passed 716 Android regressions, 63 native screenshot tests, 36 offline tests and all 70 protected source checks. Three opt-in balance audits were skipped. The focused Fleet mission tests exercised unlock boundaries and receipt eligibility. The 207 native captures, visual comparison sheet, regression XML and full logs use run ID `20261210-225648-e066137903ae46f2ab7c668ff03ecbc0` under `Builds/Previews`, `Builds/Validation` and `Builds/Logs`.
- Old inventory and campaign formats remain readable in the new source. Build 94 predates the new palette write format. The Experimental release and multiplayer services still run their existing builds. Phone cutouts, TalkBack and animation performance remain device checks before a future release.

## Combat, upgrade tree and tank motion

- The campaign shop opens directly to the historical branch map with rerolls and live Stats. Matching equipped items can improve a branch's upgrade odds and add bounded ranks. A Legendary offer retains its strength when only one rank fits. Empty loadouts still receive the complete base tree. Separate Equipment Skills and in-game Passives routes are retired. Saved rank, training and passive masks remain readable and grant their existing effects without replaying purchase debits.
- Solo projectile output, fire rate, critical scaling, equipment stacking, rewards and quoted prices use the master balance asset. The [calibration report](balance/COMBAT-CALIBRATION.md) compares 1,584 native opening scenarios across Build 90, the previous checkpoint and the new balance. It records later-wave probes and 16 longer capped campaigns. The longer runs did not reach a full clear.
- Hull heading follows accepted movement and weapon heading follows aim. Hysteresis and shortest-path damping use render time. Launch flashes use the authoritative muzzle direction. The native focused motion run captures 78 frames at 15 fps in the APNG under `Builds/Previews/20261210-230759-22f28796c3f64d2c9415177935d953a1/combat-motion`. It includes a 33-frame mount review and a continuous movement, reverse, strafe, turn and firing rehearsal. Device playback and late-game playtesting remain pending.
- Full source validation passed 723 Android regressions, 65 native screenshot tests, 36 offline tests and all 70 protected source checks. Three opt-in balance audits were skipped. Logs, regression XML and 283 native PNGs use run ID `20261210-230921-f7ebe46d741a4b0899d8d6d8ddc26e99`. The update channel remains on Experimental Build 94.
- The final two targeted wide and compact screenshot tests also passed with seeded live card quotes in the upgrade inspector. These reviewed captures are under `Builds/Previews/20261210-231353-7a7a95f393944f8f8a43ba1dd605480c/r4-navigation`.

## Experimental Build 95

- The [public Experimental release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) ships source `5356286657d07fbfdc5fd09cf2c43b1bde9cae81`. The [Build 94 rollback release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-94) preserves the prior source and assets.
- The signed APK is 19,165,186 bytes, package `com.kreatonik.tessel.debug`, version code 95. The shipped updater discovered Build 95 for installed Build 94. The public download passed package, original signer, version and checksum verification. SHA-256 `214aca8245b6887c1d755173cd5ad9acbcd56890f0ce527d2caf29c3b1f25cbb`. The published changelog, manifest and checksum list matched local metadata. Evidence is under `Builds/Releases/experimental-95/Updater verification`.
- The release gate passed 723 Android regressions, 65 native screenshot tests, 36 offline tests and all 70 protected source checks. Three opt-in balance audits were skipped. Run ID `20261210-231731-924154aa1b4c4da880103fd76c9e125a`. The final install and physical-device checks remain pending.

## Forge, equipment stats and skill tree

- Forge replaces Fusion in the Equipment navigation. Reroll, repair, fill and dismantle use confirmed account transactions. Each quote states both currencies, unlocked-slot replacement probability and zero-durability crack risk. Individual locks preserve their modifier and add Gems to rerolls. Cracks preserve identity, modifiers and saved preset references. The item stays inactive until repaired. Favorites and all preset assignments protect dismantling.
- The master JSON configures six rarity capacities, 28 stat types, category pools, ranges, weights, stacking caps and all Forge prices and probabilities. Combat uses the rolled modifiers in solo. The prior palette format imports with its original roll and conditional affinity. New optional inventory and solo loadout formats carry Forge fields while existing ledger, checkpoint and multiplayer wire versions are retained. The Build 95 rollback predates the new Forge wrappers.
- Dev â†’ Forge opens disposable equipment and a test wallet. Virtual-currency items keep test provenance after restart and pay no salvage. A solo run that equips them uses the existing unranked path even after the infinite switches are off. Campaign coins retain their normal rules.
- The historical skill map keeps its Offers, rerolls and Stats controls. Visible zoom buttons are retired. Pinch, pan and screen-reader view controls remain available. A seeded draw with one eligible rank left demonstrated every rarity including Legendary.

### Native economy and combat checks

The Forge pilot ran 24,000 trials with seed 20261210. It fills empty slots, locks matching rolls and attempts at most 60 rerolls. Common and Uncommon seek one target modifier. Higher rarities seek two. 22,205 goals were met, and 15,437 trials produced at least two matching rolls. There were 15.83 rerolls, 8.91 durability spent and 1.29 repairs per trial on average. Maximum salvage was 94.44% of the cheapest equivalent crate cost across both currencies, even when assuming the highest possible salvage every time. Raw output is under `Builds/Balance-Forge/garage-20261210-7f626f156c5c-forge`.

| Rarity | Goal reached | Gold on success | Gems on success |
|---|---:|---:|---:|
| Common | 80.1% | 363.65 | 3.76 |
| Uncommon | 93.9% | 328.19 | 3.60 |
| Rare | 87.3% | 744.86 | 17.02 |
| Epic | 95.5% | 837.72 | 22.14 |
| Legendary | 98.6% | 905.48 | 18.26 |
| Mythic | 99.8% | 946.29 | 19.29 |

The [Forge combat report](balance/FORGE-COMBAT-VERIFICATION.md) records 1,188 native opening runs across 33 tanks, four difficulties and nine loadouts, including maximum-capacity Mythic specialists. Empty builds cleared the first Impossible boss in 6 of 33 runs, compared with 9â€“16 for specialist builds. The runs stop after the first boss, death or 180 simulated seconds. Late-game Impossible balance and phone usability remain device playtest checks.

The final source validation passed 735 Android regressions, 65 native screenshot tests, 36 offline tests and all 70 protected source checks. Three opt-in balance audits were skipped. Logs, regression XML and 285 native PNGs use run ID `20261210-233454-23c3cc57252748999e7dbbb5a6ebac34`. Compact and wide Forge views and risky reroll confirmations are under `r4-account` in that preview directory. Experimental Build 95 remains the public update.

## Experimental Build 96

- Published from source a72adfa5a5cbdaf19cf3cd916ae3d1cece3c076e on feature/arsenal-mvp. APK package com.kreatonik.tessel.debug, version code 96, original TESSEL test certificate. [Experimental release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) Â· [APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-96.apk) Â· [Build 95 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-95)
- Forge Option D ships the three-column layout, durability and modifier locks, usable cracked gear, and repairable broken gear. It retains item IDs and preset assignments. [Equipment definition and wear guide](EQUIPMENT-DEFINITIONS.md)
- Enemy roles and targeted Impossible tuning ship with the Developer Options rehearsal and AI overlay. The paired comparison across Build 90, Forge, and Build 96 covered 4,752 opening runs and 144 endurance runs. Impossible early first-boss clears went from 36/198 to 29/198 without upgrades and reached 56/198 when buying upgrades. No scripted Impossible endurance pilot cleared the campaign. [Balance verification report](balance/ROLE-AI-VERIFICATION.md)
- Release gate passed with 747 Android tests passed, three opt-in tests skipped, 36 Python tests passed, and all 70 protected sources matched. Logs are under Builds/Logs/Release-20261211-000440-2d1f1d2c31b44277a6fe7f3628c692ea.
- Native compact and wide Forge captures verified healthy, cracked, broken, and confirmation states. Local captures are under Builds/Previews/20261211-000440-2d1f1d2c31b44277a6fe7f3628c692ea, in r4-account, r4-forge-wear, and r4-navigation.
- The Build 95 updater code discovered Build 96 through the public Experimental endpoint. Downloaded APK, release.json, SHA256SUMS, and CHANGELOG.md matched local copies. The downloaded APK passed package, version, signature, and SHA-256 verification. APK SHA-256 is 6abd30a65ba12c4def3d690ab11582e4d56b263014ef4eb9ff0066fe913feeaa.
- On-device in-place installation with an existing save, landscape cutouts, animation and combat frame time, and two-phone play remain pending.

## Experimental Build 97

- Published from source f8d8ff1a424f4b090004a5b83bc092e5eb2e4444 on feature/arsenal-mvp. Version code 97 uses com.kreatonik.tessel.debug and the original TESSEL test certificate. [Experimental release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) Â· [APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-97.apk) Â· [Build 96 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-96)
- Equipment and Forge share native Option D. Instant Gold rerolls can fill vacant slots and charge Gems for locked modifiers. Cracked gear stays usable. Broken gear retains modifiers and preset assignments. Repair restores durability. Production navigation has no Fusion route. [Equipment definition template](EQUIPMENT-DEFINITIONS.md)
- The master balancing asset sets capacity, fill rates and durability. The solo combat changes increase clear income and reduce reroll price and projectile, firing-rate and critical scaling. The Forge comparisons cover 48,000 outcomes. Campaign comparisons cover 4,752 opening and 144 endurance cases. [Verification and commands](balance/MASTER-EQUIPMENT-VERIFICATION.md)
- Full regression passed with 756 Android tests, three opt-in tests skipped, 36 Python tests and 70 protected source checks. Native validation passed 66 screenshot tests and captured 294 PNGs under Builds/Previews/20261211-003152-e0e0eb65ad95465d8b77f077a35ca10f. The r4-account folder contains Equipment and Forge captures and an active reroll frame for compact and wide layouts. Regression XML and logs use the same release run ID.
- The Build 96 updater discovered and downloaded Build 97 from the public endpoint. The signed downloaded APK and all three companion assets matched local copies. APK SHA-256 is 9a5d4442357cdc5e890600a6a5e4121057c869ac47ca010e60938a16510aa96b.
- Physical phone in-place installation, sustained frame time and two-phone play remain pending. The simulated Impossible endurance cohort recorded no completed campaigns.

## Experimental Build 98

- Published from source aaafe2c8e389de403381c3303a4f9885638dcf32 on feature/arsenal-mvp. Version code 98, version name 1.1.0-arsenal.test.98, package com.kreatonik.tessel.debug and the original TESSEL test certificate. [Experimental release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) Â· [APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-98.apk) Â· [Build 97 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-97)
- The Layout F Workshop keeps the inventory, six type filters, selected equipment and all Forge actions on a single screen. The text specification supplied the Layout F proportions because the HTML reference was unavailable. The original upgrade and tank progression trees remain, with grouped live Stats, clearer units and native combat previews. Spectrum defaults only for profiles without a valid explicit choice. Spectrum and Techno Green meet the palette contrast regression.
- Standard Gold and Legendary Gem crates use master JSON odds and prices. The wallet debit, equipment grants and resume receipt are stored in one transaction. Explicit final Close clears the receipt. Skip All and process restarts preserve the equipment. [Crate rendering and receipt guide](CRATE-REVEALS.md)
- Native crate simulation measured 110,000 rewards from 20,000 purchases, including 55,000 Legendary Crate rewards with no Common or Uncommon drops. The deterministic campaign comparison matched Build 97 in all 1,584 cases for the compared gameplay fields. [Simulation results](balance/WORKSHOP-CRATE-VERIFICATION.md)
- Passed 760 Android regression tests, with three opt-in tests skipped, 36 Python tests, 70 protected source checks and 69 native screenshot tests. The 311 PNGs are under Builds/Previews/20261211-102620-99360b6a74344c1f8990a9352a4c26f2. See r4-account for Workshop, crate shelves and animated reveals in both widths, r4-navigation for the two native trees and Stats, combat-previews for the weapon phases, and polish-appearance for theme captures.
- Verified that the public Build 97 updater discovers and downloads Build 98. The downloaded APK and all companion assets matched local copies. The APK SHA-256 is 89aec24fc160ca821e1e86239c197c2bd8bb47d93aa11592c1d0f451a31b9ef1.
- Physical phone installation with an existing save, sustained frame timing, late Impossible play and two-phone multiplayer remain device checks.

## Universal equipment and visual catalog

- Source checkpoint e85139d integrates the corrected Visual Lab reference. All twelve approved hull silhouettes matched independent rasterizations of the reference paths. The original six Arsenal hulls and three compatible later Garage chassis remain available. The recovered registry has 73 exact RGB matches and 55 native hardware and effect variants.
- Every normally generated item across all 13 slots has at least one modifier and supports Forge. Inventory migration adds one deterministic rarity-appropriate modifier to an old statless effect item while preserving its identity, appearance, condition, wear, lock state, favorites and presets. Explicit visuals use slot-local saved IDs. Legacy implicit visuals use the original derivation. [Equipment definition template](EQUIPMENT-DEFINITIONS.md)
- Two paired 1,584-case native runs compared all six capacities with ordinary and specialized duplicate builds. Optimized Mythic opening DPS rose 0.22%, with first-boss counts unchanged. Existing stacking and rate caps and Impossible coefficients were retained. [Simulation results](balance/UNIVERSAL-EQUIPMENT-VERIFICATION.md)
- Passed 766 Android regression tests, with three opt-in tests skipped, 36 Python tests, 70 protected source checks and 73 native screenshot tests. The 315 PNGs and the full logs share run ID 20261211-111848-b2869aa74ec0489eb83e4cf84dd66e31. The preview output includes r4-body-geometry/native-hull-catalog.png, r4-body-geometry/mounted-hulls.png, equipment-visual-expansion/approved-palettes.png and equipment-visual-expansion/hardware-and-effects.png.
- The mounted-catalog desktop sweep performed 693 native draws across 21 hulls and 33 frames, with 0.754 ms median and 1.509 ms p95. Sustained phone performance and late Impossible play remain device checks.
- Source is queued for the next authorized experimental release. Build 98 remains the public updater build.

## Experimental Build 99

- Published from source 409fa92002a1819973dbfdfd7e06e4d01f7908db. Includes Universal Equipment and the new-hull track-layering fix. [Release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-99) Â· [Build 98 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-98)
- Release validation passed 766 Android tests, 73 native screenshot tests, 36 Python tests and 70 protected source checks. Three opt-in tests were skipped. Run ID 20261211-122227-07bca6337ff14b97a6d4cf6cde35f007.
- The Build 98 updater discovered and downloaded version code 99. The public APK matched the pinned original certificate, package com.kreatonik.tessel.debug and SHA-256 6965cdcaa9ffae3cb85823ff7a638ef476adb617718dfe885f646c94073f3228. The three release companion assets matched local copies. Physical-phone installation remains a device check.

## R2 update

Baseline was Experimental 99 from `409fa92`. Android source is on `feature/arsenal-mvp`.

| ID | Delivered |
| --- | --- |
| UI-01 | Restored the historical Stats tiles with tank-specific values. Native checks exercise all 33 tanks in compact and wide landscape. |
| SHOP-01 | General and six targeted families share the same vertically scrolling crate view and atomic purchase receipt. Each family offers Gold and Gems in quantities one and ten. |
| SHOP-02 | Gear Offers presents eight positions in two rows of four and retains sold state, inspection and refresh behavior. |
| SKILL-01 | The original solo tree now offers direct resistance, pickup efficiency and drone speed. Existing Reserve purchases retain their effect and spend; legacy solo stock is refreshed free when stale. Existing checkpoint byte fixtures and co-op widths are covered. |
| RUN-01 | Glass Cannon, Pursuit Drill and Heavy Hull use the solo stage decision screen, with a choice to skip. Stage restart carries the selected contract and Gold shares the stage receipt. Co-op contracts await peer capability negotiation and disconnect/rejoin validation. |
| AI-01 | Commander, Regenerator and Support extend the existing elite roles in solo. Support scans use the existing spatial grid and bounded healing. The existing co-op role encoding is preserved. |
| COMBAT-01 | Added distinctive critical and low-hull cues and adjustable impact shake using the existing native feedback pipeline. Dense-wave frame pacing and controller/UI feedback still need device playtesting. |
| SIZE-01 | Added APK ZIP size reporting and an opt-in R8/resource shrink candidate. Build 99 was 19,283,970 bytes, of which compressed DEX accounted for 18,005,498 and bundled assets for 17,090. |
| CONTENT-01 | Equipment visuals, gameplay rules, local shop and balance remain packaged with Android. |
| ONLINE-01 | Home opens the Rankings screen. The v0.2 fixture reader accepts test/unrewarded data only. The app shows unavailable without configuration. Live identity changes, score submissions and payouts depend on Hermes confirming the service, auth scope and verified scoring. See [the v0.2 handoff](IDENTITY-RANKINGS-CONTRACT-V0.2.md). |

The crate simulation evaluated 20,160 native loot purchases, covering all 28 choices with 720 cases per choice. Evidence is under `Builds/Balance/r2-category-crates`.

The campaign comparison used 1,584 paired runs per build across 33 tanks, four difficulties, six drivers and two spending policies with seed `20261210`. Spending runs had median stages `9 / 8 / 7 / 2` on Build 99 and `9 / 8 / 8 / 2` on R2. Impossible boss clears changed from 61 to 57 with spending and from 34 to 30 without spending, each out of 198 runs. Its spending cohort's median per-run p95 simulation step was 0.023 ms on Build 99 and 0.025 ms on R2. These are JVM simulation measurements. Device rendering and dense-wave frame pacing remain to be checked. Raw rows and cohort summaries are under `Builds/Balance/r2-baseline`, `Builds/Balance/r2-candidate-final` and `Builds/Balance/r2-comparison.json`.

Build 99 APK Analyzer attributed 8,506,690 defined-code bytes to AndroidX (including 5,377,067 Compose bytes), 6,126,023 to Google Play services and 2,681,675 to TESSEL code. These are APK Analyzer package totals, separate from compressed archive measurements. No dependency or supported SDK was removed. The local bundle boundary permits identity, rankings and rewards metadata only.

## Experimental Build 100

- Published from source `1ea82bcce6d52e2a7f304dff25b11fd9b6185b20` with version code 100, package `com.kreatonik.tessel.debug` and the permanent TESSEL test certificate. [GitHub release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) Â· [APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-100.apk) Â· [Build 99 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-99)
- Final release gate passed 780 Android regression tests, 75 native screenshot tests and 36 Python tests. Three opt-in Android balance tests were skipped. The regression included the frozen relay, Build 71 and 99 checkpoint fixtures, the 28 crate purchases and crash recovery.
- Run ID `20261211-154910-5018951c262d49c6b1545458d020a8a2` connects `Builds/Validation`, `Builds/Logs` and 323 PNGs under `Builds/Previews`. See `r4-stats-tiles` and `r4-account` for compact and wide native captures. Package size is 19,316,738 bytes.
- The Build 99 updater parser found Build 100 from the public endpoint. The downloaded APK matched the signed local APK, original certificate and SHA-256 `82f685caaf1aa63e5a86f121d8762433e66b77436fa30122dfb9f4119bdb7b13`. The three public companion assets matched local copies.
- Physical phone in-place install and save resume, dense-wave frame pacing and two-phone multiplayer are still device checks. On Build 99, open Settings from Home, set Updates to Experimental, and select Check for Updates.
- The matched local Build 100 debug specimens were 19,257,384 bytes with standard packaging and 19,236,875 bytes with opt-in shrinking. The 20,509-byte reduction (0.11%) did not warrant changing the public variant before device parity testing. The APK report and ads debug runtime dependency trace are under `Builds/Size-R2`. Installed size and Play device-split AAB estimates remain unmeasured.

## Arena staging and one-slot progression

- One Shop purchase fills one rank at every supported campaign rarity. Build 100's actual five-rank Legendary fixture retains all ranks, coins spent and stored power. The host remains authoritative in co-op. A mixed-version guest reflects the older host's quote and quantity. The existing game wire is preserved.
- The solo tree retains its layout and total slot capacity. Repeatable ranks unlock through stage 46, with the next unlock shown in the inspector. New solo repeatable ranks use the master JSON's 110/135/170/215/250 percent strength curve. [Paired balance and boss report](balance/ONE-SLOT-PROGRESSION.md)
- Solo boss HP now depends on boss identity, stage and difficulty. The patch preserves encounter mechanics, scripted escorts and co-op HP.
- Android uses the Hermes Arena `ab33134` staging contract and existing Accounts bearer for its server-issued public player ID, unique profile creation, filtered test standings, previous results and reward status. The signed candidate defaults to an unconfigured endpoint. Fixture UI includes compact and wide native captures for standings, previous competition, unconfigured mode, disabled rewards and player ID copying. [Exact Hermes requirements](HERMES-RANKINGS-HANDOFF.md)
- Reward claim and ranked submission remain disconnected from the game. A future verified receipt can be applied atomically with bundled crate grants in the ledger. Local tests cover replay after reopen, concurrent attempts, failed disk write and rejection of unverified, foreign, or Developer Mode claims. The optional receipt section is only written for a successfully applied verified entitlement, which staging cannot deliver.
- Experimental Build 100 remains on the public updater. Publication of Build 101 awaits separate authorization and staging acceptance.
- Signed local candidate 101 from source `a211434015a26c58d5cdf440e7fc0739c1cc4137` with the original TESSEL test certificate and package `com.kreatonik.tessel.debug`. APK SHA-256 `dbd6f09017f0a41f65729f61f88de54b9c9fb3990783293bbfb12e6b2f466993`. The candidate, updater metadata, checksum and changelog are under `Builds/Releases/experimental-101`.
- Release gate passed 801 Android regression tests, with 3 opt-in tests skipped, 77 native screenshot tests, 36 Python tests and the 70-file protection check. Run `20261211-213724-74a64c2d956e4455895b0f45c757442b` links logs, Android XML and 333 PNGs in the matching output directories. Ten R4 Arena PNGs are under `r4-arena`.
- Device checks pending are in-place install and save resume, long-run campaign feel, and Google sign-in/recovery against the approved staging route. The Unix Hermes backend suite could not be independently run on the Windows host. The Android captured-fixture and mock tests passed.

## Pre-beta source checkpoint

- Added the consent-gated pre-beta reset, fixed legacy paint and ability priority, made Garage fit all 13 slots, added equipped class previews and common ability symbols, and removed obsolete production Garage, Shop, Rewards and Fusion paths.
- Added developer bulk crate batches and the independent directional ram. Current Android multiplayer uses the expanded tree, per-seat equipment and personal contracts with an explicit compatibility boundary. Server code and relay routing remain unchanged. [Multiplayer evidence](PRE-BETA-MULTIPLAYER.md) Â· [Paired Rammer runs](balance/PRE-BETA-RAM.md)
- Build 102 source `da99b0f89abd112d781820efefa0d265e84057ef` passed 813 Android tests, 75 native screenshots and 36 Python tests. Three opt-in tests were skipped. Equivalent debug package size is 19,308,690 bytes. [Reset, purge, APK and validation evidence](PRE-BETA-VERIFICATION.md)
- The owner approved the seven reviewed Android Wire 40 pins. The Ubuntu and relay pins were preserved. Experimental Build 102 is live from `d5905e0fb2d039197eceff207139f6aaad493ecf` with the original signer, version code 102, and a 19,329,147-byte signed APK. The Build 100 updater parser discovered it and verified the downloaded asset. [Active release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) · [Build 100 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-prebeta-build100-rollback)
- The release rerun passed 813 Android tests, 75 native screenshot tests and 36 Python tests with three opt-in tests skipped. Run `20261211-230641-ac8991dd5ea0452eb11fc4111cf12ce5` produced 331 native screenshots. Physical in-place update and two-phone multiplayer remain open. [Release evidence](PRE-BETA-VERIFICATION.md#published-experimental-build-102)

## Experimental Build 103 startup hotfix

- Reproduced the exact signed Build 102 startup crash on a Galaxy A56 running Android 16. AndroidX Startup's WorkManager initializer failed in Room before `MainActivity`. Build 102 R8 removed `androidx.work.impl.WorkDatabase_Impl`'s public no-argument constructor, which Room invokes reflectively. DEX inspection confirmed the constructor missing in Build 102 and present in Build 103. The optimized debug and release profiles now keep that generated constructor. The one-time reset and game protocol code were untouched.
- Build `e86865934c07cac69a4a8e60dbd279b6ec0a891b` passed 814 Android tests, 75 native screenshot tests, 36 Python tests and 70 integrity pins. Three opt-in tests were skipped. Run `20261212-085309-b03e4062153141d5a6144b4b8dab5845` contains XML, release logs and 331 native screenshots. Local evidence includes `Builds/Logs/Build102-tessel-only-crash.log` and the Build 102 and 103 WorkDatabase DEX class listings.
- The original-signed `com.kreatonik.tessel.debug` APK installed over Build 102 with `adb install -r`, retaining the exact legacy ledger before consent. The tester accepted the pre-existing pre-beta reset. Home opened after cold restart with the epoch still complete. On the phone, Garage and all presets, the Workshop and Forge panel, Shop, the solo setup, a solo battle HUD and the co-op entry surface all opened. A separate phone run cold-started Home, entered solo battle and cold-started Home again in airplane mode with Wi-Fi off. Actual two-phone sessions, fresh signed installation on a second device, and a direct physical update from Build 100 remain open.
- Build 103 is live and preserves the original signing identity and package. Its signed APK is 9,711,739 bytes. Public SHA-256 `54cbd9029cafee2de057c30e10d333ff4a340a85c477e22e70df00775085c021`. The Build 100 updater parser resolved it and verified the downloaded APK and all companion assets. [APK](https://github.com/alphasniper25/Tessel/releases/download/tessel-test-experimental/TESSEL-test-experimental-103.apk) · [Release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) · [Build 100 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-prebeta-build100-rollback)

## Rammer regeneration and Workshop candidate 104

- Rammer now scales native HP regeneration with recovery ranks and gear, with one hull point every 54 ticks at maximum investment. Adaptive Stats reports HP/s. The independent shield, ram attack geometry, damage and knockback use the existing paths. The 1,008 matched fights per variant included all seven melee classes, nine gear profiles and four difficulties. Optimized late-game realized recovery increased from 0.30 to 1.09 HP/s. Endurance wins per 63 runs moved Easy 41 to 44, Normal 6 to 37, Hard 10 to 40 and Impossible 0 to 0. [Paired balance report](balance/RAMMER-REGENERATION.md)
- The Forge uses one ledger commit for reroll costs and destruction. Destroyed gear grants no salvage, and every preset and favorite drops the ID. Body loss releases unsupported parts to inventory. Previously broken gear migrates to repairable cracked gear in the existing inventory, preserving its modifiers, identity and assignments. The existing pre-beta reset marker and save formats remain in place.
- Bulk dismantle reviews all eligible inventory and confirms an atomically revalidated Gold and Gem payout. Favorites and all three saved presets are protected. Equipped filtering includes all saved presets. Native tests cover sale retry, disk obstruction, competing state changes and zero payouts for test items. Class rewards draw current run equipment through the native renderer with all 33 class geometries covered across the reward and Basic fixtures.
- Integrated run `20261212-090520-744d58e9663847c9bfe4eeb978a87695` passed 821 Android tests, 78 native screenshot tests, 36 Python tests and all 70 integrity pins. Three opt-in tests were skipped. The matching `Builds/Logs`, `Builds/Validation` and `Builds/Previews` reports contain 339 PNGs including `r4-account/compact/workshop-equipped.png`, `r4-account/wide/workshop-dismantle-review.png` and `milestone-b-classes`.
- Local signed APK `Builds/Releases/experimental-104/TESSEL-test-experimental-104.apk` is 9,728,123 bytes. SHA-256 `f0e66a85c6c8ee8e87ddfdc3870a60839fd6aa2478ce4991bf33a94168b0dd28`. Tested worktree source `af143fd2ae7ae7779b4d8230f83a06c140cb99d6` and integrated branch `03396c8f7219252ef082ba6ae289934b4ab4a361` have identical `app`/`tools` trees. Original signer, package and version code were verified. Physical testing for this candidate and live two-peer testing remain open. Build 103 serves the Experimental updater while publication approval for 104 is pending.

## Experimental Build 105 skill tree rework

- Published from `c1bdb4540a18c955939c76ccfef9f019e8720adf` on `feature/arsenal-mvp`, including the Build 104 fixes. The full class baseline tree, equipment affinity extensions, rank promotions, achievement or Gem class unlocks, seven melee weapon roles and R5 Developer simulations are covered in [the release evidence](SKILL-TREE-REWORK.md).
- Verified the original certificate and Build 103 updater path with the public 9,744,507-byte APK. The release gate passed 840 Android tests, 78 screenshot tests and 38 Python tests. Three opt-in tests were skipped. [Experimental update](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) · [Build 103 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-103)

## Build 106 visual and campaign polish

- Circular tree and live three-offer shop. Ownership uses the actual purchased rarity, promotions show both rarities, and unavailable offers show their price without obsolete locks. Campaign Luck and Free Reroll each cap at two ranks. The four public difficulty IDs and existing player save formats are retained.
- The shop rolls 45% Common, 27% Uncommon, 17% Rare, 8% Epic and 3% Legendary before Luck. Luck adds bounded weight to higher tiers. Campaign utility rank counts and free-reroll use survive resume. Prices scale with rank and promotion tier.
- Cosmetic-only shiny odds are 4% Epic, 8% Legendary and 12% Mythic. Shiny state uses the existing appearance field. The native renderer shares weapon feedback and reusable cosmetic shapes across gear and gameplay, with decorative quality controls. All melee classes receive normal projectile hull hits. The four centered melee forms also receive swept outer-shell hits.
- Developer Options adds exact-quantity playtest crate grants, an Impossible-based Cataclysm prototype and opt-in local runs. Telemetry files and preferences are excluded from Android backup and device transfer. Exports are explicit. See [telemetry workflow](TELEMETRY.md).
- Matched Balance Lab seed `1061903` covered all 33 frames and four difficulties. Build 105 had 21 victories, 87 defeats and 24 timeouts over 8,169,714 engine ticks. The candidate had 20 victories, 87 defeats and 25 timeouts over 8,263,743 ticks. At stages 6 and 20 the candidate had at least one affordable offer in all 103 and 60 visits respectively, with zero exhausted visits. Independent seed `1068821` completed 1,000 economic rehearsals in 55.92 seconds, with zero exhausted visits at sampled stages. The holdout rehearsals use modeled income and zero combat ticks.
- Mixed-build native loopbacks passed in both directions. A Build 106 host applies the corrected hit and replicates HP to Build 105 guests. A Build 105 host keeps its original hit behavior with Build 106 guests. Only the two authorized Android session hashes were updated. The 70-file integrity gate passed.
- [Build 105 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-105) retains the original APK and release assets.
- Across the matched campaign sample, Legendary rank purchases rose from 205/9,269 (2.21%) to 727/9,477 (7.67%). These are purchase outcomes, which include purchase strategy and Luck. Mean campaign stage moved from 24.03 to 23.98. Mean coin spend moved from 5,714.11 to 4,485.70 and mean paid reroll spend from 84.05 to 15.12. Candidate and previous Impossible agents both recorded zero victories in 33 trials each (mean stage 4.12 versus 4.21). This does not establish human win rates.
- The melee validation used 504 trials per build (252 stage 1 starts and 252 stage 33 starts). Late first-boss clears moved from 61 to 59 on Easy, 38 to 33 on Normal, 13 to 13 on Hard, and 0 to 0 on Impossible. Early clears held at 63/63 on all difficulties. The new collision increased exposure most in late Fortress and Guardian trials. No accompanying offense, healing or shield retune was made.
- Opt-in telemetry passed two native JVM recorder tests and four importer tests. A desktop synthetic importer processed 20,000 events (4.15 MiB) in 0.905 seconds, with 26.96 MiB peak traced Python allocations on a separate instrumented pass.
- A six-pair Cataclysm pilot used the native engine, two seeds and a 7,200-tick cap per trial. All ended in death. Stage 18 survival differences were mixed and one Cataclysm Basic run reached stage 2. Cataclysm recorded 36 dodges against Impossible's 16 with the same 20-tick dash warning. This pilot does not establish that the prototype is harder.
- Native compact and wide captures cover the circular tree, affordability, Luck and promotion. The weapon sheet includes all six shiny families, seven barrel looks, and four saw states. Open `Builds/Validation/Build106-Tree-previews` in the workspace.
- Source under validation: `85aee106b4a76d7a874e17f904c4fd26539d5e88`. Full gate: 855 Android passes, 3 skipped, 42 Python passes, 82 native screenshot tests, and 348 PNGs. The final regression XML and previews use run ID `20261212-124526-34cdac651fa74bb1adca683d08e69621` in `Builds/Validation` and `Builds/Previews` respectively.
- [Experimental Build 106](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) was published from source `85aee106b4a76d7a874e17f904c4fd26539d5e88`. Its signed APK is 9,810,043 bytes. The downloaded APK matched SHA-256 `7de03fd38e3532f97461e0af592329f1d01f7431273e06fe181ceb0769e58f66`, version code 106, package `com.kreatonik.tessel.debug`, and the Build 105 certificate. The production updater parser discovered 106 from 105 and ignored it when already on 106. The optimized APK contains the WorkManager constructor needed at startup.
- Physical-device installation, on-device telemetry export and overhead, and two-phone LAN or live-relay play remain unverified. ADB saw no phone. The QA emulator did not boot. No app data was cleared.


## Solo skill tree progression correction

- The three random slots now offer new solo nodes only. Direct promotions replace the selected owned node's strength and leave the offer shelf intact. Owned ranks retain their positions across save and resume. Build 106 checkpoints continue to load, with old solo promotion cards replaced by new-node offers.
- The manual path ends at Legendary. Solo random offers have a separate 1% Mythic roll, drawn from the Common weight. Luck and gear retain their existing influence on other tiers and cannot promote an owned rank to Mythic. Co-op retains its existing offer policy and network format.
- The inspector uses 28% of the landscape workspace. It shows the current and next rank strengths, price, affordability and maximum rank state. Direct promotions remain available when no new nodes are eligible.
- Stage-1 direct promotion prices start at 2.2 times their normal quote and taper to the standard quote at stage 25. In the first tuning comparison this reduced stage-1 promotions from 268 to 199 in the same 120 store visits. The final native candidate recorded 201.
- The matched Balance Lab sample used seed `1061903` and 132 scenarios per build across 33 classes and four difficulties. Build 106 recorded 24 wins, 85 defeats and 23 timeouts. The candidate recorded 28 wins, 60 defeats and 44 timeouts. Both Impossible samples ended with 33 defeats. The candidate bought 11,853 new ranks and 16,090 promotions. 129 purchases were Mythic (1.09% of new ranks).
- Among 30 candidate stage-49 store visits, Legendary or Mythic made up 66.7% of recorded owned nodes on average and 97.3% at the highest. Stage-49 mean DPS among arriving bots was 7,232 versus 2,182 for 25 baseline visits. These are surviving synthetic builds. The larger late power increase still needs human playtesting. Neither case ran out of all progression at stages 6 or 20.
- The native matched reports, individual shop measurements and independent economic holdout are in `Builds/Validation/ProgressionCorrection`. The current public Experimental release is Build 106.
- Final validation passed 858 Android tests (3 skipped), 42 Python tests and 84 native screenshot tests. The independent holdout covered 528 economy rehearsals. Regression XML and compact and wide previews use run ID `20261212-130935-4ce41cd6c23e454691038302890b8032`.


## Experimental Build 107 circular tree release

- Source `760eb6d3a09fabb3c57dac26a6daae97c48550e9` adds compact serpentine clusters and curved entrances to the existing circular tree. Equipment increases the angular space available to its lanes. Compact and wide native previews cover empty, mixed-rarity, balanced Mythic, and concentrated 13-slot Mythic gear. The concentrated Rammer fixture fits all 78 additional ranks.
- The geometry tests cover every frame and check concentrated affinities across the projectile, drone, and melee families. Rerolls leave the layout fixed. The same transform governs rendering, pan, pinch zoom, and hit testing.
- Gameplay, saves, telemetry, equipment, and multiplayer code carry forward at the existing checkpoints. The deterministic Balance Lab run matched the previous checkpoint byte-for-byte in both campaign and shop CSVs across 132 cases. Outcomes were 28 wins, 60 defeats, and 44 timeouts over 9,751,066 engine ticks.
- 858 Android tests and 42 Python tests passed. Three optional Android audits were skipped. Release-run artifacts use ID `20261212-132914-d35c0fd4509f44f9878dbb7b15140fd9`.
- [Build 106 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-106) preserves the prior APK and matching release assets.
- All 86 native screenshot tests passed. The signed 9,826,427-byte APK upgraded a Galaxy A56 in place from 106, reached Home with its existing profile and equipped tank, and preserved the completed progression epoch.
- [Experimental Build 107](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) uses the original package and pinned signing certificate. The staged GitHub download matched the local SHA-256 before switching the updater. The native updater then discovered 107 from 106 and downloaded the public APK with SHA-256 `d38f017b5049e487289ff201c6360e05c6c9e726bcff68457d965e544703dc30`.
- Two-phone multiplayer and on-device telemetry export and performance remain unverified in this release.


## Experimental Build 108 spiderweb tree and solo offers

- Source `459af1a5494bf1df36283eb8e1cabfb81e6c88e6` fits real ranks on a shared hex lattice with short straight links and dedicated clearance for the inner category headings. Group connectors are faint. The first ranks are approximately 52 world units from the hub, with 24-unit node diameters and 24-unit maximum visual radii. Neighboring centers are at least 49 units apart. The compact Build 107 and 108 +48 screenshots use the same 179-rank fixture and fitted viewport. Other native fixtures cover empty, mixed-rarity, balanced Mythic and concentrated Mythic loadouts.
- The private Build 107 phone checkpoint is a native checkpoint inside the solo slot wrapper. It restored at Stage 14 on Hard with 4,387 coins, zero offers, and two free rerolls. Build 107 had zero eligible new ranks. The candidate restored the same state, exposed 62 eligible ranks, and filled all three slots with a free reroll on the disposable copy. The timestamped original remains private on the PC.
- Solo new ranks and rerolls now use effective capacity and class compatibility without stage rank gates. Direct promotions still cap at Legendary, Mythic remains random-only, and the per-shop free-reroll allowance is consumed by use. The multiplayer offer policy and network formats are preserved. Shop journals now include eligible lanes, reroll availability, and affordable promotions. The phone did not have a telemetry directory, so no recorded gameplay history was available for import or calibration.
- Two 528-case economy screens used seed `1092247`. The chosen 2.8% rank coefficient had 89.9 mean owned ranks at stage 20 versus 90.0 for 1.8%, with mean stage-shop spending of 272 versus 259 coins. Neither curve exhausted progression at stages 6 or 20. Both had 87 exhausted visits at stage 49. The chosen curve therefore keeps the higher mid-campaign price while preserving the number of ranks purchased in this screen.
- The matched native run used seed `1061903` across 132 cases. Build 107 recorded 28 wins, 60 defeats and 44 timeouts. The candidate recorded 27 wins, 65 defeats and 40 timeouts. It bought 12,316 ranks, including 152 Mythic ranks, and made 15,312 promotions. No candidate visits exhausted progression by stage 30. At stage 49, 7 of 28 visits were exhausted, and the most developed surviving case had 97.3% Legendary or Mythic among its recorded owned ranks.
- Twenty-four paired native Beyond Impossible probes crossed two seeds, Rammer, Guardian, Overlord and offensive/defensive Mythic builds at stages 18 and 28. Each run was capped at 10,800 ticks. All pilots died before the next shop. Mean survival was 29.6 versus 30.1 seconds at stage 18 and 12.8 versus 13.1 at stage 28 (Impossible versus Cataclysm). The mixed results and missing phone journals did not support changing enemy tuning.
- The prior public APK and release assets are preserved at [Build 107 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-107).
- The matched candidate reran with separately counted paid and free rerolls. Across all visits it recorded 668 paid rerolls and 1,833 free rerolls. There were 858 Android test passes, three optional skips, 42 Python test passes, and 86 native screenshot test passes. The release validation run ID is `20261212-135915-890fe99d917e4e0b8bdedd756eb02090`.
- [Experimental Build 108](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) shipped as a 9,826,427-byte APK. The package and original signing certificate matched, and the staged download matched SHA-256 `f2fd56cc49ee5c08774fb5c357d33e1b55668daaf39e9c2b10017ad99dbe175e` before switching Experimental. The production updater parser discovered 108 from 107 and downloaded the verified public APK.
- The Galaxy A56 accepted the in-place update and launched the Build 108 activity. The completed progression marker survived. The secure lock screen prevented a foreground Home check. The original Stage 14 checkpoint was preserved privately and restored in the candidate test harness. The phone no longer had a solo save by the pre-install recheck, so a live resume of that specific campaign could not be verified. No campaign was advanced or reset during testing.
