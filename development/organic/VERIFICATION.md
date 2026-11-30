# TESSEL Alpha.18.8 · Organic research and prestige

**Source edition 1.1.0-alpha.18.8.** Build number 56 is reserved. Build 54 remains the playable release and Build 55 remains the preceding source baseline. Work starts at [the approved Build 55 specification](https://github.com/alphasniper25/Tessel/tree/ccbdaa18b6aefdb1e27c3adb9e1ed5a80a8acec0). The account menus own the new progression. Saved campaigns continue with the profile captured when that run began.

## What players can buy

| Purchase | Price or requirement | Result |
|---|---|---|
| Tank Research Core | 2 Gems once | Reveals Basic, Twin, Machine Gun, Sniper and Rammer. Buy them in any order. |
| Exact tank root | 3 Gems each | Opens that tank’s research and its direct children. Includes any missing historical family gateway. Secret types also require discovery. |
| Individual mastery | First gate 2 Gems per lane, followed by the scaled rank price | Applies to the selected frame. Ability licenses have their own prices and persist. |
| Shared bridge | 5 Gems once, both exact roots owned | Adds one effect count to each endpoint. Two independent starting ranks would cost 6 Gems before gates. Up to two shared counts per frame/effect. |
| General prestige | All seven tracks have at least one complete eight-rank layer | Resets the seven active rank and gate counters. A second layer per track is optional. |
| Tank prestige | Two paid ranks in each of that frame’s three mastery lanes and permanent ability rank one | Resets the selected frame’s active mastery ranks and gates. Leaves its permanent technique and drone licenses available. |

The four bridges pair Twin with Triplet (Power), Machine Gun with Minigun (Tempo), Destroyer with Annihilator (Power), and Overseer with Overlord (Tempo). A bridge never conveys ownership of an endpoint. Purchase and profile tests inspect every frame/effect combination, including unrelated frames in the same family. Bridge order in the schema is an append-only save contract. IDs include ordered endpoint names and effect. The tank evolution catalog owns parentage.

The Home-account inspector lists each requirement, the reset and the cumulative reward. Review and explicit confirmation happen separately. Cancel makes no change. Caps are independent for general research and each tank. After prestige three, final mastery is locked against further resets and the last cycle may be filled in. There is no fourth reward.

## Balance decisions and recovery

These values are provisional design decisions. The original ten-level idea was tested as ten complete eight-rank layers on all seven tracks. That costs 656,040 Gold and 2,331 Gems at undiscounted legacy prices, or 593,131 Gold and 2,133 Gems in a representative purchase order with legacy discounts. Current checkout uses 25% of discounted general Gold quotes and 33% of discounted Gem quotes, rounded up. This affects permanent research. Existing in-run shop quotes and rewards retain their golden baselines.

The table gives modeled **campaign attempts**, rounded up using expected earnings. Beginner/intermediate/experienced scenarios use 15%/45%/75% victory rates and 1/2/4 Gems per win. Wins earn 175 Gold, losses 25/55/85 Gold respectively. These are sensitivity assumptions, with no daily, test-wallet or accumulating Fortune income. Gold and Gems accrue together. Campaign progress gates can introduce additional waiting. [Reproducible simulation and full results](economy.csv) · [Model](economy.py) · [Live checkout cross-check](EconomyAudit.kt).

| Goal | Gold | Gems | Beginner | Intermediate | Experienced |
|---|---:|---:|---:|---:|---:|
| Original ten-layer proposal after unlocking core terminals | 593,131 | 2,133 | 14,220 | 5,442 | 3,890 |
| First general prestige after unlocking terminals | 2,696 | 14 | 94 | 25 | 18 |
| First general prestige from fresh, via one 30-node core route | 10,586 | 14 | 223 | 98 | 70 |
| Fill both general layers after opening terminals | 7,658 | 42 | 280 | 71 | 51 |
| First Twin prestige from fresh | 0 | 34 | 227 | 38 | 12 |
| Rebuild Twin to eligibility | 0 | 24 | 160 | 27 | 8 |
| Three Twin prestiges in total | 0 | 82 | 547 | 92 | 28 |
| First prestige on Twin, Machine Gun and Overseer | 0 | 99 | 660 | 110 | 33 |
| Optional full Twin mastery and all 96 technique ranks first | 0 | 6,195 | 41,300 | 6,884 | 2,065 |

One permanent path to the six legacy core terminals costs 7,890 Gold. That investment survives every reset. General prestige cycles two and three again cost 2,696 Gold and 14 Gems apiece on the same route and purchase order, for 8,088 Gold and 42 Gems across three cycles after the terminals. At the modeled Gem awards, the first general cycle requires 14/7/4 successful campaigns for its Gems and the first Twin cycle 34/17/9 wins. Gold can still be the limiting resource for general research. At 20 minutes per attempt the intermediate model gives about 8 h 20 min for a general rebuild, 12 h 40 min for first Twin prestige and 9 h to rebuild Twin. These estimates are neither observed player times nor promises about a particular run.

Prestige levels 1/2/3 contribute **2/3/4 cumulative counts**. For general combat power on an otherwise empty profile the existing saturation curve gives +0.231%/+0.333%/+0.429%. The analogous exact-frame power increases are +2.462%/+3.556%/+4.571%. These examples are relative to zero other contributions. Credits for existing ranks, legacy floors and saturation can reduce the gain. Active repeat effects drop after confirmation, and prices for rebuilding are visible before purchase. The two optional general layers and full 64 mastery/96 ability catalog let a player keep investing without resetting. Low-win-rate specialists face a long Gem grind even at these prices. Measure real time to first and repeat prestige before shipping or raising the thresholds.

## Maps and geometry

Layout version 1 uses a stable ID-derived displacement in serpentine annular cells. Neighbor rules add circumferential, cross-band and diagonal links. The original 60 general purchases keep their IDs and prerequisites. The central network joins nearby sectors and shares the same world coordinate system as the seven expansion tracks. An adjacency line represents a neighboring technology. The inspector and purchase code enforce actual prerequisites. The tank network uses five starter anchors, parent-relative append-only child sockets, exact-type neighborhoods and separate bridge junctions. Fit All shows roots, lineage and bridges. Zooming in reveals individual purchases. Core, focus, previous/next, next purchase, pan and pinch operate on stable world coordinates. New purchases do not refit the camera. The map culls offscreen content, indexes nearby nodes for taps and suppresses overlapping overview labels.

| Fixture | Nodes | Links | Measured result |
|---|---:|---:|---|
| General, both complete bands | 186 | 405 | Zero crossings and zero third-node occlusions at 27-unit clearance. Closest centers 98.2 units. |
| Each of 33 complete frame neighborhoods | 313 each | 755 each | Zero crossings and zero third-node occlusions at 50-unit clearance for every frame. |
| Synthetic nine-region extension | 162 | 365 | Zero crossings or occlusions. Sixteen append-only child sockets checked for unique positions. |
| Complete connected tank network, all roots, licenses and bridges | 10,334 | 24,952 | Each of the 37 inter-region links checked against every node and edge. |

A standalone JVM sample built the full tank network in 145.5 ms. Estimated retained JVM heap after the spatial index was used was 9,552,728 bytes (9.11 MiB). A representative zoomed viewport visited 23 node and 111 edge candidates on average; 1,000 queries took 65.5 ms, including the first lazy index. These are CPU-host results. The two-layer general viewport and distant overview use different rendering paths. [Geometry checks](GeometryAudit.kt) · [Whole-network and storage checks](StorageAudit.kt).

Append stable sibling IDs and keep existing starter, track and frame order. New frame content needs a fresh whole-network clearance run, secret-mask tests and effective-profile budget review. New general sectors require intentional new anchor positions and a layout-version decision. The nine-region fixture exercises the generator; it does not demonstrate transparent addition of a new production track to the frozen seven-track save layout.

## Save migration and multiplayer

- A v1–v6 account loads without deducting currency or triggering prestige. Formats with a paid frame root receive the central core. Legacy paid roots are usable even when their new parent is unowned. Missing unrelated roots remain locked. Undiscovered secrets stay unnamed.
- General counters above the new 16-rank/two-gate cycle limit remain intact until a voluntary reset. The excess then becomes a persistent, bounded carry. Existing exact-frame mastery is imported into compact per-lane rank/gate records. After a frame reset, the effective legacy rank floor still applies. Rebuilding to the same rank does not double its old contribution.
- The original core mask, shallow and deep legacy IDs, both wallets, account licenses, cosmetic ownership, collections and history persist. The reset affects only its specified cycle. The last 200 runs and 16,384 ownership IDs remain bounded. New purchases through the old generated branches stop at depth two. Deeper legal historical IDs still load. The account uses one graph and one ownership set across prestige levels.
- The v7 tail reserves 64 frame slots and an append-only bridge mask. New source reads old ledgers. Build 55 cannot read a v7 ledger. Keep a pre-upgrade backup when switching test versions. A damaged, oversized or unrecognized ledger is preserved beside the active file before its first replacement. New readers refuse files over 2 MiB.
- Core, bridge and prestige confirmation stage a candidate, serialize behind existing writes, sync a temporary file and atomically replace the original before publishing success. Concurrent bridge clicks charge once. A failed write leaves the old confirmed state intact, and an expected prestige level rejects stale or repeated confirmations.
- New runs translate entitlements into the existing 239-byte expansion profile. Checkpoints retain their original profiles, timers and equipment. The host continues to own game outcomes. Golden checkpoint and wire-36 fingerprints match the previous source, including fixed 532-byte and 743-byte fixtures. Relay protocol 2, the server endpoint and TLS identity are unchanged. Same-version peers are the best-tested pairing. Physical Nearby devices and mixed-version live internet sessions were not available.

| Encoded or retained object | Bytes |
|---|---:|
| Empty v7 ledger | 1,092 |
| All frame research and bridges fixture | 94,471 |
| 16,384 historical IDs (deepest 95 characters) and 200 saved runs | 1,570,335 |
| Conservative current encoded ledger bound, including highest valid ID lengths | 1,667,076 |
| Profile for a new run | 239 |
| Eight-seat checkpoint with eight 60-byte names | 4,560 |
| Lightly populated eight-seat snapshot | 810 |
| Eight-seat snapshot at enemy, coin, event and projectile-delta capacities | 24,147 |
| Existing network message ceiling | 32,768 |

Median parse time for the deep fixture in the recorded JVM sample was 111.5 ms across five reads; every ownership ID and all 200 runs were verified. The pressure snapshot uses the actual production encoder and decoder, active core hazards and shop state. It leaves 8,621 bytes below the transport ceiling for that fixture. The checkpoint size quoted is a player/profile fixture, not a bound on arbitrary simulation-state memory.

## Logbook measurements

These are isolated Android Compose/Robolectric tests at API 35, landscape 914 × 411 dp. Each revision uses the same populated ledger, input actions, Gradle task and simulator. Open is a single cold sample per revision. Other values are medians of four actions within that run. CPU time is for the driving JVM thread. Compose counts changed batches across running recomposers, not individual list-row calls. Normal host scheduling, JIT and garbage collection affect these results.

| Interaction | Build 55 wall ms | Alpha.18.8 wall ms | Build 55 CPU ms | Alpha.18.8 CPU ms | Compose batches before → after |
|---|---:|---:|---:|---:|---:|
| Cold open | 1,254.0 | 1,412.3 | 1,226.9 | 1,370.1 | 0 → 0 |
| Scroll forward | 46.8 | 43.9 | 46.0 | 42.4 | 0 → 0 |
| Scroll back | 17.9 | 16.9 | 16.8 | 16.3 | 0 → 0 |
| Filter to drones | 34.6 | 29.9 | 34.2 | 28.7 | 1 → 1 |
| Clear filter | 59.4 | 52.3 | 59.4 | 50.2 | 1 → 1 |
| Open Machine Gun details | 77.7 | 71.1 | 76.5 | 69.3 | 1 → 2 |
| Advance visible tank demo by 1 simulated second | 20.3 | 9.5 | 21.3 | 9.2 | 0 → 0 |
| Close details | 84.9 | 71.9 | 84.6 | 71.4 | 2 → 2 |
| Switch to Cards | 118.1 | 97.1 | 116.7 | 94.7 | 44 → 44 |
| Switch to Tanks | 120.4 | 112.5 | 118.6 | 110.8 | 44 → 44 |

For the selected Fanner attack demo, advancing one simulated second took **8.1 → 9.7 ms** in a second paired four-sample test. Its first detail-minus-list heap observation after GC was 1,056,152 → 974,760 bytes. Later deltas changed sign as list content was released and cached data warmed. The samples cannot establish a retained-memory improvement. Both revisions allocate one 640 × 320 ARGB bitmap (819,200 bytes plus renderer/world objects) for the active demonstration. A simulation time advance cannot be converted into phone FPS or a GPU frame time.

Filtering, opening tank details, returning to the list and advancing the tank demo improved in the paired run. Cold open measured 158 ms slower and the tank details transition added one composition batch. The work caches catalog/filter results, loads frame specifications on demand, reuses fitted tank geometry and isolates static art from redraws. A detail owns one remembered world. The loop pauses when its clipped view is hidden, its window loses focus or the activity leaves RESUMED, and is canceled on disposal. It advances two fixed ticks per render without accumulating catch-up work. A native pixel comparison one second apart separately proves that both the visible tank demo and enemy demo actually animate.

## Verification and native gallery

- Local Android regression ran **461 tests, zero failures, errors or skips**, with the optional balance and Logbook probes enabled. The native screenshot task separately passed all **16 tests**, creating 113 PNGs across the organic, previous progression and geometry suites. The 21 new captures cover all 18 requested scenarios at 1,371 × 616, including three exact-frame neighborhoods and both moving demos. The gallery below uses screenshots from the game. [All 21 full-resolution originals](previews/).
- The geometry, memory, byte-budget and economy probes run against production Kotlin in the balance CI job. The 27,360 established raw balance comparisons, fixed checkpoint/wire probes and locked late-game shop quote goldens passed. The original 592-byte v6 ledger fixture is read and checked against v7 semantics. Ten deliberately changed JSON fields, including core price and first prestige reward, were compiled into the real callers. The canonical JSON checksum is `1510802efa74cb7f0a9c574ba94220e31f2cf5fe849a77a665a3d7cb2f3bf45c`.
- All 120 starter purchase orders, secret protection, the standalone legacy orphan, exact bridge ownership and effect scope, seventh-track eligibility, independent prestige caps, legacy floors, a duplicate purchase race, failed disk write/retry and oversized file recovery have regression coverage. Existing run, host, profile, snapshot and headless simulation tests passed. Relay regression passed 13 tests including local TLS/WebSocket exchanges. Server source and deployment were untouched.
- The four source-only CI jobs run balance verification, Android regression, native screenshots and Ubuntu relay regression. [Final implementation commit](https://github.com/alphasniper25/Tessel/commit/380e17288bda5737cdae9a486539bf142f78ff9b) · [GitHub Actions run and downloadable native originals](https://github.com/alphasniper25/Tessel/actions/runs/46386905465) · [Raw audit measurements](audit-results.txt).

![General research, tank network, Twin neighborhood and shared bridge](native-previews.jpg)

### Design references and remaining validation

The design uses the Path of Exile reference for overview versus local clusters, Warframe Focus for specialization and shared effects, Stellaris for readable prerequisites, and an ascension guide for showing the recovery tradeoff before a reset. The game uses TESSEL's own rendering, silhouettes and purchase rules. [Path of Exile passive tree](https://www.pathofexile.com/passive-skill-tree) · [Warframe Focus rework](https://www.warframe.com/en/patch-notes/switch/31-5-0) · [Stellaris developer posts](https://store.steampowered.com/news/posts/?appids=281990&enddate=1692874831&feed=steam_community_announcements) · [Cookie Clicker community ascension guide](https://steamcommunity.com/sharedfiles/filedetails/?id=2591077269).

The remaining acceptance work is physical-device playtesting. Measure cold open and frame pacing on a low-memory phone, compare dense-map panning with the zoomed overview, verify background/foreground behavior on hardware, and sample actual time to 14/34 Gems before locking the provisional prices. Current source results cover simulated Android and local relay transport. Physical Nearby/internet mixed-version play, battery consumption and real-phone touch readability remain unmeasured.
