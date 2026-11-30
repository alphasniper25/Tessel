# TESSEL balance reference

[Build 57 progression, reward and service update](../build57/BALANCE.md). Earlier milestones and estimates below retain their original build context.

The Android app and the headless simulator use the same Kotlin values generated from `app/src/main/assets/balance/tessel_balance.json`. Edit the asset, then run the following commands from the repository root. A normal Android build runs the generator automatically. Standalone Kotlin users should regenerate before compiling. Python 3.9+ is sufficient for generation.

```sh
python3 tools/balance/generate.py --checksum
python3 -B -m unittest discover -s tools/balance
python3 -B tools/balance/verify.py --mutations
```

Use Kotlin CLI 2.2.10 and JDK 21 for the standalone verification. Set the Gradle environment variable `PYTHON` if the Python executable has a different name. Commit the asset and regenerated Kotlin together. The `--check` option detects a stale generated file without writing it. The checksum is SHA-256 of compact UTF-8 JSON with sorted object keys, including the schema version and reserved settings. It is also exposed as `GameBalance.CHECKSUM`.

## Editing a value

To try a 30-second ordinary wave, set `global.base.stageSeconds` to `30`. At 60 Hz that produces 1,800 simulation ticks. The three-second clear countdown is independent and begins after the last enemy dies. To adjust all drone ability strength ceilings, change `abilities.profiles.DRONE.strengthCeilingBp`. A frame with its own strength override uses that override. The migration golden tests intentionally detect deliberate changes to the historical defaults. Review the gameplay diff before accepting a new baseline.

## How the prices and effects work

| System | Calculation and units |
|---|---|
| In-run card | Each level is rounded separately. Start with its base coins, multiply by ownership growth raised to the current level and by stage growth raised to stage minus one. Sum the requested levels that fit the effective cap. Multiply by the rarity premium, Haggler, Balanced and card-discount factors, then round once. Reserves use their own ownership growth. |
| In-run clear reward | Piecewise linear interpolation of the five stage anchors. Scale the base and bonus cap by price inflation. Add the lesser of the cap or the pickup and kill contribution, apply difficulty, then round. Each seat has its own pickup allowance and marginal excess rate. |
| Permanent original nodes | Stable node IDs 0–59. Stage and base coin price also feed the Gold conversion. Round the price conversion upward, add the ownership surcharge, apply the minimum and Gold multiplier. Connectivity, sector, stat kind and saved mask are structural. Temporary purchases and permanent ownership have separate effect application. |
| Seven general tracks | The first four lanes feed stats; Refresh, Fortune and Trade affect the account. For a zero-based rank or gate count n, price is base + linear × n + floor(n² / divisor), saturated to its applicable ceiling. A discounted quote rounds upward. Account bonus in basis points is floor(ceiling × rank / (rank + halfRank)). |
| Tank mastery | Each of three lanes has eight layers of eight ranks. Gates charge base + step × completed layers + floor(completed layers² / divisor) + frame tier. Stat ranks cost base + floor((rank − 1) / rankPriceInterval) + completed layers. Owning the gate alone grants zero stat counts. |
| Ability ranks | Duration uses integer arithmetic. At n = rank − 1, add floor((linear × n + floor(quadratic × n² / 100) + 50) / 100) seconds to the base and apply the cap. A pulse applies its impact immediately and uses a one-second active timer. Recovery is the greater of reduced base cooldown, minimum cooldown, and ceiling(duration × recoveryRatio). Strength uses a saturating rank curve in basis points. |
| Enemy and boss attacks | Director selection uses relative weights after stage and first-appearance conditions. The base damage for body and projectile hits is applied before campaign adjustments. Bosses use their existing state machines, named attack parameters and health thresholds. A shooter attack field only acts for an enemy that uses that attack. |
| Account economy | Only eligible scored runs credit Gold and victory Gems. Legacy garage costs, Gold shop prices and the two Gem-priced paints have separate meanings. Daily supply pays the listed Gold and Gems. Progression discounts never consume in-run coins. |
| Currencies and time | Prices and ranks are integers. Percentages labelled “share” or “chance” use 0–1. One basis point is 0.01%. Distances use arena units. Movement and projectile speeds are per second. Fields labelled “ticks” use fixed simulation ticks. |

## Stable data and limits

Record keys identify existing game entities. JSON member order does not affect Kotlin indexing. The schema fixes the membership and stable order of each catalog, the authored barrel counts, legacy wallet/level read bounds and progression limits needed for existing save IDs. The active cap can limit new purchases while a storage cap has to preserve historical ownership. The 50-stage campaign, 60 Hz engine, pool slots, geometry, protocol and serialization formats are structural.

Only QUAD, FAN, TEMPEST and GATLING consume a frame's spread to construct a fan. Parallel, convergent and radial frames use authored mounts. A non-attacking enemy may carry zeros in its attack fields and a single-stat card may carry a zero secondary amount. The legacy global multishot spread has no live caller. The four future sections have no runtime bindings. The planned cosmetic rotation is four hours.

Validation rejects duplicate keys, missing and unknown fields, incompatible profiles and invalid numbers. Cross-field checks cover price overflow, rarity mass after luck shifts, purchased level floors, stage order, protocol health and ability timer budgets. The generator emits immutable records and constants. Combat executes existing typed Kotlin formulas and never evaluates expressions from JSON.

## Field dictionary

An asterisk means each named row of the catalog. The inventory lists every concrete path, its migration value and its owning source file. Limits shown here are per-field limits; cross-field validation can narrow them.

### schemaVersion

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `schemaVersion` | integer | 1 | Balance schema version. |

### reserved

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `reserved.cosmeticRotation.active` | boolean | False | Four-hour cosmetic rotation is reserved. No runtime consumer. |
| `reserved.cosmeticRotation.intervalHours` | integer | 4 | Four-hour cadence reserved for future implementation; currently inactive. |
| `reserved.repeatableAchievements.active` | boolean | False | Repeatable achievements is reserved. No runtime consumer. |
| `reserved.dailyTasks.active` | boolean | False | Daily tasks is reserved. No runtime consumer. |
| `reserved.achievementRewardScaling.active` | boolean | False | Achievement reward scaling is reserved. No runtime consumer. |

