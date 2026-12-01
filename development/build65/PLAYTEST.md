# TESSEL Alpha 18.17 · Build 65

## Tank levels

The selected tank's name, level, XP bar, XP toward the next level and prestige stay at the top of the inspector while the player scrolls or switches nodes. The core shows the ability. Tapping a stat circle brings its upgrade to the top of the list. Locked rings show the prestige needed. Ranked stages, defeats and victories use the existing tank XP thresholds.

Every level-up grants one free ability or stat rank for that tank. The player chooses which rank to take. Free ranks cover a required stat gate and carry across prestige. Existing accounts receive the free choices for levels already reached, including previous prestige cycles. Gear and ability IDs, loadouts and run combat values continue to use the established purchase logic.

The Level up button quotes the XP still needed for a single level. At one Gem per missing XP, the first level costs six Gems from zero or four Gems after earning two XP. A Gem level-up gives the same free rank and mobility progression as a level earned in a run. At level 10 the button gives way to the existing manual prestige action. Buying levels grants no campaign completions or task progress.

Developer Buy all fills each tank's current level cycle and leaves prestige to the player. A contextual message on the tank screen explains normal play XP eligibility when an unlimited wallet is active.

## Compatibility and checks

The game reads existing account saves. Spending the first free upgrade adds a compact format 10 tail recording how many free ranks each tank has used. Accounts that have only gained XP keep the format 9 layout. Campaign checkpoints and co-op transport keep their Build 64 format.

The regression suite covers both XP routes across all 33 tanks, partial and stale Gem quotes, insufficient currency, preference for free ranks, retained legacy levels, the level 10 cap, manual prestige, saved ranks, simultaneous taps and interrupted disk writes. Compact and wider landscape Android tests navigate the core, stat nodes and locked rings with the progress header pinned. The balance checks exercise the configured Gem price through the production checkout. Physical handset and two-phone testing remain outstanding.
