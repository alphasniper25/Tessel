# TESSEL Alpha 18.15 · Build 63

The menu tank tree keeps its connected ring layout. The opening overview shows the tank’s damage and firing rate, drone replacement time or shield recharge. Tap the center to unlock, equip or improve the tank’s ability with Gems. Each stat node shows its value and the price of its next rank, including any required layer. Tank level, XP and prestige remain visible beside the tree.

A ranked solo or co-op campaign credits its final tank 2 XP on defeat or 8 XP on victory, subject to the level 10 cap. Stage XP still goes to the tank that cleared that stage. The finish transaction saves the XP and the result together. The results screen shows the amount actually credited. A continue prompt, save, abandoned run or unranked session earns no finish bonus.

## In-run upgrade rarity

Multi-rank offers fit the tank’s remaining useful ranks. If a carried or saved lock needs a smaller bundle, its quote can only decrease. All three shop slots, reserve upgrades and free rerolls use the existing purchase flow.

Each of the eight single-rank upgrades retains its original draw frequency and can roll any strength when drawn. Common, Uncommon, Rare, Epic and Legendary provide 100%, 120%, 150%, 190% and 250% of the Common stat increase. Prices scale with the benefit and rarity. Whole HP and healing gains round to the nearest point. Core Breaker adds 32% damage at Common and 80% at Legendary. The original reference rarity reproduces each upgrade’s previous effect, including on saved purchases. Drone Phase Capacitor uses the cheapest equivalent tier when command range or refill reaches its cap.

## Compatibility and verification

Checkpoint format 13 stores single-rank quality for each player when needed. The game also reads earlier saves. The host sends its existing exact quote and forecast fields to co-op players.

Regression coverage includes the two landscape layouts, Gem checkout, equipment, level 10 prestige, first-stage death and victory via the game view, duplicate finish prevention, disk recovery, capped and locked stock, all eight single-rank upgrades across five rarities, restored combat stats and co-op shop forecasts. Android unit and native rendering tests run under Robolectric. Physical handset and two-phone playtesting remain separate.
