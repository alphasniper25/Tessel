# TESSEL Alpha.17.2 — Build 46

Base: Build 45. Preserve original cards, permanent research, 60-node connected passive graph, saved upgrade IDs, rarity ranks, prices, locks, heal and reroll transactions. Replace the alternative rank-list presentation with a full-window, zoomable, tank-centered graph: independent connected rank chains, spaced category branches, three real-offer shortcuts, clear owned/available/capped state, inspector beside the map, responsive stats grid without scrolling. Upgrades / Passives / Stats. Passives reuse the existing graph and purchase logic; the home graph is unchanged. Perk/evolution rewards remain their original mandatory card choices, not a separate tab. Original card shop remains selectable via Settings or Developer Options > Shop presentation > Upgrade map.

Drone Pierce and Caliber now convert to real Drone Penetration (extra distinct physically overlapping enemies per attack, bounded at 5) and Drone Size (+15% physical collision/interception radius per rank). Existing compatible purchased ranks survive drone evolution. No fake projectile cards for melee. Wire version 33; no checkpoint layout changes. No change to prior tank balance beyond these two drone conversions.

Validation: geometry and camera tests, actual Android screenshots, full regression suite, original test APK identity. No physical-phone playtest claimed.

Recovery revision: widen rank chains to 18 nodes per row to use more of the landscape viewport. Update codex regression for drone-compatible penetration/caliber and assert real contact behavior and preserved evolution ranks. No changes to passive graph, shop prices, save format, or upgrade IDs.
