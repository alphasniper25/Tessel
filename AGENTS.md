# TESSEL | Current Codex workspace

Start here for Build 90 and the Arsenal MVP. Read development/CODEX-WORKFLOW.md and the owner's task. For the first session also read development/CODEX-FIRST-TASK.md and development/TESSEL-2.0-MVP.md. Treat historical build directions below as context. Old release approvals have expired. This file alone never starts work on a feature.

- Work locally on feature/arsenal-mvp. Respect existing edits. Keep native Kotlin, Compose, the geometric style, landscape layouts, saves and multiplayer. Reuse existing UI. Use the current source for version numbers and pricing.
- Preserve server/, accounts/, lobbies/, transport, TLS, Android game wire, signing identity, CI and deployment configuration. No live probes, server changes, APK assembly, signing, release, upload or push as part of setup or the first task. Keep secrets outside the project.
- Keep one editor for each change. Delegate independent checks only when useful. Use tessel_kotlin for Compose, tessel_game for simulation or performance, tessel_ui for layout or artwork, tessel_compat for protocol and saves, tessel_qa for tests and tessel_review for the diff. Use at most two specialists concurrently for a normal patch. If roles are unavailable, do the checks directly and say so.
- Run python -B tools/check_tessel.py before and after relevant work. Report what ran, what changed and any untested cases. Leave the historical tree and player entitlements in place until the replacement and migration are separately authorized.

## Archived development instructions and standing project conventions

# TESSEL fork development instructions

## Baseline and intent
- Source supplied by the project owner: Tessel 1.0.1 (versionCode 21), copyright David Steenvoorden, MIT. Preserve LICENSE and upstream attribution. Approved scope: three paid shop cards with refresh/locks, weighted class builds, personal progression, boss improvements and multiplayer improvements. See [historic release note](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/CHANGELOG-1.1.0-alpha.10.md) for what is implemented versus planned.
- Build on the native Android Kotlin/Compose game; do not rewrite or replace the engine unless explicitly requested.
- Work on one approved feature or coherent change set at a time. Preserve original ZIP separately. Maintain a changelog, test report and versioned source ZIP for every release candidate.

## Architecture
- `app/src/main/kotlin/dev/david/tessel/core/content/`: definitions, IDs, balance, perks, enemies and upgrades.
- `core/sim/`: deterministic 60 Hz simulation, combat, pools, enemy logic, stages, shop, checkpoints and duels.
- `core/net/`: wire protocol, host/client sessions, direct transport and prediction.
- `core/stats/`: run history, scores, achievements. `platform/store/`: Android persistence.
- `platform/game/`: game view, renderer, HUD and lifecycle. `platform/net/`: local multiplayer lobby and transport.
- `ui/screens/`: Compose menus, tutorial, shop, stats, settings and other screens.
- `platform/update/Updater.kt`: upstream GitHub updater (do not direct fork users to upstream releases).

## Compatibility and release gates
- The upstream auto-updater is disabled. Fork application ID, Nearby service ID and NFC AID are distinct; the Kotlin namespace is unchanged. Before production releases, configure stable owner-controlled signing and enable only the owner-controlled update channel. The Kotlin namespace may stay unchanged initially. Keep private signing credentials outside git and Drive source ZIPs. Do not publish under the original developer's identity.
- Stable upgrade/enemy/perk numeric IDs are serialized; append rather than reorder. Check checkpoint FORMAT=7, ledger FORMAT=1, and Wire.VERSION=24 before making compatibility changes. Migrate or explicitly reject incompatible saves and peers. Cover both host and client in every new gameplay feature. Preserve solo play, team play, duels, touch and controller input.
- Use existing fixed-step simulation, pooled objects and deterministic RNG. Avoid allocations or blocking in per-frame loops; do not add unrequested cloud accounts or external services.
- Default workflow: source updates only. The owner explicitly authorized a debug test APK for alpha.3. Run `gradlew.bat testDebugUnitTest` (or `./gradlew testDebugUnitTest`) when the pinned SDK/toolchain are available, plus focused standalone JVM checks; build `assembleDebug` only when explicitly requested. Do not invoke assembleRelease, distApk or publish releases without approval. Do not claim APK readiness from JVM-only tests.
- For any requested feature: identify affected files, add or adjust focused tests, run the regression suite, record test outputs and limitations, then update changelog. Keep unrelated behavior unchanged. No release without actual build and signing review.