### global

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `global.base.playerSpeed` | number | 10–1000 | Balance.PLAYER_SPEED — player speed. |
| `global.base.playerHp` | integer | 1–100 | Balance.PLAYER_HP — player hp. |
| `global.base.invulnSeconds` | number | 0.02–60 | Balance.INVULN_SECONDS — invuln seconds. |
| `global.base.fireRate` | number | 0.05–30 | Balance.FIRE_RATE — fire rate. |
| `global.base.bulletSpeed` | number | 20–2000 | Balance.BULLET_SPEED — bullet speed. |
| `global.base.bulletRange` | number | 20–3000 | Balance.BULLET_RANGE — bullet range. |
| `global.base.bulletRadius` | number | 0.001–20 | Balance.BULLET_RADIUS — bullet radius. |
| `global.base.bulletDamage` | number | 0.001–10000 | Balance.BULLET_DAMAGE — bullet damage. |
| `global.base.multishotSpread` | number | 0–3.14 | Balance.MULTISHOT_SPREAD — multishot spread. |
| `global.base.knockback` | number | 0.001–10000 | Balance.KNOCKBACK — knockback. |
| `global.base.hitShove` | number | 0.001–10000 | Balance.HIT_SHOVE — hit shove. |
| `global.base.hitShoveRadius` | number | 0.001–10000 | Balance.HIT_SHOVE_RADIUS — hit shove radius. |
| `global.base.magnetRadius` | number | 0.001–10000 | Balance.MAGNET_RADIUS — magnet radius. |
| `global.base.downedSpeed` | number | 0.01–1 | Balance.DOWNED_SPEED — downed speed. |
| `global.base.reviveReach` | number | 0.001–10000 | Balance.REVIVE_REACH — revive reach. |
| `global.base.reviveSeconds` | number | 0.1–100 | Balance.REVIVE_SECONDS — revive seconds. |
| `global.base.stageSeconds` | integer | 1–300 | Balance.STAGE_SECONDS — stage seconds. |
| `global.base.clearSeconds` | integer | 1–100 | Balance.CLEAR_SECONDS — clear seconds. |
| `global.base.enemySpeedStart` | number | 0.01–10 | Balance.ENEMY_SPEED_START — enemy speed start. |
| `global.base.enemySpeedPerStage` | number | 0–1 | Balance.ENEMY_SPEED_PER_STAGE — enemy speed per stage. |
| `global.base.enemySpeedMax` | number | 0.1–10 | Balance.ENEMY_SPEED_MAX — enemy speed max. |
| `global.base.enemySpeedInStage` | number | 0.001–10000 | Balance.ENEMY_SPEED_IN_STAGE — enemy speed in stage. |
| `global.base.enemyHpPerStage` | number | 0–1 | Balance.ENEMY_HP_PER_STAGE — enemy hp per stage. |
| `global.base.enemyHpFromStage` | integer | 1–50 | Balance.ENEMY_HP_FROM_STAGE — enemy hp from stage. |
| `global.base.hostileRadius` | number | 0.001–10000 | Balance.HOSTILE_RADIUS — hostile radius. |
| `global.base.hostileSeconds` | number | 0.02–60 | Balance.HOSTILE_SECONDS — hostile seconds. |
| `global.base.hostileSpeedPerStage` | number | 0–1 | Balance.HOSTILE_SPEED_PER_STAGE — hostile speed per stage. |
| `global.base.hostileSpeedMax` | number | 0.001–10000 | Balance.HOSTILE_SPEED_MAX — hostile speed max. |
| `global.base.attackRatePerStage` | number | 0–1 | Balance.ATTACK_RATE_PER_STAGE — attack rate per stage. |
| `global.base.attackRateMax` | number | 0.001–10000 | Balance.ATTACK_RATE_MAX — attack rate max. |
| `global.base.tellSeconds` | number | 0.02–30 | Balance.TELL_SECONDS — tell seconds. |
| `global.base.dashWindup` | number | 0.02–30 | Balance.DASH_WINDUP — dash windup. |
| `global.base.dashSpeed` | number | 0.001–10000 | Balance.DASH_SPEED — dash speed. |
| `global.base.dashSeconds` | number | 0.001–300 | Balance.DASH_SECONDS — dash seconds. |
| `global.base.dashRecover` | number | 0.02–30 | Balance.DASH_RECOVER — dash recover. |
| `global.base.crowdPerPlayer` | number | 0.001–10000 | Balance.CROWD_PER_PLAYER — crowd per player. |
| `global.base.hpPerPlayer` | number | 0.001–10000 | Balance.HP_PER_PLAYER — hp per player. |
| `global.base.bossHpPerPlayer` | number | 0.001–10000 | Balance.BOSS_HP_PER_PLAYER — boss hp per player. |
| `global.base.softCap` | integer | 1–400 | Balance.SOFT_CAP — soft cap. |
| `global.base.softCapPerPlayer` | integer | 1–57 | Balance.SOFT_CAP_PER_PLAYER — soft cap per player. |
| `global.base.bossStageSpawns` | number | 0–5 | Balance.BOSS_STAGE_SPAWNS — boss stage spawns. |
| `global.base.bossHpPerRound` | number | 0.001–10000 | Balance.BOSS_HP_PER_ROUND — boss hp per round. |
| `global.spawning.headStart` | number | 0.001–10000 | Director.HEAD_START — head start. |
| `global.spawning.firstAt` | number | 0.001–10000 | Director.FIRST_AT — first at. |
| `global.spawning.safeDistance` | number | 0.001–10000 | Director.SAFE_DISTANCE — safe distance. |
| `global.spawning.pipsFrom` | number | 0.001–10000 | Director.PIPS_FROM — pips from. |
| `global.spawning.debutBoost` | number | 0.001–10000 | Director.DEBUT_BOOST — debut boost. |
| `global.combat.coinDrag` | number | 0–1 | World.COIN_DRAG — coin drag. |
| `global.combat.magnetAccel` | number | 0.001–10000 | World.MAGNET_ACCEL — magnet accel. |
| `global.combat.magnetTopSpeed` | number | 0.001–10000 | World.MAGNET_TOP_SPEED — magnet top speed. |
| `global.combat.bossDelayTicks` | integer | 1–10000 | World.BOSS_DELAY_TICKS — boss delay ticks. |
| `global.combat.shieldedDamage` | number | 0–1 | World.SHIELDED_DAMAGE — shielded damage. |
| `global.combat.shockwaveDamage` | number | 0.001–10000 | World.SHOCKWAVE_DAMAGE — shockwave damage. |
| `global.combat.graze` | number | 0–1 | World.GRAZE — graze. |
| `global.campaign.twinStage` | integer | 1–50 | CampaignScaling.TWIN_STAGE — twin stage. |
| `global.campaign.twinHpShare` | number | 0–1 | CampaignScaling.TWIN_HP_SHARE — twin hp share. |
| `global.campaign.twinFireShare` | number | 0–1 | CampaignScaling.TWIN_FIRE_SHARE — twin fire share. |
| `global.campaign.enemyRelief` | number | 0–1 | Maximum late-stage reduction in regular hull. |
| `global.campaign.bossRelief` | number | 0–1 | Maximum late-stage reduction in boss hull. |
| `global.campaign.reliefStart` | integer | 1–50 | Last stage before hull relief increases. |
| `global.campaign.reliefSpan` | integer | 1–50 | Stages for the hull reduction to reach its plateau. |
| `global.campaign.betweenStageRepair` | integer | 0–100 | HP repaired on completing a stage. |
| `global.campaign.bossHullGain` | integer | 0–100 | Permanent max HP gained within a run on eligible boss clears. |
| `global.campaign.hullStart` | integer | 1–50 | First boss stage eligible for hull gain. |
| `global.campaign.hullEnd` | integer | 1–50 | Last boss stage eligible for hull gain. |
| `global.campaign.easyDamageStage` | integer | 1–50 | Easy damage increase stage. |
| `global.campaign.damageStageOne` | integer | 1–50 | First damage increase on other difficulties. |
| `global.campaign.damageStageTwo` | integer | 1–50 | Second damage increase on other difficulties. |
| `global.campaign.bossDamageStage` | integer | 1–50 | First boss damage increase on non-easy difficulties. |
| `global.difficulties.*.spawn` | number | 0.05–8 | Multiplier for spawn at this difficulty. |
| `global.difficulties.*.speed` | number | 0.05–8 | Multiplier for speed at this difficulty. |
| `global.difficulties.*.toughness` | number | 0.05–8 | Multiplier for toughness at this difficulty. |
| `global.difficulties.*.bossToughness` | number | 0.05–8 | Multiplier for bossToughness at this difficulty. |
| `global.difficulties.*.shotSpeed` | number | 0.05–8 | Multiplier for shotSpeed at this difficulty. |
| `global.difficulties.*.attackRate` | number | 0.05–8 | Multiplier for attackRate at this difficulty. |
| `global.difficulties.*.bonusHp` | integer | -8–40 | Starting HP adjustment in pips. |
| `global.difficulties.*.coinValue` | number | 0.05–8 | Multiplier for coinValue at this difficulty. |
| `global.difficulties.*.score` | number | 0.05–8 | Multiplier for score at this difficulty. |
| `global.spawnCurve.base` | number | 0.01–100 | Initial threat budget per second. |
| `global.spawnCurve.perStage` | number | 0–10 | Additional threat per stage. |
| `global.spawnCurve.latePerStage` | number | 0–10 | Extra threat growth beyond lateStart. |
| `global.spawnCurve.lateStart` | integer | 1–50 | Last stage before additional growth. |
| `global.spawnCurve.waveStart` | number | 0.01–5 | Wave start threat multiplier. |
| `global.spawnCurve.waveGain` | number | 0–5 | Additional threat multiplier at wave end. |
| `global.characters.*.extraHp` | integer | -8–50 | Starting HP adjustment in pips. |
| `global.characters.*.damageScale` | number | 0.01–5 | Class damage multiplier. |
| `global.characters.*.speedScale` | number | 0.01–5 | Class movement multiplier. |
| `global.characters.*.ramBase` | number | 0–500 | Class base retaliation damage. |
| `global.characters.*.fireScale` | number | 0.01–5 | Firing and replacement rate multiplier. |
| `global.characters.*.regenSeconds` | integer | 0–60 | Class repair interval, zero selects shared default. |
| `global.characters.*.gun` | integer | 1–100 | Relative draw weight for the gun card family. |
| `global.characters.*.health` | integer | 1–100 | Relative draw weight for the health card family. |
| `global.characters.*.ram` | integer | 1–100 | Relative draw weight for the ram card family. |
| `global.characters.*.mobility` | integer | 1–100 | Relative draw weight for the mobility card family. |
| `global.characters.*.economy` | integer | 1–100 | Relative draw weight for the economy card family. |
| `global.score.perSecond` | integer | 1–10000 | Scoring.PER_SECOND — per second. |
| `global.score.perStage` | integer | 1–10000 | Scoring.PER_STAGE — per stage. |
| `global.score.perUpgrade` | integer | 1–10000 | Scoring.PER_UPGRADE — per upgrade. |
| `global.score.perBoss` | integer | 1–10000 | Scoring.PER_BOSS — per boss. |
| `global.score.perRevive` | integer | 1–10000 | Scoring.PER_REVIVE — per revive. |
| `global.score.perCost` | number | 0.001–10000 | Scoring.PER_COST — per cost. |
| `global.evolution.tierOne` | integer | 1–50 | First evolution stage. |
| `global.evolution.tierTwo` | integer | 1–50 | Second evolution stage. |
| `global.evolution.tierThree` | integer | 1–50 | Third evolution stage. |
| `global.evolution.tierFour` | integer | 1–50 | Fourth evolution stage. |
| `global.evolution.secretStage` | integer | 1–50 | Secret branch stage for Basic. |

