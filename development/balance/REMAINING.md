# Balance inventory and remaining Kotlin values

`INVENTORY.tsv` enumerates each JSON leaf, its value at migration, status, source owner and consumers. Counted records retain their existing keys, including the 60 original node IDs. A field that is meaningful only for a particular weapon or attack is still a field on the shared record. It does not grant that attack to a different entity.

`REMAINING-SITES.tsv` gives source locations and the exact expressions for further review. Its rows include whole lines so comparisons, rounding and structural operands can be read in context. A row count is not a count of independent tuning knobs.

| Remaining area | Examples and reason |
|---|---|
| Enemy movement and boss routines | Hover retreats at 0.9× and strafes at 0.55×. Some ring counts, escorts, windups, approach speeds and Lattice stream velocities are still authored in Brains. Changing those would require checking the relevant boss pattern. CoreFight retains the scripted strike patterns and escort transitions. |
| Director groups and physical drones | Existing group growth divides age by 6 or 3 depending on threat cost. Pack placement, drone formation spacing, manual Focus aiming cone, Guard range and steering coefficients live in Director and DroneWing. |
| Player combat and perks | Melee and other frames retain separate repair floors. Drone replacement clamps the effective rate to 0.5–3.0. Some perk thresholds, impact direction checks, guard radii and collision constants remain in Pools and World. |
| Account and temporary progression | Legacy stat projection halves many permanent node amounts. Existing achievement and mission text, legacy garage income, account XP and level thresholds retain their original implementation. New research, daily supply and victory payout curves use the JSON. |
| Shop and presentation | Character family weights are configured. Frame-family draw biases (3× for melee RAM/HEALTH, 2× for evolved shooter GUN), some perk grants, historical upgrade blurbs and mission descriptions remain in Kotlin. Text containing a hard-coded percentage may need a matching copy edit after an intentional rebalance. |
| Duel, developer and tutorial | The duel host presets (1/2/3/5 wins and 1/3/5/8 HP), debug overrides, practice fixtures, tutorial scripts, sample ad rewards and non-purchasable pack labels retain their own rules. |
| Fixed engine and data contracts | Arena and tick dimensions, collision precision, pool capacities, stable IDs and ordinal order, serialized widths, three shop slots, backward readers and relay framing remain in code. Mount count, named frames and historical rank limits are validated against the existing contracts. |

## Duplicate values and dependencies

- Price growth was already shared between Upgrades and CampaignEconomy. Stage coin drops use a different growth coefficient. The JSON retains both, and the alias for pickup growth points at the generated value.
- Frame stats and the Arsenal readout use PlayerState. Fan mount spread formerly repeated the values for Quad, Fan, Gatling and Tempest. The template and displayed frame data now share the same spread for each.
- Core first-form HP was referenced by both the Bestiary and CoreRules. Both now read the same enemy row. Core second-form HP has its own control.
- The same Overclock and Heavy Rounds rate modifiers apply to gunfire and drone replacement. Their two consumers share a single generated value.
- Campaign evolution stage gates were repeated in TankEvolution, Shop and the Codex. All three now use the same gate values. Existing parent relationships stay in the enum.
- The three-second entry duration and the three-second clear delay serve different rules and have independent fields. Unit conversion factors (60 ticks/second, 100 percent, 10,000 basis points) are arithmetic conventions.