## Alpha.4 visual constraints
- Exactly three paid shop slots; never add a fourth. Preserve the original flat, faceted geometric 2D style. No 3D assets, new arena obstacles or glow-heavy redesign.
- Use GarageCatalog and TankArt for reusable cosmetic parts and previews. Cosmetics never change physics, stats, weapons or collision. Credit balance is derived from completed-run ledger totals, minus owned cosmetic prices; no run coin conversion. IDs and per-slot wire order append only.
- Viewport zoom is local rendering only. Preserve all-player readiness, NFC, direct Wi-Fi and compressed snapshots. Save FORMAT=7 reads older saves; peers use Wire.VERSION=24.

## Permanent test APK signing — mandatory distribution gate
- The original alpha.3 CI debug signing key was ephemeral and is not recoverable from the APK. The initial alpha.4 CI artifact likewise uses a different ephemeral key. Do not redistribute those as update-compatible packages.
- The user-approved permanent TEST signing identity for `com.kreatonik.tessel.debug` is certificate SHA-256 `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`. The owner retains the encrypted keystore and recovery password in private storage. Do not commit keys/passwords or add them to public Actions artifacts, logs, or source archives. Never create a replacement key silently.
- For every explicitly requested APK, build using Gradle, then sign the test APK with this same private key using official Android apksigner. Verify signature, match the pinned certificate fingerprint, confirm the package ID is unchanged and versionCode increases relative to the distributed predecessor, record the APK SHA-256, and only then hand it to the owner. If any gate fails, report the failure instead of distributing. CI's ordinary debug APK is an intermediate artifact only, not the signed handoff. Signing occurs locally with private key access, not in the current GitHub workflow.
- Users who installed an older ephemeral-key build need a one-time migration: back up and verify private app data with ADB run-as before any uninstall; restore it after installing the stable-key APK. Never claim an in-place update from a mismatched signer. Maintain backward-readable save formats. Actual phone migration has not yet been verified.
- Use a separate production signing identity for any future public release.

## Alpha.6 balance
- Preserve serialized RAM ordinal (displayed as Rapid); no innate retaliation. Stage reward uses only per-stage deltas, credited once at shop entry. No extra reward when restoring a checkpoint. Arena 1920 × 864; Wire.VERSION=18, checkpoint remains 6. Preserve permanent test signing.

## Alpha.7 evolution and campaign constraints
- User explicitly requested source-only development for this candidate: no APK assembly, signing, or publishing. Android unit testing is permitted without APK assembly.
- Exactly three paid shop slots remain. Evolution selection is a separate free boss reward; four initial branches plus Stay Basic are valid at stage 5. Keep stable serialized evolution and upgrade IDs.
- TankEvolution and CampaignScaling are the content templates; use them for new branches and balancing. Multishot and Velocity IDs are legacy-only in new shop offers. Preserve paid legacy levels until evolution conversion.
- Keep 25-second ordinary waves, four-second cleanup, pooled entities, compact snapshots, status timers, and bounded CoreHazards pool. The protocol enemy type field has reached 32 types; widen it and bump the wire version before appending more.
- Use HeadlessMonth.kt and EvolutionHazardsSmoke.kt for reproducible simulation. Synthetic agents are not humans; report actual session counts, not planned 30,000-session capacity. Do not equate headless performance with device FPS.

## Alpha.9 beta
- Arsenal is the selected balance configuration: exactly +12% Twin and +18% Machine Gun frame damage relative to alpha.8. No Access boss reductions. Keep checkpoint FORMAT=7, peer protocol 23; test APK versionCode 30. Owner explicitly requested one permanently signed APK for this candidate.
- Do not distribute CI temporary-key APK. Verify the pinned signing fingerprint, package and version code on the actual deliverable.

