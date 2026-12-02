# TESSEL alpha 18.22 · Build 70

## Patch notes

- The six Gem layers of each passive track now open up to 69 temporary ranks per run. Earlier layers still unlock eight ranks each. Original accounts and saves keep their purchased progress. Host and guest purchases check the quoted rank and wallet before charging.
- Fixed overlapping co-op messages for track purchases, campaign capabilities, revival and Gem-layer synchronization. Guests resend missing layer information when they reach the shop. Players can use the Passives tab while a free boss reward awaits selection.
- Tap a tank core to compare its original ability with Field Repair at tank level 4 and Drive Surge at level 7. Tap an available ability to equip it. Tapping a locked ability previews its effect and level requirement. Prestige retains access. Field Repair restores hull instantly. Drive Surge increases movement speed temporarily. One active button uses the equipped ability in combat.
- Tap a stat node for its own price, preview and upgrade. Multi-barrel gun frames offer simultaneous and alternating fire at the same target projectile rate. Gatling and Artillery can select the firing pattern independently of their combat mode.
- Hard shortens charge warnings. Impossible Dashers and Lancers charge immediately. The final Core uses its tracking beam more often on Hard and Impossible, with immediate beam onset on Impossible. The damaging beam trail and the Core's checkerboard attacks remain visible.
- Successively harder modes pay more for pickups and stage clears. Completed runs also scale account Gold by difficulty, including the amount shown on the result screen. The Shop and Garage have a separate Muzzles category with four rotating offers when stock allows.
- Multiplayer setup shows the room-code field, Create and Join together. In a room, the player list scrolls independently of difficulty, tank class, Ready and Start. Matchmaking requires the same build on all phones.

## Verification

The full Android regression run registered 556 cases. 551 passed, five opt-in profiling or extended balance cases were skipped, and none failed. The suite used an isolated pinned-TLS gateway from the frozen alpha 18.6 relay. The 13 standalone relay tests passed. No live server operation was performed.

Tests bought every one of the 483 guest ranks, repeated each purchase message and recovered the balances and ranks through snapshots and checkpoints at the previous cap and on both sides of rank 64. Tests also exercised level locks, real healing and movement speed, firing sequences on every multi-barrel gun frame, and the 740 × 320 dp setup and eight-player room layouts. Three additional native rendering scenarios passed for the core ability selector, Muzzles shelf, multiplayer setup and named-room preparation.

The following measurements use a solo simulation with a fixed seed. The coin comparison uses a stage 10 clear with 30 collected coins and 20 kills. The HP column is the first form of the stage 50 Core.

| Difficulty | Dasher warning ticks | Lancer warning ticks | Core HP, rounded down | Stage-clear coins |
| --- | ---: | ---: | ---: | ---: |
| Easy | 42 | 48 | 2,650 | 70 |
| Normal | 42 | 48 | 4,344 | 81 |
| Hard | 31 | 36 | 13,440 | 99 |
| Impossible | 0 | 0 | 29,265 | 126 |

Balance generation, schema checks, compatibility fixtures, economy and storage audits, and edited-configuration probes passed. There was no physical two-phone playtest for this build.

## Android package

| Field | Verified value |
| --- | --- |
| Application ID | com.kreatonik.tessel.debug |
| Version | 1.1.0-alpha.18.22 (70) |
| Signatures | Android APK v2 and v3 |
| SHA-256 of signing certificate | 9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19 |
| SHA-256 of signed APK | c1bcfd6f4a00abbea8e707233f93e229cf12755a2c7094b004944c333a781131 |
