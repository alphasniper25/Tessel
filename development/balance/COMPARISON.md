# Task 8 before-and-after balance comparison

The reference is the unmodified Task 7 source at `83c9eb34c65b2f41dca19cfd800c6c1779be1ba1`. The candidate uses the default schema-version-1 asset. Both sets of probes run the production Kotlin core. Floating-point results in the parameter comparison use their raw bits.

## Parameter and formula results

| Group | Cases | What was compared | Result |
|---|---:|---|---|
| Tank frames | 33 | Stable identity, parent, physical barrel count, baseline player stats, spread and drone spec | Exact match |
| Abilities | 3,168 | Every frame at each of 96 ranks. Type, name, price, duration, recovery, strength and ram pulse | Exact match |
| Tank mastery | 7,128 | Three lanes per frame, eight gates and 64 ranks per lane. IDs, parent, layer, price and effect | Exact match |
| General progression | 1,993 | All 60 original nodes at three ownership masks, seven repeat tracks including high-rank boundaries | Exact match |
| Campaign | 200 | All 50 stages at all four difficulties. Pacing, hull, damage, pickups, clear reward, account awards | Exact match |
| In-run shop | 13,205 | Stage, card and owned-level combinations plus all rarities. Price, cap, availability, heal and reroll | Exact match |
| Enemies | 1,600 | All 32 archetypes across 50 stages. Stats, attacks, reward, spawn weights and elite chance | Exact match |
| Account catalog | 33 | Cosmetic IDs and prices, seven daily Gold and Gem payouts | Exact match |
| **Total** | **27,360** | Eight independently hashed groups | **Exact match** |

The expected row counts and group SHA-256 digests are in [golden.sha256](golden.sha256). [BalanceGolden.kt](BalanceGolden.kt) identifies every input. CI recomputes the candidate results and fails if any group changes.

## Seeded simulation

The three existing opt-in audit tests ran on both revisions with `TESSEL_BALANCE_AUDIT=1`. The output CSVs compared byte for byte. Seed, policies, controlled encounters and simulation time limits were identical. Campaign outcomes include runs stopping at the simulation budget. The separate stage/difficulty sweep covers stages 1 through 50.

| CSV | Data rows | SHA-256 on both revisions |
|---|---:|---|
| campaigns.csv | 33 campaign runs | `57e3bcd7e51329e8a9b97330fcbac8fb4132611edf25029d687de9688bb8e071` |
| stages.csv | 370 stage observations | `99f5e92de859067167bc72395e44c144e3ed573b116151d0363ac571a8433d38` |
| frames.csv | 264 controlled encounters | `de0c4f4f76ee4838d9b86723ba7502b5dabdf29cc66c90b007653dc2f0346739` |
| economy.csv | 200 stage/difficulty combinations | `414392344c7455a2e180a843616d04e5ec0a22ff8579a605709a895d2760ccd0` |

## Compatibility fixtures

A populated ledger (592 bytes), a cooperative checkpoint with a locked quote (532 bytes) and a wire-36 snapshot with shop state (743 bytes) each serialized to the same bytes on both revisions. The checkpoint and ledger round trips and the wire reader are exercised by the compatibility probe. The fixture bytes and their digests represent these specific populated examples. Existing Android regression tests provide additional coverage for older save readers and multiplayer behavior. See [compatibility.sha256](compatibility.sha256) and [CompatibilityGolden.kt](CompatibilityGolden.kt).

## Late-game shop observation

On the Balanced character at stage 45, an Uncommon Reserve Drive with 26 ranks already owned quotes **64,058 coins**. The same offer, locked, still quotes 64,058 after advancing to stage 46, rerolling and restoring the checkpoint. Unlocking it then quotes **68,862**. Both revisions produced those three values. The fixture starts with a large wallet to exercise the purchase flow and does not measure the time players need to earn those coins. See [ShopQuoteGolden.kt](ShopQuoteGolden.kt) and [shop-quotes.txt](shop-quotes.txt).

The reproduction comes from two compounding terms. The shop multiplies the base price of each rank by 1.075 raised to stage minus one and by ownership growth raised to the current rank. Ownership growth is 1.16 for reserves and 1.23 for ordinary upgrades. It rounds each rank separately, sums the eligible bundle and applies the rarity premium and applicable discounts. The Uncommon bundle adds two ranks, has a 1.03 premium and receives the Balanced discount.

Locking captures the slot quote. Restock preserves a locked eligible card and may replace an ineligible one after a frame, rank-cap or availability change. An unlocked slot is quoted again at the current stage. The reproducible fixture establishes the source of the reported price scale. It leaves the player's observed changing lock unresolved. Phase 2B should track the raw offer, slot, rarity, frame eligibility, lock bit and host quote across restocks and reconnects, then compare affordability to stage income.

## Deliberate difference at the integer limit

When coin credits, earnings, refunds or reroll calculations exceed the positive signed-integer range, the migrated paths saturate at the supported ceiling. Historical signed arithmetic could wrap. This protection is covered by BalanceLimitsTest. No intentional price, income, attack or progression change was made to the default game within the compared range.