### tanks

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `tanks.frames.*.barrels` | integer | 0–8 | Authored barrel count; geometry and family classification require the existing count. |
| `tanks.frames.*.damage` | number | 0.001–50 | Per-projectile or drone base damage multiplier. |
| `tanks.frames.*.rate` | number | 0.01–10 | Volley fire rate multiplier. |
| `tanks.frames.*.spread` | number | 0–3.15 | Nominal angular separation in radians; fan templates consume this value. |
| `tanks.frames.*.reach` | number | 0.05–10 | Projectile range multiplier. |
| `tanks.frames.*.velocity` | number | 0.01–30 | Projectile velocity multiplier. |
| `tanks.frames.*.move` | number | 0.05–6 | Frame movement speed multiplier. |
| `tanks.frames.*.extraPierce` | integer | 0–48 | Added penetrations per projectile. |
| `tanks.frames.*.ram` | number | 0–500 | Base moving impact damage. |
| `tanks.frames.*.shieldSeconds` | number | 0–10 | Time between shield activations in seconds. |
| `tanks.frames.*.regenSeconds` | integer | 0–120 | Frame repair interval in seconds. Zero uses the shared interval. |
| `tanks.drones.*.cap` | integer | 1–8 | Maximum living drones per owner. |
| `tanks.drones.*.hp` | integer | 1–100 | Hit points per drone. |
| `tanks.drones.*.respawn` | number | 0.05–10 | Base replacement interval in seconds. |
| `tanks.drones.*.speed` | number | 1–1500 | Travel speed in arena units per second. |
| `tanks.drones.*.reach` | number | 1–1000 | Command range in arena units. |
| `tanks.drones.*.orbit` | number | 1–400 | Orbit radius in arena units. |
| `tanks.drones.*.contact` | number | 0.05–10 | Delay between impacts in seconds. |
| `tanks.drones.*.impact` | number | 0.01–50 | Contact damage multiplier. |
| `tanks.combat.precisionCritChance` | number | 0–1 | Base critical probability for precision frames. |
| `tanks.combat.critChance` | number | 0–1 | Base critical probability for other shooters and drones. |
| `tanks.combat.maxCritChance` | number | 0–1 | Maximum effective critical probability. |
| `tanks.combat.precisionCritMultiplier` | number | 1–10 | Precision frame critical damage multiplier. |
| `tanks.combat.critMultiplier` | number | 1–10 | Other non-melee critical damage multiplier. |
| `tanks.combat.ramStatShare` | number | 0–1 | Additional ram base damage per retaliation stat. |
| `tanks.combat.defaultRegen` | integer | 1–120 | Repair interval in seconds for unspecified frame or class timers. |
| `tanks.combat.regenStep` | integer | 0–20 | Seconds removed per regeneration rank. |
| `tanks.combat.minShieldTicks` | integer | 1–600 | Shortest shield recovery in ticks. |
| `tanks.combat.maxDroneRange` | number | 1–2000 | Maximum drone command range in arena units. |
| `tanks.combat.minRefillTicks` | integer | 1–600 | Shortest drone replacement interval in ticks. |
| `tanks.hull.ramHpPerTier` | integer | 0–30 | HP gained per melee frame tier. |
| `tanks.hull.ramBaseHp` | integer | 0–40 | Base extra HP for melee frames. |
| `tanks.hull.secretHp` | integer | 0–40 | Extra HP for special shooter and drone frames. |
| `tanks.hull.splashRadius` | number | 1–400 | Base ram splash radius in arena units. |
| `tanks.hull.radiusPerTier` | number | 0–100 | Extra radius per melee tier. |
| `tanks.hull.splashShare` | number | 0–1 | Fraction of ram damage applied as splash. |
| `tanks.hull.armorBase` | integer | 0–20 | Minimum projectile damage reduction on melee hulls. |
| `tanks.hull.tiersPerArmor` | integer | 1–10 | Number of frame tiers per additional armor pip. |
| `tanks.perks.overclockRate` | number | 0.01–4 | Rate multiplier during Overclock. |
| `tanks.perks.heavyRoundsFire` | number | 0.01–4 | Heavy rounds firing and replacement rate multiplier. |
| `tanks.perks.heavyRoundsDamage` | number | 0.01–5 | Heavy rounds damage multiplier. |
| `tanks.perks.lastStandDamage` | number | 0.01–5 | Low-health Last Stand damage multiplier. |
| `tanks.perks.quickFeetMove` | number | 0.01–5 | Quick Feet speed multiplier. |
| `tanks.perks.siphonShare` | number | 0–2 | Additional pickup value from Siphon. |
| `tanks.perks.magnetFactor` | number | 0.01–10 | Magnet Core pickup radius multiplier. |

