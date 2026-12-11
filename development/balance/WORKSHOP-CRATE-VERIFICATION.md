# Workshop crate verification

The native Kotlin loot harness ran 20,000 purchases with seed 20261211. It alternated between single and ten-crate purchases using Gold and Gems. Each pool generated 55,000 rewards. The measured distribution supports keeping the proposed probabilities and the existing per-currency prices.

| Grade | Standard target | Standard measured | Legendary target | Legendary measured |
|---|---:|---:|---:|---:|
| Common | 40% | 21,803 | 0% | 0 |
| Uncommon | 30% | 16,562 | 0% | 0 |
| Rare | 18% | 9,940 | 55% | 30,165 |
| Epic | 8% | 4,412 | 30% | 16,522 |
| Legendary | 3% | 1,706 | 12% | 6,649 |
| Mythic | 1% | 577 | 3% | 1,664 |

Build 97 used one pool for both currencies with 49%, 27%, 15%, 6%, 2%, and 1% odds from Common to Mythic. Build 98 prices remain 150 or 1,350 Gold and 8 or 72 Gems. A Mythic item's 90 Gold and 2 Gems return at most 94.4% of one crate at the best bundle rates, even if both currencies are valued together. The master config validator rejects prices or salvage rewards that reach parity. Developer-generated and developer-funded items retain their test marker and pay no salvage.

The 20,000-run suite took 5.36 seconds after 110.72 seconds of native Kotlin preparation. A fresh 1,584-case campaign matrix across 33 tanks, four difficulties, six pilot styles and two purchase policies found no changes in mean survival, boss timing, campaign income, affordability or tactical decisions versus Build 97. It took 166.80 seconds after 112.86 seconds of Kotlin preparation. These are desktop JVM measurements. Forge and tank motion retain their existing rules. The [master equipment verification](MASTER-EQUIPMENT-VERIFICATION.md) includes the Build 90 baseline, Forge comparison and endurance runs. Full Impossible completion on a phone remains open.

Reproduce the crate sample with `python -B tools/balance/simulate.py loot --samples 20000 --seed 20261211 --workers 2 --out ../Builds/Balance/workshop-crates`. The output run is `garage-20261211-3693da096686-loot`.
