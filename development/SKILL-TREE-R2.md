# Solo campaign skill tree progression

The native radial tree keeps its original families, rank chains, canvas, and camera. Solo shops retire Reserve Power, Reserve Hull, and Reserve Drive. Direct lanes gain headroom where the master configuration allows it. Projectile frames regain Projectile Speed through the existing Velocity ID. Damage Resistance, Pickup Efficiency, and Drone Speed use new IDs 31–33.

## Saved runs

Reserve IDs 20–22 remain allocated with their original per-rank effects, strength bonuses, recorded spend, and storage caps. They still contribute to the tank and upgrade total on resume and evolution. Already granted hull HP remains part of the checkpoint. An unsold Reserve offer is replaced in the same position with an eligible native roll. The replacement spends no Coins, preserves reroll counters, and leaves other saved offers and quotes intact.

The checkpoint header already stores the upgrade count. The reader uses that count for the rank, spend, and rarity-strength arrays. A solo run saved with the expanded tree writes the three appended positions. Existing checkpoints load into the unchanged positions and initialize the new ranks to zero. The local solo reader enables the expanded tree for both legacy and current saves.

Co-op keeps its original progression, stock and checkpoint widths for interoperability. The ability snapshot stays at 31 rank/cap positions and 24 metric values per block. The solo additions are never drawn for a co-op seat. Existing players can continue a co-op run alongside a peer on the earlier release.

## New upgrade behavior

- Damage Resistance combines with the same incoming-damage reduction used by equipment and observes a master-configured cap.
- Pickup Efficiency applies to coins from actual collected pickups. Magnet and Wealth retain their existing handling of pickup reach and value.
- Drone Speed applies to native drone movement after its existing cruise and frame-specific modifiers. It is offered only for drone frames.
- Rarity continues to roll before the purchase bundle is clipped to the remaining ranks. One compatible remaining rank can still receive Legendary strength.
