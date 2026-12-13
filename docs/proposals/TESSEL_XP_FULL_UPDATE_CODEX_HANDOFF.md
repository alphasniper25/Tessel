# TESSEL — Full XP Rework Update + In-App Auto-Update — Codex Master Handoff

**Status:** USER APPROVED FULL REPLACEMENT UPDATE. Implement, validate, sign and publish the complete XP/Skill Table rework to the existing TESSEL Experimental update channel, replacing the currently offered experimental build. This is NOT a separate opt-in preview. Keep archives, old binaries and backups for recovery; do not corrupt player data. Do not equate native simulator success with Android integration.

## Exact context

- Repo: `alphasniper25/Tessel`. Check latest remote heads and local worktrees; do **not** assume the checked-in `main` branch holds Build 112 or newer work.
- Canonical living specification: `docs/proposals/TESSEL_XP_SKILL_TABLE_REWORK.md` on local `design/xp-skill-table` — reportedly contains R6 (`72c5926`) and R7 (`eacf0bf`) research appendices. GitHub copy may be behind. **Merge/reconcile; do not overwrite or lose those additions.**
- XP research: `research/xp-r5-native`, R6 and R7 native simulation branches. Read `R7-RESULTS-PACKAGE.zip` and `R7-DECISION-REPORT.md` before implementing. The zip is attached in ChatGPT and available for copying to local PC; local location in Documents/TESSEL/Private/R7-XP-Research.
- Observed R7: coin control 62/132 full-career wins; native-shop proxy 54/132; direct-SP milestone 17/132; direct-SP hybrid 20/132. On 48 matched Impossible Path cases, 18 coin wins, 4 native-shop proxy wins, 0 direct-SP wins. 1,204 native fights; 41 legacy save/co-op tests passed, but **Android XP save / reconnect / co-op behavior was not verified**.
- Existing updater: `platform/update/Updater.kt` and `TestReleaseChannel.kt`. It already checks GitHub tags `tessel-test-stable` and `tessel-test-experimental`, requires a matching `com.kreatonik.tessel.debug` package, pinned signing SHA-256, strictly higher `versionCode`, and exactly ONE correctly named APK asset per channel. Uses GitHub asset digest/size, verifies downloaded package + signer, then requests Android installation confirmation. The updater does not do silent background installs.

## Mission and release gates

Implement the **full production-intended XP Skill Table update** with the approved 50-stage progression, all 33 frames, 34 underlying upgrade IDs accounted for, gear-dependent caps, class-specific stats, and satisfying XP/level/SP presentation. This update replaces the active experimental coin-based gameplay with XP throughout the 50-stage campaign. Build the actual signed Android update, validate it thoroughly and publish to **the existing Experimental channel** if all required gates pass. Preserve a safe copy of the old APK and reversible migrations; do not corrupt or delete player data. Record known balancing limitations explicitly rather than hiding them.

### 1. Protect the current game and release identity

1. Inventory local/remote refs, latest experimental release/versionCode, signed APK SHA/certificate, current updater tag, and Build 112 co-op developer-equipment hotfix. Reconcile all code; **ensure generated equipment can enter co-op** while existing unranked reward restrictions remain intact.
2. Save work to a new feature branch (`feature/xp-playable-preview` or equivalent). No force-push, mass deletion, production server changes, key uploads or loss of current save files.
3. **Full update decision (supersedes any earlier preview-only language):** Publish the complete XP rework to the already-existing `tessel-test-experimental` channel, so phones on that channel discover a newer build through the built-in updater. Do not create a separate XP Preview channel, do not require a separate package, and do not leave the old coin/tree mechanics as the main UI. Maintain Stable independently. Carefully validate updater behavior, release metadata and the user's explicit replacement instruction. When a previously installed user is not on Experimental, explain how to select the channel.

4. Check the actual installed package and signing certificate (do not assume Build 112 lives in GitHub release history). Use the existing owner key locally, never in GitHub workflow secrets/logs/artifacts. Confirm its certificate matches the currently installed test APK exactly. Preserve the existing updater's signer allowlist unless the actual original certificate necessitates a carefully justified change.
5. A higher versionCode (verify maximum across channels/releases), correct APK filename `TESSEL-test-<channel>-<versionCode>.apk`, GitHub release prerelease flag, exactly ONE channel APK asset, uploaded digest and size, updater URL, and signed APK manifest identity are all mandatory. Preserve old signed release as rollback; Android cannot install lower versionCode over new one without special measures—document the safe rollback approach (forward-versioned compatible legacy-mode build or restored backup), never suggest clearing app data.

### 2. Implement core XP/SP correctly (not a graphical relabel)

- Run-only combat XP sourced from enemy and valid boss/stage rewards; fixed-point/int overflow safety, deterministic accounting, once-only reward settlement, multi-level grants. Keep account XP, Gold/Gems, missions, crates, Forge, player purchases completely separate.
- +1 SP per level by default; a subtle **top HUD XP bar**, unspent SP badge; opening in ~27–30s Normal is useful target, not a hardcoded guarantee. Boss XP once per actual clear, not a permanent account gift. Preserve gear EXPERIENCE and related XP-yield modifiers after auditing which currently apply to permanent vs run economies; do not double count.
- A compact no-scroll 12-card skill table with all relevant original 34 upgrade definitions faithfully mapped, including grouped sub-actions. Every available action displays current/max ranks, `N LEFT`, real next-rank effect, cost in SP, equipment cap contribution, disabled state reason. Native rank/gear caps and special class interpretations (Rammer shield, drone refill, cannon payload, etc.) must be retained. No in-run upgrade rarity UI, while **equivalent effective power** of old rarity/promotions must be addressed explicitly.
- **Critical R7 balancing warning:** direct SP was far too weak. Before attempting full release, implement a power-parity SP scheme: quality-equivalent stat effects, advanced ranks/promotions, effective healing, refunds on evolution, native purchase benefits, and sensible SP costs for major effects. Re-run matched 50-stage native fights versus coin control using the *actual* integrated rules. Do not paper over missing power with inflated XP, free DPS or test-only coin credits.
- Stage/shop saving, 31-lane co-op wire compatibility, checkpoint rollback, legacy purchase conversions, reconnection, simultaneous purchases and exact per-player XP credit must be implemented and integration tested. Prefer a versioned save/protocol plus reversible feature flag; never silently drop old levels or equipment. Existing solo/co-op saves must continue safely, or the new incompatible mode must be clearly isolated rather than auto-migrating irreversible user data.