## Alpha.10 physical drones
- DroneSpec and DroneWing own all friendly drone limits; maximum eight live units per player, fixed slots, host-authoritative contact, serial respawn from reload, no drone bullet emission. Preserve bounded snapshots and checkpoint FORMAT=7. Both multiplayer peers need wire 24. Camera follows local player; default 1.60, close 1.85, full arena 1.0. No automatic difficulty changes based on player skill. Alpha.9 Arsenal other frame values remain. Source-only work unless APK explicitly requested.

## Alpha.11 progression and camera
- Skill IDs 10–18 are appended perk bits; original boss perks remain 0–9. Skill points are earned at stages 7/13/19/26/32/38/44 and recovered from cleared-stage count on older saves; maximum seven points in a normal run. Three independent ranks per branch. No account grind, no new serialized field. Core theft excludes skill bits.
- Reserve upgrade IDs 20–22 are appended; available only from stage 15. Checkpoint FORMAT=7 uses its existing upgrade-count header; wire version 25 rejects old peers. Preserve three paid slots, locks, free/paid reroll accounting, and local camera only in multiplayer.
- Assemble only debug APK as an intermediate after unit tests pass; never deliver until pinned permanent test signer, package, monotonic versionCode and APK hash are independently verified.

## Alpha.12 — audio, codex and progression visibility
- Preserve the original geometric engine and existing save layout, with test application ID unchanged. VersionCode 33; Wire.VERSION 26 deliberately rejects mixed alpha.11/12 peers because drone balance and skill timing changed.
- First run skill point moves from stage 7 to 3; other six milestones unchanged. Old saves never lose a point. Existing mask, host validation and fixed three shop slots preserved. Show the full tree from home and every shop; pause allows inspection only. No account power grind.
- Codex filters and read-only previews use all actual frame definitions. CodexDemo is an isolated deterministic World with no persistence, scoring or networking; one preview at a time, loop after 480 ticks. Keep live camera separate.
- Original synthesized effects only, per-event priorities/rate limits, master volume and menu sound preference. No licensed music.
- Drone HP/caps unchanged. Invulnerable boss states excluded from contact; small provisional balance changes to reach, damage, speed and refill.
- Run full Android unit suite then assemble debug; permanent test signing must match the pinned original certificate and version/package check. Never expose private backup/password or publish the temporary CI APK.

## Alpha.13 — constellation tree (source only)
- Replace milestone skill prompts with an optional 60-node, six-sector connected graph. Run coins pay fixed prices, minimum cleared stage 3; stage gates and adjacency checked by the host. A player may branch or cross through six bridges, or skip all skill spending.
- Home skill map is preview-only; pause inspects current run; purchase only from the shop, never automatically open. Preserve boss evolutions/perks, three paid cards, locks, prior balance configuration except explicitly enumerated graph bonuses. Keep separate free/paid reroll counters.
- Stable graph IDs 0–59 and seat masks (long); migrate format 1–7 checkpoints to FORMAT=8, preserve legacy purchased ranks without charging coins, remove unclaimed old milestone prompts, carry remaining free refresh accounting. Wire.VERSION=27, action BUY_SKILL=13, host validates seat/readiness/purchase. Alpha.12 and 13 are not multiplayer-compatible. 
- Arsenal is the new displayed name for the existing tank/card/mission collection; preserve all 33 live previews and related filters. Main menu sequence Play, Play Together, Tank Garage, Skill Tree, Arsenal, Statistics, Settings.
- Owner explicitly requests NO APK for this candidate. Only testDebugUnitTest in source workflow; no assemble, sign, publish or release. VersionCode 34 reserved for future authorized build.

