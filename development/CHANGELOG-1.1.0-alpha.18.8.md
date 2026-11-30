# 1.1.0-alpha.18.8 · Organic account research

Source-only Build 56 follows the Build 55 checkpoint. Android package and signing identity are unchanged. Build 54 remains the latest playable APK.

- Replaced linear account research layouts with a connected general web and a map of all 33 individual tank types. Local research cells and distant map views use the same fixed world coordinates.
- Added the 2-Gem tank core, five independently purchasable 3-Gem starter roots, actual parent requirements and four shared Gem purchases. Paid roots and discovered secret tanks migrate.
- Added bounded general and per-frame prestige, final mastery, requirement and reward previews, cancel and confirmed durable reset. New centralized settings govern prices, cycle length, thresholds, counts and stacking.
- Added a v7 ledger tail for exact ownership, archived legacy floors and independent counters. Existing wire 36, relay 2 and captured campaign profiles continue to work.
- Cached landscape Logbook catalog work and static art. Selected tank/enemy simulations respond to visibility, focus and lifecycle. Both demos remain animated.
- Added native screenshots, old-save and concurrency fixtures, geometry checks, payload capacity measurements and economy simulations.

[Verification, limitations and measured balance](organic/VERIFICATION.md) · [Full-size native captures](organic/previews/) · [Checklist](organic/CHECKLIST.md)

## Authorized Build 56 visual polish and packaging
- Replace the old multi-corner drone hull with a clean forward-pointing triangle, tank-style facets and a small circular core; subtly different proportions and internal trim for all five drone frames. Retain owner colors, rotation, health and pulse effects. Only DroneArt and its native gallery changed; no physical drone or balance changes.
- Owner explicitly authorized a signed debug test APK from GitHub Actions after validation. Preserve earlier source and release checkpoints; private test signing stays outside GitHub. Same-version phones recommended; v7 ledger cannot be read by older APKs. No Ubuntu redeployment.
