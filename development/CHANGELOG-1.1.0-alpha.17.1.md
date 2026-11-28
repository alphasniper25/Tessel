# TESSEL Alpha.17.1 — Build 45
Baseline: Build 44. Card shop, ability tree, permanent research and original run skills unchanged.
- Developer Options > Shop presentation > Ability tech tree toggle, synced with normal Settings and live shop.
- Twin and Triplet remain straight parallel; Focus converges at 13 hull radii (182 arena units). Gatling (Machine Gun -> Minigun) fires outward, 0.42 rad separation. IDs and progression parents unchanged.
- Destroyer 168 u/s, Annihilator 126 u/s, Artillery 196 u/s before legacy velocity upgrades (normal 700). Native caliber 1.65x, 2x, 1.45x respectively. No cannon projectile enemy knockback; defensive player hit-shove remains. Actual round shell rendering.
- Hull-local caliber geometry, shared by renderer, host, joining pilot, remote ghost shots, and previews. Wide parallel mounts are joined by a rotating turret yoke. Actual barrel dimensions use current projectile diameter. All normal and max caliber geometry tests and native screenshots.
- Secret frames: +6 hull, base regen 8s. Prism damage per shot unchanged, rate .72 -> .82. Dreadnought .45 -> .53 damage multiplier, faster drones and replacement. Tempest .69 -> .82 damage and 1.65 -> 1.85 rate. Shared elite chassis accents cyan/violet/gold.
- Wire 32, no save layout changes. Test build only; original permanent signing identity; no private key in CI. Balance values provisional.
