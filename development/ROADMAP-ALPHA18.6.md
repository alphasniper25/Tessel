# TESSEL Alpha.18.6 — phased development roadmap

[Build 57 progression, reward and service update](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build57/VERIFICATION.md). Earlier milestones and estimates below retain their original build context.

Baseline: Build 53 (cb18bb82c943d299e3e03c3d9ba833dafc1f6d2d). New development branch: test/alpha18.6-stability. Build 54 is reserved for source validation only. No APK until the owner explicitly requests one. All phases retain current saves, purchase IDs, local multiplayer performance, and self-signed HTTPS support wherever compatible.

## Phase 1 — stability, multiplayer usability, developer controls
Status: source implemented; regression validation pending at initial commit.
- [x] Replace credit grants with Infinite Gold and Infinite Gems toggles. Independently enable/disable, show infinity, no fake stored balances; test purchases remain owned. No real-money transactions.
- [x] Set all starting upgrades to zero and per-upgrade zero controls.
- [x] Remove forced reward/evolution selector from Tank & scenario. Plain shop preview; existing actual campaign evolution unchanged.
- [x] All bosses at once in solo developer sandbox, eight regular bosses and Core; prevent Core duplicating escorts in this specific trial. Normal campaign boss rules unchanged.
- [x] Hard-code owner-verified HTTPS server and SHA-256 identity in client. No editable URL/fingerprint in developer options or Play Together. Automatic probe on online hub entry, retry failed probes, report offline/TLS failures. No connection created during solo gameplay.
- [x] Replace online settings panel with saved co-op game, continue and discard confirmation. Reuse existing host-local checkpoint and seat identity matching; current storage supports one co-op save. Multi-slot, guest-owned and server-stored saves are later work.
- [x] Fixed readable six-character room-code input; uppercase, paste support, keyboard inset/scroll and resize. Preserve local discovery and NFC.
- [x] Menu idle network pulse every 250 ms, retain pending gameplay reports, exclude paused simulation time from network jitter, reset interpolation on resumed fight. Existing relay heartbeat, TLS, compression and wire 36 remain. 
- [x] Explicit ready/not-ready action; repeated same state is harmless. Block purchases while ready; permit again when unready. Once everyone starts the next stage, late unready is ignored.
- [x] Normal wave ends spawning at its existing timer, but shop cannot open while any enemies remain. Last enemy starts invisible three-second delay, including split offspring. Clear remaining hostile shots at start of delay; loose coins may be picked up during it. Existing final victory path preserved.
- [ ] Source tests / native previews green; test physical keyboard layout, a 10+ minute shop stay, mixed network latency, 2/4/8 players, packet loss, reconnect and saved-room resumption on actual devices. Investigate relay disconnect root cause from logs if still reproducible; do not claim idle pulse alone proves fix.
- [ ] Owner playtest before any APK release.