### 3. Implement approved R4 premium UX changes as part of this update

- Profile name entry stays visible above Android IME keyboard; compact developer/profile view doesn't scroll at target landscape sizes; preserve all account buttons.
- Pause cannot overlap RTT, performance numbers, stage or XP readout. Use common safe areas, accessible tap targets, not just hiding numbers.
- Slightly closer configurable camera using existing `Full arena`/`Closer`/`Close` settings, without obstructing boss telegraphs; visibly bounded arena; attractive but low-overhead premium floor and button visuals. Test old and new graphics performance.
- Implement these as finished, responsive UX improvements and test them. If a critical visual change cannot be completed without harming gameplay, report it as an explicit release blocker rather than silently presenting the update as complete.

### 4. Local validation matrix and release readiness

- Compile full Android APK, targeted and full Gradle tests, balance generate/check, current protection exceptions only as strictly necessary.
- Native controls: matched 33 tank frames × 4 difficulties × meaningful gear tiers, with normal/XP specialist, at least enough paired complete careers to evaluate whether the direct-SP power deficit has narrowed. Record win/stage differences with uncertainty; Impossible Mythic must be playable but not guaranteed.
- Android instrumentation/manual tests: first XP pickup, level up, spend SP, equip/unequip items, evolution and refunded points, boss XP once, death/revive, 50-stage clear, reconnect, two-device co-op authoritative SP, old save reopen, rotate/resume, low-RAM. Install over existing signed build on test phone *without uninstalling*, verify progress, then test in-app update check and Android install confirmation on two devices.
- Check that the **Gold/Gem/crate/missions long-term economy is unchanged** and that repeated runs remain meaningful.
- If critical tests fail, **stop before publishing** and report exact blockers. Do not automatically ship a broken update simply to meet a release target. This does not revoke the owner’s approval to replace the entire experimental version once the release gates pass.

### 5. Produce files

- `TESSEL-test-experimental-<NEW_VERSION_CODE>.apk` (signed complete update; only label ready once validated)
- `XP-UPDATE-QA.md` (tests with pass/fail, initial/final signer cert fingerprints, APK package/version, co-op result, release eligibility)
- `XP-UPDATE-CHANGELOG.md` (player-facing new mechanics, experimental warnings and rollback policy)
- `XP-UPDATE-BALANCE.csv` and `XP-UPDATE-RESULTS.html` (native integrated balance)
- `XP-UPDATE-RELEASE.json` (release URL/tag, APK SHA256/size, versionCode and source commit; no secrets)
- Updated **same canonical** `TESSEL_XP_SKILL_TABLE_REWORK.md`, append new dated section, record what is implemented versus research/proposed/pending.
- Non-sensitive ZIP handoff for ChatGPT.

**Do the work autonomously on the PC.** Before publishing, verify updater acceptance against the public GitHub release metadata *and* installed APK. The user explicitly authorizes replacing the entire current Experimental build with the full XP rework when tests pass. Do not touch the separate Stable/production channel, live server or unapproved purchases. Preserve current Experimental APK and release metadata privately for recovery. No signing material may be committed or uploaded. Finish by returning the direct APK URL and exact update instructions; if you can't pass release gates, return the candidate and detailed blockers instead of claiming automatic update works.


## Release scope clarification — final user decision

- **The user explicitly rejected a preview-only rollout.** Ship the full working update to the existing Experimental channel, with the old coin/shop/tree progression replaced by XP/levels/SP/skill-table everywhere relevant to in-match gameplay.
- Long-term currencies (Gold/Gems), missions, equipment crates, forging and inventory **stay** and should still reward sustained play across many sessions.
- Keep all 50 stages and all 33 tank frames. Build full premium HUD/profile/camera/arena polish and no-scroll skill table per the living specification.
- The R7 direct-SP implementation is currently **not fit to ship unchanged** (17/132 and 20/132 wins vs 62/132 coin baseline). Codex must repair actual power parity with effects, promotions, purchase/quality conversions and healing; then repeat meaningful native and Android tests. Do not hide a missing feature as a renamed coin shop.
- Preserve save identity and signing certificate. Perform reversible, versioned migration, verify co-op synchronization and duplicate boss XP protection, and do not erase users’ progress. Test the build on both phones, including install-over-existing and updater flow.
- Publish the correctly named single APK asset to `tessel-test-experimental`, ensure prerelease metadata and GitHub asset digest are valid, and verify in-app detection and Android confirmation. Back up the old APK first.
- Preserve and append to the **same living specification** `docs/proposals/TESSEL_XP_SKILL_TABLE_REWORK.md`; reconcile the latest local R7 worktree before editing.
- If blocking QA fails, finish with an honest failed-release report and signed local artifact where safe rather than falsely claiming the update is live.