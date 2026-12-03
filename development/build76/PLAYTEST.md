# TESSEL alpha 18.28 · Build 76

## Play nearby

On one phone choose Play nearby and Host local room. Open TESSEL on the other phone and hold the backs together. NFC sends the discovery identifier and the join proof. Once the guest appears, both players can choose their loadouts and ready up.

For a phone without NFC, the host taps Show join code. The guest taps Join with code, selects the host and enters the six digits. The local advertisement carries the host name, game name and a random identifier. The entry code stays off the advertisement. Public and Private remain options in Server play.

Bluetooth and Nearby permissions are required for local discovery. Wi-Fi is optional. With Wi-Fi switched off, the app requests a non-disruptive Nearby connection and skips the direct LAN upgrade. With Wi-Fi available on both phones, the game can upgrade to its direct socket on a reachable local network. Internet access is unnecessary for a nearby match.

## Multiplayer performance

Build 74 increased a full Mothership fleet to 96 physical drones. Build 75 sent a slot index, position, orientation, HP and visual pulse for every live unit on each snapshot. Build 76 groups eight slots under a bitmap and packs common HP and pulse values into a byte. A full undamaged fleet occupies 602 bytes of drone state, down from 867, before packet compression. Guests interpolate occupied slots. Tank appearance, finishes and all fleet positions remain visible.

The host checks whether a Nearby transfer or direct socket can accept a snapshot before encoding it. When Nearby reports low bandwidth, the host sends that guest 15 updates per second during ordinary combat. A healthy link can receive 30. The simulation continues at 60 ticks per second. During a burst, up to four decorative drone events per owner are forwarded to each guest per successful update. Drone HP, collisions and kills are still decided by the host. The fleet also calculates its shared targeting limit once per owner each tick.

## Test results

A deterministic two-player stage-41 fixture deployed a 96-drone fleet, introduced 80 enemies and captured 60 consecutive updates at two-tick intervals. Encoding the same world states as Build 75 produced 94,137 bytes after transport compression. Build 76 produced 85,174 bytes, a 9.5% reduction. Both formats decoded to identical drone positions, headings, HP and pulse values in every captured update. This measurement excludes internet or radio conditions and does not measure phone FPS or latency.

The Android suite ran with the isolated Build 54 TLS relay. Of 590 tests, 585 passed and five opt-in tests were skipped. New tests cover an NFC invitation through Android’s emulated card service with the in-app Wi-Fi option disabled, the optional join-code UI, snapshot backpressure, per-guest low-bandwidth pacing and the matched fleet comparison. Physical NFC alignment, Bluetooth-only compatibility on particular phone pairs and two-phone frame pacing still need a device playtest.

Use Build 76 on each phone in the match. The online relay and deployment files are unchanged.

## Signed playtest APK

Android build tools verified APK signatures v2 and v3, alignment, package com.kreatonik.tessel.debug, version 1.1.0-alpha.18.28 and version code 76. The signer matches distributed Build 75.

- APK SHA-256 `e00f66c626a490e9be0fb8e8efabd8cf611311b2b24261cfce1c10f2caede377`
- Test signer SHA-256 `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`
