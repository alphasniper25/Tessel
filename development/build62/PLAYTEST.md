# TESSEL Alpha 18.14 · Build 62

## Stage shop

A Machine Gun with its regular ranks exhausted can now roll Reserve Power, Reserve Hull and Reserve Drive before stage 15. The normal stage-15 unlock still applies to every tank. A free roll consumes one refresh and zero coins. When all effective ranks are complete the button explains why rolling has ended and preserves the refresh.

Open Passives between stages. Each Gem layer opened on the main-menu tree unlocks eight temporary ranks on the matching branch. Tap its outer node or Expanded ranks, then spend run coins to buy a rank. The first costs 120 coins. Damage, firing or replacement, repair, movement and coin value gain one percentage point per rank. Trade and Refresh reduce new card quotes and paid rerolls by half a percent per rank. The simulation applies the relevant timing to drone and melee tanks. Each new campaign begins with zero temporary ranks. Permanent Gold and Gem purchases remain in the account.

## Tank research and XP

On an owned tank, tap a stat and Buy rank to purchase a rank and any required gate together for the displayed Gem total. More upgrades opens the exact tank and shared family branches. Ability includes techniques, drone commands and shared links. The level-10 prestige requirements still apply to the outer mastery rings.

Loadout saves the equipped mastery lanes and active ability for each hull and the starting command for each drone tank. Previously purchased equipment starts equipped. New solo and co-op campaigns use the saved loadout. An existing checkpoint keeps its combat equipment.

The stage shop shows earned XP for the tank that cleared the encounter or its saved total. A short clear with damage, a kill or a revive now awards at least one XP. Idle seats receive none. Unranked test runs identify themselves in the shop. The tank research panel shows XP remaining until the next level.

## Verification coverage

The regular test suite includes Build 61 checkpoint reads, stage 13–15 stock recovery, a free reroll and reserve purchase, duplicate request rejection, seven temporary upgrade lanes, multiplayer seat isolation, save round-trips, quick-clear XP, Gem checkout, and loadout persistence. The native UI tests resume a 19/27 HP Machine Gun with 808 coins, reroll its empty shop and purchase a temporary passive. Other tests tap a Gem checkout, change equipment and open the shared family catalog.

Checkpoints with temporary expansion data use format 12. This version reads the previous campaign formats. The optional co-op gate message and trailing recipient shop data keep the existing relay and lobby version.
