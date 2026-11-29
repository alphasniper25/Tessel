# TESSEL Alpha.18.6 — phased development roadmap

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
  - [ ] Full integrated Android regression: in_progress at checkpoint. [Source-only validation run](https://github.com/alphasniper25/Tessel/actions/runs/46295956993). No APK generated.
- [x] Correct evolution-card previews: upright centered presentation, exact existing mount and shield bounds, uniform fit. Locally verified 33 variants, 396 fits, 3,840 barrel-corner checks; native screenshots passed in run 46297032676. No live weapon change. Full integrated regression pending.
- [x] Home navigation source: Daily Rewards, Progression, Tank Garage, Statistics, Logbook, Shop. Consistent account Progression title, slightly wider navigation rail, studio label on home header. Validation pending.
- [x] Landscape Logbook source: remove portrait override and research callbacks; wide tab/filter layout and side-by-side tank/enemy details. Preserve discoveries, hidden entries, combat previews, existing paid Gem research and its standalone implementation for the later Tanks task. Validation pending.
- [ ] Account progression: retain 60 original nodes and existing four repeat counters; add Gem expansion gate at each major terminal branch (refresh, fortune, trade, hull, mobility, firepower and meaningful specializations). Preserve current owned IDs and migrate legacy repeat lanes explicitly; a complete map, organic circular space and non-overlapping labels. Gold purchases skills; Gems buy the next layer only. Manual zoom/pan, arrows, Fit, Core, no minimap.
- [ ] Replace Frontier control with Tanks; opens a separate large, spaced, landscape tank tree. Tank nodes navigate via arrows and manual pan/zoom. Initially show locked tank roots only, no undiscovered secret name or preview. Gem root unlock reveals first 1–3 choices; each purchased node reveals only connected descendants. Preserve discovered tanks and existing paid research. Distinguish tank research unlock from campaign evolution/starting-tank changes. Avoid power purchases from the cosmetic shop.
- [ ] Tank research exclusively Gems; frame-specific damage, reload, range, drone/rammer stats, unique abilities and costs, no unrelated generic boosts. Start small (auto-aim 3 s), progressively improve duration/cooldown and potency; minute-long modes only after balance approval. Keep projectile interception/other existing licenses with migration, ensure duration/technique state fits snapshot/checkpoint ranges before any protocol update.
- [ ] Single versioned balance JSON asset (proposed app/src/main/assets/balance/tessel_balance.json): stable IDs; schema, currencies, stage gates, price formulas, effect values/caps, tank traits, ability duration/cooldown, layer structure, cosmetic rotation and task configuration. Typed parser, strict range validation, deterministic fallback, automated balance/compatibility tests. Existing values remain until migration reviewed. Keep simulation constants separate where structural, not tunable. One central source of truth for balance, not duplicating magic numbers.
- [x] Update current game credits to Kirigito Studios featuring Pekeko; credit David Steenvoorden for the original prototype. Preserve original copyright, MIT license, package and signing identity.
- [ ] Source validation / native preview review before proceeding.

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
