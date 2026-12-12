# Class XP and abilities

Class level still uses `CampaignBook`’s existing ten XP thresholds. Each three lifetime levels feed the existing scoped movement counts, capped and converted through `PassiveExpansion.percent`. Every earned level still funds one free rank purchase. Class Training and class inspection show the effective movement contribution after applying the existing cap and stacking, and Training displays remaining free ranks. Prestige, paid ranks and loadout choices retain their existing fields.

## Registry and routes

`TankAbilityRoster` uses the existing append-only class ordinal and two-bit choice. The registry ID is `4 × class ordinal + choice`. The effect and icon in `Techniques` and `AbilityIcon` are shared by Training, class inspection and the HUD. A named native technique retains its icon anywhere it appears. The two intentionally shared utility choices remain Field Repair (cross, immediate heal) and Drive Surge (double chevron, temporary movement). Signature effects and their rank curves remain the existing native implementations.

For every row, each column lists the eligible result for that specific class. **C** is cumulative cleared stages, **K** is the personal kill count in one cleared stage, and **B** is the minimum qualifying boss stage. Gems are fixed at **4 / 4 / 8 / 12** for choices 0/1/2/3 using the existing Gem economy. Achievement completion grants the entitlement automatically. Unranked receipts cannot advance it. The account purchase writes the debit and entitlement together before publication.

