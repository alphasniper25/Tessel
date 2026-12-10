# TESSEL 2.0 — Arsenal Update
## MVP master specification

Status: Experimental Build 91 is the first complete solo Arsenal release candidate with the sideload updater. See `ARSENAL-MVP-TRACKER.md` for migration details and device checks. Preserve the working server `https://tessel.keko.win/tessel`, existing combat, bosses, tank evolutions and player saves.

## 1. Product direction
Build a fun equipment-based arena roguelike, not a grind-heavy permanent upgrade game. Three progression layers: existing tank mastery; permanent equipment presets; temporary campaign skills and passives. Remove the permanent spiderweb research system after safe migration. Drivers, seasons, equipment sets and build sharing are deferred.

## 2. Immediate bugs
- Special tank inspection must always allow navigation back to Basic, including from secret branches.
- Show the actual gold currency glyph wherever gold is required; distinguish gems and temporary run coins consistently.

## 3. Tank progression
Keep existing tank XP/mastery and gem acceleration, normal campaign evolution paths and secret evolutions. Verify actual source thresholds before changing anything: stage-five Twin, Machine Gun, Rammer and Sniper paths, and Basic-only secret Railgunner, Mothership and multidirectional firing paths (names and thresholds to verify). Do not invent a level-35 requirement or change existing gates. Keep all existing tank types and abilities. Equipment never blocks an evolution; universal bonuses work on all tanks, specialized effects activate only on compatible frames. Preview inactive effects and their activation requirements.

## 4. Equipment MVP
Six optional slots: Engine, Armor, Barrel, Tracks, Ammo, Module. Start every campaign as permitted by existing progression, with the selected loadout; all slots may be empty. Three free named presets, editable and shareable across owned items. Freeze a loadout snapshot at campaign start. Favorite/star items and protect them, plus items referenced by ANY preset, from fusion. Allow unequip, compare, category filtering and favorites filtering. Reuse existing geometric artwork where appropriate.

Proposed initial scope: 12 archetypes (two per slot), six rarity grades (Common, Uncommon, Rare, Epic, Legendary, Mythic), a small pool of bounded compatible modifiers, six reusable passive mechanics and six equipment-specific upgrade definitions. These counts are starting targets, not a requirement to fill a huge catalog. Higher rarity should offer interesting options rather than mandatory power. No item XP, energy, paid storage or mandatory daily streaks.

Examples: universal movement engine; sniper piercing ammo; rammer impact armor; machine-gun reload barrel; drone reinforcement module; railgun penetration barrel. Every specialized item must have a useful universal component or clearly disclose when inactive. Centralized seeded generator with stable item IDs, versioned definitions, compatible modifier pools and bounded stat rolls. Reuse generator for drops, crates, fusion and shop. No unrestricted random stat combinations.

## 5. Fusion
Select any three eligible items, including mixed categories and rarities. Always return an item; no failure. Same rarity guarantees next rarity except at Mythic cap. Proposed mixed-rarity MVP rule: output one grade above the lowest input, capped at Mythic; display outcome before confirmation and warn if consuming higher-grade materials would be wasteful. Revisit with simulation before final balance. Favorite/equipped items excluded, revalidate eligibility and wallet atomically at confirmation. Gold fee TBD. Never consume materials twice on retry or crash.

## 6. Landscape design system
All screens landscape; retain existing TESSEL geometric identity, theme, renderer and currency art. Use compact top bars, readable touch targets, safe-area padding, responsive scaling and scrollable content where needed. No duplicate navigation or item controls. Four reusable templates:

| Template | Layout | Screens |
|---|---|---|
| Dashboard | compact navigation / central tank / actions | Home, campaign selection, multiplayer |
| Collection | filter + item grid / detail inspector | Inventory, shop, crates, fusion materials, logbook |
| Workspace | interactive canvas / inspector | Garage, tank tree, passive tree, fusion |
| Upgrade | top Skills / Passives / Stats tabs, shared wallet, continue | In-game stage shop |

Shared components: screen shell, header, currency glyph/amount, tab strip, equipment card, rarity marker (text plus color), inspector, comparison, progress bar, purchase button, confirmation dialog, empty state, tank preview, graph node and edge renderer. Prefer existing Compose components; do not build a parallel UI framework.

### Landscape wireframes
```text
HOME     [Profile]              [Gold] [Gems] [Settings]
[Home | Tanks | Garage | Shop | Challenges]
[Campaign record]    [ BASIC TANK ]     [Daily crate]
[Selected preset]    [ 6/6 gear   ]     [PLAY]
[Edit loadout]                          [MULTIPLAYER]

GARAGE   [Back] [Preset 1 | Preset 2 | Preset 3]
[Engine]    [           ] [Tracks]      [Selected item]
[Armor ]----[   TANK    ]-[Ammo  ]      [Stats / effect]
[Barrel]    [           ] [Module]      [Change / Unequip]
[Inventory] [Fusion]                    [Play preset]

INVENTORY [Back] [Category / Favorites / Sort]
[Item] [Item] [Item] [Item]              [Item inspector]
[Item] [Item] [Item] [Item]              [Star / Compare]
[Item] [Item] [Item] [Item]              [Equip to preset]

FUSION   [Back]                         [Gold]
[Eligible materials]   [Input][Input][Input]  [Output rarity]
[Item grid]                    |              [Cost + glyph]
                          [Result ?]          [Confirm fuse]

TANKS    [Back] [Tank mastery]
[Existing radial evolution graph]       [Tank preview]
[Basic + normal and secret paths]       [XP / level / gems]
                                        [Back to Basic]

SHOP     [Featured | Equipment | Crates | Currency]
[Daily free crate]                      [Offer inspector]
[Equipment / crate cards]               [Price + glyph]
                                        [Purchase]

CHALLENGES [Daily | Campaign | Combat | Mastery | Multiplayer]
[Challenge / progress / reward / claim] [Milestone summary]
[Challenge / progress / reward / claim]

STAGE SHOP [Stage] [Run coins]
             [Skills | Passives | Stats]
Skills: [Base stat ranks + buy]         [Equipment skills]
Passives: [Radial graph from empty]     [Node effect + buy]
Stats: [Effective stats]                [Active effects]
                                         [Continue]
```

