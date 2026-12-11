# Equipment definitions

- Add an entry to [ArsenalArchetype](../app/src/main/kotlin/dev/david/tessel/core/equipment/ArsenalCatalog.kt) with a new stable definition ID. The inventory assigns the separate instance ID. Keep old IDs and slot assignments readable.
- Start with the category and subtype in ArsenalSlot. Its ArsenalGeometry declares the reusable native shape and mount. Override the visual variant where needed. For a new silhouette, add a shape to ArsenalGeometry and its normalized drawing to ArsenalGearArt. Reuse the hull and turret mount resolvers for installed parts. The shared icon renderer supplies the same silhouette to Garage, Equipment, Shop, Forge and the damage animation.
- Supply optional ArsenalInnatePassive entries for fixed unconditional or frame-specific bonuses. Keep rolled modifiers in the shared slot pool and grade capacity. Pure visual slots have zero modifier capacity and retain cosmetic-only behavior. ArsenalPalette provides the existing two-tone swatches and supports a shared saved crate palette.
- Keep weights, roll ranges, modifier capacity, durability, break chance, prices and dismantle rewards in [the master balance asset](../app/src/main/assets/balance/data.json). Forge uses independent `replaceBp` and `fillBp` rolls for occupied unlocked modifiers and vacant slots. The `crackBp` field controls the break chance at zero durability. Run `python -B tools/balance/generate.py` after editing the asset.
- A healthy item spends one durability on each Gold-funded reroll. The last safe reroll leaves it cracked and usable. A later reroll uses the displayed break chance. A broken item stays owned and assigned while gameplay excludes its bonuses and appearance. Repair restores it and its durability. The reroll quote charges Gems for locked modifiers.
- The stat registry uses persistent IDs. Add new IDs at the end of both the Kotlin enum and the schema index. The native stat sheet shares the combat cap and diminishing contribution for duplicates. Evaluate conditional bonuses against the current frame. Whole-number gameplay effects round down. Keep acceleration and account Gold outside the modifier pool until they have an equipment-aware gameplay calculation.

For example, the following catalog entry would reuse the engine's mounting point, use the Surge profile and add two fixed effects in addition to its rolled modifiers. Use the actual next unused ID at the time of adding the entry.

~~~kotlin
SAMPLE_ENGINE(
    20, "Sample Engine", ArsenalSlot.ENGINE, ArsenalStat.MOVEMENT,
    geometry = ArsenalSlot.ENGINE.geometry.copy(variant = ArsenalShapeVariant.SURGE),
    innatePassives = listOf(
        ArsenalInnatePassive(ArsenalStat.MOVEMENT, 2),
        ArsenalInnatePassive(ArsenalStat.HULL, 2, ArsenalAffinity.RAMMER),
    ),
),
~~~

The historical disabled damage bit now represents Broken. A zero-durability item without that bit remains usable as Cracked. This keeps ledger and frozen solo checkpoint records readable with their existing IDs and binary layout.

ArsenalForgeStoreTest covers wear, locks, wallet updates, preset preservation and old records. ScreenshotsR4Account covers the Layout F Workshop in compact and wide landscape. ScreenshotsR4ForgeWear captures the shared geometric renderer across the existing equipment catalog. Forge test items and forced damage live in the disposable developer inventory.
