# TESSEL Alpha 18.16 · Build 64

## Tank tech

The 33 tanks keep their connected radial map, with a permanent XP, level and prestige readout. A discovered tank shows one Gem unlock price and names its included ability. Owned tanks have four stat choices in one list. Tap a circle to bring its stat to the top, then tap the Gem price to buy a rank. The center shows the active ability and its equipment controls. Existing purchases, shared-family bonuses and customized loadouts carry forward.

Each tank has a damage stat, a weapon or defense timing stat, and two stats based on its equipment. Basic can improve range and projectile size. Rammer can improve charge speed and pulse reach alongside ram damage and shield recharge. Drone tanks can improve drone diameter and command range. The permanent general tree still applies across tanks. Exact-tank bonuses use a stronger curve.

Level 10 unlocks prestige. The first two prestiges open additional rings. All three add permanent weapon power, including on a fully upgraded tank. Prestige restarts that tank at level 1 and keeps its purchases and earned mobility.

## Boss perks

- Point Defense lets a gun shot cancel one weaker enemy shot. Ram and drone tanks automatically block one incoming shot at the hull every four seconds.
- Pit Stop heals a surviving tank by one HP when it leaves a stage shop.
- Second Look halves the first paid reroll each stage, after any free rerolls.
- Last Stand also boosts ram impact at two HP or less.
- Rammer's own Deflection Pulse returns up to three approaching enemy shots. Host and guest see the return shot and the host resolves its damage.

## Compatibility and checks

The account derives an owned tank's first ability rank from its existing unlock. Higher paid ranks retain their IDs. Perk IDs 19 through 21 extend the existing mask. A run with a purchased fourth stat uses checkpoint format 14. Older fixtures retain their byte representation. The lobby checks matching game rules before ready-up on the existing relay transport. Co-op players should install this build together.

Regression coverage includes one-step Gem purchases, insufficient funds, all 33 combat fittings, loadout toggles, all three max-rank prestige gains, the boss pool, hull interception cooldowns, reflected-shot damage and co-op visuals, healing, and free and paid rerolls. Native UI tests check compact and wider landscape screens, circle spacing, lineage, purchasing and prestige. Compatibility and balance probes exercise saves, lobby payloads, configured prices and effects. Physical handset and two-phone tests remain outstanding.

Local checks exercised all 33 fitting purchases in the combat simulation, 3,168 ability-rank cases, 7,128 mastery cases and a delayed host/guest session. The three historical byte fixtures for account data, checkpoints and wire-36 snapshots retained their hashes. All four configuration-generator tests and all 13 relay integration tests passed.
