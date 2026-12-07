# TESSEL boss playtest tracker

Build 87 · Start in **Settings → Developer Options → Boss practice**. Pick a boss, difficulty, and starting pilot. Milestone shops are the quickest route. Select Every shop to reproduce a campaign build. For phone co-op, install the same build on all devices and enter a campaign. Developer boss practice is solo.

## Encounter card

The phase numbers below are the three health phases shown beside the boss bar. Hull and incoming damage curves carry forward from Build 86. Artillery plates add a separate, finite shield budget. A fresh phase has an opening action even against a high-damage party.

| Stage | Encounter | Opening | Middle | Final | What the player can read and do |
|---|---|---|---|---|---|
| 5 | Hexarch | One led shot and a lateral reposition | Two shots along the locked sight | Third shot and a rear fan | The sight locks halfway through its warning. Sidestep then punish the recovery. Its repositioning speed is three times the old chase component. |
| 10 | Lancer | A line marks its run. While charging, it returns incoming shots as hostile red shots, at a capped rate | A faster charge ends with a two-arc shove | A longer charge and a rear fan add pressure | Bait it into a wall to end the rush early. Fire into the venting hull. The sides of the shove are safe. |
| 15 | Apiary | Four marked escorts shield the hive | Nine escorts | Fourteen escorts | Kill the gold-marked brood to drop the shield immediately. Each brood member drops two additional coin pickups. Each phase summons once. |
| 20 | Maze Runner | Wounding the star starts a seeded 18-room maze and marks its next perch | Some wall sections retract and extend | The lit walls also deal contact damage | Follow the corridors to get a firing angle. Walls extinguish projectiles. Each layout connects every room even at full extension. |
| 25 | Rampart | Stationary battery, one plate and marked mortar impacts | Two plates and guided missiles | Three plates, a third barricade and a second seeker | The impact radius appears at the locked location. Break visible plate arcs, flank the barricades and turn across a missile shortly before it passes. |
| 30 | Pendulum twins | Two orbiting diamond shooters, each with a smaller individual volley | Wider fans and staggered push arcs | Faster orbit and denser fans | Cross the gaps between the two arcs. Picking off a twin removes its fire and its push. |
| 35 | Slipstream | Mirror flash, landing brackets, then an exposed pause | Shorter blink cycle and stronger lateral evasion | Fastest cycle, with a guaranteed pause on landing | Hold fire during the mirror. Pre-aim the bracketed perch. An occupied destination cancels the jump. Its own direct volley stays small. |
| 40 | Controller | Two moving gates and one led shot | Three gates and a second shot | Four gates and a third shot | Both sides' shots stop at the walls. Move toward the next gate during the warning, then cut across the locked sight. |
| 45 | Crown Battery | Linked three-shot fans fire forward and backward | The battery repeats the locked lanes | A third burst and shorter reposition interval | Sight lines show both directions. Move across the spread during lock, then attack from the side. This replaces the repeated stage-five encounter and shares its existing enemy ID. |
| 50 | Core | The grid, beam and perk theft establish the fight | A hidden Core marks three guards. Clearing them ends immunity early, with a four-second fallback | The smaller second form starts with one active echo. Later defeats raise the limit to two, then three | Target the marked guards or fire at the exposed Core. Its shield drops when the next echo is released. The original perk return and echo-clear victory condition still apply. |

## Validation and phone testing

| Check | Evidence or next observation |
|---|---|
| Maze traversability | Automated breadth-first traversal with the full player radius over 250 seeds, all three phases and three wall positions. |
| Mechanical counters | Regression checks cover reflected projectile ownership, damage windows, brood payout, shield overflow, bounded missile turning and expiry. |
| Co-op consistency | The snapshot carries wall seed and age, landing point, encounter state, shield fraction and up to three missile positions. Plain and compressed snapshot paths are exercised. |
| Touch readability | **Open.** Try Lancer on Easy and Impossible. Record whether the first hit was predictable and whether a first-time pilot recognizes the venting window. |
| Maze pacing | **Open.** Time first contact to first clear shot at the new perch. Record phase, build and whether the exit or boss was hard to locate. |
| Three-phone team | **Open.** Compare host and guest views during a wall hit, blink, mortar and twin push. Note device, stage, difficulty and ping if they disagree. |
| Boss duration | **Open.** Test Apiary, Rampart and Core with a fresh build and a late build. Record time spent clearing objectives separately from time spent damaging the boss. |

## Design references

The Game Bakers described movement, readable mistakes and recovery as design goals for Furi. TESSEL uses locked aim lines and exposed recovery beats to let the player choose when to risk standing still. [Developer interview](https://www.gog.com/pl/news/gog_interview_the_game_bakers_and_furis_success)

Risk of Rain 2's Stone Titan gives beams and ground attacks different positional answers. Rampart uses a locked ground target and a slow-turning missile so that the two attacks ask for different dodges. [Stone Titan mechanics](https://riskofrain2.fandom.com/wiki/Stone_Titan)

Destiny dungeon designers discussed player feedback on having to remove another shield after earning a damage window. That criticism shaped the finite brood waves and the Core's early release on guard kills. Player discussions contain conflicting preferences on difficulty. The test target here is whether the counterplay is visible and whether mastering it saves time. [Dungeon designer interview](https://canary.shacknews.com/article/138484/destiny-2-interview-ghosts-of-the-deep-shields) · [Player discussion](https://www.bungie.net/en/Forums/Post/258492713?page=0&sort=0)

The phase stress pass exercised ten encounters, three phase settings, four difficulties and solo/three-player parties for 115,200 measured ticks. The maximum observed hostile projectile count was 86. This is a fixed-seed stability check. Use the phone observations above to judge difficulty and fun.
