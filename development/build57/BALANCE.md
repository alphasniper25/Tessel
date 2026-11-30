# Build 57 balance reference

The canonical source is [tessel_balance.json](../../app/src/main/assets/balance/tessel_balance.json). The [schema](../../tools/balance/schema.json), [generator](../../tools/balance/generate.py) and checked-in GameBalance bindings validate and expose it to the game. The earlier balance comparison and organic cost worksheets describe Build 56. Build 57 retains the previous in-run price model, rank effects, physical geometry and message ceiling.

| Configuration section | Alpha default | Consequence |
|---|---|---|
| playtest.xp | Level thresholds 0, 6, 14, 24, 38, 54, 74, 98, 124, 154 | Each individual frame stores its own XP. Imported frames start at level 1 with zero new XP. |
| Participation | 120 engaged ticks minimum, 180 ticks/point, +25% per frame tier, max 48 per clear | The host counts pre-assist local input and active remote movement while connected and alive. Automatic drones and idle auto-aim cannot earn XP on their own. |
| playtest.rewards | Two of three UTC tasks per day | 3 stage clears pay 45 Gold + 1 Gem, 30 kills pay 40 Gold, 1 boss pays 20 Gold + 1 Gem. The schedule rotates by UTC day. |
| Repeatable milestones | 20 stages, 250 kills or 5 bosses | Each completed increment pays 120 Gold + 2 Gems. Exact claim index, daily claim bits and currency deposit share a transaction. |
| Daily supplies | Six Gold days of 100, 150, 200, 250, 300, 400 followed by 3 Gems | Existing seven-claim cycle with the original wallet and last-claim day. Both Home routes use it. |
| playtest.cosmetics | Four hours, six featured offers, seed 5709, 36 active burst slots | Permanent catalog remains accessible. Each new channel offers a 120 Gold, 165 Gold and 3 Gem variant. |
| playtest.continues | One per seat, 50% HP, 120 ticks of protection, 100-second host timeout | Applies to a total party wipe in a normal campaign. |
| playtest.rooms | Five hosted saves, up to 40 explicitly saved friends | Recent and blocked suggestions share a separate bounded pool with saved friends. |

The XP curve, tier weighting, task schedule, reward amounts and cosmetic prices are provisional playtest decisions. Exact-frame XP requires a cleared stage and a minimum of personal activity. A stopped run with unfinished combat awards no speculative XP. Evolution happens between encounters. The guest meter conservatively credits manual movement, so stationary guest firing can earn less than equally active solo play.

## Estimated clears to level 10

The headless test runs the production participation meter across a 25-second fight at three fixed input fractions on each of the four difficulties. The table assumes every listed encounter clears. Time in shops, bosses, deaths, stage access and variation between players change elapsed wall time.

| Frame | 35% engaged | 65% engaged | 90% engaged |
|---|---:|---:|---:|
| Basic | 77 | 31 | 22 |
| Twin | 52 | 26 | 18 |
| Overseer | 39 | 20 | 14 |
| Overlord | 31 | 18 | 12 |
| Prism / Dreadnought | 31 | 16 | 11 |

At 65% input, Basic needs about 13 minutes of cleared encounter time on that frame. A player evolving at the first opportunity may need several runs to accumulate those clears. A tier-four frame becomes available late and needs about 6 minutes 40 seconds on that frame at the same activity. A difficult run may take much longer to reach the frame. The formula gives equal XP for equal participation and tier on all four difficulties. Stage 35 access is a meaningful cost even when the per-clear multiplier is higher.

## Spending and prestige

The verifier purchased all 60 core nodes for 12,870 Gold along its measured route. Route order can affect purchase prices. The two complete repeat layers on all seven tracks cost another 7,658 Gold and 42 Gems under the measured discount order. First full general prestige therefore costs 20,528 Gold and 42 Gems in that fixture. Later cycles retain the original core. The [illustrative run-income worksheet](economy.csv) puts the first-cycle currency cost at 433, 189 or 135 runs under its three legacy campaign-income assumptions, before daily supplies, tasks and milestones. A zero currency-only estimate excludes all gameplay time needed to earn XP. Seven days of all daily supplies provide 1,400 Gold and 3 Gems. Seven days of fully claimed rotating daily tasks add approximately 490 Gold and 9–10 Gems, depending on the initial UTC day. Campaign end rewards and repeatable milestones add to this. A 120 Gold finish can be funded by two early daily claims or one milestone. A 3 Gem finish matches the seventh supply claim.

An exact tank's level-10 prestige requires its root. A new account has to buy the shared core, that root and any prerequisite roots. For Twin, the shared core plus the first root cost 5 Gems. Subsequent Twin prestige has zero currency cost once its XP is earned. Mastery ranks, ability ranks and bridge spending are optional for eligibility. The 24-Gem cycle printed by EconomyAudit describes a sample player choosing to repurchase mastery, not a prestige fee. The existing diminishing counts are 0, 2, 3 and 4 through the three-prestige cap. The first permanent step is approximately +0.231% universal power or +2.462% exact-frame power in the original effect curve. Previously paid floors, historical prestige levels and licensing survive conversion.