### abilities

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `abilities.profiles.*.kind` | string | AUTO_AIM, PULSE, WING_SURGE | Typed combat action. |
| `abilities.profiles.*.boost` | string | POWER, TEMPO, RANGE, DRONE_IMPACT, PULSE | Stat modified while active. |
| `abilities.profiles.*.strengthCeilingBp` | integer | 0–10000 | Asymptotic bonus in basis points. |
| `abilities.profiles.*.baseSeconds` | integer | 1–60 | Rank one active duration. |
| `abilities.profiles.*.cooldownSeconds` | integer | 1–100 | Initial recovery after effect ends. |
| `abilities.frames.*.name` | string | printable, up to 70 characters | Displayed technique name. |
| `abilities.frames.*.profile` | string | BASIC, MULTIBARREL, RAPID, PRECISION, MELEE, CANNON, DRONE | Reference to an ability profile. |
| `abilities.frames.*.cooldownOverride` | integer | 0–100 | Frame recovery in seconds; zero inherits profile. |
| `abilities.frames.*.strengthOverrideBp` | integer | -1–10000 | Frame strength ceiling in basis points; -1 inherits profile. |
| `abilities.curves.durationLinear` | integer | 0–1000 | Linear hundredths of a second per rank beyond one. |
| `abilities.curves.durationQuadratic` | integer | 0–1000 | Quadratic coefficient before integer scaling by 100 twice. |
| `abilities.curves.maxSeconds` | integer | 1–60 | Maximum timed active seconds. |
| `abilities.curves.cooldownRanksPerSecond` | integer | 1–96 | Ranks needed to remove one second of cooldown. |
| `abilities.curves.minRecovery` | integer | 1–100 | Minimum post-effect cooldown in seconds. |
| `abilities.curves.recoveryRatio` | number | 0.01–5 | Minimum cooldown as a multiple of duration. |
| `abilities.curves.strengthHalfRank` | integer | 1–500 | Rank at half the strength ceiling. |
| `abilities.curves.pulseHalfRank` | number | 1–500 | Rank at half of the additional radius, force and damage. |
| `abilities.curves.pulseBaseReach` | number | 1–1000 | Base pulse radius in arena units. |
| `abilities.curves.pulseBonusReach` | number | 0–1000 | Maximum additional pulse radius. |
| `abilities.curves.pulseBasePower` | number | 0–2 | Initial share of ram damage. |
| `abilities.curves.pulseBonusPower` | number | 0–2 | Maximum extra share of ram damage. |
| `abilities.curves.pulseBasePush` | number | 0–2000 | Initial knockback speed. |
| `abilities.curves.pulseBonusPush` | number | 0–2000 | Maximum additional knockback speed. |
| `abilities.prices.*.first` | integer | 1–10000 | Gem price at rank one. |
| `abilities.prices.*.second` | integer | 1–10000 | Gem price at rank two. |
| `abilities.prices.*.third` | integer | 1–10000 | Gem price at rank three and base of later curve. |
| `abilities.prices.*.linearDivisor` | integer | 1–1000 | Ranks per additional linear Gem. |
| `abilities.prices.*.quadraticDivisor` | integer | 1–10000 | Divisor of squared ranks beyond rank three. |
| `abilities.secretSurcharge` | integer | 0–1000 | Extra Gems per rank for secret frames. |
| `abilities.counterRank` | integer | 1–96 | Minimum shooter license rank for interception. |
| `abilities.focusPrice` | integer | 1–1000 | One-time Focus command price in Gems. |
| `abilities.guardPrice` | integer | 1–1000 | One-time Guard command price in Gems. |
| `abilities.rankLimit` | integer | 96 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |
| `abilities.aimRangeFactor` | number | 0.05–2 | Search radius as a share of effective projectile range for active aim assist, host and replica. |

