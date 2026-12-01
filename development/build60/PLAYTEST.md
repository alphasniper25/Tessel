# TESSEL Alpha 18.12 · Build 60

## Passive tree

Home → Progression opens the connected passive map from Build 58. All 60 permanent core skills and all seven Gem expansion branches share one pannable, zoomable canvas. Tap **Gem expansion** or select a named branch to inspect its next purchase. The inspector explains the outer Gold skill needed to start a branch. Buying a Gem gate reveals eight connected Gold ranks and selects the first new rank. Each track retains Build 59's six layers and all previously purchased ranks.

## Tank research

Select **Tanks** from the passive map. Tap the parent or a child hull, or swipe the map, to navigate the discovered lineage. Each owned hull has three concentric rings containing its damage, rate and specialty upgrades. Select an icon to inspect its effect, price and requirements. A padlock marks a future ring.

| Research ring | Opens when | Gem stat ranks per branch |
|---|---|---|
| 1 | Buy the tank's research root | 1–16 |
| 2 | Play that tank to level 10 and confirm its first prestige | 17–40 |
| 3 | Play it to level 10 again and confirm its second prestige | 41–64 |

Each group of eight ranks has a Gem gate. Earlier ranks in the same branch must be purchased before later ones. Prestige restarts that tank's XP at level 1 and preserves its Gem purchases. Other tanks retain their XP, purchases and prestige. A further prestige after ring 3 grants the existing power bonus. Owned saves from earlier builds keep their effects, including previously bought high ranks.

An owned tank gains one mobility research count every three earned levels. Completed prestige cycles count toward that total. The inspector shows the tank's actual movement speed in arena units per second. Abilities, drone commands and shared upgrades remain available under **Ability** using their existing Gem prices. The player-facing licensing menu has been removed.

## Verification

The native interaction tests exercise the normal Home route, Gem and Gold wallet debits, unlocking the first Gold rank, tank navigation, level-10 prestige and both outer rings. The save tests exercise previous purchases, per-tank isolation, both prestige transitions, the 64-rank ceiling and movement speed before and after a reset. Native captures are taken at 640 × 320 dp and 914 × 411 dp. These checks use the Android test runtime. No physical-device install or two-phone test was performed.

![Passive map, Gem branch, and the final tank ring before and after prestige](research.webp)