## Alpha.14 — final usability, rendering and defense (source only)
- Full-screen responsive run setup, fixed title/footer, scrollable content independent of the primary action; preserve all difficulties, starting frames, five save slots and confirmation behavior. Existing Arsenal live tank previews unchanged.
- PerformancePreset drives presentation only: Battery saver 30 FPS, Controlled 60 FPS, High quality display-native. Independent FPS/effects/audio/vibration overrides persisted; no enemy-count, simulation-rate, hitbox, difficulty or network-rate changes. RenderPacer gates canvas draws, never simulation/host pump. Native rate is a platform request, not guaranteed FPS.
- Drones remain capped at 8 per player. Idle guard can move toward incoming projectile on a bounded cadence; manual aim commands all drones. Swept first-contact interception consumes one drone HP; a later drone cannot block an earlier tank hit. Host decides projectile damage for drone pilots to avoid prediction race; ordinary remote player prediction retained. Wire 28.
- Append mission upgrade IDs 23–26 and mission bits 4–7; keep existing save FORMAT=8, ledger format, unlock-on-new-run behavior and 3 shop slots. Rarity and tank compatibility checked. Eight-bit rematch mask decoded unsigned. Add ledger-derived achievements only, no extra reward transaction.
- Source-only by owner instruction; versionCode 35, no assemble, signing or distribution. Record actual regression results and device-test limits.

## Alpha.15 — economy, profile and device-layout audit (source only)
- CampaignEconomy owns common price and pickup growth (1.075/1.065), interpolated stage reward anchors, difficulty payout factors and fixed graph pricing. Preserve existing wallets, spent-upgrade history, skill ownership and locked quotes; old high-denomination wallets may have temporary surplus. No migration that silently removes coins. Existing save FORMAT=8, wire 29. No dynamic difficulty adjustments.
- Keep tank stat definitions stable until matched audit data supports individual tuning. Compare all 33 frames at four difficulties with two controlled loadouts, and 33 stage-one campaigns per variant using identical seeds/policies. Controlled encounters and natural campaigns are distinct; record actual rows, not planned totals. Agent performance does not establish human balance.
- Garage append IDs 15–25 with original 32-bit mask and nibble encoding; cosmetic only. Profile uses existing local multiplayer name; Google sign-in and Google Play listing are placeholders, no cloud or identity credentials. Settings reachable through profile or pause.
- ScreenFit validates safe bounds, compact HUD and sticks without changing arena physics or personal camera. Validate multiple sizes and font scaling; do not claim perfect rendering on all phones from tests alone.
- Source only, versionCode 36; never assemble, sign, publish or generate APK without explicit request.

## Alpha.16 — interface-only discovery and portrait Arsenal
- Keep the alpha.15 gameplay economy, save FORMAT=8, protocol 29, tank stats, mission IDs and 60 skill IDs unchanged. Discovery is a pure view of each seat's skill mask: roots or neighbors of owned nodes are revealed, owned nodes filled, all other nodes anonymous silhouettes with no hit/inspect action. No new saved fields or currency.
- Skill map fills the screen; no persistent detail panel or duplicate title. Tap a revealed node for its exact current quote and effect; details close independently. Keep zoom, pan, fit, accessible actions and purchase authority.
- Arsenal alone requests sensor portrait, returns to sensor landscape on exit; existing manifest handles orientation/configuration changes, responsive wide layout fallback when Android ignores orientation. Single-column portrait list, consistent annotated tank diagram from actual base player formulas, no false weapon stats for drones/melee, automatic isolated eight-second previews with lifecycle stop. No real-game progress.
- Neutral skill-tree menu button and remove redundant center headings in collection/garage/settings/profile/stats/lobby. Keep navigational controls. Source only, versionCode 37, no APK until owner authorizes.

