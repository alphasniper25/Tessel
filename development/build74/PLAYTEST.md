# TESSEL alpha 18.26 · Build 74

Build 73 already included account XP, individual tank levels, Gem training, ability loadouts, and a draggable battle HUD. Build 74 adds automatic ability activation, the larger fleet, three tank modes and new HUD shapes.

## Abilities and tank modes

The offline campaign and co-op host check the equipped ability each combat tick. A fresh account or a tank first acquired through evolution gets its starter at rank one. An owned tank respects its saved loadout. Recovery begins when the active effect ends. Field Repair stays ready at full hull and triggers after damage. Evolving clears the previous tank’s timers. The HUD shows the active window and recovery.

Each of the 33 frames can equip one of three modes. For example, Twin has Simultaneous, Alternating Fire and Bulwark. The latter blocks one hit every eight seconds with a movement and fire-rate penalty. Drone frames have Standard, Strike Wing and Escort Screen. Escort Screen exchanges 20% impact damage for two bullet interceptions per drone HP.

| Specialist | Frames | Effect at rank one |
| --- | --- | --- |
| Rapid Fire | Destroyer, Annihilator, Artillery | At least double firing rate for four seconds |
| Silent Running | Sniper, Assassin, Ranger, Marksman | Enemies lose target lock for four seconds. Existing projectiles still hit. |
| Broadside Rail | Prism Railgun | Five times the normal beam width and hit radius for four seconds |
| Repulsor Wave | Basic and ram tanks | Pushes nearby enemies and returns incoming shots. Bosses resist knockback. |
| Phase Wing | Overseer, Overlord, Dreadnought, Mothership | Drones phase through bullets and avoid contact wear for three seconds. The hull stays exposed. |
| Swarm Hatch | Swarm | Up to sixteen drones for six seconds, then the reserves withdraw |

Drone tanks also retain Wing Surge, which accelerates the wing during its active window. Each ability type has a visual cue. Silent Running fades the hull, Repulsor Wave expands from the tank, and Broadside Rail widens the actual projectile.

Tank research lists the level, Gem cost and played-stage requirement for each unlock. At tank level 9 the specialist is free after eight credited clears on that frame, or costs 12 Gems after three. Gem training still buys tank levels. Build 74 starts counting per-frame clears because earlier saves did not record this statistic. Account level and individual tank levels remain independent.

## Mothership

Stay Basic through the stage 35 boss and select Mothership. Overlord can also evolve into Mothership. Each of the 24 bays launches four physical miniature triangles. In Guard + Assault, a fully deployed fleet has 24 escorts and 72 attackers. Heavy Guard moves a second unit per bay to escort duty. Fleet replacements launch in groups of up to four.

| Frame | Build 73 HP per drone | Build 74 HP per drone | Normal fleet size |
| --- | ---: | ---: | ---: |
| Overseer | 3 | 7 | 4 |
| Overlord | 4 | 10 | 6 |
| Swarm | 2 | 5 | 8 |
| Mothership | 6 | 8 | 96 |
| Dreadnought | 7 | 14 | 8 |

Each Mothership scout deals less damage per impact than the old eight-drone version. A controlled 12-second simulation with seed 74 started each fleet full, with no upgrades or active abilities. Six fixed high-health targets surrounded the invincible test hull at 200 units. Ten enemy shots per second traveled toward it. Mothership dealt 724 damage and had 83 drones left, Dreadnought dealt 627 with seven left, Swarm dealt 250 with seven left, and Overlord dealt 217 with three left. These figures describe a single encounter.

![Mothership approaching targets with its escorts still circling the hull](../../docs/progression/build74-mothership.png)

## Battle layout

Open **Settings → Controls → Customize battle layout**. Drag a button beside either joystick. Double-tap it to cycle through circle, rectangle, straight pill and eight bent-pill orientations. The shape and rotation buttons also work by single tap. Select a control, adjust its percentage with **−** and **+**, then tap **Save**. Existing saved layouts retain their positions and sizes.

![Layout editor showing a bent ability button beside the right joystick](../../docs/progression/build74-battle-layout.png)

## Verification

The local Android suite passed 578 tests and skipped five opt-in experiments. It covered a fresh offline run through the first and second activations, guest Field Repair through the isolated relay, paid and earned unlocks, old layouts, double taps, drone interception and fleet targeting. The maximum eight-player snapshot with 768 drones fit in one message and decoded every drone HP entry. Both native screenshot checks passed. The balance generator and mutation checks passed, along with four balance schema, thirteen relay, seven lobby and nine account tests.

Match Build 74 across co-op phones. Physical-phone touch, late-stage device frame rate and internet co-op balance still need playtesting.