| Class ID and name | Choice 0 and icon/effect | Choice 0 | Choice 1 | Choice 2 | Choice 3, effect and objective |
|---|---|---|---|---|---|
| 0 · Basic | Target Assist · Crosshair · manual-priority aim assist and shot damage · 36s base recovery | C1 | C2 | K20 | Repulsor Wave · concentric rings · push and shot deflection · B20 |
| 1 · Twin | Twin Overcharge · Staggered barrels · shot damage · 36s base recovery | K20 | C3 | K26 | Rolling Barrage · diamond · faster firing · B30 |
| 2 · Machine Gun | Overdrive · Speed lines · shot rate · 36s base recovery | C2 | C3 | K22 | Pressure Feed · diamond · shot damage · B30 |
| 3 · Sniper | Deadeye · Crosshair · manual-priority aim assist and projectile range · 36s base recovery | C2 | C3 | K20 | Silent Running · crossed eye · enemies lose target · B30 |
| 4 · Rammer | Deflection Pulse · Diamond pulse · area ram damage and push · 30s base recovery | B15 | C3 | K18 | Repulsor Wave · concentric rings · push and shot deflection · B30 |
| 5 · Triplet | Trident Surge · Staggered barrels · shot damage · 39s base recovery | K22 | C4 | K28 | Rolling Barrage · diamond · faster firing · B40 |
| 6 · Quad | Quad Surge · Staggered barrels · shot damage · 42s base recovery | K22 | C4 | K28 | Rolling Barrage · diamond · faster firing · B40 |
| 7 · Minigun | Spool Up · Speed lines · shot rate · 33s base recovery | C2 | C4 | K24 | Pressure Feed · diamond · shot damage · B40 |
| 8 · Destroyer | Shell Overcharge · Bolt · shell damage · 36s base recovery | B25 | C4 | K22 | Rapid Fire · double arrow · faster firing · B40 |
| 9 · Assassin | Precision Lock · Crosshair · manual-priority aim assist and projectile range · 40s base recovery | C2 | C4 | K22 | Silent Running · crossed eye · enemies lose target · B40 |
| 10 · Overseer | Wing Surge · Wing · faster, stronger drones · 36s base recovery | K24 | C4 | K30 | Phase Wing · split wing · phase through hostile shots · B40 |
| 11 · Smasher | Shock Pulse · Diamond pulse · area ram damage and push · 34s base recovery | B25 | C4 | K20 | Repulsor Wave · concentric rings · push and shot deflection · B40 |
| 12 · Fortress | Repulse · Diamond pulse · area ram damage and push · 28s base recovery | B25 | C4 | K20 | Repulsor Wave · concentric rings · push and shot deflection · B40 |
| 13 · Focus | Focused Burst · Staggered barrels · shot damage · 33s base recovery | K24 | C4 | K30 | Rolling Barrage · diamond · faster firing · B45 |
| 14 · Fan | Fan Overcharge · Staggered barrels · shot damage · 35s base recovery | K24 | C4 | K30 | Rolling Barrage · diamond · faster firing · B45 |
| 15 · Crossfire | Crossfire Surge · Staggered barrels · shot damage · 38s base recovery | K24 | C4 | K30 | Rolling Barrage · diamond · faster firing · B45 |
| 16 · Quad Guard | Guard Surge · Staggered barrels · shot damage · 32s base recovery | K24 | C4 | K30 | Rolling Barrage · diamond · faster firing · B45 |
| 17 · Gatling | Gatling Overdrive · Speed lines · shot rate · 39s base recovery | K24 | C4 | K30 | Pressure Feed · diamond · shot damage · B45 |
| 18 · Suppressor | Suppressing Burst · Speed lines · shot rate · 32s base recovery | C2 | C4 | K26 | Pressure Feed · diamond · shot damage · B45 |
| 19 · Annihilator | Siege Charge · Bolt · shell damage · 42s base recovery | B35 | C4 | K24 | Rapid Fire · double arrow · faster firing · B45 |
| 20 · Artillery | Battery Charge · Bolt · shell damage · 33s base recovery | K18 | C4 | K24 | Rapid Fire · double arrow · faster firing · B45 |
| 21 · Ranger | Long Lock · Crosshair · manual-priority aim assist and projectile range · 32s base recovery | C2 | C4 | K24 | Silent Running · crossed eye · enemies lose target · B45 |
| 22 · Marksman | Marksman Lock · Crosshair · manual-priority aim assist and projectile range · 38s base recovery | C2 | C4 | K24 | Silent Running · crossed eye · enemies lose target · B45 |
| 23 · Overlord | Overlord Surge · Wing · faster, stronger drones · 40s base recovery | K26 | C4 | K32 | Phase Wing · split wing · phase through hostile shots · B45 |
| 24 · Swarm | Swarm Surge · Wing · faster, stronger drones · 30s base recovery | K26 | C4 | K32 | Swarm Hatch · three drones · temporary reserve wing · B45 |
| 25 · Spike | Spike Pulse · Diamond pulse · area ram damage and push · 32s base recovery | B35 | C4 | K22 | Repulsor Wave · concentric rings · push and shot deflection · B45 |
| 26 · Blitz | Blitz Pulse · Diamond pulse · area ram damage and push · 24s base recovery | B35 | C4 | K22 | Repulsor Wave · concentric rings · push and shot deflection · B45 |
| 27 · Landmine | Seismic Pulse · Diamond pulse · area ram damage and push · 38s base recovery | B35 | C4 | K22 | Repulsor Wave · concentric rings · push and shot deflection · B45 |
| 28 · Guardian | Guardian Pulse · Diamond pulse · area ram damage and push · 26s base recovery | B35 | C4 | K22 | Repulsor Wave · concentric rings · push and shot deflection · B45 |
| 29 · Mothership | Fleet Surge · Wing · faster, stronger drones · 38s base recovery | K28 | C4 | K34 | Phase Wing · split wing · phase through hostile shots · B45 |
| 30 · Prism Railgun | Prism Lock · Crosshair · manual-priority aim assist and projectile range · 41s base recovery | C2 | C4 | K26 | Broadside Rail · paired lines · wider native rail pulses · B45 |
| 31 · Dreadnought | Dread Surge · Wing · faster, stronger drones · 42s base recovery | K28 | C4 | K34 | Phase Wing · split wing · phase through hostile shots · B45 |
| 32 · Tempest | Tempest Surge · Staggered barrels · shot damage · 43s base recovery | K26 | C4 | K32 | Rolling Barrage · diamond · faster firing · B45 |

## Older saves and in-flight selections

Old ledgers migrate previously valid default, earned and paid abilities to explicit entitlements before applying the new achievement rules. Existing choice IDs map to themselves, including Basic Field Repair (1), Basic Target Assist (0) and Prism Railgun Broadside Rail (3). XP, class ownership, Gem balances, counters, prestige and loadout settings are retained. The new reader recognizes the old and new encodings inside the same bounded ability progress region. The previous binary cannot read the new ability progress records after a save. Keep a pre-update copy for rollback testing.

Prism Broadside Rail remains `RAIL_BURST`. It uses the original configured width multiplier on live projectile radius, original mount location, active window, recovery and standard damage/piercing behavior. Weapon-control modes remain separate from selectable abilities. The old ledger reader and existing run snapshots do not require a change to the multiplayer packet.
