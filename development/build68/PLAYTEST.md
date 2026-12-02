# TESSEL alpha 18.20 · Build 68

Install the signed APK over Build 67. Everyone in a co-op room needs Build 68. New rooms default to Normal. The host can select Easy, Normal, Hard or Impossible before anyone joins, on local Wi-Fi or via the existing relay. Changing the selection clears all ready votes. Resumed rooms use their saved difficulty. New rooms run the cooperative campaign.

## Tank modes and abilities

Tap an owned tank's core to set its starting mode. In combat, tap **Mode** to switch on the alternate setting and **Alt** to return to Standard. The selection applies to that frame and carries through a saved run. **Boost**, **Aim** or **Ability** activates the separate timed skill. Unequipping that skill in the tree leaves the mode available. Purchased stats apply automatically, including purchases a player unequipped in Build 67.

| Frame | Alternate mode | Separate active ability |
| --- | --- | --- |
| Twin | Alternates barrels 1–2 at the normal total shot rate | Twin Overcharge temporarily increases shot damage |
| Triplet | Cycles barrels 1–2–3 | Trident Surge temporarily increases shot damage |
| Machine Gun | Streamline gives 15% more shot damage and 10% slower firing | Overdrive temporarily increases firing rate |
| Precision | Long shot gives 20% more range and 10% slower firing | Precision aim assist with a range bonus |
| Heavy cannon | Heavy shell gives 20% more damage and 15% slower firing | A timed shell damage boost |
| Melee | Ram stance gives 20% more impact and 10% lower movement speed | A frame-specific pulse. Rammer also reflects incoming shots |
| Drone | Strike wing gives 15% more drone impact and 10% lower movement speed | A timed drone impact boost. Assault, Focus and Guard are independent commands |

All 33 frames have individually named and ranked abilities. Related frames share mode mechanics. Admin → **Max tank tree** unlocks every frame, reaches prestige 3 and level 10, fills all four stat lanes to rank 69 and the abilities to rank 96, and grants the bridges and drone commands. It preserves the wallet, general passive tree, cosmetic inventory and unrelated Logbook entries. Repeating the operation grants nothing extra.

## Bosses

Regular enemy waves pause on boss stages. The Lancer keeps its charge warning, Apiary keeps its own drones, and the Core can call reinforcements during its hidden phase. Stages 5–15 retain their previous boss health. From stage 15 to stage 50, additional health grows linearly, reaching +18% on Easy, +40% on Normal, +65% on Hard and +90% on Impossible, relative to Build 67 at the same difficulty and party size. These are first-pass beta settings.

Players discussing Risk of Rain 2's False Son liked its animation and disagreed about the pressure of taking melee attacks while keeping cover from a laser. In a Hades discussion, a player who struggled with the double boss described getting farther after other players explained target priority and the spear cue. For TESSEL, these discussions supported preserving recognizable boss patterns and removing unrelated attackers during them. They are small discussion samples. [Risk of Rain 2 discussion](https://steamcommunity.com/app/632360/discussions/0/565870281449567189/) · [Hades discussion](https://steamcommunity.com/app/1145360/discussions/0/598531619385584065/)

## Shop

Up to four cosmetic offers share a four-hour UTC timer. Buying removes that offer until the next rotation. The Garage equips and clears each owned cosmetic slot. Added Tracked crawler, Hover chassis and Wedge chassis bodywork, Sensor dishes and Armored skirts, and Solar lance and Ion rings muzzle effects. Muzzle flashes originate at the barrel that actually fired.

Coins & Gems contains two rewarded-ad choices. A completed test ad grants **30 shop coins** or **1 Gem**. The two options share a budget of two redemptions per UTC day. Paid packs are previews in the friends beta. The six proposed euro tiers were compared with the Slovenian store listings for [Clash Royale](https://apps.apple.com/si/app/clash-royale/id1053012308) and [Brawl Stars](https://apps.apple.com/si/app/brawl-stars/id1229016807).

| Sample price | Coins | Gems |
| ---: | ---: | ---: |
| €0.99 | 500 | 8 |
| €4.99 | 2,750 | 45 |
| €9.99 | 5,750 | 96 |
| €15.99 | 9,600 | 160 |
| €29.99 | 19,000 | 320 |
| €49.99 | 34,000 | 575 |

For a future Play test, register the consumable one-time products named in DepotCatalog, configure the separate account service with TESSEL_PLAY_PACKAGE and Android Publisher application-default credentials, and build with the Gradle property tesselBillingOrigin set to its HTTPS origin. Product IDs follow tessel_coins_AMOUNT and tessel_gems_AMOUNT. The configured client displays the prices returned by Play. It credits a verified purchased token to its bound wallet before consuming it. Pending, unknown and mismatched purchases cannot grant currency. Build 68 omits the origin. No Play account, product or live service was configured for this release.

## Verification

The full Android run used an isolated pinned-TLS gateway built from the alpha 18.6 relay. The regression tests cover room settings, ready votes, host and guest barrel order, independent modes and abilities, profile and checkpoint round trips, legacy stat preferences, scoped admin grants, rewarded shop receipts, rotation, and boss waves. Native Android rendering tests cover shop layout, core controls, active-barrel geometry and muzzle-effect pixels. Four balance schema tests, the Kotlin balance and compatibility audits, 13 relay tests and 8 account-service tests were run separately.

Handset installation, a physical two-phone session, Google ad fill and live Play checkout were outside local test coverage. The checkout requires a future Play Console setup and an end-to-end licensed tester purchase.

The Android regression task reported 550 cases, with 545 passing and five opt-in profiling or long-running audit cases skipped. The separate native screenshot task ran 42 cases across two landscape sizes. The balance verification compiled the game with 13 intentionally edited configuration values and checked their effects. The checkpoint and wire compatibility fixture hashes match Build 67.

Package `com.kreatonik.tessel.debug`, version code 68, version name `1.1.0-alpha.18.20`. Android apksigner verified the signature and the signing certificate matched the distributed Build 67 APK. APK SHA-256 `b50e9b1fb826d428a0b8228ccab745c28f9c67cb19c045c93a3f60ff3003cf3e`.
