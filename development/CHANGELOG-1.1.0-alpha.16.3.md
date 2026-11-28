# Alpha.16.3 / build 43 candidate — tank-aware card balance

Base: signed build 42. Original three-card shop and original skill tree preserved. Serialized upgrade IDs, prices, rarities, rank ownership, missions and checkpoint format unchanged. Solo and co-op shop labels adapt to the current frame. Normal Damage becomes Drone Damage or Ram Impact without losing paid ranks. Existing incompatible-rank refund remains 70%.

All five drone frames: +30% contact damage, 9–12% faster serial replacement, 0.30s minimum interval, unchanged health and capacity. Prevent ineffective capped range/replacement and regeneration purchases.

Seven melee frames: about 35% lower base impact, shield recharge 0.75–1.15s before upgrades, 0.50s minimum. Shielded splash 45% -> 25%. Actual voluntary movement toward an enemy required for ram damage. Stationary shield still works. Non-melee retaliation unchanged; melee Shockwave requires movement. Wire 30 rejects earlier combat peers. Physical-phone balance needs testing.

Full-wing aggression: all living drones autonomously pursue attackable targets inside command range. Manual aiming prioritizes enemies in the aim cone, otherwise falls back to the nearest target. Orbit and proactive interception are idle-only. Physical interception remains active in combat. Shared owner target scan, bounded pool and no projectile emission are preserved.

## Fixed weapon mounts and visual audit

Shared immutable hull-relative mounts drive the native tank artwork, actual host muzzle positions, joining player prediction, remote volley visuals and drone launch origins. Twin/Triplet/Focus/Quad Guard/Gatling/Artillery fire parallel, Fan/Quad/Tempest are explicitly angled, Crossfire fires in four directions. Single-barrel precision, heavy cannon, and flared rapid-fire silhouettes are distinct. All five drone families display launch ports corresponding to their live-unit slots; melee hulls remain barrel-free. Basic legacy multishot also draws the actual number of barrels; cosmetic sleeves do not affect shot geometry. Existing damage, reload, range, IDs, evolution paths and card economy untouched. Shot placement changes may affect practical hit rates. Full regression and native 33-frame gallery required before APK distribution.
