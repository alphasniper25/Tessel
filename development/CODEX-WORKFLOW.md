# TESSEL local workflow

Start in the Game checkout. Load AGENTS.md and CURRENT.md, then open the part of PROJECT-MAP.md you need. Prior reports and design specs are lookup material. The old Build 90 instructions, including archived release approvals, remain in Git history.

## Delegate and integrate

One editor is usually fastest for a small fix. For independent tasks choose up to three workers. Send the exact paths, interface, acceptance check and allowed side effects. Keep recurring validators and release work with the coordinator. Read-only reviews can share a checkout. For simultaneous edits create each worktree at the same starting SHA under `$env:USERPROFILE/.codex/worktrees/<task>/Game`, attach it to the Desktop chat, and assign each worker a separate file set. Integrate their tested commits centrally and validate cross-module behavior in the main checkout. Serialize competing Gradle work on this host when sharing CPU and disk would cost more than it saves.

Focused role and tool configuration is project-local. See the [Codex subagent guide](https://learn.chatgpt.com/docs/agent-configuration/subagents) and [repository skill discovery](https://learn.chatgpt.com/docs/build-skills#where-codex-loads-local-skills).

## Choose the smallest useful check

| Work | Command from Game |
|---|---|
| Targeted regression | `.\tools\tessel.ps1 Fast -Tests '*ActualTestClass*' -ConfigurationCache` |
| Native screenshots only | `.\tools\tessel.ps1 Preview -Tests '*ScreenshotsArsenal*'` |
| Integration milestone | `.\tools\tessel.ps1 Validate -Screenshots -Python <python-with-account-dependencies>` |
| Verified signer preflight | `.\tools\tessel.ps1 SigningCheck -PreviousApk <signed-predecessor>` |

Use the checked-in wrapper and existing Gradle cache. Avoid clean builds and unnecessary dependency downloads. Batch related `rg` patterns and independent checks. Preserve full local failure logs and report the failing test, summary and path. On Windows the frozen fixture requires Git for Windows OpenSSL on PATH. The launcher finds it for Validate. Account fixtures need the isolated environment with `accounts/requirements.lock`. Studio or an attached phone is only needed for interactions the native fixtures cannot verify.

Carry forward repeatable compatibility evidence rather than re-auditing unrelated systems. For save changes run the old-reader and interrupted-write fixtures. For multiplayer run host/client tests and the frozen localhost relay. The protected contract remains Build 54 relay tree, TLS endpoint `https://tessel.keko.win/tessel`, relay 2, outer routing 36 and Android wire 39. The account and solo formats have Build 91 wrappers around older payloads. Treat those wrappers and the prior readers as part of the save contract.

## Preview and deployment paths

Host previews use Robolectric and the existing renderer and require no APK build. Preview checks the generated balance bindings before Gradle so viewing a screenshot leaves tracked data alone. On a device with a future test build containing PreviewActivity, leave the game at Home before using `tools/tessel.ps1 OpenPreview -Route market`. Launching a preview backgrounds the normal Android activity, so an active run would receive its normal pause event. The separate debug task supports equipment, Forge, market, challenges, lab, upgrades and boss. Release Build 91 predates that entry point.

Keep deployment separate from compilation and previews. An authorized device install can reuse an existing signed APK through Deploy, which verifies the permanent test signer and installs with `adb install -r`. ADB supports optional fast deploy and incremental installation. Incremental installation needs the matching signature sidecar and supported hardware. The test release pipeline intentionally ships one self-contained APK. Keep the verified normal install path pending a device benchmark. [Android APK Signature Scheme v4](https://source.android.com/docs/security/features/apksigning/v4)

## Balance iteration

In Developer Options under Combat, Enemy AI rehearsal runs the selected enemy in a disposable arena with natural waves off. Select a difficulty and optionally draw the AI overlay. A Zero-upgrade campaign uses natural waves and blocks cards, healing, rerolls and boss upgrades for that run. Open Diagnostics during the rehearsal for target, dodge, hit and tactical CPU counters. Android frame pacing and CPU timings still need target-device measurement.

`app/src/main/assets/balance/data.json` is the input. `tools/balance/generate.py` validates the schema and rewrites generated bindings only when content changes. Run `--check` and the balance unit tests for small edits. Consult the simulation guide for seeded comparisons. The generated engine uses Kotlin constants that are compiled into call sites. In-process hot reload would need an alternate parameter path, validation, and session snapshot rules to avoid drift across gameplay, saves and peers. Prefer the existing validated edit-and-incremental-compile loop. Keep any later reload experiment in disposable, development-only simulations.

Use the release skill only for the owner-authorized candidate. Sign locally, verify the package, original certificate and increasing version code, and compare the published SHA-256 metadata before distribution. The ordinary debug artifact is an intermediate. The tracker records current release evidence and the separated Desktop, CLI and Gradle measurements.
