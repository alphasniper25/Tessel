# TESSEL alpha 18.23 · Build 71

## What to try

- Start a campaign as Basic. Stay Basic through the stage 35 clear to discover Prism Railgun, Dreadnought and Tempest and choose one. The unlock applies to the pilot who reached the shop as Basic. Older Basic runs that passed stage 35 get the choice at their next eligible boss shop. Prism’s rail pulse uses its projectile radius.
- Open a tank core at tank level 9 to equip its family specialist. Basic gains Rangefinder, multi-barrel frames gain Rolling Barrage, rapid-fire frames gain Pressure Feed, precision frames gain Long Focus, cannons gain Breech Loader, drone carriers gain Wing Command and ram frames gain Ramming Charge. The core also grants permanent Point Defense. Gunfire intercepts a weaker hostile shot. Drones and ram frames can intercept at the hull on a cooldown. Existing runs retain their earned Point Defense perk.
- On the final rank of a repeatable upgrade, rarity can still improve the amount gained. A Legendary final damage rank contributes 250% of a common rank. The preview and checkpoint retain the bonus. The Stats tab displays weapon impact and reload outside temporary boosts. Heavy Rounds still grants damage and pierce and retains the current firing rate.
- In the between-stage Passives tab, Fortune includes Pickup magnet (+1.5% reach per rank) and Repair includes Hull capacity (+1 max HP per rank). Each has its own 69-rank limit with all six account layers open. Run ranks cost 12 coins for the first and 340 for the last.
- Browse six offers per workshop category when inventory allows. Each four-hour rotation includes sale prices. The 100 additions comprise 20 each of muzzle flashes, impact effects, attachments, liveries and colors. Some muzzle and impact designs cost Gems. The garage groups owned items by slot, including tracks and on-hit effects. Muzzles attach to the actual firing barrel and scale with its width. Co-op players share their hull, paint, livery, fittings, muzzle, impacts and tracks.
- In Server play, entering the sixth room-code character submits immediately. Done and Join also submit a complete code. Private games use the existing relay. Public games use a separate HTTPS directory. Public → Directory accepts the directory origin on each phone. Hosts renew listings while the room is open. Full rooms leave the browse list, abandoned leases expire after 60 seconds, and the host withdraws the listing on leaving setup. The directory routes ship in the separate accounts service. This beta has no default live directory configured.
- The Home Campaign and Play Together buttons use text without the decorative tank illustrations. The Coins & Gems shelf shows bundle size and amount in an adaptive grid.

## Verification

The full Android regression run registered 562 cases. 557 passed and five opt-in cases were skipped. The new stage 41 loopback test created a host and a guest over a pinned-TLS copy of the frozen 18.6 relay. The guest activated Field Repair at 151 of 270 HP with 90 enemies present. Both host and guest observed the healed hull. An independent simulation checked per-seat equipment and a bounded snapshot cadence for 96 enemies. The guest now indexes predicted hits and pickups by entity ID. Busy hosts pace motion snapshots and back off briefly when a link rejects a send.

Checks also covered the two new passive tracks through rank 69, replayed purchases, all 100 cosmetic purchases, equipment persistence, secret discovery and the final-rank Legendary bonus after restore. The standalone relay suite passed 13 tests, the separate account/directory suite passed nine, and the balance schema suite passed four. Balance generation, compatibility fixtures, economy and storage audits and edited-configuration probes passed.

Physical phone frame times, a live internet co-op session and deployment of the public directory are outstanding. Every co-op player needs Build 71 for this playtest.

## Android update

| Field | Verified value |
|---|---|
| Application ID | com.kreatonik.tessel.debug |
| Version name / code | 1.1.0-alpha.18.23 / 71 |
| APK signatures | v2 and v3 |
| Certificate SHA-256, matching Build 70 | 9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19 |
| APK SHA-256 | 54b5be2ca91630a96ebec857b398943ec2ae59fd90fa3715d6a41113720d3578 |
