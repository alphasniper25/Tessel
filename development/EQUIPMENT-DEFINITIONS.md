# Equipment definitions

- Add an entry to [ArsenalArchetype](../app/src/main/kotlin/dev/david/tessel/core/equipment/ArsenalCatalog.kt) with a new stable definition ID. The inventory assigns the separate instance ID. Keep old IDs and slot assignments readable.
- Start with the category and subtype in ArsenalSlot. Its ArsenalGeometry declares the reusable native shape and mount. Override the visual variant where needed. For a new silhouette, add a shape to ArsenalGeometry and its normalized drawing to ArsenalGearArt. Reuse the hull and turret mount resolvers for installed parts. The shared icon renderer supplies the same silhouette to Garage, Equipment, Shop, Forge and the damage animation.
- Supply optional ArsenalInnatePassive entries for fixed unconditional or frame-specific bonuses. Keep rolled modifiers in the shared slot pool and grade capacity. Pure visual slots have zero modifier capacity and retain cosmetic-only behavior. ArsenalPalette provides the existing two-tone swatches and supports a shared saved crate palette.
- Balance weights, roll ranges, modifier capacity, durability, break chance, prices and dismantle rewards in [the master balance asset](../app/src/main/assets/balance/data.json). The arsenal.forge.*.crackBp field controls the break chance after durability drops to zero. Run python -B tools/balance/generate.py after editing the asset.
- A healthy item spends one durability on each Forge reroll. The last safe reroll leaves it cracked and usable. A later reroll uses the displayed break chance. A broken item stays owned and assigned while its bonuses and appearance are excluded from playable loadouts. Repair restores it and its durability. Locks and unlocking are free. The reroll quote charges for the retained locked modifiers.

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

ArsenalForgeStoreTest covers wear, locks, wallet updates, preset preservation and old records. ScreenshotsR4Account covers Option D in compact and wide landscape, including the risk confirmation. ScreenshotsR4ForgeWear captures the shared geometric renderer across the existing equipment catalog. Forge test items and forced damage live in the disposable developer inventory.
