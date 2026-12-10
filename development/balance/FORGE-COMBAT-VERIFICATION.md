# Forge combat and upgrade rarity verification

The Forge rolls 28 stat types from the master balance asset. The six gameplay categories have separate weights, and secondary and additional modules share the main module pool. Visual slots keep their appearance without gameplay rolls. Duplicate rolls use their highest contribution in full and add 55% of each further contribution before the configured per-stat cap. The same rule applies within a single item and across equipment pieces. Existing fixed bonuses and their conditional tank affinity migrate as one modifier.

The campaign uses the rolled values for projectile damage, fire and reload rates, velocity, caliber, piercing, critical chance and power, range, movement, hull, regeneration, incoming hit resistance, ram impact, magnet radius, pickup yield, kill-coin value, card and reroll prices, tank finish experience, drone impact, replacement, command range and hull, shield recharge, ability recovery, shop healing, and card rarity luck. Built-in barrel counts and geometry remain part of the tank and existing tree. Extra piercing from gear is capped at two targets. Gear increases gun firing rate by at most 26% or drone replacement rate by at most 30%. Ordinary accepted hits still cost at least one HP, and existing regeneration, shield, crit and drone ceilings remain in force. Coin pickup bonuses accrue over the stage, so fractional values do not round up on every coin.

## Native opening trials

The headless runner compiled the production Kotlin core and ran 1,188 scenarios at 60 Hz with seed 20261210. Each of the nine builds covered all 33 tank frames at all four difficulties. Specialists fill as many category-compatible slots as practical with maximum legal duplicate rolls. When a piece cannot roll a specialist stat, it keeps its seeded maximum-strength category rolls. All equipped trials use Mythic body capacity. The pilot begins at the chosen frame and stops at the first boss shop, death, or 180 simulated seconds. Starting projectile DPS is calculated by the production engine. The boss runs additionally include the actual melee, gun, drone and economy paths.

| Loadout | Starting projectile DPS | Shots/s | Regeneration interval, s | Initial HP | Opening coins earned | First boss clears | Impossible clears |
|---|---:|---:|---:|---:|---:|---:|---:|
| Empty | 11.43 | 3.51 | 16.24 | 14.23 | 440.76 | 91/132 | 6/33 |
| Damage | 14.17 | 3.51 | 16.24 | 14.23 | 470.17 | 99/132 | 9/33 |
| Fire rate | 14.40 | 4.43 | 14.85 | 16.53 | 521.23 | 106/132 | 16/33 |
| Critical | 12.91 | 3.67 | 14.85 | 16.53 | 523.39 | 101/132 | 12/33 |
| Piercing | 11.93 | 3.67 | 14.85 | 16.53 | 548.93 | 103/132 | 12/33 |
| Economy and luck | 14.86 | 3.95 | 15.05 | 15.95 | 631.46 | 110/132 | 15/33 |
| Regeneration | 14.86 | 3.95 | 12.49 | 14.23 | 507.77 | 106/132 | 16/33 |
| Defense | 14.86 | 3.95 | 16.24 | 18.98 | 520.26 | 106/132 | 16/33 |
| Mixed Mythic | 16.02 | 4.16 | 14.20 | 17.08 | 581.16 | 109/132 | 15/33 |

The critical build averaged 13% starting critical chance across frames, versus 5% empty. The piercing build averaged 3.97 targets of the native piercing metric, versus 1.97 empty. Across successful boss fights, empty pilots took 13.78 seconds on average and mixed Mythic pilots took 12.73 seconds. Ready-made specialist builds improved Impossible first-boss completion while their best observed rate was 16 of 33. These short pilots support the opening comparison. They leave whole-campaign Impossible balance and human playability for further validation.

Native initial and rerolled shop offers totaled 17,037. There were 7,541 Common, 5,159 Uncommon, 2,528 Rare, 1,363 Epic and 446 Legendary offers. Empty builds observed 14 Legendary offers in 1,761 draws, or 0.79%. Economy and luck builds observed 169 in 1,926, or 8.77%. These are aggregate displayed offers after production eligibility and grade logic, so they differ from the raw rarity weights.

## Reproduce

```powershell
python -B tools/balance/generate.py --check
python -B tools/balance/test_balance.py
python -B tools/balance/simulate.py forge-combat --out ../Builds/Balance/forge-combat --workers 2
```

The measured CSV and reports are in `Builds/Balance/forge-combat/garage-20261210-3528ff68e606-forge-combat`. The simulation ran in 123.69 seconds after standalone compilation. The master balance checksum was `8bece6f79a92a734655150ebef0cf63ab5d171f938098c521c5738f20c3ac3a3`.