## Alpha.17 — account research, shop views, specialist abilities (authorized test APK)
- Keep Build 43 on its existing branch. Build 44 uses original three-card engine and 60-node run tree. The alternative ability rank map is presentation only, same stock and purchase transactions. Do not fork the economy. Perks remain separate cards. Permanent research uses separate account currency, only finished scored campaign runs award it. Same node IDs seed new campaigns, no duplicate bonuses. Do not award sandbox or PvP. Ledger v2 reads v1; optional checkpoint tail preserves starting research mask; checkpoint v8 remains readable, wire version 31. Append upgrade IDs 27–30, no reordering.
- Visible debug-only developer toggle; delete unused PIN keypad/access classes. Release UI and runtime sandbox gate depend on BuildConfig.DEBUG and release shrinking. No claim of production source removal until release DEX audit; do not distribute release or upload signing credentials. All APK signing remains local with the permanent test key.
- All-frame regeneration, specialist crit and cannon cards, shared stat forecasts, three drone modes, Prism optional auto aim, secret frame visual trim. Preserve damage and geometry of Build 43 Prism. Source and APK regression, native previews and permanent signer checks required.

## Alpha.18.2 — unified multiplayer and test relay (source only)
- Preserve Build 49 on test/alpha18-shop-polish. New branch test/alpha18.2-multiplayer, reserved build 50; no APK, release or signing unless separately authorized.
- Reuse existing native host simulation, wire 36, LobbyReady, Nearby direct link and NFC handoff. New TLS relay is private test transport only, not a server-authoritative game engine; no economy or account trust. On relay lock, no late joins; connection loss ends the locked room. Preserve local saved co-op and automatic NFC when enabled. Nearby requires both Bluetooth and Wi-Fi, toggles gate app use, not independent radio-only protocols.
- Shared AdaptiveMenu scales bounded Compose density for compact safe landscape; no arena physics or portrait Arsenal changes. Daily and shop currency glyphs use theme, with distinct amount colors. Test short layouts, preference persistence, native screenshots and relay framing. Server deployment must be owner-approved, TLS-verified and restricted to testers; see server/AGENTS.md. No live endpoint until deployed externally.

## Build 50 authorized reliability follow-up
Owner authorizes debug assembly after regression, screenshots, and relay tests. Relay v2 changes only server framing; do not alter game Wire 36, local Pipe, HostSession, ClientSession or 60 Hz simulation. Never discard an accepted frame containing unique events. Maintain pinned signing identity and package. Re-deploy matching Hermes relay v2. No live ads, billing or account sign-in.

## Alpha.18.3 — full-fit in-run tree (source only)
Preserve Build 50. Remove the in-run upgrade overview overlay and zoom/pan controls. Always fit the complete compatible rank graph to actual canvas dimensions, including inspector resize. Offers selects inspector without camera motion. Legacy camera state is ignored; graph geometry, rank gates, offers, purchases, heal/reroll, passives, stats and all network/game logic remain unchanged. No APK until separately authorized.

## Alpha.18.3 Build 51 continuation
Restore manual in-run upgrade camera controls, remove minimap, only viewport clipping. Unified permanent Gold/Gem tree and provisional balance. Preserve save IDs and existing ownership. Existing local transport unchanged. HTTP(S) URL optional WebSocket transport keeps relay v2/wire 36. Never bypass TLS verification; HTTP explicit debug/private testing only. Owner authorized next debug APK, gate on all tests and pinned permanent signing identity.

## Alpha.18.4 Build 52 — Self-signed HTTPS IP endpoint
Owner requests self-signed HTTPS on public IP, port 443 or explicit 433. Preserve Build 51, gameplay and local transport, wire 36 / relay 2. Add debug-only per-URL SHA-256 leaf fingerprint validation; check certificate validity and SAN, never a trust-all manager or silent downgrade. Ordinary CA validation when pin blank; clear pin on address change. Server instructions SELF_SIGNED.md. Owner requested APK; build only after all regression jobs, verify pinned permanent signer before distribution.