### permanent

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `permanent.nodes.*.amount` | integer | 1–40 | Effect amount in stat-specific points, pips, or percent. |
| `permanent.nodes.*.minStage` | integer | 1–50 | Minimum cleared stage to buy this passive. |
| `permanent.nodes.*.basePrice` | integer | 1–1000 | Coin price anchor before stage inflation; also feeds permanent Gold price. |
| `permanent.originalPrices.goldScale` | integer | 1–100 | Multiplier for the full permanent node Gold quote. |
| `permanent.originalPrices.priceDivisor` | integer | 1–100 | Divisor converting base coin price to Gold. |
| `permanent.originalPrices.ownershipStep` | integer | 1–60 | Owned nodes per Gold surcharge increment. |
| `permanent.originalPrices.minimum` | integer | 1–100 | Minimum quote before the Gold multiplier. |
| `permanent.repeatGold.base` | integer | 1–10000 | Base Gold per repeat rank. |
| `permanent.repeatGold.linear` | integer | 0–1000 | Linear Gold increase per owned rank. |
| `permanent.repeatGold.quadraticDivisor` | integer | 1–1000 | Squared rank divided by this amount. |
| `permanent.layerGems.base` | integer | 1–10000 | Initial Gem gateway cost. |
| `permanent.layerGems.linear` | integer | 0–1000 | Gem increase per previously unlocked layer. |
| `permanent.layerGems.quadraticDivisor` | integer | 1–1000 | Squared gate count divided by this amount. |
| `permanent.accountBonuses.refreshCeilingBp` | integer | 0–2000 | Maximum Gem gate discount in basis points. |
| `permanent.accountBonuses.fortuneCeilingBp` | integer | 0–6000 | Maximum earned Gold bonus in basis points. |
| `permanent.accountBonuses.tradeCeilingBp` | integer | 0–2000 | Maximum Gold price discount in basis points. |
| `permanent.accountBonuses.halfRank` | integer | 1–500 | Rank at half of each account bonus ceiling. |
| `permanent.research.universalGate` | integer | 1–10000 | Universal gateway base price. |
| `permanent.research.familyGate` | integer | 1–10000 | Shared family gateway base price. |
| `permanent.research.frameGate` | integer | 1–10000 | Frame gateway base price. |
| `permanent.research.basePrice` | integer | 1–10000 | Initial expansion branch price. |
| `permanent.research.priceStep` | integer | 0–100 | Linear price per depth. |
| `permanent.research.quadraticDivisor` | integer | 1–1000 | Divisor on squared depth. |
| `permanent.research.priceCap` | integer | 1–10000 | Maximum legacy node base price. |
| `permanent.research.halfCount` | number | 0.1–1000 | Ranks at half of the sector stat ceiling. |
| `permanent.research.familySignature` | number | 0–1 | Shared family signature ceiling. |
| `permanent.research.frameSignature` | number | 0–1 | Frame signature ceiling. |
| `permanent.research.universalEffect` | number | 0–1 | Universal stat ceiling. |
| `permanent.research.familyEffect` | number | 0–1 | Family stat ceiling. |
| `permanent.research.frameEffect` | number | 0–1 | Frame stat ceiling. |
| `permanent.research.gatewayMultiplier` | integer | 1–20 | Legacy tank research Gem purchase multiplier, including gateway bundles. |
| `permanent.research.effectiveRankLimit` | integer | 64 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |
| `permanent.research.gemWalletLimit` | integer | 1000000 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |
| `permanent.mastery.gateBase` | integer | 1–2000 | Gem cost at the first layer before frame tier. |
| `permanent.mastery.gateStep` | integer | 0–200 | Gem price increase per earlier layer. |
| `permanent.mastery.gateQuadraticDivisor` | integer | 1–1000 | Divisor of the squared layer index. |
| `permanent.mastery.rankBase` | integer | 1–200 | Base Gem cost for a stat rank. |
| `permanent.mastery.rankPriceInterval` | integer | 1–64 | Rank interval for another Gem of cost. |
| `permanent.mastery.ranksPerLayer` | integer | 8 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |
| `permanent.mastery.rankLimit` | integer | 64 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |
| `permanent.general.ranksPerLayer` | integer | 8 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |
| `permanent.general.rankLimit` | integer | 1000000 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |
| `permanent.general.effectiveRankLimit` | integer | 255 | Compatibility limit used by purchase IDs, saved counters or wallet readers. Fixed in schema version 1. |

### shop

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `shop.passivePrices.ownershipGrowth` | number | 1–1.15 | Price growth per owned temporary passive after grace. |
| `shop.passivePrices.grace` | integer | 0–60 | Number of owned passives before surcharge. |
| `shop.upgrades.*.basePrice` | integer | 1–10000 | Base coin price for a single rank before multipliers. |
| `shop.upgrades.*.maxLevel` | integer | 1–127 | Maximum stored upgrade level. |
| `shop.upgrades.*.runCap` | integer | 1–127 | Maximum level offered during a normal run. |
| `shop.upgrades.*.step` | number | 0–10 | Stat increase per paid rank in the primary stat units. |
| `shop.upgrades.*.secondaryStep` | number | 0–10 | Increase in the secondary stat per rank. |
| `shop.upgrades.*.firstStage` | integer | 1–50 | First stage where a new offer can be drawn. |
| `shop.upgrades.*.availability` | string | ALL, NON_MELEE, MELEE, HEAVY, DRONE, RETIRED | Which frames may receive new offers. Existing ownership is independent. |
| `shop.levelGrowth` | number | 1–1.75 | Upgrades.LEVEL_GROWTH — level growth. |
| `shop.healAmount` | integer | 1–10000 | Upgrades.HEAL_AMOUNT — heal amount. |
| `shop.healsPerShop` | integer | 1–127 | Upgrades.HEALS_PER_SHOP — heals per shop. |
| `shop.rerollBase` | integer | 1–10000 | Upgrades.REROLL_BASE — reroll base. |
| `shop.rerollStep` | integer | 0–1000 | Upgrades.REROLL_STEP — reroll step. |
| `shop.reserveGrowth` | number | 1–1.5 | Reserve price multiplier per owned rank. |
| `shop.healBase` | integer | 1–1000 | Base price of one heal in coins. |
| `shop.rarities.*.weight` | integer | 0–100 | Initial percent probability. |
| `shop.rarities.*.levels` | integer | 1–8 | Maximum ranks bought together in one card. |
| `shop.rarities.*.premium` | number | 0.1–4 | Multiplier applied after summing constituent rank prices. |
| `shop.maxLuckShift` | integer | 0–50 | Maximum percentage-point shift to each of Epic and Legendary. |
| `shop.hagglerMultiplier` | number | 0.01–1 | Haggler quote multiplier. |
| `shop.balancedMultiplier` | number | 0.01–1 | Balanced class quote multiplier. |
| `shop.refundShare` | number | 0–1 | Share of recorded spend refunded on incompatible evolution. |
| `shop.missions.FIELD_MEDIC` | integer | 1–10000000 | Collect 500 coins across runs; lifetime threshold in the existing mission metric. |
| `shop.missions.AFTERBURNER` | integer | 1–10000000 | Reach stage 15 in a run; lifetime threshold in the existing mission metric. |
| `shop.missions.TITAN_PLATING` | integer | 1–10000000 | Defeat 20 bosses across runs; lifetime threshold in the existing mission metric. |
| `shop.missions.CORE_BREAKER` | integer | 1–10000000 | Complete the 50-stage campaign; lifetime threshold in the existing mission metric. |
| `shop.missions.SCAVENGER` | integer | 1–10000000 | Defeat 1,000 enemies across runs; lifetime threshold in the existing mission metric. |
| `shop.missions.PHASE_CAPACITOR` | integer | 1–10000000 | Fire 10,000 shots or make drone contacts across runs; lifetime threshold in the existing mission metric. |
| `shop.missions.GUARDIAN_KIT` | integer | 1–10000000 | Revive five teammates across runs; lifetime threshold in the existing mission metric. |
| `shop.missions.DRONE_RELAY` | integer | 1–10000000 | Reach stage 25 in a run; lifetime threshold in the existing mission metric. |

