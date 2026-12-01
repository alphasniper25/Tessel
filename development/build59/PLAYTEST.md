# TESSEL Alpha 18.11 · Build 59

This playtest updates the native Android menus and combat HUD from Build 58. Progression opens on the tank research map. The original passive skill star and the new level tracks are one tap away under **Passives**.

## Patch checklist

| # | What changed | How it was checked |
|---|---|---|
| 1 | Slide between segmented tabs, scroll the shop and Garage, drag the trees, or swipe in from the left edge to go back. Removed the menu paging arrows. | Rewards tab swipe and edge-to-Home touch test. Native layouts exercised under two landscape sizes. |
| 2 | Shop tiles show the item's appearance and price. Buying an item removes it from Featured and Catalog immediately. | Completed a checkout through the native UI, checked both lists, then equipped the purchase in the Garage. |
| 3 | Home has one Rewards entry. The daily gift is claimed inside Rewards → Daily. | Fresh launch, claim and already-claimed states checked through the app shell. |
| 4 | Passives opens on the 60-node skill star. Levels has seven tracks with 48 ranks per track per prestige cycle, in groups of eight. | Navigated from Home to the star and the Damage track. Checked prices, gates and completion in the ledger tests. |
| 5 | Developer **Buy All** fills the shop collection, current general progression and permanent tank research, including techniques, mastery, shared links and legacy purchases. Prestige stays a separate player-triggered reset. | Checked every tank, Workshop item and bridge, all general ranks and gates, repeated execution, saved balances and save/reload. |
| 6 | Each tank's research options are nearby circles. Related tanks sit further out. | Opened a mastery and an ability. Measured node bounds and separation at 640 and 914 dp. |
| 7 | Tap or slide to move one connected tank at a time. The parent stays visible on the left. **Find tank** highlights the next hop toward a discovered hull. | Traced several generations forward and back, followed the route to Triplet and swiped back to Twin. |
| 8 | Research uses true circles, straight connectors and equal angular spacing on each ring. | Native layout tests measured equal width and height and checked pairwise circle separation. |
| 9 | Research shows discovered tanks and their ancestors. Unknown descendants and secret hulls stay hidden, including in Find tank. | Fresh-ledger check hides Twin. Known-lineage traversal checked after discovery. |
| 10 | Developer **Discover All** reveals tanks, enemies, perks and upgrades. It preserves kill counts and does not purchase research. | Checked every catalog ID, a second call and the serialized ledger. |
| 11 | The Logbook shows a category or tier filter only when that filter has a discovered entry. | Checked Secret and Tier 4 before and after discovery. |
| 12 | Each discovered upgrade has its effect description and a live base-versus-rank-one demonstration. | Opened the Damage entry, checked its text and preview, and exercised both simulation states for all 31 upgrades. |
| 13 | Enemy demos show the attack, the player's remaining HP and the damage from the last hit. | Each of the 32 enemies landed a hit within its loop. Native renderer tests checked moving pixels for all 33 tanks, 32 enemies and 31 upgrades. |
| 14 | The game menus use flat surfaces, restrained highlights, original tank silhouettes and one focused selection. | Reviewed native captures of research, skills, shop, Garage and both Logbook detail screens. |
| 15 | Shop and Garage use the same cosmetic preview. Tank research, passive levels and the in-run shop share circle selection and an adjacent inspector. | Compared the native captures and exercised the shared components through their purchase and navigation paths. |
| 16 | The Garage shows owned appearances with equip actions. The slot filters are gone. | Purchased an item, scrolled to its tile in the Garage, equipped it and checked its equipped state. |
| 17 | The in-run upgrade tree uses connected circles for families and upgrades, with rank and purchase details in the inspector. | Opened a saved run at the shop, exercised tree selection, and ran the existing stock, compatibility and transaction tests. |
| 18 | Auto aim uses a 48 dp circular button with a 20% opaque background. | Measured the native control, activated it and checked its disabled cooldown state. |
| 19 | Regular Settings includes **Follow thumb**. Switching it off anchors both sticks where the touch starts. | Checked preference persistence, the clamped knob and resuming follow behavior. |
| 20 | A translucent countdown appears when the last enemy falls and uses the host's remaining stage-clear time. | Tested the last enemy, boss stragglers and the countdown in co-op snapshots, including existing pause flags. |

## Native previews

Tank research, the passive skill star, a level track and the in-run upgrade tree.

![Research, passive star, levels and in-run upgrades](research.webp)

The visual shop and Garage, followed by tank and enemy entries in the Logbook.

![Shop, Garage and Logbook](collection.webp)

## Verification environment

Android debug unit tests and native graphics captures ran with the repository's pinned Gradle toolchain, JDK 21 and Android SDK 37. The interaction and screenshot checks use Robolectric, including 640 × 320 dp and 914 × 411 dp landscape layouts. Physical-phone touch feel and a live two-device co-op session have not been tested for this patch.

The full Android run included all 538 tests, with the optional Logbook profiler, balance audit and native screenshots enabled. The balance schema suite has four tests, and the relay integration suite has 13. The storage audit exercises a ledger with 32,768 deep research IDs and 200 prior runs.