## Alpha.18.5 Build 53 — Logbook and layered passives
Owner authorizes APK. Keep Build 52 preserved. General passive tree retains 60 IDs; four repeatable Gold lanes, eight ranks per Gem-unlocked layer; no extra currency. Persist compact counters and discovery in ledger v5; read v1–4, retain ownership and currency. Practical bounds: one million ranks per lane, 255 effective universal stat-count steps; diminishing combat bonuses, no unlimited combat scaling. Tank research is gems only, per discovered frame and shared family, no general Gold prerequisite. Hide undiscovered names/art/details in Logbook; dev sandbox does not discover normal content. Developer test-wallet grants local debug only. Shooter rank-three license adds host-authoritative swept projectile interception, one stronger-shot block per friendly projectile. Keep ordinary local transport, server relay v2/wire 36 and server files unchanged; matching Build 53 phones recommended for changed balance and host-authoritative projectile rules. Run all validation gates and verify pinned permanent signer before APK distribution. No live server deployment or production billing.

## Alpha.18.6 / Build 54 phased work
Owner requested source-only development; no assembleDebug job, no signing, no APK release until explicitly requested again. Preserve immutable Build 53 and separate branch. See development/ROADMAP-ALPHA18.6.md. Phase 1 stability and developer controls first; future phases gated independently. Production server identity is the owner-provided pinned HTTPS URL, no trust-all or insecure fallback. Keep relay v2 and game wire 36 until a coordinated multiplayer protocol update is explicitly planned. Do not equate unit tests or synthetic RTT with real device performance. Keep local multiplayer transport and physics unchanged except agreed arena clear behavior, idle timing and reversible ready. Debug unlimited wallet is transient and never serialized as fake currency; test unlocks persist locally. No new purchases/ads/accounts for this phase.

## Alpha.18.6 tasks 5–6
Separate tank research and general progression. Preserve first four GeneralTrack ordinals, 60 SkillGraph IDs, original expansion IDs and v1–5 ledger reads; v6 appends three account-economy lanes. Keep ExpansionProfile wire/checkpoint length, game wire 36 and server files unchanged; new economy benefits apply to account only until coordinated balance decisions. All 33 tank roots stable, hidden unknown entries, Gem-only atomic root unlock with existing family prerequisite, progressively disclosed child nodes, bounded focus windows. Keep existing techniques and campaign evolution untouched; further specialized effects/ability duration and balance JSON are subsequent tasks. Source-only, no APK.

## Alpha.18.6 Task 7
Preserve original technique and expansion IDs, all 33 tank ordinals, ledger v6, fixed profile/checkpoint bytes, game wire 36 and server relay v2. New 96-rank ability chains and frame-local Gem mastery layers share existing compact counters; rank 3 interception remains, bounded 64 effective stat counts, 6000 timer tick limit. All updated peers must match Build 54 semantics; do not claim old-client compatibility beyond unchanged framing. Keep free Assault, cheap Focus/Guard; manual Focus directional. Prices, stat ceilings and duration curve provisional pending central JSON and playtest. No APK authorized.

## Alpha.18.7 / reserved Build 55 — tank-type tech tree
Owner requested a clearer tree organized by exact tank types, not classes. Preserve immutable Build 54 and use test/alpha18.7-tank-type-tree. Overview uses actual evolution lineage; detail shows spacious deterministic paths per frame, not family grouping. All ordinary roots may unlock with Gems without prior discovery, secret roots remain gated; this does not change run evolution, starting tanks, prices, ability values or profile bytes. Preserve legacy family/frame research and drone modes through secondary navigation. Balance JSON/generated config and server unchanged. Source-only, no APK until separately authorized.

## Next source-only development handoff: organic research and prestige
Read development/ORGANIC-RESEARCH-PRESTIGE-WORK-PLAN.md before further research-tree changes. Verified Build 55 baseline ec64e508159cf0e419c659cc04a2f29a2cb3bbfd; new source branch suggested test/alpha18.8-organic-research. Owner wants an actual continuous circular mesh, not stretched or outward-only lanes; a paid tank core, five initial individual types, actual descendant prerequisites, shared two-endpoint Gem bridge purchases, finite prestige replacing indefinite expansion, and Logbook optimization. Preserve all previously paid entitlements with explicit migration, current balance architecture and multiplayer compatibility. Proposed numeric prestige defaults require simulation and clear documentation; no automatic reset. Do not generate an APK or begin unrelated phases.