### enemies

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `enemies.types.*.hp` | number | 0.01–100000 | Base health before difficulty and campaign scaling. |
| `enemies.types.*.speed` | number | 1–2000 | Movement speed in arena units per second. |
| `enemies.types.*.mass` | number | 0.1–500 | Divisor for knockback. |
| `enemies.types.*.cost` | number | 0–500 | Threat budget cost; secondary spawns may cost zero. |
| `enemies.types.*.coins` | integer | 0–10000 | Base in-run coin drop value. |
| `enemies.types.*.coinChance` | number | 0–1 | Probability of dropping coins. |
| `enemies.types.*.range` | number | 0–2000 | Desired separation from target in arena units. |
| `enemies.types.*.every` | number | 0–120 | Attack interval in seconds; zero when the archetype has no regular attack. |
| `enemies.types.*.shots` | integer | 0–128 | Projectiles per regular attack. |
| `enemies.types.*.shotSpeed` | number | 0–2000 | Projectile speed in units per second. |
| `enemies.types.*.spread` | number | 0–6.3 | Fan spacing in radians. |
| `enemies.types.*.children` | integer | 0–32 | Number of children per split or summon. |
| `enemies.types.*.deathRing` | integer | 0–128 | Number of shots in death ring. |
| `enemies.types.*.from` | integer | 0–50 | First director stage; zero for script-only enemies. |
| `enemies.types.*.weight` | number | 0–200 | Relative spawn selection weight. |
| `enemies.types.*.group` | integer | 1–40 | Minimum group size before stage growth. |
| `enemies.types.*.groupSpread` | integer | 0–32 | Extra random group size bound. |
| `enemies.types.*.trailEvery` | integer | 0–600 | Ticks between status trails; zero disables. |
| `enemies.types.*.contactDamage` | integer | 1–64 | Health pips per body hit before late-campaign modifiers. |
| `enemies.types.*.projectileDamage` | integer | 1–64 | Health pips per projectile before defenses and campaign modifiers. |
| `enemies.core.steadySpawns` | number | 0.001–10000 | CoreRules.STEADY_SPAWNS — steady spawns. |
| `enemies.core.hardSteadySpawns` | number | 0.001–10000 | CoreRules.HARD_STEADY_SPAWNS — hard steady spawns. |
| `enemies.core.reinforcementSpawns` | number | 0.001–10000 | CoreRules.REINFORCEMENT_SPAWNS — reinforcement spawns. |
| `enemies.core.finalRoundScale` | number | 0.001–10000 | CoreRules.FINAL_ROUND_SCALE — final round scale. |
| `enemies.core.hpSecond` | number | 0.001–10000 | CoreRules.HP_SECOND — hp second. |
| `enemies.core.escortHp` | number | 0.001–10000 | CoreRules.ESCORT_HP — escort hp. |
| `enemies.core.warnSeconds` | number | 0.001–300 | CoreRules.WARN_SECONDS — warn seconds. |
| `enemies.core.hitSeconds` | number | 0.001–300 | CoreRules.HIT_SECONDS — hit seconds. |
| `enemies.core.stunSeconds` | number | 0.001–300 | CoreRules.STUN_SECONDS — stun seconds. |
| `enemies.core.strikeGap` | number | 0.05–100 | CoreRules.STRIKE_GAP — strike gap. |
| `enemies.core.strikeGapMin` | number | 0.05–100 | CoreRules.STRIKE_GAP_MIN — strike gap min. |
| `enemies.core.hurryPerSecond` | number | 0.001–10000 | CoreRules.HURRY_PER_SECOND — hurry per second. |
| `enemies.core.hurryByHealth` | number | 0.001–10000 | CoreRules.HURRY_BY_HEALTH — hurry by health. |
| `enemies.core.secondFormSlower` | number | 0.001–10000 | CoreRules.SECOND_FORM_SLOWER — second form slower. |
| `enemies.core.firstTheftSeconds` | number | 0.001–300 | CoreRules.FIRST_THEFT_SECONDS — first theft seconds. |
| `enemies.core.theftGap` | number | 0.05–100 | CoreRules.THEFT_GAP — theft gap. |
| `enemies.core.theftGapMin` | number | 0.05–100 | CoreRules.THEFT_GAP_MIN — theft gap min. |
| `enemies.core.theftGapShrink` | number | 0.001–10000 | CoreRules.THEFT_GAP_SHRINK — theft gap shrink. |
| `enemies.core.transformSeconds` | number | 0.001–300 | CoreRules.TRANSFORM_SECONDS — transform seconds. |
| `enemies.core.sentOut` | integer | 1–8 | CoreRules.SENT_OUT — sent out. |
| `enemies.core.recallBelow` | number | 0–0.99 | CoreRules.RECALL_BELOW — recall below. |
| `enemies.core.mendPerSecond` | number | 0.001–1 | CoreRules.MEND_PER_SECOND — mend per second. |
| `enemies.core.readyAt` | number | 0.01–1 | CoreRules.READY_AT — ready at. |
| `enemies.core.recallSpeed` | number | 0.001–10000 | CoreRules.RECALL_SPEED — recall speed. |
| `enemies.elites.health` | number | 0.1–20 | Perks.HEALTH — health. |
| `enemies.elites.armor` | number | 0–1 | Perks.ARMOR — armor. |
| `enemies.elites.speed` | number | 0.1–10 | Perks.SPEED — speed. |
| `enemies.elites.surgeChance` | number | 0–1 | Perks.SURGE_CHANCE — surge chance. |
| `enemies.elites.surgeSeconds` | integer | 1–300 | Perks.SURGE_SECONDS — surge seconds. |
| `enemies.elites.surgeFire` | number | 0.01–10 | Perks.SURGE_FIRE — surge fire. |
| `enemies.elites.surgeDamage` | number | 0.01–10 | Perks.SURGE_DAMAGE — surge damage. |
| `enemies.elites.firstStage` | integer | 1–50 | First elite stage. |
| `enemies.elites.initialChance` | number | 0–1 | Initial elite probability. |
| `enemies.elites.perStage` | number | 0–1 | Additional elite probability per stage. |
| `enemies.elites.maxChance` | number | 0–1 | Maximum elite probability. |
| `enemies.phases.upperHealthShare` | number | 0.01–0.99 | Phase one lower health boundary. |
| `enemies.phases.lowerHealthShare` | number | 0.01–0.99 | Phase two lower health boundary. |
| `enemies.bossPatterns.hexarch.firstInterval` | number | 0.05–120 | Hexarch first interval. Times are seconds. |
| `enemies.bossPatterns.hexarch.secondInterval` | number | 0.05–120 | Hexarch second interval. Times are seconds. |
| `enemies.bossPatterns.hexarch.lastInterval` | number | 0.05–120 | Hexarch last interval. Times are seconds. |
| `enemies.bossPatterns.hexarch.ringCount` | integer | 1–128 | Hexarch ring count. |
| `enemies.bossPatterns.hexarch.gapSize` | integer | 1–128 | Hexarch gap size. |
| `enemies.bossPatterns.hexarch.lateSpeed` | number | 0.05–2000 | Hexarch late speed. |
| `enemies.bossPatterns.hexarch.shotSpeed` | number | 0.05–2000 | Hexarch shot speed. |
| `enemies.bossPatterns.hexarch.reinforcementSeconds` | number | 0.05–120 | Hexarch reinforcement seconds. Times are seconds. |
| `enemies.bossPatterns.lancer.hoverOuter` | number | 0.05–2000 | Lancer hover outer. |
| `enemies.bossPatterns.lancer.hoverInner` | number | 0.05–2000 | Lancer hover inner. |
| `enemies.bossPatterns.lancer.fanSpread` | number | 0.05–120 | Lancer fan spread. |
| `enemies.bossPatterns.lancer.shotSpeed` | number | 0.05–2000 | Lancer shot speed. |
| `enemies.bossPatterns.lancer.hoverSeconds` | number | 0.05–2000 | Lancer hover seconds. Times are seconds. |
| `enemies.bossPatterns.lancer.lateWindup` | number | 0.05–120 | Lancer late windup. |
| `enemies.bossPatterns.lancer.windup` | number | 0.05–120 | Lancer windup. |
| `enemies.bossPatterns.lancer.chargeSpeed` | number | 0.05–2000 | Lancer charge speed. |
| `enemies.bossPatterns.lancer.chargeSeconds` | number | 0.05–120 | Lancer charge seconds. Times are seconds. |
| `enemies.bossPatterns.lancer.ringSpeed` | number | 0.05–2000 | Lancer ring speed. |
| `enemies.bossPatterns.lancer.recoverySeconds` | number | 0.05–120 | Lancer recovery seconds. Times are seconds. |
| `enemies.bossPatterns.apiary.firstWaveSeconds` | number | 0.05–120 | Apiary first wave seconds. Times are seconds. |
| `enemies.bossPatterns.apiary.laterWaveSeconds` | number | 0.05–120 | Apiary later wave seconds. Times are seconds. |
| `enemies.bossPatterns.apiary.volleySeconds` | number | 0.05–120 | Apiary volley seconds. Times are seconds. |
| `enemies.bossPatterns.apiary.ringSpeed` | number | 0.05–2000 | Apiary ring speed. |
| `enemies.bossPatterns.apiary.fanSpread` | number | 0.05–120 | Apiary fan spread. |
| `enemies.bossPatterns.apiary.fanSpeed` | number | 0.05–2000 | Apiary fan speed. |
| `enemies.bossPatterns.gyre.turnSeconds` | number | 0.05–120 | Gyre turn seconds. Times are seconds. |
| `enemies.bossPatterns.gyre.volleySeconds` | number | 0.05–120 | Gyre volley seconds. Times are seconds. |
| `enemies.bossPatterns.gyre.angularStep` | number | 0.05–120 | Gyre angular step. |
| `enemies.bossPatterns.gyre.ringSpeed` | number | 0.05–2000 | Gyre ring speed. |
| `enemies.bossPatterns.gyre.fanSeconds` | number | 0.05–120 | Gyre fan seconds. Times are seconds. |
| `enemies.bossPatterns.gyre.fanSpeed` | number | 0.05–2000 | Gyre fan speed. |
| `enemies.bossPatterns.rampart.firstInterval` | number | 0.05–120 | Rampart first interval. Times are seconds. |
| `enemies.bossPatterns.rampart.secondInterval` | number | 0.05–120 | Rampart second interval. Times are seconds. |
| `enemies.bossPatterns.rampart.lastInterval` | number | 0.05–120 | Rampart last interval. Times are seconds. |
| `enemies.bossPatterns.rampart.wallSpeed` | number | 0.05–2000 | Rampart wall speed. |
| `enemies.bossPatterns.pendulum.reverseSeconds` | number | 0.05–120 | Pendulum reverse seconds. Times are seconds. |
| `enemies.bossPatterns.pendulum.volleySeconds` | number | 0.05–120 | Pendulum volley seconds. Times are seconds. |
| `enemies.bossPatterns.pendulum.lateSpread` | number | 0.05–120 | Pendulum late spread. |
| `enemies.bossPatterns.pendulum.fanSpread` | number | 0.05–120 | Pendulum fan spread. |
| `enemies.bossPatterns.pendulum.fanSpeed` | number | 0.05–2000 | Pendulum fan speed. |
| `enemies.bossPatterns.pendulum.twinRingSeconds` | number | 0.05–120 | Pendulum twin ring seconds. Times are seconds. |
| `enemies.bossPatterns.pendulum.ringSeconds` | number | 0.05–120 | Pendulum ring seconds. Times are seconds. |
| `enemies.bossPatterns.pendulum.ringSpeed` | number | 0.05–2000 | Pendulum ring speed. |
| `enemies.bossPatterns.lattice.lateInterval` | number | 0.05–120 | Lattice late interval. Times are seconds. |
| `enemies.bossPatterns.lattice.interval` | number | 0.05–120 | Lattice interval. Times are seconds. |
| `enemies.bossPatterns.lattice.lateTurn` | number | 0.05–120 | Lattice late turn. |
| `enemies.bossPatterns.sower.trailInterval` | number | 0.05–120 | Sower trail interval. Times are seconds. |
| `enemies.bossPatterns.sower.trailSpeed` | number | 0.05–2000 | Sower trail speed. |
| `enemies.bossPatterns.sower.secondRingSeconds` | number | 0.05–120 | Sower second ring seconds. Times are seconds. |
| `enemies.bossPatterns.sower.lateRingSeconds` | number | 0.05–120 | Sower late ring seconds. Times are seconds. |
| `enemies.bossPatterns.sower.ringSpeed` | number | 0.05–2000 | Sower ring speed. |
| `enemies.bossPatterns.sower.fanSeconds` | number | 0.05–120 | Sower fan seconds. Times are seconds. |
| `enemies.bossPatterns.sower.fanSpeed` | number | 0.05–2000 | Sower fan speed. |
| `enemies.coreHazards.initialBeamDelay` | integer | 1–60 | Initial delay before beam, in seconds. |
| `enemies.coreHazards.shieldHullShare` | number | 0–1 | Shield capacity as a share of boss hull. |
| `enemies.coreHazards.shieldQuietSeconds` | integer | 1–100 | Quiet time before shield regeneration. |
| `enemies.coreHazards.shieldRefillSeconds` | integer | 1–100 | Time to regenerate an empty shield. |
| `enemies.coreHazards.reinforcementHullShare` | number | 0.01–0.99 | Remaining hull fraction that triggers the reinforcement wave. |
| `enemies.coreHazards.hiddenSeconds` | integer | 1–60 | Time hidden during the reinforcement wave. |
| `enemies.coreHazards.beamInterval` | integer | 1–100 | Seconds until the next beam opportunity. |
| `enemies.coreHazards.beamLead` | number | 0–1000 | Beam starts this far short of the target. |
| `enemies.coreHazards.beamSeconds` | integer | 1–60 | Beam attack duration. |
| `enemies.coreHazards.beamSpeed` | number | 1–1000 | Beam tracking speed in arena units per second. |
| `enemies.coreHazards.trailStep` | integer | 1–90 | Ticks between beam trail points. |
| `enemies.coreHazards.trailLife` | integer | 1–60 | Lifetime of a beam trail point in seconds. |
| `enemies.coreHazards.easyHit` | integer | 1–100 | Beam damage on Easy. |
| `enemies.coreHazards.otherHit` | integer | 1–100 | Beam damage on other difficulties. |
| `enemies.strikeDamage.easy` | integer | 1–100 | Grid strike HP loss on Easy. |
| `enemies.strikeDamage.normalAndHard` | integer | 1–100 | Grid strike HP loss on Normal and Hard. |
| `enemies.strikeDamage.impossible` | integer | 1–100 | Grid strike HP loss on Impossible. |
| `enemies.status.burnSeconds` | integer | 1–60 | Burn damage-over-time duration. |
| `enemies.status.poisonSeconds` | integer | 1–60 | Poison damage-over-time duration. |
| `enemies.status.freezeSeconds` | number | 0.02–10 | Freeze stun duration in seconds. |

