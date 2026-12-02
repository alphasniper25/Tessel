# TESSEL alpha 18.25 · Build 73

Install the signed APK over an existing TESSEL test installation. Every co-op player needs Build 73. The searchable lobby work from Build 72 is included.

## What to try

- In the between-stage Passives tab, tap a visible branch tip to inspect it. Firepower has Damage and Firing, Mobility has Movement and Bullet speed, Repair has Regeneration and Hull capacity, Trade has Card discount and Field medicine, Fortune has Coin value and Pickup magnet, and Refresh has Reroll discount and Rarity tuning. Account Gem layers open the ranks for that branch. Six layers allow 69 independent ranks per endpoint. Both run trees zoom out to 40%.
- Tap Buy for one rank or hold to purchase successively faster using the latest price. Releasing stops purchases. Each purchase checks the selected endpoint, expected rank, wallet, layer and shop state. Single-use nodes can be bought once.
- With two ranks left on Fire rate, reroll or lock an offer. All five grades remain eligible. A Legendary five-rank bundle fills the remaining two spaces and grants 250% of Common strength on each of those two ranks. Common, Uncommon, Rare, Epic and Legendary repeatable ranks grant 100%, 120%, 150%, 190% and 250% strength respectively. Previous purchases retain their bonuses after resuming.
- The Stats tab shows bullet damage, expected damage per second across all barrels including critical hits, reload, range, diameter, pierce, bullet speed and critical stats. Actual damage per second depends on hits. General prestige now reaches four. Each prestige adds 24 critical training points and filled combat tracks add up to 15 more, capped at 95 points. A Basic tank at fourth general prestige reaches 100% critical chance and a 4.35× critical multiplier before run upgrades.
- Owning a drone tank core unlocks Assault, Focus and Guard on that frame. Tap the drone command in battle to cycle through them. Applicable frames include Overseer, Overlord, Swarm, Mothership and Dreadnought. The tank's alternate mode and timed ability have separate controls. Under Settings → Controls → Customize battle layout, drag Pause, Ability, Tank mode or Drone mode, select a size, then Save.
- In Shop → Coins & Gems, five completed ads share one daily allowance across both currencies. Coin steps pay 30, 40, 50, 60 and 70. Gem steps pay 1, 1, 2, 2 and 3. The next UTC day resets the allowance. The starter packs preview 50 coins or 2 gems for €1.00. Google Play supplies actual checkout prices for configured products. The purchase verifier recognizes both the new packs and outstanding purchases of older products.

## Verification

The full Android run registered 574 cases. 569 passed, five opt-in cases were skipped, and none failed. Regression coverage includes normal Fire rate rerolls with two ranks open, all five grades, the preview and applied stats, a real Build 71 save fixture, co-op snapshot round trips, guest tank-mode ownership, buying while held, HUD dragging and persistence, fourth prestige, and ad-reward replay. The 13 relay checks, seven lobby-directory checks, nine account-service checks and four balance schema tests passed. The generated balance bindings and compatibility fixtures passed verification.

The Android package is com.kreatonik.tessel.debug, version code 73. APK signatures v2 and v3 were verified against the existing TESSEL test certificate. APK SHA-256 is 8f6327c40ff1ac6e1cbacbbf2ee821d984106830516b24aaf0ffff4afad39e2b.

Physical phone interaction, a live internet co-op session, ad delivery on a device and real Google Play checkout remain unverified. The rewarded-ad flow uses test inventory in this build. Firebase was outside this update.
