# Skill tree rework

The checkpoint starts from the signed Build 104 source. Build 103 is the archived public rollback baseline. The rework uses the same package and save epoch.

## Campaign tree and saves

- Expanded campaigns still draw the full native class tree. Gear appends nodes after each existing lane. The original node positions, fit scale, and pinch gestures stay available. Panning reaches the new outer ranks.
- Skill Affinity uses a stable seed from the existing equipment roll. Older items without a stored visual roll use their durable inventory ID. The seed and weighted pools form part of save compatibility. Gear previews and purchases resolve the same affinity, and Forge rerolls preserve it. Affinities grant one through six ranks based on rarity. Incompatible lanes fall back to Movement Speed. The locked run loadout drives the additional ranks for each seat.
- Promotions consume coins, increase one owned rank's rarity, and apply the incremental effect. Existing checkpoints contain an aggregate rank bonus and omit the original tier of each purchase. The migration infers a tier distribution for these old ranks and preserves the exact stored aggregate effect. New ranks retain their tiers. The current reader accepts old checkpoints. Keep a pre-update copy for a binary rollback because the old reader cannot open the new progression record.
- The shop tests future eligible ranks and meaningful promotions separately from the current stage's effective cap. Co-op keeps its existing packet layout and server relay. Current clients recognize new promotion information through the existing shop fields. Frozen relay and host/guest checks cover the online protocol path locally.

## Class progression and melee

- Class experience and permanent level bonuses continue on their original progression. Class ability entitlements now use a class achievement or a direct Gem purchase. Choice IDs, previously valid selections, and Prism's wide-beam effect carry through. [Ability roster](CLASS-ABILITY-ROSTER.md)
- The seven existing melee classes keep their IDs and roles with native directional, triple-ram, saw, spiked, reinforced, and double-shell geometry. The defensive shield is independent. Rotation runs on simulation ticks. Contact slows the saw and the hit budget is independent of the number of visible teeth. [Simulation commands](SIMULATION_GUIDE.md)

The paired melee run measured 252 fresh-world cases per build. All 56 Twin and Overseer controls matched. Late Hard survival averaged 100.1 seconds, compared with 113.7 in Build 104 and 39.7 before retuning the new weapons. Late Impossible survival was 11.1 seconds versus 11.0, with zero victories in both builds. Late Normal survival declined from 159.8 to 120.1 seconds. These fixtures measure a synthetic pilot. The per-role data are under `Builds/Balance/r4-ram-paired`. Current weapon modes survive stage changes. Reopening a saved checkpoint starts in Manual or Blade On.

## Progression calibration

The fast model and native campaigns use the real production shop API. The fast model advances synthetic shop states with calibrated income. Its counts measure progression trajectories. Native engine runs and physical playtests are separate evidence.

The matched fast screen covered 1,000 trajectories per variant and 35,000 visits per variant at stages 6 through 40. Meaningful offers appeared in 58.67% of baseline visits, 100% with promotions, 77.82% with affinities, and 100% with both. Each modeled variant recorded zero true whole-tree caps by stage 20. The combined batch took 40.70 seconds and used about 152 MiB of summed worker peak heap. That observed rate projects approximately 11.8 hours per million trajectories before storage overhead. The paired study used smaller measured batches.

The release validation includes a deterministic stage-six Rammer regression. It checks that an empty stage-gated pool with reachable future nodes never reports completion. It also checks promotion cost and replay, the five-node Legendary Movement Speed case, preview consistency, and per-seat purchases.

The corrected 132-run native holdout recorded affordable, meaningful offers in 2,200 of 2,200 combined visits and 1,462 of 2,545 baseline visits at stages 6 through 40. Stage 20 reach was 64 of 132 combined versus 79 of 132 baseline. Campaign victories were 19 versus 18. The study retains the current prices while reporting the survival tradeoff for tester review. [Full progression study](balance/R5-PROGRESSION-EVIDENCE.md)

## Release validation

- Build 105 was published from `c1bdb4540a18c955939c76ccfef9f019e8720adf`. The signed APK is 9,744,507 bytes and matches the original TESSEL test certificate, package `com.kreatonik.tessel.debug`, and increasing version code 105.
- Release run `20261212-104621-c08454bcca2847bfa35520e6c3c1c945` passed 840 Android regression tests, 78 native screenshot tests, 38 Python tests and all 70 integrity pins. Three opt-in Android tests were skipped. The matching `Builds/Logs`, `Builds/Validation` and `Builds/Previews` folders contain test reports and 339 PNGs, including `r4-body-geometry/mounted-hulls.png`.
- The signed DEX retains the `WorkDatabase_Impl` public no-argument constructor. The public Build 105 APK downloaded with matching SHA-256 `26fe2716ec46636e34a8e3f86ca5f1facd588fa9872ea2738eab211aaf59a9c5`. Build 103 updater discovery, package, version, certificate and the three companion assets were verified. [Experimental release](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-experimental) · [Build 103 rollback](https://github.com/alphasniper25/Tessel/releases/tag/tessel-test-rollback-103)
- No physical Android device was attached for this release. In-place installation, real device frame pacing and live two-phone co-op remain open. Source, Wire 40 fixtures, relay pins and server files were checked locally.