## Build 56 owner-authorized packaging follow-up
Owner requests a signed APK from GitHub Actions, after triangular drone visual polish. Preserve verified organic-research baseline f06ed000cfc291d758f3617128e8a116660bca69. Change only DroneArt and native preview coverage; no collision, movement, damage, radius, balance, serialization or server changes. Validate source, balance, native screenshots and relay before assembly. Package exact verified commit, sign outside GitHub with existing test certificate, verify package/version/signature and retain prior builds. Ledger v7 reads older formats; prior APKs cannot read v7, recommend pre-upgrade backup and matching updated phones. No server redeploy or unrelated changes.

## Alpha.18.9 / planned Build 57 Work handoff
Read development/PLAYTEST-POLISH-WORK-PLAN.md. Start from verified Build 56 a149e78d7415d1f0f001c3aa52e326c44a95d99f on test/alpha18.9-playtest-polish. Owner requests Work implementation, not an APK now. Extend the existing central research visual language, full-cycle general prestige and compact adaptive tank network with continuous backbone. Optional rewarded solo/co-op defeat continue: real test SDK/consent, provisional defeat before finalizing rewards, personal one-time revive under host authority, production SSV/config gated. Garage tap-to-equip, real cosmetic effects and four-hour Featured rotation, version-safe scalable inventory, named multi-slot host-local co-op saves, local friends/invite foundation and honest backend limits. Preserve v7 and older saves, stable IDs, original signer/package, server/TLS and gameplay. Do not deploy server, enable live ads/billing or silently break Wire 36/relay 2. Keep centralized JSON and reviewable source-only checkpoints. No APK until owner explicitly asks again.

## Additional Build 57 requirements
Sections J–O of development/PLAYTEST-POLISH-WORK-PLAN.md take priority: remove obsolete Cards/Missions and mission-gated upgrade access while retaining the actual skill-tree purchase engine and historical readers; Logbook Tanks/Enemies/Perks. Central home tank opens auto-equip garage, Rewards replaces Garage nav and Daily remains a shortcut to same rewards system. Add real Gold/Gem tasks/milestones, cohesive authored/licensed game-art and shared templates. Developer-only finite Buy All. Earn per-type gameplay XP; level 10 plus owned root qualifies for optional tank prestige, resetting only that frame's active mastery/XP while preserving permanent licenses, bridges and prior rewards. Exact-type root inspector shows real stats/XP. Preserve earlier sections A–H and Build 56; no APK or live deployment.

## Build 58 playtest recovery handoff
Read development/PLAYTEST-RECOVERY-BUILD58.md. Baseline signed Build 57 78d73c75d4fbc0da168b5dbf7c121e4c0ba8d2d3; branch test/alpha18.10-playtest-recovery; source-only. Owner reports actual missing continue option and boss/enemy reward/logbook progress, dislikes Build57 tank tree (2/10) and shop. Reproduce normal/debug eligibility and repair real event/receipt paths; add actual opt-in shop test ad. Redesign tank UX using developer/forum research, fewer buttons, clear exact-type stats/abilities/XP10 prestige and preserved purchases. Restore Build56 account shop visuals without reverting functionality; purchasable-only and bounded deterministic 4h cosmetic recipes. Google Credential Manager + separate Ubuntu staging account/social service, local and authenticated friends, no Firebase requirement, no Discord, no live deployment. Exact active credit "Kirigito Studios feat. PEKEKO", retain original attribution; News/Upcoming and Statistics in profile. Keep save/relay compatibility, typed balance JSON, no live ads/billing or APK until explicitly requested.

## Fixed multiplayer server contract

The owner identified alpha.18.6 Build 54 (`3314525e1e5e19fd4ab00d36c5cddf03ef7708e3`) as the working online baseline. Keep its server, gateway, deployment configuration, pinned endpoint and relay transport intact for future game updates. Put new gameplay state in Android snapshots and player actions. Use the Build 54 server in read-only compatibility tests. Do not deploy or restart the live service as part of a game patch.
