# TESSEL alpha 18.21 · Build 69

## Tank tree and battle controls

Choose an owned tank in Tank research. Its header shows the selected frame with the player's hull and paint. The overview and core show Standard and the frame's alternate mode. Tap the core to equip its active ability or configure drone commands. The starting loadout applies to solo and co-op runs. A restored run retains its saved firing mode. In combat only the equipped active ability has a tank control.

**Upgrade all** previews the number of stat ranks, earned upgrades and Gems for the selected tank. Confirmation buys affordable ranks across its four stat lanes, starting with the lowest ranks. It uses earned upgrades first and respects the tank's existing prestige tier. Abilities have their own purchase control. With Admin unlocked, **Max tank tree** is also available in the tree header.

## Workshop and Garage

Colors, Bodywork, Attachments and Effects each have four rotating offers when sufficient unowned items are available. Stock refreshes every four hours on UTC boundaries. Full-hull paints have their own Colors shelf. Paint trim and liveries sit under Bodywork. Buying an item removes it from that rotation. One remaining item on each populated shelf is on sale. The purchase control and wallet use the same validated quote, rounded down to whole coins or Gems. The Garage filters the owned collection by those same categories.

| Special body | Regular Gem price |
| --- | ---: |
| Tracked crawler | 12 |
| Hover chassis | 16 |
| Wedge chassis | 18 |

Existing owners keep their purchases. Coins & Gems retains the rewarded-ad choices and disabled real-money previews from Build 68.

## Tracks and muzzle effects

Ground tanks leave paired tread impressions spaced by distance travelled. The movement-facing chassis can turn independently of the turret. Equipped afterburn trails use the same rear contact points, and marks fade when the tank stops. Hover bodies use an equipped wake. Lower effects quality omits the trail and uses a simple muzzle flash.

Muzzle flashes follow the firing barrel for their short lifetime, including during strafing. Alternating fire flashes just the active barrel. Cosmetic previews use the barrel mount coordinates, and combat draws the flash over the barrel tip.

## Compatibility

This beta uses the Build 68 package and signing identity. All players should update together. The Android lobby recognizes the new client rules while retaining the alpha 18.6 relay and wire version 36. No multiplayer deployment or checkout configuration is required.

## Verification

- Android regression suite against the frozen relay fixture: 547 passed, five opt-in cases skipped. Gradle also assembled the beta APK.
- Native UI and rendering suite: 44 passed. Reviewed the four-offer shelves, tank preview, mode selector and Upgrade all confirmation at phone landscape sizes. The renderer test covers a firing barrel during movement and changes of aim.
- Relay, gateway and TLS suite: 13 passed. Balance schema: four passed. The configuration, migration, serialization and gameplay balance audits passed.
- The APK passed Android signature v2/v3 and ZIP alignment verification. Package: `com.kreatonik.tessel.debug`; version: `1.1.0-alpha.18.21` (69).
- Signing certificate SHA-256: `9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19`.
- APK SHA-256: `45a5801e2b19ff745cbf363d8fcf53b16069def01559b0a8e9f732590a9040ad`.
- Tests ran on the host. A physical-phone install and a two-phone live session remain unverified.