## 7. Campaign upgrades
Skills: direct repeatable purchases of damage, reload, critical chance, critical damage, health and movement. Equipment adds compatible upgrade slots; no equipment means base skills remain available. Preserve existing essential healing and evolution reward flow. Passives: connected radial graph, start with only the root each run, one-time mechanical effects rather than duplicate stat ranks. MVP target 12 nodes in four branches: offense, firing, survival, mobility. Stats: show effective values and active equipment/passive effects. All three tabs share run coins; purchases reset on a new campaign. Successful Impossible campaign should afford nearly all passive nodes, subject to simulation and meaningful tradeoffs with skills. Keep difficulty names Easy, Normal, Hard, Impossible. No permanent prerequisite tree.

## 8. Rewards and shop
MVP: free daily crate, boss equipment rewards, direct equipment offers, gold-purchased crates, existing gold/gem wallets. Keep run coins separate from permanent gold; define conversion/reward formula during balance, never double-credit. Crate opening has skip and batch support if practical. Show exact drop probabilities before purchase. Real-money currency and crate purchases are planned, but do not activate billing in MVP until purchase verification, restoration, platform rules and protections are implemented. No fake live purchase buttons.

Challenges: start with a small reusable event-driven catalog (about 10–12). Examples: defeat first boss; defeat 25 bosses; kill 1,000 enemies; clear five stages; complete campaign as Basic; finish with no equipment; finish with a target amount of unspent run coins; collect a cumulative amount of run coins; defeat a boss without damage; clear with a particular tank family; finish multiplayer. Define Basic-only as never evolving, distinguish earned coins from ending balance, and exclude developer/practice runs. Permanent achievements never expire; daily tasks optional. Rewards may be gold, gems, equipment or crates. Claim once, persist progress, prevent duplicate rewards. Avoid repetitive mandatory farming.

## 9. Engineering and migration
- Inspect current source and save schemas before implementation. Preserve Build 90 as rollback baseline and work on separate branch.
- Centralize stat evaluation, item generation, inventory transactions and reward claims. Use compact versioned records, stable IDs and deterministic effects.
- Migrate old cosmetic purchases and permanent research value into fair equipment/currency compensation; agree conversion before deleting old data. Preserve tank mastery, unlocks, wallets and valid saves. Back up before migration; make it idempotent. Handle old active campaigns explicitly.
- Multiplayer: snapshot equipment at run start, validate item definitions, synchronize effects through host-authoritative simulation. Keep existing relay server untouched; if game wire changes are necessary, explicitly version and coordinate clients. Do not silently break compatibility.
- Developer boss tester: generate stage-appropriate combat builds using new skills, passives and equipment; no economy bias; preserve sandbox isolation.
- Remove legacy UI, research/cosmetic logic and unused assets only after migration and replacement coverage. Audit background work; no redundant systems. Measure APK size before/after rather than promise a smaller binary.

## 10. Implementation order and MVP acceptance
- [ ] Audit current code, exact tank gates, save formats and dependencies; document baseline.
- [ ] Fix special tank navigation and currency icons.
- [ ] Implement shared landscape components and shell.
- [ ] Implement equipment definitions, inventory, favorites and three presets; garage and collection UI.
- [ ] Add generator, fusion and basic reward sources; verify atomic transactions.
- [ ] Replace campaign shop with Skills / Passives / Stats; wire equipment effects and evolution compatibility.
- [ ] Implement minimal shop, daily crate and challenge catalog.
- [ ] Migrate saves and compensate old purchases; remove superseded systems.
- [ ] Validate multiplayer and randomized boss practice; balance across difficulties and empty/equipped builds.
- [ ] Test compact landscape layouts, persistence, duplicate claims, protected fusion, all tank paths, regressions and package size.
- [ ] Build and sign APK only on explicit owner request, with existing permanent test signing identity.

MVP done means a player can earn equipment, inspect it, save three builds, play with or without equipment, evolve normally, purchase temporary skills/passives, earn challenges and fuse unwanted items. A complete campaign and multiplayer session must remain playable. Do not expand catalog, add drivers, seasons, set bonuses, paid systems or elaborate animations before this loop is stable.

## 11. Open decisions
Exact stat ranges, rarity odds, gold fees, permanent reward conversion, mastery reward migration and paid crate policy remain to be finalized. All earlier mockup numbers are illustrative. Start small, test actual gameplay and expand based on feedback. No code or APK is implied by approval of this document.

The solo release uses the published crate odds shown in Arsenal, material-only fusion and 12 lifetime challenges. Equipment bonuses and training apply to new solo campaigns and their resumable snapshots. Gold purchases are atomic with the inventory. The permanent research storefront is retired after import and one-time Gold credit. Owned cosmetics and mastery stay intact. Multiplayer equipment needs a later compatibility design and approval. The test updater uses the existing debug package and permanent certificate. Future Play releases use Play's update mechanism.