### economy

| JSON path | Type | Allowed | Meaning |
|---|---|---|---|
| `economy.clearBands.*.through` | integer | 1–50 | Stage number at the interpolation anchor. |
| `economy.clearBands.*.base` | integer | 1–10000 | Unscaled in-run clear reward. |
| `economy.clearBands.*.bonusCap` | integer | 0–10000 | Unscaled maximum performance bonus. |
| `economy.clearBands.*.killBonus` | number | 0–5 | Additional scaled coins per kill. |
| `economy.clearBands.*.pickupShare` | number | 0–1 | Share of collected coins credited to the performance bonus. |
| `economy.priceGrowth` | number | 1–1.17 | In-run coin price inflation multiplier per stage. |
| `economy.pickupGrowth` | number | 1–1.17 | Dropped coin value multiplier per stage. |
| `economy.skillPriceScale` | number | 0.1–3 | Original passive coin base price multiplier. |
| `economy.pickupAllowance` | integer | 1–10000 | Stage one full-value pickup allowance. |
| `economy.excessStart` | integer | 1–50 | First stage of diminishing excess pickup payout. |
| `economy.excessRamp` | integer | 1–50 | Stages for excess-payout reduction to reach its maximum. |
| `economy.excessReductionPercent` | integer | 0–100 | Maximum percentage-point reduction in marginal pickup reward. |
| `economy.difficultyRewards.*.clearMultiplier` | number | 0.1–5 | In-run clear reward factor for this difficulty. |
| `economy.difficultyRewards.*.victoryGems` | integer | 0–10000 | Permanent Gems paid for a completed campaign. |
| `economy.accountGold.perStage` | integer | 0–1000 | Gold per cleared campaign stage. |
| `economy.accountGold.perBoss` | integer | 0–1000 | Gold per credited boss. |
| `economy.accountGold.bossLimit` | integer | 0–50 | Maximum bosses credited per run. |
| `economy.accountGold.victory` | integer | 0–100000 | Extra victory Gold. |
| `economy.daily.*.gold` | integer | 0–100000 | Permanent Gold claim for this day. |
| `economy.daily.*.gems` | integer | 0–100000 | Permanent Gems claim for this day. |
| `economy.cosmeticGems.indigo` | integer | 1–100000 | Gem shop price for Indigo paint, ID 24. |
| `economy.cosmeticGems.rose` | integer | 1–100000 | Gem shop price for Rose paint, ID 25. |
| `economy.cosmeticCosts.ITEM_0` | integer | 0–0 | Garage cost of Class hull; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_1` | integer | 1–100000 | Garage cost of Square; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_2` | integer | 1–100000 | Garage cost of Diamond; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_3` | integer | 1–100000 | Garage cost of Hexagon; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_4` | integer | 0–0 | Garage cost of Standard; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_5` | integer | 1–100000 | Garage cost of Long; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_6` | integer | 1–100000 | Garage cost of Twin; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_7` | integer | 0–0 | Garage cost of Original; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_8` | integer | 1–100000 | Garage cost of Mint; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_9` | integer | 1–100000 | Garage cost of Blue; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_10` | integer | 1–100000 | Garage cost of Amber; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_11` | integer | 1–100000 | Garage cost of Purple; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_12` | integer | 0–0 | Garage cost of Plain; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_13` | integer | 1–100000 | Garage cost of Stripe; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_14` | integer | 1–100000 | Garage cost of Ring; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_15` | integer | 1–100000 | Garage cost of Round; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_16` | integer | 1–100000 | Garage cost of Stub; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_17` | integer | 1–100000 | Garage cost of Long twin; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_18` | integer | 1–100000 | Garage cost of Graphite; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_19` | integer | 1–100000 | Garage cost of Copper; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_20` | integer | 1–100000 | Garage cost of Ice; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_21` | integer | 1–100000 | Garage cost of Crimson; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_22` | integer | 1–100000 | Garage cost of Lime; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_23` | integer | 1–100000 | Garage cost of Ivory; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_24` | integer | 1–100000 | Garage cost of Indigo; used as Gold shop price unless paid in Gems. |
| `economy.cosmeticCosts.ITEM_25` | integer | 1–100000 | Garage cost of Rose; used as Gold shop price unless paid in Gems. |