## Phase 2 — map geometry, evolution art, separate progression navigation
- [x] In-run upgrade graph: implemented deterministic shared inner family arcs and separate radial entrances, with safe row transitions. Exact committed Kotlin geometry passed 33/33 variants, 680,687 segment-pair checks, 1,178,905 unrelated rank clearance checks (minimum 16.2828 world units), unique connected paths, stable offer/stock geometry and 198/198 viewport fits. Source commit 98571c001679311ff44c9a6f19ae10c8e699685b.
  - [x] Native screenshot job passed; reviewed Basic and zoomed heavy-cannon preview, manual pan/zoom and inspector remain available.
  - [ ] Full integrated Android regression: prior run superseded/cancelled by subsequent source updates; validate against the latest branch. [Earlier source-only validation run](https://github.com/alphasniper25/Tessel/actions/runs/46295956993). No APK generated.
- [x] Correct evolution-card previews: upright centered presentation, exact existing mount and shield bounds, uniform fit. Locally verified 33 variants, 396 fits, 3,840 barrel-corner checks; native screenshots passed in run 46297032676. No live weapon change. Full integrated regression pending.
- [x] Home navigation source: Daily Rewards, Progression, Tank Garage, Statistics, Logbook, Shop. Consistent account Progression title, slightly wider navigation rail, studio label on home header. Validation pending.
- [x] Landscape Logbook source: remove portrait override and research callbacks; wide tab/filter layout and side-by-side tank/enemy details. Preserve discoveries, hidden entries, combat previews, existing paid Gem research and its standalone implementation for the later Tanks task. Validation pending.
- [x] Account progression source: all six terminal sectors covered by seven independent tracks (Damage, Firing/replacement, Repair, Movement, Refresh/expansion efficiency, Fortune, Trade). Retain the 60 core IDs and original four repeat lane ordinals. Eight Gold ranks per Gem-unlocked layer; one million ranks per lane, 255 effective ranks with diminishing returns. V6 ledger appends three counters and reads v1–5. New economy lanes provisionally affect account Gem layer prices, earned account Gold, and repeat-rank Gold prices, respectively; no new run/wire fields. Existing combat bonuses unchanged. Full integrated validation pending.
- [x] Separate Tanks map source: Progression → Tanks, landscape stable 33 root cells; drag/pinch, Fit all and previous/next tank arrows. Unknown tanks masked; discovery retained. One explicit Gem root transaction includes any missing family gateway without duplicate charge. Three starter options initially; only owned parents reveal more descendants. Bounded two-generation windows with branch focus/Parent and optional shared-family research (legacy purchases/modes retained). Existing paid IDs and techniques preserved, not rebalanced. No change to starting tanks or campaign evolution. Integrated validation pending.
- [x] Tank ability and mastery source: each of the 33 discovered tank frames has a 96-rank Gem ability chain and three deterministic 64-rank Gem mastery tracks (damage/ram/drone impact, reload/replacement/shield recharge, frame-specific signature). Eight stat ranks per purchased layer; old generated IDs and rank 1–3 licenses retained. Start timed assist at 3 s, cap duration at 60 s and recovery at <=96 s; recharge begins after use, max uptime 38.5%. Independent family strengths (rapid reload, precision range, heavy damage, drone surge, ram pulse). Preserve rank-three shooter interception, Assault baseline, inexpensive Focus/Guard licenses; Focus obeys directional command. Frame stat counts reuse existing profile bytes, bounded 64 effective count; frame stat ceilings provisionally increased, shared/general ceilings unchanged. Prices and potency provisional. Formula-only affordability audit: Basic ability cumulative costs 5/101/395/3,493 Gems at ranks 1/8/24/96 (excluding root); one Basic stat track costs 30 Gems through rank 8 and 896 through rank 64 (excluding root). At current 1–4 Gems per campaign victory, high-rank totals are intentionally long-term but may be too expensive; revisit the curve and task/achievement income before release. [CI run 46302731539](https://github.com/alphasniper25/Tessel/actions/runs/46302731539): server passed; native screenshots blocked at Gradle Compose-plugin resolution; full Android job still running, retry not accepted while run active. No APK, no server redeploy.
- [x] Task 8 central balance configuration. Schema version 1 covers 2,026 adjustable fields. Android and headless Kotlin share the generated bindings. See the [configuration reference](balance/CONFIGURATION-REFERENCE.md), [remaining Kotlin values](balance/REMAINING.md) and [verification report](balance/VERIFICATION.md).
- [x] Update current game credits to Kirigito Studios featuring Pacaco; explicitly thank David Steenvoorden for the original idea and prototype. Both studios/contributors credited for joint development, in Settings and README, with compact home header. Preserve original copyright, MIT license, package and signing identity.
- [ ] Source validation / native preview review before proceeding.

Home menu and informational landscape Logbook were committed in 38370c7e8a95d8594e644c5d7d8b2d6115c1225d; native screenshots and server tests passed in [run 46297772222](https://github.com/alphasniper25/Tessel/actions/runs/46297772222). Integrated Android regression was still running when reviewed. Credit spelling updated as explicitly requested by owner; new source-only validation required. This was the Task 7 checkpoint. The Task 8 migration and regression results are recorded in the balance verification report.

## Phase 2B — in-run shop economy and affordability
- [ ] Lock the displayed purchase price together with the selected upgrade offer. Preserve that exact price, item identity and offered rarity across stage transitions, rerolls, save/resume and multiplayer synchronization until the player purchases or unlocks it. On unlock, return to normal live pricing; on purchase, consume the lock and quote once. Make the frozen price visible next to the lock indicator. Use the host's authoritative price in co-op; do not allow stale offers or repeated purchases to exploit the lock.
- [ ] Investigate late-game upgrade price inflation. Player reports prices around 64,000 in-run coins that are practically impossible to earn. Audit the full price formula (stage, purchased ranks, rarity and other multipliers), actual stage income, coin pickup and clear bonuses, healing and reroll costs. Identify the source of the runaway price growth before changing formulas.
- [ ] Rebalance cost escalation against achievable income. Early/mid/late-game upgrades should remain meaningfully purchasable; rare and high-rank upgrades may require saving, but ordinary upgrades must not become effectively unreachable. Prefer measured, bounded growth or diminishing price escalation rather than an arbitrary across-the-board cut. Keep in-run coins separate from permanent account Gold/Gems.
- [ ] Simulate and playtest the economy across all campaign stages, difficulties, solo and co-op, with different tank builds and purchase strategies (including saving for locked items, frequent purchases and rerolls). Record median and low/high stage income, cost-to-income ratios, stages required to afford an upgrade, purchase frequency and cumulative spending. Compare old/new curves, test overflow and checkpoint migration, and add price/affordability regression tests. Put the approved price and income tuning in the central balance JSON. Exact targets and caps are pending measured results and owner playtesting.

## Phase 3 — multiplayer reliability rework
- [ ] Capture host, guest, relay logs from real failures: per-peer RTT, ack age, queues, transport mode, last receive, shop state, ready transitions. Avoid per-frame logging and sensitive IDs.
- [ ] Separate simulation, rendering, room presence and transport health. Confirm idle updates on shop, pause, overlays, app background; no reliance on ticking combat to keep transport alive. Measure 34 ms example as user-observed probe, not gameplay RTT.
- [ ] Graceful reconnect with same-seat restoration; resume after temporary Wi-Fi/mobile switch; explicit waiting state, reconnect timeout, clear cause and recovery action. Relay v2 currently closes locked room on loss, so requires coordinated protocol/server change and both-phone tests. Preserve local Nearby and direct pipe unless tests prove need for change.
- [ ] Saved co-op slots and reliable host checkpoint writes; reconnect/new session semantics, ready/cancel readiness, membership changes and offline state. Never show fake connected status.
- [ ] Network benchmark: repeated shop transitions, 10–30 minute idle, 2/4/8 devices, 30/100/250 ms RTT, jitter/loss, limited bandwidth, 60 FPS local target and WAN play. Compare against Build 53. No guarantees based on synthetic loopback.

## Phase 4 — cosmetic shop and garage
- [ ] Audit existing effect placeholders; implement visual-only trail, hit, muzzle, destruction effects using pooled particles and effects quality setting. Equip/preview in garage; measure CPU/GPU cost; never change hitboxes, damage, stealth or readability. Keep ads opt-in and payments disabled during alpha.
- [ ] Match garage UI: category rail, large preview, owned/equipped indicators, filtering, clear Gold/Gem prices, compact tiles. Preserve all prior cosmetics.
- [ ] Deterministic four-hour Featured rotation: UTC window ID, catalog seed, balanced categories, no duplicate slots, exclude owned items from featured selection, fair rotation without immediate repeats. Permanent browse catalog and owned collection stay accessible. Show countdown and current price; do not force check-ins or permanent missed opportunities. Debug device time only until trusted server time service exists. Stable offers through restart; validate purchases against offer/window, transactional ownership.
- [ ] Add cosmetic tank variants (purely visual) as a section; actual combat tank progression belongs in Tanks, not shop. Expand catalog with data-driven entries. Review pricing and previews before unlocking real-money packs.

## Phase 5 — repeatable achievements, daily tasks and onboarding
- [ ] Milestone generator: lifetime shots, damage, kills, bosses, stages, games completed, Gold earned/spent, Gems spent; scalable targets and rewards, monotonic 64-bit counters, claim per milestone once, preserve progress. Example target tiers 100/250/500/1000/2000, then configurable increasing steps. No literal infinity, bound overflow and economy. Never count debug trials, infinite test purchases or practice for real rewards.
- [ ] Daily tasks: 3 short rotating objectives, varied play styles, progress visible in menu and after run, modest Gold and occasional Gems, completed rewards claimable, no loss of streak or punishment for missed days. Optional free reroll and transparent requirements. Local testing only until trusted time/account service.
- [ ] Quick shop tutorial/demo: 20–30 seconds target, skippable/replayable via How to Play. Highlight glowing offer, inspect price/stat change, buy, reroll and Next Stage/Ready; 3–4 interactions, temporary sandbox wallet, no actual account changes. No long forced text.
- [ ] Checkpoint source-only tests; owner playtest for economy and onboarding.

## Later / explicitly deferred
- Friends list, invite presence, leaderboard, authenticated accounts and trusted rewards/economy; design privacy and abuse controls, no public leaderboard of debug currency. No automatic server changes in phase 1.
- Production monetization and Google sign-in remain placeholders.

## Research notes (29 Nov 2026)
- Roblox Creator Hub, Introduction to quest design: mix short, medium and long goals; short daily objectives completable in a session. https://create.roblox.com/docs/production/game-design/introduction-to-quest-design
- Frommel & Mandryk, Daily Quests or Daily Pests? (CHI PLAY 2022), survey of 178 players found both motivation and obligation/FOMO. https://doi.org/10.1145/3549489
- Valorant player discussion: frustration with narrow rotation, repeat items and months waiting; some players prefer rotation. These are individual opinions, not representative evidence. https://www.reddit.com/r/VALORANT/comments/1nbmrl5/ and https://www.reddit.com/r/VALORANT/comments/1wf60h6/rotating_store_makes_you_buy_less_not_more/
- Design decision: rotating offers as a convenience, not forced scarcity; permanent catalog, fair rotation, low-pressure daily goals. Use actual TESSEL playtests to balance.

## Release gate
Each phase: committed source, review diff, pure core tests and native UI tests, test migration from Build 53, preserve server compatibility or coordinate changes, document known limitations. No APK at any phase unless owner explicitly requests it.

## Build 55 follow-up — individual tank-type tech tree
Playable Build 54 (780bd837844a18c87d415ae04080effc5215fc2f) remains immutable. Follow-up branch: test/alpha18.7-tank-type-tree. No APK authorized by this layout request.
- [x] Replace ordinal grid of anonymous circles with actual connected TankEvolution parent hierarchy; regular tank names and art visible, secret tank placeholders retained.
- [x] Every actual tank type has its own separate, spaced four-lane research graph (damage, reload/replacement/shield, ability, signature). Locked tanks expose only the root; three starter choices after Gem unlock, fourth after first purchase; owned and next connected ranks stay visible in stable horizontal lanes.
- [x] Type navigation arrows, All tanks, Fit all, Latest frontier, drag/pinch; root and upgrade cards with exact Gem quote and ownership.
- [x] Ordinary tank research roots can be bought directly with Gems without prior campaign discovery. Secret types still need discovery. Campaign evolution and starting-tank eligibility unchanged. Existing research IDs, family gateway prerequisites/quotes and paid legacy branches retained; legacy/shared purchases and drone modes remain accessible through secondary controls, not class navigation.
- [x] Local Kotlin probe using the exact committed map and ledger blobs: 33 tanks, 32 evolution links, 10,329 fully expanded nodes, 1,611,852 clearance pairs; stable positions, independent ordinary unlocks, secret gates, ledger and Wire 36 round-trips. Android regression: 447 passed, 0 failures/errors, 3 opt-in audits skipped. Balance parity and relay checks passed in [run 46310027553](https://github.com/alphasniper25/Tessel/actions/runs/46310027553).
- [x] Native screenshot validation: passed on retry. No balance JSON or server changes. No APK assembled. Phase 2B shop economy remains next after layout validation.

## Next follow-up — organic circular research networks, finite prestige and Logbook optimization

Owner has clarified that the current separate lanes/ordinal tree are not the desired final layout. The Build 55 layout-polish baseline `ec64e508159cf0e419c659cc04a2f29a2cb3bbfd` passed all four [source validation jobs](https://github.com/alphasniper25/Tessel/actions/runs/46310822071). Preserve Build 54 and the verified Build 55 source.

**Implementation specification and ChatGPT Work handoff:** [ORGANIC-RESEARCH-PRESTIGE-WORK-PLAN.md](ORGANIC-RESEARCH-PRESTIGE-WORK-PLAN.md). Alpha.18.8 implements this design on its source branch. The checkpoint below supersedes earlier topology proposals. Unrelated Phase 2B/3/4/5/6 work remains pending.

- [x] Reusable deterministic, true-circular organic graph template, stable anchors, visible-node rendering and future expansion capacity.
- [x] General passive tree: continuous full-circle annular mesh, nodes between sectors, circumferential and inter-band edges, no outward-only snowflake strands.
- [x] Tank core and five Gem-unlocked starting type roots (Basic, Twin, Machine Gun, Sniper, Rammer); reveal actual descendant types; protect secrets and preserve paid roots.
- [x] Individual organic neighborhoods for every tank, and optional compatible shared Gem bridges requiring both endpoint roots, with one purchase benefiting both exact types.
- [x] Replace effectively infinite progression with finite, optional prestige cycles. General eligibility across all seven required segments; independently scoped tank prestige. Model costs, preserve paid permanent entitlements, preview reset and bounded rewards, migrate old/deep saves without loss.
- [x] Central JSON integration, bounded serialization/profile/checkpoint compatibility, stress tests, future-content support.
- [x] Profile and optimize informational landscape Logbook and selected live demo lifecycle.
- [x] Native visual review, full regression, migration/economy report and source-only commits. No APK, no server changes.

The Alpha.18.8 source implementation, measurements, migration rules and native gallery are recorded in the [validation report](organic/VERIFICATION.md). The [detailed checklist](organic/CHECKLIST.md) links this checkpoint to its evidence. Build 54 remains the playable baseline.

## Alpha.18.9 / planned Build 57 — owner playtest polish package

Playable Build 56 source `a149e78d7415d1f0f001c3aa52e326c44a95d99f` passed [all source checks](https://github.com/alphasniper25/Tessel/actions/runs/46389231236); [APK packaging](https://github.com/alphasniper25/Tessel/actions/runs/46389442642) succeeded. Preserve those checkpoints.

**Authoritative Work specification:** [PLAYTEST-POLISH-WORK-PLAN.md](PLAYTEST-POLISH-WORK-PLAN.md). New branch `test/alpha18.9-playtest-polish`; documentation handoff only. The owner asks ChatGPT Work to implement the following, not this preparation turn.

- [ ] Continue the existing general passive center pattern outward; fix unintended gaps and missing connections.
- [ ] General prestige after full displayed finite cycle completion, concise eligibility/confirmation and final mastery; preserve old rewards.
- [ ] Adaptive tank tree spacing, compact early map, gradual organic growth around continuous lineage/backbone; preserve all exact types, bridges and secret rules.
- [ ] Optional rewarded personal continue after actual campaign defeat, solo/co-op, test ads and consent, host-authoritative coordination, exactly-once run finalization; production config and verified reward service gated.
- [ ] Compact landscape Garage with tap-to-equip owned items and no unnecessary scrolling.
- [ ] Scalable cosmetic ownership, real visual effects/trinkets, four-hour rotating Featured shop with stable offers and explicit transactions.
- [ ] Multiple host-local named co-op saves/log, generated/editable room names, rename/resume/delete, legacy migration.
- [ ] Local friends foundation and invitation sharing; authenticated online friends/backend contract prepared, no fake presence or live deployment.
- [ ] Full source regression, native visual review, JSON and save/wire compatibility audit; no APK until separately requested.

Phase 2B in-run pricing, full relay reconnection, real billing, trusted social services and unrelated roadmap items remain separate.

### Additional owner scope (Build 57 Work package)
- [ ] Remove Cards and old Missions from Logbook and retire obsolete card collection/card mission systems. Replace live old mission gating with tree-compatible availability, preserve upgrade IDs/rarity/stock/locked quotes and compatibility readers; keep Tanks, Enemies and actual Perks.
- [ ] Home: clickable central tank opens Garage; replace Garage nav with Rewards, keep Daily Rewards shortcut into same Rewards view; consistent shared landscape templates and designer-led authored/licensed game-art polish.
- [ ] New Rewards: daily claims, real tasks and milestones with meaningful account Gold/Gems; bounded, idempotent and fair rewards, no duplicate daily claim or developer farming.
- [ ] Developer-only scoped Buy All for finite general/tank research, guarded transaction, no automatic prestige or secret leakage.
- [ ] Individual tank XP earned from legitimate gameplay; cap at level 10, tank prestige eligible at level 10 with owned root, reset only that frame's active XP/mastery cycle, keep permanent entitlements; root inspector shows accurate tank stats, XP and compact prestige action.
- [ ] Follow the latest [consolidated Work specification](PLAYTEST-POLISH-WORK-PLAN.md), sections J–O supersede conflicting earlier choices. No APK.

## Alpha.18.10 / planned Build 58 — owner playtest recovery

Verified signed Build 57 source `78d73c75d4fbc0da168b5dbf7c121e4c0ba8d2d3` ([CI](https://github.com/alphasniper25/Tessel/actions/runs/46423998251), [APK packaging](https://github.com/alphasniper25/Tessel/actions/runs/46433458005)). New source branch `test/alpha18.10-playtest-recovery`. [Work master specification](PLAYTEST-RECOVERY-BUILD58.md), documentation only.

- [ ] Reproduce and repair missing continue ad, real test-ad placement in account shop and consent/lifecycle/eligibility diagnostics.
- [ ] Reproduce and repair actual enemy/boss task progress, legitimate loss settlement, enemy Logbook and XP/receipt consistency; retain debug isolation.
- [ ] Tank tree UX overhaul: current owner rating 2/10; use developer and player research, compact actual-type map, simpler ability/stat view and clear purchase/XP/prestige; preserve entitlements.
- [ ] Restore familiar Build 56 cosmetic shop appearance, show working purchases only, add deterministic four-hour procedural cosmetic recipes with durable ownership and renderer.
- [ ] Real friends foundation and Google Sign-In + separate Ubuntu account/social staging service; Firebase not required, no Discord, no live deployment.
- [ ] Exact credits Kirigito Studios feat. PEKEKO, News/Upcoming, Statistics in profile, consistent art/navigation.
- [ ] Migration, native previews, balance/Android/relay checks and hardware plan. No APK or live deployment until separately authorized.

## Build 58 implementation checkpoint · 30 November 2026

The source branch implements loss-safe kill and boss receipts, enemy discovery and field-guide counts, optional sample-ad continues and a separate daily Gold placement. Tank research, depot stock, Profile and News now use the revised native screens. The Google account client and separate Ubuntu service are available for staging.

- [Recovery and compatibility](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build58/RECOVERY.md)
- [Tank research evaluation](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build58/RESEARCH-UX.md)
- [Native comparisons](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build58/GALLERY.md)
- [Source validation and remaining device checks](https://github.com/alphasniper25/Tessel/blob/473f4ae5e35a138c19ae1d557bf40c7abdfc2429/development/build58/VERIFICATION.md)
- [Ubuntu account setup](../accounts/README.md)

The owner selected the radial overview with Find tank available. Physical solo/two-phone ads and configured Google sign-in remain open. Build 57 remains the signed playable baseline.
