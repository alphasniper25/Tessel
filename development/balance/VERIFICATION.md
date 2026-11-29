# TESSEL Alpha.18.6 Task 8 verification

**29 November 2026 · Build 54 development branch · source only**

Task 8 migrated **2,026 adjustable fields** into one JSON asset. Android and the headless simulation consume the typed Kotlin generated from it. With the shipped defaults, all 27,360 golden-reference cases matched Task 7. All four GitHub Actions jobs passed on the final code. Build 53 remains the playable release. No APK was generated, signed or distributed. The Ubuntu server was neither changed nor redeployed.

| Checkpoint | Identifier |
|---|---|
| Baseline | [83c9eb3](https://github.com/alphasniper25/Tessel/commit/83c9eb34c65b2f41dca19cfd800c6c1779be1ba1) |
| Tested code | [3942764](https://github.com/alphasniper25/Tessel/commit/3942764cdd4c2ccbffe3046ae267dd58bf83f560) |
| Results | [Source validation run 46306186063](https://github.com/alphasniper25/Tessel/actions/runs/46306186063) |
| Development branch | [test/alpha18.6-stability](https://github.com/alphasniper25/Tessel/tree/test/alpha18.6-stability) |
| Configuration schema | 1 |
| Configuration SHA-256, canonical JSON | `2257cbce73da6c8bd6081a08944b8133729196ca7a501a6ac31d431d589f975b` |
| File SHA-256, exact downloadable bytes | `029a8dfdecbbfb0d71a86c457e93ccbc04e71007ff732aa23ede90c1cb6ed2da` |

## Coverage

| JSON section | Adjustable fields | Examples |
|---|---:|---|
| Global | 165 | Pacing, difficulties, character modifiers, combat, evolution and spawn curves |
| Tanks | 367 | 33 frame definitions and five drone types |
| Abilities | 196 | Family profiles, frame overrides, rank prices and effects |
| Permanent progression | 213 | 60 original nodes, seven repeat tracks, mastery, research and discounts |
| In-run shop | 253 | Card prices and effects, rarities, purchase and reroll curves |
| Enemies and bosses | 750 | 32 archetypes, spawn weights, attacks, elite modifiers and boss parameters |
| Economy | 82 | Coin drops and clear income curves, account payouts, cosmetics and daily rewards |
| **Total** | **2,026** | Conditional fields apply when the associated frame, attack or mechanic uses them. |

The JSON has 2,107 individual values. The remainder comprises 45 compatibility-constrained values, 29 spread fields on non-fan templates, one historical spread setting without a live consumer, the schema version, and five reserved fields for four future systems. This counting method excludes those entries from the adjustable total.

The change affects **33 production Kotlin files**, including the generated binding and a Logbook semantics change, plus **three Android test files**. The asset, build integration, schema, generator, four standalone Kotlin probes, test tooling, CI and documentation are additional repository files. The generator validates stable IDs, required fields, references, ranges, probability mass, economy bounds and timers before Kotlin compilation. The production simulation reads the generated values without parsing JSON or reading files in its update loop.

## Validation results

| Check | Result |
|---|---|
| Schema and deterministic generation | All four Python test methods passed, including malformed and reordered configurations, duplicate or missing IDs, incompatible records and unsafe values. The checked-in binding regenerated exactly. |
| Real consumers | A second build of the production core with eight deliberate JSON edits changed the stage timer, Basic damage, ability recovery, repeat Gold price, mastery gate price, card price, enemy HP and daily Gold payout as expected. |
| Baseline comparisons | 27,360 matching cases, covering every tank, all 96 ability ranks on every frame and all 50 stages at four difficulties. |
| Android regression | 449 tests discovered. 446 passed with zero failures or errors. The three opt-in audit methods then passed in separate enabled runs against both original and migrated source. |
| Headless audits | All four CSVs matched byte for byte across versions. They contain 33 campaign runs, 370 stage observations, 264 controlled encounters and 200 stage/difficulty economy rows. |
| Native UI screenshots | 13 screenshot tests passed. All 89 resulting PNGs decoded and had valid dimensions. |
| Server and multiplayer compatibility | 13 relay, WebSocket and TLS regressions passed locally. The server CI job passed. Serialized bytes matched for the populated ledger, cooperative checkpoint and wire-36 snapshot fixtures. Game wire 36 and relay protocol 2 were retained. |
| GitHub Actions | Balance, Android source regression, native screenshots and Ubuntu relay all passed on the tested-code commit. |

Task 7's earlier screenshot failure came from Gradle dependency resolution. Its retry passed the screenshot job. Its Android job ended cancelled. The Task 8 run completed both jobs successfully. Two historical test fixtures needed correction: the stage helper now clears enemies under the arena-clear rule and fails on a bounded timeout, and the synthesized legacy-ledger fixture now removes the correct v6 suffix. The Logbook layout and tank pane now expose distinct test nodes without changing their visual layout.

## Differences and limits

The default golden and seeded results matched. Addition near a signed-integer limit and extremely large reroll counts now saturate, protecting wallets and prices against wraparound. The source-only tests exercise local simulation, serialization and relay behavior. Device frame rate, touch feel and live multi-phone reliability require hardware playtesting.

Some tuning still lives in Kotlin, including enemy steering and scripted boss patterns, drone formation and targeting, some perk thresholds and stat floors, frame-family shop draw biases, and legacy garage/XP formulas. Structural constants cover tick rate, stable identifiers, geometry relationships and wire layout. For each migrated field and the remaining reviewed code sites, see [INVENTORY.tsv](INVENTORY.tsv), [REMAINING.md](REMAINING.md) and [REMAINING-SITES.tsv](REMAINING-SITES.tsv).

## Recommended next task

**Phase 2B — shop affordability and locked-price persistence.** A stage-45 Reserve Drive cost 64,058 coins on both revisions. The tested lock retained its price through stage change, reroll and checkpoint restoration. Unlocking at stage 46 raised it to 68,862. The changing-lock report remains unresolved. Phase 2B should trace offer identity and host quote through eligibility changes and reconnects, then measure cost against income before setting economy targets. Task 8 stops before that work.

The [configuration reference](CONFIGURATION-REFERENCE.md) gives the editing workflow and field dictionary. The [comparison report](COMPARISON.md) lists the before-and-after fixtures, arithmetic and exact audit hashes.