## Organic account research

The following Alpha.18.8 values supplement the original reference. The schema and generated bindings are authoritative. Currency rounding always rounds positive checkout amounts up.

| JSON key under `organic` | Default | Allowed | Meaning |
|---|---:|---|---|
| `coreGems` | 2 | 1–20 | First tank research entitlement, in Gems. |
| `rootGems` | 3 | 1–30 | Each exact tank root, including the compatible legacy gateway. |
| `generalCycleLayers` | 2 | 1–10 | Maximum new eight-rank layers in a cycle per track. |
| `generalRequiredLayers` | 1 | 1–10 | Completed layers required independently in all seven tracks. |
| `tankRequiredRanks` | 2 | 1–64 | Purchased mastery ranks in each exact-type lane for prestige. |
| `abilityMilestone` | 1 | 1–96 | Permanent ability rank required for frame prestige. |
| `prestigeCap` | 3 | 1–10 | Final prestige level per scope. |
| `prestigeCountCap` | 4 | 1–12 | Maximum additive research counts through the existing diminishing-return profile. |
| `bridgeStackCap` | 2 | 1–6 | Maximum shared research counts per frame and effect. |
| `generalGoldPercent` | 25 | 1–100 | Percent of the discounted original price for a cycle rank. |
| `generalGemPercent` | 33 | 1–100 | Percent of the discounted original price for a cycle gate. |
| `firstMasteryGateGems` | 2 | 1–10 | First local mastery gate price. |
| `legacyPurchaseDepth` | 2 | 0–4 | Maximum depth for remaining legacy branches. Historical deeper IDs are preserved. |
| `firstPrestigeCounts` | 2 | 1–12 | Permanent effect counts at the first completed prestige. |
| `nextPrestigeCounts` | 1 | 1–12 | Additional permanent effect counts per subsequent prestige. |

A bridge row contains the stable `first` and `second` frame names, `effect`, display `title`, Gem price `gems` and additive `counts`. The generator rejects an unknown or repeated endpoint, a mismatched canonical row ID, an unreachable prestige threshold or an oversized shared grant. Keep schema index order append-only because each index occupies one persisted ownership bit.

| Stable row | Exact frame A | Exact frame B | Effect | Gems | Counts per endpoint |
|---|---|---|---|---:|---:|
| `TWIN_TRIPLET_POWER` | TWIN | TRIPLET | POWER | 5 | 1 |
| `MACHINE_MINIGUN_TEMPO` | MACHINE | MINIGUN | TEMPO | 5 | 1 |
| `DESTROYER_ANNIHILATOR_POWER` | DESTROYER | ANNIHILATOR | POWER | 5 | 1 |
| `OVERSEER_OVERLORD_TEMPO` | OVERSEER | OVERLORD | TEMPO | 5 | 1 |

See [affordability, saturation, migration and compatibility](../organic/VERIFICATION.md).
